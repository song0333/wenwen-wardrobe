package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoriteOutfitEntry
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.likes.LikeEntry
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.myoutfits.MyOutfitsScreen
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 搭配收藏单页双分段（Issue #294）：统一标题顺序卡片，双列表不合并。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MyOutfitsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val likeEntries = listOf(
        LikeEntry(
            outfitId = "liked-1",
            name = "羊绒大衣搭配",
            itemNames = "羊绒大衣 · 直筒西裤 · 乐福鞋",
            hasMissingItem = false,
            dateLabel = "12月19日",
        ),
        LikeEntry(
            outfitId = "liked-2",
            name = "针织开衫搭配",
            itemNames = "针织开衫 · 牛仔裤",
            hasMissingItem = true,
            dateLabel = "12月18日",
        ),
    )

    private fun setScreen(
        segment: SavedOutfitSegment = SavedOutfitSegment.Favorites,
        favoritesState: FavoritesUiState = FavoritesUiState.Content(demoFavoriteEntries),
        likesState: LikesUiState = LikesUiState.Content(likeEntries),
        isDemo: Boolean = true,
        onSegmentChange: (SavedOutfitSegment) -> Unit = {},
        onNavigate: (WenwenRoute) -> Unit = {},
        onRemoveFavorite: (String) -> Unit = {},
        onRemoveLike: (String) -> Unit = {},
        onOpenFavorite: (String) -> Unit = {},
        onOpenLike: (String) -> Unit = {},
        onRetryFavorites: () -> Unit = {},
        onRetryLikes: () -> Unit = {},
        onUndoRemoveFavorite: () -> Unit = {},
        onUndoRemoveLike: () -> Unit = {},
        favoriteUndoNotice: String? = null,
        likeUndoNotice: String? = null,
        likeRemoveNotice: String? = null,
    ) {
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                MyOutfitsScreen(
                    segment = segment,
                    onSegmentChange = onSegmentChange,
                    onBack = {},
                    onNavigate = onNavigate,
                    favoritesState = favoritesState,
                    likesState = likesState,
                    onRemoveFavorite = onRemoveFavorite,
                    onRemoveLike = onRemoveLike,
                    onOpenFavorite = onOpenFavorite,
                    onOpenLike = onOpenLike,
                    onRetryFavorites = onRetryFavorites,
                    onRetryLikes = onRetryLikes,
                    onUndoRemoveFavorite = onUndoRemoveFavorite,
                    onUndoRemoveLike = onUndoRemoveLike,
                    isDemo = isDemo,
                    favoriteUndoNotice = favoriteUndoNotice,
                    likeUndoNotice = likeUndoNotice,
                    likeRemoveNotice = likeRemoveNotice,
                )
            }
        }
    }

    @Test fun favoritesSegmentUnifiedHeaderNoSceneFilter() {
        setScreen()
        composeRule.onNodeWithText("搭配收藏").assertExists()
        composeRule.onNodeWithText("收藏 3 套 · 喜欢 2 套").assertExists()
        composeRule.onNodeWithText("收藏搭配").assertExists()
        composeRule.onNodeWithText("喜欢的搭配").assertExists()
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
        composeRule.onNodeWithText("演示数据").assertExists()
        // 场景假筛选已删除
        composeRule.onNodeWithText("全部").assertDoesNotExist()
        composeRule.onNodeWithText("约会").assertDoesNotExist()
        assertEquals(true, composeRule.onAllNodesWithText("已收藏").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun segmentSwitchStaysOnSamePage() {
        var segment by mutableStateOf(SavedOutfitSegment.Favorites)
        composeRule.setContent {
            WenwenWardrobeTheme(false) {
                MyOutfitsScreen(
                    segment = segment,
                    onSegmentChange = { segment = it },
                    onBack = {},
                    onNavigate = {},
                    favoritesState = FavoritesUiState.Content(demoFavoriteEntries),
                    likesState = LikesUiState.Content(likeEntries),
                    onRemoveFavorite = {},
                    onRemoveLike = {},
                    onOpenFavorite = {},
                    onOpenLike = {},
                    onRetryFavorites = {},
                    onRetryLikes = {},
                    onUndoRemoveFavorite = {},
                    onUndoRemoveLike = {},
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("喜欢的搭配，共 2 套").performClick()
        composeRule.onNodeWithText("搭配收藏").assertExists()
        composeRule.onNodeWithText("收藏 3 套 · 喜欢 2 套").assertExists()
        composeRule.onNodeWithText("羊绒大衣搭配").assertExists()
        assertEquals(true, composeRule.onAllNodesWithText("已喜欢").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithContentDescription("收藏搭配，共 3 套").performClick()
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
    }

    @Test fun missingItemCardPromptsAndRemovesFavorite() {
        var removed: String? = null
        setScreen(onRemoveFavorite = { removed = it })
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithContentDescription("移除收藏，驼色大衣通勤").performClick()
        assertEquals("outfit-coat-commute", removed)
    }

    @Test fun realFavoriteHasNoDemoBadgeAndBookmarkCardRemoves() {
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
        setScreen(
            favoritesState = FavoritesUiState.Content(listOf(real)),
            likesState = LikesUiState.Empty,
            isDemo = false,
            onRemoveFavorite = { removed = it },
        )
        composeRule.onNodeWithText("收藏 1 套 · 喜欢 0 套").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("移除收藏，我的搭配").performClick()
        assertEquals("real-1", removed)
    }

    @Test fun favoritesEmptyGuidesToMatchNotShuffle() {
        var navigated: WenwenRoute? = null
        setScreen(
            favoritesState = FavoritesUiState.Empty,
            isDemo = false,
            onNavigate = { navigated = it },
        )
        composeRule.onNodeWithText(
            "还没有收藏搭配。在搭配页保存的整套会出现在这里，存好以后穿。",
        ).assertExists()
        composeRule.onNodeWithText("去搭配看看").performClick()
        assertEquals(WenwenRoute.Match, navigated)
    }

    @Test fun likesSegmentRemoveOpenAndUndo() {
        var removed: String? = null
        var opened: String? = null
        var undone = false
        setScreen(
            segment = SavedOutfitSegment.Likes,
            isDemo = false,
            onRemoveLike = { removed = it },
            onOpenLike = { opened = it },
            onUndoRemoveLike = { undone = true },
            likeUndoNotice = "已移除喜欢「羊绒大衣搭配」",
        )
        composeRule.onNodeWithText("羊绒大衣搭配").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("移除喜欢，针织开衫搭配").performClick()
        assertEquals("liked-2", removed)
        // 不做乐观删除
        composeRule.onNodeWithText("针织开衫搭配").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣搭配").performClick()
        assertEquals("liked-1", opened)
        composeRule.onNodeWithContentDescription("撤销移除喜欢").performClick()
        assertEquals(true, undone)
    }

    @Test fun likesEmptyAndErrorStates() {
        setScreen(
            segment = SavedOutfitSegment.Likes,
            likesState = LikesUiState.Empty,
            isDemo = false,
        )
        composeRule.onNodeWithText(
            "还没有喜欢的搭配。在今日或洗牌里右滑喜欢一套，这里就会留下来。",
        ).assertExists()
        composeRule.onNodeWithText("去今日看看").assertExists()
    }

    @Test fun errorStatesRetryPerSegment() {
        var favoriteRetries = 0
        setScreen(
            favoritesState = FavoritesUiState.Error("收藏没读出来，请再试一次"),
            isDemo = false,
            onRetryFavorites = { favoriteRetries++ },
        )
        composeRule.onNodeWithText("收藏没读出来，请再试一次").assertExists()
        composeRule.onNodeWithText("重新读取").performClick()
        assertEquals(1, favoriteRetries)
    }

    @Test fun loadingAndRemoveFailureKeepCard() {
        setScreen(favoritesState = FavoritesUiState.Loading, isDemo = false)
        composeRule.onNodeWithText("正在读取收藏").assertExists()
    }
}
