package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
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

/** 03 搭配页 Issue #520 建、#598 四槽：四部位横滑带、扇形入口、底部心动加试穿。 */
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

    /** Issue #598：顶栏只留 AI 补全，无洗牌、无书签、无副标题小字。 */
    @Test fun headerOnlyAiComplete() {
        setMatch()
        composeRule.onNodeWithContentDescription("更多操作").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品")
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("洗牌未锁部位，锁定的单品不动")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("收藏本套搭配")
            .assertDoesNotExist()
        composeRule.onNodeWithText("横滑换件，长按选动作").assertDoesNotExist()
    }

    /** Issue #598：361x800 四部位带全露，配饰带与旧重复消失。 */
    @Test fun fourBandsVisibleAndOldDuplicationGone() {
        setMatch()
        listOf("外套", "上衣", "下装", "鞋").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("配饰").assertDoesNotExist()
        composeRule.onNodeWithText("小号托特包").assertDoesNotExist()
        composeRule.onNodeWithText("选择单品").assertDoesNotExist()
        composeRule.onNodeWithText("随机换一件").assertDoesNotExist()
        composeRule.onNodeWithText("保存搭配").assertDoesNotExist()
        composeRule.onNodeWithText("AI 补全只填空位，不替换已选单品")
            .assertDoesNotExist()
        composeRule
            .onNodeWithText("长按单品滑选动作，横滑换件。")
            .assertDoesNotExist()
        composeRule.onNodeWithText("当前搭配共 4 件，不满四件也能收藏")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed()
        composeRule.onNodeWithText("心动").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 4 件")
            .assertIsDisplayed()
    }

    /** Issue #598：底部心动即保存收藏动作，失败不冒充已心动。 */
    @Test fun heartButtonDelegatesSave() {
        var saveRequests = 0
        setMatch(onSaveOutfit = {
            saveRequests++
            SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
        })
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveRequests)
        composeRule.onNodeWithContentDescription("取消心动").assertDoesNotExist()
        composeRule.onNodeWithText("已心动").assertDoesNotExist()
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
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 4 件")
            .assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.TryOn, navigated)
    }

    /** Issue #520：横滑部位带滑停换件，锁定上衣不被横滑误改。 */
    @Test fun swipeBandChangesItem() {
        val controller = demoMatchController()
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        setMatch(controller = controller)
        composeRule
            .onNodeWithContentDescription("下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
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
            .onNodeWithContentDescription("下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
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

    /** Issue #165/#598：保存走底部心动，失败不显示已保存，选择保留。 */
    @Test fun saveFailureKeepsSelectionAndDoesNotClaimSaved() {
        setMatch(
            onSaveOutfit = {
                SaveOutfitResult.Failure("保存失败，当前选择还在，可以再试一次。")
            },
        )
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("保存失败，当前选择还在，可以再试一次。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("取消心动").assertDoesNotExist()
        composeRule.onNodeWithText("针织打底").assertExists()
    }

    /** Issue #235/#598：不满四件点心动能发起落库。 */
    @Test fun partialOutfitSaveReachesHost() {
        var saveRequests = 0
        setMatch(
            controller = demoMatchController(emptySlot = MatchSlot.SHOES),
            onSaveOutfit = {
                saveRequests++
                SaveOutfitResult.Failure("演示数据不能保存，录入真实衣服后就能保存。")
            },
        )
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveRequests)
        composeRule.onNodeWithText("演示数据不能保存，录入真实衣服后就能保存。")
            .assertIsDisplayed()
    }

    /** Issue #642 强制一屏：按钮热区 48 独立外扩、视觉 40，
     * 底边按高度账落在栏顶上 4 加底边距 8；无 AI 理由不留白；
     * 旧版主体无分页点，卡外标题部位加件名；标题顶锚点同高。 */
    @Test fun oneScreenContainerLayout625() {
        setMatch()
        val title = composeRule.onNodeWithText("搭配").getBoundsInRoot()
        assertTrue(
            "搭配标题顶 ${title.top} 应约顶距 8",
            title.top in 7.dp..10.dp,
        )
        // 无真实 AI 理由：AI 条整行不组合
        composeRule.onNodeWithContentDescription("AI 理由", substring = true)
            .assertDoesNotExist()
        // 旧版主体：无分页点页码语义，卡外标题部位加件名存在
        composeRule.onNodeWithContentDescription("外套第", substring = true)
            .assertDoesNotExist()
        composeRule.onNodeWithText("外套").assertIsDisplayed()
        composeRule.onNodeWithText("羊绒大衣").assertIsDisplayed()
        // 试穿按钮热区高 48，底边 800-8-64-4+4=728（视觉底
        // 724 加热区下探 4），不占布局高。
        val tryOn = composeRule
            .onNodeWithContentDescription("试穿这套", substring = true)
            .getBoundsInRoot()
        assertTrue(
            "试穿热区高 ${tryOn.bottom - tryOn.top} 应为 48dp",
            (tryOn.bottom - tryOn.top) in 47.dp..49.dp,
        )
        assertTrue(
            "试穿热区底 ${tryOn.bottom} 应约 728dp",
            tryOn.bottom in 727.dp..729.dp,
        )
        val heart = composeRule
            .onNodeWithContentDescription("心动本套搭配")
            .getBoundsInRoot()
        assertTrue(
            "心动热区高 ${heart.bottom - heart.top} 应为 48dp",
            (heart.bottom - heart.top) in 47.dp..49.dp,
        )
    }
}
