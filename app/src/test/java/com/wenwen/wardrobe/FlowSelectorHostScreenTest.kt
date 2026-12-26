package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 宿主导航集成实证（PR #117 codex 评审 P2-3）：
 * 03 搭配部位行进 18、提交回写返回 03；锁定部位拒绝进入；
 * 05 洗牌锁定进 19、整组应用返回 05。演示会话与生产导航同一路径。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FlowSelectorHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun launchToMatch() {
        // 演示会话显式开启（Issue #165）：生产缺仓储不再冒充演示池。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WenwenApp(demoSession = true) }
        }
        composeRule.onNodeWithContentDescription("搭配").performClick()
        composeRule.onNodeWithText("心动").assertIsDisplayed()
    }

    @Test fun tapItemOpensDetailAndEmptySlotSelectorWritesBack() {
        launchToMatch()
        // Issue #599：点按已有单品进大图详情，不再进选择器。
        composeRule.onNodeWithContentDescription("下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("单品详情")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("心动").assertIsDisplayed()
        // 横滑下装带到不穿空位（西裤、牛仔裤、半裙后空位），
        // 空槽点按仍进 18 选择器，提交回写返回搭配页。
        listOf(
            "下装，直筒西裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
            "下装，直筒牛仔裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .performTouchInput {
                swipe(center, Offset(center.x - 400f, center.y), 250)
            }
            composeRule.waitForIdle()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("已留空 · 不穿")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已留空 · 不穿").performClick()
        composeRule.onNodeWithText("换一件下装").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("直筒牛仔裤，四季").performClick()
        composeRule.onNodeWithText("就换这件").performClick()
        composeRule.onNodeWithText("心动").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("直筒牛仔裤").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun lockedSlotTapOpensDetail() {
        launchToMatch()
        // Issue #599：锁定单品点按同样进详情；锁定只防自动改，
        // 亲手横滑换件与双击解锁仍可用。
        composeRule.onNodeWithContentDescription("上衣，针织打底，已锁定，点按看详情，双击解锁，横滑换件，长按选动作")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("单品详情")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun aiCompleteStaysOnMatchPage() {
        launchToMatch()
        // Issue #598：顶栏只留 AI 补全，洗牌图标已移除；
        // 演示套已选齐，补全后仍留在搭配页且锁定上衣不动。
        composeRule
            .onNodeWithContentDescription("洗牌未锁部位，锁定的单品不动")
            .assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription("AI 补全，只填空位，不替换已选单品")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("针织打底").assertIsDisplayed()
        composeRule.onNodeWithText("心动").assertIsDisplayed()
    }
}
