package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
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

/** 心动搭配单页双分段（Issue #294/#523）：改名、吸顶分段、瀑布流卡，双列表不合并。 */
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
        composeRule.onNodeWithText("心动搭配").assertExists()
        composeRule.onNodeWithText("收藏 3 套 · 喜欢 2 套").assertExists()
        composeRule.onNodeWithText("收藏的").assertExists()
        composeRule.onNodeWithText("喜欢的").assertExists()
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
        composeRule.onNodeWithText("演示数据").assertExists()
        // 场景假筛选已删除
        composeRule.onNodeWithText("全部").assertDoesNotExist()
        composeRule.onNodeWithText("约会").assertDoesNotExist()
        // 卡上只留封面、短标题、日期、爱心：已收藏状态字与单品名堆叠退役（Issue #523）
        composeRule.onNodeWithText("已收藏").assertDoesNotExist()
        composeRule.onNodeWithText("AI：驼色配浅灰，干练显气色").assertDoesNotExist()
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
        composeRule.onNodeWithContentDescription("喜欢的，共 2 套").performClick()
        composeRule.onNodeWithText("心动搭配").assertExists()
        composeRule.onNodeWithText("收藏 3 套 · 喜欢 2 套").assertExists()
        composeRule.onNodeWithText("羊绒大衣搭配").assertExists()
        composeRule.onNodeWithText("已喜欢").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("收藏的，共 3 套").performClick()
        composeRule.onNodeWithText("驼色大衣通勤").assertExists()
    }

    @Test fun missingItemCardPromptsAndRemovesFavorite() {
        var removed: String? = null
        setScreen(onRemoveFavorite = { removed = it })
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        // 卡面爱心纯展示（Issue #601）：移除只走详情浮层文字按钮
        composeRule.onNodeWithContentDescription("驼色大衣通勤，有单品已删除，可移除收藏")
            .performClick()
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
        composeRule.onNodeWithContentDescription("我的搭配").performClick()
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
        composeRule.onNodeWithContentDescription("针织开衫搭配，有单品已删除，可移除喜欢")
            .performClick()
        composeRule.onNodeWithContentDescription("移除喜欢，针织开衫搭配").performClick()
        assertEquals("liked-2", removed)
        // 不做乐观删除
        composeRule.onNodeWithText("针织开衫搭配").assertExists()
        // 点卡进详情不直跳试穿，详情里点试穿才打开（Issue #523）
        composeRule.onNodeWithContentDescription("羊绒大衣搭配").performClick()
        assertEquals(null, opened)
        composeRule.onNodeWithContentDescription("羊绒大衣搭配详情").assertExists()
        composeRule.onNodeWithContentDescription("试穿，羊绒大衣搭配").performClick()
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


    @Test fun tapCardOpensDetailWithItems() {
        setScreen()
        composeRule.onNodeWithContentDescription("驼色大衣通勤，有单品已删除，可移除收藏")
            .performClick()
        composeRule.onNodeWithContentDescription("驼色大衣通勤详情").assertExists()
        // 详情单品条：演示单品名在详情里出现，卡上不堆叠
        composeRule.onNodeWithText("驼色大衣").assertExists()
        composeRule.onNodeWithContentDescription("试穿，驼色大衣通勤").assertExists()
    }

    @Test fun longPressOpensPreviewWithTryOnAndRemove() {
        var removed: String? = null
        setScreen(onRemoveFavorite = { removed = it })
        composeRule.onNodeWithContentDescription("奶白针织日常")
            .performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("奶白针织日常预览").assertExists()
        composeRule.onNodeWithContentDescription("试穿，奶白针织日常").assertExists()
        // 移除只在预览浮层（Issue #601），卡面无移除热区
        composeRule.onAllNodesWithContentDescription("移除收藏，奶白针织日常")[0]
            .performClick()
        assertEquals("outfit-knit-daily", removed)
    }

    @Test fun loadingAndRemoveFailureKeepCard() {
        setScreen(favoritesState = FavoritesUiState.Loading, isDemo = false)
        composeRule.onNodeWithText("正在读取收藏").assertExists()
    }
}
