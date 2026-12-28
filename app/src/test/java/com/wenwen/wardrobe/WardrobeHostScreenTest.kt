package com.wenwen.wardrobe

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.navigation.WenwenNavEntry
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 生产宿主衣橱接线（Issue #164）：Room 观察结果进衣橱页，
 * 删除软删除落库、撤销恢复，读取失败重试真重订，不塞演示数据。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun realItem() = WardrobeItem(
        id = "real-coat",
        name = "我的大衣",
        category = Category.OUTERWEAR,
        colorName = "驼色",
        photoHash = "hash-coat",
        createdAt = 1L,
        updatedAt = 1L,
    )

    private class FakeItemRepository(
        initial: List<WardrobeItem>,
    ) : ItemRepository {
        val items = MutableStateFlow(initial)
        val deletedIds = mutableListOf<String>()
        val restoredIds = mutableListOf<String>()
        var failNextObserve = false
        var observeCount = 0

        override fun observeItems(): Flow<List<WardrobeItem>> {
            observeCount++
            return if (failNextObserve) {
                failNextObserve = false
                flow { throw IllegalStateException("read failed") }
            } else {
                items
            }
        }

        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id }

        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            items.value = items.value.filterNot { it.id == item.id } + item
            return item
        }

        override suspend fun deleteItem(id: String) {
            deletedIds += id
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun restoreItem(id: String) {
            restoredIds += id
            // 恢复后观察列表重新包含该件，和 Room 清删除标记后发射一致。
            if (items.value.none { it.id == id }) {
                items.value = items.value + WardrobeItem(
                    id = id, name = "我的大衣", category = Category.OUTERWEAR,
                    colorName = "驼色", photoHash = "hash-coat",
                )
            }
        }
    }

    private fun setHost(repository: ItemRepository) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = repository,
                    initialEntry = WenwenNavEntry(WenwenRoute.Wardrobe),
                )
            }
        }
    }

    @Test
    fun hostShowsRealItemsAndDeleteUndoPersist() {
        val repository = FakeItemRepository(listOf(realItem()))
        setHost(repository)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("共 1 件").assertExists()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("我的大衣，驼色")
            .performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("更多操作").performClick()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.onNodeWithText("删除这件？").assertExists()
        composeRule.onNodeWithContentDescription("确认删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            repository.deletedIds == listOf("real-coat")
        }
        composeRule.onNodeWithText("已删除「我的大衣」").assertExists()
        composeRule.onNodeWithContentDescription("我的大衣，驼色").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            repository.restoredIds == listOf("real-coat")
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(listOf("real-coat"), repository.deletedIds)
        assertEquals(listOf("real-coat"), repository.restoredIds)
    }

    @Test
    fun hostEmptyWardrobeShowsEmptyNotDemo() {
        setHost(FakeItemRepository(emptyList()))
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("衣橱还是空的")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
    }

    @Test
    fun hostReadFailureRetryResubscribes() {
        val repository = FakeItemRepository(listOf(realItem()))
        repository.failNextObserve = true
        setHost(repository)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("没能读出衣橱")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色").assertDoesNotExist()
        val before = repository.observeCount
        composeRule.onNodeWithText("重新读取").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(true, repository.observeCount > before)
    }

    @Test
    fun hostStaleDataWarningKeepsEntries() {
        // 先发射真实列表再抛错：页面保留旧条目并明示没能更新，不整页变空。
        val repository = object : ItemRepository {
            override fun observeItems(): Flow<List<WardrobeItem>> = flow {
                emit(listOf(realItem()))
                throw IllegalStateException("read failed after emit")
            }
            override suspend fun getItem(id: String): WardrobeItem? = realItem()
            override suspend fun upsertItem(item: WardrobeItem): WardrobeItem = item
            override suspend fun deleteItem(id: String) = Unit
            override suspend fun restoreItem(id: String) = Unit
        }
        setHost(repository)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("衣橱没能更新，显示的是上次读到的")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("我的大衣，驼色").assertExists()
        composeRule.onNodeWithContentDescription("重新读取衣橱").assertExists()
    }

    @Test
    fun hostWardrobeStateSurvivesTabDetailAndSavedRestore() {
        // Issue #186 宿主级三路径：真实 WenwenApp 切 Tab、进详情返回、
        // 保存实例状态恢复（模拟杀进程），搜索与筛选都保留且作用于结果集。
        val shirt = WardrobeItem(
            id = "real-shirt", name = "我的衬衫", category = Category.TOP,
            colorName = "白色", photoHash = "hash-shirt", createdAt = 2L, updatedAt = 2L,
        )
        val repository = FakeItemRepository(listOf(realItem(), shirt))
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = repository,
                    initialEntry = WenwenNavEntry(WenwenRoute.Wardrobe),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .performTextInput("大衣")
        // 全部筛选下衬衫已被搜索挡住，单独证明搜索作用于结果集。
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("筛选").performClick()
        // 即时生效（Issue #651）：点外套件数胶囊立刻筛，系统返回只关抽屉。
        composeRule.onNodeWithContentDescription("外套 1").performClick()
        // 点抽屉外区域关闭，已即时生效的条件不回滚。
        composeRule.onAllNodes(androidx.compose.ui.test.isRoot())[0]
            .performTouchInput {
            click(androidx.compose.ui.geometry.Offset(180f, 40f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()

        // 切今日再回衣橱：宿主 holder 按 Tab 隔离保留本页状态。
        composeRule.onNodeWithContentDescription("今日").performClick()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项").assertExists()
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").assertExists()

        // 进类别二级页返回（Issue #651）：衣橱页离组合再恢复，搜索筛选不丢。
        composeRule.onNodeWithContentDescription("我的大衣，驼色").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("用它搭一套").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项").assertExists()
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()

        // 保存实例状态恢复：模拟进程被杀后重建，状态仍在。
        tester.emulateSavedInstanceStateRestore()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的大衣，驼色")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项").assertExists()
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").assertExists()
        // 搜索值本身恢复为原词，不只看清空按钮存在。
        composeRule.onNodeWithText("大衣").assertExists()
        // 清空搜索后衬衫仍被外套筛选挡住；切全部后衬衫出现，
        // 证明搜索与筛选分别作用于结果集，不是任一条件冒充。
        composeRule.onNodeWithContentDescription("清空搜索").performClick()
        composeRule.onNodeWithText("大衣").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("我的衬衫，白色").assertDoesNotExist()
        // 品类在筛选抽屉里（Issue #361/#651）：开抽屉点全部即时生效。
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项").performClick()
        composeRule.onNodeWithContentDescription("全部 2").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("我的衬衫，白色")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    // Issue #656 宿主级回归：搜索手势状态进保存态原样恢复。

    private fun manyItems(count: Int = 30): List<WardrobeItem> =
        (1..count).map { index ->
            WardrobeItem(
                id = "item-$index",
                name = "单品$index",
                category = Category.TOP,
                colorName = "白色",
                photoHash = "hash-$index",
                createdAt = index.toLong(),
                updatedAt = index.toLong(),
            )
        }

    /** 滚到深处并等搜索收起落稳（标题行双图标出现、输入框不在）。 */
    private fun scrollDeepUntilSearchCollapsed() {
        // 语义滚动到深处单品：网格真实位置进深处，位置校正
        // 把搜索目标打到收起并落稳，与用户下滑到深处同终态。
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToIndex(24)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription("搜索")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
    }

    /** 点当前屏内一件单品进类别二级页。 */
    private fun clickVisibleItem() {
        val nodes = composeRule.onAllNodesWithContentDescription(
            "单品", substring = true,
        )
        val bounds = nodes.fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val screenHeight = bounds.maxOf { it.bottom }
        val index = bounds.indexOfFirst { rect ->
            rect.center.y in (screenHeight * 0.2f)..(screenHeight * 0.75f)
        }
        check(index >= 0) { "屏内没有可点单品 bounds=$bounds" }
        nodes[index].performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("用它搭一套")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * 时钟暂停下直接触发语义 OnClick：输入注入在暂停时钟下
     * 不落地，语义动作同步走导航，随后逐帧推进看首帧。
     */
    private fun clickSemanticsAction(description: String) {
        val node = composeRule
            .onNodeWithContentDescription(description)
            .fetchSemanticsNode()
        val action = node.config[SemanticsActions.OnClick].action
        check(action != null) { "$description 没有 OnClick 语义动作" }
        action.invoke()
    }

    /**
     * 逐帧推进到衣橱页出现，再推进三帧等飞行壳坐标量测，
     * 返回时仍在返回后最初几帧内（旧口径收缩动画未落稳，
     * 端点节点不存在，可判别首帧是否即收起）。
     */
    private fun advanceUntilWardrobeFirstFrames() {
        repeat(60) {
            composeRule.mainClock.advanceTimeByFrame()
            if (composeRule.onAllNodesWithText("我的衣橱")
                    .fetchSemanticsNodes().isNotEmpty()
            ) {
                repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
                return
            }
        }
        check(false) { "逐帧推进 60 帧衣橱页仍未出现" }
    }

    @Test
    fun deepCollapsedDetailReturnIsCollapsedOnFirstFrames() {
        // 深处收起进详情返回：首帧即收起。时钟暂停逐帧推进
        // 到衣橱出现后最初几帧，端点节点（标题行搜索与筛选
        // 双图标）已在、输入框不在；旧口径此时正播收缩动画，
        // 端点节点皆无。切 Tab 与保存实例恢复同口径一致。
        val repository = FakeItemRepository(manyItems())
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = repository,
                    initialEntry = WenwenNavEntry(WenwenRoute.Wardrobe),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "单品", substring = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        scrollDeepUntilSearchCollapsed()

        clickVisibleItem()
        composeRule.mainClock.autoAdvance = false
        clickSemanticsAction("返回")
        advanceUntilWardrobeFirstFrames()
        composeRule.onNodeWithContentDescription("搜索").assertExists()
        composeRule.onNodeWithContentDescription("筛选").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索").assertExists()

        // 切今日再回衣橱：仍是深处收起，不闪展开。
        composeRule.onNodeWithContentDescription("今日").performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        clickSemanticsAction("衣橱")
        advanceUntilWardrobeFirstFrames()
        composeRule.onNodeWithContentDescription("搜索").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        // 保存实例状态恢复（模拟进程被杀重建）：仍深处收起。
        composeRule.mainClock.autoAdvance = false
        tester.emulateSavedInstanceStateRestore()
        advanceUntilWardrobeFirstFrames()
        composeRule.onNodeWithContentDescription("搜索").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索").assertExists()
    }

    @Test
    fun deepManualExpandedDetailReturnStaysExpanded() {
        // 深处手动展开进详情返回：保持展开。旧口径手动展开
        // 标记丢失，锚点恢复落深处后位置校正打回收起。
        // 保存实例恢复（模拟进程被杀，首帧加载态）同样保持。
        val repository = FakeItemRepository(manyItems())
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    itemRepository = repository,
                    initialEntry = WenwenNavEntry(WenwenRoute.Wardrobe),
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "单品", substring = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        scrollDeepUntilSearchCollapsed()
        composeRule.onNodeWithContentDescription("搜索").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "搜索单品、颜色、标签",
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        clickVisibleItem()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertExists()
        composeRule.onNodeWithContentDescription("搜索")
            .assertDoesNotExist()

        // 进程重建：首帧加载态不复位恢复的手动展开，
        // 内容到达锚点落深处后仍保持展开。
        tester.emulateSavedInstanceStateRestore()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "搜索单品、颜色、标签",
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertExists()
        composeRule.onNodeWithContentDescription("搜索")
            .assertDoesNotExist()
    }

    @Test
    fun topExpandedDetailReturnStaysExpanded() {
        // 顶部展开进详情返回：保持展开，不误收。
        val repository = FakeItemRepository(manyItems())
        setHost(repository)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithContentDescription(
                "单品", substring = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertExists()
        clickVisibleItem()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertExists()
        composeRule.onNodeWithContentDescription("搜索")
            .assertDoesNotExist()
    }
}
