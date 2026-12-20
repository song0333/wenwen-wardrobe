package com.wenwen.wardrobe

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 线 C 真入库：汇总全进待确认队列，17 页确认才真写 Room，队列落盘可恢复。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntakeRoomTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var db: WardrobeDatabase
    private lateinit var service: IntakeService
    private lateinit var store: FileIntakeQueueStore

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        store = FileIntakeQueueStore(File(temp.root, "intake"))
        service = IntakeService(RoomItemRepository(db), store)
    }

    @After fun tearDown() = db.close()

    private fun pending(id: String, hash: String) = PendingItem(
        id = id,
        name = "米白针织开衫",
        aiLine = "演示识别：米白针织开衫，春秋可穿",
        confidencePercent = 82,
        categoryLabel = "上衣 · 针织衫",
        category = Category.TOP,
        seasons = setOf(Season.SPRING, Season.AUTUMN),
        photoHash = hash,
        isDemoRecognition = true,
        tags = listOf("针织"),
    )

    @Test fun commitQueuesAllAndConfirmWritesRealRoomRows() = runBlocking {
        val high = pending("pending-high", "a".repeat(64))
        val low = pending("pending-low", "b".repeat(64))
        val result = service.commitSummary(
            listOf(
                CapturedShot(
                    "s1", "第1件", ShotStatus.READY, 0.96f,
                    photoHash = high.photoHash, recognition = high,
                ),
                CapturedShot(
                    "s2", "第2件", ShotStatus.READY, 0.82f,
                    photoHash = low.photoHash, recognition = low,
                ),
            ),
        )
        // 高置信也不直入库（Issue #300）：两件都在队列，Room 还没有行。
        assertEquals(2, result.pending.size)
        val repo = RoomItemRepository(db)
        assertTrue(repo.observeItems().first().isEmpty())
        assertEquals(listOf(high, low), store.loadPending())

        // 总览确认后才写 Room，两件都确认成两行。
        val savedHigh = service.confirmPending(store.loadPending().first())
        val saved = service.confirmPending(store.loadPending().single())
        val afterConfirm = repo.observeItems().first()
        assertEquals(2, afterConfirm.size)
        assertTrue(
            afterConfirm.any {
                it.id == savedHigh.id && it.photoHash == "a".repeat(64)
            },
        )
        assertTrue(afterConfirm.any { it.id == saved.id && it.photoHash == "b".repeat(64) })
        assertTrue(store.loadPending().isEmpty())
    }
}
