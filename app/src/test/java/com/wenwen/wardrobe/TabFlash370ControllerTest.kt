package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenTransitions
import com.wenwen.wardrobe.ui.navigation.WenwenTransitions.TransitionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #370：切 Tab 不淡入，栈内转换才淡入，预测返回单 alpha 源。 */
class TabFlash370ControllerTest {

    @Test fun firstFrameNoFade() {
        val kind = WenwenTransitions.transitionKind(null, null, WenwenRoute.Today, "today")
        assertEquals(TransitionKind.FIRST, kind)
        assertFalse(WenwenTransitions.shouldFade(kind, false, false))
    }

    @Test fun tabSwitchNoFade() {
        val kind = WenwenTransitions.transitionKind(
            WenwenRoute.Today, "today", WenwenRoute.Wardrobe, "wardrobe",
        )
        assertEquals(TransitionKind.TAB_SWITCH, kind)
        assertFalse(WenwenTransitions.shouldFade(kind, false, false))
    }

    @Test fun stackPushPopFades() {
        val kind = WenwenTransitions.transitionKind(
            WenwenRoute.Wardrobe, "wardrobe", WenwenRoute.Wardrobe, "wardrobe/detail/1",
        )
        assertEquals(TransitionKind.STACK, kind)
        assertTrue(WenwenTransitions.shouldFade(kind, false, false))
    }

    @Test fun sameRouteDifferentInstanceIsStack() {
        val kind = WenwenTransitions.transitionKind(
            WenwenRoute.Wardrobe, "wardrobe/detail/1", WenwenRoute.Wardrobe, "wardrobe/detail/2",
        )
        assertEquals(TransitionKind.STACK, kind)
    }

    @Test fun sameKeyNoFade() {
        val kind = WenwenTransitions.transitionKind(
            WenwenRoute.Today, "today", WenwenRoute.Today, "today",
        )
        assertEquals(TransitionKind.SAME, kind)
        assertFalse(WenwenTransitions.shouldFade(kind, false, false))
    }

    @Test fun reduceMotionAndPredictiveCommitSuppressFade() {
        assertFalse(WenwenTransitions.shouldFade(TransitionKind.STACK, true, false))
        assertFalse(WenwenTransitions.shouldFade(TransitionKind.STACK, false, true))
    }

    @Test fun predictiveAlphaSingleSourceNotMultiplied() {
        // 手势阶段只由进度驱动：enter 0.5 不叠乘
        val a = WenwenTransitions.contentAlpha(0.5f, 1f, false)
        assertEquals(WenwenTransitions.PREDICTIVE_MIN_ALPHA, a, 0.001f)
        // 无手势用进入值，Tab 直切 enter 恒 1
        assertEquals(1f, WenwenTransitions.contentAlpha(1f, 0f, false), 0.001f)
    }
}
