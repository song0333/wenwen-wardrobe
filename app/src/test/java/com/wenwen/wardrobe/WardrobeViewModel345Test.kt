package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilterDraft
import com.wenwen.wardrobe.ui.wardrobe.WardrobeParamFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSavedState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchIntent
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchScrub
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSort
import com.wenwen.wardrobe.ui.wardrobe.WardrobeViewModel
import com.wenwen.wardrobe.ui.wardrobe.clearFilterField
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSavedStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #345：衣橱搜索筛选状态迁 WardrobeViewModel 的状态回归。
 * 预期逐条对拆分前 WardrobeScreen 内的原初值与判定，本 PR 行为
 * 零变化。rememberSaveable 保存态仍在 Screen，这里只测 VM 持有的
 * 运行时状态与纯转移，保存态作为入参和返回值核对。
 */
class WardrobeViewModel345Test {

    private fun entry(
        id: String,
        name: String,
        category: Category,
        colorName: String = "白色",
        seasons: Set<Season> = emptySet(),
        tagParams: ItemTagParams? = null,
    ) = WardrobeEntry(
        id = id,
        name = name,
        colorName = colorName,
        category = category,
        kind = GarmentKind.TOP,
        seasons = seasons,
        tagParams = tagParams,
    )

    private fun viewModel(
        collapsed: Boolean = false,
        entries: List<WardrobeEntry> = emptyList(),
    ) = WardrobeViewModel(collapsed, entries)

    @Test fun initialStateExpandedByDefault() {
        val viewModel = viewModel()
        assertEquals(0f, viewModel.searchTargetProgress, 0f)
        assertEquals(0f, viewModel.collapseProgress, 0f)
        assertFalse(viewModel.manualSearchExpanded)
        assertFalse(viewModel.searchFocused)
        assertFalse(viewModel.pendingSearchFocus)
        assertEquals(WardrobeSearchIntent.NONE, viewModel.searchIntent)
        assertFalse(viewModel.filterDrawerOpen)
        assertEquals(WardrobeFilterDraft(), viewModel.filterDraft)
        assertEquals(0, viewModel.controller.totalCount)
    }

    @Test fun initialStateCollapsedOnlyFromCreationFlag() {
        val viewModel = viewModel(collapsed = true)
        assertEquals(1f, viewModel.searchTargetProgress, 0f)
        assertEquals(1f, viewModel.collapseProgress, 0f)
        assertFalse(viewModel.manualSearchExpanded)
        assertFalse(viewModel.pendingSearchFocus)
    }

    @Test fun controllerStartsWithCreationEntries() {
        val entries = listOf(
            entry("a", "白衬衫", Category.TOP),
            entry("b", "黑长裙", Category.DRESS),
        )
        val viewModel = viewModel(entries = entries)
        assertEquals(2, viewModel.controller.totalCount)
        assertEquals(entries, viewModel.controller.visibleEntries)
        assertEquals(WardrobeFilter.ALL, viewModel.controller.filter)
        assertEquals("", viewModel.controller.query)
        assertFalse(viewModel.controller.isFiltering)
    }

    @Test fun syncControllerAppliesSortEntriesAndSavedState() {
        val entries = listOf(
            entry("b", "黑长裙", Category.DRESS, colorName = "黑色"),
            entry("a", "白衬衫", Category.TOP),
            entry("c", "白外套", Category.OUTERWEAR),
        )
        val viewModel = viewModel()
        viewModel.syncController(
            entries = entries,
            sort = WardrobeSort.NAME,
            savedState = wardrobeSavedStateOf(
                query = "白",
                filter = WardrobeFilter.ALL,
                paramFilter = WardrobeParamFilter(),
            ),
        )
        assertEquals(3, viewModel.controller.totalCount)
        assertEquals("白", viewModel.controller.query)
        assertEquals(WardrobeSort.NAME, viewModel.controller.sort)
        assertTrue(viewModel.controller.isFiltering)
        // 搜索只留白字两件，再按名称稳定排序，与拆分前派生一致。
        assertEquals(
            listOf("c", "a"),
            viewModel.controller.visibleEntries.map { it.id },
        )
    }

    @Test fun syncControllerRestoresCategoryAndParamFilter() {
        val entries = listOf(
            entry(
                "a", "粉针织", Category.TOP,
                seasons = setOf(Season.SPRING),
                tagParams = ItemTagParams(colorFamily = ColorFamily.PINK),
            ),
            entry(
                "b", "蓝衬衫", Category.TOP,
                seasons = setOf(Season.SPRING),
                tagParams = ItemTagParams(colorFamily = ColorFamily.BLUE),
            ),
            entry(
                "c", "粉长裙", Category.DRESS,
                seasons = setOf(Season.SPRING),
                tagParams = ItemTagParams(colorFamily = ColorFamily.PINK),
            ),
        )
        val viewModel = viewModel(entries = entries)
        viewModel.syncController(
            entries = entries,
            sort = WardrobeSort.RECENT,
            savedState = wardrobeSavedStateOf(
                query = "",
                filter = WardrobeFilter.TOP,
                paramFilter = WardrobeParamFilter(
                    seasons = setOf(Season.SPRING),
                    colorFamily = ColorFamily.PINK,
                ),
            ),
        )
        assertEquals(WardrobeFilter.TOP, viewModel.controller.filter)
        assertEquals(
            listOf("a"),
            viewModel.controller.visibleEntries.map { it.id },
        )
    }

    @Test fun expandSearchClearsManualAndTargetOnly() {
        val viewModel = viewModel(collapsed = true)
        viewModel.manualSearchExpanded = true
        viewModel.pendingSearchFocus = true
        viewModel.searchFocused = true
        viewModel.expandSearch()
        assertFalse(viewModel.manualSearchExpanded)
        assertEquals(0f, viewModel.searchTargetProgress, 0f)
        // 显示进度等弹簧跟随，待聚焦与焦点标记不被展开顺手清掉。
        assertEquals(1f, viewModel.collapseProgress, 0f)
        assertTrue(viewModel.pendingSearchFocus)
        assertTrue(viewModel.searchFocused)
    }

    @Test fun focusGainExpandsFocusLossKeepsProgress() {
        val viewModel = viewModel(collapsed = true)
        viewModel.manualSearchExpanded = true
        viewModel.onSearchFocusChanged(focused = true)
        assertTrue(viewModel.searchFocused)
        assertFalse(viewModel.manualSearchExpanded)
        assertEquals(0f, viewModel.searchTargetProgress, 0f)
        viewModel.searchTargetProgress = 0.6f
        viewModel.onSearchFocusChanged(focused = false)
        assertFalse(viewModel.searchFocused)
        assertEquals(0.6f, viewModel.searchTargetProgress, 0f)
    }

    @Test fun collapsedClickRequestsExpandAndFocus() {
        val viewModel = viewModel(collapsed = true)
        viewModel.onCollapsedSearchClicked()
        assertTrue(viewModel.manualSearchExpanded)
        assertTrue(viewModel.pendingSearchFocus)
        assertEquals(0f, viewModel.searchTargetProgress, 0f)
        assertEquals(1f, viewModel.collapseProgress, 0f)
    }

    @Test fun leaveContentResetsPendingManualAndTarget() {
        val viewModel = viewModel(collapsed = true)
        viewModel.manualSearchExpanded = true
        viewModel.pendingSearchFocus = true
        viewModel.searchFocused = true
        viewModel.onLeaveContent()
        assertFalse(viewModel.pendingSearchFocus)
        assertFalse(viewModel.manualSearchExpanded)
        assertEquals(0f, viewModel.searchTargetProgress, 0f)
        // 焦点标记原样保留，离开内容态不顺手改它。
        assertTrue(viewModel.searchFocused)
    }

    @Test fun scrubClearsManualOnlyWhenFullyCollapsed() {
        val viewModel = viewModel()
        viewModel.manualSearchExpanded = true
        viewModel.applyScrub(WardrobeSearchScrub(0.5f, -24f))
        assertEquals(0.5f, viewModel.searchTargetProgress, 0f)
        assertTrue(viewModel.manualSearchExpanded)
        // 手动擦洗收起记用户收起意图，取消待到顶展开（Issue #544）。
        assertEquals(
            WardrobeSearchIntent.USER_COLLAPSED, viewModel.searchIntent,
        )
        viewModel.applyScrub(WardrobeSearchScrub(1f, -24f))
        assertEquals(1f, viewModel.searchTargetProgress, 0f)
        assertFalse(viewModel.manualSearchExpanded)
        viewModel.manualSearchExpanded = true
        viewModel.applyScrub(WardrobeSearchScrub(0f, 24f))
        assertFalse(viewModel.manualSearchExpanded)
        assertEquals(WardrobeSearchIntent.NONE, viewModel.searchIntent)
    }

    @Test fun openFilterDrawerCopiesAppliedState() {
        val viewModel = viewModel()
        val param = WardrobeParamFilter(seasons = setOf(Season.WINTER))
        viewModel.openFilterDrawer(
            WardrobeFilter.OUTERWEAR, param, WardrobeSort.CATEGORY,
        )
        assertTrue(viewModel.filterDrawerOpen)
        assertEquals(
            WardrobeFilterDraft(
                WardrobeFilter.OUTERWEAR, param, WardrobeSort.CATEGORY,
            ),
            viewModel.filterDraft,
        )
    }

    @Test fun dismissFilterDrawerKeepsDraftUnapplied() {
        val viewModel = viewModel()
        viewModel.openFilterDrawer(
            WardrobeFilter.TOP, WardrobeParamFilter(), WardrobeSort.RECENT,
        )
        val edited = viewModel.filterDraft.copy(
            category = WardrobeFilter.BOTTOM,
        )
        viewModel.filterDraft = edited
        viewModel.dismissFilterDrawer()
        assertFalse(viewModel.filterDrawerOpen)
        assertEquals(edited, viewModel.filterDraft)
    }

    @Test fun applyFilterDraftClosesAndCommitsKeepingQuery() {
        val viewModel = viewModel()
        val param = WardrobeParamFilter(
            seasons = setOf(Season.SUMMER),
            colorFamily = ColorFamily.PINK,
        )
        viewModel.filterDraft = WardrobeFilterDraft(
            WardrobeFilter.BOTTOM,
            param,
            WardrobeSort.NAME,
        )
        viewModel.filterDrawerOpen = true
        val commit = viewModel.applyFilterDraft(query = "裙")
        assertFalse(viewModel.filterDrawerOpen)
        assertEquals(WardrobeSort.NAME, commit.sort)
        assertEquals(
            wardrobeSavedStateOf("裙", WardrobeFilter.BOTTOM, param),
            commit.savedState,
        )
        // 草稿不清空，重开抽屉时由已应用状态重新复制覆盖。
        assertEquals(WardrobeFilter.BOTTOM, viewModel.filterDraft.category)
    }

    @Test fun clearAppliedFiltersKeepsQueryAndResetsSort() {
        val viewModel = viewModel()
        val commit = viewModel.clearAppliedFilters(query = "白")
        assertEquals(WardrobeSort.RECENT, commit.sort)
        assertEquals(
            wardrobeSavedStateOf(
                "白", WardrobeFilter.ALL, WardrobeParamFilter(),
            ),
            commit.savedState,
        )
        assertNull(commit.savedState.category)
        assertTrue(commit.savedState.seasons.isEmpty())
        assertTrue(commit.savedState.moreFilters.isEmpty())
    }

    @Test fun externalFilterClosedDrawerScrollsAndExpands() {
        val viewModel = viewModel()
        val saved = wardrobeSavedStateOf(
            query = "白",
            filter = WardrobeFilter.TOP,
            paramFilter = WardrobeParamFilter(
                seasons = setOf(Season.SPRING),
            ),
        )
        val draftBefore = viewModel.filterDraft
        val result = viewModel.onExternalFilterRequest(
            7L to WardrobeFilter.BOTTOM, saved,
        )
        assertTrue(result.scrollToTop)
        assertTrue(result.expand)
        assertEquals(WardrobeFilter.BOTTOM.name, result.savedState.category)
        assertEquals("白", result.savedState.query)
        assertEquals(saved.seasons, result.savedState.seasons)
        assertEquals(draftBefore, viewModel.filterDraft)
    }

    @Test fun externalFilterAllMapsCategoryToNull() {
        val viewModel = viewModel()
        val saved = wardrobeSavedStateOf(
            query = "",
            filter = WardrobeFilter.TOP,
            paramFilter = WardrobeParamFilter(),
        )
        val result = viewModel.onExternalFilterRequest(
            3L to WardrobeFilter.ALL, saved,
        )
        assertNull(result.savedState.category)
        assertTrue(result.scrollToTop)
        assertTrue(result.expand)
    }

    @Test fun externalFilterOpenDrawerSyncsDraftCategoryOnly() {
        val viewModel = viewModel()
        val param = WardrobeParamFilter(
            seasons = setOf(Season.AUTUMN),
            colorFamily = ColorFamily.NEUTRAL,
        )
        viewModel.filterDraft = WardrobeFilterDraft(
            WardrobeFilter.TOP, param, WardrobeSort.NAME,
        )
        viewModel.filterDrawerOpen = true
        val saved = wardrobeSavedStateOf(
            query = "针织",
            filter = WardrobeFilter.TOP,
            paramFilter = WardrobeParamFilter(),
        )
        val result = viewModel.onExternalFilterRequest(
            9L to WardrobeFilter.OUTERWEAR, saved,
        )
        assertFalse(result.scrollToTop)
        assertFalse(result.expand)
        assertTrue(viewModel.filterDrawerOpen)
        assertEquals(
            WardrobeFilter.OUTERWEAR.name, result.savedState.category,
        )
        assertEquals("针织", result.savedState.query)
        // 草稿只同步品类，参数与排序原样保留，取消不撤外部效果。
        assertEquals(
            WardrobeFilterDraft(
                WardrobeFilter.OUTERWEAR, param, WardrobeSort.NAME,
            ),
            viewModel.filterDraft,
        )
    }

    @Test fun clearFilterFieldClearsEachFieldAndKeepsOthers() {
        val full = WardrobeParamFilter(
            seasons = setOf(Season.SPRING),
            colorFamily = ColorFamily.PINK,
            subcategory = Subcategory.CARDIGAN,
            pattern = Pattern.SOLID,
            length = GarmentLength.LONG,
            silhouette = Silhouette.A_LINE,
            warmth = 2,
            styleTag = StyleTag.GENTLE,
            occasion = Occasion.DAILY,
            formality = 2,
        )
        assertTrue(
            clearFilterField(full, TagParamField.SEASONS)
                .seasons.isEmpty(),
        )
        assertNull(
            clearFilterField(full, TagParamField.COLOR_FAMILY).colorFamily,
        )
        assertNull(
            clearFilterField(full, TagParamField.SUBCATEGORY).subcategory,
        )
        assertNull(clearFilterField(full, TagParamField.PATTERN).pattern)
        assertNull(clearFilterField(full, TagParamField.LENGTH).length)
        assertNull(
            clearFilterField(full, TagParamField.SILHOUETTE).silhouette,
        )
        assertNull(clearFilterField(full, TagParamField.WARMTH).warmth)
        assertNull(
            clearFilterField(full, TagParamField.STYLE_TAGS).styleTag,
        )
        assertNull(clearFilterField(full, TagParamField.OCCASIONS).occasion)
        assertNull(
            clearFilterField(full, TagParamField.FORMALITY).formality,
        )
        val cleared = clearFilterField(full, TagParamField.COLOR_FAMILY)
        assertEquals(full.seasons, cleared.seasons)
        assertEquals(full.subcategory, cleared.subcategory)
        assertEquals(full.warmth, cleared.warmth)
    }

    @Test fun clearFilterFieldUnknownFieldReturnsSameFilter() {
        val filter = WardrobeParamFilter(
            seasons = setOf(Season.WINTER),
            colorFamily = ColorFamily.BLUE,
        )
        assertEquals(filter, clearFilterField(filter, "unknown-field"))
        assertEquals(
            WardrobeParamFilter(),
            clearFilterField(WardrobeParamFilter(), TagParamField.SEASONS),
        )
    }

    @Test fun savedStateAnchorFieldsSurviveExternalFilter() {
        val viewModel = viewModel()
        val saved = WardrobeSavedState(
            query = "白",
            category = WardrobeFilter.TOP.name,
            anchorItemId = "item-9",
            firstVisibleIndex = 12,
            firstVisibleOffset = 34,
        )
        val result = viewModel.onExternalFilterRequest(
            1L to WardrobeFilter.BOTTOM, saved,
        )
        assertEquals("item-9", result.savedState.anchorItemId)
        assertEquals(12, result.savedState.firstVisibleIndex)
        assertEquals(34, result.savedState.firstVisibleOffset)
    }

    @Test fun openFilterDrawerOverwritesStaleDraft() {
        val viewModel = viewModel()
        viewModel.filterDraft = WardrobeFilterDraft(
            WardrobeFilter.ACCESSORY,
            WardrobeParamFilter(seasons = setOf(Season.WINTER)),
            WardrobeSort.NAME,
        )
        viewModel.openFilterDrawer(
            WardrobeFilter.TOP, WardrobeParamFilter(), WardrobeSort.RECENT,
        )
        assertEquals(WardrobeFilterDraft(WardrobeFilter.TOP), viewModel.filterDraft)
    }

    @Test fun clearAppliedFiltersLeavesDrawerAndCapsuleAlone() {
        val viewModel = viewModel(collapsed = true)
        viewModel.manualSearchExpanded = true
        viewModel.filterDrawerOpen = true
        viewModel.clearAppliedFilters(query = "")
        assertTrue(viewModel.filterDrawerOpen)
        assertTrue(viewModel.manualSearchExpanded)
        assertEquals(1f, viewModel.searchTargetProgress, 0f)
    }

    @Test fun syncControllerUpdatesEntriesWithoutReplacingController() {
        val viewModel = viewModel(
            entries = listOf(entry("a", "白衬衫", Category.TOP)),
        )
        val controller = viewModel.controller
        viewModel.syncController(
            entries = listOf(
                entry("a", "白衬衫", Category.TOP),
                entry("b", "黑长裙", Category.DRESS),
            ),
            sort = WardrobeSort.RECENT,
            savedState = WardrobeSavedState(),
        )
        assertSame(controller, viewModel.controller)
        assertEquals(2, viewModel.controller.totalCount)
    }
}
