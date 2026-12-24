package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 生产宿主洗牌与选择器接线（Issue #166）：真实牌组单品条长按
 * 一步锁定（Issue #536）、空衣橱诚实空状态、喜欢落库与失败
 * 保留、部位为空引导录入，全程不出现演示单品与演示徽标。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ShuffleSelectorHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun realItem(
        id: String,
        category: Category,
        name: String,
        color: String,
    ) = WardrobeItem(
        id = id,
        name = name,
        category = category,
        colorName = color,
        seasons = listOf(Season.ALL_SEASON),
        photoHash = "hash-$id",
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun realItems() = listOf(
        realItem("r-top", Category.TOP, "我的针织衫", "奶白"),
        realItem("r-top-2", Category.TOP, "我的衬衫", "白色"),
        realItem("r-bottom", Category.BOTTOM, "我的直筒裤", "浅灰"),
        realItem("r-bottom-2", Category.BOTTOM, "我的牛仔裤", "深蓝"),
        realItem("r-outer", Category.OUTERWEAR, "我的大衣", "驼色"),
        realItem("r-shoes", Category.SHOES, "我的乐福鞋", "黑色"),
        realItem("r-bag", Category.BAG, "我的托特包", "燕麦棕"),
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

    private class FakeOutfitRepository : OutfitRepository {
        val outfits = MutableStateFlow<List<Outfit>>(emptyList())
        var failUpserts = false
        override fun observeOutfits(): Flow<List<Outfit>> = outfits
        override fun observeFavoriteOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isFavorite } }
        override fun observeLikedOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isLiked } }
        override suspend fun getOutfit(id: String): Outfit? =
            outfits.value.firstOrNull { it.id == id }
        override suspend fun upsertOutfit(outfit: Outfit): Outfit {
            if (failUpserts) throw IllegalStateException("disk full")
            // 与 Room 口径一致：已有记录保留收藏/喜欢标记
            val existing = outfits.value.firstOrNull { it.id == outfit.id }
            val saved = outfit.copy(
                id = outfit.id.ifBlank { "outfit-${outfits.value.size + 1}" },
                isFavorite = existing?.isFavorite ?: outfit.isFavorite,
                isLiked = existing?.isLiked ?: outfit.isLiked,
            )
            outfits.value = outfits.value.filterNot { it.id == saved.id } + saved
            return saved
        }
        override suspend fun deleteOutfit(id: String) {
            outfits.value = outfits.value.filterNot { it.id == id }
        }
        override suspend fun updateFavorite(id: String, value: Boolean): Outfit? =
            update(id) { it.copy(isFavorite = value) }
        override suspend fun updateLiked(id: String, value: Boolean): Outfit? {
            if (failUpserts) throw IllegalStateException("disk full")
            return update(id) { it.copy(isLiked = value) }
        }
        private fun update(id: String, change: (Outfit) -> Outfit): Outfit? {
            val current = outfits.value.firstOrNull { it.id == id } ?: return null
            val updated = change(current)
            outfits.value = outfits.value.map { if (it.id == id) updated else it }
            return updated
        }
    }

    private fun setHost(
        route: WenwenRoute,
        items: List<WardrobeItem>,
        outfits: FakeOutfitRepository = FakeOutfitRepository(),
    ): FakeOutfitRepository {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = FakeItemRepository(items),
                    outfitRepository = outfits,
                    initialEntry = WenwenNavEntry(route),
                )
            }
        }
        return outfits
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun hostShuffleRealDeckLongPressLockApplies() {
        setHost(WenwenRoute.Shuffle, realItems())
        waitForText("我的针织衫")
        composeRule.onNodeWithText("我的大衣").assertExists()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("奶油开衫").assertDoesNotExist()
        composeRule.onNodeWithText("本套单品").assertExists()

        // 长按大衣单品条 520ms 一步锁定，不进抽屉（Issue #536）
        composeRule.mainClock.autoAdvance = false
        composeRule
            .onNodeWithContentDescription("我的大衣，驼色", substring = true)
            .performTouchInput {
                down(center)
                advanceEventTime(600)
                up()
            }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule
            .onNodeWithContentDescription("我的大衣，驼色，已锁定", substring = true)
            .assertExists()
        waitForText("已锁定我的大衣，洗牌时保留它，其余继续换。")

        // 跳过后锁定大衣保槽位保留，其余部位换成下一套
        composeRule.onNodeWithContentDescription("跳过这套").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("我的大衣").assertExists()
        assertTrue(
            composeRule.onAllNodesWithText("我的衬衫").fetchSemanticsNodes()
                .isNotEmpty() ||
                composeRule.onAllNodesWithText("我的牛仔裤").fetchSemanticsNodes()
                    .isNotEmpty(),
        )
    }

    @Test
    fun hostShuffleEmptyWardrobeIsHonest() {
        setHost(WenwenRoute.Shuffle, emptyList())
        waitForText("衣服还不够凑一套")
        composeRule.onNodeWithText("去录入衣服").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("奶油开衫").assertDoesNotExist()
    }

    @Test
    fun hostShuffleLikePersistsAndUndoUpdates() {
        val outfits = setHost(WenwenRoute.Shuffle, realItems())
        waitForText("我的针织衫")
        // 卡内爱心喜欢当前套不换卡，落库成功才报已存到喜欢
        composeRule.onNodeWithContentDescription("喜欢这套搭配").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.count { it.isLiked } == 1
        }
        val saved = outfits.outfits.value.single { it.isLiked }
        assertEquals(5, saved.itemIds.size)
        assertTrue(saved.itemIds.all { it.startsWith("r-") })
        assertEquals(false, saved.isFavorite)
        waitForText("已存到喜欢，共 1 套。")

        // 再点爱心撤销喜欢，只改标记不删记录
        composeRule.onNodeWithContentDescription("已喜欢，点按取消喜欢")
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.count { it.isLiked } == 0
        }
        assertEquals(1, outfits.outfits.value.size)
        waitForText("已从喜欢里拿掉这一套。")
    }

    @Test
    fun hostShuffleLikeFailureKeepsCardAndRetrySucceeds() {
        val outfits = FakeOutfitRepository().apply { failUpserts = true }
        setHost(WenwenRoute.Shuffle, realItems(), outfits)
        waitForText("我的针织衫")
        composeRule.onNodeWithContentDescription("喜欢这套搭配").performClick()
        waitForText("喜欢没存上，这套还在，可以再试一次。")
        assertTrue(outfits.outfits.value.isEmpty())
        composeRule.onNodeWithText("我的针织衫").assertExists()

        outfits.failUpserts = false
        composeRule.onNodeWithContentDescription("喜欢这套搭配").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.count { it.isLiked } == 1
        }
        waitForText("已存到喜欢，共 1 套。")
    }

    @Test
    fun hostShuffleRestoresStoredLike() {
        // Room 已有喜欢记录：重进洗牌爱心直接是已喜欢，不靠会话记忆
        val outfits = FakeOutfitRepository().apply {
            outfits.value = listOf("r-top", "r-top-2").mapIndexed { index, top ->
                Outfit(
                    id = "stored-like-$index",
                    name = "洗牌搭配",
                    itemIds = listOf("r-outer", top, "r-bottom", "r-shoes", "r-bag"),
                    isLiked = true,
                )
            } + listOf("r-bottom-2").map { bottom ->
                Outfit(
                    id = "stored-like-bottom",
                    name = "洗牌搭配",
                    itemIds = listOf("r-outer", "r-top", bottom, "r-shoes", "r-bag"),
                    isLiked = true,
                )
            }
        }
        setHost(WenwenRoute.Shuffle, realItems(), outfits)
        waitForText("我的针织衫")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule
                .onAllNodesWithContentDescription("已喜欢，点按取消喜欢")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun hostSelectorSlotEmptyGuidesImport() {
        setHost(
            WenwenRoute.Match,
            listOf(realItem("r-top", Category.TOP, "我的针织衫", "奶白")),
        )
        // 只有一件上衣凑不齐五部位，搭配页不自动选件，等部位行出现
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("下装，还没有下装，点按去挑选")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("下装，还没有下装，点按去挑选")
            .performClick()
        waitForText("换一件下装")
        composeRule.onNodeWithText("还没有下装，录入一件或去衣橱看看")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("去录入衣服").performClick()
        waitForText("添加更多单品 · 建立你的衣橱")
    }
}
