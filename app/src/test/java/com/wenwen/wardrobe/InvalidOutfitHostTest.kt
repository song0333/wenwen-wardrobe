package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 22 宿主入口实证（Issue #126 线 B）：今日试穿进收藏，失效卡带 outfitId
 * 进 22；换一件进 18 选择器回写后回 22 显示已修复，返回收藏徽标消失；
 * AI 补同一真源回写。演示会话与生产导航同一路径。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class InvalidOutfitHostTest {
    @get:Rule val composeRule = createComposeRule()

    private fun launchToInvalidFromFavorites() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onNodeWithContentDescription("试穿效果，共 5 件单品", substring = true)
            .performClick()
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("收藏搭配").performClick()
        composeRule.onNodeWithText("需要调整").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("驼色大衣通勤，需要调整，点按处理")
            .performClick()
        composeRule.onNodeWithText("搭配需要调整").assertIsDisplayed()
        composeRule.onNodeWithText("「白衬衫」已改为洗衣中", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("受影响：收藏 1 套、喜欢 1 套、周三计划")
            .assertIsDisplayed()
    }

    @Test fun favoritesInvalidCardReplaceViaSelectorWritesBack() {
        launchToInvalidFromFavorites()
        composeRule.onNodeWithContentDescription("换一件，替换白衬衫").performClick()
        composeRule.onNodeWithText("换一件上衣").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("针织打底，可穿 · 四季").performClick()
        composeRule.onNodeWithText("就换这件").performClick()
        // 回原 22，已修复分列且恢复可用。
        composeRule.onNodeWithText("搭配需要调整").assertIsDisplayed()
        composeRule.onNodeWithText("已修复：白衬衫换成「针织打底」").assertIsDisplayed()
        composeRule.onNodeWithText("仍不可用：无，这套恢复可用").assertIsDisplayed()
        // 返回收藏，同一真源已修复，徽标消失。
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("驼色大衣通勤").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("需要调整").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun favoritesInvalidCardAiFillWritesBack() {
        launchToInvalidFromFavorites()
        composeRule.onNodeWithText("AI 补一件相近的").performClick()
        composeRule.onNodeWithText("已修复：白衬衫换成「针织打底」").assertIsDisplayed()
        composeRule.onNodeWithText("仍不可用：无，这套恢复可用").assertIsDisplayed()
    }

    @Test fun selectorCancelReturnsToInvalidUnchanged() {
        launchToInvalidFromFavorites()
        composeRule.onNodeWithContentDescription("换一件，替换白衬衫").performClick()
        composeRule.onNodeWithText("换一件上衣").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("搭配需要调整").assertIsDisplayed()
        composeRule.onNodeWithText("还没选新的，原搭配保留不改").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("换一件，替换白衬衫").assertIsDisplayed()
    }

    // ------------------------------------------------------------ 证据录制
    // 设 INVALID_EVIDENCE_DIR 后本地录制 361x800 亮暗，CI 不设自动跳过。

    private fun captureEvidence(
        name: String,
        dark: Boolean,
        page: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val dir = System.getenv("INVALID_EVIDENCE_DIR")
        assumeTrue("未设 INVALID_EVIDENCE_DIR，跳过证据录制", !dir.isNullOrBlank())
        val outDir = File(dir!!).apply { mkdirs() }
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = dark) { page() } }
        composeRule.onRoot().captureRoboImage(
            filePath = File(
                outDir, "invalid-$name-${if (dark) "dark" else "light"}.png",
            ).absolutePath,
        )
    }

    @androidx.compose.runtime.Composable
    private fun favoritesInvalid() {
        com.wenwen.wardrobe.ui.favorites.FavoritesScreen(
            {}, {}, setOf("outfit-coat-commute"), {},
        )
    }

    @androidx.compose.runtime.Composable
    private fun likesInvalid() {
        com.wenwen.wardrobe.ui.likes.LikesScreen(
            {}, {}, setOf("outfit-coat-commute"), {},
        )
    }

    @androidx.compose.runtime.Composable
    private fun weekInvalid() {
        val today = java.time.LocalDate.of(2025, 12, 17)
        val state = com.wenwen.wardrobe.ui.weekplan.WeekPlanUiState.Content(
            today = today,
            days = com.wenwen.wardrobe.ui.weekplan.WeekPlanController
                .weekDates(today).map { date ->
                    if (date == today) {
                        com.wenwen.wardrobe.ui.weekplan.DayPlan(
                            date, "驼色大衣 + 白衬衫",
                            com.wenwen.wardrobe.ui.weekplan.DayPlanState.TODAY,
                            com.wenwen.wardrobe.R.drawable.demo_item_coat,
                            com.wenwen.wardrobe.R.drawable.demo_item_shirt,
                            outfitId = "outfit-coat-commute",
                            outfitInvalid = true,
                        )
                    } else {
                        com.wenwen.wardrobe.ui.weekplan.DayPlan(
                            date, null,
                            com.wenwen.wardrobe.ui.weekplan.DayPlanState.UNPLANNED,
                        )
                    }
                },
        )
        com.wenwen.wardrobe.ui.weekplan.WeekPlanScreen(
            onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {},
            initialState = state,
        )
    }

    @androidx.compose.runtime.Composable
    private fun invalidContent(repaired: Boolean) {
        val store = com.wenwen.wardrobe.ui.flowedit.demoOutfitSessionStore()
        if (repaired) store.aiFill("outfit-coat-commute")
        com.wenwen.wardrobe.ui.flowedit.InvalidOutfitScreen(
            onBack = {},
            initialState = store.resolveState("outfit-coat-commute"),
            onReplaceItem = {}, onAiFill = {}, onKeepWaiting = {},
            isDemo = true,
        )
    }

    @Test fun captureFavoritesInvalidLight() =
        captureEvidence("favorites", false) { favoritesInvalid() }
    @Test fun captureFavoritesInvalidDark() =
        captureEvidence("favorites", true) { favoritesInvalid() }
    @Test fun captureLikesInvalidLight() =
        captureEvidence("likes", false) { likesInvalid() }
    @Test fun captureLikesInvalidDark() =
        captureEvidence("likes", true) { likesInvalid() }
    @Test fun captureWeekInvalidLight() =
        captureEvidence("week", false) { weekInvalid() }
    @Test fun captureWeekInvalidDark() =
        captureEvidence("week", true) { weekInvalid() }
    @Test fun captureInvalidContentLight() =
        captureEvidence("content", false) { invalidContent(false) }
    @Test fun captureInvalidContentDark() =
        captureEvidence("content", true) { invalidContent(false) }
    @Test fun captureInvalidRepairedLight() =
        captureEvidence("repaired", false) { invalidContent(true) }
    @Test fun captureInvalidRepairedDark() =
        captureEvidence("repaired", true) { invalidContent(true) }
}
