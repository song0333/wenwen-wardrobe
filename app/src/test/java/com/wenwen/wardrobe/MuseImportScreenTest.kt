package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import com.wenwen.wardrobe.ui.museimport.MuseImportField
import com.wenwen.wardrobe.ui.museimport.MuseImportFieldRow
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MuseImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun fieldRowMergesSemanticsAndPromptsOnce() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                MuseImportFieldRow(
                    MuseImportField("season", "季节", "春 / 秋", 0.62f, required = true),
                )
            }
        }
        composeRule.onNodeWithContentDescription("季节，春 / 秋，请核对").assertIsDisplayed()
        // 合并后代语义后，行内请核对文本不单独成节点，读屏只播一次。
        assertEquals(
            0,
            composeRule.onAllNodesWithText("请核对", useUnmergedTree = false)
                .fetchSemanticsNodes().size,
        )
    }
}
