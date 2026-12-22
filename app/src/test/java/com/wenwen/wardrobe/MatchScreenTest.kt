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

/** 03 搭配页 Issue #364 定版：顶栏双图标、五行全露、去假入口。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchScreenTest {
    @get:Rule val composeRule = createComposeRule()

    /** Issue #364：顶栏收藏在前洗牌在后，洗牌进 05 洗牌页，无更多无返回。 */
    @Test fun headerDualIconsShuffleNavigates() {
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
        composeRule.onNodeWithContentDescription("更多操作").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("打开搭配收藏").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("收藏本套搭配").assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("洗牌并刷新搭配，重搭整套，锁定的单品不动")
            .assertIsDisplayed().performClick()
        assertEquals(WenwenRoute.Shuffle, navigated)
    }

    /** Issue #364：361x800 五行全露，配饰行完整在首屏，双按钮等宽。 */
    @Test fun fiveRowsVisibleAndButtonsEqualWidth() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MatchScreen(
                    onNavigate = {},
                    state = MatchUiState.Content(),
                    controller = demoMatchController(),
                    isDemo = true,
                )
            }
        }
        listOf("上衣", "下装", "外套", "鞋", "配饰").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("小号托特包").assertIsDisplayed()
        composeRule.onNodeWithText("5 个部位").assertDoesNotExist()
        composeRule.onNodeWithText("查看预览").assertDoesNotExist()
        composeRule.onNodeWithText("预览效果").assertDoesNotExist()
        composeRule.onNodeWithText("AI 补全只填空位，不替换已选单品")
            .assertIsDisplayed()
        val density = composeRule.density
        val ai = composeRule.onNodeWithContentDescription("AI 补全")
            .fetchSemanticsNode().boundsInRoot
        val save = composeRule.onNodeWithContentDescription("保存这套搭配")
            .fetchSemanticsNode().boundsInRoot
        with(density) {
            assertEquals(158.5f, ai.width.toDp().value, 1f)
            assertEquals(ai.width, save.width, 2f)
            assertEquals(48f, ai.height.toDp().value, 1f)
            assertEquals(12f, (save.left - ai.right).toDp().value, 1f)
        }
        val bookmark = composeRule.onNodeWithContentDescription("收藏本套搭配")
            .fetchSemanticsNode().boundsInRoot
        val shuffle = composeRule
            .onNodeWithContentDescription("洗牌并刷新搭配，重搭整套，锁定的单品不动")
            .fetchSemanticsNode().boundsInRoot
        with(density) {
            assertEquals(48f, bookmark.width.toDp().value, 1f)
            assertEquals(48f, shuffle.height.toDp().value, 1f)
            assertEquals(8f, (shuffle.left - bookmark.right).toDp().value, 1f)
        }
    }

    /**
     * Issue #364：随机换一件在选择单品标题行，试穿入口在预览条下方主按钮，整卡同一入口，
     * 双按钮常驻首屏。
     */
    @Test fun stickyActionsRandomAndTryOnReachable() {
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
        composeRule
            .onNodeWithContentDescription("随机换一件，只换已选未锁定的单品")
            .assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("试穿这套，当前搭配共 5 件")
            .assertIsDisplayed().performClick()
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
