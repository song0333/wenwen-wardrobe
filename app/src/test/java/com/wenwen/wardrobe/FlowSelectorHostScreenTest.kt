package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        composeRule.onNodeWithText("选择单品").assertIsDisplayed()
    }

    @Test fun matchSlotOpensSelectorAndSubmitWritesBack() {
        launchToMatch()
        // 下装未锁定，点行进 18
        composeRule.onNodeWithContentDescription("下装，直筒西裤，未锁定，点按替换")
            .performClick()
        composeRule.onNodeWithText("换一件下装").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("直筒牛仔裤，四季").performClick()
        composeRule.onNodeWithText("就换这件").performClick()
        // 回到 03 且下装已更新
        composeRule.onNodeWithText("选择单品").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("直筒牛仔裤").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun lockedSlotManualSelectorAllowed() {
        launchToMatch()
        // Issue #441：锁定只防自动改，亲手点锁定行进选择页换/留空/AI 挑
        composeRule.onNodeWithContentDescription("上衣，针织打底，已锁定")
            .performClick()
        composeRule.onNodeWithText("换一件上衣").assertIsDisplayed()
        composeRule.onNodeWithText("不穿这一件").assertIsDisplayed()
        composeRule.onNodeWithText("让 AI 挑一件").assertIsDisplayed()
    }

    @Test fun shuffleLockDrawerAppliesAndReturns() {
        launchToMatch()
        composeRule
            .onNodeWithContentDescription("洗牌并刷新搭配，重搭整套，锁定的单品不动")
            .performClick()
        composeRule.onNodeWithContentDescription("锁定这件单品：奶油开衫").performClick()
        composeRule.onNodeWithText("锁定喜欢的单品").assertIsDisplayed()
        composeRule.onNodeWithText("按锁定继续洗牌").performClick()
        // 整组应用成功回 05 洗牌
        composeRule.onNodeWithText("滑动发现新组合").assertIsDisplayed()
    }
}
