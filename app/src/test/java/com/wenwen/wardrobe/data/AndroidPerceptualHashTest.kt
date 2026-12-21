package com.wenwen.wardrobe.data

import android.graphics.Bitmap
import android.graphics.Color
import com.wenwen.wardrobe.data.photo.PerceptualHash
import com.wenwen.wardrobe.data.photo.perceptualHashOf
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android pHash 采样真解码（Issue #337）：同图同哈希、缩放近似、
 * 坏字节返回空不拦录入。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AndroidPerceptualHashTest {

    private fun patternPng(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val base = when {
                    y < height / 3 -> 200
                    x < width / 2 -> 80
                    else -> 140
                }
                val v = (base + x * 40 / width + y * 20 / height)
                    .coerceIn(0, 255)
                bitmap.setPixel(x, y, Color.rgb(v, v, v))
            }
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    @Test fun sameBytesSameHash() {
        val bytes = patternPng(256, 192)
        val a = perceptualHashOf(bytes)
        val b = perceptualHashOf(bytes.copyOf())
        assertNotNull(a)
        assertEquals(a, b)
    }

    @Test fun scaledImageStaysNear() {
        val a = perceptualHashOf(patternPng(256, 192))!!
        val b = perceptualHashOf(patternPng(128, 96))!!
        assertTrue(
            "距离 ${PerceptualHash.hammingDistance(a, b)}",
            PerceptualHash.isNearDuplicate(a, b),
        )
    }

    @Test fun badBytesReturnNull() {
        assertNull(perceptualHashOf(byteArrayOf(1, 2, 3)))
        assertNull(perceptualHashOf(ByteArray(0)))
    }
}
