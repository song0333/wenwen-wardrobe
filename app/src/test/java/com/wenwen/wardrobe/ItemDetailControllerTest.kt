package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.detail.ItemDetailController
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemDetailControllerTest {

    @Test fun statusControlsRecommendRangeAndLock() {
        val c = ItemDetailController()
        assertTrue(c.inRecommendRange)
        assertEquals("coat", c.outfitLockId())
        c.setStatus(ItemStatus.WASHING)
        assertFalse(c.inRecommendRange)
        assertNull(c.outfitLockId())
        c.setStatus(ItemStatus.WEARABLE)
        assertTrue(c.inRecommendRange)
    }

    @Test fun recordWearSyncsCountAndUtilization() {
        val c = ItemDetailController(ItemDetailData(wearCount = 3, lastWornDaysAgo = 9))
        assertEquals("低", c.data.utilizationLabel)
        c.recordWear()
        assertEquals(4, c.data.wearCount)
        assertEquals(0, c.data.lastWornDaysAgo)
        assertEquals("中", c.data.utilizationLabel)
    }

    @Test fun insufficientDataShowsNoFakeNumbers() {
        val data = ItemDetailData(wearCount = 0, lastWornDaysAgo = null, combos = emptyList())
        assertEquals("暂无", data.utilizationLabel)
        assertEquals("暂无", data.lastWornLabel)
        assertTrue(data.combos.isEmpty())
    }

    @Test fun deleteRemovesFromRecommend() {
        val c = ItemDetailController()
        c.delete()
        assertFalse(c.inRecommendRange)
        assertNull(c.outfitLockId())
    }
}
