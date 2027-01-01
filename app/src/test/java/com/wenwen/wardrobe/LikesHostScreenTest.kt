package com.wenwen.wardrobe

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createComposeRule
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.navigation.WenwenNavEntry
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
 * 生产宿主喜欢接线（Issue #168）：Room isLiked 真实搭配进喜欢页，
 * 移除只清喜欢标记落库、收藏独立不受影响，生产不塞演示数据。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class LikesHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private class FakeItemRepository(
        initial: List<WardrobeItem>,
    ) : ItemRepository {
        val items = MutableStateFlow(initial)
        override fun observeItems(): Flow<List<WardrobeItem>> = items
        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id }
        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            items.value = items.value.filterNot { it.id == item.id } + item
            return item
        }
        override suspend fun deleteItem(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun restoreItem(id: String) = Unit
    }

    private class FakeOutfitRepository(
        initial: List<Outfit>,
    ) : OutfitRepository {
        val outfits = MutableStateFlow(initial)
        var failUpdateLiked = false
        override fun observeOutfits(): Flow<List<Outfit>> = outfits
        override fun observeFavoriteOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isFavorite } }
        override fun observeLikedOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isLiked } }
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
            update(id) { it.copy(isFavorite = value) }
        override suspend fun updateLiked(id: String, value: Boolean): Outfit? {
            if (failUpdateLiked) throw IllegalStateException("write failed")
            return update(id) { it.copy(isLiked = value) }
        }
        private fun update(id: String, change: (Outfit) -> Outfit): Outfit? {
            val current = outfits.value.firstOrNull { it.id == id } ?: return null
            val updated = change(current)
            outfits.value = outfits.value.map { if (it.id == id) updated else it }
            return updated
        }
    }

    private fun realItem(id: String, name: String) = WardrobeItem(
        id = id,
        name = name,
        category = Category.OUTERWEAR,
        colorName = "驼色",
        photoHash = "hash-$id",
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun likedOutfit() = Outfit(
        id = "liked-real",
        name = "我的大衣搭配",
        itemIds = listOf("real-coat", "gone-item"),
        isFavorite = true,
        isLiked = true,
        createdAt = 1L,
        updatedAt = 1797638400000L,
    )

    /** 移除只走详情浮层文字按钮（Issue #601）：先点卡开浮层。 */
    private fun removeLikeViaOverlay() {
        composeRule
            .onNodeWithContentDescription("我的大衣搭配，有单品已删除，可移除喜欢")
            .performClick()
        composeRule.onNodeWithContentDescription("移除喜欢，我的大衣搭配")
            .performClick()
    }

    private fun setHost(items: ItemRepository, outfits: OutfitRepository) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = items,
                    outfitRepository = outfits,
                    initialEntry = WenwenNavEntry(WenwenRoute.Likes),
                )
            }
        }
    }

    @Test
    fun hostShowsRealLikedOutfitAndRemovePersistsKeepingFavorite() {
        val outfits = FakeOutfitRepository(listOf(likedOutfit()))
        setHost(FakeItemRepository(listOf(realItem("real-coat", "我的大衣"))), outfits)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("收藏 1 套 · 喜欢 1 套").assertExists()
        composeRule.onNodeWithText("这套里有单品已删除").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("柔和通勤").assertDoesNotExist()

        removeLikeViaOverlay()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.single().isLiked.not()
        }
        // 移除只清喜欢，收藏标记独立保留，搭配本身不删。
        assertTrue(outfits.outfits.value.single().isFavorite)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("还没有喜欢的搭配。在今日或洗牌里右滑喜欢一套，这里就会留下来。")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun hostRemoveFailureKeepsCardAndShowsMessage() {
        val outfits = FakeOutfitRepository(listOf(likedOutfit()))
            .apply { failUpdateLiked = true }
        setHost(FakeItemRepository(listOf(realItem("real-coat", "我的大衣"))), outfits)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
        removeLikeViaOverlay()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("移除没成功，这套还在喜欢里，可以再试一次")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("我的大衣搭配").assertExists()
        assertTrue(outfits.outfits.value.single().isLiked)
        assertFalse(outfits.outfits.value.single().deletedAt != null)
        assertEquals("liked-real", outfits.outfits.value.single().id)
    }

    @Test
    fun hostRemoveThenUndoRestoresLikeKeepingFavorite() {
        val outfits = FakeOutfitRepository(listOf(likedOutfit()))
        setHost(FakeItemRepository(listOf(realItem("real-coat", "我的大衣"))), outfits)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
        removeLikeViaOverlay()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("已移除喜欢「我的大衣搭配」")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(outfits.outfits.value.single().isLiked)
        composeRule.onNodeWithContentDescription("撤销移除喜欢").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.single().isLiked
        }
        // 撤销只写回喜欢标记，收藏独立保留。
        assertTrue(outfits.outfits.value.single().isFavorite)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun hostCardClickOpensTryOnWithSelectedPresentItems() {
        val outfits = FakeOutfitRepository(listOf(likedOutfit()))
        setHost(FakeItemRepository(listOf(realItem("real-coat", "我的大衣"))), outfits)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
        // 点卡进详情，详情点试穿；部分单品已删也进试穿，
        // 只带未删的我的大衣一件（Issue #523）。
        composeRule.onNodeWithContentDescription("我的大衣搭配，有单品已删除，可移除喜欢")
            .performClick()
        composeRule.onNodeWithContentDescription("试穿，我的大衣搭配").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("配好就能生成试穿图")
                .fetchSemanticsNodes().isNotEmpty()
        }
        // #684 卡片只显示部位名，衣服名在槽卡语义里。
        composeRule
            .onNodeWithContentDescription("外套，我的大衣，点按换一件")
            .assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
    }

    @Test
    fun hostCardClickAllItemsMissingStaysAndExplains() {
        val outfits = FakeOutfitRepository(listOf(likedOutfit()))
        setHost(FakeItemRepository(emptyList()), outfits)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的大衣搭配")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("我的大衣搭配，有单品已删除，可移除喜欢")
            .performClick()
        composeRule.onNodeWithContentDescription("试穿，我的大衣搭配").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("这套单品都已删除，没法试穿，可以移除喜欢")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("我的大衣搭配").assertExists()
        assertTrue(outfits.outfits.value.single().isLiked)
    }
}
