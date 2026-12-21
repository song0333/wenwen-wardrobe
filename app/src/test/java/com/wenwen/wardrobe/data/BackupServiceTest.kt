package com.wenwen.wardrobe.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupConflictChoice
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupService
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 备份服务真执行：导出恢复往返、损坏拒绝不动数据、合并取新、
 * 覆盖加撤销、清空、回收站、快照清理不碰 undo。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupServiceTest {
    private lateinit var context: Context
    private lateinit var db: WardrobeDatabase
    private lateinit var service: BackupService
    private var now = 1_700_000_000_000L
    private val hash = "c".repeat(64)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Robolectric 文件目录跨用例可能残留，先清干净。
        listOf("photos", "backup-snapshots", "backup-undo", "backup-staging")
            .forEach { File(context.filesDir, it).deleteRecursively() }
        listOf("settings-ui", "body-info", "liked-items", "backup-meta")
            .forEach {
                context.getSharedPreferences(it, Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }
        // 唯一文件名库：Robolectric 下多个内存库同名会撞连接池关闭竞态，
        // 隔离后不影响其他 Room 测试类。
        db = Room.databaseBuilder(
            context,
            WardrobeDatabase::class.java,
            "backup-service-test-${System.nanoTime()}.db",
        ).allowMainThreadQueries().build()
        service = BackupService(context, db, "test.15") { now }
        val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
        listOf("main", "list", "thumb").forEach { tier ->
            File(photoDir, "$hash-$tier.webp").writeBytes(byteArrayOf(5, 6, 7))
        }
    }

    @After
    fun tearDown() = db.close()

    private fun item(
        id: String,
        name: String = "单品$id",
        updatedAt: Long = now,
        deletedAt: Long? = null,
    ) = WardrobeItem(
        id = id,
        name = name,
        category = Category.TOP,
        photoHash = hash,
        createdAt = now - 1000,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    private suspend fun seed(vararg items: WardrobeItem) {
        items.forEach { db.itemDao().upsert(it.toEntity()) }
    }

    private suspend fun exportBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        service.exportTo(out)
        return out.toByteArray()
    }

    @Test
    fun exportThenMergeRestoreBringsBackDeletedItemState() = runBlocking {
        seed(item("1", name = "开衫"), item("2", name = "裤子"))
        val backup = exportBytes()
        // 本机删掉 2、改名 1（更新时间更新）
        now += 10_000
        seed(
            item("1", name = "开衫改名", updatedAt = now),
            item("2", name = "裤子", updatedAt = now, deletedAt = now),
        )
        val preview = service.prepareRestore(ByteArrayInputStream(backup))
        assertEquals(2, preview.conflicts.size)
        val result = service.applyMerge(emptyMap())
        // 合并取新：本机新版保留，删过的不复活
        val data = service.loadData()
        assertEquals("开衫改名", data.items.first { it.id == "1" }.name)
        assertNotNull(data.items.first { it.id == "2" }.deletedAt)
        assertEquals(1, result.aliveItemCount)
        assertTrue(service.undoAvailable())
    }

    @Test
    fun corruptPackageRejectedAndDataUntouched() = runBlocking {
        seed(item("1", name = "开衫"))
        val backup = exportBytes()
        val corrupted = backup.copyOf().also { bytes ->
            // 每 64 字节翻转一处，必伤条目内容或校验，解压或校验必失败；
            // 只翻中段 16 字节会随包大小变化落进填充区（Issue #342 实测）。
            for (i in bytes.indices step 64) {
                bytes[i] = (bytes[i] + 1).toByte()
            }
        }
        assertThrows(BackupException::class.java) {
            runBlocking { service.prepareRestore(ByteArrayInputStream(corrupted)) }
        }
        val data = service.loadData()
        assertEquals(1, data.items.size)
        assertEquals("开衫", data.items.single().name)
        assertFalse(service.hasPendingPreview())
    }

    @Test
    fun overwriteRestoreAndUndo() = runBlocking {
        seed(item("1", name = "旧开衫"))
        val backup = exportBytes()
        now += 10_000
        seed(item("2", name = "新买的裙子", updatedAt = now))
        service.prepareRestore(ByteArrayInputStream(backup))
        val overwritten = service.applyOverwrite()
        assertEquals(1, overwritten.aliveItemCount)
        assertEquals(
            listOf("1"),
            service.loadData().items.map { it.id },
        )
        val undone = service.undoRestore()
        assertEquals(2, undone.aliveItemCount)
        assertEquals(
            setOf("1", "2"),
            service.loadData().items.map { it.id }.toSet(),
        )
        assertFalse(service.undoAvailable())
    }

    @Test
    fun userChoiceUsesBackupVersion() = runBlocking {
        seed(item("1", name = "备份版", updatedAt = now))
        val backup = exportBytes()
        now += 10_000
        seed(item("1", name = "本机版", updatedAt = now))
        service.prepareRestore(ByteArrayInputStream(backup))
        service.applyMerge(mapOf("item:1" to BackupConflictChoice.USE_BACKUP))
        assertEquals("备份版", service.loadData().items.single().name)
    }

    @Test
    fun clearAllRemovesDataAndPhotos() = runBlocking {
        seed(item("1"), item("2", deletedAt = now))
        service.ensureDailySnapshot()
        // 旧版身高体重偏好与收藏/喜欢移除记录，清空后都不许留存。
        context.getSharedPreferences("body-info", Context.MODE_PRIVATE)
            .edit().putInt("height-cm", 165).putInt("weight-kg", 52).commit()
        context.getSharedPreferences("outfit-lists", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("removed-favorite-ids", setOf("outfit-a"))
            .putStringSet("removed-like-ids", setOf("outfit-b"))
            .commit()
        // 今日左右滑喜好偏好，清空后不许留存（Issue #137）。
        context.getSharedPreferences("today-preference", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("liked-outfit-keys", setOf("a,b,c"))
            .putStringSet("item-scores", setOf("a:1"))
            .commit()
        val message = service.clearAllData()
        assertNull(message)
        assertEquals(WardrobeData(), service.loadData())
        assertFalse(File(context.filesDir, "photos/$hash-main.webp").exists())
        assertEquals(0L, service.storageBytes().dailySnapshotBytes)
        assertTrue(
            context.getSharedPreferences("body-info", Context.MODE_PRIVATE)
                .all.isEmpty(),
        )
        assertTrue(
            context.getSharedPreferences("outfit-lists", Context.MODE_PRIVATE)
                .all.isEmpty(),
        )
        assertTrue(
            context.getSharedPreferences("today-preference", Context.MODE_PRIVATE)
                .all.isEmpty(),
        )
    }

    @Test
    fun clearLegacyBodyInfoPrefsOnlyClearsBodyInfo() {
        context.getSharedPreferences("body-info", Context.MODE_PRIVATE)
            .edit().putInt("height-cm", 165).commit()
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putBoolean("reminder", false).commit()
        BackupService.clearLegacyBodyInfoPrefs(context)
        assertTrue(
            context.getSharedPreferences("body-info", Context.MODE_PRIVATE)
                .all.isEmpty(),
        )
        assertFalse(
            context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
                .getBoolean("reminder", true),
        )
    }

    @Test
    fun recycleRestoreAndPurge() = runBlocking {
        seed(item("1"), item("2", deletedAt = now))
        assertEquals(listOf("2"), service.deletedItems().map { it.id })
        service.restoreDeletedItem("2")
        assertTrue(service.deletedItems().isEmpty())
        seed(item("2", updatedAt = now, deletedAt = now))
        service.purgeDeletedItem("2")
        assertEquals(listOf("1"), service.loadData().items.map { it.id })
        // 照片仍被单品 1 引用，不许删
        assertTrue(File(context.filesDir, "photos/$hash-main.webp").exists())
    }

    @Test
    fun expiredPhotoTombstonePurgedWithReferenceCount() = runBlocking {
        // 段4（Issue #272）：删图墓碑超三十天删行删文件；
        // 共用哈希与待确认保护哈希不删文件，未超期墓碑不动。
        seed(item("1"), item("2"))
        val photoDir = File(context.filesDir, "photos")
        val old = now - 31L * 24 * 60 * 60 * 1000
        val goneHash = "e".repeat(64)
        val sharedHash = "f".repeat(64)
        val pendingHash = "1".repeat(64)
        listOf(goneHash, sharedHash, pendingHash).forEach { h ->
            listOf("main", "list", "thumb").forEach { tier ->
                File(photoDir, "$h-$tier.webp").writeBytes(byteArrayOf(9))
            }
        }
        suspend fun photoRow(
            id: String, itemId: String, h: String, deletedAt: Long?,
            cover: Boolean = false,
        ) = db.itemPhotoDao().upsert(
            ItemPhoto(
                id = id, itemId = itemId, photoHash = h, sortOrder = 1000,
                isCover = cover, createdAt = old, updatedAt = old,
                deletedAt = deletedAt,
            ).toEntity(),
        )
        photoRow("cover-1", "1", hash, null, cover = true)
        photoRow("gone", "1", goneHash, old)
        photoRow("shared-dead", "1", sharedHash, old)
        photoRow("shared-alive", "2", sharedHash, null)
        photoRow("pending-dead", "1", pendingHash, old)
        photoRow("fresh-dead", "1", "2".repeat(64), now)
        val guarded = BackupService(
            context, db, "test.31",
            protectedPhotoHashes = { setOf(pendingHash) },
            clock = { now },
        )
        guarded.purgeExpiredDeleted()
        val rows = db.itemPhotoDao().getAllIncludingDeleted().map { it.id }
        assertFalse("超期墓碑行应删", "gone" in rows)
        assertFalse("shared-dead" in rows)
        assertTrue("未超期墓碑保留", "fresh-dead" in rows)
        assertFalse(
            "独占哈希文件应删",
            File(photoDir, "$goneHash-main.webp").exists(),
        )
        assertTrue(
            "共用哈希文件保留",
            File(photoDir, "$sharedHash-main.webp").exists(),
        )
        assertTrue(
            "待确认保护哈希文件保留",
            File(photoDir, "$pendingHash-main.webp").exists(),
        )
        // 保护集合读不到时失败关闭：新墓碑行与文件整轮不动。
        val failHash = "3".repeat(64)
        listOf("main", "list", "thumb").forEach { tier ->
            File(photoDir, "$failHash-$tier.webp").writeBytes(byteArrayOf(9))
        }
        photoRow("fail-dead", "1", failHash, old)
        seed(item("9", updatedAt = old, deletedAt = old))
        photoRow("fail-item-photo", "9", failHash, null)
        BackupService(
            context, db, "test.31",
            protectedPhotoHashes = { null },
            clock = { now },
        ).purgeExpiredDeleted()
        assertTrue(
            "fail-dead" in
                db.itemPhotoDao().getAllIncludingDeleted().map { it.id },
        )
        assertTrue(File(photoDir, "$failHash-main.webp").exists())
        assertTrue(
            "过期单品在失败关闭时保留",
            service.loadData().items.any { it.id == "9" },
        )
        assertTrue(
            "fail-item-photo" in
                db.itemPhotoDao().getAllIncludingDeleted().map { it.id },
        )
    }

    @Test
    fun cleanDailySnapshotsKeepsUndo() = runBlocking {
        seed(item("1"))
        val backup = exportBytes()
        service.ensureDailySnapshot()
        assertTrue(service.storageBytes().dailySnapshotBytes > 0)
        service.prepareRestore(ByteArrayInputStream(backup))
        service.applyOverwrite()
        assertTrue(service.undoAvailable())
        service.cleanDailySnapshots()
        assertEquals(0L, service.storageBytes().dailySnapshotBytes)
        assertTrue("清理快照不许碰 undo", service.undoAvailable())
    }

    @Test
    fun storageBytesReflectRealFiles() = runBlocking {
        seed(item("1"))
        val storage = service.storageBytes()
        assertEquals(9L, storage.photoBytes)
        service.ensureDailySnapshot()
        assertTrue(service.storageBytes().snapshotBytes > 0)
    }

    @Test
    fun lastBackupAndOverdue() = runBlocking {
        assertNull(service.lastBackupAtMillis())
        assertFalse(service.backupOverdue(aliveItemCount = 10))
        assertTrue(service.backupOverdue(aliveItemCount = 30))
        service.markExported(now)
        assertEquals(now, service.lastBackupAtMillis())
        assertFalse(service.backupOverdue(aliveItemCount = 30))
        now += 31L * 24 * 60 * 60 * 1000
        assertTrue(service.backupOverdue(aliveItemCount = 30))
    }

    @Test
    fun unfinishedJournalRollsBackOnRecover() = runBlocking {
        seed(item("1", name = "恢复前"))
        val backup = exportBytes()
        service.prepareRestore(ByteArrayInputStream(backup))
        service.applyOverwrite()
        // 模拟恢复中途被杀：改数据后手工写未完成日志，undo 包仍在
        seed(item("9", name = "恢复中途的脏数据", updatedAt = now))
        val journal = File(context.filesDir, "backup-undo/restore-journal.json")
        journal.writeText(
            """{"phase":"applying","mode":"overwrite","startedAtMillis":$now,""" +
                """"createdPhotos":[]}""",
        )
        val message = service.recoverIfNeeded()
        assertNotNull(message)
        assertEquals(
            listOf("1"),
            service.loadData().items.map { it.id },
        )
        assertFalse(journal.exists())
    }

    @Test
    fun exportFileNameHasTimestampAndExtension() {
        val name = service.exportFileName(now)
        assertTrue(name.startsWith("文文衣橱备份-"))
        assertTrue(name.endsWith(".${BackupArchive.FILE_EXTENSION}"))
    }
}
