package com.wenwen.wardrobe.data

import android.graphics.Bitmap
import android.graphics.Color
import com.wenwen.wardrobe.data.photo.PhotoQualityIssueKind
import com.wenwen.wardrobe.data.photo.inspectPhotoQuality
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android 质检采样真解码测试（Issue #336）：坏字节、太小、过暗、
 * 清楚正常图各一张，确认采样接线和纯逻辑判定对得上。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AndroidPhotoQualityTest {
    private fun pngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun solidPng(width: Int, height: Int, color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return pngBytes(bitmap)
    }

    @Test
    fun `坏字节报解码失败硬拦截`() {
        val result = inspectPhotoQuality(byteArrayOf(1, 2, 3, 4, 5))
        assertTrue(result.hardFailure)
        assertEquals(
            listOf(PhotoQualityIssueKind.UNDECODABLE),
            result.issues.map { it.kind },
        )
    }

    @Test
    fun `空字节报解码失败硬拦截`() {
        val result = inspectPhotoQuality(ByteArray(0))
        assertTrue(result.hardFailure)
        assertEquals(
            listOf(PhotoQualityIssueKind.UNDECODABLE),
            result.issues.map { it.kind },
        )
    }

    @Test
    fun `太小的图硬拦截`() {
        val result = inspectPhotoQuality(solidPng(120, 160, Color.rgb(180, 120, 90)))
        assertTrue(result.hardFailure)
        assertEquals(
            listOf(PhotoQualityIssueKind.TOO_SMALL),
            result.issues.map { it.kind },
        )
    }

    @Test
    fun `大而过暗的图只软提示`() {
        val result = inspectPhotoQuality(solidPng(600, 800, Color.rgb(10, 10, 10)))
        assertTrue(result.canContinue)
        assertTrue(result.issues.any { it.kind == PhotoQualityIssueKind.BRIGHTNESS })
    }

    @Test
    fun `清楚的纹理图通过质检`() {
        val width = 600
        val height = 800
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            if (((x / 8) + (y / 8)) % 2 == 0) {
                Color.rgb(70, 70, 70)
            } else {
                Color.rgb(190, 190, 190)
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        val result = inspectPhotoQuality(pngBytes(bitmap))
        assertTrue("issues=${result.issues}", result.passed)
    }
}
