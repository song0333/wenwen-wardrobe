package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.Converters
import com.wenwen.wardrobe.data.local.Migrations
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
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

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db, clock)
        outfits = RoomOutfitRepository(db, clock)
        wears = RoomWearRecordRepository(db, clock)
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

    @Test fun databaseVersionThreeWithMigrations() {
        assertEquals(3, WardrobeDatabase.VERSION)
        assertEquals(2, Migrations.ALL.size)
    }

    @Test fun migration2To3AddsTagParamsColumnKeepingOldRows() {
        // 还原 v2 结构与旧数据，跑迁移后旧行参数留空、基本字段不动。
        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL("DROP TABLE IF EXISTS `items`")
        sqlite.execSQL(
            "CREATE TABLE `items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `color_name` TEXT, `color_hex` TEXT, " +
                "`seasons` TEXT NOT NULL, `photo_hash` TEXT NOT NULL, `cutout_hash` TEXT, " +
                "`tags` TEXT NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, " +
                "`sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        sqlite.execSQL(
            "CREATE INDEX `index_items_category` ON `items` (`category`)",
        )
        sqlite.execSQL(
            "INSERT INTO `items` VALUES ('i1', '旧衣服', 'TOP', '米白', '#E8DFD2', " +
                "'SPRING', 'a.webp', NULL, '针织', NULL, 100, 200, NULL, 'SYNCED')",
        )

        Migrations.MIGRATION_2_3.migrate(sqlite)

        val columns = mutableListOf<String>()
        sqlite.query("PRAGMA table_info(`items`)").use { cursor ->
            while (cursor.moveToNext()) columns += cursor.getString(1)
        }
        assertTrue("tag_params" in columns)
        sqlite.query(
            "SELECT `name`, `photo_hash`, `tag_params` FROM `items` WHERE `id` = 'i1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("旧衣服", cursor.getString(0))
            assertEquals("a.webp", cursor.getString(1))
            assertTrue(cursor.isNull(2))
        }
        sqlite.query(
            "SELECT name FROM sqlite_master WHERE type = 'index' " +
                "AND name = 'index_items_category'",
        ).use { cursor -> assertTrue(cursor.moveToFirst()) }
    }

    @Test fun tagParamsRoundTripThroughRoom() = runBlocking {
        val params = com.wenwen.wardrobe.domain.model.ItemTagParams(
            subcategory = com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
            pattern = com.wenwen.wardrobe.domain.model.Pattern.SOLID,
            warmth = 2,
            styleTags = listOf(com.wenwen.wardrobe.domain.model.StyleTag.GENTLE),
        )
        val saved = items.upsertItem(sampleItem().copy(tagParams = params))
        assertEquals(params, items.getItem(saved.id)!!.tagParams)
        // 旧单品无参数照常打开
        val plain = items.upsertItem(sampleItem("无参数旧衣"))
        assertNull(items.getItem(plain.id)!!.tagParams)
    }

    @Test fun migration1To2DropsDisplayColumnsAndWeekPlan() {
        // 在当前库上手工还原 v1 结构与数据，再跑迁移，断言基本数据保留。
        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL("DROP TABLE IF EXISTS `items`")
        sqlite.execSQL(
            "CREATE TABLE `items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `color_name` TEXT, `color_hex` TEXT, " +
                "`seasons` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                "`photo_hash` TEXT NOT NULL, `cutout_hash` TEXT, `tags` TEXT NOT NULL, " +
                "`wear_count` INTEGER NOT NULL, `last_worn_at` INTEGER, " +
                "`storage_location` TEXT, `note` TEXT, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, " +
                "`sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        sqlite.execSQL(
            "CREATE INDEX `index_items_status` ON `items` (`status`)",
        )
        sqlite.execSQL(
            "INSERT INTO `items` VALUES ('i1', '白色上衣', 'TOP', '白色', '#FFFFFF', " +
                "'SPRING', 'WASHING', 'a.webp', NULL, '通勤', 3, 123, '衣柜', '备注', " +
                "100, 200, NULL, 'SYNCED')",
        )
        sqlite.execSQL(
            "CREATE TABLE `week_plan` (`id` TEXT NOT NULL, `plan_date` INTEGER NOT NULL, " +
                "`outfit_id` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                "`deleted_at` INTEGER, `sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        sqlite.execSQL(
            "INSERT INTO `week_plan` VALUES ('p1', 20010, 'o1', 'PLANNED', 100, 200, NULL, 'SYNCED')",
        )
        sqlite.execSQL(
            "INSERT INTO `wear_records` VALUES ('w1', 'i1', NULL, 20000, 'PLAN_AUTO', " +
                "100, 200, NULL, 'SYNCED')",
        )

        Migrations.MIGRATION_1_2.migrate(sqlite)

        val columns = mutableListOf<String>()
        sqlite.query("PRAGMA table_info(`items`)").use { cursor ->
            while (cursor.moveToNext()) columns += cursor.getString(1)
        }
        assertTrue("status" !in columns && "wear_count" !in columns)
        assertTrue("last_worn_at" !in columns && "storage_location" !in columns)
        assertTrue("photo_hash" in columns && "name" in columns)
        sqlite.query("SELECT `name`, `photo_hash`, `note` FROM `items` WHERE `id` = 'i1'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("白色上衣", cursor.getString(0))
                assertEquals("a.webp", cursor.getString(1))
                assertEquals("备注", cursor.getString(2))
            }
        sqlite.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'week_plan'",
        ).use { cursor -> assertTrue(!cursor.moveToFirst()) }
        sqlite.query("SELECT `source` FROM `wear_records` WHERE `id` = 'w1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("MANUAL", cursor.getString(0))
        }
    }

    @Test fun convertersRoundTrip() {
        val c = Converters()
        assertEquals(Category.DRESS, c.stringToCategory(c.categoryToString(Category.DRESS)))
        assertEquals(SyncState.SYNCED, c.stringToSyncState(c.syncStateToString(SyncState.SYNCED)))
        assertEquals(WearSource.MANUAL, c.stringToWearSource(c.wearSourceToString(WearSource.MANUAL)))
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

        val second = items.upsertItem(sampleItem("黑色裤子"))
        assertTrue(saved.id != second.id)

        now += 60_000
        val updated = items.upsertItem(saved.copy(name = "米白上衣"))
        assertEquals(saved.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)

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

    @Test fun wearRecordKeptAsBackgroundSignalAndDelete() = runBlocking {
        val item = items.upsertItem(sampleItem())
        val first = wears.addWearRecord(WearRecord(itemId = item.id, wornDate = 20_000))
        wears.addWearRecord(WearRecord(itemId = item.id, wornDate = 20_005))
        // 记录只作后台信号：单品本身不带次数/上次穿展示字段
        assertEquals(2, wears.observeWearRecords(item.id).first().size)
        wears.deleteWearRecord(first.id)
        assertEquals(1, wears.observeWearRecords(item.id).first().size)
        // 全部记录观察供后台信号聚合：已删除的不进来。
        val other = items.upsertItem(sampleItem("黑色裤子"))
        wears.addWearRecord(WearRecord(itemId = other.id, wornDate = 20_006))
        assertEquals(
            setOf(item.id, other.id),
            wears.observeAllWearRecords().first().map { it.itemId }.toSet(),
        )
        assertEquals(2, wears.observeAllWearRecords().first().size)
    }

    @Test fun wearRecordForMissingItemRejected() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { wears.addWearRecord(WearRecord(itemId = "不存在", wornDate = 20_000)) }
        }
    }

}
