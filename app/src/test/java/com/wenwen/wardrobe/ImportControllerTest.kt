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
        // 识别一律进待确认，高置信也不直入库（Issue #300）：
        // 确认前已录入数不动，逐件确认后才涨。
        repeat(6) { c.recordRecognized() }
        assertEquals(24, c.importedCount)
        assertEquals(6, c.pendingCount)
        repeat(6) { assertTrue(c.confirmPending()) }
        assertEquals(30, c.importedCount)
        assertEquals(100, c.percent)
        assertTrue(c.isComplete)
        c.recordRecognized()
        assertEquals(100, c.percent)
    }

    @Test fun recognizedGoesToPendingAndConfirmMovesIt() {
        val c = ImportController(24)
        c.recordRecognized()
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
        assertFalse(c.advanceBatch())
        assertFalse(c.advanceBatch())
        assertTrue(c.advanceBatch())
        assertEquals(0, c.importedCount)
        assertEquals(3, c.pendingCount)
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
        // Issue #651：裙装归下装、鞋与包分开、其余归配饰，与衣橱筛选同口径。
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
        assertEquals(1, counts[WardrobeFilter.SHOES])
        assertEquals(1, counts[WardrobeFilter.BAG])
        assertEquals(2, counts[WardrobeFilter.ACCESSORY])
        assertEquals(9, counts.values.sum())
    }
}
