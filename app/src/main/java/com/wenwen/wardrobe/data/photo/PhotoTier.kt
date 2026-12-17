package com.wenwen.wardrobe.data.photo

import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 照片档位，数值按 docs/SPECS-DRAFT.md 照片规格定版。
 * 每件衣服存主图、列表图、缩略图三档，全部 WebP。抠图单独一档，带透明，没有就不存。
 * 原图不保留全尺寸，导入时只生成这几档存进应用目录。
 */
enum class PhotoTier(
    val maxLongEdge: Int,
    val quality: Int,
    val suffix: String,
    val preservesAlpha: Boolean,
) {
    MAIN(maxLongEdge = 1600, quality = 85, suffix = "main", preservesAlpha = false),
    LIST(maxLongEdge = 600, quality = 80, suffix = "list", preservesAlpha = false),
    THUMB(maxLongEdge = 200, quality = 75, suffix = "thumb", preservesAlpha = false),
    CUTOUT(maxLongEdge = 1200, quality = 85, suffix = "cutout", preservesAlpha = true),
    ;

    /** 录入时必存的三档。抠图不在内，有抠图结果时才单独存。 */
    companion object {
        val REQUIRED: List<PhotoTier> = listOf(MAIN, LIST, THUMB)
    }

    /**
     * 按长边上限等比缩小，只缩不放大。
     * 小图原样保留尺寸，避免放大糊掉还占地方。极端长宽比短边至少留 1 像素。
     */
    fun scaledSize(srcWidth: Int, srcHeight: Int): Pair<Int, Int> {
        require(srcWidth > 0 && srcHeight > 0) { "图片尺寸必须为正数" }
        val longEdge = max(srcWidth, srcHeight)
        if (longEdge <= maxLongEdge) return srcWidth to srcHeight
        val scale = maxLongEdge.toDouble() / longEdge
        return max(1, (srcWidth * scale).roundToInt()) to
            max(1, (srcHeight * scale).roundToInt())
    }

    /** 哈希加档位后缀，例如 `<hash>-main.webp`。 */
    fun fileName(hash: String): String {
        require(PhotoHash.isValid(hash)) { "照片哈希格式不对" }
        return "$hash-$suffix.webp"
    }
}

/**
 * 内容哈希命名。文件名是原图内容算出的 SHA-256，数据库只存哈希本身。
 * 同一张图重复导入算出同一个哈希，不存两份。以后同步按哈希比对，缺哪张传哪张。
 */
object PhotoHash {
    private val pattern = Regex("[0-9a-f]{64}")

    fun isValid(hash: String): Boolean = pattern.matches(hash)

    fun of(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    /** 分块读，不把整张图再复制一份进内存算哈希。 */
    fun of(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }
}

/** 解码前的降采样倍数和拍摄方向修正，纯计算，和 Android 解码分开方便单测。 */
object PhotoSizing {
    /**
     * BitmapFactory 的 inSampleSize，只取 2 的幂。
     * 按长边取最大的倍数，短边由解码器保底，后面再精确缩到目标。极端细长图也不会全尺寸解码。
     * 大图不整张解进内存，逐张处理时内存峰值可控。
     */
    fun sampleSize(srcWidth: Int, srcHeight: Int, targetWidth: Int, targetHeight: Int): Int {
        require(srcWidth > 0 && srcHeight > 0 && targetWidth > 0 && targetHeight > 0) {
            "图片尺寸必须为正数"
        }
        var sample = 1
        while (sample <= Int.MAX_VALUE / 2 &&
            max(srcWidth, srcHeight) / (sample * 2) >= max(targetWidth, targetHeight)
        ) {
            sample *= 2
        }
        return sample
    }
}

/** 拍摄方向修正：先转角度，再按需左右翻转。数值对应 EXIF Orientation。 */
data class PhotoOrientationTransform(
    val rotationDegrees: Int,
    val flipAfterRotate: Boolean,
) {
    /** 转 90 或 270 度时宽高互换，算目标尺寸前要先换过来。 */
    val swapsDimensions: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270
}

object PhotoOrientation {
    const val NORMAL = 1

    fun transformFor(exifOrientation: Int): PhotoOrientationTransform = when (exifOrientation) {
        2 -> PhotoOrientationTransform(0, flipAfterRotate = true)
        3 -> PhotoOrientationTransform(180, flipAfterRotate = false)
        4 -> PhotoOrientationTransform(180, flipAfterRotate = true)
        5 -> PhotoOrientationTransform(90, flipAfterRotate = true)
        6 -> PhotoOrientationTransform(90, flipAfterRotate = false)
        7 -> PhotoOrientationTransform(270, flipAfterRotate = true)
        8 -> PhotoOrientationTransform(270, flipAfterRotate = false)
        else -> PhotoOrientationTransform(0, flipAfterRotate = false)
    }
}
