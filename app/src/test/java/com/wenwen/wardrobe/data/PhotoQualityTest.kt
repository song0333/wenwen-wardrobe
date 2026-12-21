package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.photo.DecodedPhotoSample
import com.wenwen.wardrobe.data.photo.PhotoQualityChecker
import com.wenwen.wardrobe.data.photo.PhotoQualityIssueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 照片质检四类失败单测（Issue #336）：解码、尺寸硬拦截，
 * 亮度、模糊软提示可继续。合成灰度采样，不依赖 Android 解码。
 */
class PhotoQualityTest {
    private fun sample(
        width: Int = 1200,
        height: Int = 1600,
        grayWidth: Int = 96,
        grayHeight: Int = 128,
        gray: IntArray,
    ) = DecodedPhotoSample(width, height, grayWidth, grayHeight, gray)

    /** 棋盘格：边缘丰富、亮度居中，代表清楚的正常照片。 */
    private fun checkerboard(w: Int = 96, h: Int = 128, dark: Int = 60, light: Int = 190) =
        IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if ((x + y) % 2 == 0) dark else light
        }

    @Test
    fun `清楚且亮度正常的照片通过质检`() {
        val result = PhotoQualityChecker.check(sample(gray = checkerboard()))
        assertTrue(result.passed)
        assertTrue(result.canContinue)
        assertFalse(result.hardFailure)
    }

    @Test
    fun `解码失败硬拦截并明示换图`() {
        val nullResult = PhotoQualityChecker.check(null)
        assertTrue(nullResult.hardFailure)
        assertFalse(nullResult.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.UNDECODABLE),
            nullResult.issues.map { it.kind },
        )
        assertTrue(nullResult.issues.single().message.contains("换一张"))

        // 采样数据自相矛盾（灰度长度对不上）同样按解码失败处理。
        val broken = PhotoQualityChecker.check(
            sample(grayWidth = 96, grayHeight = 128, gray = IntArray(10) { 128 }),
        )
        assertEquals(
            listOf(PhotoQualityIssueKind.UNDECODABLE),
            broken.issues.map { it.kind },
        )
    }

    @Test
    fun `尺寸太小硬拦截且只报尺寸问题`() {
        val result = PhotoQualityChecker.check(
            sample(width = 200, height = 300, gray = checkerboard()),
        )
        assertTrue(result.hardFailure)
        assertFalse(result.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.TOO_SMALL),
            result.issues.map { it.kind },
        )
        assertTrue(result.issues.single().message.contains("换一张"))
    }

    @Test
    fun `短边刚好达到下限不拦截`() {
        val result = PhotoQualityChecker.check(
            sample(
                width = PhotoQualityChecker.MIN_SHORT_EDGE,
                height = 800,
                gray = checkerboard(),
            ),
        )
        assertFalse(result.hardFailure)
    }

    @Test
    fun `过暗只软提示可以继续`() {
        val result = PhotoQualityChecker.check(
            sample(gray = checkerboard(dark = 5, light = 45)),
        )
        assertFalse(result.hardFailure)
        assertTrue(result.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.BRIGHTNESS),
            result.issues.map { it.kind },
        )
        assertTrue(result.issues.single().message.contains("有点暗"))
        assertTrue(result.issues.single().message.contains("可以继续"))
    }

    @Test
    fun `过亮只软提示可以继续`() {
        val result = PhotoQualityChecker.check(
            sample(gray = checkerboard(dark = 225, light = 255)),
        )
        assertFalse(result.hardFailure)
        assertTrue(result.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.BRIGHTNESS),
            result.issues.map { it.kind },
        )
        assertTrue(result.issues.single().message.contains("有点亮"))
    }

    @Test
    fun `平滑渐变算可能模糊只软提示可以继续`() {
        // 横向平滑渐变：亮度居中但几乎没有边缘，模拟糊掉的照片。
        val w = 96
        val h = 128
        val gradient = IntArray(w * h) { i -> 90 + (i % w) * 70 / w }
        val result = PhotoQualityChecker.check(sample(gray = gradient))
        assertFalse(result.hardFailure)
        assertTrue(result.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.BLUR),
            result.issues.map { it.kind },
        )
        assertTrue(result.issues.single().message.contains("模糊"))
        assertTrue(result.issues.single().message.contains("可以继续"))
    }

    @Test
    fun `过暗又模糊两条软提示都报且仍可继续`() {
        val flat = IntArray(96 * 128) { 20 }
        val result = PhotoQualityChecker.check(sample(gray = flat))
        assertTrue(result.canContinue)
        assertEquals(
            listOf(PhotoQualityIssueKind.BRIGHTNESS, PhotoQualityIssueKind.BLUR),
            result.issues.map { it.kind },
        )
    }

    @Test
    fun `判定数值随结果返回供核对`() {
        val result = PhotoQualityChecker.check(sample(gray = checkerboard()))
        val mean = result.meanLuminance ?: error("应有平均亮度")
        assertTrue(mean in 120.0..130.0)
        val blur = result.blurScore ?: error("应有模糊分数")
        assertTrue(blur > PhotoQualityChecker.MIN_BLUR_SCORE)
    }

    @Test
    fun `短边255硬拦截`() {
        val result = PhotoQualityChecker.check(
            sample(width = 255, height = 800, gray = checkerboard()),
        )
        assertTrue(result.hardFailure)
        assertEquals(
            listOf(PhotoQualityIssueKind.TOO_SMALL),
            result.issues.map { it.kind },
        )
    }

    @Test
    fun `亮度恰在阈值上不报亮度问题`() {
        // 棋盘格 10/60 均值恰 35，210/260 不存在取 215/255 均值 235。
        val darkEdge = PhotoQualityChecker.check(
            sample(gray = checkerboard(dark = 10, light = 60)),
        )
        assertTrue(darkEdge.issues.none { it.kind == PhotoQualityIssueKind.BRIGHTNESS })
        val brightEdge = PhotoQualityChecker.check(
            sample(gray = checkerboard(dark = 215, light = 255)),
        )
        assertTrue(brightEdge.issues.none { it.kind == PhotoQualityIssueKind.BRIGHTNESS })
    }
}
