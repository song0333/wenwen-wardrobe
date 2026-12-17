package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoOrientation
import com.wenwen.wardrobe.data.photo.PhotoSizing
import com.wenwen.wardrobe.data.photo.PhotoTier
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM 测试，不走 Robolectric，覆盖率能如实统计。 */
class PhotoTierTest {
    @Test
    fun `三档尺寸和质量按定版规格`() {
        assertEquals(1600, PhotoTier.MAIN.maxLongEdge)
        assertEquals(85, PhotoTier.MAIN.quality)
        assertEquals(600, PhotoTier.LIST.maxLongEdge)
        assertEquals(80, PhotoTier.LIST.quality)
        assertEquals(200, PhotoTier.THUMB.maxLongEdge)
        assertEquals(75, PhotoTier.THUMB.quality)
        assertEquals(listOf(PhotoTier.MAIN, PhotoTier.LIST, PhotoTier.THUMB), PhotoTier.REQUIRED)
    }

    @Test
    fun `抠图档长边1200质量85保留透明`() {
        assertEquals(1200, PhotoTier.CUTOUT.maxLongEdge)
        assertEquals(85, PhotoTier.CUTOUT.quality)
        assertTrue(PhotoTier.CUTOUT.preservesAlpha)
        assertFalse(PhotoTier.MAIN.preservesAlpha)
        assertFalse(PhotoTier.REQUIRED.contains(PhotoTier.CUTOUT))
    }

    @Test
    fun `横图按长边等比缩小`() {
        assertEquals(1600 to 800, PhotoTier.MAIN.scaledSize(4000, 2000))
        assertEquals(600 to 300, PhotoTier.LIST.scaledSize(4000, 2000))
        assertEquals(200 to 100, PhotoTier.THUMB.scaledSize(4000, 2000))
        assertEquals(1200 to 600, PhotoTier.CUTOUT.scaledSize(4000, 2000))
    }

    @Test
    fun `竖图和方图按长边缩小`() {
        assertEquals(800 to 1600, PhotoTier.MAIN.scaledSize(2000, 4000))
        assertEquals(600 to 600, PhotoTier.LIST.scaledSize(3000, 3000))
    }

    @Test
    fun `小图不放大`() {
        assertEquals(800 to 600, PhotoTier.MAIN.scaledSize(800, 600))
        assertEquals(1600 to 900, PhotoTier.MAIN.scaledSize(1600, 900))
        assertEquals(150 to 100, PhotoTier.THUMB.scaledSize(150, 100))
    }

    @Test
    fun `极端长宽比短边至少一像素`() {
        assertEquals(1600 to 1, PhotoTier.MAIN.scaledSize(100_000, 10))
        assertEquals(1 to 200, PhotoTier.THUMB.scaledSize(10, 100_000))
    }

    @Test
    fun `尺寸不合法直接拦下`() {
        assertThrows(IllegalArgumentException::class.java) { PhotoTier.MAIN.scaledSize(0, 100) }
        assertThrows(IllegalArgumentException::class.java) { PhotoTier.MAIN.scaledSize(100, -1) }
        assertThrows(IllegalArgumentException::class.java) {
            PhotoSizing.sampleSize(0, 100, 50, 50)
        }
    }

    @Test
    fun `哈希是内容SHA256且流式一致`() {
        // SHA-256("abc") 的已知值
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(expected, PhotoHash.of("abc".toByteArray()))
        assertEquals(expected, PhotoHash.of(ByteArrayInputStream("abc".toByteArray())))
        assertTrue(PhotoHash.isValid(expected))
        assertFalse(PhotoHash.isValid("a3f9c1"))
        assertFalse(PhotoHash.isValid(expected.uppercase()))
        assertFalse(PhotoHash.isValid("../$expected"))
    }

    @Test
    fun `文件名是哈希加档位后缀`() {
        val hash = PhotoHash.of("abc".toByteArray())
        assertEquals("$hash-main.webp", PhotoTier.MAIN.fileName(hash))
        assertEquals("$hash-list.webp", PhotoTier.LIST.fileName(hash))
        assertEquals("$hash-thumb.webp", PhotoTier.THUMB.fileName(hash))
        assertEquals("$hash-cutout.webp", PhotoTier.CUTOUT.fileName(hash))
        assertThrows(IllegalArgumentException::class.java) {
            PhotoTier.MAIN.fileName("../../etc/passwd")
        }
    }

    @Test
    fun `降采样取不小于目标的最大二的幂`() {
        assertEquals(2, PhotoSizing.sampleSize(4000, 2000, 1600, 800))
        assertEquals(4, PhotoSizing.sampleSize(4000, 2000, 600, 300))
        assertEquals(16, PhotoSizing.sampleSize(4000, 2000, 200, 100))
        assertEquals(1, PhotoSizing.sampleSize(800, 600, 800, 600))
        assertEquals(1, PhotoSizing.sampleSize(1600, 800, 1600, 800))
        assertTrue(PhotoSizing.sampleSize(100000, 1, 1600, 1) > 1)
    }

    @Test
    fun `拍摄方向八种修正`() {
        val cases = mapOf(
            1 to (0 to false),
            2 to (0 to true),
            3 to (180 to false),
            4 to (180 to true),
            5 to (90 to true),
            6 to (90 to false),
            7 to (270 to true),
            8 to (270 to false),
            0 to (0 to false),
            99 to (0 to false),
        )
        cases.forEach { (orientation, expected) ->
            val transform = PhotoOrientation.transformFor(orientation)
            assertEquals("orientation=$orientation", expected.first, transform.rotationDegrees)
            assertEquals("orientation=$orientation", expected.second, transform.flipAfterRotate)
        }
        assertTrue(PhotoOrientation.transformFor(6).swapsDimensions)
        assertTrue(PhotoOrientation.transformFor(8).swapsDimensions)
        assertFalse(PhotoOrientation.transformFor(3).swapsDimensions)
    }
}
