package com.wenwen.wardrobe.data.photo

import kotlin.math.PI
import kotlin.math.cos

/**
 * 近似图感知哈希（Issue #337 片 1）：32x32 灰度做 DCT，取低频
 * 8x8 系数与中位数比较得 64 位 pHash。只用于疑似相近提示，
 * 不自动去重、不自动合并、不覆盖旧单品。完全相同仍以源字节
 * SHA-256 判定并复用三档图。
 *
 * 阈值汉明距离不大于 6 为起始经验值，真实衣物样本误报漏报
 * 未校准，界面只提示可能同一件，由朋友选继续或跳过。
 */
object PerceptualHash {

    /** 采样边长，DCT 输入固定 32x32。 */
    const val SAMPLE_SIZE = 32

    /** 低频边长，64 位哈希。 */
    const val LOW_FREQ_SIZE = 8

    /** 近似提示阈值：汉明距离不大于此值提示可能同一件。 */
    const val NEAR_DUPLICATE_MAX_DISTANCE = 6

    /**
     * 灰度采样算 pHash。gray 长度必须是 width*height，
     * 内部按面积平均缩到 32x32，尺寸太小返回 null。
     */
    fun compute(gray: IntArray, width: Int, height: Int): Long? {
        if (width < LOW_FREQ_SIZE || height < LOW_FREQ_SIZE) return null
        if (gray.size < width * height) return null
        val small = resizeGray(gray, width, height, SAMPLE_SIZE, SAMPLE_SIZE)
        val dct = dct2d(small)
        val low = DoubleArray(LOW_FREQ_SIZE * LOW_FREQ_SIZE)
        for (y in 0 until LOW_FREQ_SIZE) {
            for (x in 0 until LOW_FREQ_SIZE) {
                low[y * LOW_FREQ_SIZE + x] = dct[y * SAMPLE_SIZE + x]
            }
        }
        // 中位数不含直流分量，避免整体亮度主导。
        val sorted = low.copyOfRange(1, low.size).sortedArray()
        val median = sorted[sorted.size / 2]
        var hash = 0L
        for (i in low.indices) {
            if (low[i] > median) hash = hash or (1L shl i)
        }
        return hash
    }

    /** 两哈希汉明距离，不同位数。 */
    fun hammingDistance(a: Long, b: Long): Int =
        java.lang.Long.bitCount(a xor b)

    /** 是否近似到值得提示，完全相同哈希距离为零也算近似候选。 */
    fun isNearDuplicate(a: Long, b: Long): Boolean =
        hammingDistance(a, b) <= NEAR_DUPLICATE_MAX_DISTANCE

    /**
     * 从已有哈希里找最近的近似候选，没有返回 null。
     * 只给提示定位，不做合并决定。
     */
    fun nearestCandidate(hash: Long, existing: Collection<Long>): Long? =
        existing
            .map { it to hammingDistance(hash, it) }
            .filter { it.second <= NEAR_DUPLICATE_MAX_DISTANCE }
            .minByOrNull { it.second }
            ?.first

    /** 面积平均缩放灰度，放大缩小时都按源像素覆盖权重算。 */
    internal fun resizeGray(
        gray: IntArray,
        width: Int,
        height: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): DoubleArray {
        val out = DoubleArray(targetWidth * targetHeight)
        for (ty in 0 until targetHeight) {
            val y0 = ty * height / targetHeight
            val y1 = maxOf(y0 + 1, (ty + 1) * height / targetHeight)
            for (tx in 0 until targetWidth) {
                val x0 = tx * width / targetWidth
                val x1 = maxOf(x0 + 1, (tx + 1) * width / targetWidth)
                var sum = 0L
                var count = 0
                for (y in y0 until minOf(y1, height)) {
                    for (x in x0 until minOf(x1, width)) {
                        sum += gray[y * width + x]
                        count++
                    }
                }
                out[ty * targetWidth + tx] =
                    if (count == 0) 0.0 else sum.toDouble() / count
            }
        }
        return out
    }

    private fun dct2d(input: DoubleArray): DoubleArray {
        val n = SAMPLE_SIZE
        val tmp = DoubleArray(n * n)
        val out = DoubleArray(n * n)
        for (y in 0 until n) {
            for (u in 0 until n) {
                var sum = 0.0
                for (x in 0 until n) {
                    sum += input[y * n + x] *
                        cos((2 * x + 1) * u * PI / (2 * n))
                }
                tmp[y * n + u] = sum
            }
        }
        for (x in 0 until n) {
            for (v in 0 until n) {
                var sum = 0.0
                for (y in 0 until n) {
                    sum += tmp[y * n + x] *
                        cos((2 * y + 1) * v * PI / (2 * n))
                }
                out[v * n + x] = sum
            }
        }
        return out
    }
}
