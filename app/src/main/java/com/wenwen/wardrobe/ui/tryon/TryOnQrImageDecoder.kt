package com.wenwen.wardrobe.ui.tryon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnConfigQr
import java.io.ByteArrayInputStream

/**
 * 相册选图与系统拍照的二维码图片解码（Issue #645 片 3）。
 *
 * 只在本机读图、解码，不上传原图、不申请存储权限（Photo Picker
 * 与 TakePicture 契约自带授权）。大图先按长边上限采样解码防内存
 * 爆掉，再按 EXIF 方向摆正；解码顺序原图先试、失败缩放重试
 * （2048、1024、512 长边档位保二维码分辨率），每档 ZXing
 * TRY_HARDER，覆盖微信压缩截图。解不出回 QR_NOT_FOUND，解出
 * 但不是配置载荷回 QR_NOT_CONFIG，不打开浏览器、不跳转。
 * 调用方负责放后台线程，拍照临时文件解码后由调用方删除。
 *
 * 内存口径（终审 P1 修正）：采样保证解码后长边不超过
 * [MAX_FIRST_EDGE]，单档像素数组不超过 [MAX_PIXELS] 个 Int
 * （4096x4096x4B=64MiB 上限）；多档逐档解码、逐档释放，
 * 不把各档像素数组同时囤积，峰值只有原图位图加当前档像素。
 */
object TryOnQrImageDecoder {
    /** 首档长边上限：原图先试，但超大图采样到此上限防 OOM。 */
    internal const val MAX_FIRST_EDGE = 4096

    /** 单档像素数组上限：长边上限的平方，超出直接放弃该档。 */
    internal const val MAX_PIXELS = MAX_FIRST_EDGE * MAX_FIRST_EDGE

    private val RETRY_EDGES = listOf(2048, 1024, 512)

    /** 源图字节上限：单次读入内存解码，超限直接放弃防爆内存。 */
    private const val MAX_SOURCE_BYTES = 64 * 1024 * 1024

    sealed interface Result {
        /** 合法载荷的长码。toString 不带长码内容。 */
        data class Code(val code: String) : Result {
            override fun toString(): String = "Code(codeLength=${code.length})"
        }

        data class Failed(val failure: TryOnConfigImport.Failure) : Result
    }

    /**
     * 采样倍数纯函数：取最小的 2 的幂，使采样后长边
     * ceil(longEdge / sample) 不超过 [maxEdge]。长边已在上限内
     * 回 1（不采样，原图先试保分辨率）；5000 回 2（2500），
     * 8192 回 2（4096），8193 回 4（2049），10000 回 4（2500）。
     */
    internal fun sampleSizeFor(
        longEdge: Int,
        maxEdge: Int = MAX_FIRST_EDGE,
    ): Int {
        require(maxEdge > 0) { "maxEdge must be positive" }
        if (longEdge <= maxEdge) return 1
        var sample = 1L
        while ((longEdge.toLong() + sample - 1) / sample > maxEdge) {
            sample *= 2
        }
        return sample.toInt()
    }

    /** 采样后长边（向上取整口径，与采样保证一致）。 */
    internal fun sampledEdge(longEdge: Int, sample: Int): Int {
        require(sample > 0) { "sample must be positive" }
        if (longEdge <= 0) return 0
        return ((longEdge.toLong() + sample - 1) / sample).toInt()
    }

    /**
     * EXIF 方向到几何变换的纯映射：先绕中心旋转
     * [rotateDegrees] 度（顺时针），再按 [scaleX]/[scaleY]
     * 翻转。未知或未定义方向回恒等变换（原图不动）。
     */
    internal data class OrientationTransform(
        val rotateDegrees: Float,
        val scaleX: Float,
        val scaleY: Float,
    ) {
        val isIdentity: Boolean
            get() = rotateDegrees == 0f && scaleX == 1f && scaleY == 1f

        /** 旋转 90/270 度（含转置类）后宽高互换。 */
        val swapsDimensions: Boolean
            get() = rotateDegrees == 90f || rotateDegrees == 270f
    }

    internal fun orientationTransform(orientation: Int): OrientationTransform =
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 ->
                OrientationTransform(90f, 1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 ->
                OrientationTransform(180f, 1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_270 ->
                OrientationTransform(270f, 1f, 1f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->
                OrientationTransform(0f, -1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL ->
                OrientationTransform(0f, 1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE ->
                OrientationTransform(90f, -1f, 1f)
            ExifInterface.ORIENTATION_TRANSVERSE ->
                OrientationTransform(270f, -1f, 1f)
            else -> OrientationTransform(0f, 1f, 1f)
        }

    fun decode(context: Context, uri: Uri): Result {
        val bitmap = runCatching { loadOrientedBitmap(context, uri) }
            .getOrNull()
            ?: return Result.Failed(TryOnConfigImport.Failure.QR_NOT_FOUND)
        try {
            // 逐档解码、逐档释放：每档像素数组只活在 decodeBitmap
            // 一次调用内，解不出才缩下一档，不同时囤积多档像素。
            var text = decodeBitmap(bitmap)
            if (text == null) {
                for (edge in RETRY_EDGES) {
                    if (maxOf(bitmap.width, bitmap.height) <= edge) continue
                    val scaled = scaleToEdge(bitmap, edge) ?: continue
                    try {
                        text = decodeBitmap(scaled)
                    } finally {
                        if (scaled !== bitmap) scaled.recycle()
                    }
                    if (text != null) break
                }
            }
            if (text == null) {
                return Result.Failed(TryOnConfigImport.Failure.QR_NOT_FOUND)
            }
            return when (val payload = TryOnConfigQr.parsePayload(text)) {
                is TryOnConfigQr.PayloadResult.Ok -> Result.Code(payload.code)
                TryOnConfigQr.PayloadResult.Invalid -> Result.Failed(
                    TryOnConfigImport.Failure.QR_NOT_CONFIG,
                )
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * 单档解码：像素数组上限 [MAX_PIXELS]，超出放弃该档回 null；
     * 像素数组不带出本函数，调用返回即释放引用。
     */
    private fun decodeBitmap(bitmap: Bitmap): String? {
        val pixelCount = bitmap.width.toLong() * bitmap.height.toLong()
        if (pixelCount <= 0 || pixelCount > MAX_PIXELS) return null
        val pixels = IntArray(pixelCount.toInt())
        bitmap.getPixels(
            pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height,
        )
        return TryOnConfigQr.decodeText(bitmap.width, bitmap.height, pixels)
    }

    private fun loadOrientedBitmap(context: Context, uri: Uri): Bitmap? {
        // 单次读入字节再解码：bounds、采样解码、EXIF 共用同一份
        // 字节，不反复开流（部分 provider 流不可重开）；与质检、
        // 编码既有字节解码口径一致，Robolectric 可真解码覆盖。
        // 有界流式读取：最多读 MAX_SOURCE_BYTES+1 字节，超限在
        // 分配整段内存前拒绝，不让超大输入先整段进内存再检查。
        val source = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_SOURCE_BYTES) return null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: return null
        if (source.isEmpty()) return null
        val bounds = BitmapFactory.Options()
            .apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(
                maxOf(bounds.outWidth, bounds.outHeight),
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(
            source, 0, source.size, options,
        ) ?: return null
        // 采样已保证长边不超上限；解码器取整若仍超限，缩放兜底，
        // 不让超限位图进入像素提取。
        val bounded = if (
            maxOf(decoded.width, decoded.height) > MAX_FIRST_EDGE
        ) {
            val scaled = scaleToEdge(decoded, MAX_FIRST_EDGE)
            decoded.recycle()
            scaled ?: return null
        } else {
            decoded
        }
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(source)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        return applyOrientation(bounded, orientation)
    }

    internal fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val transform = orientationTransform(orientation)
        if (transform.isIdentity) return bitmap
        val matrix = Matrix()
        if (transform.rotateDegrees != 0f) {
            matrix.postRotate(transform.rotateDegrees)
        }
        if (transform.scaleX != 1f || transform.scaleY != 1f) {
            matrix.postScale(transform.scaleX, transform.scaleY)
        }
        val rotated = runCatching {
            Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true,
            )
        }.getOrNull() ?: return bitmap
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun scaleToEdge(bitmap: Bitmap, edge: Int): Bitmap? {
        val longEdge = maxOf(bitmap.width, bitmap.height)
        if (longEdge <= edge) return null
        val scale = edge.toFloat() / longEdge
        val width = maxOf(1, (bitmap.width * scale).toInt())
        val height = maxOf(1, (bitmap.height * scale).toInt())
        return runCatching {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        }.getOrNull()
    }
}
