package com.wenwen.wardrobe.data.photo

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Android 真实现：降采样解码、按拍摄方向转正、精确缩到档位尺寸、压 WebP。
 * 最低 Android 13，WEBP_LOSSY 可用。抠图档保留透明通道，其余档位同样走 ARGB_8888。
 */
class AndroidPhotoEncoder : TierEncoder {
    override fun encode(source: ByteArray, tier: PhotoTier): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw PhotoImportException.Undecodable()
        }
        val transform = PhotoOrientation.transformFor(readOrientation(source))
        val orientedWidth = if (transform.swapsDimensions) bounds.outHeight else bounds.outWidth
        val orientedHeight = if (transform.swapsDimensions) bounds.outWidth else bounds.outHeight
        val (targetWidth, targetHeight) = tier.scaledSize(orientedWidth, orientedHeight)

        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoSizing.sampleSize(
                orientedWidth, orientedHeight, targetWidth, targetHeight,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = BitmapFactory.decodeByteArray(source, 0, source.size, options)
            ?: throw PhotoImportException.Undecodable()
        bitmap = applyTransform(bitmap, transform)
        if (bitmap.width != targetWidth || bitmap.height != targetHeight) {
            val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        try {
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, tier.quality, out)) {
                throw PhotoImportException.EncodeFailed(tier)
            }
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    /** 读不到拍摄方向就按正常方向处理，不让一张图因为元数据坏掉录不进去。 */
    private fun readOrientation(source: ByteArray): Int = try {
        ExifInterface(ByteArrayInputStream(source))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, PhotoOrientation.NORMAL)
    } catch (e: Exception) {
        PhotoOrientation.NORMAL
    }

    private fun applyTransform(bitmap: Bitmap, transform: PhotoOrientationTransform): Bitmap {
        if (transform.rotationDegrees == 0 && !transform.flipAfterRotate) return bitmap
        val matrix = Matrix().apply {
            setRotate(transform.rotationDegrees.toFloat())
            if (transform.flipAfterRotate) postScale(-1f, 1f)
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}

/** 应用目录下的照片仓库。录入页和识别流程都从这里拿，不自己拼路径。 */
object PhotoStores {
    fun create(context: Context): PhotoStore =
        PhotoStore(File(context.filesDir, "photos"), AndroidPhotoEncoder())
}

/**
 * 从相册或拍照结果复制录入。只读一次原图字节进应用目录，
 * 不保存相册路径，原图之后删掉不影响已录入的衣服。
 */
fun PhotoStore.importFromUri(
    resolver: ContentResolver,
    uri: Uri,
    cutoutSource: ByteArray? = null,
): ImportedPhoto {
    return PhotoStore.withImportLock {
        val bytes = try {
            resolver.openInputStream(uri)?.use { PhotoStore.readSourceBytes(it) }
                ?: throw PhotoImportException.Undecodable()
        } catch (e: SecurityException) {
            throw PhotoImportException.IoFailed(e)
        } catch (e: IOException) {
            throw PhotoImportException.IoFailed(e)
        } catch (e: IllegalArgumentException) {
            throw PhotoImportException.Undecodable(e)
        }
        importPhoto(bytes, cutoutSource)
    }
}
