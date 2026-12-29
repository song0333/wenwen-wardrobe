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
                    onNavigate = { navigated.add(it) },
                )
            }
        }
        // 四组一屏（Issue #675）：组名与末行不滚动即显示。
        listOf("日常", "我的偏好", "数据与隐私", "应用", "关于文文衣橱")
            .forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithText("每日搭配提醒").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("通知").performClick()
        composeRule.onNodeWithText("主题外观").performClick()
        composeRule.onNodeWithText("风格偏好").performClick()
        composeRule.onNodeWithText("试穿设置").performClick()
        composeRule.onNodeWithText("备份与恢复").performClick()
        composeRule.onNodeWithText("隐私与数据").performClick()
        composeRule.onNodeWithText("检查更新").performClick()
        composeRule.onNodeWithText("关于文文衣橱").performClick()
        assertEquals(
            listOf(
                WenwenRoute.ReminderSettings,
                WenwenRoute.NotificationSettings,
                WenwenRoute.ThemeSettings,
                WenwenRoute.Style,
                WenwenRoute.TryOnSettings,
                WenwenRoute.BackupSettings,
                WenwenRoute.PrivacySettings,
                WenwenRoute.UpdateSettings,
                WenwenRoute.AboutSettings,
            ),
            navigated,
        )
        // 09 不再内嵌外观分段、减少动效与每日提醒开关，也不四行同去备份页。
        listOf("外观模式", "减少动效", "提醒时间", "备份衣橱", "从备份恢复", "存储占用", "回收站", "当前版本", "更多设置")
            .forEach { label ->
                assertTrue(
                    label,
                    composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty(),
                )
            }
    }
}
