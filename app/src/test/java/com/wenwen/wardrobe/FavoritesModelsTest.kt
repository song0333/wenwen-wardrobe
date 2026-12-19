package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.favoriteSceneOf
import com.wenwen.wardrobe.ui.favorites.favoritesUiState
import com.wenwen.wardrobe.ui.favorites.toFavoriteEntry
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 收藏页真实映射与状态判定（Issue #167）。 */
class FavoritesModelsTest {
    private fun item(id: String, name: String, tags: List<String> = emptyList()) =
        WardrobeItem(
            id = id,
            name = name,
            category = Category.TOP,
            photoHash = "hash-$id",
            tags = tags,
            createdAt = 1L,
            updatedAt = 1L,
        )

    private fun outfit(
        id: String = "o1",
        itemIds: List<String> = listOf("a", "b"),
        aiReason: String? = null,
        createdAt: Long = 1_735_689_600_000L, // 2025-01-01T00:00:00Z
    ) = Outfit(
        id = id,
        name = "我的搭配",
        itemIds = itemIds,
        aiReason = aiReason,
        createdAt = createdAt,
        updatedAt = createdAt,
        isFavorite = true,
    )

    @Test
    fun realEntryUsesRealPhotosAndItemNames() {
        val items = listOf(item("a", "奶白针织"), item("b", "直筒裤"))
        val entry = outfit().toFavoriteEntry(items.associateBy { it.id }, ZoneId.of("UTC"))
        assertEquals("hash-a", entry.coverPhotoHash)
        assertEquals(listOf("hash-a", "hash-b"), entry.items.map { it.photoHash })
        assertEquals("奶白针织 · 直筒裤", entry.detailLine)
        assertEquals("1月1日", entry.dateLabel)
        assertEquals(0, entry.missingItemCount)
        assertNull(entry.coverImageRes)
    }

    @Test
    fun aiReasonWinsOverItemNames() {
        val items = listOf(item("a", "奶白针织"))
        val entry = outfit(itemIds = listOf("a"), aiReason = "奶白配浅灰，清爽柔软")
            .toFavoriteEntry(items.associateBy { it.id })
        assertEquals("AI：奶白配浅灰，清爽柔软", entry.detailLine)
    }

    @Test
    fun missingItemsCountedAndPresentKept() {
        val items = listOf(item("a", "奶白针织"))
        val entry = outfit(itemIds = listOf("a", "gone", "also-gone"))
            .toFavoriteEntry(items.associateBy { it.id })
        assertEquals(2, entry.missingItemCount)
        assertTrue(entry.hasMissingItem)
        assertEquals(listOf("a"), entry.items.map { it.id })
        assertEquals("奶白针织", entry.detailLine)
    }

    @Test
    fun allItemsMissingKeepsCardWithPromptData() {
        val entry = outfit(itemIds = listOf("gone")).toFavoriteEntry(emptyMap())
        assertEquals(1, entry.missingItemCount)
        assertTrue(entry.items.isEmpty())
        assertNull(entry.coverPhotoHash)
        assertNull(entry.detailLine)
    }

    @Test
    fun sceneOnlyFromDeterministicMatch() {
        val tagged = listOf(item("a", "西装", tags = listOf("通勤")))
        assertEquals("通勤", favoriteSceneOf(outfit(), tagged))
        assertNull(favoriteSceneOf(outfit(), listOf(item("a", "西装"))))
        val named = outfit().copy(name = "温柔约会")
        assertEquals("约会", favoriteSceneOf(named, emptyList()))
    }

    @Test
    fun stateLoadingEmptyErrorContent() {
        assertTrue(
            favoritesUiState(null, emptyList(), false, false)
                is FavoritesUiState.Loading,
        )
        assertTrue(
            favoritesUiState(emptyList(), null, false, false)
                is FavoritesUiState.Loading,
        )
        assertTrue(
            favoritesUiState(emptyList(), emptyList(), false, false)
                is FavoritesUiState.Empty,
        )
        assertTrue(
            favoritesUiState(null, emptyList(), true, false)
                is FavoritesUiState.Error,
        )
        assertTrue(
            favoritesUiState(emptyList(), emptyList(), false, true)
                is FavoritesUiState.Error,
        )
        // 单品流首帧前失败、收藏流已发射：可重试错误态，不无限加载。
        assertTrue(
            favoritesUiState(listOf(outfit()), null, false, true)
                is FavoritesUiState.Error,
        )
        assertTrue(
            favoritesUiState(emptyList(), null, false, true)
                is FavoritesUiState.Error,
        )
        val content = favoritesUiState(
            listOf(outfit()), listOf(item("a", "针织"), item("b", "裤子")),
            favoritesLoadFailed = false, itemsLoadFailed = false,
        ) as FavoritesUiState.Content
        assertEquals(1, content.entries.size)
        assertNull(content.warning)
    }

    @Test
    fun stateKeepsOldContentWithWarningOnFailure() {
        val content = favoritesUiState(
            listOf(outfit()), listOf(item("a", "针织")),
            favoritesLoadFailed = true, itemsLoadFailed = false,
        ) as FavoritesUiState.Content
        assertEquals(1, content.entries.size)
        assertEquals("收藏没能更新，显示的是上次读到的", content.warning)
        assertTrue(content.canRetryWarning)
    }

    @Test
    fun deletedItemPhotoHashNeverEntersEntry() {
        val alive = item("a", "奶白针织")
        val deleted = item("b", "已删外套").copy(deletedAt = 2L)
        // 已删项排首位：封面须回退存活单品，不请求已删哈希。
        val state = favoritesUiState(
            listOf(outfit(itemIds = listOf("b", "a"))), listOf(deleted, alive), false, false,
        )
        val entry = (state as FavoritesUiState.Content).entries.single()
        assertEquals(1, entry.missingItemCount)
        assertEquals("hash-a", entry.coverPhotoHash)
        assertEquals(listOf("hash-a"), entry.items.map { it.photoHash })
    }

    @Test
    fun tryOnCoverKeptWhenItemDeleted() {
        val alive = item("a", "奶白针织")
        val deleted = item("b", "已删外套").copy(deletedAt = 2L)
        val withTryOn = outfit(itemIds = listOf("b", "a")).copy(tryOnPhotoHash = "hash-tryon")
        val state = favoritesUiState(listOf(withTryOn), listOf(deleted, alive), false, false)
        val entry = (state as FavoritesUiState.Content).entries.single()
        assertEquals("hash-tryon", entry.coverPhotoHash)
        assertEquals(listOf("hash-a"), entry.items.map { it.photoHash })
    }
}
