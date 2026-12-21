package com.wenwen.wardrobe.data.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android 侧质检采样（Issue #336）：只降采样解一张小图算亮度和模糊，
 * 不整张解进内存，不写文件，不动 PhotoStore 三档落盘和去重。
 * 判定规则在 PhotoQuality.kt 纯逻辑里，本文件只负责把原图字节变成采样。
 *
 * 顺序：先读尺寸边界，解不出直接报解码失败；再按拍摄方向算转正后尺寸，
 * 降采样解码到灰度长边约 128 像素，逐像素转灰度喂判定。
 * 质检在识别之前、落盘之前调用，硬拦截时不写任何文件。
 */
fun inspectPhotoQuality(source: ByteArray): PhotoQualityResult {
    if (source.isEmpty()) return PhotoQualityChecker.undecodable()
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return PhotoQualityChecker.undecodable()
    }
    val transform = PhotoOrientation.transformFor(readQualityOrientation(source))
    val orientedWidth = if (transform.swapsDimensions) bounds.outHeight else bounds.outWidth
    val orientedHeight = if (transform.swapsDimensions) bounds.outWidth else bounds.outHeight

    // 像素采样按未转正的原始宽高缩放：亮度和模糊不随旋转翻转变化，
    // 若按转正后宽高缩放未旋转像素，90 度照片会被拉变形、模糊分数失真。
    // 转正后尺寸只用于短边判定。
    val targetLongEdge = QUALITY_SAMPLE_LONG_EDGE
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
        ?: return PhotoQualityChecker.undecodable()
    try {
        if (bitmap.width != targetWidth || bitmap.height != targetHeight) {
            val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val gray = IntArray(pixels.size) { i -> luminanceOf(pixels[i]) }
        return PhotoQualityChecker.check(
            DecodedPhotoSample(
                width = orientedWidth,
                height = orientedHeight,
                grayWidth = bitmap.width,
                grayHeight = bitmap.height,
                gray = gray,
            ),
        )
    } finally {
        bitmap.recycle()
    }
}

/** 灰度采样长边，模糊阈值按这个尺度校准，改这里要同步复核阈值。 */
private const val QUALITY_SAMPLE_LONG_EDGE = 128

/** 读不到拍摄方向就按正常方向处理，和三档编码同一口径。 */
private fun readQualityOrientation(source: ByteArray): Int = try {
    ExifInterface(ByteArrayInputStream(source))
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, PhotoOrientation.NORMAL)
} catch (e: Exception) {
    PhotoOrientation.NORMAL
}

/** ARGB 像素转亮度，权重按人眼敏感度，透明像素按黑色算。 */
private fun luminanceOf(argb: Int): Int {
    val alpha = (argb ushr 24) and 0xFF
    if (alpha == 0) return 0
    val red = (argb shr 16) and 0xFF
    val green = (argb shr 8) and 0xFF
    val blue = argb and 0xFF
    return (red * 299 + green * 587 + blue * 114) / 1000
}

/** 一次带质检的导入结果。warning 是软提示日常话，为空表示质检通过。 */
data class QualityCheckedImport(
    val imported: ImportedPhoto,
    val warning: String?,
)

/**
 * 录入入口统一走这里（Issue #336）：原图字节只读一次，
 * 先质检再落盘。硬拦截抛 [PhotoImportException.QualityRejected]，
 * 不写任何文件、不进识别；软提示照常落盘，警告带回界面显示，
 * 朋友可以继续，也可以移除换图。去重与三档落盘沿用 PhotoStore。
 */
fun PhotoStore.importFromUriWithQuality(
    resolver: ContentResolver,
    uri: Uri,
): QualityCheckedImport = PhotoStore.withImportLock {
    val bytes = try {
        resolver.openInputStream(uri)?.use { PhotoStore.readSourceBytes(it) }
            ?: throw PhotoImportException.Undecodable()
    } catch (e: SecurityException) {
        throw PhotoImportException.IoFailed(e)
    } catch (e: java.io.IOException) {
        throw PhotoImportException.IoFailed(e)
    } catch (e: IllegalArgumentException) {
        throw PhotoImportException.Undecodable(e)
    }
    val quality = inspectPhotoQuality(bytes)
    quality.issues.firstOrNull { it.hard }?.let {
        throw PhotoImportException.QualityRejected(it.message, it.kind)
    }
    QualityCheckedImport(
        imported = importPhoto(bytes),
        warning = quality.issues.takeIf { it.isNotEmpty() }
            ?.joinToString("；") { it.message },
    )
}
