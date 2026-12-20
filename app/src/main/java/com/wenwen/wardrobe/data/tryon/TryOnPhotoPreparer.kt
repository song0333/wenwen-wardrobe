package com.wenwen.wardrobe.data.tryon

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max

/**
 * 上传前照片处理（Issue #264）：解码、缩放、重新编码 JPEG。
 * 重新编码天然去掉 EXIF 和定位信息，不把相册原图原样发出去。
 */
object TryOnPhotoPreparer {
    const val MAX_EDGE: Int = 1600
    const val JPEG_QUALITY: Int = 85

    /** 缩放尺寸纯计算，长边不超过 MAX_EDGE，不放大。 */
    fun scaledSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longest = max(width, height)
        if (longest <= maxEdge) return width to height
        val scale = maxEdge.toFloat() / longest
        return max(1, (width * scale).toInt()) to max(1, (height * scale).toInt())
    }

    fun prepareFile(file: File): ByteArray? =
        if (file.isFile) file.inputStream().use { prepareStream(it) } else null

    fun prepareStream(input: InputStream): ByteArray? {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_EDGE ||
            bounds.outHeight / (sample * 2) >= MAX_EDGE
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val (targetW, targetH) = scaledSize(decoded.width, decoded.height)
        val scaled = if (targetW == decoded.width && targetH == decoded.height) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
        val out = ByteArrayOutputStream()
        val ok = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        scaled.recycle()
        return if (ok && out.size() > 0) out.toByteArray() else null
    }
}
