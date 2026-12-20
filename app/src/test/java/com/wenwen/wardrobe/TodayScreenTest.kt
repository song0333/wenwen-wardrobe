package com.wenwen.wardrobe

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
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
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

        // 大卡右上全屏与爱心已移除（Issue #232），不挡滑动标记
        composeRule.onNodeWithContentDescription("全屏看试穿效果").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("喜欢这套搭配").assertDoesNotExist()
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
        assertEquals(listOf("不喜欢这套", "喜欢这套"), actions.map { it.label })
        // TalkBack 动作与左右滑同义并走飞出：不喜欢进下一套，再喜欢进下一套
        actions.first { it.label == "不喜欢这套" }.action()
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

    @Test fun swapOnlySwapsWithoutPreferenceAndUndoRestores() {
        // Issue #232：换一套只换不记态度；滑动后可撤销恢复
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    dateLine = "12月20日 星期日",
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        composeRule.onNodeWithText("12月20日 星期日").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("换一套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        assertEquals(emptyList<Boolean>(), preferences)

        // 底部喜欢按钮飞出后记喜好，撤销回到刚才那套
        composeRule.onNodeWithContentDescription("喜欢这套，右滑同义").performClick()
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
        composeRule.onNodeWithContentDescription("撤销刚才的滑动").performClick()
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
    }

    @Test fun undoDisabledWhileSwapAnimationRunning() {
        // 增量终审 P2：先点换套、动画期间撤销必须禁用，
        // 否则换套清凭据后撤销回调只取消落库喜欢、恢复不了状态。
        val preferences = mutableListOf<Boolean>()
        composeRule.mainClock.autoAdvance = false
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
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithContentDescription("喜欢这套，右滑同义").performClick()
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)

        composeRule.onNodeWithContentDescription("换一套搭配").performClick()
        // 换套延时 320ms 未走完：撤销入口禁用，点不动
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithContentDescription("撤销刚才的滑动")
            .assertIsNotEnabled()
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
    }

    @Test fun weatherEntryHonestWhenNoWeatherApp() {
        // Issue #232：查看天气跳本地应用，没有时明说，不显示假温度
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    dateLine = "12月20日 星期日",
                    onOpenWeather = { false },
                )
            }
        }
        composeRule.onNodeWithText("查看天气").assertIsDisplayed()
        // 热区真 44 高（增量终审 P2）：父行固定 20 不许把热区压回 20
        val weatherBounds = composeRule
            .onNodeWithContentDescription("查看天气，打开本地天气应用")
            .getBoundsInRoot()
        assertTrue(
            "天气热区高 ${weatherBounds.bottom - weatherBounds.top} 应不小于 44dp",
            weatherBounds.bottom - weatherBounds.top >= 44.dp,
        )
        // Issue #257：天气入口不得上移压住标题
        val titleBounds = composeRule.onNodeWithText("今日穿搭").getBoundsInRoot()
        assertTrue(
            "天气顶 ${weatherBounds.top} 应不高于标题底 ${titleBounds.bottom}",
            weatherBounds.top >= titleBounds.bottom,
        )
        composeRule.onNodeWithContentDescription("查看天气，打开本地天气应用")
            .performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("这台手机没找到天气应用，看不了天气。")
            .assertIsDisplayed()
    }

    @Test fun missingPartGuideShowsMissingAndImportEntry() {
        // Issue #232：非空凑不齐明说缺部位并给录入入口，不显演示套
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Empty(
                        missingLabels = listOf("下装"),
                        wardrobeCount = 46,
                    ),
                    isDemo = false,
                    dateLine = "12月20日 星期日",
                )
            }
        }
        composeRule.onNodeWithText("还差下装就能搭一套").assertIsDisplayed()
        composeRule.onNodeWithText("去录入衣服").assertIsDisplayed()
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
        composeRule.onNodeWithContentDescription("收藏这套搭配，存进收藏").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        // 提示在收藏入口下方，361x800 首屏外，断言存在即可
        org.junit.Assert.assertNotNull(
            composeRule.onNodeWithText("没存上，当前这套还在，可以再试一次。")
                .fetchSemanticsNode(),
        )
        composeRule.onNodeWithContentDescription("收藏这套搭配，存进收藏").assertIsDisplayed()
    }
}
