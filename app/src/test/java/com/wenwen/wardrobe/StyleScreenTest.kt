package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.style.StyleScreen
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class StyleScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun styleToggleAndBars() {
        composeRule.setContent { WenwenWardrobeTheme(false) { StyleScreen({}, {}) } }
        composeRule.onNodeWithContentDescription("温柔，已选中").assertExists()
        composeRule.onNodeWithContentDescription("休闲").performClick()
        composeRule.onNodeWithContentDescription("休闲，已选中").assertExists()
        composeRule.onNodeWithText("86%").assertExists()
    }
}
