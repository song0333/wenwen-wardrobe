package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarHold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 衣橱底栏控制器（Issue #627 片2）：代次守卫、hold 权威位置、回顶动作。 */
class WardrobeBottomBarControllerTest {

    @Test
    fun staleGenerationCallbacksIgnored() {
        val controller = WardrobeBottomBarController()
        val first = controller.activate()
        controller.onPosition(first, atTop = false)
        controller.onUserDrag(first, -60f)
        assertFalse(controller.state.visible)
        val second = controller.activate()
        // 旧帧迟到 dispose 与回调不污染新代次。
        controller.deactivate(first)
        controller.onUserDrag(first, 60f)
        controller.onPosition(first, atTop = true)
        assertFalse(controller.state.visible)
        controller.onUserDrag(second, 60f)
        assertTrue(controller.state.visible)
        assertTrue(controller.state.backToTop)
    }

    @Test
    fun deactivateResetsStateAndActions() {
        val controller = WardrobeBottomBarController()
        val generation = controller.activate()
        var scrolled = false
        controller.registerPageActions(
            generation,
            scrollToTop = { scrolled = true },
            atTopProvider = { false },
        )
        controller.onPosition(generation, atTop = false)
        controller.onUserDrag(generation, 60f)
        assertTrue(controller.state.backToTop)
        controller.requestBackToTop()
        assertTrue(scrolled)
        // 点回顶不提前恢复原图标，等真实位置报告。
        assertTrue(controller.state.backToTop)
        controller.deactivate(generation)
        assertTrue(controller.state.visible)
        assertFalse(controller.state.backToTop)
        scrolled = false
        controller.requestBackToTop()
        assertFalse(scrolled)
    }

    @Test
    fun holdUsesAuthoritativePositionProvider() {
        val controller = WardrobeBottomBarController()
        val generation = controller.activate()
        var atTop = false
        controller.registerPageActions(
            generation,
            scrollToTop = {},
            atTopProvider = { atTop },
        )
        // 状态缓存仍是顶部，provider 说深处：按真实位置判定。
        controller.setHold(generation, WardrobeBottomBarHold.SEARCH, true)
        assertTrue(controller.state.backToTop)
        atTop = true
        controller.setHold(generation, WardrobeBottomBarHold.SEARCH, false)
        assertFalse(controller.state.backToTop)
        assertTrue(controller.state.atTop)
    }

    @Test
    fun drawerHoldWithoutActivePageIgnored() {
        val controller = WardrobeBottomBarController()
        controller.setDrawerHold(true)
        assertFalse(controller.state.held)
        val generation = controller.activate()
        controller.onPosition(generation, atTop = false)
        controller.setDrawerHold(true)
        assertTrue(controller.state.held)
        assertEquals(
            setOf(WardrobeBottomBarHold.ADD_DRAWER),
            controller.state.holds,
        )
        controller.setDrawerHold(false)
        assertFalse(controller.state.held)
        assertTrue(controller.state.backToTop)
    }
}
