package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
 * 设置二级入口宿主集成实证（Issue #88）：衣橱进 09 设置，
 * 七个入口逐一到达 23–29、无底栏、返回 09。
 * 24 只进页面不点检查，避免测试联网。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SettingsDetailHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun launchToSettings() {
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithText("外观模式").assertIsDisplayed()
    }

    private fun openAndBack(entry: String, marker: String, scroll: Boolean = false) {
        val node = composeRule.onNodeWithText(entry)
        if (scroll) node.performScrollTo()
        node.performClick()
        composeRule.onNodeWithText(marker).assertIsDisplayed()
        // 二级页无底栏：底栏衣橱 Tab 不在语义树里
        assertTrue(
            composeRule.onAllNodesWithContentDescription("衣橱")
                .fetchSemanticsNodes().isEmpty(),
        )
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("外观模式").assertIsDisplayed()
    }

    @Test fun allSevenSettingsEntriesOpenAndReturn() {
        launchToSettings()
        openAndBack("提醒时间", "每天最多一条，不催不愧疚")
        openAndBack("备份衣橱", "照片和记录都在本机", scroll = true)
        openAndBack("检查更新", "更新渠道", scroll = true)
        openAndBack("关于文文衣橱", "设计与规范", scroll = true)
        openAndBack("主题外观", "底栏形态", scroll = true)
        openAndBack("通知", "更新可用", scroll = true)
        openAndBack("隐私与数据", "导出我的数据", scroll = true)
    }
}
