package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.photo.PerceptualHash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/**
 * pHash 判定（Issue #337 片 1）：同图距离零、亮度与缩放变化
 * 仍近似、明显不同图不提示、无效采样返回空。阈值 6 是起始
 * 经验值，真实衣物样本未校准，只作提示不自动合并。
 */
class PerceptualHashTest {

    /** 合成衣物样图案：横条加竖块，结构明确。 */
    private fun pattern(width: Int, height: Int, brightness: Int = 0): IntArray =
        IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val base = when {
                y < height / 3 -> 200
                x < width / 2 -> 80
                else -> 140
            }
            val wave = (sin(x * 20.0 / width) * 20).toInt()
            (base + wave + brightness).coerceIn(0, 255)
        }

    @Test fun sameImageDistanceZero() {
        val gray = pattern(128, 128)
        val a = PerceptualHash.compute(gray, 128, 128)!!
        val b = PerceptualHash.compute(gray.copyOf(), 128, 128)!!
        assertEquals(0, PerceptualHash.hammingDistance(a, b))
        assertTrue(PerceptualHash.isNearDuplicate(a, b))
    }

    @Test fun brightnessShiftStaysNear() {
        val a = PerceptualHash.compute(pattern(128, 128), 128, 128)!!
        val b = PerceptualHash.compute(pattern(128, 128, brightness = 12), 128, 128)!!
        assertTrue(
            "距离 ${PerceptualHash.hammingDistance(a, b)}",
            PerceptualHash.isNearDuplicate(a, b),
        )
    }

    @Test fun resizedStaysNear() {
        val a = PerceptualHash.compute(pattern(256, 192), 256, 192)!!
        val b = PerceptualHash.compute(pattern(96, 72), 96, 72)!!
        assertTrue(
            "距离 ${PerceptualHash.hammingDistance(a, b)}",
            PerceptualHash.isNearDuplicate(a, b),
        )
    }

    @Test fun differentImageNotNear() {
        val a = PerceptualHash.compute(pattern(128, 128), 128, 128)!!
        val inverted = IntArray(128 * 128) { i ->
            val x = i % 128
            val y = i / 128
            if ((x / 16 + y / 16) % 2 == 0) 230 else 30
        }
        val b = PerceptualHash.compute(inverted, 128, 128)!!
        assertFalse(
            "距离 ${PerceptualHash.hammingDistance(a, b)}",
            PerceptualHash.isNearDuplicate(a, b),
        )
    }

    @Test fun invalidSampleReturnsNull() {
        assertNull(PerceptualHash.compute(IntArray(16), 4, 4))
        assertNull(PerceptualHash.compute(IntArray(10), 128, 128))
    }

    @Test fun nearestCandidatePicksClosest() {
        val a = PerceptualHash.compute(pattern(128, 128), 128, 128)!!
        val far = a xor (0xFFFFL shl 16)
        assertEquals(a, PerceptualHash.nearestCandidate(a, listOf(far, a)))
        assertNull(PerceptualHash.nearestCandidate(a, listOf(far)))
        assertNull(PerceptualHash.nearestCandidate(a, emptyList()))
    }
}
