package com.wenwen.wardrobe.data.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream

/**
 * 裁剪旋转的 Android 实现（Issue #338）。输入是已转正的 MAIN 档字节
 * （长边 1600，原图全尺寸不保留，裁剪不放大超出源图分辨率），
 * 输出 WebP 字节作为新源图交给 [PhotoStore.importPhoto] 生成三档；
 * 新 photoHash 沿用全仓口径，是这份变换后源字节的 SHA-256，
 * 三档文件按新哈希派生，photoPath 与封面行都指向新哈希。
 *
 * 失败一律抛 [PhotoImportException]，调用方保原图表单，不写新哈希。
 */
object AndroidPhotoTransform {

    /** 变换后源图编码质量；三档导入时再按档位编码，MAIN 档不放大。 */
    private const val SOURCE_QUALITY = 92

    fun transform(source: ByteArray, spec: PhotoEditSpec): ByteArray {
        if (source.isEmpty()) throw PhotoImportException.EmptySource()
        if (source.size > PhotoStore.MAX_SOURCE_BYTES) {
            throw PhotoImportException.SourceTooLarge(source.size.toLong())
        }
        val bitmap = try {
            BitmapFactory.decodeByteArray(source, 0, source.size)
        } catch (e: OutOfMemoryError) {
            throw PhotoImportException.EncodeFailed(PhotoTier.MAIN)
        } ?: throw PhotoImportException.Undecodable()
        try {
            val rect = spec.cropRectInOriginal(bitmap.width, bitmap.height)
            val matrix = if (spec.rotationQuarterTurns == 0) {
                null
            } else {
                Matrix().apply {
                    setRotate(spec.rotationQuarterTurns * 90f)
                }
            }
            val output = try {
                Bitmap.createBitmap(
                    bitmap, rect.left, rect.top, rect.width, rect.height,
                    matrix, true,
                )
            } catch (e: IllegalArgumentException) {
                throw PhotoImportException.Undecodable(e)
            } catch (e: OutOfMemoryError) {
                throw PhotoImportException.EncodeFailed(PhotoTier.MAIN)
            }
            try {
                val out = ByteArrayOutputStream()
                if (!output.compress(
                        Bitmap.CompressFormat.WEBP_LOSSY, SOURCE_QUALITY, out,
                    )
                ) {
                    throw PhotoImportException.EncodeFailed(PhotoTier.MAIN)
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) {
                    throw PhotoImportException.EncodeFailed(PhotoTier.MAIN)
                }
                return bytes
            } finally {
                if (output !== bitmap) output.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /** 只读尺寸不整张解码，恒等变换判断和编辑器预览尺寸用。 */
    fun boundsOf(source: ByteArray): Pair<Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        return if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            bounds.outWidth to bounds.outHeight
        } else {
            null
        }
    }
}
