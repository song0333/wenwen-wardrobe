package com.wenwen.wardrobe.domain.unifiedspec

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.CollectionKind
import com.wenwen.wardrobe.domain.rules.SavedOutfitRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedSpecRulesTest {
    private fun item(id: String, name: String = "针织衫", status: ItemStatus = ItemStatus.WEARABLE) =
        WardrobeItem(id = id, name = name, category = Category.TOP, photoHash = "h$id", status = status, tags = listOf("通勤"))

    @Test fun searchClearKeepsFiltersAndBackClearsFirst() {
        var s = SearchFilterState()
        s = SearchFilterRules.togglePending(s, "冬季")
        s = SearchFilterRules.applyFilters(s)
        s = SearchFilterRules.submit(s, "  针织  衫 ")
        assertEquals("针织 衫", s.query)
        assertEquals(SearchBackAction.CLEAR_QUERY, SearchFilterRules.backAction(s))
        s = SearchFilterRules.clearQuery(s)
        assertEquals(setOf("冬季"), s.appliedFilters)
        assertEquals(SearchBackAction.EXIT, SearchFilterRules.backAction(s))
        s = SearchFilterRules.resetFilters(s)
        assertTrue(s.appliedFilters.isEmpty() && s.pendingFilters.isEmpty())
    }

    @Test fun matchesNameTagAndEmptyQuery() {
        assertTrue(SearchFilterRules.matches(item("1"), ""))
        assertTrue(SearchFilterRules.matches(item("1"), "针织"))
        assertTrue(SearchFilterRules.matches(item("1"), "通勤"))
        assertFalse(SearchFilterRules.matches(item("1"), "大衣"))
    }

    @Test fun restoreIndexPrefersAnchorAndClamps() {
        assertEquals(1, DraftPositionRules.restoreIndex("b", listOf("x", "b", "c"), 0))
        assertEquals(2, DraftPositionRules.restoreIndex("gone", listOf("a", "b", "c"), 99))
        assertEquals(0, DraftPositionRules.restoreIndex("a", emptyList(), 5))
        assertTrue(DraftPositionRules.shouldRestoreDraft(true, submitted = false, discarded = false))
        assertFalse(DraftPositionRules.shouldRestoreDraft(true, submitted = true, discarded = false))
    }

    @Test fun shareCopyTruncatesAndFailureKeepsInput() {
        assertEquals("短文案", ShareCopyRules.truncate(" 短文案 ", 10))
        val long = ShareCopyRules.truncate("一二三四五六七八九十", 5)
        assertEquals(5, long.length)
        assertTrue(long.endsWith("…"))
        assertEquals("原文案", ShareCopyRules.onGenerateFailure("原文案"))
        // 表情代理对不切半：按码点截断
        assertEquals("😀😀…", ShareCopyRules.truncate("😀😀😀😀", 3))
    }

    @Test fun styleManualEvictsInferredButInferredNeverEvictsManual() {
        var sel = listOf(
            SelectedStyleTag("a", StyleTagSource.INFERRED),
            SelectedStyleTag("b", StyleTagSource.MANUAL),
        )
        sel = StyleTagRules.add(sel, "c", StyleTagSource.INFERRED, maxSelected = 2)
        assertEquals(listOf("a", "b"), sel.map { it.tagId })
        sel = StyleTagRules.add(sel, "c", StyleTagSource.MANUAL, maxSelected = 2)
        assertEquals(listOf("b", "c"), sel.map { it.tagId })
        // 全手选已满：拒绝，不挤掉手选
        val full = StyleTagRules.add(sel, "d", StyleTagSource.MANUAL, maxSelected = 2)
        assertEquals(listOf("b", "c"), full.map { it.tagId })
        // 手选确认推断标签升级来源
        val upgraded = StyleTagRules.add(
            listOf(SelectedStyleTag("a", StyleTagSource.INFERRED)),
            "a", StyleTagSource.MANUAL, maxSelected = 3,
        )
        assertEquals(StyleTagSource.MANUAL, upgraded.single().source)
        // 输入已超限先收敛，手选优先保留
        val over = StyleTagRules.add(
            listOf(
                SelectedStyleTag("x", StyleTagSource.INFERRED),
                SelectedStyleTag("y", StyleTagSource.MANUAL),
                SelectedStyleTag("z", StyleTagSource.INFERRED),
            ),
            "w", StyleTagSource.INFERRED, maxSelected = 2,
        )
        assertEquals(listOf("x", "y"), over.map { it.tagId })
    }

    @Test fun collectionDedupeAndCountsSync() {
        val refs = listOf(
            SavedOutfitRef("o1", CollectionKind.FAVORITE, savedAt = 1),
            SavedOutfitRef("o1", CollectionKind.FAVORITE, savedAt = 2),
            SavedOutfitRef("o2", CollectionKind.FAVORITE, savedAt = 3),
            SavedOutfitRef("o1", CollectionKind.LIKE, savedAt = 4),
        )
        assertEquals(3, CollectionSyncRules.dedupe(refs).size)
        val outfits = mapOf(
            "o1" to Outfit(id = "o1", name = "一套", itemIds = listOf("i1")),
            "o2" to Outfit(id = "o2", name = "二套", itemIds = listOf("i2")),
        )
        val items = mapOf(
            "i1" to item("i1"),
            "i2" to item("i2", status = ItemStatus.WASHING),
        )
        val fav = CollectionSyncRules.counts(refs, CollectionKind.FAVORITE, outfits, items)
        assertEquals(CollectionSyncRules.CollectionCounts(2, 1, 1), fav)
        val like = CollectionSyncRules.counts(refs, CollectionKind.LIKE, outfits, items)
        assertEquals(CollectionSyncRules.CollectionCounts(1, 1, 0), like)
    }

    @Test fun bodySizeUnitValidation() {
        assertEquals(BodySizeRules.ParseResult.Ok(165.0), BodySizeRules.parseHeightCm("165cm"))
        assertEquals(BodySizeRules.ParseResult.Ok(48.5), BodySizeRules.parseWeightKg("48.5 kg"))
        assertTrue(BodySizeRules.parseHeightCm("1.65m") is BodySizeRules.ParseResult.Error)
        assertTrue(BodySizeRules.parseWeightKg("abc") is BodySizeRules.ParseResult.Error)
        // 范围未定版不写死门槛：不传 range 只校验单位与正数，传了才拦
        assertEquals(BodySizeRules.ParseResult.Ok(999.0), BodySizeRules.parseHeightCm("999"))
        assertTrue(BodySizeRules.parseHeightCm("999", 100.0..220.0) is BodySizeRules.ParseResult.Error)
        assertTrue(BodySizeRules.parseWeightKg("0") is BodySizeRules.ParseResult.Error)
        assertTrue(BodySizeRules.parseHeightCm("") is BodySizeRules.ParseResult.Error)
    }
}
