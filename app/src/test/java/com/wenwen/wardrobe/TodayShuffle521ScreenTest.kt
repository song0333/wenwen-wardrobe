package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.navigation.TodayRouteContent
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayOutfit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 今日只洗牌（Issue #521）：今日根页渲染洗牌四宫格、单品条与
 * 玻璃浮岛四按钮（Issue #536/#601），底栏不动；试穿带当前套，跳过记喜好信号，
 * 空态如实显示件数不拿演示套顶替。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TodayShuffle521ScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun todayRootRendersShuffleWithBottomBarAndTryOn() {
        var tryOnOutfit: TodayOutfit? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    dateLine = "12月20日 星期日",
                    onOpenTryOn = { tryOnOutfit = it },
                )
            }
        }
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("跳过这套").assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("喜欢这套搭配")
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("下一套，只换一套看，不记喜欢或跳过")
            .assertIsDisplayed()
        // 锁定圆钮与左右滑小字已删（Issue #536），长按单品条锁定
        composeRule.onNodeWithText("锁定单品").assertDoesNotExist()
        composeRule.onNodeWithText("左滑跳过 · 右滑喜欢").assertDoesNotExist()
        composeRule.onNodeWithText("试穿这套").assertIsDisplayed()
        // 底栏不动：四 Tab 仍在
        composeRule.onNodeWithText("衣橱").assertIsDisplayed()
        composeRule.onNodeWithText("搭配").assertIsDisplayed()
        composeRule.onNodeWithText("设置").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("试穿这套，带当前搭配进试穿")
            .performClick()
        assertEquals(demoShuffleOutfits.first().id, tryOnOutfit?.id)
    }

    @Test fun skipRecordsPreferenceSignal() {
        val preferences = mutableListOf<Pair<String, Boolean>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Content(demoShuffleOutfits),
                    isDemo = true,
                    dateLine = "12月20日 星期日",
                    onPreference = { outfit, liked ->
                        preferences += outfit.id to liked
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("跳过这套").performClick()
        composeRule.waitForIdle()
        assertTrue(preferences.isNotEmpty())
        assertEquals(demoShuffleOutfits.first().id to false, preferences.first())
    }

    @Test fun emptyStateShowsRealCount() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayRouteContent(
                    onNavigate = {},
                    onSelectTab = {},
                    shuffleState = ShuffleUiState.Empty(availableCount = 3),
                    isDemo = false,
                    dateLine = "12月20日 星期日",
                )
            }
        }
        composeRule.onNodeWithText("衣服还不够凑一套").assertIsDisplayed()
        composeRule.onNodeWithText("去录入衣服").assertIsDisplayed()
        composeRule.onNodeWithText("衣橱").assertIsDisplayed()
    }
}
