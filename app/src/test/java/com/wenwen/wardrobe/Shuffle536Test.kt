package com.wenwen.wardrobe

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.ShuffleLongPressState
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.shuffle.shuffleLongPressState
import com.wenwen.wardrobe.ui.shuffle.shuffleRingProgress
import com.wenwen.wardrobe.ui.theme.WenwenTokens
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
 * 今日洗牌 C1+C3（Issue #536）：单品条长按 520ms 锁定、200ms
 * 起环、横移超 8dp 取消转横滑；玻璃浮岛 52 圆钮加 170x64
 * 试穿胶囊；状态浮层出现消失、错误不丢；reduce-motion 直切。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class Shuffle536Test {
    @get:Rule val composeRule = createComposeRule()

    private fun state(
        elapsedMs: Long,
        dxDp: Float = 0f,
        dyDp: Float = 0f,
        released: Boolean = false,
    ) = shuffleLongPressState(
        elapsedMs = elapsedMs,
        deltaXDp = dxDp,
        deltaYDp = dyDp,
        released = released,
        longPressMs = WenwenTokens.Motion.shuffleLongPressMs.toLong(),
        ringDelayMs = WenwenTokens.Motion.shuffleRingDelayMs.toLong(),
        cancelDistanceDp = WenwenTokens.Shuffle.longPressCancelDistance.value,
    )

    @Test fun longPressPureBoundaries() {
        assertEquals(ShuffleLongPressState.WAITING, state(199))
        assertEquals(ShuffleLongPressState.RING, state(200))
        assertEquals(ShuffleLongPressState.RING, state(519))
        assertEquals(ShuffleLongPressState.TRIGGER, state(520))
        assertEquals(ShuffleLongPressState.CANCELLED, state(600, released = true))
        // 横移 8dp 内不取消、超 8dp 取消转横滑
        assertEquals(ShuffleLongPressState.RING, state(300, dxDp = 8f))
        assertEquals(ShuffleLongPressState.RING, state(300, dxDp = -8f))
        assertEquals(ShuffleLongPressState.CANCELLED, state(300, dxDp = 8.1f))
        assertEquals(ShuffleLongPressState.CANCELLED, state(300, dxDp = -20f))
        assertEquals(ShuffleLongPressState.CANCELLED, state(300, dyDp = 20f))
        // 环形进度：200ms 前无环，200 起环，520 走满
        assertEquals(0f, shuffleRingProgress(199, 520, 200), 0.001f)
        assertEquals(0f, shuffleRingProgress(200, 520, 200), 0.001f)
        assertEquals(0.5f, shuffleRingProgress(360, 520, 200), 0.001f)
        assertEquals(1f, shuffleRingProgress(520, 520, 200), 0.001f)
        assertEquals(1f, shuffleRingProgress(900, 520, 200), 0.001f)
    }

    @Test fun toggleLockSlotDirectionAndShuffleKeepsSlot() {
        val controller = ShuffleController(demoShuffleOutfits)
        val lockedItem = controller.current.items[0]
        assertTrue(controller.toggleLockSlot(0))
        assertTrue(controller.isLocked(0))
        // 洗牌跳过：锁定件静止保槽位，其余部位换下一套
        controller.skip()
        assertEquals(lockedItem.id, controller.current.items[0].id)
        assertTrue(controller.isLocked(0))
        // 再切换解锁方向正确，重复切换幂等回到锁定
        assertFalse(controller.toggleLockSlot(0))
        assertFalse(controller.isLocked(0))
        assertTrue(controller.toggleLockSlot(0))
        // 越界槽位不写入
        assertFalse(controller.toggleLockSlot(99))
    }

    private fun setShuffle(
        controller: ShuffleController = ShuffleController(demoShuffleOutfits),
        reduceMotion: Boolean = false,
        onToggleLikeOutfit: (suspend (com.wenwen.wardrobe.ui.today.TodayOutfit, Boolean) -> Boolean)? = null,
    ): ShuffleController {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ShuffleScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    initialController = controller,
                    onOpenTryOn = {},
                    onToggleLikeOutfit = onToggleLikeOutfit,
                    reduceMotion = reduceMotion,
                )
            }
        }
        return controller
    }

    private fun longPressItem(descriptionPart: String, holdMs: Long = 600) {
        composeRule.mainClock.autoAdvance = false
        composeRule
            .onNodeWithContentDescription(descriptionPart, substring = true)
            .performTouchInput {
                down(center)
                advanceEventTime(holdMs)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test fun longPressLocksAndUnlocksWithNotice() {
        val controller = setShuffle()
        val first = controller.current.items[0]
        longPressItem("${first.name}，${first.detail}")
        assertTrue(controller.isLocked(0))
        composeRule
            .onNodeWithText("已锁定${first.name}，洗牌时保留它，其余继续换。")
            .assertIsDisplayed()
        // 浮层短暂停留后消失
        composeRule.mainClock.advanceTimeBy(
            WenwenTokens.Motion.topNoticeMs.toLong() + 500,
        )
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("已锁定${first.name}，洗牌时保留它，其余继续换。")
            .assertDoesNotExist()
        // 再长按解锁
        longPressItem("${first.name}，${first.detail}")
        assertFalse(controller.isLocked(0))
        composeRule.onNodeWithText("已取消锁定${first.name}。").assertIsDisplayed()
    }

    @Test fun shortPressDoesNotLockAndRingAppearsAfter200ms() {
        val controller = setShuffle()
        val first = controller.current.items[0]
        composeRule.mainClock.autoAdvance = false
        val node = composeRule
            .onNodeWithContentDescription(
                "${first.name}，${first.detail}",
                substring = true,
            )
        node.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(150)
        composeRule
            .onNodeWithContentDescription("长按锁定进度")
            .assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(150)
        composeRule
            .onNodeWithContentDescription("长按锁定进度")
            .assertExists()
        node.performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        // 提前松手取消不触发锁定
        assertFalse(controller.isLocked(0))
    }

    @Test fun horizontalMoveCancelsLongPressAndSwipeStillWorks() {
        val controller = setShuffle()
        val first = controller.current.items[0]
        composeRule.mainClock.autoAdvance = false
        composeRule
            .onNodeWithContentDescription(
                "${first.name}，${first.detail}",
                substring = true,
            )
            .performTouchInput {
                down(center)
                moveBy(Offset(-60f, 0f))
                advanceEventTime(600)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertFalse(controller.isLocked(0))
        // 横滑仍生效：左滑跳过进下一套
        val indexBefore = controller.currentIndex
        composeRule
            .onNodeWithContentDescription("AI 试穿效果演示图", substring = true)
            .performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertTrue(controller.currentIndex > indexBefore)
    }

    @Test fun clickSelectsAndLockBadgeCoexists() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.toggleLockSlot(1)
        setShuffle(controller)
        val item = controller.current.items[1]
        composeRule
            .onNodeWithContentDescription(
                "${item.name}，${item.detail}，已锁定",
                substring = true,
            )
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, controller.selectedSlot)
        composeRule
            .onNodeWithContentDescription(
                "${item.name}，${item.detail}，已锁定，已选中",
                substring = true,
            )
            .assertExists()
    }

    @Test fun glassIslandSizesAndNoLockButtonOrHint() {
        setShuffle()
        composeRule.onNodeWithContentDescription("跳过这套")
            .assertWidthIsEqualTo(52.dp)
            .assertHeightIsEqualTo(52.dp)
        composeRule
            .onNodeWithContentDescription("喜欢这套搭配")
            .assertWidthIsEqualTo(52.dp)
            .assertHeightIsEqualTo(52.dp)
        composeRule
            .onNodeWithContentDescription("下一套，只换一套看，不记喜欢或跳过")
            .assertWidthIsEqualTo(68.dp)
            .assertHeightIsEqualTo(52.dp)
        composeRule.onNodeWithText("下一套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("试穿这套，带当前搭配进试穿")
            .assertWidthIsEqualTo(108.dp)
            .assertHeightIsEqualTo(64.dp)
        composeRule.onNodeWithText("试穿这套").assertIsDisplayed()
        composeRule.onNodeWithText("锁定单品").assertDoesNotExist()
        composeRule.onNodeWithText("左滑跳过 · 右滑喜欢").assertDoesNotExist()
    }

    @Test fun errorNoticeStaysLongerAndIsNotDropped() {
        setShuffle(onToggleLikeOutfit = { _, _ -> false })
        composeRule
            .onNodeWithContentDescription("喜欢这套搭配")
            .performClick()
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("喜欢没存上，这套还在，可以再试一次。")
            .assertIsDisplayed()
        // 普通浮层时长过后错误浮层仍在
        composeRule.mainClock.advanceTimeBy(
            WenwenTokens.Motion.topNoticeMs.toLong() + 500,
        )
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("喜欢没存上，这套还在，可以再试一次。")
            .assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(
            WenwenTokens.Motion.topNoticeErrorMs.toLong(),
        )
        composeRule.waitForIdle()
        composeRule
            .onNodeWithText("喜欢没存上，这套还在，可以再试一次。")
            .assertDoesNotExist()
    }

    @Test fun reduceMotionLongPressStillLocksDirectly() {
        val controller = setShuffle(reduceMotion = true)
        val first = controller.current.items[0]
        longPressItem("${first.name}，${first.detail}")
        assertTrue(controller.isLocked(0))
        // 按压/爱心令牌口径：圆钮 0.96、胶囊 0.98、爱心跳 220ms
        assertEquals(0.96f, WenwenTokens.Motion.shufflePressScaleCircle, 0.001f)
        assertEquals(0.98f, WenwenTokens.Motion.shufflePressScaleCapsule, 0.001f)
        assertEquals(220, WenwenTokens.Motion.shuffleHeartJumpMs)
    }
}
