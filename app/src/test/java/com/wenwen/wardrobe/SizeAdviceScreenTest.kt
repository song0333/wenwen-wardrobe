package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.ui.size.SizeAdviceScreen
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
class SizeAdviceScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun sizeAdviceShowsFiveItems() {
        composeRule.setContent { WenwenWardrobeTheme(false) { SizeAdviceScreen({}, {}) } }
        composeRule.onNodeWithText("165cm").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣偏大").assertExists()
        composeRule.onNodeWithContentDescription("乐福鞋偏小").assertExists()
    }
}
