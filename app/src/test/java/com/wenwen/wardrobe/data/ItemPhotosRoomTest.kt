package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.Migrations
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomItemPhotoRepository
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.data.local.Converters
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 一件多图封面段1数据层（Issue #269）：迁移回填与封面不变量。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ItemPhotosRoomTest {
    private lateinit var db: WardrobeDatabase
    private var now = 1_700_000_000_000L
    private val clock = { now }
    private lateinit var items: RoomItemRepository
    private lateinit var photos: RoomItemPhotoRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db, clock)
        photos = RoomItemPhotoRepository(db, clock)
    }

    @After fun tearDown() = db.close()

    private fun sampleItem(hash: String = "cover.webp") = WardrobeItem(
        name = "黑色直筒裤", category = Category.BOTTOM,
        seasons = listOf(Season.AUTUMN), photoHash = hash,
    )

    @Test fun migration4To5BackfillsCoverRowsZeroLoss() {
        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL("DROP TABLE IF EXISTS `item_photos`")
        sqlite.execSQL("DELETE FROM `items`")
        // v4 items 结构造三件：正常、已删除、另一件。
        sqlite.execSQL(
            "INSERT INTO `items` (`id`,`name`,`category`,`color_name`,`color_hex`,`seasons`," +
                "`photo_hash`,`cutout_hash`,`tags`,`note`,`tag_params`,`created_at`,`updated_at`," +
                "`deleted_at`,`sync_state`) VALUES " +
                "('i1','裤','BOTTOM',NULL,NULL,'AUTUMN','a.webp',NULL,'',NULL,NULL,100,200,NULL,'SYNCED')," +
                "('i2','鞋','SHOES',NULL,NULL,'SPRING','b.webp',NULL,'',NULL,NULL,100,200,300,'SYNCED')," +
                "('i3','衣','TOP',NULL,NULL,'SUMMER','c.webp',NULL,'',NULL,NULL,100,200,NULL,'SYNCED')",
        )
        Migrations.MIGRATION_4_5.migrate(sqlite)
        sqlite.query(
            "SELECT `item_id`,`photo_hash`,`is_cover`,`deleted_at` FROM `item_photos` ORDER BY `item_id`",
        ).use { c ->
            assertEquals(3, c.count)
            assertTrue(c.moveToFirst()); assertEquals("a.webp", c.getString(1)); assertEquals(1, c.getInt(2))
            assertTrue(c.moveToNext()); assertEquals(300L, c.getLong(3))
            assertTrue(c.moveToNext()); assertEquals("c.webp", c.getString(1))
        }
        // 部分唯一索引：同件第二张封面被数据库拦。
        assertThrows(Exception::class.java) {
            sqlite.execSQL(
                "INSERT INTO `item_photos` VALUES ('x','i1','z.webp',2000,1,NULL,'UNKNOWN',1,1,NULL,'SYNCED')",
            )
        }
    }

    @Test fun upsertNewItemCreatesCoverRowAndCacheMatches() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        val rows = photos.getPhotos(saved.id)
        assertEquals(1, rows.size)
        assertTrue(rows.single().isCover)
        assertEquals("cover.webp", rows.single().photoHash)
        assertEquals("cover.webp", items.getItem(saved.id)?.photoHash)
    }

    @Test fun addSetCoverRemovePromotesAndLastBlocked() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        val added = photos.addPhotos(
            saved.id,
            listOf(
                ItemPhoto(itemId = saved.id, photoHash = "side.webp", caption = "侧面"),
                ItemPhoto(itemId = saved.id, photoHash = "back.webp", caption = "背面"),
            ),
        )
        assertEquals(3, added.size)
        assertEquals("cover.webp", added.first { it.isCover }.photoHash)

        val side = added.first { it.photoHash == "side.webp" }
        val afterSet = photos.setCover(side.id)
        assertEquals("side.webp", afterSet.first { it.isCover }.photoHash)
        assertEquals("side.webp", items.getItem(saved.id)?.photoHash)

        val afterRemove = photos.removePhoto(side.id)
        assertEquals(2, afterRemove.size)
        assertEquals("cover.webp", afterRemove.first { it.isCover }.photoHash)
        assertEquals("cover.webp", items.getItem(saved.id)?.photoHash)

        val cover = afterRemove.first { it.isCover }
        photos.removePhoto(cover.id)
        val last = photos.getPhotos(saved.id).single()
        assertThrows(IllegalStateException::class.java) {
            runBlocking { photos.removePhoto(last.id) }
        }
        assertEquals(1, photos.getPhotos(saved.id).size)
    }

    @Test fun duplicateHashRejectedAndReorderWorks() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                photos.addPhotos(saved.id, listOf(ItemPhoto(itemId = saved.id, photoHash = "cover.webp")))
            }
        }
        val added = photos.addPhotos(
            saved.id, listOf(ItemPhoto(itemId = saved.id, photoHash = "side.webp")),
        )
        val reordered = photos.reorderPhotos(saved.id, added.map { it.id }.reversed())
        assertEquals("side.webp", reordered.first().photoHash)
        assertEquals("cover.webp", reordered.first { it.isCover }.photoHash)
    }

    @Test fun replaceCoverPhotoSyncsCacheAndExistingAngleBecomesCover() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        photos.addPhotos(saved.id, listOf(ItemPhoto(itemId = saved.id, photoHash = "side.webp")))
        val replaced = photos.replaceCoverPhoto(saved.id, "new.webp")
        assertEquals("new.webp", replaced.first { it.isCover }.photoHash)
        assertEquals("new.webp", items.getItem(saved.id)?.photoHash)
        val switched = photos.replaceCoverPhoto(saved.id, "side.webp")
        assertEquals(2, switched.size)
        assertEquals("side.webp", switched.first { it.isCover }.photoHash)
    }

    @Test fun softDeleteAndRestorePhotosAsGroup() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        photos.addPhotos(saved.id, listOf(ItemPhoto(itemId = saved.id, photoHash = "side.webp")))
        items.deleteItem(saved.id)
        // 照片行不打删除标记，随单品进出回收站，恢复不误伤单独删图。
        assertEquals(2, photos.getPhotos(saved.id).size)
        items.restoreItem(saved.id)
        val rows = photos.getPhotos(saved.id)
        assertEquals(2, rows.size)
        assertEquals("cover.webp", rows.first { it.isCover }.photoHash)
    }

    @Test fun upsertWithPhotosReplacesSetWithOneCover() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        val updated = items.upsertItem(
            saved.copy(
                photoHash = "front.webp",
                photos = listOf(
                    ItemPhoto(itemId = saved.id, photoHash = "front.webp", isCover = true),
                    ItemPhoto(itemId = saved.id, photoHash = "sole.webp", caption = "鞋底"),
                ),
            ),
        )
        val rows = photos.getPhotos(updated.id)
        assertEquals(listOf("front.webp", "sole.webp"), rows.map { it.photoHash })
        assertEquals("front.webp", items.getItem(saved.id)?.photoHash)
    }

    @Test fun validationBranchesRejected() = runBlocking {
        val saved = items.upsertItem(sampleItem())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { photos.addPhotos(saved.id, emptyList()) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                photos.addPhotos(
                    saved.id,
                    listOf(ItemPhoto(itemId = saved.id, photoHash = "x.webp", caption = "长".repeat(31))),
                )
            }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                photos.addPhotos("missing", listOf(ItemPhoto(itemId = "missing", photoHash = "x.webp")))
            }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { photos.setCover("missing-photo") }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { photos.removePhoto("missing-photo") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { photos.reorderPhotos(saved.id, listOf("nope")) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { photos.replaceCoverPhoto(saved.id, " ") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                items.upsertItem(
                    saved.copy(
                        photos = listOf(
                            ItemPhoto(itemId = saved.id, photoHash = "a.webp"),
                            ItemPhoto(itemId = saved.id, photoHash = "b.webp"),
                        ),
                    ),
                )
            }
        }
        assertEquals(PhotoKind.UNKNOWN, Converters().stringToPhotoKind("bogus"))
        assertEquals(PhotoKind.FLAT, Converters().stringToPhotoKind("FLAT"))
        assertEquals("FLAT", Converters().photoKindToString(PhotoKind.FLAT))
        // 换照片走 upsert 旧路径：封面行同步新哈希。
        items.upsertItem(saved.copy(photoHash = "swapped.webp"))
        assertEquals("swapped.webp", photos.getPhotos(saved.id).first { it.isCover }.photoHash)
    }

    @Test fun moreInvariantBranches(): Unit = runBlocking {
        val saved = items.upsertItem(sampleItem())
        // upsert 带 photos 且封面哈希与 photoHash 不一致：缓存同步封面。
        items.upsertItem(
            saved.copy(
                photoHash = "stale.webp",
                photos = listOf(
                    ItemPhoto(itemId = saved.id, photoHash = "front.webp", isCover = true),
                ),
            ),
        )
        assertEquals("front.webp", items.getItem(saved.id)?.photoHash)
        // 重复哈希整组拒绝。
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                items.upsertItem(
                    saved.copy(
                        photos = listOf(
                            ItemPhoto(itemId = saved.id, photoHash = "a.webp", isCover = true),
                            ItemPhoto(itemId = saved.id, photoHash = "a.webp"),
                        ),
                    ),
                )
            }
        }
        // 跨单品挪用照片 ID 拒绝。
        val other = items.upsertItem(sampleItem("other.webp"))
        val foreign = photos.getPhotos(other.id).single()
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                items.upsertItem(
                    saved.copy(
                        photos = listOf(foreign.copy(itemId = saved.id, isCover = true)),
                    ),
                )
            }
        }
        // 重复删除与恢复未删除件不报错、照片组不变。推进时钟避开同毫秒碰撞。
        now += 1000
        items.restoreItem(saved.id)
        items.deleteItem(saved.id)
        items.deleteItem(saved.id)
        assertEquals(1, photos.getPhotos(saved.id).size)
        items.restoreItem(saved.id)
        assertEquals(1, photos.getPhotos(saved.id).size)
        // 空哈希加图拒绝。
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                photos.addPhotos(saved.id, listOf(ItemPhoto(itemId = saved.id, photoHash = "")))
            }
        }
    }

    @Test fun roomOpensAfterMigration4To5WithGuards() {
        // 真 v4 文件库经 Room 迁移开库，验证额外部分索引不被 Room 拒绝。
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = java.io.File(context.cacheDir, "mig45-${System.nanoTime()}.db")
        val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null)
        // v4 三表最小结构（列与 schema 4.json 一致）加一行单品。
        sqlite.execSQL(
            "CREATE TABLE `items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`color_name` TEXT, `color_hex` TEXT, `seasons` TEXT NOT NULL, `photo_hash` TEXT NOT NULL, " +
                "`cutout_hash` TEXT, `tags` TEXT NOT NULL, `note` TEXT, `tag_params` TEXT, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, " +
                "`sync_state` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        sqlite.execSQL("CREATE INDEX `index_items_category` ON `items` (`category`)")
        sqlite.execSQL("CREATE INDEX `index_items_deleted_at` ON `items` (`deleted_at`)")
        sqlite.execSQL(
            "CREATE TABLE `outfits` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `item_ids` TEXT NOT NULL, " +
                "`locked_item_ids` TEXT NOT NULL, `ai_reason` TEXT, `try_on_photo_hash` TEXT, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, " +
                "`sync_state` TEXT NOT NULL, `is_favorite` INTEGER NOT NULL DEFAULT 0, " +
                "`is_liked` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
        )
        sqlite.execSQL("CREATE INDEX `index_outfits_deleted_at` ON `outfits` (`deleted_at`)")
        sqlite.execSQL(
            "CREATE TABLE `wear_records` (`id` TEXT NOT NULL, `item_id` TEXT NOT NULL, `outfit_id` TEXT, " +
                "`worn_date` INTEGER NOT NULL, `source` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, `sync_state` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        listOf("item_id", "outfit_id", "worn_date", "deleted_at").forEach { col ->
            sqlite.execSQL("CREATE INDEX `index_wear_records_$col` ON `wear_records` (`$col`)")
        }
        sqlite.execSQL(
            "INSERT INTO `items` VALUES ('i1','裤','BOTTOM',NULL,NULL,'AUTUMN','a.webp',NULL,'',NULL,NULL,100,200,NULL,'SYNCED')",
        )
        sqlite.version = 4
        sqlite.close()

        val migrated = Room.databaseBuilder(context, WardrobeDatabase::class.java, file.absolutePath)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        try {
            val rows = runBlocking { migrated.itemPhotoDao().getForItem("i1") }
            assertEquals(1, rows.size)
            assertTrue(rows.single().isCover)
            assertEquals("a.webp", rows.single().photoHash)
        } finally {
            migrated.close()
            file.delete()
        }
    }
    @Test fun photoCountsAndUpdateCaption(): Unit = runBlocking {
        val item = items.upsertItem(sampleItem())
        photos.addPhotos(
            item.id,
            listOf(
                ItemPhoto(itemId = item.id, photoHash = "side.webp"),
                ItemPhoto(itemId = item.id, photoHash = "detail.webp"),
            ),
        )
        val counts = photos.observePhotoCounts().first()
        assertEquals(3, counts[item.id])
        val side = photos.getPhotos(item.id).first { it.photoHash == "side.webp" }
        val updated = photos.updateCaption(side.id, "  侧面  ", PhotoKind.FLAT)
        val row = updated.first { it.id == side.id }
        assertEquals("侧面", row.caption)
        assertEquals(PhotoKind.FLAT, row.kind)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                photos.updateCaption(side.id, "字".repeat(31), PhotoKind.FLAT)
            }
        }
        val cleared = photos.updateCaption(side.id, " ", PhotoKind.UNKNOWN)
        assertEquals(null, cleared.first { it.id == side.id }.caption)
    }

    @Test fun wholeGroupUpsertReplacesAndEmptyPreservesGroup(): Unit =
        runBlocking {
            // 编辑整组回写路径（Issue #270）：带组 upsert 替换整组并
            // 同步封面缓存；不带组（改名等）保留库里原组不被旧快照覆盖。
            val item = items.upsertItem(sampleItem())
            photos.addPhotos(
                item.id,
                listOf(ItemPhoto(itemId = item.id, photoHash = "side.webp")),
            )
            val group = photos.getPhotos(item.id)
            val swapped = group.map {
                it.copy(isCover = it.photoHash == "side.webp")
            }
            val saved = items.upsertItem(
                item.copy(photoHash = "side.webp", photos = swapped),
            )
            assertEquals("side.webp", saved.photoHash)
            assertEquals(
                "side.webp",
                photos.getPhotos(item.id).first { it.isCover }.photoHash,
            )
            val renamed = items.upsertItem(
                saved.copy(name = "改名裤", photos = emptyList()),
            )
            assertEquals("改名裤", renamed.name)
            assertEquals(2, photos.getPhotos(item.id).size)
            assertEquals(
                "side.webp",
                photos.getPhotos(item.id).first { it.isCover }.photoHash,
            )
        }

    @Test fun restorePhotoUndoDeleteKeepsOrderAndCover() = runBlocking {
        // 信任批 P0-7：撤销删照片恢复原行、原顺序；删封面撤销后
        // 封面身份与单品封面缓存一并回来。
        val saved = items.upsertItem(sampleItem())
        val added = photos.addPhotos(
            saved.id,
            listOf(
                ItemPhoto(itemId = saved.id, photoHash = "side.webp", caption = "侧面"),
                ItemPhoto(itemId = saved.id, photoHash = "back.webp", caption = "背面"),
            ),
        )
        val side = added.first { it.photoHash == "side.webp" }
        photos.removePhoto(side.id)
        assertEquals(
            listOf("cover.webp", "back.webp"),
            photos.getPhotos(saved.id).map { it.photoHash },
        )
        val restoredSide = photos.restorePhoto(side, promotedCoverId = null)
        assertEquals(
            listOf("cover.webp", "side.webp", "back.webp"),
            restoredSide.photos.map { it.photoHash },
        )
        assertEquals("侧面", restoredSide.photos[1].caption)
        assertEquals(false, restoredSide.coverRestored)

        val cover = restoredSide.photos.first { it.isCover }
        val remaining = photos.removePhoto(cover.id)
        val promoted = remaining.first { it.isCover }
        assertEquals("side.webp", promoted.photoHash)
        val restoredCover = photos.restorePhoto(cover, promoted.id)
        assertEquals(true, restoredCover.coverRestored)
        assertEquals(
            "cover.webp",
            restoredCover.photos.first { it.isCover }.photoHash,
        )
        assertEquals("cover.webp", items.getItem(saved.id)?.photoHash)
        // 重复撤销幂等，不重复清封面。
        val again = photos.restorePhoto(cover, promoted.id)
        assertEquals(3, again.photos.size)
        assertEquals(
            "cover.webp", again.photos.first { it.isCover }.photoHash,
        )
    }

    @Test fun restorePhotoKeepsUserChosenCoverAfterDelete() = runBlocking {
        // 删封面后用户自己改选了封面，撤销只恢复照片，不抢封面。
        val saved = items.upsertItem(sampleItem())
        val added = photos.addPhotos(
            saved.id,
            listOf(
                ItemPhoto(itemId = saved.id, photoHash = "side.webp"),
                ItemPhoto(itemId = saved.id, photoHash = "back.webp"),
            ),
        )
        val cover = added.first { it.isCover }
        val remaining = photos.removePhoto(cover.id)
        val promoted = remaining.first { it.isCover }
        val back = remaining.first { it.photoHash == "back.webp" }
        photos.setCover(back.id)
        val restored = photos.restorePhoto(cover, promoted.id)
        assertEquals(false, restored.coverRestored)
        assertEquals(3, restored.photos.size)
        assertEquals(
            "back.webp", restored.photos.first { it.isCover }.photoHash,
        )
        assertEquals("back.webp", items.getItem(saved.id)?.photoHash)
    }
}
