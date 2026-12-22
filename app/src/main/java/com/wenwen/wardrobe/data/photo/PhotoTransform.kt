package com.wenwen.wardrobe.data.photo

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 照片裁剪旋转规格（Issue #338）。坐标约定固定如下，预览与导出共用：
 *
 * - 旋转为顺时针四分之一圈数 [rotationQuarterTurns]（0..3），与 Compose
 *   `graphicsLayer.rotationZ = turns * 90f`、Bitmap `Matrix.setRotate(turns * 90f)`
 *   同向。转 90/270 度时旋转后宽高互换。
 * - 取景框比例 [aspectWidth]:[aspectHeight]（如 3:4）。旋转后的图片以
 *   cover 方式盖满取景框，[zoom] 是 cover 基础缩放之上的倍数（1..4）。
 * - [panX]/[panY] 是图片中心相对取景框中心的偏移，单位分别是取景框
 *   宽和高的分数；正值表示图片向右/向下移，取景框看到图片更靠左/上的
 *   区域。偏移被 [clamped] 钳制到图片仍盖满取景框的范围，不露空边。
 *
 * 导出时先在旋转坐标系算取景框对应的矩形，再逆映射回原图坐标，
 * 取整向外扩（左上 floor、右下 ceil）后钳制在图内，至少 1 像素。
 */
data class PhotoEditSpec(
    val rotationQuarterTurns: Int = 0,
    val aspectWidth: Int = 3,
    val aspectHeight: Int = 4,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
) {
    init {
        require(rotationQuarterTurns in 0..3) { "旋转只能是 0..3 个四分之一圈" }
        require(aspectWidth > 0 && aspectHeight > 0) { "取景框比例必须为正数" }
        require(zoom.isFinite() && panX.isFinite() && panY.isFinite()) {
            "缩放和平移必须是有限数"
        }
    }

    /** 取景框宽高比（宽/高）。 */
    val frameAspect: Float get() = aspectWidth.toFloat() / aspectHeight.toFloat()

    /** 旋转后图片宽高。 */
    fun rotatedSize(srcWidth: Int, srcHeight: Int): Pair<Int, Int> =
        if (rotationQuarterTurns % 2 == 1) srcHeight to srcWidth
        else srcWidth to srcHeight

    /**
     * cover 基础缩放：取景框宽归一为 1、高为 1/frameAspect 时，
     * 旋转后图片盖满取景框所需的每像素显示尺寸。
     */
    fun coverScale(srcWidth: Int, srcHeight: Int): Float {
        val (rw, rh) = rotatedSize(srcWidth, srcHeight)
        return max(1f / rw, (1f / frameAspect) / rh)
    }

    /** 把 zoom 钳到 1..4、pan 钳到图片盖满取景框的范围。 */
    fun clamped(srcWidth: Int, srcHeight: Int): PhotoEditSpec {
        require(srcWidth > 0 && srcHeight > 0) { "图片尺寸必须为正数" }
        val zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val (rw, rh) = rotatedSize(srcWidth, srcHeight)
        val scale = coverScale(srcWidth, srcHeight) * zoom
        val frameHeight = 1f / frameAspect
        val maxPanX = max(0f, (rw * scale - 1f) / 2f)
        val maxPanY = max(0f, (rh * scale - frameHeight) / 2f) / frameHeight
        return copy(
            zoom = zoom,
            panX = panX.coerceIn(-maxPanX, maxPanX),
            panY = panY.coerceIn(-maxPanY, maxPanY),
        )
    }

    /** 是否等于原图整幅（不旋转、裁剪矩形即整图），恒等变换不生成新照片。 */
    fun isIdentityFor(srcWidth: Int, srcHeight: Int): Boolean =
        rotationQuarterTurns == 0 &&
            cropRectInOriginal(srcWidth, srcHeight) ==
            PhotoCropRect(0, 0, srcWidth, srcHeight)

    /**
     * 取景框在原图坐标系的裁剪矩形。先在旋转坐标系按 cover 缩放算框内
     * 矩形（浮点），逆映射回原图坐标后向外取整并钳制在图内。
     */
    fun cropRectInOriginal(srcWidth: Int, srcHeight: Int): PhotoCropRect {
        val spec = clamped(srcWidth, srcHeight)
        val (rw, rh) = spec.rotatedSize(srcWidth, srcHeight)
        val scale = spec.coverScale(srcWidth, srcHeight) * spec.zoom
        val frameHeight = 1f / spec.frameAspect
        // 取景框左上在旋转坐标系的位置：图片中心与框中心偏移 pan。
        val leftR = rw / 2f - (0.5f + spec.panX) / scale
        val topR = rh / 2f - (frameHeight / 2f + spec.panY * frameHeight) / scale
        val widthR = 1f / scale
        val heightR = frameHeight / scale
        // 逆映射回原图坐标（旋转为顺时针）：
        // 90 度：原图 (x,y) -> 旋转 (H-y, x)；270 度：原图 (x,y) -> 旋转 (y, W-x)。
        val (left, top, width, height) = when (spec.rotationQuarterTurns) {
            0 -> RectF(leftR, topR, widthR, heightR)
            1 -> RectF(topR, srcHeight - (leftR + widthR), heightR, widthR)
            2 -> RectF(
                srcWidth - (leftR + widthR),
                srcHeight - (topR + heightR),
                widthR,
                heightR,
            )
            else -> RectF(srcWidth - (topR + heightR), leftR, heightR, widthR)
        }
        val x0 = floor(left).toInt().coerceIn(0, srcWidth - 1)
        val y0 = floor(top).toInt().coerceIn(0, srcHeight - 1)
        val x1 = kotlin.math.ceil(left + width).toInt().coerceIn(x0 + 1, srcWidth)
        val y1 = kotlin.math.ceil(top + height).toInt().coerceIn(y0 + 1, srcHeight)
        return PhotoCropRect(x0, y0, x1 - x0, y1 - y0)
    }

    private data class RectF(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
    )

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f
    }
}

/** 原图坐标系裁剪矩形，宽高至少 1 像素。 */
data class PhotoCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
) {
    init {
        require(left >= 0 && top >= 0 && width > 0 && height > 0) {
            "裁剪矩形必须在图内且宽高为正"
        }
    }

    /** 旋转后输出宽高（转 90/270 度互换）。 */
    fun outputSize(rotationQuarterTurns: Int): Pair<Int, Int> =
        if (rotationQuarterTurns % 2 == 1) height to width else width to height

    /** 矩形是否完整落在给定图片内。 */
    fun fitsIn(srcWidth: Int, srcHeight: Int): Boolean =
        left + width <= min(srcWidth, Int.MAX_VALUE) &&
            top + height <= srcHeight
}
