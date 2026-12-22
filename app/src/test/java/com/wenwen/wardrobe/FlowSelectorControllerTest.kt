package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowselector.DemoSelectorFilters
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorController
import com.wenwen.wardrobe.ui.flowselector.LockDrawerController
import com.wenwen.wardrobe.ui.flowselector.SelectorItem
import com.wenwen.wardrobe.ui.flowselector.demoLockItems
import com.wenwen.wardrobe.ui.flowselector.demoSelectorItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 18/19 纯逻辑：目标部位、筛选、复查、原子应用、喜欢撤销。 */
class FlowSelectorControllerTest {

    private fun item(
        id: String,
        name: String = id,
        slot: String = "上衣",
        categoryLabel: String = "针织",
        season: Season = Season.SPRING,
        color: String = "",
    ) = SelectorItem(id, name, slot, Category.TOP, categoryLabel, season, "春秋", color)

    @Test fun onlyTargetSlotShown() {
        val c = ItemSelectorController(
            items = listOf(
                item("a"),
                item("b"),
                item("c", slot = "下装"),
            ),
            targetSlotLabel = "上衣",
        )
        assertEquals(listOf("a", "b"), c.visibleItems().map { it.id })
    }

    @Test fun searchByNameAndColorAndFilterChips() {
        val c = ItemSelectorController(
            demoSelectorItems(), "上衣", filters = DemoSelectorFilters,
        )
        c.updateQuery("驼色")
        assertEquals(listOf("top-sweater-camel"), c.visibleItems().map { it.id })
        c.updateQuery("针织")
        assertEquals(listOf("top-knit-cream"), c.visibleItems().map { it.id })
        c.clearFilters()
        c.selectFilter(1)
        assertEquals(
            listOf("top-knit-cream", "top-sweater-camel", "top-turtle-black"),
            c.visibleItems().map { it.id },
        )
        c.selectFilter(2)
        assertEquals(listOf("top-shirt-stripe"), c.visibleItems().map { it.id })
        c.selectFilter(3)
        assertEquals(6, c.visibleItems().size)
    }

    @Test fun otherSlotNeverAppearsViaSearch() {
        val c = ItemSelectorController(
            listOf(item("a", name = "米白针织", slot = "下装")),
            "上衣",
        )
        c.updateQuery("米白")
        assertTrue(c.visibleItems().isEmpty())
        assertFalse(c.select("a"))
    }

    @Test fun singleSelectAndScrollRestore() {
        val c = ItemSelectorController(demoSelectorItems(), "上衣")
        assertTrue(c.select("top-tee-white"))
        assertTrue(c.select("top-turtle-black"))
        assertEquals("top-turtle-black", c.selectedId)
        c.saveScrollPosition(4, 120)
        assertEquals(4, c.scrollPosition.index)
        assertEquals(120, c.scrollPosition.offset)
        c.updateQuery("白")
        assertEquals(0, c.scrollPosition.index)
    }

    @Test fun submitRechecksAvailabilityAndKeepsLocks() {
        val items = demoSelectorItems()
        val locks = setOf("coat-camel", "jeans-straight")
        val c = ItemSelectorController(items, "上衣", lockedItemIds = locks)
        c.select("top-tee-white")
        val stale = items.filterNot { it.id == "top-tee-white" }
        assertNull(c.submit(stale))
        assertNull(c.selectedId)
        assertTrue(c.statusMessage!!.contains("不在衣橱"))
        // 复查失败后列表已换新，已不在衣橱的那件不再出现
        assertTrue(c.visibleItems().none { it.id == "top-tee-white" })
        c.select("top-knit-cream")
        val result = c.submit(stale)
        assertEquals("top-knit-cream", result?.selectedId)
        assertEquals(locks, result?.lockedItemIds)
    }

    @Test fun submitWithoutSelectionBlocked() {
        val c = ItemSelectorController(demoSelectorItems(), "上衣")
        assertNull(c.submit(demoSelectorItems()))
        assertTrue(c.statusMessage!!.contains("先选一件"))
    }

    @Test fun lockMultiToggleUnlockImmediate() {
        val c = LockDrawerController(demoLockItems(), setOf("coat-camel"))
        assertTrue(c.toggle("knit-cream"))
        assertEquals(setOf("coat-camel", "knit-cream"), c.lockedIds)
        assertTrue(c.toggle("coat-camel"))
        assertEquals(setOf("knit-cream"), c.lockedIds)
        assertFalse(c.toggle("unknown"))
    }

    @Test fun noCombinationHintAndApplyBlocked() {
        val c = LockDrawerController(
            demoLockItems(),
            initialLockedIds = setOf("coat-camel", "knit-cream", "jeans-straight"),
            canCombine = { it.size < 3 },
        )
        assertFalse(c.combinable)
        assertTrue(c.noCombinationHint!!.contains("解锁一件"))
        var called = false
        assertFalse(c.apply { called = true; true })
        assertFalse(called)
        c.toggle("knit-cream")
        assertTrue(c.combinable)
        assertNull(c.noCombinationHint)
    }

    @Test fun applyFailureKeepsChecksNoPartialSave() {
        val c = LockDrawerController(demoLockItems(), setOf("coat-camel"))
        c.toggle("knit-cream")
        assertFalse(c.apply { false })
        assertEquals(setOf("coat-camel", "knit-cream"), c.lockedIds)
        assertEquals(setOf("coat-camel"), c.appliedLockedIds)
        assertTrue(c.statusMessage!!.contains("保留"))
        assertFalse(c.apply { throw IllegalStateException("boom") })
        assertEquals(setOf("coat-camel"), c.appliedLockedIds)
        assertTrue(c.apply { it == setOf("coat-camel", "knit-cream") })
        assertEquals(setOf("coat-camel", "knit-cream"), c.appliedLockedIds)
    }

    @Test fun likeUndoReturnsToCardKeepsLocks() {
        val c = LockDrawerController(demoLockItems(), setOf("coat-camel", "jeans-straight"))
        c.like()
        assertTrue(c.liked)
        c.undoLike()
        assertFalse(c.liked)
        assertEquals(setOf("coat-camel", "jeans-straight"), c.lockedIds)
        assertTrue(c.statusMessage!!.contains("原卡"))
    }

    @Test fun targetLockedManualSelectAndSubmitAllowed() {
        // Issue #441：锁定只防自动改，亲手选件提交放行，锁态宿主保持
        val c = ItemSelectorController(
            demoSelectorItems(),
            targetSlotLabel = "上衣",
            lockedItemIds = setOf("top-knit-cream"),
            initialSelectedId = "top-knit-cream",
            targetLocked = true,
        )
        assertTrue(c.select("top-shirt-stripe"))
        assertEquals("top-shirt-stripe", c.selectedId)
        assertEquals("top-shirt-stripe", c.submit(demoSelectorItems())?.selectedId)
    }

    @Test fun lockDrawerSyncsExternalState() {
        val c = LockDrawerController(
            items = demoLockItems(),
            initialLockedIds = setOf(demoLockItems().first().id),
            initialLiked = false,
        )
        val second = demoLockItems()[1].id
        c.syncExternalState(setOf(second, "missing"), liked = true)
        assertEquals(setOf(second), c.lockedIds)
        assertEquals(setOf(second), c.appliedLockedIds)
        assertTrue(c.liked)
    }
}
