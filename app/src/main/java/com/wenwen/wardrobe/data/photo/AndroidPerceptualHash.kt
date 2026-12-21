package com.wenwen.wardrobe.data.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android 侧 pHash 采样（Issue #337）：降采样解小图、按拍摄方向
 * 转正、转灰度喂纯逻辑。解不出返回 null，调用方跳过该候选，
 * 不拦录入。已有单品照片文件同口径现算，不落库新字段。
 */
fun perceptualHashOf(source: ByteArray): Long? {
    if (source.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val targetLongEdge = PHASH_SAMPLE_LONG_EDGE
    val longEdge = max(bounds.outWidth, bounds.outHeight)
    val scale = if (longEdge <= targetLongEdge) {
        1.0
    } else {
        targetLongEdge.toDouble() / longEdge
    }
    val targetWidth = max(1, (bounds.outWidth * scale).roundToInt())
    val targetHeight = max(1, (bounds.outHeight * scale).roundToInt())
    val options = BitmapFactory.Options().apply {
        inSampleSize = PhotoSizing.sampleSize(
            bounds.outWidth, bounds.outHeight, targetWidth, targetHeight,
        )
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    var bitmap = BitmapFactory.decodeByteArray(source, 0, source.size, options)
        ?: return null
    try {
        if (bitmap.width != targetWidth || bitmap.height != targetHeight) {
            val scaled = Bitmap.createScaledBitmap(
                bitmap, targetWidth, targetHeight, true,
            )
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        val transform = PhotoOrientation.transformFor(
            readPerceptualOrientation(source),
        )
        if (transform.rotationDegrees != 0 || transform.flipAfterRotate) {
            val matrix = Matrix().apply {
                postRotate(transform.rotationDegrees.toFloat())
                if (transform.flipAfterRotate) postScale(-1f, 1f)
            }
            val rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true,
            )
            if (rotated !== bitmap) bitmap.recycle()
            bitmap = rotated
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val gray = IntArray(pixels.size) { i -> perceptualLuminance(pixels[i]) }
        return PerceptualHash.compute(gray, bitmap.width, bitmap.height)
    } finally {
        bitmap.recycle()
    }
}

/** 已有照片文件现算 pHash，文件缺失或解不出返回 null 跳过候选。 */
fun perceptualHashOfFile(file: File): Long? = try {
    if (!file.isFile) null else perceptualHashOf(file.readBytes())
} catch (e: Exception) {
    null
}

private const val PHASH_SAMPLE_LONG_EDGE = 128

private fun readPerceptualOrientation(source: ByteArray): Int = try {
    ExifInterface(ByteArrayInputStream(source))
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, PhotoOrientation.NORMAL)
} catch (e: Exception) {
    PhotoOrientation.NORMAL
}

private fun perceptualLuminance(argb: Int): Int {
    val alpha = (argb ushr 24) and 0xFF
    if (alpha == 0) return 0
    val red = (argb shr 16) and 0xFF
    val green = (argb shr 8) and 0xFF
    val blue = argb and 0xFF
    return (red * 299 + green * 587 + blue * 114) / 1000
}
