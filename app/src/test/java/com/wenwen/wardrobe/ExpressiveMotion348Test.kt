package com.wenwen.wardrobe

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.components.rememberExpressivePulseScale
import com.wenwen.wardrobe.ui.components.rememberStaggeredEntranceAlpha
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Expressive 关键动效与减少动效（Issue #348）：锁定/喜欢/确认
 * 轻弹走 expressive 弹簧令牌、卡片入场错开淡入、减少动效
 * 恒静态（缩放恒 1、无位移旋转由调用方 graphicsLayer 保证，
 * 洗牌与今日拖动减少动效不画位移）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ExpressiveMotion348Test {
    @get:Rule val composeRule = createComposeRule()

    @Test fun cardEntranceSpecUsesStandardToken() {
        val spec = WenwenMotion.cardEntranceSpec(reduceMotion = false)
        assertTrue(spec is TweenSpec<*>)
        spec as TweenSpec<Float>
        assertEquals(WenwenTokens.Motion.durationStandard, spec.durationMillis)
        assertEquals(WenwenTokens.Motion.easingStandard, spec.easing)
        assertTrue(WenwenMotion.cardEntranceSpec(reduceMotion = true) is SnapSpec<*>)
        assertEquals(40, WenwenTokens.Motion.cardStagger)
        assertEquals(1.15f, WenwenTokens.Motion.expressivePeakIcon, 0.001f)
        assertEquals(1.03f, WenwenTokens.Motion.expressivePeakButton, 0.001f)
    }

    @Test fun pulseScalesOnToggleAndSettlesToOne() {
        var scale = -1f
        var maxScale = 0f
        composeRule.setContent {
            WenwenWardrobeTheme {
                var active by remember { mutableStateOf(false) }
                scale = rememberExpressivePulseScale(
                    active = active,
                    peak = WenwenTokens.Motion.expressivePeakIcon,
                    reduceMotion = false,
                )
                SideEffect { if (scale > maxScale) maxScale = scale }
                Box(Modifier.fillMaxSize().clickable { active = !active }
                    .semantics { contentDescription = "toggle" }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    })
            }
        }
        composeRule.waitForIdle()
        assertEquals("首帧不弹", 1f, scale, 0.001f)
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        println("MOTION_348 pulse afterToggle scale=$scale")
        composeRule.waitForIdle()
        
        composeRule.waitForIdle()
        
        println("MOTION_348 pulse maxScale=$maxScale")
        assertTrue("中间帧应放大中，max=$maxScale scale=$scale", maxScale > 1.02f)
        composeRule.waitForIdle()
        assertEquals("终帧精确归一", 1f, scale, 0.01f)
    }

    @Test fun pulseReduceMotionStaysOneAndReenableDoesNotRepulse() {
        var scale = -1f
        var maxScale = 0f
        composeRule.setContent {
            WenwenWardrobeTheme {
                var active by remember { mutableStateOf(false) }
                var reduce by remember { mutableStateOf(false) }
                scale = rememberExpressivePulseScale(
                    active = active,
                    peak = WenwenTokens.Motion.expressivePeakIcon,
                    reduceMotion = reduce,
                )
                SideEffect { if (scale > maxScale) maxScale = scale }
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().weight(1f)
                        .clickable { active = !active }
                        .semantics { contentDescription = "toggle" })
                    Box(Modifier.fillMaxSize().weight(1f)
                        .clickable { reduce = !reduce }
                        .semantics { contentDescription = "reduce" })
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        assertEquals("轻弹终帧归一", 1f, scale, 0.01f)
        composeRule.onNodeWithContentDescription("reduce").performClick()
        composeRule.waitForIdle()
        assertEquals("开减少动效静态归一", 1f, scale, 0.001f)
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        assertEquals("减少动效下翻转不缩放", 1f, scale, 0.001f)
        // 激活态下关减少动效不重弹（终审 P1）：先在减少动效下
        // 翻到激活，再关开关，缩放恒 1。
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        maxScale = 0f
        composeRule.onNodeWithContentDescription("reduce").performClick()
        composeRule.waitForIdle()
        assertEquals("关减少动效不重弹", 1f, scale, 0.001f)
        assertTrue("关减少动效峰值不出现 max=$maxScale", maxScale <= 1.001f)
    }

    @Test fun pulseOnActivateOnlySkipsDeactivate() {
        var scale = -1f
        var maxScale = 0f
        composeRule.setContent {
            WenwenWardrobeTheme {
                var active by remember { mutableStateOf(true) }
                scale = rememberExpressivePulseScale(
                    active = active,
                    peak = WenwenTokens.Motion.expressivePeakIcon,
                    reduceMotion = false,
                    pulseOnActivateOnly = true,
                )
                SideEffect { if (scale > maxScale) maxScale = scale }
                Box(Modifier.fillMaxSize().clickable { active = !active }
                    .semantics { contentDescription = "toggle" })
            }
        }
        composeRule.waitForIdle()
        assertEquals("恢复已喜欢不弹", 1f, scale, 0.001f)
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        assertEquals("取消喜欢不弹", 1f, scale, 0.001f)
        composeRule.onNodeWithContentDescription("toggle").performClick()
        composeRule.waitForIdle()
        println("MOTION_348 like maxScale=$maxScale")
        assertTrue("喜欢成功轻弹，max=$maxScale", maxScale > 1.02f)
    }

    @Test fun staggeredEntranceDelaysByIndexAndReduceIsStatic() {
        composeRule.mainClock.autoAdvance = false
        var alpha0 = -1f
        var alpha4 = -1f
        var alphaReduce = -1f
        composeRule.setContent {
            WenwenWardrobeTheme {
                alpha0 = rememberStaggeredEntranceAlpha(0, animate = true, reduceMotion = false)
                alpha4 = rememberStaggeredEntranceAlpha(4, animate = true, reduceMotion = false)
                alphaReduce = rememberStaggeredEntranceAlpha(4, animate = true, reduceMotion = true)
                Box(Modifier.fillMaxSize())
            }
        }
        composeRule.mainClock.advanceTimeBy(16)
        assertEquals("减少动效直接全显", 1f, alphaReduce, 0.001f)
        assertTrue("末行错开未开始，实际 $alpha4", alpha4 < 0.05f)
        composeRule.mainClock.advanceTimeBy(200)
        println("MOTION_348 stagger alpha0=$alpha0 alpha4=$alpha4")
        assertTrue("首行先淡入 alpha0=$alpha0 alpha4=$alpha4", alpha0 > alpha4)
        composeRule.mainClock.advanceTimeBy(1_000)
        assertEquals(1f, alpha0, 0.001f)
        assertEquals(1f, alpha4, 0.001f)
    }
}
