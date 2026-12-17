package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.Converters
import com.wenwen.wardrobe.data.local.Migrations
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.data.repository.RoomWeekPlanRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomRepositoryTest {
    private lateinit var db: WardrobeDatabase
    private var now = 1_700_000_000_000L
    private val clock = { now }
    private lateinit var items: RoomItemRepository
    private lateinit var outfits: RoomOutfitRepository
    private lateinit var wears: RoomWearRecordRepository
    private lateinit var plans: RoomWeekPlanRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db, clock)
        outfits = RoomOutfitRepository(db, clock)
        wears = RoomWearRecordRepository(db, clock)
        plans = RoomWeekPlanRepository(db, clock)
    }

    @After fun tearDown() = db.close()

    private fun sampleItem(name: String = "白色上衣") = WardrobeItem(
        name = name,
        category = Category.TOP,
        colorName = "白色",
        colorHex = "#FFFFFF",
        seasons = listOf(Season.SPRING, Season.AUTUMN),
        photoHash = "a3f9c1-main.webp",
        tags = listOf("通勤", "百搭"),
    )

    @Test fun databaseVersionOneAndMigrationSkeleton() {
        assertEquals(1, WardrobeDatabase.VERSION)
        assertTrue(Migrations.ALL.isEmpty())
    }

    @Test fun convertersRoundTrip() {
        val c = Converters()
        assertEquals(Category.DRESS, c.stringToCategory(c.categoryToString(Category.DRESS)))
        assertEquals(ItemStatus.WASHING, c.stringToStatus(c.statusToString(ItemStatus.WASHING)))
        assertEquals(SyncState.SYNCED, c.stringToSyncState(c.syncStateToString(SyncState.SYNCED)))
        assertEquals(WearSource.PLAN_AUTO, c.stringToWearSource(c.wearSourceToString(WearSource.PLAN_AUTO)))
        assertEquals(PlanStatus.WORN, c.stringToPlanStatus(c.planStatusToString(PlanStatus.WORN)))
        assertEquals(
            listOf(Season.SPRING, Season.ALL_SEASON),
            c.stringToSeasons(c.seasonsToString(listOf(Season.SPRING, Season.ALL_SEASON))),
        )
        assertEquals(emptyList<Season>(), c.stringToSeasons(c.seasonsToString(emptyList())))
        assertEquals(listOf("通勤", "百搭"), c.stringToStringList(c.stringListToString(listOf("通勤", "百搭"))))
        assertEquals(emptyList<String>(), c.stringToStringList(c.stringListToString(emptyList())))
    }

    @Test fun itemCrudRandomIdAndTimestamps() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        assertTrue(saved.id.isNotBlank())
        assertEquals(now, saved.createdAt)
        assertEquals(now, saved.updatedAt)
        assertEquals(SyncState.SYNCED, saved.syncState)
        assertEquals(0, saved.wearCount)

        val second = items.upsertItem(sampleItem("黑色裤子"))
        assertTrue(saved.id != second.id)

        now += 60_000
        val updated = items.upsertItem(saved.copy(name = "米白上衣", wearCount = 99))
        assertEquals(saved.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)
        assertEquals(0, updated.wearCount)

        val fetched = items.getItem(saved.id)
        assertNotNull(fetched)
        assertEquals("米白上衣", fetched!!.name)
        assertEquals(listOf(Season.SPRING, Season.AUTUMN), fetched.seasons)
        assertEquals(listOf("通勤", "百搭"), fetched.tags)
        assertEquals(2, items.observeItems().first().size)
    }

    @Test fun itemSoftDeleteFilteredAndNotUpdatable() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        items.deleteItem(saved.id)
        assertNull(items.getItem(saved.id))
        assertTrue(items.observeItems().first().isEmpty())
        // 行还在库里，删除标记供同步传播
        val deleted = db.itemDao().getByIdIncludingDeleted(saved.id)
        assertNotNull(deleted!!.deletedAt)
        assertThrows(IllegalStateException::class.java) {
            runBlocking { items.upsertItem(saved.copy(name = "复活")) }
        }
        Unit
    }

    @Test fun repositoryRejectsMoreThanThreeTags() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                items.upsertItem(sampleItem().copy(tags = listOf("一", "二", "三", "四")))
            }
        }
    }

    @Test fun outfitCrudAndSoftDelete() = runBlocking {
        val item = items.upsertItem(sampleItem())
        val saved = outfits.upsertOutfit(
            Outfit(
                name = "通勤一套",
                itemIds = listOf(item.id),
                lockedItemIds = listOf(item.id),
                aiReason = "白色百搭不出错",
            ),
        )
        assertTrue(saved.id.isNotBlank())
        assertEquals(now, saved.createdAt)
        assertEquals(listOf(item.id), outfits.getOutfit(saved.id)!!.itemIds)
        assertEquals(1, outfits.observeOutfits().first().size)

        now += 1_000
        val updated = outfits.upsertOutfit(saved.copy(name = "周一通勤"))
        assertEquals(saved.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)

        outfits.deleteOutfit(saved.id)
        assertNull(outfits.getOutfit(saved.id))
        assertTrue(outfits.observeOutfits().first().isEmpty())
        assertNotNull(db.outfitDao().getByIdIncludingDeleted(saved.id)!!.deletedAt)
    }

    @Test fun wearRecordUpdatesItemSummaryAndDeleteRollsBack() = runBlocking {
        val item = items.upsertItem(sampleItem())
        val first = wears.addWearRecord(WearRecord(itemId = item.id, wornDate = 20_000))
        wears.addWearRecord(
            WearRecord(itemId = item.id, wornDate = 20_005, source = WearSource.PLAN_AUTO),
        )
        var fetched = items.getItem(item.id)!!
        assertEquals(2, fetched.wearCount)
        assertEquals(20_005L * 86_400_000L, fetched.lastWornAt)
        assertEquals(2, wears.observeWearRecords(item.id).first().size)

        wears.deleteWearRecord(first.id)
        fetched = items.getItem(item.id)!!
        assertEquals(1, fetched.wearCount)
        assertEquals(1, wears.observeWearRecords(item.id).first().size)
    }

    @Test fun wearRecordForMissingItemRejected() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { wears.addWearRecord(WearRecord(itemId = "不存在", wornDate = 20_000)) }
        }
    }

    @Test fun weekPlanCrudUniquePerDayAndSoftDelete() = runBlocking {
        val outfit = outfits.upsertOutfit(Outfit(name = "一套", itemIds = listOf("x")))
        val saved = plans.upsertPlanEntry(WeekPlanEntry(planDate = 20_010, outfitId = outfit.id))
        assertTrue(saved.id.isNotBlank())
        assertEquals(saved.id, plans.getPlanForDate(20_010)!!.id)
        assertEquals(1, plans.observeWeekPlan(20_010, 20_016).first().size)
        assertTrue(plans.observeWeekPlan(20_020, 20_026).first().isEmpty())

        // 同一天再排一条未删除计划被拦
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                plans.upsertPlanEntry(WeekPlanEntry(planDate = 20_010, outfitId = outfit.id))
            }
        }
        // 更新同一条可以改状态
        now += 1_000
        val worn = plans.upsertPlanEntry(saved.copy(status = PlanStatus.WORN))
        assertEquals(PlanStatus.WORN, worn.status)
        assertEquals(saved.createdAt, worn.createdAt)
        assertEquals(now, worn.updatedAt)

        // 删除后同一天可以重新排
        plans.deletePlanEntry(saved.id)
        assertNull(plans.getPlanForDate(20_010))
        val replanned = plans.upsertPlanEntry(WeekPlanEntry(planDate = 20_010, outfitId = outfit.id))
        assertTrue(replanned.id != saved.id)
        assertEquals(1, plans.observeWeekPlan(20_010, 20_016).first().size)
    }
}
