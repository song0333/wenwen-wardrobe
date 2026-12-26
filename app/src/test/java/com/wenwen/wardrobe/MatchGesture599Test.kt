package com.wenwen.wardrobe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchGestureDirection
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.matchFlingVelocityDpPerSec
import com.wenwen.wardrobe.ui.match.matchGestureDirection
import com.wenwen.wardrobe.ui.match.matchPreviewOffsetDp
import com.wenwen.wardrobe.ui.match.matchShouldShuffle
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #599 手势正交：方向锁与触发阈值纯逻辑，单击详情、
 * 空槽选择器、双击锁定、整页上下滑换套、半拖回弹、错误态
 * 禁用整页换套的 Compose 手势测试。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchGesture599Test {
    @get:Rule val composeRule = createComposeRule()

    @Test fun directionLockAndVerticalRatio() {
        // 未超 12dp 方向锁不定方向。
        assertEquals(
            MatchGestureDirection.UNDECIDED,
            matchGestureDirection(0f, 12f),
        )
        assertEquals(
            MatchGestureDirection.UNDECIDED,
            matchGestureDirection(8f, 8f),
        )
        // abs(dy) >= abs(dx)*1.3 进整页纵向候选，边界含等号。
        assertEquals(
            MatchGestureDirection.VERTICAL,
            matchGestureDirection(10f, 13f),
        )
        assertEquals(
            MatchGestureDirection.VERTICAL,
            matchGestureDirection(0f, -40f),
        )
        // 横向为主归当前带 Pager。
        assertEquals(
            MatchGestureDirection.HORIZONTAL,
            matchGestureDirection(20f, 13f),
        )
        assertEquals(
            MatchGestureDirection.HORIZONTAL,
            matchGestureDirection(-40f, 0f),
        )
        // 异常输入不定方向，不误触发整页换套。
        assertEquals(
            MatchGestureDirection.UNDECIDED,
            matchGestureDirection(Float.NaN, 40f),
        )
    }

    @Test fun shuffleTriggerThresholdAndFling() {
        // 位移达到 72dp 触发，半拖 71dp 不触发回弹。
        assertTrue(matchShouldShuffle(72f, 0f, scrollable = false))
        assertTrue(matchShouldShuffle(-90f, 0f, scrollable = false))
        assertFalse(matchShouldShuffle(71f, 0f, scrollable = false))
        assertFalse(matchShouldShuffle(30f, 100f, scrollable = false))
        // 快甩速度达标且位移至少 24dp、同方向才触发。
        assertTrue(matchShouldShuffle(24f, 800f, scrollable = false))
        assertFalse(matchShouldShuffle(23f, 1200f, scrollable = false))
        assertFalse(matchShouldShuffle(40f, -1200f, scrollable = false))
        // 内容超高慢拖滚动不换套，快甩才换套。
        assertFalse(matchShouldShuffle(200f, 100f, scrollable = true))
        assertTrue(matchShouldShuffle(40f, 900f, scrollable = true))
        // 跟手预览阻尼 0.5 并钳制防飞出屏。
        assertEquals(36f, matchPreviewOffsetDp(72f), 0.01f)
        assertEquals(115.2f, matchPreviewOffsetDp(1000f), 0.01f)
        assertEquals(-115.2f, matchPreviewOffsetDp(-1000f), 0.01f)
        // 快甩速度：100ms 窗口首末位移差估算。
        assertEquals(
            -1000f,
            matchFlingVelocityDpPerSec(
                listOf(0L to 0f, 50L to -50f, 100L to -100f),
            ),
            0.01f,
        )
        assertEquals(
            0f,
            matchFlingVelocityDpPerSec(listOf(0L to 0f)),
            0.01f,
        )
    }

    private fun setMatch(
        controller: MatchController = demoMatchController(),
        state: MatchUiState = MatchUiState.Content(),
        onOpenSelector: ((MatchSlot) -> Unit)? = null,
        onOpenItemDetail: ((String) -> Unit)? = null,
    ) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = state,
                    controller = controller,
                    isDemo = true,
                    onOpenSelector = onOpenSelector,
                    onOpenItemDetail = onOpenItemDetail,
                )
            }
        }
    }

    private val bottomNode =
        "下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作"

    /** 单击已有单品等双击窗后进详情，不进选择器。 */
    @Test fun tapItemOpensDetail() {
        var detailId: String? = null
        var selectorSlot: MatchSlot? = null
        val controller = demoMatchController()
        val bottomId = controller.itemOf(MatchSlot.BOTTOM)?.id
        setMatch(
            controller = controller,
            onOpenSelector = { selectorSlot = it },
            onOpenItemDetail = { detailId = it },
        )
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput { down(center); up() }
        // 单击等双击判定窗 220ms 后才进详情（Issue #599）。
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        assertEquals(bottomId, detailId)
        assertEquals(null, selectorSlot)
    }

    /** 双击当前单品快速锁定，不进详情；再双击解锁。 */
    @Test fun doubleTapTogglesLock() {
        var detailId: String? = null
        val controller = demoMatchController()
        setMatch(
            controller = controller,
            onOpenItemDetail = { detailId = it },
        )
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput {
                down(center); up()
                advanceEventTime(80)
                down(center); up()
            }
        composeRule.waitForIdle()
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
        assertEquals(null, detailId)
    }

    /** 空槽点按仍进选择器，不等双击窗。 */
    @Test fun tapEmptySlotOpensSelector() {
        var selectorSlot: MatchSlot? = null
        setMatch(
            controller = demoMatchController(emptySlot = MatchSlot.SHOES),
            onOpenSelector = { selectorSlot = it },
        )
        composeRule.onNodeWithContentDescription("鞋，不穿，滑到这里留空这一部位")
            .performTouchInput { down(center); up() }
        composeRule.waitForIdle()
        assertEquals(MatchSlot.SHOES, selectorSlot)
    }

    /** 整页上下滑换一套：未锁定换、锁定上衣不动。 */
    @Test fun pageSwipeShufflesUnlockedOnly() {
        val controller = demoMatchController()
        val topBefore = controller.itemOf(MatchSlot.TOP)
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        val shoesBefore = controller.itemOf(MatchSlot.SHOES)
        val outerBefore = controller.itemOf(MatchSlot.OUTERWEAR)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        setMatch(controller = controller)
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        assertEquals(topBefore, controller.itemOf(MatchSlot.TOP))
        assertTrue(
            controller.itemOf(MatchSlot.BOTTOM) != bottomBefore ||
                controller.itemOf(MatchSlot.SHOES) != shoesBefore ||
                controller.itemOf(MatchSlot.OUTERWEAR) != outerBefore,
        )
    }

    /** 半拖松手回弹不换套。 */
    @Test fun halfDragReboundsWithoutShuffle() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        setMatch(controller = controller)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput {
                down(center)
                advanceEventTime(300)
                moveBy(Offset(0f, -30f))
                advanceEventTime(300)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    /**
     * 内容超高（小高容器模拟 140%/小屏）：慢拖滚动不换套，
     * 快甩换套（Issue #599）。
     */
    @Test fun scrollableSlowDragScrollsFastFlingShuffles() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.height(520.dp)) {
                    MatchScreen(
                        onNavigate = {},
                        state = MatchUiState.Content(),
                        controller = controller,
                        isDemo = true,
                    )
                }
            }
        }
        // 慢拖长距离：归页面滚动，不换套。
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput {
                down(center)
                repeat(10) {
                    advanceEventTime(100)
                    moveBy(Offset(0f, -15f))
                }
                advanceEventTime(300)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    /** 内容超高快甩换套（Issue #599）：速度达标才触发。 */
    @Test fun scrollableFastFlingShuffles() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.height(520.dp)) {
                    MatchScreen(
                        onNavigate = {},
                        state = MatchUiState.Content(),
                        controller = controller,
                        isDemo = true,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription(
            "外套，羊绒大衣，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        ).performTouchInput {
                down(center)
                repeat(6) {
                    advanceEventTime(16)
                    moveBy(Offset(0f, -50f))
                }
                advanceEventTime(16)
                up()
            }
        composeRule.waitForIdle()
        assertEquals(before[MatchSlot.TOP], controller.itemOf(MatchSlot.TOP))
        assertTrue(

            MatchSlot.entries.any { controller.itemOf(it) != before[it] },
        )
    }

    /** 锁定角标点按只解锁，不进详情（Issue #550/#599）。 */
    @Test fun lockBadgeTapOnlyUnlocks() {
        var detailId: String? = null
        val controller = demoMatchController()
        assertTrue(controller.isLocked(MatchSlot.TOP))
        setMatch(controller = controller, onOpenItemDetail = { detailId = it })
        composeRule.onNodeWithContentDescription("上衣已锁定，点按解锁")
            .performTouchInput { down(center); up() }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertEquals(null, detailId)
    }

    /** 备选件双击无动作：不进详情、不锁槽位。 */
    @Test fun peekDoubleTapDoesNothing() {
        var detailId: String? = null
        val controller = demoMatchController()
        setMatch(controller = controller, onOpenItemDetail = { detailId = it })
        composeRule.onNodeWithContentDescription("下装备选，直筒牛仔裤")
            .performTouchInput {
                down(center); up()
                advanceEventTime(80)
                down(center); up()
            }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        assertEquals(null, detailId)
        assertFalse(controller.isLocked(MatchSlot.BOTTOM))
    }

    /** 横滑换件不误触发点按详情（共享会话互斥）。 */
    @Test fun horizontalSwipeDoesNotOpenDetail() {
        var detailId: String? = null
        val controller = demoMatchController()
        setMatch(controller = controller, onOpenItemDetail = { detailId = it })
        composeRule.onNodeWithContentDescription(
            "下装，直筒牛仔裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        ).performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - 200f, durationMillis = 200)
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(null, detailId)
    }

    /** 长按扇形接管不误触发详情与整页换套。 */
    @Test fun longPressFanDoesNotOpenDetailOrShuffle() {
        var detailId: String? = null
        val controller = demoMatchController()
        val beforeBottom = controller.itemOf(MatchSlot.BOTTOM)?.id
        setMatch(controller = controller, onOpenItemDetail = { detailId = it })
        composeRule.onNodeWithContentDescription(
            "下装，直筒牛仔裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        ).performTouchInput {
            down(center)
            advanceEventTime(600)
            up()
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(null, detailId)
        assertEquals(beforeBottom, controller.itemOf(MatchSlot.BOTTOM)?.id)
    }

    /** 错误态禁用整页换套，已选保留。 */
    @Test fun errorStateDisablesPageShuffle() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        setMatch(
            controller = controller,
            state = MatchUiState.Error("请再试一次，已选的单品不会丢。"),
        )
        composeRule.onNodeWithContentDescription(bottomNode)
            .performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }
}
