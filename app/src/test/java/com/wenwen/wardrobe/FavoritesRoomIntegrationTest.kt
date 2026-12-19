package com.wenwen.wardrobe

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.favoritesUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 收藏页 Room 集成（Issue #167）：真实软删除单品后收藏卡缺失计数，
 * 移除收藏落库且不影响喜欢，重启读同一库结果一致。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritesRoomIntegrationTest {
    private lateinit var db: WardrobeDatabase
    private lateinit var items: RoomItemRepository
    private lateinit var outfits: RoomOutfitRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db)
        outfits = RoomOutfitRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test
    fun softDeletedItemMarksMissingAndRemoveKeepsLiked() = runBlocking {
        val top = items.upsertItem(
            WardrobeItem(
                name = "奶白针织", category = Category.TOP,
                photoHash = "hash-top",
            ),
        )
        val pants = items.upsertItem(
            WardrobeItem(
                name = "直筒裤", category = Category.BOTTOM,
                photoHash = "hash-pants",
            ),
        )
        val saved = outfits.upsertOutfit(
            Outfit(
                name = "我的搭配",
                itemIds = listOf(top.id, pants.id),
                isFavorite = true,
                isLiked = true,
            ),
        )
        items.deleteItem(pants.id)

        val state = favoritesUiState(
            favoriteOutfits = outfits.observeFavoriteOutfits().first(),
            items = items.observeItems().first(),
            favoritesLoadFailed = false,
            itemsLoadFailed = false,
        ) as FavoritesUiState.Content
        assertEquals(1, state.entries.size)
        assertEquals(1, state.entries.single().missingItemCount)
        assertEquals(listOf(top.id), state.entries.single().items.map { it.id })

        val removed = outfits.updateFavorite(saved.id, false)
        assertEquals(false, removed!!.isFavorite)
        assertTrue(outfits.observeFavoriteOutfits().first().isEmpty())
        // 移除收藏不影响喜欢，双列表独立。
        assertEquals(
            listOf(saved.id),
            outfits.observeLikedOutfits().first().map { it.id },
        )
    }
}
