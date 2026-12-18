package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.favorites.FavoritesScreen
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
class FavoritesScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun favoritesFilterByScene() {
        composeRule.setContent { WenwenWardrobeTheme(false) { FavoritesScreen({}, {}, emptySet(), {}) } }
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
        composeRule.onNodeWithContentDescription("约会").performClick()
        composeRule.onNodeWithText("这个场景还没有收藏，去搭配看看。").assertExists()
    }

    @Test fun missingItemCardPromptsAndRemovesFavorite() {
        var removed: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, setOf("outfit-coat-commute"), { removed = it },
                )
            }
        }
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithContentDescription("移除收藏，驼色大衣通勤")
            .performClick()
        assertEquals("outfit-coat-commute", removed)
        composeRule.onNodeWithText("驼色大衣通勤").assertDoesNotExist()
        // 其他收藏不受影响
        composeRule.onNodeWithText("奶白针织日常").assertExists()
    }

    @Test fun removedFavoriteStaysGoneOnReenter() {
        // 宿主记住移除集合，重新进入时传回，卡片不复现
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, setOf("outfit-coat-commute"), {},
                    removedOutfitIds = setOf("outfit-coat-commute"),
                )
            }
        }
        composeRule.onNodeWithText("驼色大衣通勤").assertDoesNotExist()
        composeRule.onNodeWithText("奶白针织日常").assertExists()
    }
}
