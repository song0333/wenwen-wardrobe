package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.detail.ItemDetailController
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemDetailControllerTest {

    @Test fun outfitLockUsesCurrentItemUntilDeleted() {
        val c = ItemDetailController()
        assertEquals("coat", c.outfitLockId())
        c.delete()
        assertTrue(c.deleted)
        assertNull(c.outfitLockId())
    }

    @Test fun undoDeleteRestoresLock() {
        val c = ItemDetailController()
        c.delete()
        assertTrue(c.deleted)
        c.undoDelete()
        assertFalse(c.deleted)
        assertEquals("coat", c.outfitLockId())
    }

    @Test fun recordWearOnlyReturnsBackgroundSignalMessage() {
        val c = ItemDetailController(ItemDetailData(combos = emptyList()))
        assertEquals("已记录穿着", c.recordWear())
        assertTrue(c.data.combos.isEmpty())
    }

    @Test fun toggleLikedRoundTrips() {
        val c = ItemDetailController()
        assertFalse(c.data.liked)
        assertTrue(c.toggleLiked())
        assertTrue(c.data.liked)
        assertFalse(c.toggleLiked())
    }
}
