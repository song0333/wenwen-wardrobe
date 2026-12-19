package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.likes.likeDateLabel
import com.wenwen.wardrobe.ui.likes.likedOutfitId
import com.wenwen.wardrobe.ui.likes.likedOutfitName
import com.wenwen.wardrobe.ui.likes.likesUiState
import com.wenwen.wardrobe.ui.likes.sameItemSet
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 喜欢页状态判定与右滑落库判重纯逻辑（Issue #168）。 */
class LikesControllerTest {

    private fun item(id: String, name: String) = WardrobeItem(
        id = id,
        name = name,
        category = Category.TOP,
        photoHash = "hash-$id",
    )

    private fun outfit(
        id: String,
        itemIds: List<String>,
        isLiked: Boolean = true,
        isFavorite: Boolean = false,
        updatedAt: Long = 1000L,
        deletedAt: Long? = null,
    ) = Outfit(
        id = id,
        name = "$id 搭配",
        itemIds = itemIds,
        isLiked = isLiked,
        isFavorite = isFavorite,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    @Test fun onlyLikedOutfitsShowFavoritesStayIndependent() {
        val state = likesUiState(
            outfits = listOf(
                outfit("liked", listOf("a")),
                outfit("favorite-only", listOf("a"), isLiked = false, isFavorite = true),
                outfit("both", listOf("b"), isFavorite = true),
                outfit("deleted", listOf("a"), deletedAt = 5L),
            ),
            items = listOf(item("a", "大衣"), item("b", "开衫")),
            loadFailed = false,
        )
        val content = state as LikesUiState.Content
        assertEquals(listOf("both", "liked"), content.entries.map { it.outfitId }.sorted())
    }

    @Test fun missingItemIsFlaggedWithoutInventingName() {
        val state = likesUiState(
            outfits = listOf(outfit("liked", listOf("a", "gone"))),
            items = listOf(item("a", "大衣")),
            loadFailed = false,
        )
        val entry = (state as LikesUiState.Content).entries.single()
        assertTrue(entry.hasMissingItem)
        assertEquals("大衣", entry.itemNames)
        assertEquals("hash-a", entry.photoHash)
    }


    @Test fun softDeletedItemPhotoHashNeverEntersLikeEntry() {
        val deleted = item("gone", "已删大衣").copy(deletedAt = 9L)
        val state = likesUiState(
            outfits = listOf(outfit("liked", listOf("gone", "a"))),
            items = listOf(deleted, item("a", "开衫")),
            loadFailed = false,
        )
        val entry = (state as LikesUiState.Content).entries.single()
        assertTrue(entry.hasMissingItem)
        assertEquals("hash-a", entry.photoHash)
        assertEquals("开衫", entry.itemNames)
    }

    @Test fun loadingEmptyAndErrorBranches() {
        assertEquals(LikesUiState.Loading, likesUiState(null, null, false))
        assertEquals(
            LikesUiState.Loading,
            likesUiState(listOf(outfit("liked", listOf("a"))), null, false),
        )
        assertEquals(LikesUiState.Empty, likesUiState(emptyList(), emptyList(), false))
        assertTrue(likesUiState(null, emptyList(), true) is LikesUiState.Error)
        assertTrue(likesUiState(emptyList(), emptyList(), true) is LikesUiState.Error)
    }

    @Test fun loadFailureKeepsOldContentWithWarning() {
        val state = likesUiState(
            outfits = listOf(outfit("liked", listOf("a"))),
            items = listOf(item("a", "大衣")),
            loadFailed = true,
        )
        val content = state as LikesUiState.Content
        assertEquals(1, content.entries.size)
        assertTrue(content.canRetryWarning)
        assertTrue(content.warning!!.contains("没能更新"))
    }

    @Test fun entriesSortedByUpdatedAtDescending() {
        val state = likesUiState(
            outfits = listOf(
                outfit("old", listOf("a"), updatedAt = 1000L),
                outfit("new", listOf("a"), updatedAt = 2000L),
            ),
            items = listOf(item("a", "大衣")),
            loadFailed = false,
        )
        assertEquals(
            listOf("new", "old"),
            (state as LikesUiState.Content).entries.map { it.outfitId },
        )
    }

    @Test fun likedOutfitIdIsDeterministicAndOrderInsensitive() {
        assertEquals(likedOutfitId(listOf("a", "b")), likedOutfitId(listOf("b", "a")))
        assertFalse(likedOutfitId(listOf("a", "b")) == likedOutfitId(listOf("a", "c")))
        assertTrue(likedOutfitId(listOf("a")).startsWith("liked-"))
    }

    @Test fun sameItemSetIgnoresOrderButNotContent() {
        assertTrue(sameItemSet(listOf("a", "b"), listOf("b", "a")))
        assertFalse(sameItemSet(listOf("a", "b"), listOf("a")))
        assertFalse(sameItemSet(listOf("a", "b"), listOf("a", "c")))
    }

    @Test fun likedOutfitNameTruncatesToLimit() {
        assertEquals("羊绒大衣搭配", likedOutfitName("羊绒大衣"))
        assertEquals(30, likedOutfitName("长".repeat(40)).length)
        assertEquals("喜欢搭配", likedOutfitName(""))
    }

    @Test fun dateLabelFormatsMonthDayAndRejectsInvalid() {
        // 2026-12-19T00:00:00Z
        assertEquals("12月19日", likeDateLabel(1797638400000L, ZoneId.of("UTC")))
        assertEquals("", likeDateLabel(0L, ZoneId.of("UTC")))
    }
}
