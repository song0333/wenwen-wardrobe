package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.TodayViewModel
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #343：今日状态迁 TodayViewModel 的状态回归。
 * 预期逐条对拆分前 WenwenApp 宿主内的原初值、文案与判定，
 * 本 PR 行为零变化。
 */
class TodayViewModel343Test {

    private fun outfit(id: String) = TodayOutfit(
        id = id,
        weatherLine = "",
        reason = "",
        items = listOf(TodayItem(name = "上装", detail = "", kind = GarmentKind.TOP, id = "$id-item")),
    )

    @Test fun initialStateWithoutRepositoryIsDemoContent() {
        val viewModel = TodayViewModel(hasItemRepository = false)
        assertEquals(TodayUiState.Content(demoDailyOutfits), viewModel.state)
        assertTrue(viewModel.isDemo)
        assertEquals(0, viewModel.reloadKey)
        assertEquals(0, viewModel.shuffleDeckEpoch)
    }

    @Test fun initialStateWithRepositoryIsLoadingNotDemo() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        assertEquals(TodayUiState.Loading, viewModel.state)
        assertFalse(viewModel.isDemo)
    }

    @Test fun controllersAreSeparateAndActiveFollowsDemoSession() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        assertNull(viewModel.realShuffleController)
        assertSame(
            viewModel.demoShuffleController,
            viewModel.activeShuffleController(demoSession = true),
        )
        assertNull(viewModel.activeShuffleController(demoSession = false))
        val real = ShuffleController(
            listOf(outfit("real-1")),
        )
        viewModel.realShuffleController = real
        assertSame(real, viewModel.activeShuffleController(demoSession = false))
        assertNotSame(real, viewModel.demoShuffleController)
    }

    @Test fun recommendationWritesStateAndDemoFlagTogether() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        val outfits = listOf(outfit("a"), outfit("b"))
        viewModel.applyRecommendation(TodayUiState.Content(outfits), isDemo = false)
        assertEquals(TodayUiState.Content(outfits), viewModel.state)
        assertFalse(viewModel.isDemo)
        assertEquals(outfits, viewModel.tryOnFallbackOutfits)
        viewModel.applyRecommendation(TodayUiState.Content(outfits), isDemo = true)
        assertTrue(viewModel.isDemo)
        assertEquals(0, viewModel.reloadKey)
    }

    @Test fun outfitLoadFailureEntersErrorOnceAndClearsDemo() {
        val viewModel = TodayViewModel(hasItemRepository = false)
        viewModel.applyOutfitLoadFailure()
        assertEquals(
            TodayUiState.Error("本地搭配没读出来，点重试重新读取。", null),
            viewModel.state,
        )
        assertFalse(viewModel.isDemo)
        // 已是错误态不覆盖先到的失败原因。
        viewModel.applyOutfitLoadFailure()
        assertEquals(
            TodayUiState.Error("本地搭配没读出来，点重试重新读取。", null),
            viewModel.state,
        )
    }

    @Test fun wardrobeFailureRetainsFirstRealOutfitOnly() {
        val first = outfit("first")
        val viewModel = TodayViewModel(hasItemRepository = true)
        viewModel.applyRecommendation(
            TodayUiState.Content(listOf(first, outfit("second"))),
            isDemo = false,
        )
        viewModel.applyWardrobeLoadFailure()
        assertEquals(
            TodayUiState.Error("衣橱读不出来了，刚才那套还在，重新读取试试。", first),
            viewModel.state,
        )
        assertFalse(viewModel.isDemo)
    }

    @Test fun wardrobeFailureDoesNotRetainDemoOutfit() {
        val viewModel = TodayViewModel(hasItemRepository = false)
        viewModel.applyWardrobeLoadFailure()
        assertEquals(
            TodayUiState.Error("衣橱读不出来了，刚才那套还在，重新读取试试。", null),
            viewModel.state,
        )
        // 演示标记不被衣橱失败改掉，恢复后由推荐管线重写。
        assertTrue(viewModel.isDemo)
    }

    @Test fun wardrobeFailureFromLoadingAndErrorRetainsNothing() {
        val loading = TodayViewModel(hasItemRepository = true)
        loading.applyWardrobeLoadFailure()
        assertEquals(
            TodayUiState.Error("衣橱读不出来了，刚才那套还在，重新读取试试。", null),
            loading.state,
        )
        val errored = TodayViewModel(hasItemRepository = true)
        errored.applyOutfitLoadFailure()
        errored.applyWardrobeLoadFailure()
        assertEquals(
            TodayUiState.Error("衣橱读不出来了，刚才那套还在，重新读取试试。", null),
            errored.state,
        )
    }

    @Test fun reloadKeyOnlyIncrementsFromErrorOnItemsCollected() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        viewModel.onItemsCollected()
        assertEquals(0, viewModel.reloadKey)
        viewModel.applyRecommendation(
            TodayUiState.Content(listOf(outfit("a"))),
            isDemo = false,
        )
        viewModel.onItemsCollected()
        assertEquals(0, viewModel.reloadKey)
        viewModel.applyOutfitLoadFailure()
        viewModel.onItemsCollected()
        assertEquals(1, viewModel.reloadKey)
        viewModel.onItemsCollected()
        assertEquals(2, viewModel.reloadKey)
        // 推荐成功写入不重置序号。
        viewModel.applyRecommendation(
            TodayUiState.Content(listOf(outfit("a"))),
            isDemo = false,
        )
        assertEquals(2, viewModel.reloadKey)
    }

    @Test fun deckEpochOnlyIncrementsOnReturningToToday() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        // 初始就在今日，不递增；留在今日不重复。
        viewModel.onRouteChanged(onToday = true)
        viewModel.onRouteChanged(onToday = true)
        assertEquals(0, viewModel.shuffleDeckEpoch)
        // 离开不递增，回来递增一次。
        viewModel.onRouteChanged(onToday = false)
        assertEquals(0, viewModel.shuffleDeckEpoch)
        viewModel.onRouteChanged(onToday = true)
        assertEquals(1, viewModel.shuffleDeckEpoch)
        viewModel.onRouteChanged(onToday = true)
        assertEquals(1, viewModel.shuffleDeckEpoch)
        // 再离开再回来再递增。
        viewModel.onRouteChanged(onToday = false)
        viewModel.onRouteChanged(onToday = false)
        viewModel.onRouteChanged(onToday = true)
        assertEquals(2, viewModel.shuffleDeckEpoch)
    }

    @Test fun tryOnFallbackOnlyFromContent() {
        val viewModel = TodayViewModel(hasItemRepository = true)
        assertEquals(emptyList<TodayOutfit>(), viewModel.tryOnFallbackOutfits)
        viewModel.applyRecommendation(TodayUiState.Empty(), isDemo = false)
        assertEquals(emptyList<TodayOutfit>(), viewModel.tryOnFallbackOutfits)
        viewModel.applyOutfitLoadFailure()
        assertEquals(emptyList<TodayOutfit>(), viewModel.tryOnFallbackOutfits)
    }
}
