package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.ui.wardrobe.WardrobeParamFilter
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

/** 衣橱页逻辑：搜索和分类筛选叠加、空原因、删除撤销。 */
class WardrobeControllerTest {

    private fun controller() = WardrobeController(demoWardrobeEntries)

    @Test
    fun searchMatchesNameColorAndTag() {
        val controller = controller()
        controller.setQuery("大衣")
        // 名称命中羊绒大衣，米色长外套靠子品类「大衣」命中（Issue #144）。
        assertEquals(
            listOf("羊绒大衣", "米色长外套"),
            controller.visibleEntries.map { it.name },
        )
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
    fun searchAndCategoryStack() {
        val controller = controller()
        controller.setFilter(WardrobeFilter.TOP)
        assertEquals(listOf("针织打底", "衬衫", "针织开衫", "罗纹针织衫", "蓝条纹衬衫", "粉色开衫"), controller.visibleEntries.map { it.name })
        controller.setQuery("针织")
        // 名称命中三件，粉色开衫靠子品类「针织开衫」命中（Issue #144 搜子品类）。
        assertEquals(
            listOf("针织打底", "针织开衫", "罗纹针织衫", "粉色开衫"),
            controller.visibleEntries.map { it.name },
        )
        controller.setQuery("不存在的针织")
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
        controller.clearAll()
        assertEquals(demoWardrobeEntries.size, controller.visibleEntries.size)
        assertEquals("", controller.query)
        assertEquals(WardrobeFilter.ALL, controller.filter)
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
    fun paramFilterStacksAndClears() {
        val controller = controller()
        controller.setParamFilter(WardrobeParamFilter(seasons = setOf(Season.WINTER)))
        assertTrue(controller.visibleEntries.isNotEmpty())
        assertTrue(
            controller.visibleEntries.all {
                Season.WINTER in it.seasons || Season.ALL_SEASON in it.seasons
            },
        )
        controller.setParamFilter(
            WardrobeParamFilter(
                colorFamily = ColorFamily.PINK,
                pattern = Pattern.SOLID,
            ),
        )
        assertEquals(listOf("粉色开衫"), controller.visibleEntries.map { it.name })
        assertEquals(2, controller.paramFilter.activeCount)
        controller.setParamFilter(
            WardrobeParamFilter(styleTag = StyleTag.SPORTY, warmth = 5),
        )
        assertTrue(controller.visibleEntries.isEmpty())
        assertEquals(WardrobeEmptyReason.FILTER_NO_RESULT, controller.emptyReason)
        controller.clearAll()
        assertEquals(demoWardrobeEntries.size, controller.visibleEntries.size)
        assertFalse(controller.paramFilter.isActive)
    }

    @Test
    fun detailLineOnlyShowsColor() {
        val bag = WardrobeEntry(
            id = "bag", name = "托特包", colorName = "燕麦棕",
            category = Category.BAG, kind = GarmentKind.BAG,
        )
        assertEquals("燕麦棕", bag.detail)
        assertEquals("驼色", demoWardrobeEntries.first().detail)
    }
}
