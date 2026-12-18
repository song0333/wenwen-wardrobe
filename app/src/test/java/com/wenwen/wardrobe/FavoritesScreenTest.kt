package com.wenwen.wardrobe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.favorites.FavoritesScreen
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
class FavoritesScreenTest {
    @get:Rule val composeRule = createComposeRule()
    @Test fun favoritesFilterByScene() {
        composeRule.setContent { WenwenWardrobeTheme(false) { FavoritesScreen({}, {}) } }
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
        composeRule.onNodeWithContentDescription("约会").performClick()
        composeRule.onNodeWithText("这个场景还没有收藏，去搭配看看。").assertExists()
    }
}
