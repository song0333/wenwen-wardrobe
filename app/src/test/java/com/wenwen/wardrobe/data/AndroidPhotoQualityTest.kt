package com.wenwen.wardrobe.data

import android.graphics.Bitmap
import android.graphics.Color
import com.wenwen.wardrobe.data.photo.PhotoQualityIssueKind
import com.wenwen.wardrobe.data.photo.inspectPhotoQuality
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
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

    @Test
    fun `EXIF旋转照片按转正尺寸判定且采样不变形`() {
        // 存的是 800x600 横图，EXIF 方向 6 表示转正后是 600x800 竖图，
        // 短边 600 不拦截；纹理棋盘格采样不变形，模糊分应明显高于阈值。
        val width = 800
        val height = 600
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
        val file = File.createTempFile("quality-exif", ".jpg")
        try {
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            bitmap.recycle()
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString(),
            )
            val plain = inspectPhotoQuality(file.readBytes())
            exif.saveAttributes()
            val result = inspectPhotoQuality(file.readBytes())
            assertTrue("issues=${result.issues}", result.passed)
            val blur = result.blurScore ?: error("应有模糊分数")
            assertTrue(blur > 12.0)
            // 同一张图带不带方向标记，采样像素应完全一致：
            // 亮度和模糊分相等，锁住采样不按转正宽高拉变形。
            assertEquals(plain.meanLuminance, result.meanLuminance)
            assertEquals(plain.blurScore, result.blurScore)
        } finally {
            file.delete()
        }
    }
}
