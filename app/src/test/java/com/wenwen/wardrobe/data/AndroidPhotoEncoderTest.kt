package com.wenwen.wardrobe.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.wenwen.wardrobe.data.photo.AndroidPhotoEncoder
import com.wenwen.wardrobe.data.photo.PhotoImportException
import com.wenwen.wardrobe.data.photo.PhotoTier
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 真解码真压缩：验证三档 WebP 尺寸、文件头和小图不放大，抠图档保留透明。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AndroidPhotoEncoderTest {
    private val encoder = AndroidPhotoEncoder()

    private fun pngBytes(width: Int, height: Int, color: Int = Color.rgb(180, 120, 90)): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    private fun decodeBounds(bytes: ByteArray): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return options.outWidth to options.outHeight
    }

    private fun assertWebP(bytes: ByteArray) {
        assertTrue(bytes.size > 12)
        assertEquals("RIFF", String(bytes.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WEBP", String(bytes.copyOfRange(8, 12), Charsets.US_ASCII))
    }

    @Test
    fun `大图压成三档WebP尺寸正确`() {
        val source = pngBytes(3200, 1600)
        val main = encoder.encode(source, PhotoTier.MAIN)
        val list = encoder.encode(source, PhotoTier.LIST)
        val thumb = encoder.encode(source, PhotoTier.THUMB)

        assertWebP(main)
        assertWebP(list)
        assertWebP(thumb)
        assertEquals(1600 to 800, decodeBounds(main))
        assertEquals(600 to 300, decodeBounds(list))
        assertEquals(200 to 100, decodeBounds(thumb))
        assertTrue(main.size > thumb.size)
    }

    @Test
    fun `小图不放大`() {
        val encoded = encoder.encode(pngBytes(320, 240), PhotoTier.MAIN)
        assertWebP(encoded)
        assertEquals(320 to 240, decodeBounds(encoded))
    }

    @Test
    fun `抠图档保留透明通道`() {
        val bitmap = Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        for (x in 600 until 1800) {
            for (y in 300 until 900) bitmap.setPixel(x, y, Color.rgb(200, 80, 80))
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()

        val encoded = encoder.encode(out.toByteArray(), PhotoTier.CUTOUT)
        assertWebP(encoded)
        assertEquals(1200 to 600, decodeBounds(encoded))
        val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size)
        assertEquals(0, Color.alpha(decoded.getPixel(10, 10)))
        assertTrue(Color.alpha(decoded.getPixel(600, 300)) > 200)
        decoded.recycle()
    }

    @Test
    fun `打不开的照片报分类错误`() {
        assertThrows(PhotoImportException.Undecodable::class.java) {
            encoder.encode("not-an-image".toByteArray(), PhotoTier.MAIN)
        }
    }
}
