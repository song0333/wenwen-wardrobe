package com.wenwen.wardrobe

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.TodayScreen
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 今日大卡左右滑实证（Issue #137）：真实手势链路，不只测纯逻辑。
 * 左滑跳过、右滑喜欢，都进下一套并收集喜好；竖滑不切换，
 * 卡内喜欢按钮仍可点，演示套可见标注「演示」。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TodayScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun heroSwipeLeftSkipRightLikeAndDemoLabelVisible() {
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        // 演示套普通界面可见标注，不只写无障碍文案
        composeRule.onNodeWithText("试穿效果 · 演示").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("羊绒大衣").assertIsDisplayed()

        val hero = composeRule.onNodeWithContentDescription(
            "演示素材，试穿效果，共 5 件单品",
        )
        // 左滑跳过进下一套，喜好回调记 false
        hero.performTouchInput { swipeLeft() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("米色风衣").assertIsDisplayed()
        assertEquals(listOf(false), preferences)

        // 右滑喜欢进下一套，喜好回调记 true
        hero.performTouchInput { swipeRight() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(false, true), preferences)

        // 卡内爱心保留原有喜欢切换：不被手势层挡住，不换卡，
        // 不记滑动喜好（评审 P1，喜好收集只走左右滑）
        composeRule.onNodeWithContentDescription("喜欢这套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(false, true), preferences)
    }

    @Test fun heroTalkBackCustomActionsSkipAndLike() {
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        val hero = composeRule.onNodeWithContentDescription(
            "演示素材，试穿效果，共 5 件单品",
        )
        val actions = hero.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("跳过这套", "喜欢这套"), actions.map { it.label })
        // TalkBack 动作与左右滑同义：跳过进下一套，再喜欢进下一套
        actions.first { it.label == "跳过这套" }.action()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        hero.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .first { it.label == "喜欢这套" }.action()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(false, true), preferences)
    }

    @Test fun heroVerticalSwipeDoesNotSwitchOutfit() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { TodayScreen(onNavigate = {}, initialState = TodayUiState.Content(demoDailyOutfits), isDemo = true) }
        }
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("1 / 10").assertExists()
    }

    @Test fun preferenceButtonsEquivalentToSwipeAndSmallDragRebounds() {
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        // 小拖未过阈值回弹，不换卡、不记喜好（Issue #150）
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput {
                swipe(start = center, end = center + Offset(30f, 0f), durationMillis = 200)
            }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        assertEquals(emptyList<Boolean>(), preferences)

        // 底部不喜欢/喜欢按钮与左右滑等价
        composeRule.onNodeWithContentDescription("不喜欢这套，左滑同义").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("喜欢这套，右滑同义").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(false, true), preferences)
    }

    @Test fun errorRetryCallsHostAndRealOutfitShowsPlaceholderNotDemo() {
        // Issue #169：失败重试走宿主重读，不塞演示套；真实套缺图
        // 显示占位与「本套单品」，不冒充试穿效果演示图。
        var retries = 0
        val realOutfit = TodayOutfit(
            id = "recommended-real",
            weatherLine = "",
            reason = "真实理由一句话。",
            items = listOf(
                TodayItem("真外套", "驼色", GarmentKind.COAT, id = "r-outer"),
                TodayItem("真上衣", "奶白", GarmentKind.TOP, id = "r-top"),
                TodayItem("真下装", "浅灰", GarmentKind.BOTTOM, id = "r-bottom"),
                TodayItem("真鞋", "黑色", GarmentKind.SHOES, id = "r-shoes"),
                TodayItem("真包", "棕色", GarmentKind.BAG, id = "r-bag"),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Error(
                        message = "衣橱读不出来了，刚才那套还在，重新读取试试。",
                        retainedOutfit = realOutfit,
                    ),
                    isDemo = false,
                    onRetry = { retries++ },
                    onToggleFavorite = { _, _ -> "没存上，当前这套还在，可以再试一次。" },
                )
            }
        }
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
        // 保留的真实套仍在，没有被演示套顶掉
        composeRule.onNodeWithText("本套单品").assertIsDisplayed()
        composeRule.onNodeWithText("真外套").assertIsDisplayed()
        // 收藏回写失败：状态不翻，提示可见可重试
        composeRule.onNodeWithContentDescription("收藏这套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        // 提示在收藏入口下方，361x800 首屏外，断言存在即可
        org.junit.Assert.assertNotNull(
            composeRule.onNodeWithText("没存上，当前这套还在，可以再试一次。")
                .fetchSemanticsNode(),
        )
        composeRule.onNodeWithContentDescription("收藏这套搭配").assertIsDisplayed()
    }
}
