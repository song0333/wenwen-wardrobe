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

/** 衣橱页逻辑：搜索和分类筛选叠加、空原因、Room 发射换数据保留筛选。 */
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
    fun categoryFilterMapsShoesAndBagsSeparately() {
        val controller = controller()
        controller.setFilter(WardrobeFilter.SHOES)
        assertEquals(
            setOf(Category.SHOES),
            controller.visibleEntries.map { it.category }.toSet(),
        )
        controller.setFilter(WardrobeFilter.BAG)
        assertEquals(
            setOf(Category.BAG),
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
    fun updateEntriesKeepsQueryAndFilter() {
        val controller = controller()
        controller.setQuery("针织")
        controller.setFilter(WardrobeFilter.TOP)
        val before = controller.visibleEntries.map { it.id }
        // Room 发射新列表（删掉一件）不重置搜索和筛选（Issue #164）。
        controller.updateEntries(demoWardrobeEntries.filterNot { it.id == "demo-knit" })
        assertEquals("针织", controller.query)
        assertEquals(WardrobeFilter.TOP, controller.filter)
        assertEquals(before - "demo-knit", controller.visibleEntries.map { it.id })
        assertEquals(demoWardrobeEntries.size - 1, controller.totalCount)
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
    fun detailLineShowsCategorySeasonColor() {
        // 网格小字品类·季节·颜色（Issue #236），缺字段不伪造。
        val bag = WardrobeEntry(
            id = "bag", name = "托特包", colorName = "燕麦棕",
            category = Category.BAG, kind = GarmentKind.BAG,
        )
        assertEquals("包包 · 燕麦棕", bag.detail)
        val coat = bag.copy(
            category = Category.OUTERWEAR,
            seasons = setOf(com.wenwen.wardrobe.domain.model.Season.WINTER),
        )
        assertEquals("外套 · 冬 · 燕麦棕", coat.detail)
    }

    @Test
    fun sortOrdersVisibleEntries() {
        val c = controller()
        val recent = c.visibleEntries.map { it.id }
        c.setSort(com.wenwen.wardrobe.ui.wardrobe.WardrobeSort.NAME)
        assertEquals(
            c.visibleEntries.map { it.name }.sorted(),
            c.visibleEntries.map { it.name },
        )
        c.setSort(com.wenwen.wardrobe.ui.wardrobe.WardrobeSort.CATEGORY)
        assertEquals(
            c.visibleEntries.map { it.category.ordinal }.sorted(),
            c.visibleEntries.map { it.category.ordinal },
        )
        c.setSort(com.wenwen.wardrobe.ui.wardrobe.WardrobeSort.RECENT)
        assertEquals(recent, c.visibleEntries.map { it.id })
    }

    @Test
    fun searchMatchesCategoryAndSeasonAndFilteringFlag() {
        val c = controller()
        assertFalse(c.isFiltering)
        c.setQuery("外套")
        assertTrue(c.isFiltering)
        assertTrue(c.visibleEntries.isNotEmpty())
        assertTrue(
            c.visibleEntries.all { it.category == Category.OUTERWEAR },
        )
        c.setQuery("冬")
        assertTrue(c.visibleEntries.isNotEmpty())
        assertTrue(
            c.visibleEntries.all {
                com.wenwen.wardrobe.domain.model.Season.WINTER in it.seasons ||
                    com.wenwen.wardrobe.domain.model.Season.ALL_SEASON in it.seasons ||
                    it.name.contains("冬") || it.colorName.contains("冬")
            },
        )
    }
}
