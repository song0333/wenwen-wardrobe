package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.flowedit.DEMO_INVALID_OUTFIT_ID
import com.wenwen.wardrobe.ui.flowedit.InvalidUiState
import com.wenwen.wardrobe.ui.flowedit.OutfitSessionStore
import com.wenwen.wardrobe.ui.flowedit.SessionItem
import com.wenwen.wardrobe.ui.flowedit.SessionOutfit
import com.wenwen.wardrobe.ui.flowedit.demoOutfitSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 22 失效判定与会话回写（Issue #126 线 B）：四态、删除、查不到都算失效；
 * 换一件/AI 补只写同品类可穿候选，失败不改搭配；保留不假装修复。
 */
class InvalidOutfitSessionTest {

    private fun store(
        brokenStatus: ItemStatus = ItemStatus.WASHING,
        brokenDeletedAt: Long? = null,
        outfitItemIds: List<String> = listOf("coat", "shirt", "trousers"),
        outfitDeletedAt: Long? = null,
    ) = OutfitSessionStore(
        items = listOf(
            SessionItem("coat", "驼色大衣", Category.OUTERWEAR),
            SessionItem("shirt", "白衬衫", Category.TOP, brokenStatus, brokenDeletedAt),
            SessionItem("trousers", "直筒西裤", Category.BOTTOM),
            SessionItem("knit", "针织打底", Category.TOP),
            SessionItem("stripe", "条纹衬衫", Category.TOP),
            SessionItem("jeans", "直筒牛仔裤", Category.BOTTOM),
        ),
        outfits = listOf(
            SessionOutfit(
                id = "outfit-1",
                name = "通勤",
                itemIds = outfitItemIds,
                lockedItemIds = listOf("shirt"),
                deletedAt = outfitDeletedAt,
            ),
        ),
        affectedLabels = mapOf("outfit-1" to listOf("收藏 1 套", "周三计划")),
    )

    @Test fun invalidWhenStatusNotWearableDeletedOrMissing() {
        assertTrue(store(ItemStatus.WASHING).isOutfitInvalid("outfit-1"))
        assertTrue(store(ItemStatus.STORED).isOutfitInvalid("outfit-1"))
        assertTrue(store(ItemStatus.NEEDS_REPAIR).isOutfitInvalid("outfit-1"))
        assertTrue(
            store(ItemStatus.WEARABLE, brokenDeletedAt = 1L).isOutfitInvalid("outfit-1"),
        )
        assertTrue(
            store(outfitItemIds = listOf("coat", "ghost")).isOutfitInvalid("outfit-1"),
        )
        assertFalse(store(ItemStatus.WEARABLE).isOutfitInvalid("outfit-1"))
    }

    @Test fun missingOrDeletedOutfitResolvesToMissingButCardRetained() {
        val missing = store()
        assertTrue(missing.resolveState("nope") is InvalidUiState.OutfitMissing)
        assertTrue(missing.needsAdjustment("nope"))
        val deleted = store(outfitDeletedAt = 1L)
        assertTrue(deleted.resolveState("outfit-1") is InvalidUiState.OutfitMissing)
        assertTrue(deleted.needsAdjustment("outfit-1"))
        assertFalse(deleted.isOutfitInvalid("outfit-1"))
    }

    @Test fun resolveStateCarriesItemsAffectedAndCategory() {
        val state = store().resolveState("outfit-1") as InvalidUiState.Content
        assertEquals(listOf("收藏 1 套", "周三计划"), state.affectedLabels)
        val shirt = state.items.first { it.id == "shirt" }
        assertEquals(ItemStatus.WASHING, shirt.status)
        assertEquals(Category.TOP, shirt.category)
        assertFalse(shirt.isUsable)
    }

    @Test fun missingItemHasNoCategoryAndNoCandidates() {
        val store = store(outfitItemIds = listOf("coat", "ghost"))
        val state = store.resolveState("outfit-1") as InvalidUiState.Content
        val ghost = state.items.first { it.id == "ghost" }
        assertTrue(ghost.deleted)
        assertNull(ghost.category)
        assertTrue(store.candidatesFor("outfit-1", "ghost").isEmpty())
        assertNull(store.aiFill("outfit-1"))
        assertEquals(listOf("coat", "ghost"), store.outfit("outfit-1")!!.itemIds)
    }

    @Test fun candidatesAreSameCategoryWearableNotInOutfit() {
        val candidates = store().candidatesFor("outfit-1", "shirt")
        assertEquals(listOf("knit", "stripe"), candidates.map { it.id })
    }

    @Test fun replaceWritesBackAndSyncsLocked() {
        val store = store()
        assertTrue(store.replaceItem("outfit-1", "shirt", "knit"))
        assertEquals(
            listOf("coat", "knit", "trousers"), store.outfit("outfit-1")!!.itemIds,
        )
        assertEquals(listOf("knit"), store.outfit("outfit-1")!!.lockedItemIds)
        assertFalse(store.isOutfitInvalid("outfit-1"))
        assertFalse(store.needsAdjustment("outfit-1"))
        val state = store.resolveState("outfit-1") as InvalidUiState.Content
        assertEquals(1, state.repairs.size)
        assertEquals("白衬衫", state.repairs.single().oldName)
        assertEquals("knit", state.repairs.single().newItemId)
    }

    @Test fun replaceRejectsWrongCategoryDuplicateAndWearableTarget() {
        val store = store()
        assertFalse(store.replaceItem("outfit-1", "shirt", "jeans"))
        assertFalse(store.replaceItem("outfit-1", "shirt", "trousers"))
        assertFalse(store.replaceItem("outfit-1", "coat", "knit"))
        assertFalse(store.replaceItem("outfit-1", "shirt", "ghost"))
        assertEquals(
            listOf("coat", "shirt", "trousers"), store.outfit("outfit-1")!!.itemIds,
        )
        assertTrue(store.isOutfitInvalid("outfit-1"))
    }

    @Test fun aiFillPicksFirstCandidateAndFailureKeepsOutfit() {
        val store = store()
        assertEquals("knit", store.aiFill("outfit-1")?.id)
        assertFalse(store.isOutfitInvalid("outfit-1"))
        // 已无失效件，AI 补不再改搭配。
        assertNull(store.aiFill("outfit-1"))
        assertEquals(
            listOf("coat", "knit", "trousers"), store.outfit("outfit-1")!!.itemIds,
        )
    }

    @Test fun keepWaitingDoesNotRepair() {
        val store = store()
        assertTrue(store.keepWaiting("outfit-1"))
        assertTrue(store.isKeptWaiting("outfit-1"))
        assertTrue(store.isOutfitInvalid("outfit-1"))
        assertTrue(store.needsAdjustment("outfit-1"))
        val state = store.resolveState("outfit-1") as InvalidUiState.Content
        assertTrue(state.keptWaiting)
    }

    @Test fun demoFixtureOutfitIsInvalidAndRepairable() {
        val store = demoOutfitSessionStore()
        assertTrue(store.isOutfitInvalid(DEMO_INVALID_OUTFIT_ID))
        val state = store.resolveState(DEMO_INVALID_OUTFIT_ID)
            as InvalidUiState.Content
        assertEquals(
            listOf("收藏 1 套", "喜欢 1 套", "周三计划"), state.affectedLabels,
        )
        assertEquals(
            "top-washing", state.items.first { !it.isUsable }.id,
        )
        assertTrue(store.aiFill(DEMO_INVALID_OUTFIT_ID) != null)
        assertFalse(store.needsAdjustment(DEMO_INVALID_OUTFIT_ID))
    }
}
