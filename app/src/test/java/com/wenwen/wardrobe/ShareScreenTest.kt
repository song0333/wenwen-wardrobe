package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.share.ShareScreen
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
class ShareScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun shareCopyFeedback() {
        composeRule.setContent { WenwenWardrobeTheme(false) { ShareScreen({}, {}) } }
        composeRule.onNodeWithText("驼色大衣配奶白针织，温柔又利落。").assertExists()
        composeRule.onNodeWithContentDescription("复制文案").performClick()
        composeRule.onNodeWithText("文案已复制").assertExists()
    }
}
