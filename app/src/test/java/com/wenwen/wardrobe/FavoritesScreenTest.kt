package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoriteOutfitEntry
import com.wenwen.wardrobe.ui.favorites.FavoritesScreen
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 收藏页界面（Issue #167）：演示显式注入，生产真实条目无演示徽标。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FavoritesScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun demoContent() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, {},
                    state = FavoritesUiState.Content(demoFavoriteEntries),
                    isDemo = true,
                )
            }
        }
    }

    @Test fun favoritesFilterByScene() {
        demoContent()
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
        composeRule.onNodeWithText("演示数据").assertExists()
        composeRule.onNodeWithText("共 3 套").assertExists()
        composeRule.onNodeWithContentDescription("约会").performClick()
        composeRule.onNodeWithText("这个场景还没有收藏，去搭配看看。").assertExists()
    }

    @Test fun missingItemCardPromptsAndRemovesFavorite() {
        var removed: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, { removed = it },
                    state = FavoritesUiState.Content(demoFavoriteEntries),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithContentDescription("移除这套收藏，驼色大衣通勤")
            .performClick()
        assertEquals("outfit-coat-commute", removed)
    }

    @Test fun realEntriesHaveNoDemoBadgeAndHeartRemoves() {
        var removed: String? = null
        val real = FavoriteOutfitEntry(
            id = "real-1",
            name = "我的搭配",
            dateLabel = "12月19日",
            detailLine = "奶白针织 · 直筒裤",
            coverPhotoHash = "hash-a",
            items = listOf(
                FavoriteItemThumb("a", "奶白针织", photoHash = "hash-a"),
                FavoriteItemThumb("b", "直筒裤", photoHash = "hash-b"),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, { removed = it },
                    state = FavoritesUiState.Content(listOf(real)),
                    isDemo = false,
                )
            }
        }
        composeRule.onNodeWithText("我的搭配").assertExists()
        composeRule.onNodeWithText("共 1 套").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("移除收藏，我的搭配").performClick()
        assertEquals("real-1", removed)
    }

    @Test fun emptyStateIsHonest() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen({}, {}, {}, state = FavoritesUiState.Empty)
            }
        }
        composeRule.onNodeWithText("共 0 套").assertExists()
        composeRule.onNodeWithText("还没有收藏，去洗牌看看，喜欢的整套存下来就会出现在这里。")
            .assertExists()
        composeRule.onNodeWithText("去洗牌看看").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
    }

    @Test fun errorStateRetries() {
        var retries = 0
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen(
                    {}, {}, {},
                    state = FavoritesUiState.Error("收藏没读出来，请再试一次"),
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("收藏没读出来，请再试一次").assertExists()
        composeRule.onNodeWithText("重新读取").performClick()
        assertEquals(1, retries)
    }

    @Test fun loadingStateShowsReading() {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                FavoritesScreen({}, {}, {}, state = FavoritesUiState.Loading)
            }
        }
        composeRule.onNodeWithText("正在读取收藏").assertExists()
    }
}
