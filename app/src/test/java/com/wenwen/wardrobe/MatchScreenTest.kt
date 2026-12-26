package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.SaveOutfitRequest
import com.wenwen.wardrobe.ui.match.SaveOutfitResult
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 03 搭配页 Issue #520：五部位横滑带、扇形入口、底部唯一主按钮。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun setMatch(
        controller: MatchController = demoMatchController(),
        onNavigate: (WenwenRoute) -> Unit = {},
        onSaveOutfit: suspend (SaveOutfitRequest) -> SaveOutfitResult = {
            SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
        },
    ) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = onNavigate,
                    state = MatchUiState.Content(),
                    controller = controller,
                    isDemo = true,
                    onSaveOutfit = onSaveOutfit,
                )
            }
        }
    }

    /** Issue #520：顶栏次级三图标 AI 补全、洗牌未锁、收藏，无更多无返回。 */
    @Test fun headerSecondaryIcons() {
        setMatch()
        composeRule.onNodeWithContentDescription("更多操作").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品")
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("洗牌未锁部位，锁定的单品不动")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("收藏本套搭配").assertIsDisplayed()
    }

    /** Issue #520：361x800 五部位带全露，旧五格与五行重复消失。 */
    @Test fun fiveBandsVisibleAndOldDuplicationGone() {
        setMatch()
        listOf("外套", "上衣", "下装", "鞋", "配饰").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("小号托特包").assertIsDisplayed()
        composeRule.onNodeWithText("选择单品").assertDoesNotExist()
        composeRule.onNodeWithText("随机换一件").assertDoesNotExist()
        composeRule.onNodeWithText("保存搭配").assertDoesNotExist()
        composeRule.onNodeWithText("AI 补全只填空位，不替换已选单品")
            .assertDoesNotExist()
        composeRule
            .onNodeWithText("长按单品滑选动作，横滑换件。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 5 件")
            .assertIsDisplayed()
    }

    /** Issue #520：骰子洗牌只换未锁部位，锁定上衣不动。 */
    @Test fun diceShuffleKeepsLockedTop() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        setMatch(controller = controller)
        composeRule
            .onNodeWithContentDescription("洗牌未锁部位，锁定的单品不动")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    /** Issue #520、#597：AI 补全顶栏次级入口只填可见空位。 */
    @Test fun aiCompleteFillsEmptySlotOnly() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val topBefore = controller.itemOf(MatchSlot.TOP)
        setMatch(controller = controller)
        composeRule
            .onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(topBefore, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.itemOf(MatchSlot.SHOES) != null)
    }

    /** Issue #520：试穿主按钮带当前套进试穿页。 */
    @Test fun tryOnPrimaryButtonNavigates() {
        var navigated: WenwenRoute? = null
        setMatch(onNavigate = { navigated = it })
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 5 件")
            .assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.TryOn, navigated)
    }

    /** Issue #520：横滑部位带滑停换件，锁定上衣不被横滑误改。 */
    @Test fun swipeBandChangesItem() {
        val controller = demoMatchController()
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        setMatch(controller = controller)
        composeRule
            .onNodeWithContentDescription("下装，直筒西裤，未锁定，横滑换件，长按选动作")
            .performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertTrue(controller.itemOf(MatchSlot.BOTTOM) != bottomBefore)
    }

    /** Issue #520：长按扇形滑选锁定松手执行，不误进选择器。 */
    @Test fun longPressFanLockExecutes() {
        val controller = demoMatchController()
        setMatch(controller = controller)
        composeRule.mainClock.autoAdvance = false
        composeRule
            .onNodeWithContentDescription("下装，直筒西裤，未锁定，横滑换件，长按选动作")
            .performTouchInput {
                down(center)
                advanceEventTime(600)
                // 滑向扇形上方偏左的锁定扇区再松手。
                moveBy(Offset(-40f, -160f))
                advanceEventTime(50)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
    }

    /** Issue #165/#520：保存收进顶栏收藏，失败不显示已保存，选择保留。 */
    @Test fun saveFailureKeepsSelectionAndDoesNotClaimSaved() {
        setMatch(
            onSaveOutfit = {
                SaveOutfitResult.Failure("保存失败，当前选择还在，可以再试一次。")
            },
        )
        composeRule.onNodeWithContentDescription("收藏本套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("保存失败，当前选择还在，可以再试一次。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("取消收藏").assertDoesNotExist()
        composeRule.onNodeWithText("针织打底").assertExists()
    }

    /** Issue #235/#520/#597：无历史附加件不满五件点收藏能发起落库。 */
    @Test fun partialOutfitSaveReachesHost() {
        var saveRequests = 0
        setMatch(
            controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY),
            onSaveOutfit = {
                saveRequests++
                SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
            },
        )
        composeRule.onNodeWithContentDescription("收藏本套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveRequests)
        composeRule.onNodeWithText("演示数据不能保存，录入真实衣服后就能保存。")
            .assertIsDisplayed()
    }
}
