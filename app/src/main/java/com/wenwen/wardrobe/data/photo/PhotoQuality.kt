package com.wenwen.wardrobe.data.photo

import kotlin.math.min

/**
 * 照片质检前置（Issue #336）：录入识别之前先看照片本身能不能用，
 * 只判解码、尺寸、亮度、模糊四类，不判衣服是什么，
 * 不把质检结果当 AI 识别结果，也不自动删图。
 *
 * 分两档：解码失败和尺寸太小是硬拦截，识别前挡下并明示换图；
 * 过暗、过亮、可能模糊是软提示，朋友可以继续录入，也可以换一张。
 * 黑色衣服、纯色布料、夜景都可能触发软提示，所以软提示永不拦截。
 *
 * 本文件是纯逻辑，不依赖 Android，JVM 单测直接构造灰度采样验证。
 * Android 侧采样解码在 AndroidPhotoQuality.kt。
 */
enum class PhotoQualityIssueKind {
    /** 解码失败：照片打不开。硬拦截。 */
    UNDECODABLE,

    /** 尺寸太小：识别看不清。硬拦截。 */
    TOO_SMALL,

    /** 亮度异常：过暗或过亮。软提示，可继续。 */
    BRIGHTNESS,

    /** 可能模糊。软提示，可继续。 */
    BLUR,
}

/** 一条质检问题。message 是给朋友看的日常话，hard 为真表示识别前拦截。 */
data class PhotoQualityIssue(
    val kind: PhotoQualityIssueKind,
    val message: String,
    val hard: Boolean,
)

/**
 * 一次采样解码的结果，喂给纯逻辑判定。
 *
 * width、height 是转正后的原图尺寸；gray 是降采样后的灰度像素，
 * 每项 0 到 255，行优先，长度等于 grayWidth 乘 grayHeight。
 * Android 侧把灰度长边采样到约 128 像素，模糊阈值按这个尺度校准。
 */
data class DecodedPhotoSample(
    val width: Int,
    val height: Int,
    val grayWidth: Int,
    val grayHeight: Int,
    val gray: IntArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedPhotoSample) return false
        return width == other.width && height == other.height &&
            grayWidth == other.grayWidth && grayHeight == other.grayHeight &&
            gray.contentEquals(other.gray)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + grayWidth
        result = 31 * result + grayHeight
        result = 31 * result + gray.contentHashCode()
        return result
    }
}

/**
 * 质检结论。issues 按硬拦截在前、软提示在后排。
 * meanLuminance 和 blurScore 是判定依据数值，采样无效时为 null，
 * 界面不展示分数，只展示 issues 的日常话。
 */
data class PhotoQualityResult(
    val issues: List<PhotoQualityIssue>,
    val meanLuminance: Double? = null,
    val blurScore: Double? = null,
) {
    /** 没有任何问题。 */
    val passed: Boolean get() = issues.isEmpty()

    /** 有硬拦截问题，识别前挡下，只能换图。 */
    val hardFailure: Boolean get() = issues.any { it.hard }

    /** 没有硬拦截：通过，或只有软提示可以继续录入。 */
    val canContinue: Boolean get() = !hardFailure
}

object PhotoQualityChecker {
    /** 转正后短边下限，低于这个数识别基本看不清，硬拦截。 */
    const val MIN_SHORT_EDGE = 256

    /** 平均亮度低于这个数算过暗，软提示。 */
    const val MIN_MEAN_LUMINANCE = 35.0

    /** 平均亮度高于这个数算过亮，软提示。 */
    const val MAX_MEAN_LUMINANCE = 235.0

    /**
     * 模糊阈值：灰度长边约 128 像素时 Laplacian 方差低于这个数算可能模糊。
     * 纯色布料本身纹理少，方差天然低，所以只作软提示，阈值取低减少打扰。
     */
    const val MIN_BLUR_SCORE = 12.0

    /** 解码失败的结论。Android 侧解不出尺寸或像素时用这个。 */
    fun undecodable(): PhotoQualityResult = PhotoQualityResult(
        issues = listOf(
            PhotoQualityIssue(
                kind = PhotoQualityIssueKind.UNDECODABLE,
                message = "这张照片打不开，换一张试试",
                hard = true,
            ),
        ),
    )

    /**
     * 判定一张采样后的照片。sample 为空或采样数据自相矛盾时按解码失败处理。
     * 尺寸太小只报尺寸问题，不再叠加亮度模糊，避免一次甩一堆提示。
     */
    fun check(sample: DecodedPhotoSample?): PhotoQualityResult {
        if (sample == null || !sample.isValid()) return undecodable()
        if (min(sample.width, sample.height) < MIN_SHORT_EDGE) {
            return PhotoQualityResult(
                issues = listOf(
                    PhotoQualityIssue(
                        kind = PhotoQualityIssueKind.TOO_SMALL,
                        message = "这张照片太小了，看不清衣服，换一张大一点的试试",
                        hard = true,
                    ),
                ),
            )
        }
        val mean = sample.gray.average()
        val blur = laplacianVariance(sample.gray, sample.grayWidth, sample.grayHeight)
        val issues = mutableListOf<PhotoQualityIssue>()
        when {
            mean < MIN_MEAN_LUMINANCE -> issues += PhotoQualityIssue(
                kind = PhotoQualityIssueKind.BRIGHTNESS,
                message = "这张照片有点暗，可能看不清颜色和细节，可以继续，也可以换一张亮一点的",
                hard = false,
            )
            mean > MAX_MEAN_LUMINANCE -> issues += PhotoQualityIssue(
                kind = PhotoQualityIssueKind.BRIGHTNESS,
                message = "这张照片有点亮，可能看不清颜色和细节，可以继续，也可以换一张",
                hard = false,
            )
        }
        if (blur != null && blur < MIN_BLUR_SCORE) {
            issues += PhotoQualityIssue(
                kind = PhotoQualityIssueKind.BLUR,
                message = "这张照片可能有点模糊，可以继续，也可以换一张清楚一点的",
                hard = false,
            )
        }
        return PhotoQualityResult(issues = issues, meanLuminance = mean, blurScore = blur)
    }

    private fun DecodedPhotoSample.isValid(): Boolean =
        width > 0 && height > 0 && grayWidth > 0 && grayHeight > 0 &&
            gray.size == grayWidth * grayHeight &&
            gray.all { it in 0..255 }

    /**
     * Laplacian 方差：每个内部像素算上下左右四邻与中心四倍之差，
     * 方差越大边缘越丰富、照片越清楚。采样太小算不出时返回 null，不误报模糊。
     */
    internal fun laplacianVariance(gray: IntArray, width: Int, height: Int): Double? {
        if (width < 3 || height < 3) return null
        var count = 0
        var sum = 0.0
        var sumSquares = 0.0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val i = y * width + x
                val laplacian = gray[i - width] + gray[i + width] +
                    gray[i - 1] + gray[i + 1] - 4 * gray[i]
                count++
                sum += laplacian
                sumSquares += laplacian.toDouble() * laplacian
            }
        }
        if (count == 0) return null
        val mean = sum / count
        return sumSquares / count - mean * mean
    }
}
