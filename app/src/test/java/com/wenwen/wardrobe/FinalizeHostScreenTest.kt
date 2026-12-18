package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import com.wenwen.wardrobe.ui.flowedit.FinalizeHostScreen
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.flowedit.FinalizeUiState
import com.wenwen.wardrobe.ui.flowedit.FinalizeWearRecorder
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 21 定版确认集成实证（Issue #87）：经导航宿主同款 FinalizeHostScreen
 * 与 FinalizeWearRecorder 接真实 Room 穿着记录仓储（内存库）。
 * 证明确认把记录写进库、误确认纠正把这批记录撤销且单品汇总回退，
 * 不是只看回调签名。演示单品只在本测试注入，生产不塞演示数据。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FinalizeHostScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private lateinit var db: WardrobeDatabase
    private lateinit var items: RoomItemRepository
    private lateinit var wears: RoomWearRecordRepository
    private var idSeq = 0
    private lateinit var recorder: FinalizeWearRecorder

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db) { 1_700_000_000_000L }
        wears = RoomWearRecordRepository(db) { 1_700_000_000_000L }
        recorder = FinalizeWearRecorder(
            wears = wears,
            todayEpochDay = { 20_000L },
            newRecordId = { "wear-${++idSeq}" },
        )
    }

    @After fun tearDown() = db.close()

    private fun seedItem(name: String, category: Category): WardrobeItem = runBlocking {
        items.upsertItem(
            WardrobeItem(name = name, category = category, photoHash = "$name.webp"),
        )
    }

    private fun slotsOf(vararg seeded: WardrobeItem) = seeded.map {
        FinalizeSlot(
            partLabel = "部位",
            itemName = it.name,
            checked = true,
            itemId = it.id,
        )
    }

    @Test fun confirmWritesRecordsAndCorrectionUndoesThemWithSummaryRollback() = runBlocking {
        val coat = seedItem("驼色大衣", Category.OUTERWEAR)
        val top = seedItem("米白针织", Category.TOP)
        val slots = slotsOf(coat, top)

        assertTrue(recorder.confirm(slots))
        assertEquals(2, recorder.writtenRecordIds.size)
        assertEquals(1, wears.observeWearRecords(coat.id).first().size)
        assertEquals(1, wears.observeWearRecords(top.id).first().size)
        assertEquals(1, items.getItem(coat.id)!!.wearCount)
        assertEquals(20_000L * 86_400_000L, items.getItem(coat.id)!!.lastWornAt)

        // 重复确认幂等：不重复记。
        assertFalse(recorder.confirm(slots))
        assertEquals(1, wears.observeWearRecords(coat.id).first().size)
        assertEquals(1, items.getItem(coat.id)!!.wearCount)

        // 误确认纠正：本次写入的记录被撤销，汇总回退。
        val writtenIds = recorder.writtenRecordIds
        assertTrue(recorder.correct())
        assertTrue(recorder.writtenRecordIds.isEmpty())
        assertTrue(wears.observeWearRecords(coat.id).first().isEmpty())
        assertTrue(wears.observeWearRecords(top.id).first().isEmpty())
        writtenIds.forEach { assertNull(db.wearRecordDao().getById(it)) }
        assertEquals(0, items.getItem(coat.id)!!.wearCount)
        assertNull(items.getItem(coat.id)!!.lastWornAt)
        assertEquals(0, items.getItem(top.id)!!.wearCount)

        // 重复纠正幂等：不重复回退、不报错。
        assertFalse(recorder.correct())
        assertEquals(0, items.getItem(coat.id)!!.wearCount)

        // 纠正后再次确认：写入新记录，旧记录仍保持已撤销。
        assertTrue(recorder.confirm(slots))
        assertEquals(1, wears.observeWearRecords(coat.id).first().size)
        assertEquals(1, items.getItem(coat.id)!!.wearCount)
        writtenIds.forEach { assertNull(db.wearRecordDao().getById(it)) }
        Unit
    }

    @Test fun confirmWithoutRealItemIdWritesNothing() = runBlocking {
        val coat = seedItem("驼色大衣", Category.OUTERWEAR)
        val slots = listOf(
            FinalizeSlot("外套", coat.name, checked = true, itemId = coat.id),
            FinalizeSlot("上衣", "未关联单品", checked = true),
        )
        assertFalse(recorder.confirm(slots))
        assertTrue(recorder.writtenRecordIds.isEmpty())
        assertTrue(wears.observeWearRecords(coat.id).first().isEmpty())
        assertEquals(0, items.getItem(coat.id)!!.wearCount)
        Unit
    }

    @Test fun partialWriteFailureRollsBackWholeBatch() = runBlocking {
        val coat = seedItem("驼色大衣", Category.OUTERWEAR)
        val slots = listOf(
            FinalizeSlot("外套", coat.name, checked = true, itemId = coat.id),
            FinalizeSlot("上衣", "已删除单品", checked = true, itemId = "missing-item"),
        )
        assertFalse(recorder.confirm(slots))
        assertTrue(recorder.writtenRecordIds.isEmpty())
        assertTrue(wears.observeWearRecords(coat.id).first().isEmpty())
        assertEquals(0, items.getItem(coat.id)!!.wearCount)
        assertNull(items.getItem(coat.id)!!.lastWornAt)
        Unit
    }

    @Test fun hostScreenClickConfirmThenCorrectHitsRealRepository() {
        val coat = seedItem("驼色大衣", Category.OUTERWEAR)
        val top = seedItem("米白针织", Category.TOP)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                FinalizeHostScreen(
                    onBack = {},
                    initialState = FinalizeUiState.Content(
                        slots = slotsOf(coat, top),
                        aiReason = "驼色大衣配米白针织，温柔利落。",
                    ),
                    recorder = recorder,
                )
            }
        }
        composeRule.onNodeWithText("就穿这套").performClick()
        // 写入走 Room IO 线程，等界面真正翻到已记入再断言库内记录。
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("已记入记录").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已记入记录").assertIsDisplayed()
        runBlocking {
            assertEquals(1, wears.observeWearRecords(coat.id).first().size)
            assertEquals(1, items.getItem(top.id)!!.wearCount)
        }
        composeRule.onNodeWithContentDescription("误确认纠正，撤销本次记录")
            .performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("就穿这套").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("就穿这套").assertIsDisplayed()
        runBlocking {
            assertTrue(wears.observeWearRecords(coat.id).first().isEmpty())
            assertTrue(wears.observeWearRecords(top.id).first().isEmpty())
            assertEquals(0, items.getItem(coat.id)!!.wearCount)
            assertNull(items.getItem(coat.id)!!.lastWornAt)
        }
    }

    @Test fun correctionKeepsPreExistingHistoryRecord() = runBlocking {
        val coat = seedItem("驼色大衣", Category.OUTERWEAR)
        wears.addWearRecord(
            WearRecord(id = "history-1", itemId = coat.id, wornDate = 19_000L),
        )
        assertEquals(1, items.getItem(coat.id)!!.wearCount)
        assertTrue(recorder.confirm(slotsOf(coat)))
        assertEquals(2, items.getItem(coat.id)!!.wearCount)
        assertTrue(recorder.correct())
        // 只撤销本次批次，历史记录与汇总保留。
        val remaining = wears.observeWearRecords(coat.id).first()
        assertEquals(listOf("history-1"), remaining.map { it.id })
        assertEquals(1, items.getItem(coat.id)!!.wearCount)
        assertEquals(19_000L * 86_400_000L, items.getItem(coat.id)!!.lastWornAt)
        Unit
    }

    /** 整批写入已落库后抛取消：模拟事务提交后协程被取消，结果未知。 */
    private class CancelAfterCommitWears : WearRecordRepository {
        val records = mutableListOf<WearRecord>()
        var cancelNextBatch = true
        override fun observeWearRecords(itemId: String): Flow<List<WearRecord>> =
            MutableStateFlow(records.filter { it.itemId == itemId })
        override suspend fun addWearRecord(record: WearRecord): WearRecord {
            records += record
            return record
        }
        override suspend fun deleteWearRecord(id: String) {
            records.removeAll { it.id == id }
        }
        override suspend fun addWearRecords(records: List<WearRecord>): List<WearRecord> {
            this.records += records
            if (cancelNextBatch) {
                cancelNextBatch = false
                throw CancellationException("cancelled after commit")
            }
            return records
        }
        override suspend fun deleteWearRecords(ids: List<String>) {
            records.removeAll { it.id in ids }
        }
    }

    @Test fun cancelledBatchRetryDoesNotDuplicate() = runBlocking {
        val fake = CancelAfterCommitWears()
        var seq = 0
        val rec = FinalizeWearRecorder(fake, todayEpochDay = { 20_000L }) { "w-${++seq}" }
        val slots = listOf(
            FinalizeSlot("外套", "大衣", checked = true, itemId = "item-a"),
            FinalizeSlot("上衣", "针织", checked = true, itemId = "item-b"),
        )
        var cancelled = false
        try {
            rec.confirm(slots)
        } catch (e: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(2, fake.records.size)
        assertEquals(2, rec.writtenRecordIds.size)
        // 重试确认：先清理未知批次再重写，最终只剩一套记录。
        assertTrue(rec.confirm(slots))
        assertEquals(2, fake.records.size)
        assertEquals(setOf("item-a", "item-b"), fake.records.map { it.itemId }.toSet())
        // 纠正后全清。
        assertTrue(rec.correct())
        assertTrue(fake.records.isEmpty())
        Unit
    }
}
