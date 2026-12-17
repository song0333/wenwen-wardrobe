package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEmptyReason
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 衣橱页逻辑：搜索、分类和状态筛选叠加、三种空原因、长按改状态、删除撤销。 */
class WardrobeControllerTest {

    private fun controller() = WardrobeController(demoWardrobeEntries)

    @Test
    fun searchMatchesNameColorAndTag() {
        val controller = controller()
        controller.setQuery("大衣")
        assertEquals(listOf("羊绒大衣"), controller.visibleEntries.map { it.name })
        controller.setQuery("驼色")
        assertEquals(
            listOf("羊绒大衣", "百褶长裙", "格纹围巾"),
            controller.visibleEntries.map { it.name },
        )
        controller.setQuery("通勤")
        assertTrue(controller.visibleEntries.size >= 4)
        assertTrue(controller.visibleEntries.all { "通勤" in it.tags })
    }

    @Test
    fun categoryFilterMapsShoesAndBagsTogether() {
        val controller = controller()
        controller.setFilter(WardrobeFilter.SHOES_BAG)
        assertEquals(
            setOf(Category.SHOES, Category.BAG),
            controller.visibleEntries.map { it.category }.toSet(),
        )
        controller.setFilter(WardrobeFilter.BOTTOM)
        assertTrue(controller.visibleEntries.any { it.name == "半身长裙" })
    }

    @Test
    fun searchCategoryAndStatusStack() {
        val controller = controller()
        controller.setFilter(WardrobeFilter.TOP)
        controller.setStatusFilter(ItemStatus.WASHING)
        assertEquals(listOf("衬衫"), controller.visibleEntries.map { it.name })
        controller.setQuery("针织")
        assertTrue(controller.visibleEntries.isEmpty())
        assertEquals(WardrobeEmptyReason.SEARCH_NO_RESULT, controller.emptyReason)
    }

    @Test
    fun emptyReasonsAreDistinct() {
        val controller = controller()
        controller.setQuery("不存在的词")
        assertEquals(WardrobeEmptyReason.SEARCH_NO_RESULT, controller.emptyReason)
        controller.clearAll()
        assertNull(controller.emptyReason)
        controller.setStatusFilter(ItemStatus.WASHING)
        controller.setFilter(WardrobeFilter.ACCESSORY)
        assertEquals(WardrobeEmptyReason.STATUS_FILTER_EMPTY, controller.emptyReason)

        val noAccessory = WardrobeController(
            demoWardrobeEntries.filterNot { it.category == Category.ACCESSORY },
        )
        noAccessory.setFilter(WardrobeFilter.ACCESSORY)
        assertEquals(WardrobeEmptyReason.CATEGORY_EMPTY, noAccessory.emptyReason)
    }

    @Test
    fun clearAllRestoresEverything() {
        val controller = controller()
        controller.setQuery("大衣")
        controller.setFilter(WardrobeFilter.OUTERWEAR)
        controller.setStatusFilter(ItemStatus.WEARABLE)
        controller.clearAll()
        assertEquals(demoWardrobeEntries.size, controller.visibleEntries.size)
        assertEquals("", controller.query)
        assertEquals(WardrobeFilter.ALL, controller.filter)
        assertNull(controller.statusFilter)
    }

    @Test
    fun changeStatusAppliesAndRejectsUnknownItem() {
        val controller = controller()
        assertTrue(controller.changeStatus("demo-shirt", ItemStatus.WEARABLE))
        controller.setStatusFilter(ItemStatus.WASHING)
        assertTrue(controller.visibleEntries.isEmpty())
        assertFalse(controller.changeStatus("no-such-id", ItemStatus.WEARABLE))
    }

    @Test
    fun deleteCanBeUndoneBackToOriginalPosition() {
        val controller = controller()
        val before = controller.visibleEntries.map { it.id }
        assertTrue(controller.delete("demo-shirt"))
        assertEquals(demoWardrobeEntries.size - 1, controller.totalCount)
        assertTrue(controller.hasDeletedToUndo)
        assertEquals("衬衫", controller.deletedName)
        assertTrue(controller.undoDelete())
        assertEquals(before, controller.visibleEntries.map { it.id })
        assertFalse(controller.hasDeletedToUndo)
    }

    @Test
    fun confirmedDeleteCannotBeUndone() {
        val controller = controller()
        assertTrue(controller.delete("demo-shirt"))
        controller.confirmDelete()
        assertFalse(controller.undoDelete())
        assertFalse(controller.delete("no-such-id"))
    }

    @Test
    fun detailLineOmitsMissingSize() {
        val bag = WardrobeEntry(
            id = "bag", name = "托特包", colorName = "燕麦棕",
            category = Category.BAG, kind = GarmentKind.BAG,
        )
        assertEquals("燕麦棕", bag.detail)
        assertEquals("驼色 · M", demoWardrobeEntries.first().detail)
    }
}
