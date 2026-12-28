package com.wenwen.wardrobe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.createComposeRule
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.ui.navigation.ClickThroughGuard
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.navigation.WenwenNavEntry
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 连点穿透防护（Issue #657）：详情「用它搭一套」直切搭配页后，
 * 防护窗内落在「试穿这套」同位置的第二次物理点按被吞，只停搭配页；
 * 窗口外正常点按可进试穿。纯逻辑边界同文件覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ClickThroughGuard657Test {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun guardWindowBoundaries() {
        assertEquals(350L, ClickThroughGuard.WINDOW_MILLIS)
        // 预锁定成功标记到达搭配页才屏蔽，普通切换不屏蔽。
        assertTrue(ClickThroughGuard.shouldShield(true, WenwenRoute.Match))
        assertFalse(ClickThroughGuard.shouldShield(false, WenwenRoute.Match))
        // Issue #669 类别二级页直达试穿同样屏蔽连点穿透。
        assertTrue(ClickThroughGuard.shouldShield(true, WenwenRoute.TryOn))
        assertFalse(ClickThroughGuard.shouldShield(true, WenwenRoute.Wardrobe))
        // 窗口左闭右开：切换瞬间与窗内末尾屏蔽，窗外与负偏移放行。
        assertTrue(ClickThroughGuard.isWithinWindow(0L))
        assertTrue(ClickThroughGuard.isWithinWindow(349L))
        assertFalse(ClickThroughGuard.isWithinWindow(350L))
        assertFalse(ClickThroughGuard.isWithinWindow(1_000L))
        assertFalse(ClickThroughGuard.isWithinWindow(-1L))
    }

    private fun item(id: String, name: String, category: Category) = WardrobeItem(
        id = id,
        name = name,
        category = category,
        colorName = "驼色",
        seasons = listOf(Season.ALL_SEASON),
        photoHash = "hash-$id",
        createdAt = 1L,
        updatedAt = 1L,
    )

    private class FakeItemRepository(
        initial: List<WardrobeItem>,
    ) : ItemRepository {
        val items = MutableStateFlow(initial)
        override fun observeItems(): Flow<List<WardrobeItem>> = items
        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id }
        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem = item
        override suspend fun deleteItem(id: String) = Unit
        override suspend fun restoreItem(id: String) = Unit
    }

    private class FakeOutfitRepository : OutfitRepository {
        val outfits = MutableStateFlow<List<Outfit>>(emptyList())
        override fun observeOutfits(): Flow<List<Outfit>> = outfits
        override fun observeFavoriteOutfits(): Flow<List<Outfit>> = outfits
        override fun observeLikedOutfits(): Flow<List<Outfit>> = outfits
        override suspend fun getOutfit(id: String): Outfit? =
            outfits.value.firstOrNull { it.id == id }
        override suspend fun upsertOutfit(outfit: Outfit): Outfit {
            outfits.value = outfits.value.filterNot { it.id == outfit.id } + outfit
            return outfit
        }
        override suspend fun deleteOutfit(id: String) {
            outfits.value = outfits.value.filterNot { it.id == id }
        }
        override suspend fun updateFavorite(id: String, value: Boolean): Outfit? =
            getOutfit(id)?.copy(isFavorite = value)?.also { upsertOutfit(it) }
        override suspend fun updateLiked(id: String, value: Boolean): Outfit? =
            getOutfit(id)?.copy(isLiked = value)?.also { upsertOutfit(it) }
    }

    @Test
    fun shieldConsumeBlocksChildClick() {
        var clicks = 0
        composeRule.setContent {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes.forEach { it.consume() }
                            awaitPointerEvent(PointerEventPass.Main)
                                .changes.forEach { it.consume() }
                            awaitPointerEvent(PointerEventPass.Final)
                                .changes.forEach { it.consume() }
                        }
                    }
                },
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .clickable { clicks++ }
                        .semantics { contentDescription = "shield-child" },
                )
            }
        }
        composeRule.onNodeWithContentDescription("shield-child")
            .performTouchInput { click(center) }
        assertEquals(0, clicks)
    }

    @Test
    fun doubleTapUseInOutfitStopsAtMatchThenWindowExpires() {
        val repository = FakeItemRepository(
            listOf(
                item("coat", "我的大衣", Category.OUTERWEAR),
                item("shirt", "我的衬衫", Category.TOP),
                item("pants", "我的长裤", Category.BOTTOM),
                item("shoes", "我的鞋", Category.SHOES),
            ),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = repository,
                    outfitRepository = FakeOutfitRepository(),
                    initialEntry = WenwenNavEntry(WenwenRoute.Match),
                )
            }
        }
        // 先在搭配页等候选池就绪（真机穿透前提是直切后按钮
        // 同帧可点），再点外套单品进详情走「用它搭一套」入口。
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "试穿这套", substring = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("我的大衣，未锁定", substring = true).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("用它搭一套")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("用它搭一套")
            .performScrollTo()
        composeRule.waitForIdle()
        // 推进时钟让详情页落稳再点（waitForIdle 不等 delay）。
        composeRule.mainClock.advanceTimeBy(ClickThroughGuard.WINDOW_MILLIS + 50L)

        // 冻结时钟后点「用它搭一套」直切搭配页：防护窗内第二次
        // 物理点按落在「试穿这套」上必须被吞，停在搭配页。
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("用它搭一套")
            .performTouchInput { click(center) }
        // 搭配页按钮出现即在防护窗内点按：逐帧推进但不越过窗口。
        var elapsed = 0L
        while (composeRule.onAllNodesWithContentDescription(
                "试穿这套", substring = true,
            ).fetchSemanticsNodes().isEmpty() && elapsed < 300L
        ) {
            composeRule.mainClock.advanceTimeBy(16L)
            elapsed += 16L
        }
        composeRule.onNodeWithContentDescription("试穿这套", substring = true)
            .assertExists()
        // 等屏蔽层随 Effect 落到组合上（按钮与屏蔽同帧到达，
        // Effect 后一帧生效），仍在防护窗内。
        composeRule.mainClock.advanceTimeBy(48L)
        composeRule.onNodeWithContentDescription("试穿这套", substring = true)
            .performTouchInput { click(center) }
        composeRule.mainClock.advanceTimeBy(32L)
        composeRule.onNodeWithText("虚拟试穿").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("试穿这套", substring = true)
            .assertExists()

        // 防护窗外正常点按放行：进虚拟试穿页。
        composeRule.mainClock.advanceTimeBy(ClickThroughGuard.WINDOW_MILLIS)
        composeRule.onNodeWithContentDescription("试穿这套", substring = true)
            .performTouchInput { click(center) }
        var tryOnElapsed = 0L
        while (composeRule.onAllNodesWithText("虚拟试穿")
                .fetchSemanticsNodes().isEmpty() && tryOnElapsed < 2_000L
        ) {
            composeRule.mainClock.advanceTimeBy(50L)
            tryOnElapsed += 50L
        }
        composeRule.onNodeWithText("虚拟试穿").assertExists()
        composeRule.mainClock.autoAdvance = true
    }
}
