package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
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
 * 生产宿主搭配接线（Issue #165）：候选池只含 Room 未删除单品，
 * 空库诚实空状态，保存落库标收藏、失败保留选择可重试，
 * 选择器提交真实单品返回保留选中与锁定，不出现演示单品。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class MatchHostScreenTest {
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
        var failNextUpsert = false
        var upsertCount = 0

        override fun observeOutfits(): Flow<List<Outfit>> = outfits

        override fun observeFavoriteOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isFavorite } }

        override fun observeLikedOutfits(): Flow<List<Outfit>> =
            outfits.map { list -> list.filter { it.isLiked } }

        override suspend fun getOutfit(id: String): Outfit? =
            outfits.value.firstOrNull { it.id == id }

        override suspend fun upsertOutfit(outfit: Outfit): Outfit {
            upsertCount++
            if (failNextUpsert) {
                failNextUpsert = false
                throw IllegalStateException("disk full")
            }
            outfits.value = outfits.value.filterNot { it.id == outfit.id } + outfit
            return outfit
        }

        override suspend fun deleteOutfit(id: String) {
            outfits.value = outfits.value.filterNot { it.id == id }
        }

        override suspend fun updateFavorite(id: String, value: Boolean): Outfit? =
            update(id) { it.copy(isFavorite = value) }

        override suspend fun updateLiked(id: String, value: Boolean): Outfit? =
            update(id) { it.copy(isLiked = value) }

        private fun update(id: String, change: (Outfit) -> Outfit): Outfit? {
            val current = outfits.value.firstOrNull { it.id == id } ?: return null
            val updated = change(current)
            outfits.value = outfits.value.map { if (it.id == id) updated else it }
            return updated
        }
    }

    private fun setHost(
        items: FakeItemRepository,
        outfits: FakeOutfitRepository = FakeOutfitRepository(),
    ): FakeOutfitRepository {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = items,
                    outfitRepository = outfits,
                    initialEntry = WenwenNavEntry(WenwenRoute.Match),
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
    fun hostShowsRealPoolWithoutDemoItems() {
        setHost(FakeItemRepository(realItems()))
        waitForText("我的针织衫")
        composeRule.onNodeWithText("我的直筒裤").assertExists()
        composeRule.onNodeWithText("我的大衣").assertExists()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithText("针织打底").assertDoesNotExist()
        composeRule.onNodeWithText("羊绒大衣").assertDoesNotExist()
    }

    @Test
    fun hostEmptyWardrobeIsHonestEmptyState() {
        setHost(FakeItemRepository(emptyList()))
        waitForText("还没有单品")
        composeRule.onNodeWithText("去录入衣服").assertIsDisplayed()
        composeRule.onNodeWithText("针织打底").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
    }

    @Test
    fun hostSavePersistsFavoriteOutfit() {
        val outfits = setHost(FakeItemRepository(realItems()))
        waitForText("我的针织衫")
        // 底栏悬浮遮挡底部入口中心点，宿主接线用语义点击；
        // 可达性由 MatchScreenTest 底部入口用例覆盖。
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.size == 1
        }
        val saved = outfits.outfits.value.single()
        assertTrue(saved.isFavorite)
        assertEquals(false, saved.isLiked)
        assertEquals(5, saved.itemIds.size)
        assertTrue(saved.itemIds.all { it.startsWith("r-") })
        waitForText("已保存，可在收藏里查看。")
        composeRule.onNodeWithContentDescription("搭配已保存").assertExists()
    }

    @Test
    fun hostSaveFailureKeepsSelectionAndRetrySucceeds() {
        val outfits = FakeOutfitRepository().apply { failNextUpsert = true }
        setHost(FakeItemRepository(realItems()), outfits)
        waitForText("我的针织衫")
        // 底栏悬浮遮挡底部入口中心点，宿主接线用语义点击；
        // 可达性由 MatchScreenTest 底部入口用例覆盖。
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForText("保存失败，当前选择还在，可以再试一次。")
        composeRule.onNodeWithContentDescription("搭配已保存").assertDoesNotExist()
        assertTrue(outfits.outfits.value.isEmpty())
        // 选择原样保留
        composeRule.onNodeWithText("我的针织衫").assertExists()
        composeRule.onNodeWithText("我的直筒裤").assertExists()

        // 底栏悬浮遮挡底部入口中心点，宿主接线用语义点击；
        // 可达性由 MatchScreenTest 底部入口用例覆盖。
        composeRule.onNodeWithContentDescription("保存这套搭配")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.size == 1
        }
        // 重试复用同一次尝试，只建一套收藏
        assertEquals(2, outfits.upsertCount)
        assertEquals(1, outfits.outfits.value.size)
        waitForText("已保存，可在收藏里查看。")
    }

    @Test
    fun hostSelectorSubmitRealItemKeepsSelectionAndLock() {
        setHost(FakeItemRepository(realItems()))
        waitForText("我的针织衫")
        // 锁定上衣，再进下装选择器换真实牛仔裤
        composeRule.onNodeWithContentDescription("锁定上衣").performClick()
        composeRule.onNodeWithContentDescription("下装 我的直筒裤，浅灰，点按替换")
            .performClick()
        waitForText("换一件下装")
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("我的牛仔裤，四季").performClick()
        composeRule.onNodeWithText("就换这件").performClick()

        waitForText("选择单品")
        composeRule.onNodeWithText("我的牛仔裤").assertExists()
        composeRule.onNodeWithText("我的针织衫").assertExists()
        composeRule.onNodeWithContentDescription("上衣 我的针织衫，奶白，已锁定")
            .assertExists()
    }

    @Test
    fun hostDeletedSelectionClearsSlot() {
        val items = FakeItemRepository(realItems())
        setHost(items)
        waitForText("我的乐福鞋")
        items.items.value = items.items.value.filterNot { it.id == "r-shoes" }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("我的乐福鞋")
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("未选择").assertExists()
        composeRule.onAllNodesWithContentDescription("演示数据")
            .fetchSemanticsNodes().isEmpty()
    }
}
