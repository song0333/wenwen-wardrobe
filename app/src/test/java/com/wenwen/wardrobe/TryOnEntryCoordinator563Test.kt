package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.TryOnEntryCoordinator
import com.wenwen.wardrobe.coordination.TryOnEntryCoordinator.DeepLinkDecision
import com.wenwen.wardrobe.coordination.TryOnEntryCoordinator.EntryMerge
import com.wenwen.wardrobe.coordination.TryOnEntryCoordinator.SavedOutfitSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #563 B3 试穿入口协调：选套合并与深链落点与契约四逐条对应，
 * 断言结果类型与关键字段，不断言实现细节。
 */
class TryOnEntryCoordinator563Test {

    private fun saved(
        id: String = "outfit-1",
        itemIds: List<String> = listOf("a", "b"),
        deleted: Boolean = false,
        hash: String? = "saved-hash",
        favorite: Boolean = true,
        liked: Boolean = false,
    ) = SavedOutfitSnapshot(id, itemIds, deleted, hash, favorite, liked)

    @Test
    fun `merge by id fills blank hash and takes saved flags`() {
        val result = TryOnEntryCoordinator.mergeEntrySelection(
            selectedOutfitId = "outfit-1",
            selectedItemIds = listOf("x"),
            selectedTryOnPhotoHash = null,
            savedOutfits = listOf(saved()),
        )
        assertEquals(
            EntryMerge.MergeSaved("saved-hash", isFavorite = true, isLiked = false),
            result,
        )
    }

    @Test
    fun `merge by item set keeps selected hash when present`() {
        val result = TryOnEntryCoordinator.mergeEntrySelection(
            selectedOutfitId = "today-temp",
            selectedItemIds = listOf("b", "a"),
            selectedTryOnPhotoHash = "selected-hash",
            savedOutfits = listOf(saved(liked = true)),
        )
        assertEquals(
            EntryMerge.MergeSaved("selected-hash", isFavorite = true, isLiked = true),
            result,
        )
    }

    @Test
    fun `merge ignores blank saved hash`() {
        val result = TryOnEntryCoordinator.mergeEntrySelection(
            selectedOutfitId = "outfit-1",
            selectedItemIds = listOf("a", "b"),
            selectedTryOnPhotoHash = null,
            savedOutfits = listOf(saved(hash = "  ")),
        )
        assertEquals(
            EntryMerge.MergeSaved(null, isFavorite = true, isLiked = false),
            result,
        )
    }

    @Test
    fun `merge keeps selected when saved list missing or unmatched or deleted`() {
        assertEquals(
            EntryMerge.KeepSelected,
            TryOnEntryCoordinator.mergeEntrySelection(
                "outfit-1", listOf("a", "b"), null, savedOutfits = null,
            ),
        )
        assertEquals(
            EntryMerge.KeepSelected,
            TryOnEntryCoordinator.mergeEntrySelection(
                "other", listOf("x", "y"), null,
                savedOutfits = listOf(saved()),
            ),
        )
        assertEquals(
            EntryMerge.KeepSelected,
            TryOnEntryCoordinator.mergeEntrySelection(
                "outfit-1", listOf("a", "b"), null,
                savedOutfits = listOf(saved(deleted = true)),
            ),
        )
        assertEquals(
            EntryMerge.KeepSelected,
            TryOnEntryCoordinator.mergeEntrySelection(
                "outfit-1", listOf("a", "b"), null,
                savedOutfits = emptyList(),
            ),
        )
    }

    private fun resolve(
        outfitsReady: Boolean = true,
        itemsReady: Boolean = true,
        pendingOutfitId: String? = "outfit-1",
        manualOutfitId: String? = null,
        manualItemIds: List<String>? = null,
        savedOutfits: List<SavedOutfitSnapshot> = listOf(saved()),
        availableItemIds: Set<String> = setOf("a", "b"),
    ) = TryOnEntryCoordinator.resolveDeepLink(
        outfitsReady,
        itemsReady,
        pendingOutfitId,
        manualOutfitId,
        manualItemIds,
        savedOutfits,
        availableItemIds,
    )

    @Test
    fun `deep link waits until both data sets ready`() {
        assertEquals(
            DeepLinkDecision.WaitForData,
            resolve(outfitsReady = false),
        )
        assertEquals(
            DeepLinkDecision.WaitForData,
            resolve(itemsReady = false),
        )
        assertEquals(
            DeepLinkDecision.WaitForData,
            resolve(outfitsReady = false, itemsReady = false),
        )
    }

    @Test
    fun `deep link opens saved by pending outfit id`() {
        assertEquals(
            DeepLinkDecision.OpenSaved("outfit-1"),
            resolve(),
        )
    }

    @Test
    fun `deep link opens saved by manual item set`() {
        assertEquals(
            DeepLinkDecision.OpenSaved("outfit-1"),
            resolve(
                pendingOutfitId = null,
                manualOutfitId = "manual-1",
                manualItemIds = listOf("b", "a"),
            ),
        )
    }

    @Test
    fun `deep link reconstructs from manual request when no saved row`() {
        assertEquals(
            DeepLinkDecision.Reconstruct("manual-1", listOf("a", "gone")),
            resolve(
                pendingOutfitId = null,
                manualOutfitId = "manual-1",
                manualItemIds = listOf("a", "gone"),
                savedOutfits = emptyList(),
            ),
        )
    }

    @Test
    fun `deep link falls back when outfit deleted`() {
        assertEquals(
            DeepLinkDecision.FallbackToMatch,
            resolve(
                manualOutfitId = "outfit-1",
                manualItemIds = listOf("a", "b"),
                savedOutfits = listOf(saved(deleted = true)),
            ),
        )
    }

    @Test
    fun `deep link falls back when all manual items missing`() {
        assertEquals(
            DeepLinkDecision.FallbackToMatch,
            resolve(
                pendingOutfitId = null,
                manualOutfitId = "manual-1",
                manualItemIds = listOf("gone-1", "gone-2"),
                savedOutfits = emptyList(),
            ),
        )
    }

    @Test
    fun `deep link falls back without manual request or saved match`() {
        assertEquals(
            DeepLinkDecision.FallbackToMatch,
            resolve(pendingOutfitId = "unknown", savedOutfits = emptyList()),
        )
        assertEquals(
            DeepLinkDecision.FallbackToMatch,
            resolve(
                pendingOutfitId = null,
                manualOutfitId = null,
                manualItemIds = listOf("a"),
                savedOutfits = emptyList(),
            ),
        )
    }

    @Test
    fun `selection cleared only outside tryon related routes`() {
        for (route in listOf("TryOn", "MyOutfits", "Finalize", "ItemDetail")) {
            assertFalse(route, TryOnEntryCoordinator.shouldClearSelection(route))
        }
        for (route in listOf("Today", "Wardrobe", "Match", "Settings")) {
            assertTrue(route, TryOnEntryCoordinator.shouldClearSelection(route))
        }
    }
}
