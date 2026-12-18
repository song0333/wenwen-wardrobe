package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assume.assumeTrue
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeWearRecorder
import com.wenwen.wardrobe.ui.navigation.DemoSessionStore
import com.wenwen.wardrobe.ui.navigation.DemoWearRecordRepository
import com.wenwen.wardrobe.ui.navigation.ItemResolution
import com.wenwen.wardrobe.ui.navigation.OutfitResolution
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.navigation.WenwenNavEntry
import com.wenwen.wardrobe.ui.navigation.WenwenNavigator
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.demoFinalizeSlots
import com.wenwen.wardrobe.ui.navigation.persistedFinalizeSlots
import com.wenwen.wardrobe.ui.navigation.resolveItem
import com.wenwen.wardrobe.ui.navigation.resolveOutfit
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #126 线 A：20 编辑 / 21 定版真数据接线。
 * 覆盖路由带 id、宿主解析优先级、演示会话回写、定版确认与误确认纠正、
 * Room 撤销删除，以及宿主级 08→20 保存回写、04→21 完整清单两条真路径。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class EditFinalizeWiringTest {
    @get:Rule val composeRule = createComposeRule()

    private fun persistedItem(id: String, name: String = "真实大衣") = WardrobeItem(
        id = id,
        name = name,
        category = Category.OUTERWEAR,
        photoHash = "hash-main.webp",
    )

    @Test fun navigatorCarriesItemAndOutfitIds() {
        val navigator = WenwenNavigator()
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "coat")
        assertEquals("coat", navigator.currentEntry.itemId)
        // 同路由不同单品是新页，同单品重复打开不重复压栈。
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "top-knit")
        navigator.navigate(WenwenRoute.ItemDetail, itemId = "top-knit")
        assertEquals(3, navigator.entries.size)
        navigator.navigate(WenwenRoute.EditItem, itemId = "top-knit")
        assertEquals(WenwenRoute.EditItem, navigator.current)
        assertEquals("top-knit", navigator.currentEntry.itemId)
        assertTrue(navigator.goBack())
        assertEquals("top-knit", navigator.currentEntry.itemId)
        navigator.navigate(WenwenRoute.Finalize, outfitId = "demo-1")
        assertEquals("demo-1", navigator.currentEntry.outfitId)
        // 参数种类对不上的导航直接拒绝，不产生不可解析页面。
        assertThrows(IllegalArgumentException::class.java) {
            WenwenNavEntry(WenwenRoute.Today, itemId = "coat")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WenwenNavEntry(WenwenRoute.ItemDetail, outfitId = "demo-1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WenwenNavEntry(WenwenRoute.EditItem, itemId = " ")
        }
    }

    @Test fun resolveItemPrefersPersistedThenDemoThenMissing() {
        val store = DemoSessionStore()
        // 本地库还没读完先 Loading，不抢先报缺失。
        assertEquals(ItemResolution.Loading, resolveItem("coat", null, store))
        // 真实单品与演示同 id 时读真实单品。
        val persisted = resolveItem("coat", listOf(persistedItem("coat")), store)
        assertTrue(persisted is ItemResolution.Persisted)
        assertEquals("真实大衣", (persisted as ItemResolution.Persisted).item.name)
        // 本地库没有、已知演示 id 读演示会话。
        val demo = resolveItem("coat", emptyList(), store)
        assertTrue(demo is ItemResolution.Demo)
        assertEquals("羊绒大衣", (demo as ItemResolution.Demo).item.name)
        // 统计页闲置行是独立演示单品，名字与统计行一致。
        val stats = resolveItem("stats-floral-dress", emptyList(), store)
        assertEquals("碎花连衣裙", (stats as ItemResolution.Demo).item.name)
        // 未知 id 与缺 id 都明示缺失，不造演示数据冒充。
        assertEquals(ItemResolution.Missing, resolveItem("no-such-item", emptyList(), store))
        assertEquals(ItemResolution.Missing, resolveItem(null, emptyList(), store))
    }

    @Test fun resolveOutfitCompleteIncompleteAndDemo() {
        val store = DemoSessionStore()
        val coat = persistedItem("real-coat")
        val top = persistedItem("real-top", "真实针织").copy(category = Category.TOP)
        val outfit = Outfit(id = "real-1", name = "真实套", itemIds = listOf("real-coat", "real-top"))
        assertEquals(
            OutfitResolution.Loading,
            resolveOutfit("real-1", null, emptyList(), store),
        )
        val complete = resolveOutfit("real-1", listOf(outfit), listOf(coat, top), store)
        assertTrue(complete is OutfitResolution.Persisted)
        assertEquals(
            listOf("真实大衣", "真实针织"),
            (complete as OutfitResolution.Persisted).items.map { it.name },
        )
        // 真实搭配缺件明示不完整，不拿演示单品补位。
        val incomplete = resolveOutfit("real-1", listOf(outfit), listOf(coat), store)
        assertTrue(incomplete is OutfitResolution.Incomplete)
        // 演示套按 id 解析到完整清单。
        val demo = resolveOutfit("demo-1", emptyList(), emptyList(), store)
        assertTrue(demo is OutfitResolution.Demo)
        assertEquals(5, (demo as OutfitResolution.Demo).outfit.items.size)
        assertEquals(OutfitResolution.Empty, resolveOutfit("no-such", emptyList(), emptyList(), store))
        assertEquals(OutfitResolution.Empty, resolveOutfit(null, emptyList(), emptyList(), store))
    }

    @Test fun demoSessionEditWritesBackAndUndoDeleteRestores() {
        val store = DemoSessionStore()
        val before = store.item("coat")!!
        store.applyEdit(
            EditableItem(
                id = "coat",
                name = "驼色羊绒大衣",
                categoryLabel = "外套",
                seasonLabel = "四季",
                status = ItemStatus.WASHING,
            ),
            deleted = false,
        )
        val after = store.item("coat")!!
        assertEquals("驼色羊绒大衣", after.name)
        assertEquals(ItemStatus.WASHING, after.status)
        assertEquals(before.wearCount, after.wearCount)
        // 删除后查不到，撤销删除后同一件回来。
        store.applyEdit(
            EditableItem("coat", after.name, "外套", "四季", after.status),
            deleted = true,
        )
        assertNull(store.item("coat"))
        store.applyEdit(
            EditableItem("coat", after.name, "外套", "四季", after.status),
            deleted = false,
        )
        assertEquals("驼色羊绒大衣", store.item("coat")!!.name)
    }

    @Test fun demoFinalizeConfirmAndCorrectReallyUndo() { runBlocking {
        val store = DemoSessionStore()
        val outfit = demoTodayOutfits.first()
        val slots = demoFinalizeSlots(outfit)
        // 完整清单：五件都在，部位按品类，包不标成配饰。
        assertEquals(outfit.items.map { it.name }, slots.map { it.itemName })
        assertEquals(listOf("外套", "上衣", "下装", "鞋", "包"), slots.map { it.partLabel })
        assertTrue(slots.all { it.itemId.isNotBlank() })
        val countsBefore = slots.associate { it.itemId to store.item(it.itemId)!!.wearCount }
        val lastWornBefore = slots.associate { it.itemId to store.item(it.itemId)!!.lastWornDaysAgo }
        val recorder = FinalizeWearRecorder(DemoWearRecordRepository(store))
        assertTrue(recorder.confirm(slots))
        slots.forEach { slot ->
            assertEquals(1, store.wearRecordsOf(slot.itemId).size)
            assertEquals(countsBefore.getValue(slot.itemId) + 1, store.item(slot.itemId)!!.wearCount)
            assertEquals(0, store.item(slot.itemId)!!.lastWornDaysAgo)
        }
        // 重复确认不重复记。
        assertFalse(recorder.confirm(slots))
        // 误确认纠正真实撤销整批，次数回退。
        assertTrue(recorder.correct())
        slots.forEach { slot ->
            assertTrue(store.wearRecordsOf(slot.itemId).isEmpty())
            assertEquals(countsBefore.getValue(slot.itemId), store.item(slot.itemId)!!.wearCount)
            // 纠正后最近穿着回种子基线，不留今天穿过。
            assertEquals(lastWornBefore.getValue(slot.itemId), store.item(slot.itemId)!!.lastWornDaysAgo)
        }
        assertFalse(recorder.correct())
        // 详情手动记录后定版再纠正：手动的今天保留，只撤销定版那批。
        val manual = store.item(slots.first().itemId)!!
        store.applyDetail(
            ItemDetailData(
                id = manual.id,
                wearCount = manual.wearCount + 1,
                lastWornDaysAgo = 0,
            ),
            deleted = false,
        )
        val recorder2 = FinalizeWearRecorder(DemoWearRecordRepository(store))
        assertTrue(recorder2.confirm(slots))
        assertTrue(recorder2.correct())
        assertEquals(0, store.item(slots.first().itemId)!!.lastWornDaysAgo)
        assertEquals(
            countsBefore.getValue(slots.first().itemId) + 1,
            store.item(slots.first().itemId)!!.wearCount,
        )
    } }

    @Test fun persistedFinalizeSlotsCarryRealIds() {
        val slots = persistedFinalizeSlots(
            listOf(
                persistedItem("real-coat"),
                persistedItem("real-bag", "真实包").copy(category = Category.BAG),
            ),
        )
        assertEquals(listOf("外套", "包"), slots.map { it.partLabel })
        assertEquals(listOf("real-coat", "real-bag"), slots.map { it.itemId })
    }

    @Test fun roomRestoreItemUndoesSoftDelete() { runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val items = RoomItemRepository(db)
            val saved = items.upsertItem(persistedItem("real-coat"))
            items.deleteItem(saved.id)
            assertNull(items.getItem(saved.id))
            items.restoreItem(saved.id)
            assertEquals("真实大衣", items.getItem(saved.id)!!.name)
            // 恢复后可正常更新，普通更新不复活已删除单品的门禁仍在。
            items.upsertItem(saved.copy(name = "改名大衣"))
            assertEquals("改名大衣", items.getItem(saved.id)!!.name)
            items.deleteItem(saved.id)
            assertThrows(IllegalStateException::class.java) {
                runBlocking { items.upsertItem(saved.copy(name = "偷偷复活")) }
            }
        } finally {
            db.close()
        }
    } }

    @Test fun hostDetailEditSaveWritesBackToDetail() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(
                    initialEntry = WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "coat"),
                )
            }
        }
        composeRule.onNodeWithText("羊绒大衣").assertExists()
        composeRule.onNodeWithText("编辑信息").performScrollTo().performClick()
        // 20 编辑看到的是详情那件单品。
        composeRule.onNodeWithText("编辑单品").assertExists()
        composeRule.onNodeWithContentDescription("单品名称")
            .performTextReplacement("驼色羊绒大衣")
        composeRule.onNodeWithText("完成").performClick()
        // 保存回写后详情名字变了。
        composeRule.onNodeWithText("单品详情").assertExists()
        composeRule.onNodeWithText("驼色羊绒大衣").assertExists()
    }

    @Test fun hostTryOnFinalizeConfirmAndCorrect() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(initialEntry = WenwenNavEntry(WenwenRoute.TryOn))
            }
        }
        composeRule.onNodeWithContentDescription("就穿这套").performClick()
        // 21 定版看到完整搭配清单五件。
        composeRule.onNodeWithText("定版确认").assertExists()
        listOf(
            "外套 羊绒大衣，未核对",
            "上衣 针织打底，未核对",
            "下装 直筒西裤，未核对",
            "鞋 乐福鞋，未核对",
            "包 小号托特包，未核对",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .performScrollTo().performClick()
        }
        composeRule.onNodeWithText("就穿这套").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已记入记录").assertExists()
        // 误确认纠正真实撤销，回到可确认状态。
        composeRule.onNodeWithContentDescription("误确认纠正，撤销本次记录")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("就穿这套").assertExists()
    }

    @Test fun hostPersistedDetailEditWritesBackToRoom() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val items = RoomItemRepository(db)
            runBlocking { items.upsertItem(persistedItem("real-coat")) }
            composeRule.setContent {
                WenwenWardrobeTheme(darkTheme = false) {
                    WenwenApp(
                        itemRepository = items,
                        initialEntry = WenwenNavEntry(
                            WenwenRoute.ItemDetail, itemId = "real-coat",
                        ),
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("真实大衣").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("编辑信息").performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("编辑单品").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithContentDescription("单品名称")
                .performTextReplacement("真实改名大衣")
            composeRule.onNodeWithText("完成").performClick()
            // 回写落 Room 后详情显示新名，仓储里也是新名。
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("真实改名大衣").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("真实改名大衣", runBlocking { items.getItem("real-coat") }!!.name)
        } finally {
            db.close()
        }
    }

    @Test fun hostSameIdPersistedDeleteUndoRestoresRoomNotDemo() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val items = RoomItemRepository(db)
            // 真实单品与演示种子同 id coat：来源必须固定为真实，
            // 删除后观察流消失也不能回退演示会话。
            runBlocking { items.upsertItem(persistedItem("coat")) }
            composeRule.setContent {
                WenwenWardrobeTheme(darkTheme = false) {
                    WenwenApp(
                        itemRepository = items,
                        initialEntry = WenwenNavEntry(
                            WenwenRoute.ItemDetail, itemId = "coat",
                        ),
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("真实大衣").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("编辑信息").performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("编辑单品").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("删除").performScrollTo().performClick()
            // 弹窗确认钮是最后一个「删除」。
            composeRule.onAllNodesWithText("删除").fetchSemanticsNodes().last()
            composeRule.onAllNodesWithText("删除")[
                composeRule.onAllNodesWithText("删除").fetchSemanticsNodes().lastIndex
            ].performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("撤销删除").fetchSemanticsNodes().isNotEmpty()
            }
            // 等 Room 观察流把已删单品移出列表，再撤销。
            composeRule.waitUntil(5_000) {
                runBlocking { items.getItem("coat") } == null
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("撤销删除").performClick()
            composeRule.waitUntil(5_000) {
                runBlocking { items.getItem("coat") }?.name == "真实大衣"
            }
            // 等宿主观察流把恢复的单品显示回来再关库。只等数据库行回来就
            // 关库时，观察协程还可能查库，连接池已关会抛
            // IllegalStateException（PR #135 新增测试改变时序后稳定暴露）。
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("真实大衣").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()
        } finally {
            db.close()
        }
    }

    @Test fun hostPersistedFinalizeConfirmAndCorrectRoom() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val items = RoomItemRepository(db)
            val outfits = RoomOutfitRepository(db)
            val wears = RoomWearRecordRepository(db)
            runBlocking {
                items.upsertItem(persistedItem("real-coat"))
                items.upsertItem(
                    persistedItem("real-top", "真实针织").copy(category = Category.TOP),
                )
                outfits.upsertOutfit(
                    Outfit(
                        id = "real-1",
                        name = "真实套",
                        itemIds = listOf("real-coat", "real-top"),
                        aiReason = "真实套理由",
                    ),
                )
            }
            composeRule.setContent {
                WenwenWardrobeTheme(darkTheme = false) {
                    WenwenApp(
                        itemRepository = items,
                        outfitRepository = outfits,
                        wearRecordRepository = wears,
                        initialEntry = WenwenNavEntry(
                            WenwenRoute.Finalize, outfitId = "real-1",
                        ),
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("真实大衣").fetchSemanticsNodes().isNotEmpty()
            }
            listOf("外套 真实大衣，未核对", "上衣 真实针织，未核对").forEach { description ->
                composeRule.onNodeWithContentDescription(description)
                    .performScrollTo().performClick()
            }
            composeRule.onNodeWithText("就穿这套").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("已记入记录").fetchSemanticsNodes().isNotEmpty()
            }
            runBlocking {
                assertEquals(1, wears.observeWearRecords("real-coat").first().size)
                assertEquals(1, wears.observeWearRecords("real-top").first().size)
                assertEquals(1, items.getItem("real-coat")!!.wearCount)
            }
            composeRule.onNodeWithContentDescription("误确认纠正，撤销本次记录")
                .performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("就穿这套").fetchSemanticsNodes().isNotEmpty()
            }
            runBlocking {
                assertTrue(wears.observeWearRecords("real-coat").first().isEmpty())
                assertTrue(wears.observeWearRecords("real-top").first().isEmpty())
                assertEquals(0, items.getItem("real-coat")!!.wearCount)
            }
        } finally {
            db.close()
        }
    }

    // ------------------------------------------------------------ 证据录制
    // 设 EDIT_FINALIZE_EVIDENCE_DIR 后本地录制 361x800 亮暗，CI 不设自动跳过。
    // 流程与 hostDetailEditSaveWritesBackToDetail / hostTryOnFinalizeConfirmAndCorrect
    // 同一路径：08 详情 -> 20 编辑对应单品 -> 保存回写详情；04 -> 21 完整清单 -> 确认态。

    private fun captureEvidence(name: String, dark: Boolean, flow: () -> Unit) {
        val dir = System.getenv("EDIT_FINALIZE_EVIDENCE_DIR")
        assumeTrue("未设 EDIT_FINALIZE_EVIDENCE_DIR，跳过证据录制", !dir.isNullOrBlank())
        flow()
        composeRule.waitForIdle()
        val outDir = File(dir!!).apply { mkdirs() }
        composeRule.onRoot().captureRoboImage(
            filePath = File(
                outDir, "edit-finalize-$name-${if (dark) "dark" else "light"}.png",
            ).absolutePath,
        )
    }

    private fun launchDetail(dark: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = dark) {
                WenwenApp(
                    initialEntry = WenwenNavEntry(WenwenRoute.ItemDetail, itemId = "coat"),
                )
            }
        }
        composeRule.onNodeWithText("羊绒大衣").assertExists()
    }

    private fun launchEdit(dark: Boolean) {
        launchDetail(dark)
        composeRule.onNodeWithText("编辑信息").performScrollTo().performClick()
        composeRule.onNodeWithText("编辑单品").assertExists()
    }

    private fun launchFinalize(dark: Boolean) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = dark) {
                WenwenApp(initialEntry = WenwenNavEntry(WenwenRoute.TryOn))
            }
        }
        composeRule.onNodeWithContentDescription("就穿这套").performClick()
        composeRule.onNodeWithText("定版确认").assertExists()
    }

    @Test fun captureDetailLight() = captureEvidence("detail", false) { launchDetail(false) }
    @Test fun captureDetailDark() = captureEvidence("detail", true) { launchDetail(true) }
    @Test fun captureEditLight() = captureEvidence("edit", false) { launchEdit(false) }
    @Test fun captureEditDark() = captureEvidence("edit", true) { launchEdit(true) }

    @Test fun captureSavedLight() = captureEvidence("saved", false) {
        launchEdit(false)
        composeRule.onNodeWithContentDescription("单品名称")
            .performTextReplacement("驼色羊绒大衣")
        composeRule.onNodeWithText("完成").performClick()
        composeRule.onNodeWithText("单品详情").assertExists()
        composeRule.onNodeWithText("驼色羊绒大衣").assertExists()
    }

    @Test fun captureSavedDark() = captureEvidence("saved", true) {
        launchEdit(true)
        composeRule.onNodeWithContentDescription("单品名称")
            .performTextReplacement("驼色羊绒大衣")
        composeRule.onNodeWithText("完成").performClick()
        composeRule.onNodeWithText("单品详情").assertExists()
        composeRule.onNodeWithText("驼色羊绒大衣").assertExists()
    }

    @Test fun captureFinalizeLight() =
        captureEvidence("finalize", false) { launchFinalize(false) }
    @Test fun captureFinalizeDark() =
        captureEvidence("finalize", true) { launchFinalize(true) }

    @Test fun captureConfirmedLight() = captureEvidence("confirmed", false) {
        launchFinalize(false)
        listOf(
            "外套 羊绒大衣，未核对",
            "上衣 针织打底，未核对",
            "下装 直筒西裤，未核对",
            "鞋 乐福鞋，未核对",
            "包 小号托特包，未核对",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .performScrollTo().performClick()
        }
        composeRule.onNodeWithText("就穿这套").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已记入记录").assertExists()
    }

    @Test fun captureConfirmedDark() = captureEvidence("confirmed", true) {
        launchFinalize(true)
        listOf(
            "外套 羊绒大衣，未核对",
            "上衣 针织打底，未核对",
            "下装 直筒西裤，未核对",
            "鞋 乐福鞋，未核对",
            "包 小号托特包，未核对",
        ).forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .performScrollTo().performClick()
        }
        composeRule.onNodeWithText("就穿这套").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已记入记录").assertExists()
    }
}
