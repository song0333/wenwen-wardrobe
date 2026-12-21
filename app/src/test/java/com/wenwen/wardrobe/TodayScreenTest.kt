package com.wenwen.wardrobe

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
        assertEquals(listOf("不喜欢，等同向左滑", "喜欢，等同向右滑"), actions.map { it.label })
        // TalkBack 动作与左右滑同义并走飞出：不喜欢进下一套，再喜欢进下一套
        actions.first { it.label == "不喜欢，等同向左滑" }.action()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        hero.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .first { it.label == "喜欢，等同向右滑" }.action()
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

    @Test fun visiblePreferenceButtonsRemovedAndSmallDragRebounds() {
        // Issue #363：删喜欢/不喜欢可见按钮，保留左右滑与
        // TalkBack 自定义动作；小拖未过 72dp 阈值回弹不记喜好。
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
        composeRule.onNodeWithContentDescription("不喜欢这套，左滑同义").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("喜欢这套，右滑同义").assertDoesNotExist()
        composeRule.onNodeWithText("左滑不喜欢 · 右滑喜欢").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput {
                swipe(start = center, end = center + Offset(30f, 0f), durationMillis = 200)
            }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
        assertEquals(emptyList<Boolean>(), preferences)
    }

    @Test fun reduceMotionSwipeStillRecordsPreferenceAndUndoExpires() {
        // 终审 P1：减少动效不位移，但左右滑入口保留；撤回 5 秒到期消失。
        val preferences = mutableListOf<Boolean>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    reduceMotion = true,
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeRight() }
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").assertIsDisplayed()
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(5_200)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").assertDoesNotExist()
        // 到期只清入口，已记喜欢不回滚
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
    }

    @Test fun undoCountdownPausesWhileUndoHasSemanticsFocus() {
        // 终审 P1：TalkBack 焦点停在撤回上时 5 秒倒计时暂停，
        // 用语义 RequestFocus 模拟无障碍焦点落到撤回。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeRight() }
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤回刚才的滑动")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(6_000)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").assertIsDisplayed()
        // 焦点暂停上限 30 秒：无解除回调也不会无限挂住入口。
        composeRule.mainClock.advanceTimeBy(30_000)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").assertDoesNotExist()
    }

    @Test fun todayLayout363MeasurementsAndFavoriteBookmark() {
        // Issue #363 量测：天气热区 48、双按钮平分高 48 间距 12、
        // 书签热区 48 距右 16、昨日卡首屏露出、收藏提示进反馈槽。
        var favorited: Boolean? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    dateLine = "12月20日 星期日",
                    onToggleFavorite = { _, target -> favorited = target; null },
                )
            }
        }
        val weather = composeRule
            .onNodeWithContentDescription("查看天气，打开本地天气应用")
            .getBoundsInRoot()
        assertTrue("天气热区高 ${weather.bottom - weather.top}", weather.bottom - weather.top >= 48.dp)
        assertTrue("天气距右 ${361.dp - weather.right}", 361.dp - weather.right <= 17.dp)

        val swap = composeRule.onNodeWithContentDescription("换一套搭配").getBoundsInRoot()
        val wear = composeRule.onNodeWithContentDescription("就穿这套").getBoundsInRoot()
        assertTrue("换一套宽 ${swap.right - swap.left}", swap.right - swap.left >= 157.dp)
        assertTrue("就穿宽 ${wear.right - wear.left}", wear.right - wear.left >= 157.dp)
        assertTrue("双按钮等宽差", kotlin.math.abs((swap.right - swap.left).value - (wear.right - wear.left).value) <= 1f)
        assertTrue("双按钮高", swap.bottom - swap.top >= 48.dp && wear.bottom - wear.top >= 48.dp)
        assertTrue("双按钮间距 ${wear.left - swap.right}", wear.left - swap.right >= 11.dp && wear.left - swap.right <= 13.dp)
        assertTrue("换一套左距 ${swap.left}", swap.left <= 17.dp)
        assertTrue("就穿右距 ${361.dp - wear.right}", 361.dp - wear.right <= 17.dp)

        val bookmark = composeRule.onNodeWithContentDescription("收藏本套搭配").getBoundsInRoot()
        assertTrue("书签热区宽 ${bookmark.right - bookmark.left}", bookmark.right - bookmark.left >= 48.dp)
        assertTrue("书签热区高 ${bookmark.bottom - bookmark.top}", bookmark.bottom - bookmark.top >= 48.dp)
        assertTrue("书签距右 ${361.dp - bookmark.right}", 361.dp - bookmark.right <= 17.dp)

        composeRule.onNodeWithText("昨天穿什么？").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("收藏本套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        assertEquals(true, favorited)
        composeRule.onNodeWithText("已收藏，保存以后穿。").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("取消收藏本套搭配").assertIsDisplayed()
        // 收藏不影响喜欢：页码与当前套不变
        composeRule.onNodeWithText("1 / 10").assertIsDisplayed()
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

        // 右滑记喜好，撤回到刚才那套（Issue #363 撤回文案）
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeRight() }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("3 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动").performClick()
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
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .performTouchInput { swipeRight() }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        assertEquals(listOf(true), preferences)

        composeRule.onNodeWithContentDescription("换一套搭配").performClick()
        // 换套延时 320ms 未走完：撤销入口禁用，点不动
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithContentDescription("撤回刚才的滑动")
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
        // Issue #401：天气胶囊去文字只放图标，TalkBack 播报查看天气
        composeRule.onNodeWithText("查看天气").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("查看天气，打开本地天气应用")
            .assertIsDisplayed()
        // Issue #363：天气胶囊右上角，热区真 48 高、距右 16dp
        val weatherBounds = composeRule
            .onNodeWithContentDescription("查看天气，打开本地天气应用")
            .getBoundsInRoot()
        assertTrue(
            "天气热区高 ${weatherBounds.bottom - weatherBounds.top} 应不小于 48dp",
            weatherBounds.bottom - weatherBounds.top >= 48.dp,
        )
        assertTrue(
            "天气距右 ${361.dp - weatherBounds.right} 应约 16dp",
            361.dp - weatherBounds.right <= 17.dp,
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
        composeRule.onNodeWithText("单品照片").assertIsDisplayed()
        composeRule.onNodeWithText("真外套").assertIsDisplayed()
        // 收藏回写失败：状态不翻，提示可见可重试
        composeRule.onNodeWithContentDescription("收藏本套搭配").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        // 提示在收藏入口下方，361x800 首屏外，断言存在即可
        org.junit.Assert.assertNotNull(
            composeRule.onNodeWithText("没存上，当前这套还在，可以再试一次。")
                .fetchSemanticsNode(),
        )
        composeRule.onNodeWithContentDescription("收藏本套搭配").assertIsDisplayed()
    }
}
