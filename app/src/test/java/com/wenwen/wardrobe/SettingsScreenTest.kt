package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.settings.SettingsScreen
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置页交互：外观模式三档可点选。361dp 宽和截图同一定义。
 * 本类同时是 CI 页面测试命名约定的锚点：*ScreenTest 自动进 Test 名单，
 * 新页面照此命名，不再逐个改 ci.yml。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun appearanceOptionsAreShownAndSelectable() {
        val picked = mutableListOf<AppearanceMode>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                SettingsScreen(
                    appearance = AppearanceMode.System,
                    onAppearanceChange = { picked.add(it) },
                    onBack = {},
                    showUpdateCard = false,
                )
            }
        }
        composeRule.onNodeWithText("外观模式").assertIsDisplayed()
        composeRule.onNodeWithText("跟随系统").assertIsDisplayed()
        composeRule.onNodeWithText("亮色").performClick()
        composeRule.onNodeWithText("暗色").performClick()
        assertEquals(listOf(AppearanceMode.Light, AppearanceMode.Dark), picked)
    }
}
