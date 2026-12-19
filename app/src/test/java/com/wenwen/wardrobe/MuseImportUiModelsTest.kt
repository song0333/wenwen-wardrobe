package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.museimport.MuseBatchPreview
import com.wenwen.wardrobe.ui.museimport.MuseConfidenceBand
import com.wenwen.wardrobe.ui.museimport.MuseImportField
import com.wenwen.wardrobe.ui.museimport.MuseImportFilter
import com.wenwen.wardrobe.ui.museimport.MuseImportItem
import com.wenwen.wardrobe.ui.museimport.MuseImportSummary
import com.wenwen.wardrobe.ui.museimport.MuseImportSummaryKind
import com.wenwen.wardrobe.ui.museimport.MuseFieldSource
import com.wenwen.wardrobe.ui.museimport.applyMuseBatch
import com.wenwen.wardrobe.ui.museimport.confidenceBand
import com.wenwen.wardrobe.ui.museimport.isValidMuseSeasonValue
import com.wenwen.wardrobe.ui.museimport.filterMuseImportItems
import com.wenwen.wardrobe.ui.museimport.museBatchPreview
import com.wenwen.wardrobe.ui.museimport.museImportCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuseImportUiModelsTest {
    private fun item(
        id: String,
        confidence: Float = 0.95f,
        requiredValue: String = "上装",
        conflict: Boolean = false,
        selected: Boolean = false,
        source: MuseFieldSource = MuseFieldSource.MUSE,
    ) = MuseImportItem(
        id = id,
        name = "衣服$id",
        fields = listOf(
            MuseImportField("category", "品类", requiredValue, confidence, source, required = true),
            MuseImportField("season", "季节", "春", 0.95f),
        ),
        hasConflict = conflict,
        selected = selected,
    )

    @Test fun confidenceBandsFollowAdjudicatedThresholds() {
        assertEquals(MuseConfidenceBand.HIGH, confidenceBand(0.9f))
        assertEquals(MuseConfidenceBand.CHECK, confidenceBand(0.7f))
        assertEquals(MuseConfidenceBand.CHECK, confidenceBand(0.89f))
        assertEquals(MuseConfidenceBand.LOW, confidenceBand(0.69f))
    }

    @Test fun countsAndFilters() {
        val items = listOf(
            item("1"),
            item("2", confidence = 0.5f),
            item("3", requiredValue = ""),
            item("4", conflict = true),
        )
        val counts = museImportCounts(items)
        assertEquals(4, counts.all)
        assertEquals(1, counts.lowConfidence)
        assertEquals(1, counts.missingRequired)
        assertEquals(1, counts.conflict)
        assertEquals(listOf("2"), filterMuseImportItems(items, MuseImportFilter.LOW_CONFIDENCE).map { it.id })
        // 全部筛选低置信置顶
        assertEquals("2", filterMuseImportItems(items, MuseImportFilter.ALL).first().id)
    }

    @Test fun batchPreviewSkipsUserFields() {
        val items = listOf(
            item("1", selected = true),
            item("2", selected = true, source = MuseFieldSource.USER),
            item("3", selected = false),
        )
        assertEquals(
            MuseBatchPreview(itemCount = 1, fieldCount = 1, skippedUserFieldCount = 1),
            museBatchPreview(items, setOf("category")),
        )
    }

    @Test fun batchApplyMarksUserAndUndoRestores() {
        val items = listOf(item("1", selected = true), item("2", selected = true, source = MuseFieldSource.USER))
        val result = applyMuseBatch(items, setOf("category"), "连衣裙")
        assertEquals("连衣裙", result.items[0].fields[0].value)
        assertEquals(MuseFieldSource.USER, result.items[0].fields[0].source)
        assertEquals("上装", result.items[1].fields[0].value)
        assertEquals(items, result.undoSnapshot)
    }

    @Test fun seasonValueLimitedToFourSeasons() {
        assertTrue(isValidMuseSeasonValue("春 / 夏"))
        assertTrue(isValidMuseSeasonValue("春/夏/秋/冬"))
        assertTrue(!isValidMuseSeasonValue("四季"))
        assertTrue(!isValidMuseSeasonValue("春 / 春"))
        assertEquals(MuseConfidenceBand.LOW, confidenceBand(Float.NaN))
        assertEquals(MuseConfidenceBand.HIGH, confidenceBand(1.5f))
        val bad = MuseImportField("season", "季节", "四季", Float.NaN)
        assertTrue(bad.invalidSeason)
        assertEquals(0f, bad.safeConfidence)
    }

    @Test fun summaryCopyCoversStates() {
        assertTrue(MuseImportSummary(MuseImportSummaryKind.CORRUPT).detail.contains("整包拒绝"))
        assertTrue(
            MuseImportSummary(MuseImportSummaryKind.PARTIAL, 3, 1, 2).detail.contains("单独重试"),
        )
        assertTrue(MuseImportSummary(MuseImportSummaryKind.ALL_DUPLICATE, duplicateCount = 5)
            .detail.contains("没有新增"))
    }
}
