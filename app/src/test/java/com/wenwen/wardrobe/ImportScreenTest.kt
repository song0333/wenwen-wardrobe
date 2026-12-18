package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.importpage.ImportScreen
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
class ImportScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun importShowsEntriesAndSelects() {
        composeRule.setContent { WenwenWardrobeTheme(false) { ImportScreen({}, {}) } }
        composeRule.onNodeWithText("常穿24/30件").assertExists()
        composeRule.onNodeWithText("80%").assertExists()
        composeRule.onNodeWithContentDescription("待确认").performClick()
        composeRule.onNodeWithContentDescription("开始待确认").assertExists()
    }
}
