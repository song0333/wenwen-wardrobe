package com.wenwen.wardrobe

import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarHold
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarState
import com.wenwen.wardrobe.ui.wardrobe.wardrobeBottomBarHiddenOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 衣橱底栏状态机（Issue #627 片1）：阈值、反转、hold、回顶与几何。 */
class WardrobeBottomBarStateTest {

    private fun deep() = WardrobeBottomBarState().onPosition(atTop = false)

    @Test
    fun thresholdIsStrictlyGreaterThanFiftyDp() {
        val at49 = deep().onUserDrag(-49f)
        assertTrue(at49.visible)
        val at50 = at49.onUserDrag(-1f)
        assertTrue("恰 50dp 不触发", at50.visible)
        val at51 = at50.onUserDrag(-1f)
        assertFalse(at51.visible)
        assertFalse(at51.backToTop)
        assertEquals(0f, at51.accumulatorDp, 0f)
    }

    @Test
    fun browsingDownFromTopHidesAfterThreshold() {
        // 顶部开始往下查看：位置报告离顶与拖拽累计共同推进。
        var state = WardrobeBottomBarState()
        state = state.onUserDrag(-30f).onPosition(atTop = false)
        assertTrue(state.visible)
        state = state.onUserDrag(-21f)
        assertFalse(state.visible)
    }

    @Test
    fun browsingUpShowsWithBackToTopIconAndKeepsUntilTop() {
        val hidden = deep().onUserDrag(-51f)
        val shown = hidden.onUserDrag(30f).onUserDrag(21f)
        assertTrue(shown.visible)
        assertTrue(shown.backToTop)
        // 未回顶继续小幅拖拽保持回顶图标。
        val kept = shown.onUserDrag(-10f).onScrollSettled()
        assertTrue(kept.visible)
        assertTrue(kept.backToTop)
        // 手动或程序回顶都恢复原图标。
        val topped = kept.onPosition(atTop = true)
        assertTrue(topped.visible)
        assertFalse(topped.backToTop)
        assertTrue(topped.atTop)
    }

    @Test
    fun directionReversalResetsAccumulator() {
        var state = deep().onUserDrag(-49f)
        state = state.onUserDrag(10f)
        assertEquals(-10f, state.accumulatorDp, 0f)
        state = state.onUserDrag(-49f)
        assertTrue("反转后重新累计，未超阈值不隐藏", state.visible)
        state = state.onUserDrag(-2f)
        assertFalse(state.visible)
    }

    @Test
    fun scrollSettledClearsAccumulator() {
        val state = deep().onUserDrag(-49f).onScrollSettled()
            .onUserDrag(-49f)
        assertTrue(state.visible)
        assertEquals(49f, state.accumulatorDp, 0f)
    }

    @Test
    fun browsingUpAtTopNeverShowsBackToTopIcon() {
        val state = WardrobeBottomBarState().onUserDrag(80f)
        assertTrue(state.visible)
        assertFalse(state.backToTop)
    }

    @Test
    fun positionAwayFromTopDoesNotChangeVisibilityOrIcon() {
        // 锚点恢复落深处：只记位置，不冒出回顶图标也不隐藏。
        val restored = WardrobeBottomBarState().onPosition(atTop = false)
        assertTrue(restored.visible)
        assertFalse(restored.backToTop)
        val hidden = deep().onUserDrag(-51f).onPosition(atTop = false)
        assertFalse(hidden.visible)
    }

    @Test
    fun holdKeepsBarVisibleAndIgnoresDrag() {
        val hidden = deep().onUserDrag(-51f)
        val held = hidden.setHold(WardrobeBottomBarHold.SEARCH, true, atTop = false)
        assertTrue(held.visible)
        assertTrue("深处 hold 图标按真实位置为回顶图标", held.backToTop)
        val dragged = held.onUserDrag(-80f)
        assertTrue(dragged.visible)
        assertEquals(0f, dragged.accumulatorDp, 0f)
    }

    @Test
    fun twoHoldsReleaseOnlyAfterLastOneAndRejudgeByPosition() {
        var state = deep().onUserDrag(-51f)
            .setHold(WardrobeBottomBarHold.SEARCH, true, atTop = false)
            .setHold(WardrobeBottomBarHold.ADD_DRAWER, true, atTop = false)
        state = state.setHold(WardrobeBottomBarHold.SEARCH, false, atTop = false)
        assertTrue(state.held)
        assertTrue(state.visible)
        state = state.setHold(WardrobeBottomBarHold.ADD_DRAWER, false, atTop = false)
        assertFalse(state.held)
        assertTrue("释放按真实位置重判：深处显示回顶图标", state.visible)
        assertTrue(state.backToTop)
        assertEquals(0f, state.accumulatorDp, 0f)
    }

    @Test
    fun holdReleaseAtTopRestoresNormalIcon() {
        val state = WardrobeBottomBarState()
            .setHold(WardrobeBottomBarHold.ADD_DRAWER, true, atTop = true)
        assertFalse(state.backToTop)
        val released = state.setHold(WardrobeBottomBarHold.ADD_DRAWER, false, atTop = true)
        assertTrue(released.visible)
        assertFalse(released.backToTop)
    }

    @Test
    fun repeatedHoldToggleIsNoOp() {
        val state = deep().setHold(WardrobeBottomBarHold.SEARCH, true, atTop = false)
        assertEquals(state, state.setHold(WardrobeBottomBarHold.SEARCH, true, atTop = false))
        assertEquals(
            deep(),
            deep().setHold(WardrobeBottomBarHold.SEARCH, false, atTop = false),
        )
    }

    @Test
    fun resetRestoresNormalState() {
        val state = deep().onUserDrag(51f)
            .setHold(WardrobeBottomBarHold.SEARCH, true, atTop = false)
            .reset()
        assertTrue(state.visible)
        assertFalse(state.backToTop)
        assertFalse(state.held)
        assertEquals(0f, state.accumulatorDp, 0f)
        assertTrue("位置占位回顶，回页由真实位置重判", state.atTop)
    }

    @Test
    fun zeroAndNonFiniteDragIgnored() {
        val state = deep().onUserDrag(-20f)
        assertEquals(state, state.onUserDrag(0f))
        assertEquals(state, state.onUserDrag(Float.NaN))
        assertEquals(state, state.onUserDrag(Float.POSITIVE_INFINITY))
    }

    @Test
    fun hiddenOffsetClearsBarShadowAndMargins() {
        val glass = wardrobeBottomBarHiddenOffset(BottomBarStyle.Glass, 24.dp)
        val solid = wardrobeBottomBarHiddenOffset(BottomBarStyle.Solid, 24.dp)
        val barAndBump = WenwenTokens.BottomBar.bumpHeight +
            WenwenTokens.BottomBar.height
        // 毛玻璃：栏体加鼓包加底距 12 加导航栏 inset 24 加阴影余量 9。
        assertEquals((barAndBump + 45.dp).value, glass.value, 0.01f)
        // 实心：栏体加鼓包加导航栏 inset 24 加阴影余量 9。
        assertEquals((barAndBump + 33.dp).value, solid.value, 0.01f)
        // 负 inset 不缩短滑出距离。
        assertEquals(
            wardrobeBottomBarHiddenOffset(BottomBarStyle.Solid, 0.dp).value,
            wardrobeBottomBarHiddenOffset(BottomBarStyle.Solid, (-8).dp).value,
            0.01f,
        )
    }
}
