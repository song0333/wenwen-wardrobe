package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.imports.ImportController
import com.wenwen.wardrobe.ui.imports.categoryCountsOf
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportControllerTest {

    @Test fun progressPercentAndComplete() {
        val c = ImportController(24)
        assertEquals(80, c.percent)
        assertFalse(c.isComplete)
        repeat(6) { c.recordRecognized(confident = true) }
        assertEquals(30, c.importedCount)
        assertEquals(100, c.percent)
        assertTrue(c.isComplete)
        c.recordRecognized(confident = true)
        assertEquals(100, c.percent)
    }

    @Test fun lowConfidenceGoesToPendingAndConfirmMovesIt() {
        val c = ImportController(24)
        c.recordRecognized(confident = false)
        assertEquals(24, c.importedCount)
        assertEquals(1, c.pendingCount)
        assertTrue(c.confirmPending())
        assertEquals(25, c.importedCount)
        assertEquals(0, c.pendingCount)
        assertFalse(c.confirmPending())
    }

    @Test fun batchAdvancesOneByOne() {
        val c = ImportController(0)
        c.startBatch(3)
        assertFalse(c.advanceBatch(confident = true))
        assertFalse(c.advanceBatch(confident = false))
        assertTrue(c.advanceBatch(confident = true))
        assertEquals(2, c.importedCount)
        assertEquals(1, c.pendingCount)
        assertEquals(3, c.batchDone)
    }

    @Test fun requiredTagsCappedAtThree() {
        assertTrue(ImportController.validateRequiredTags(listOf("通勤", "保暖")))
        assertTrue(ImportController.validateRequiredTags(listOf("通勤", "保暖", "冬季")))
        assertFalse(ImportController.validateRequiredTags(listOf("a", "b", "c", "d")))
        assertFalse(ImportController.validateRequiredTags(listOf("通勤", "通勤")))
        assertFalse(ImportController.validateRequiredTags(listOf(" ")))
    }

    @Test fun categoryCountsUseWardrobeFilterMapping() {
        // Issue #237：裙装归下装、鞋包合并、其余归配饰，与衣橱筛选同口径。
        val counts = categoryCountsOf(
            listOf(
                Category.TOP, Category.TOP, Category.DRESS, Category.BOTTOM,
                Category.OUTERWEAR, Category.SHOES, Category.BAG,
                Category.ACCESSORY, Category.OTHER,
            ),
        )
        assertEquals(2, counts[WardrobeFilter.TOP])
        assertEquals(2, counts[WardrobeFilter.BOTTOM])
        assertEquals(1, counts[WardrobeFilter.OUTERWEAR])
        assertEquals(2, counts[WardrobeFilter.SHOES_BAG])
        assertEquals(2, counts[WardrobeFilter.ACCESSORY])
        assertEquals(9, counts.values.sum())
    }
}
