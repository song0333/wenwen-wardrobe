package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Issue #234 待确认总览界面：筛选、逐件、删除撤销、汇总、空态下一步。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class PendingOverviewScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun overviewShowsFilterCountsAndItems() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("全部，共 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("低把握，共 2 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("缺必填，共 0 件").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
        // 总览不显示置信百分比
        assertTrue(
            composeRule.onAllNodesWithText("%", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun tapItemOpensDetailWithoutPercentOrCropEntry() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，点开核对")
            .performClick()
        composeRule.onNodeWithText("有拿不准的地方，已标请核对").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("删除这件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一件").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("裁剪旋转").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithText("%", substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun deleteThenUndoRestoresItem() {
        var deletedIds: Set<String> = emptySet()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    onDeletedIdsChange = { deletedIds = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，点开核对")
            .performClick()
        composeRule.onNodeWithContentDescription("删除这件").performClick()
        assertEquals(setOf("pending-1"), deletedIds)
        composeRule.onNodeWithContentDescription("撤销删除").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        assertEquals(emptySet<String>(), deletedIds)
        composeRule.onNodeWithText("有拿不准的地方，已标请核对").assertIsDisplayed()
    }

    @Test fun emptyStateOffersNextSteps() {
        var wentIntake = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Empty,
                    onGoIntake = { wentIntake = true },
                    onGoToday = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("去录入").performClick()
        assertTrue(wentIntake)
        composeRule.onNodeWithContentDescription("回今日").assertIsDisplayed()
    }

    @Test fun batchSelectAllDeleteAndUndo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = demoPendingState)
            }
        }
        composeRule.onNodeWithContentDescription("批量处理").performClick()
        composeRule.onNodeWithContentDescription("全选").performClick()
        composeRule.onNodeWithText("已选 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("批量删除").performClick()
        composeRule.onNodeWithText("已批量删除 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("撤销批量删除").performClick()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
    }
}
