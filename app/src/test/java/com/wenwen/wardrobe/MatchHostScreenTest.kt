package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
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
import org.junit.Assert.assertFalse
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
        // 保存走底部心动（Issue #598），首屏直接可见可点。
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.size == 1
        }
        val saved = outfits.outfits.value.single()
        assertTrue(saved.isFavorite)
        assertEquals(false, saved.isLiked)
        // Issue #597：新搭配只保存四槽，真实包不进保存清单。
        assertEquals(4, saved.itemIds.size)
        // Issue #598：起始自动补全真实理由随心动落库，不写空覆盖。
        assertTrue(!saved.aiReason.isNullOrBlank())
        assertTrue(saved.itemIds.all { it.startsWith("r-") })
        waitForText("已收藏，可在收藏里查看。")
        composeRule.onNodeWithContentDescription("取消心动").assertExists()
    }

    @Test
    fun hostSaveFailureKeepsSelectionAndRetrySucceeds() {
        val outfits = FakeOutfitRepository().apply { failNextUpsert = true }
        setHost(FakeItemRepository(realItems()), outfits)
        waitForText("我的针织衫")
        // 保存走底部心动（Issue #598），首屏直接可见可点。
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed()
            .performClick()
        waitForText("保存失败，当前选择还在，可以再试一次。")
        composeRule.onNodeWithContentDescription("取消心动").assertDoesNotExist()
        assertTrue(outfits.outfits.value.isEmpty())
        // 选择原样保留
        composeRule.onNodeWithText("我的针织衫").assertExists()
        composeRule.onNodeWithText("我的直筒裤").assertExists()

        // 保存走底部心动（Issue #598），首屏直接可见可点。
        composeRule.onNodeWithContentDescription("心动本套搭配")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outfits.outfits.value.size == 1
        }
        // 重试复用同一次尝试，只建一套收藏
        assertEquals(2, outfits.upsertCount)
        assertEquals(1, outfits.outfits.value.size)
        waitForText("已收藏，可在收藏里查看。")
    }

    @Test
    fun hostSelectorSubmitRealItemKeepsSelectionAndLock() {
        setHost(FakeItemRepository(realItems()))
        waitForText("我的针织衫")
        // 扇形自定义动作锁定上衣（Issue #520），再进下装选择器换真实牛仔裤
        val topNode = composeRule
            .onNodeWithContentDescription("上衣，我的针织衫，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
            .fetchSemanticsNode()
        composeRule.runOnIdle {
            topNode.config[SemanticsActions.CustomActions]
                .first { it.label == "锁定" }.action()
        }
        // Issue #599：点按已有单品进详情，空槽点按进选择器。
        // 横滑下装到不穿空位后点空槽进选择器换真实牛仔裤。
        composeRule.onNodeWithContentDescription("下装，我的直筒裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
            .performTouchInput {
                swipe(center, Offset(center.x - 400f, center.y), 250)
            }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("下装，我的牛仔裤，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
            .performTouchInput {
                swipe(center, Offset(center.x - 400f, center.y), 250)
            }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("已留空 · 不穿")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已留空 · 不穿").performClick()
        waitForText("换一件下装")
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("我的牛仔裤，四季").performClick()
        composeRule.onNodeWithText("就换这件").performClick()

        waitForText("心动")
        composeRule.onNodeWithText("我的牛仔裤").assertExists()
        composeRule.onNodeWithText("我的针织衫").assertExists()
        composeRule.onNodeWithContentDescription("上衣，我的针织衫，已锁定，点按看详情，双击解锁，横滑换件，长按选动作")
            .assertExists()
        // Issue #539：已锁定时扇形动作改「解锁」，点选真正解锁。
        val lockedTopNode = composeRule
            .onNodeWithContentDescription("上衣，我的针织衫，已锁定，点按看详情，双击解锁，横滑换件，长按选动作")
            .fetchSemanticsNode()
        val labels = lockedTopNode.config[SemanticsActions.CustomActions]
            .map { it.label }
        assertTrue("解锁" in labels)
        assertFalse("锁定" in labels)
        composeRule.runOnIdle {
            lockedTopNode.config[SemanticsActions.CustomActions]
                .first { it.label == "解锁" }.action()
        }
        waitForText("已解锁上衣，洗牌和 AI 补全可以换它。")
        composeRule.onNodeWithContentDescription("上衣，我的针织衫，未锁定，点按看详情，双击锁定，横滑换件，长按选动作")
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
        assertTrue(composeRule.onAllNodesWithText("还没有鞋").fetchSemanticsNodes().isNotEmpty())
        composeRule.onAllNodesWithContentDescription("演示数据")
            .fetchSemanticsNodes().isEmpty()
    }
}
