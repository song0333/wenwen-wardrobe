package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.match.MatchScreen
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.SaveOutfitResult
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 03 搭配页更多菜单必须给 05 洗牌真实入口，19 锁定抽屉才走得到。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun moreMenuOpensShuffle() {
        var navigated: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = { navigated = it },
                    state = MatchUiState.Content(),
                    controller = demoMatchController(),
                    isDemo = true,
                    onSaveOutfit = {
                        SaveOutfitResult.Failure(
                            "演示数据不能保存，录入真实衣服后就能保存。",
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithContentDescription("洗牌搭配，滑动发现新组合")
            .assertIsDisplayed()
            .performClick()
        assertEquals(WenwenRoute.Shuffle, navigated)
    }

    /** Issue #139：滚到底时底部次级入口必须完整可达可点，不被底栏安全区吞掉。 */
    @Test fun bottomEntriesReachableAfterScroll() {
        var navigated: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = { navigated = it },
                    state = MatchUiState.Content(),
                    controller = demoMatchController(),
                    isDemo = true,
                    onSaveOutfit = {
                        SaveOutfitResult.Failure(
                            "演示数据不能保存，录入真实衣服后就能保存。",
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("AI 补全")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("随机换一件未锁定的单品")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("查看试穿预览")
            .performScrollTo().assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.TryOn, navigated)
    }

    /** Issue #165：保存失败不显示已保存，选择保留可重试。 */
    @Test fun saveFailureKeepsSelectionAndDoesNotClaimSaved() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = MatchUiState.Content(),
                    controller = demoMatchController(),
                    isDemo = true,
                    onSaveOutfit = {
                        SaveOutfitResult.Failure(
                            "保存失败，当前选择还在，可以再试一次。",
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("保存失败，当前选择还在，可以再试一次。")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搭配已保存").assertDoesNotExist()
        composeRule.onNodeWithText("针织打底").assertExists()
    }
}
