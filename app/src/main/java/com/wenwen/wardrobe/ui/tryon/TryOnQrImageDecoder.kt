package com.wenwen.wardrobe.ui.tryon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnConfigQr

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
 */
object TryOnQrImageDecoder {
    /** 首档长边上限：原图先试，但超大图采样到此上限防 OOM。 */
    private const val MAX_FIRST_EDGE = 4096
    private val RETRY_EDGES = listOf(2048, 1024, 512)

    sealed interface Result {
        /** 合法载荷的长码。toString 不带长码内容。 */
        data class Code(val code: String) : Result {
            override fun toString(): String = "Code(codeLength=${code.length})"
        }

        data class Failed(val failure: TryOnConfigImport.Failure) : Result
    }

    fun decode(context: Context, uri: Uri): Result {
        val bitmap = runCatching { loadOrientedBitmap(context, uri) }
            .getOrNull()
            ?: return Result.Failed(TryOnConfigImport.Failure.QR_NOT_FOUND)
        try {
            val attempts = mutableListOf<TryOnConfigQr.PixelImage>()
            attempts += bitmap.toPixelImage()
            for (edge in RETRY_EDGES) {
                if (maxOf(bitmap.width, bitmap.height) <= edge) continue
                val scaled = scaleToEdge(bitmap, edge) ?: continue
                try {
                    attempts += scaled.toPixelImage()
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                }
            }
            val text = TryOnConfigQr.decodeFirst(attempts)
                ?: return Result.Failed(
                    TryOnConfigImport.Failure.QR_NOT_FOUND,
                )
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

    private fun loadOrientedBitmap(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (
            maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >=
            MAX_FIRST_EDGE
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        return applyOrientation(decoded, orientation)
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->
                matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL ->
                matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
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

    private fun Bitmap.toPixelImage(): TryOnConfigQr.PixelImage {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return TryOnConfigQr.PixelImage(width, height, pixels)
    }
}
