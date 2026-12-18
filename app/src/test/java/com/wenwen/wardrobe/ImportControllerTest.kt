package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.imports.ImportController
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
}
