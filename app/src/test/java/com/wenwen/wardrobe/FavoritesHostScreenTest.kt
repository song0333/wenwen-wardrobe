package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * 生产宿主收藏接线（Issue #167）：保存的收藏真实读出、与喜欢双列表不合并，
 * 移除清标记落库可撤销，失败保留卡片，缺失引用本页提示可移除，
 * 重启宿主后仍在、移除后不在，不出现演示数据。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FavoritesHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun realItem(
        id: String,
        name: String,
        category: Category = Category.TOP,
    ) = WardrobeItem(
        id = id,
        name = name,
        category = category,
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
        var failNextUpdate = false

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

        override suspend fun updateFavorite(id: String, value: Boolean): Outfit? {
            if (failNextUpdate) {
                failNextUpdate = false
                throw IllegalStateException("disk full")
            }
            return update(id) { it.copy(isFavorite = value) }
        }

        override suspend fun updateLiked(id: String, value: Boolean): Outfit? =
            update(id) { it.copy(isLiked = value) }

        private fun update(id: String, change: (Outfit) -> Outfit): Outfit? {
            val current = outfits.value.firstOrNull { it.id == id } ?: return null
            val updated = change(current)
            outfits.value = outfits.value.map { if (it.id == id) updated else it }
            return updated
        }
    }

    private var hostGeneration by mutableIntStateOf(0)

    private fun setHost(items: FakeItemRepository, outfits: FakeOutfitRepository) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                key(hostGeneration) {
                    WenwenApp(
                        itemRepository = items,
                        outfitRepository = outfits,
                        initialEntry = WenwenNavEntry(WenwenRoute.Favorites),
                    )
                }
            }
        }
    }

    /** 移除只走详情浮层文字按钮（Issue #601）：先点卡开浮层。 */
    private fun removeFavoriteViaOverlay(cardDescription: String = "我的搭配") {
        composeRule.onNodeWithContentDescription(cardDescription).performClick()
        composeRule.onNodeWithContentDescription("移除收藏，我的搭配").performClick()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNoText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun favoriteOutfit(
        id: String = "fav-1",
        name: String = "我的搭配",
        itemIds: List<String> = listOf("a", "b"),
        isFavorite: Boolean = true,
        isLiked: Boolean = false,
    ) = Outfit(
        id = id,
        name = name,
        itemIds = itemIds,
        createdAt = 1_735_689_600_000L,
        updatedAt = 1_735_689_600_000L,
        isFavorite = isFavorite,
        isLiked = isLiked,
    )

    @Test
    fun savedFavoriteReadOutAndLikedOnlyNotMerged() {
        val items = FakeItemRepository(
            listOf(realItem("a", "奶白针织"), realItem("b", "直筒裤")),
        )
        val outfits = FakeOutfitRepository(
            listOf(
                favoriteOutfit(),
                favoriteOutfit(
                    id = "like-1", name = "只喜欢的套",
                    isFavorite = false, isLiked = true,
                ),
                favoriteOutfit(
                    id = "both-1", name = "又收藏又喜欢",
                    isFavorite = true, isLiked = true,
                ),
            ),
        )
        setHost(items, outfits)
        waitForText("我的搭配")
        composeRule.onNodeWithText("又收藏又喜欢").assertExists()
        composeRule.onNodeWithText("只喜欢的套").assertDoesNotExist()
        composeRule.onNodeWithText("收藏 2 套 · 喜欢 2 套").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("驼色大衣通勤").assertDoesNotExist()
    }

    @Test
    fun openFavoriteCardShowsSelectedOutfitInTryOn() {
        val items = FakeItemRepository(
            listOf(
                realItem("a", "奶白针织"),
                realItem("b", "直筒裤", Category.BOTTOM),
            ),
        )
        val outfits = FakeOutfitRepository(listOf(favoriteOutfit()))
        setHost(items, outfits)
        waitForText("我的搭配")
        // 点卡进详情，详情里点试穿才进试穿页（Issue #523）
        composeRule.onNodeWithContentDescription("我的搭配").performClick()
        composeRule.onNodeWithContentDescription("试穿，我的搭配").performClick()
        // 试穿页单线展示所选收藏套（Issue #525）：确认区加单品条，
        // 不拿今日搭配顶替，两件套不崩。
        // #684 删状态行、卡片只显示部位名：未配置看主按钮副文案，
        // 所选套看槽卡语义（部位加衣服名），同槽多余件归历史附加。
        waitForText("配好就能生成试穿图")
        composeRule
            .onNodeWithContentDescription("上衣，奶白针织，点按换一件")
            .assertExists()
        composeRule
            .onNodeWithContentDescription("下装，直筒裤，点按换一件")
            .assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
        // 无分段切换（Issue #525）：没有上身图不冒充试穿，
        // 状态区直接给去配置主动作。
        waitForText("去配置")
    }

    @Test
    fun removePersistsAndUndoRestores() {
        val items = FakeItemRepository(
            listOf(realItem("a", "奶白针织"), realItem("b", "直筒裤")),
        )
        val outfits = FakeOutfitRepository(listOf(favoriteOutfit(isLiked = true)))
        setHost(items, outfits)
        waitForText("我的搭配")
        removeFavoriteViaOverlay()
        waitForText("收藏 0 套 · 喜欢 1 套")
        val stored = outfits.outfits.value.single()
        assertFalse(stored.isFavorite)
        // 移除收藏不动喜欢，双列表独立。
        assertTrue(stored.isLiked)
        waitForText("已移除收藏「我的搭配」")
        composeRule.onNodeWithContentDescription("撤销移除收藏").performClick()
        waitForText("我的搭配")
        assertTrue(outfits.outfits.value.single().isFavorite)
    }

    @Test
    fun removeFailureKeepsCardAndCanRetry() {
        val items = FakeItemRepository(
            listOf(realItem("a", "奶白针织"), realItem("b", "直筒裤")),
        )
        val outfits = FakeOutfitRepository(listOf(favoriteOutfit()))
        outfits.failNextUpdate = true
        setHost(items, outfits)
        waitForText("我的搭配")
        removeFavoriteViaOverlay()
        waitForText("移除没成功，这套还在收藏里，可以再试一次。")
        composeRule.onNodeWithContentDescription("我的搭配").assertExists()
        assertTrue(outfits.outfits.value.single().isFavorite)
        removeFavoriteViaOverlay()
        waitForText("收藏 0 套 · 喜欢 0 套")
        assertFalse(outfits.outfits.value.single().isFavorite)
    }

    @Test
    fun missingItemPromptsAndRemovesOnThisPage() {
        val items = FakeItemRepository(listOf(realItem("a", "奶白针织")))
        val outfits = FakeOutfitRepository(
            listOf(favoriteOutfit(itemIds = listOf("a", "deleted-item"))),
        )
        setHost(items, outfits)
        waitForText("这套里有单品已删除")
        removeFavoriteViaOverlay("我的搭配，有单品已删除，可移除收藏")
        waitForText("收藏 0 套 · 喜欢 0 套")
        assertFalse(outfits.outfits.value.single().isFavorite)
    }

    @Test
    fun emptyFavoritesHonestNoDemo() {
        val items = FakeItemRepository(emptyList())
        val outfits = FakeOutfitRepository(emptyList())
        setHost(items, outfits)
        waitForText("还没有收藏搭配。在搭配页保存的整套会出现在这里，存好以后穿。")
        composeRule.onNodeWithText("收藏 0 套 · 喜欢 0 套").assertExists()
        composeRule.onNodeWithText("演示数据").assertDoesNotExist()
    }

    @Test
    fun favoriteSurvivesHostRestartAndRemovalStaysGone() {
        val items = FakeItemRepository(
            listOf(realItem("a", "奶白针织"), realItem("b", "直筒裤")),
        )
        val outfits = FakeOutfitRepository(listOf(favoriteOutfit()))
        setHost(items, outfits)
        waitForText("我的搭配")
        // 重启宿主（新组合、同仓储）收藏仍在。
        hostGeneration++
        waitForText("我的搭配")
        removeFavoriteViaOverlay()
        waitForText("收藏 0 套 · 喜欢 0 套")
        hostGeneration++
        waitForText("还没有收藏搭配。在搭配页保存的整套会出现在这里，存好以后穿。")
        assertEquals(false, outfits.outfits.value.single().isFavorite)
    }
}
