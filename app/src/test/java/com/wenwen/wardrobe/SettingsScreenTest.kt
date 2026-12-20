package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置页入口（Issue #239 重复入口清理）：09 只留入口，开关本体在二级页。
 * 本类同时是 CI 页面测试命名约定的锚点：*ScreenTest 自动进 Test 名单，
 * 新页面照此命名，不再逐个改 ci.yml。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun eachSettingHasSingleEntryAndNoDuplicateSwitches() {
        val navigated = mutableListOf<WenwenRoute>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                SettingsScreen(
                    onBack = {},
                    onNavigate = { navigated.add(it) },
                )
            }
        }
        composeRule.onNodeWithText("主题外观").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("每日搭配提醒").performScrollTo().performClick()
        composeRule.onNodeWithText("备份与恢复").performScrollTo().performClick()
        composeRule.onNodeWithText("通知").performScrollTo().performClick()
        composeRule.onNodeWithText("隐私与数据").performScrollTo().performClick()
        assertEquals(
            listOf(
                WenwenRoute.ThemeSettings,
                WenwenRoute.ReminderSettings,
                WenwenRoute.BackupSettings,
                WenwenRoute.NotificationSettings,
                WenwenRoute.PrivacySettings,
            ),
            navigated,
        )
        // 09 不再内嵌外观分段、减少动效与每日提醒开关，也不四行同去备份页。
        listOf("外观模式", "减少动效", "提醒时间", "备份衣橱", "从备份恢复", "存储占用", "回收站")
            .forEach { label ->
                assertTrue(
                    label,
                    composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty(),
                )
            }
    }
}
