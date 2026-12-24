package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoriteOutfitEntry
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.likes.LikeEntry
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.myoutfits.MyOutfitsOverlayViewModel
import com.wenwen.wardrobe.ui.myoutfits.MyOutfitsViewModel
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #347：心动搭配双分段状态迁 MyOutfitsViewModel 的状态回归。
 * 预期逐条对拆分前 MyOutfitsScreen 内的原派生与浮层判定，本 PR
 * 行为零变化。segment 留导航、数据与撤销留宿主，这里只测 VM
 * 持有的双网格、派生映射、按段选择与浮层状态；Screen 接线由
 * MyOutfitsScreenTest 与宿主测试兜底。
 */
class MyOutfitsViewModel347Test {

    private val viewModel = MyOutfitsViewModel()

    private fun favoriteEntry(
        id: String = "fav-1",
        name: String = "驼色大衣通勤",
        dateLabel: String? = "12月15日",
        coverPhotoHash: String? = "hash-fav",
        coverImageRes: Int? = null,
        items: List<FavoriteItemThumb> = listOf(
            FavoriteItemThumb("item-1", "驼色大衣", photoHash = "hash-item"),
        ),
        missingItemCount: Int = 0,
    ) = FavoriteOutfitEntry(
        id = id,
        name = name,
        dateLabel = dateLabel,
        coverPhotoHash = coverPhotoHash,
        coverImageRes = coverImageRes,
        items = items,
        missingItemCount = missingItemCount,
    )

    private fun likeEntry(
        outfitId: String = "like-1",
        name: String = "柔和通勤",
        hasMissingItem: Boolean = false,
        photoHash: String? = "hash-like",
        dateLabel: String = "12月15日",
        imageRes: Int? = null,
        items: List<FavoriteItemThumb> = listOf(
            FavoriteItemThumb("item-2", "羊绒大衣", photoHash = "hash-item-2"),
        ),
    ) = LikeEntry(
        outfitId = outfitId,
        name = name,
        itemNames = "羊绒大衣",
        hasMissingItem = hasMissingItem,
        photoHash = photoHash,
        dateLabel = dateLabel,
        imageRes = imageRes,
        items = items,
    )

    // 等价：counts 四态与 subtitle 回退，逐条对拆分前判定。

    @Test
    fun countsFollowContentEmptyLoadingError() {
        val favorites = FavoritesUiState.Content(
            listOf(favoriteEntry(), favoriteEntry(id = "fav-2")),
        )
        val likes = LikesUiState.Content(listOf(likeEntry()))
        assertEquals(2, viewModel.favoriteCount(favorites))
        assertEquals(1, viewModel.likeCount(likes))
        assertEquals(0, viewModel.favoriteCount(FavoritesUiState.Empty))
        assertEquals(0, viewModel.likeCount(LikesUiState.Empty))
        assertNull(viewModel.favoriteCount(FavoritesUiState.Loading))
        assertNull(viewModel.likeCount(LikesUiState.Loading))
        assertNull(
            viewModel.favoriteCount(FavoritesUiState.Error("没读出来")),
        )
        assertNull(viewModel.likeCount(LikesUiState.Error("没读出来")))
        // 空内容列表套数为 0，不回退未知。
        assertEquals(
            0,
            viewModel.favoriteCount(FavoritesUiState.Content(emptyList())),
        )
        assertEquals(
            0,
            viewModel.likeCount(LikesUiState.Content(emptyList())),
        )
    }

    @Test
    fun subtitleReportsCountsOnlyWhenBothKnown() {
        assertEquals("收藏 2 套 · 喜欢 1 套", viewModel.subtitle(2, 1))
        assertEquals("收藏 0 套 · 喜欢 0 套", viewModel.subtitle(0, 0))
        val fallback = "收藏存好以后穿 · 喜欢是口味信号"
        assertEquals(fallback, viewModel.subtitle(null, 1))
        assertEquals(fallback, viewModel.subtitle(2, null))
        assertEquals(fallback, viewModel.subtitle(null, null))
    }

    // 等价：cards 双列表分别映射，字段逐一对拆分前。

    @Test
    fun favoriteCardsMapEveryField() {
        val entry = favoriteEntry(missingItemCount = 1)
        val cards = viewModel.cards(
            SavedOutfitSegment.Favorites,
            FavoritesUiState.Content(listOf(entry)),
            LikesUiState.Content(listOf(likeEntry())),
        )
        assertEquals(1, cards.size)
        val card = cards.single()
        assertEquals("fav-1", card.id)
        assertEquals("驼色大衣通勤", card.name)
        assertEquals("12月15日", card.dateLabel)
        assertEquals("hash-fav", card.coverPhotoHash)
        assertNull(card.coverImageRes)
        assertEquals(entry.items, card.items)
        assertTrue(card.hasMissingItem)
    }

    @Test
    fun likeCardsMapEveryFieldAndBlankDateBecomesNull() {
        val cards = viewModel.cards(
            SavedOutfitSegment.Likes,
            FavoritesUiState.Content(listOf(favoriteEntry())),
            LikesUiState.Content(
                listOf(
                    likeEntry(hasMissingItem = true),
                    likeEntry(outfitId = "like-2", dateLabel = "  "),
                    likeEntry(outfitId = "like-3", dateLabel = ""),
                ),
            ),
        )
        assertEquals(3, cards.size)
        val first = cards[0]
        assertEquals("like-1", first.id)
        assertEquals("柔和通勤", first.name)
        assertEquals("12月15日", first.dateLabel)
        assertEquals("hash-like", first.coverPhotoHash)
        assertNull(first.coverImageRes)
        assertTrue(first.hasMissingItem)
        assertNull(cards[1].dateLabel)
        assertNull(cards[2].dateLabel)
        assertFalse(cards[1].hasMissingItem)
    }

    @Test
    fun nonContentStatesProduceNoCards() {
        val favoritesStates = listOf(
            FavoritesUiState.Loading,
            FavoritesUiState.Empty,
            FavoritesUiState.Error("没读出来"),
        )
        favoritesStates.forEach { state ->
            assertTrue(
                viewModel.cards(
                    SavedOutfitSegment.Favorites,
                    state,
                    LikesUiState.Content(listOf(likeEntry())),
                ).isEmpty(),
            )
        }
        val likesStates = listOf(
            LikesUiState.Loading,
            LikesUiState.Empty,
            LikesUiState.Error("没读出来"),
        )
        likesStates.forEach { state ->
            assertTrue(
                viewModel.cards(
                    SavedOutfitSegment.Likes,
                    FavoritesUiState.Content(listOf(favoriteEntry())),
                    state,
                ).isEmpty(),
            )
        }
    }

    @Test
    fun dualListsNeverMergeEvenWithSameId() {
        val favorites = FavoritesUiState.Content(
            listOf(favoriteEntry(id = "same", name = "收藏同 id")),
        )
        val likes = LikesUiState.Content(
            listOf(likeEntry(outfitId = "same", name = "喜欢同 id")),
        )
        val favoriteCards = viewModel.cards(
            SavedOutfitSegment.Favorites, favorites, likes,
        )
        val likeCards = viewModel.cards(
            SavedOutfitSegment.Likes, favorites, likes,
        )
        assertEquals(listOf("收藏同 id"), favoriteCards.map { it.name })
        assertEquals(listOf("喜欢同 id"), likeCards.map { it.name })
        assertEquals("hash-fav", favoriteCards.single().coverPhotoHash)
        assertEquals("hash-like", likeCards.single().coverPhotoHash)
    }

    // 等价：按段选择提示与移除中集合，两侧不串。

    @Test
    fun noticesAndRemovingIdsSelectPerSegment() {
        assertEquals(
            "收藏提示",
            viewModel.removeNoticeFor(
                SavedOutfitSegment.Favorites, "收藏提示", "喜欢提示",
            ),
        )
        assertEquals(
            "喜欢提示",
            viewModel.removeNoticeFor(
                SavedOutfitSegment.Likes, "收藏提示", "喜欢提示",
            ),
        )
        assertNull(
            viewModel.removeNoticeFor(
                SavedOutfitSegment.Favorites, null, "喜欢提示",
            ),
        )
        assertEquals(
            "已移除收藏",
            viewModel.undoNoticeFor(
                SavedOutfitSegment.Favorites, "已移除收藏", "已移除喜欢",
            ),
        )
        assertEquals(
            "已移除喜欢",
            viewModel.undoNoticeFor(
                SavedOutfitSegment.Likes, "已移除收藏", "已移除喜欢",
            ),
        )
        assertNull(
            viewModel.undoNoticeFor(
                SavedOutfitSegment.Likes, "已移除收藏", null,
            ),
        )
        val removingFavorites = setOf("fav-1")
        val removingLikes = setOf("like-1")
        assertSame(
            removingFavorites,
            viewModel.removingIdsFor(
                SavedOutfitSegment.Favorites,
                removingFavorites,
                removingLikes,
            ),
        )
        assertSame(
            removingLikes,
            viewModel.removingIdsFor(
                SavedOutfitSegment.Likes,
                removingFavorites,
                removingLikes,
            ),
        )
        // 同 id 只命中本段集合，另一段不被连带禁用。
        assertTrue(
            "same" in viewModel.removingIdsFor(
                SavedOutfitSegment.Favorites, setOf("same"), emptySet(),
            ),
        )
        assertFalse(
            "same" in viewModel.removingIdsFor(
                SavedOutfitSegment.Likes, setOf("same"), emptySet(),
            ),
        )
    }

    // 迁移：双网格独立实例，同一 VM 取同段恒同实例。

    @Test
    fun gridStatesAreIndependentAndStable() {
        assertNotSame(
            viewModel.gridStateFor(SavedOutfitSegment.Favorites),
            viewModel.gridStateFor(SavedOutfitSegment.Likes),
        )
        assertSame(
            viewModel.favoritesGridState,
            viewModel.gridStateFor(SavedOutfitSegment.Favorites),
        )
        assertSame(
            viewModel.likesGridState,
            viewModel.gridStateFor(SavedOutfitSegment.Likes),
        )
        assertSame(
            viewModel.gridStateFor(SavedOutfitSegment.Favorites),
            viewModel.gridStateFor(SavedOutfitSegment.Favorites),
        )
    }

    // 等价：浮层开关与写入结果，dismiss 只清 id。

    @Test
    fun overlayOpenDetailPreviewAndDismiss() {
        val overlay = MyOutfitsOverlayViewModel()
        assertNull(overlay.overlayId)
        assertFalse(overlay.overlayShowsItems)

        overlay.openDetail("fav-1")
        assertEquals("fav-1", overlay.overlayId)
        assertTrue(overlay.overlayShowsItems)

        overlay.dismiss()
        assertNull(overlay.overlayId)
        // 关浮层不清 showsItems，与拆分前只置 overlayId=null 一致。
        assertTrue(overlay.overlayShowsItems)

        overlay.openPreview("fav-2")
        assertEquals("fav-2", overlay.overlayId)
        assertFalse(overlay.overlayShowsItems)

        overlay.openDetail("fav-3")
        assertEquals("fav-3", overlay.overlayId)
        assertTrue(overlay.overlayShowsItems)
    }

    @Test
    fun overlayCardFindsFirstMatchOrNull() {
        val overlay = MyOutfitsOverlayViewModel()
        val cards = viewModel.cards(
            SavedOutfitSegment.Favorites,
            FavoritesUiState.Content(
                listOf(
                    favoriteEntry(id = "dup", name = "第一张"),
                    favoriteEntry(id = "dup", name = "第二张"),
                ),
            ),
            LikesUiState.Empty,
        )
        assertNull(overlay.overlayCard(cards))
        overlay.openDetail("dup")
        assertEquals("第一张", overlay.overlayCard(cards)?.name)
        // 浮层打开后卡片从列表消失，浮层随之无卡可显。
        assertNull(overlay.overlayCard(emptyList()))
        overlay.openPreview("missing")
        assertNull(overlay.overlayCard(cards))
    }

    // 边界：切段重建新实例不复活旧浮层（Screen remember(segment)）。

    @Test
    fun rebuiltOverlayDoesNotResurrectPreviousSegment() {
        val favoritesOverlay = MyOutfitsOverlayViewModel()
        favoritesOverlay.openDetail("fav-1")
        // 切到喜欢再切回收藏，Screen 两次新建持有类，旧浮层不复活。
        val likesOverlay = MyOutfitsOverlayViewModel()
        assertNull(likesOverlay.overlayId)
        val backToFavorites = MyOutfitsOverlayViewModel()
        assertNull(backToFavorites.overlayId)
        assertFalse(backToFavorites.overlayShowsItems)
        assertNotSame(favoritesOverlay, backToFavorites)
    }
}
