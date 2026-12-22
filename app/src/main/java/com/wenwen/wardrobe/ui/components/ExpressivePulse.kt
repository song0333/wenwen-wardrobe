package com.wenwen.wardrobe.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlinx.coroutines.delay

/**
 * Expressive 关键动作轻弹（Issue #348）：锁定、喜欢、确认成功
 * 共用。只动缩放，不位移不旋转；弹簧经 WenwenMotion 令牌层
 * 取用（expressive defaultSpatial 档，springFeedback 0.7/400）。
 *
 * 首帧与恢复不弹：active 初值只登记不触发，状态真正翻转才弹，
 * 外部刷新同值不重弹。pulseOnActivateOnly 为真时只在变为
 * 激活（喜欢、确认）时弹，取消不弹。连点时新动画接管旧动画，
 * 不排队、不挡业务动作。减少动效时恒为 1：初始开启不缩放，
 * 动画中开启立即取消并归一，不停在半途也不瞬间放大。
 */
@Composable
fun rememberExpressivePulseScale(
    active: Boolean,
    peak: Float,
    reduceMotion: Boolean,
    pulseOnActivateOnly: Boolean = false,
): Float {
    // 首帧/恢复不弹：已见状态登记初值；只有 active 真翻转才
    // 从峰值弹簧回 1。减少动效开关单独翻转（开或关）不重弹，
    // 动画中开减少动效立即静态归一；只激活时弹的取消方向
    // 恒从 1 起。
    val seenActive = remember { booleanArrayOf(active) }
    val flipped = active != seenActive[0]
    val scale = remember(active, reduceMotion) {
        Animatable(
            if (!flipped || reduceMotion ||
                (pulseOnActivateOnly && !active)
            ) {
                1f
            } else {
                peak
            },
        )
    }
    androidx.compose.runtime.SideEffect { seenActive[0] = active }
    LaunchedEffect(scale) {
        if (scale.value != 1f) {
            scale.animateTo(
                1f,
                animationSpec = WenwenMotion.expressiveFeedbackSpec(
                    reduceMotion = false,
                ),
            )
        }
    }
    return if (reduceMotion) 1f else scale.value
}

/**
 * 卡片入场错开淡入（Issue #348）：单张 durationStandard 标准
 * 缓出，相邻错开 cardStagger，只动透明度不位移。animate 为
 * 假（返回页面、非首次出现）或减少动效时直接全显，不重播。
 */
@Composable
fun rememberStaggeredEntranceAlpha(
    index: Int,
    animate: Boolean,
    reduceMotion: Boolean,
): Float {
    val alpha = remember { Animatable(if (animate && !reduceMotion) 0f else 1f) }
    LaunchedEffect(animate, reduceMotion) {
        if (!animate || reduceMotion) {
            alpha.snapTo(1f)
        } else {
            delay(index * WenwenTokens.Motion.cardStagger.toLong())
            alpha.animateTo(
                1f,
                animationSpec = WenwenMotion.cardEntranceSpec(reduceMotion = false),
            )
        }
    }
    return if (reduceMotion || !animate) 1f else alpha.value
}
