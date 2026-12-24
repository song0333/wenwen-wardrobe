package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.wenwen.wardrobe.ui.flowselector.DemoSelectorFilters
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.demoSelectorItems
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.SaveOutfitResult
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.toggleMatchLockNotice
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.shuffle.shuffleLockBusyNotice
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #550 锁定/解锁统一：搭配角标点按解锁、选择器锁态
 * 开关、今日角标点按解锁与读屏自定义动作、忙时提示纯
 * 判定、统一锁命令文案与换件保锁。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class LockUnify550Test {
    @get:Rule val composeRule = createComposeRule()

    @Test fun toggleMatchLockNoticeDirections() {
        val controller = demoMatchController()
        // demo 上衣初始锁定：统一命令先解锁再锁定，文案对齐。
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(
            "已解锁上衣，洗牌和 AI 补全可以换它。",
            toggleMatchLockNotice(controller, MatchSlot.TOP),
        )
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertEquals(
            "已锁定上衣，洗牌和 AI 补全不会动它，点锁角标可解锁。",
            toggleMatchLockNotice(controller, MatchSlot.TOP),
        )
        assertTrue(controller.isLocked(MatchSlot.TOP))
        // 空部位先选一件再锁定，不假装锁上。
        val empty = demoMatchController(emptySlot = MatchSlot.OUTERWEAR)
        assertEquals(
            "外套还没有单品，先选一件再锁定。",
            toggleMatchLockNotice(empty, MatchSlot.OUTERWEAR),
        )
        assertFalse(empty.isLocked(MatchSlot.OUTERWEAR))
    }

    @Test fun replaceKeepsSlotLockAndUnlockSticks() {
        val controller = demoMatchController()
        val alternatives = controller.optionsOf(MatchSlot.TOP)
            .filter { it.id != controller.itemOf(MatchSlot.TOP)?.id }
        assertTrue(alternatives.isNotEmpty())
        // 亲手换件锁态保留在部位上（选择器提交同口径）。
        assertTrue(controller.replace(MatchSlot.TOP, alternatives.first()))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(
            alternatives.first().id,
            controller.itemOf(MatchSlot.TOP)?.id,
        )
        // 选择器开关解锁后不被旧快照锁回。
        assertTrue(controller.setLocked(MatchSlot.TOP, locked = false))
        assertFalse(controller.isLocked(MatchSlot.TOP))
    }

    @Test fun shuffleLockBusyNoticePure() {
        assertNull(shuffleLockBusyNotice(likeBusy = false, animating = false))
        assertEquals(
            "正在保存，完成后再锁定。",
            shuffleLockBusyNotice(likeBusy = true, animating = false),
        )
        assertEquals(
            "等当前动画结束后再锁定。",
            shuffleLockBusyNotice(likeBusy = false, animating = true),
        )
        // 落库优先于动画。
        assertEquals(
            "正在保存，完成后再锁定。",
            shuffleLockBusyNotice(likeBusy = true, animating = true),
        )
    }

    @Test fun matchBadgeClickUnlocksOneStep() {
        val controller = demoMatchController()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = MatchUiState.Content(),
                    controller = controller,
                    isDemo = true,
                    onSaveOutfit = {
                        SaveOutfitResult.Failure("演示数据不能保存。")
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("上衣已锁定，点按解锁")
            .assertIsDisplayed()
            .performClick()
        assertFalse(controller.isLocked(MatchSlot.TOP))
        composeRule.onNodeWithContentDescription("上衣已锁定，点按解锁")
            .assertDoesNotExist()
        composeRule.onNodeWithText("已解锁上衣，洗牌和 AI 补全可以换它。")
            .assertIsDisplayed()
    }

    @Test fun selectorLockRowTogglesThroughHost() {
        var locked by mutableStateOf(true)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(demoSelectorItems()),
                    filters = DemoSelectorFilters,
                    targetLocked = locked,
                    onToggleTargetLock = { desired -> locked = desired; true },
                    initialSelectedId = "top-knit-cream",
                    isDemo = true,
                )
            }
        }
        composeRule
            .onNodeWithContentDescription("上衣 已锁定，只防自动改，点按解锁")
            .assertIsDisplayed()
            .performClick()
        assertFalse(locked)
        composeRule.onNodeWithContentDescription("上衣 未锁定，点按锁定")
            .assertIsDisplayed()
            .performClick()
        assertTrue(locked)
    }

    @Test fun selectorLockRowUnavailableExplains() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(demoSelectorItems()),
                    filters = DemoSelectorFilters,
                    targetLocked = false,
                    onToggleTargetLock = { true },
                    targetLockAvailable = false,
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("上衣 还没选，选好后才能锁定")
            .assertIsDisplayed()
    }

    @Test fun shuffleBadgeClickUnlocksWithoutSelecting() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.toggleLockSlot(0)
        controller.selectSlot(1)
        val itemName = controller.current.items[0].name
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ShuffleScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    initialController = controller,
                )
            }
        }
        composeRule.onNodeWithContentDescription("${itemName}已锁定，点按解锁")
            .assertIsDisplayed()
            .performClick()
        assertFalse(0 in controller.lockedSlots)
        // 点角标只解锁，不把选中切过去。
        assertEquals(1, controller.selectedSlot)
    }

    @Test fun shuffleCustomActionLocks() {
        val controller = ShuffleController(demoShuffleOutfits)
        val item = controller.current.items[0]
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ShuffleScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    initialController = controller,
                )
            }
        }
        composeRule.onNodeWithContentDescription(
            "${item.name}，${item.detail}，已选中，长按锁定",
        ).performSemanticsAction(SemanticsActions.CustomActions) { actions ->
            val lock = actions.first { it.label == "锁定" }
            assertTrue(lock.action())
        }
        assertTrue(0 in controller.lockedSlots)
    }
}
