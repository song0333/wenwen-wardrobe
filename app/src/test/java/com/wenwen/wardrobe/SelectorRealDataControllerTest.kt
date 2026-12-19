package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorController
import com.wenwen.wardrobe.ui.flowselector.LockDrawerController
import com.wenwen.wardrobe.ui.flowselector.LockItem
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.selectorFiltersFor
import com.wenwen.wardrobe.ui.flowselector.selectorUiState
import com.wenwen.wardrobe.ui.flowselector.toSelectorItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 18 选择器真实数据纯逻辑（Issue #166）：状态、映射、筛选、同步保留。 */
class SelectorRealDataControllerTest {

    private fun realItem(
        id: String,
        category: Category,
        name: String = id,
        seasons: List<Season> = listOf(Season.ALL_SEASON),
        photoHash: String = "hash-$id",
    ) = WardrobeItem(
        id = id,
        name = name,
        category = category,
        colorName = "奶白",
        seasons = seasons,
        photoHash = photoHash,
        createdAt = 1L,
        updatedAt = 1L,
    )

    @Test fun selectorUiStateMatrixMatchesMatchState() {
        assertTrue(selectorUiState(null, loadFailed = false) is SelectorUiState.Loading)
        assertTrue(selectorUiState(null, loadFailed = true) is SelectorUiState.Error)
        assertTrue(
            selectorUiState(emptyList(), loadFailed = true) is SelectorUiState.Error,
        )
        assertTrue(
            selectorUiState(emptyList(), loadFailed = false, refreshing = true)
                is SelectorUiState.Loading,
        )
        val empty = selectorUiState(emptyList(), loadFailed = false)
        assertTrue(empty is SelectorUiState.Content && empty.items.isEmpty())
        val items = listOf(realItem("a", Category.TOP))
        val content = selectorUiState(items, loadFailed = false)
        assertTrue(content is SelectorUiState.Content && content.warning == null)
        val stale = selectorUiState(items, loadFailed = true)
        assertTrue(
            stale is SelectorUiState.Content &&
                stale.items.map { it.id } == listOf("a") &&
                stale.warning != null,
        )
    }

    @Test fun toSelectorItemKeepsRealCategorySeasonsAndPhoto() {
        val dress = realItem(
            "dress",
            Category.DRESS,
            seasons = listOf(Season.SUMMER, Season.SPRING),
        ).toSelectorItem()
        // 裙装归下装部位，分类保留连衣裙，多季节不压成首个
        assertEquals("下装", dress.slotLabel)
        assertEquals(Category.DRESS, dress.category)
        assertEquals("连衣裙", dress.categoryLabel)
        assertEquals(setOf(Season.SPRING, Season.SUMMER), dress.seasons)
        assertEquals("春季、夏季", dress.seasonLabel)
        assertEquals("hash-dress", dress.photoHash)
        assertNull(dress.imageRes)

        val bag = realItem("bag", Category.BAG, photoHash = " ").toSelectorItem()
        assertEquals("配饰", bag.slotLabel)
        assertEquals("包", bag.categoryLabel)
        assertNull(bag.photoHash)

        val noSeason = realItem("x", Category.TOP, seasons = emptyList())
            .toSelectorItem()
        assertEquals("四季", noSeason.seasonLabel)
        assertTrue(noSeason.matchesSeason(Season.WINTER))
    }

    @Test fun selectorFiltersAreRealCategoriesAndPresentSeasons() {
        val items = listOf(
            realItem("bottom", Category.BOTTOM, seasons = listOf(Season.ALL_SEASON)),
            realItem("dress", Category.DRESS, seasons = listOf(Season.SUMMER)),
            realItem("top", Category.TOP, seasons = listOf(Season.WINTER)),
        ).map(WardrobeItem::toSelectorItem)

        val bottomFilters = selectorFiltersFor(items, "下装")
        assertEquals(
            listOf("全部", "下装", "连衣裙", "夏季", "四季"),
            bottomFilters.map { it.label },
        )
        // 上衣部位只有一种分类，不生成恒等冗余分类胶囊
        val topFilters = selectorFiltersFor(items, "上衣")
        assertEquals(listOf("全部", "冬季"), topFilters.map { it.label })
        // 空部位只有全部，不生成选不到的胶囊
        assertEquals(
            listOf("全部"),
            selectorFiltersFor(items, "鞋").map { it.label },
        )
    }

    @Test fun controllerSyncKeepsQueryFilterAndSelection() {
        val items = listOf(
            realItem("top-a", Category.TOP, name = "我的针织衫"),
            realItem("top-b", Category.TOP, name = "我的衬衫"),
            realItem("bottom-a", Category.BOTTOM, name = "我的直筒裤"),
        ).map(WardrobeItem::toSelectorItem)
        val controller = ItemSelectorController(
            items = items,
            targetSlotLabel = "上衣",
            filters = selectorFiltersFor(items, "上衣"),
            initialSelectedId = "top-a",
        )
        controller.updateQuery("针织")
        assertEquals(listOf("top-a"), controller.visibleItems().map { it.id })

        // Room 发射新增一件：搜索、选中保留
        val grown = items + realItem("top-c", Category.TOP, name = "我的毛衣")
            .toSelectorItem()
        controller.updateItems(grown)
        controller.updateFilters(selectorFiltersFor(grown, "上衣"))
        assertEquals("针织", controller.query)
        assertEquals("top-a", controller.selectedId)
        assertEquals(listOf("top-a"), controller.visibleItems().map { it.id })

        // 选中件被删：选中清空，搜索保留
        controller.updateItems(grown.filterNot { it.id == "top-a" })
        assertNull(controller.selectedId)
        assertEquals("针织", controller.query)
    }

    @Test fun controllerFilterRemovedFallsBackToAll() {
        val items = listOf(
            realItem("bottom", Category.BOTTOM),
            realItem("dress", Category.DRESS, seasons = listOf(Season.SUMMER)),
        ).map(WardrobeItem::toSelectorItem)
        val controller = ItemSelectorController(
            items = items,
            targetSlotLabel = "下装",
            filters = selectorFiltersFor(items, "下装"),
        )
        val dressIndex = controller.filters.indexOfFirst { it.label == "连衣裙" }
        controller.selectFilter(dressIndex)
        assertEquals(listOf("dress"), controller.visibleItems().map { it.id })

        val withoutDress = items.filterNot { it.id == "dress" }
        controller.updateItems(withoutDress)
        controller.updateFilters(selectorFiltersFor(withoutDress, "下装"))
        assertEquals(0, controller.filterIndex)
        assertEquals(listOf("bottom"), controller.visibleItems().map { it.id })
    }

    @Test fun lockHintTiersByLockedCount() {
        val items = listOf(
            LockItem("a", "我的大衣", "外套", photoHash = "hash-a"),
            LockItem("b", "我的针织衫", "上衣", photoHash = "hash-b"),
        )
        val noLock = LockDrawerController(items, canCombine = { false })
        assertTrue(noLock.noCombinationHint!!.contains("凑不出另一套"))
        val locked = LockDrawerController(
            items,
            initialLockedIds = setOf("a"),
            canCombine = { false },
        )
        assertTrue(locked.noCombinationHint!!.contains("解锁一件"))
    }
}
