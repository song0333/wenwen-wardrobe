package com.wenwen.wardrobe.ui.match

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 搭配页手势正交纯判定（Issue #599）：槽位左右滑换一件、
 * 整页上下滑换一套、点按详情、双击锁定、长按扇形三项
 * 共用一个指针仲裁口径，本文件只放可单测的纯函数，
 * Compose 手势层只消费判定结果。
 *
 * 方向锁：累计位移超过 12dp 才定向，abs(dy) >= abs(dx)*1.3
 * 进整页纵向候选，其余归当前带横滑 Pager。整页触发：
 * 跟手位移达到 72dp，或快甩速度达到 800dp/s 且位移至少
 * 24dp；半拖松手回弹不执行。内容超高需滚动时慢拖归页面
 * 滚动，只认快甩换套（速度门槛同上）。12dp、1.3 与速度
 * 阈值是初值，真机校准归集中验证清单 #467。
 */
enum class MatchGestureDirection { UNDECIDED, HORIZONTAL, VERTICAL }

/** 方向锁判定：位移单位 dp，未超锁不定方向。 */
fun matchGestureDirection(
    dxDp: Float,
    dyDp: Float,
    lockDp: Float = 12f,
    verticalRatio: Float = 1.3f,
): MatchGestureDirection {
    if (!dxDp.isFinite() || !dyDp.isFinite()) {
        return MatchGestureDirection.UNDECIDED
    }
    if (hypot(dxDp, dyDp) <= lockDp) return MatchGestureDirection.UNDECIDED
    return if (abs(dyDp) >= abs(dxDp) * verticalRatio) {
        MatchGestureDirection.VERTICAL
    } else {
        MatchGestureDirection.HORIZONTAL
    }
}

/**
 * 整页换套触发判定：位移或快甩任一达标。scrollable 为
 * 内容超高需滚动时只认快甩，慢拖长距离归页面滚动不换套。
 */
fun matchShouldShuffle(
    offsetDp: Float,
    velocityDpPerSec: Float,
    scrollable: Boolean,
    triggerDp: Float = 72f,
    flingVelocityDpPerSec: Float = 800f,
    flingMinOffsetDp: Float = 24f,
): Boolean {
    val fling = abs(velocityDpPerSec) >= flingVelocityDpPerSec &&
        abs(offsetDp) >= flingMinOffsetDp &&
        // 快甩方向须与位移方向一致，甩回原位不误触发。
        velocityDpPerSec * offsetDp > 0f
    if (scrollable) return fling
    return abs(offsetDp) >= triggerDp || fling
}

/** 跟手预览位移：阻尼 0.5，钳制在正负触发位移 1.6 倍内防飞出屏。 */
fun matchPreviewOffsetDp(
    dragDp: Float,
    damping: Float = 0.5f,
    triggerDp: Float = 72f,
): Float = (dragDp * damping).coerceIn(-triggerDp * 1.6f, triggerDp * 1.6f)

/**
 * 快甩速度估算：取抬手前 100ms 窗口内首末采样位移差除以
 * 时间差，单位与输入一致（dp 与毫秒进、dp/s 出）。采样
 * 不足或时间差为零返回 0，不误触发。
 */
fun matchFlingVelocityDpPerSec(
    samples: List<Pair<Long, Float>>,
    windowMs: Long = 100L,
): Float {
    if (samples.size < 2) return 0f
    val last = samples.last()
    val first = samples.firstOrNull { last.first - it.first <= windowMs }
        ?: return 0f
    val dtMs = last.first - first.first
    if (dtMs <= 0L) return 0f
    return (last.second - first.second) * 1000f / dtMs
}
