package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.likes.LikesScreen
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
class LikesScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun likesShowsOutfits() {
        composeRule.setContent { WenwenWardrobeTheme(false) { LikesScreen({}, {}, emptySet(), {}) } }
        composeRule.onNodeWithText("柔和通勤").assertExists()
        composeRule.onNodeWithText("共 12 套 · 洗牌时喜欢的").assertExists()
    }

    @Test fun missingItemCardPromptsAndRemovesLike() {
        var removed: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen({}, {}, setOf("outfit-coat-commute"), { removed = it })
            }
        }
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithContentDescription("移除喜欢，柔和通勤")
            .performClick()
        assertEquals("outfit-coat-commute", removed)
        composeRule.onNodeWithText("柔和通勤").assertDoesNotExist()
        composeRule.onNodeWithText("周末轻松").assertExists()
    }

    @Test fun removedLikeStaysGoneOnReenter() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                LikesScreen(
                    {}, {}, setOf("outfit-coat-commute"), {},
                    removedOutfitIds = setOf("outfit-coat-commute"),
                )
            }
        }
        composeRule.onNodeWithText("柔和通勤").assertDoesNotExist()
        composeRule.onNodeWithText("周末轻松").assertExists()
    }
}
