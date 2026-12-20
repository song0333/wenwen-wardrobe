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
import com.wenwen.wardrobe.ui.match.MatchSlot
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

    /** Issue #239：收藏/喜欢入口常驻搭配页页头下，不加 Tab 也走得到。 */
    @Test fun favoritesAndLikesEntriesNavigate() {
        var navigated: WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = { navigated = it },
                    state = MatchUiState.Content(),
                    controller = demoMatchController(),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("打开收藏")
            .assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.Favorites, navigated)
        composeRule.onNodeWithContentDescription("打开喜欢")
            .assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.Likes, navigated)
    }

    /**
     * Issue #235：AI 补全与保存常驻底栏上方，首屏不滚动就可见可点；
     * 随机换一件、查看预览在滚动区，滚到底完整可达不被底栏吞掉。
     */
    @Test fun stickyActionsVisibleAndBottomEntriesReachable() {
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
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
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
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("保存失败，当前选择还在，可以再试一次。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搭配已保存").assertDoesNotExist()
        composeRule.onNodeWithText("针织打底").assertExists()
    }

    /** Issue #235：配饰留空不满五件点保存能发起落库，不再拦选齐。 */
    @Test fun partialOutfitSaveReachesHost() {
        var saveRequests = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = MatchUiState.Content(),
                    controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY),
                    isDemo = true,
                    onSaveOutfit = {
                        saveRequests++
                        SaveOutfitResult.Failure(
                            "演示数据不能保存，录入真实衣服后就能保存。",
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, saveRequests)
        composeRule.onNodeWithText("演示数据不能保存，录入真实衣服后就能保存。")
            .assertIsDisplayed()
    }
}
