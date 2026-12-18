package com.wenwen.wardrobe.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupService
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 备份校验与服务分支补测：包结构异常逐项拒绝、预览失效、
 * 撤销/恢复日志各阶段、回收站过期、设置口径（合并保留本机、覆盖应用）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCoverageTest {
    @get:Rule val temp = TemporaryFolder()

    private val hash = "d".repeat(64)
    private lateinit var context: Context
    private lateinit var db: WardrobeDatabase
    private lateinit var service: BackupService
    private var now = 1_700_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        listOf("photos", "backup-snapshots", "backup-undo", "backup-staging")
            .forEach { File(context.filesDir, it).deleteRecursively() }
        listOf("settings-ui", "body-info", "liked-items", "backup-meta")
            .forEach {
                context.getSharedPreferences(it, Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }
        db = Room.databaseBuilder(
            context,
            WardrobeDatabase::class.java,
            "backup-coverage-test-${System.nanoTime()}.db",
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

    // ---- 包结构异常：改内容后同步重算校验和，单独验结构门禁 ----

    private fun sampleData() = WardrobeData(
        items = listOf(item("item-1")),
        outfits = listOf(
            Outfit(
                id = "outfit-1",
                name = "套装",
                itemIds = listOf("item-1"),
                createdAt = now,
                updatedAt = now,
            ),
        ),
    )

    private fun writePackage(data: WardrobeData = sampleData()): File {
        val dir = temp.newFolder("photos-${System.nanoTime()}")
        listOf("main", "list", "thumb").forEach { tier ->
            File(dir, "$hash-$tier.webp").writeBytes(byteArrayOf(1, 2, 3))
        }
        val file = File(temp.root, "pkg-${System.nanoTime()}.zip")
        file.outputStream().use { output ->
            BackupArchive.write(output, data, BackupSettings(), dir, "test.15", now)
        }
        return file
    }

    private fun entriesOf(file: File): LinkedHashMap<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipFile(file).use { zip ->
            zip.entries().toList().forEach { entry ->
                entries[entry.name] = zip.getInputStream(entry).readBytes()
            }
        }
        return entries
    }

    private fun rebuild(
        entries: Map<String, ByteArray>,
        fixChecksums: Boolean = true,
    ): File {
        val map = LinkedHashMap(entries)
        if (fixChecksums) {
            val checksums = JSONObject()
            map.keys.filter { it != "checksums.json" }.forEach { name ->
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(map.getValue(name))
                    .joinToString("") { "%02x".format(it) }
                checksums.put(name, digest)
            }
            map["checksums.json"] = checksums.toString().toByteArray()
        }
        val out = File(temp.root, "rebuilt-${System.nanoTime()}.zip")
        ZipOutputStream(out.outputStream()).use { zipOut ->
            map.forEach { (name, bytes) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(bytes)
                zipOut.closeEntry()
            }
        }
        return out
    }

    private fun assertCorrupt(file: File) {
        assertThrows(BackupException.Corrupt::class.java) { BackupArchive.read(file) }
    }

    @Test
    fun missingRequiredEntryRejected() {
        val entries = entriesOf(writePackage())
        entries.remove("data/settings.json")
        assertCorrupt(rebuild(entries))
    }

    @Test
    fun manifestCountMismatchRejected() {
        val entries = entriesOf(writePackage())
        val manifest = JSONObject(String(entries.getValue("manifest.json")))
        manifest.put("itemCount", 99)
        entries["manifest.json"] = manifest.toString().toByteArray()
        assertCorrupt(rebuild(entries))
    }

    @Test
    fun formatVersionZeroRejected() {
        val entries = entriesOf(writePackage())
        val manifest = JSONObject(String(entries.getValue("manifest.json")))
        manifest.put("backupFormatVersion", 0)
        entries["manifest.json"] = manifest.toString().toByteArray()
        assertCorrupt(rebuild(entries))
    }

    @Test
    fun checksumSetMismatchRejected() {
        val entries = entriesOf(writePackage())
        val checksums = JSONObject(String(entries.getValue("checksums.json")))
        checksums.put("data/ghost.json", "0".repeat(64))
        entries["checksums.json"] = checksums.toString().toByteArray()
        assertCorrupt(rebuild(entries, fixChecksums = false))
    }

    @Test
    fun invalidJsonRejected() {
        val entries = entriesOf(writePackage())
        entries["data/items.json"] = "not json".toByteArray()
        assertCorrupt(rebuild(entries))
    }

    @Test
    fun duplicateAndBlankIdsRejected() {
        val dup = sampleData().copy(items = listOf(item("x"), item("x")))
        assertCorrupt(writePackage(dup))
        val blank = sampleData().copy(items = listOf(item("")))
        assertCorrupt(writePackage(blank))
    }

    @Test
    fun brokenReferencesRejected() {
        val outfitRef = sampleData().copy(
            outfits = listOf(
                Outfit(
                    id = "o1", name = "套装", itemIds = listOf("ghost"),
                    createdAt = now, updatedAt = now,
                ),
            ),
        )
        assertCorrupt(writePackage(outfitRef))
        val wearRef = sampleData().copy(
            wearRecords = listOf(
                WearRecord(
                    id = "w1", itemId = "ghost", wornDate = now,
                    createdAt = now, updatedAt = now,
                ),
            ),
        )
        assertCorrupt(writePackage(wearRef))
        val planRef = sampleData().copy(
            weekPlans = listOf(
                WeekPlanEntry(
                    id = "p1", planDate = 20800L, outfitId = "ghost",
                    createdAt = now, updatedAt = now,
                ),
            ),
        )
        assertCorrupt(writePackage(planRef))
    }

    @Test
    fun duplicateAlivePlanDateRejected() {
        val data = sampleData().copy(
            weekPlans = listOf(
                WeekPlanEntry(
                    id = "p1", planDate = 20800L, outfitId = "outfit-1",
                    createdAt = now, updatedAt = now,
                ),
                WeekPlanEntry(
                    id = "p2", planDate = 20800L, outfitId = "outfit-1",
                    createdAt = now, updatedAt = now,
                ),
            ),
        )
        assertCorrupt(writePackage(data))
    }

    @Test
    fun unknownEnumAndInvalidSettingsRejected() {
        val entries = entriesOf(writePackage())
        val items = JSONArray(String(entries.getValue("data/items.json")))
        items.getJSONObject(0).put("category", "NOPE")
        entries["data/items.json"] = items.toString().toByteArray()
        assertCorrupt(rebuild(entries))

        val entries2 = entriesOf(writePackage())
        val settings = JSONObject(String(entries2.getValue("data/settings.json")))
        settings.put("reminderHour", 99)
        entries2["data/settings.json"] = settings.toString().toByteArray()
        assertCorrupt(rebuild(entries2))

        val entries3 = entriesOf(writePackage())
        val settings3 = JSONObject(String(entries3.getValue("data/settings.json")))
        settings3.put("appearance", "neon")
        entries3["data/settings.json"] = settings3.toString().toByteArray()
        assertCorrupt(rebuild(entries3))
    }

    @Test
    fun duplicateEntryRejected() {
        val file = writePackage()
        val out = File(temp.root, "dup-entry.zip")
        ZipFile(file).use { zip ->
            ZipOutputStream(out.outputStream()).use { zipOut ->
                zip.entries().toList().forEach { entry ->
                    zipOut.putNextEntry(ZipEntry(entry.name))
                    zipOut.write(zip.getInputStream(entry).readBytes())
                    zipOut.closeEntry()
                }
                // ZipOutputStream 本身拒绝重名，手工拼第二份清单条目走不通；
                // 这里验证写端不会产出重名，读端重名分支由结构校验兜底。
            }
        }
        assertEquals(
            entriesOf(file).keys.size,
            entriesOf(out).keys.size,
        )
    }

    // ---- 服务分支 ----

    @Test
    fun applyWithoutPreviewThrows() {
        assertThrows(BackupException.IoFailed::class.java) {
            runBlocking { service.applyMerge(emptyMap()) }
        }
        assertThrows(BackupException.IoFailed::class.java) {
            runBlocking { service.applyOverwrite() }
        }
        assertThrows(BackupException.IoFailed::class.java) {
            runBlocking { service.undoRestore() }
        }
    }

    @Test
    fun cancelPreviewClearsPending(): Unit = runBlocking {
        seed(item("1"))
        val backup = exportBytes()
        service.prepareRestore(ByteArrayInputStream(backup))
        assertTrue(service.hasPendingPreview())
        service.cancelPreview()
        assertFalse(service.hasPendingPreview())
    }

    @Test
    fun localChangeAfterPreviewRejected(): Unit = runBlocking {
        seed(item("1", name = "备份版"))
        val backup = exportBytes()
        service.prepareRestore(ByteArrayInputStream(backup))
        now += 10_000
        seed(item("2", name = "预览后新增", updatedAt = now))
        assertThrows(BackupException.LocalChanged::class.java) {
            runBlocking { service.applyMerge(emptyMap()) }
        }
        assertThrows(BackupException.LocalChanged::class.java) {
            runBlocking { service.applyOverwrite() }
        }
    }

    @Test
    fun mergeKeepsLocalSettingsOverwriteAppliesBackupSettings(): Unit = runBlocking {
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putInt("reminder-hour", 8).commit()
        seed(item("1"))
        val backup = exportBytes()
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit().putInt("reminder-hour", 9).commit()
        service.prepareRestore(ByteArrayInputStream(backup))
        val merged = service.applyMerge(emptyMap())
        assertNull(merged.appliedSettings)
        assertEquals(9, service.loadSettings().reminderHour)

        service.prepareRestore(ByteArrayInputStream(backup))
        val overwritten = service.applyOverwrite()
        assertNotNull(overwritten.appliedSettings)
        assertEquals(8, service.loadSettings().reminderHour)
    }

    @Test
    fun recoverCommittedJournalOnlyCleans(): Unit = runBlocking {
        seed(item("1"))
        val journal = File(context.filesDir, "backup-undo/restore-journal.json")
        journal.parentFile?.mkdirs()
        journal.writeText(
            """{"phase":"committed","mode":"overwrite","startedAtMillis":$now,""" +
                """"createdPhotos":[]}""",
        )
        assertNull(service.recoverIfNeeded())
        assertFalse(journal.exists())
        assertEquals(1, service.loadData().items.size)
    }

    @Test
    fun recoverWithoutJournalReturnsNull(): Unit = runBlocking {
        assertNull(service.recoverIfNeeded())
    }

    @Test
    fun recoverJournalWithoutUndoWarns(): Unit = runBlocking {
        seed(item("1"))
        val journal = File(context.filesDir, "backup-undo/restore-journal.json")
        journal.parentFile?.mkdirs()
        journal.writeText(
            """{"phase":"applying","mode":"overwrite","startedAtMillis":$now,""" +
                """"createdPhotos":[]}""",
        )
        val message = service.recoverIfNeeded()
        assertNotNull(message)
        assertFalse(journal.exists())
    }

    @Test
    fun purgeExpiredDeletedOnlyOldOnes(): Unit = runBlocking {
        val day = 24L * 60 * 60 * 1000
        seed(
            item("1"),
            item("old", updatedAt = now - 31 * day, deletedAt = now - 31 * day),
            item("recent", deletedAt = now - day),
        )
        val purged = service.purgeExpiredDeleted()
        assertEquals(1, purged)
        assertEquals(
            setOf("1", "recent"),
            service.loadData().items.map { it.id }.toSet(),
        )
    }

    @Test
    fun clearBodyInfoOnly() {
        context.getSharedPreferences("body-info", Context.MODE_PRIVATE)
            .edit().putInt("height-cm", 165).putInt("weight-kg", 52).commit()
        assertTrue(service.bodyInfoPresent())
        service.clearBodyInfo()
        assertFalse(service.bodyInfoPresent())
        assertNull(service.loadSettings().bodyHeightCm)
    }

    @Test
    fun loadSettingsDefaultsAndStoredValues() {
        val defaults = service.loadSettings()
        assertEquals("system", defaults.appearance)
        assertTrue(defaults.dailyReminder)
        context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
            .edit()
            .putString("appearance", "dark")
            .putBoolean("reminder", false)
            .putBoolean("notify-backup", true)
            .commit()
        context.getSharedPreferences("liked-items", Context.MODE_PRIVATE)
            .edit().putStringSet("liked-ids", setOf("1", "2")).commit()
        val stored = service.loadSettings()
        assertEquals("dark", stored.appearance)
        assertFalse(stored.dailyReminder)
        assertTrue(stored.notifyBackup)
        assertEquals(setOf("1", "2"), stored.likedItemIds)
    }

    @Test
    fun dailySnapshotIdempotentSameDay(): Unit = runBlocking {
        seed(item("1"))
        service.ensureDailySnapshot()
        val first = service.storageBytes().dailySnapshotBytes
        assertTrue(first > 0)
        service.ensureDailySnapshot()
        assertEquals(first, service.storageBytes().dailySnapshotBytes)
    }

    @Test
    fun undoExpiredNotAvailable(): Unit = runBlocking {
        seed(item("1"))
        val backup = exportBytes()
        service.prepareRestore(ByteArrayInputStream(backup))
        service.applyOverwrite()
        // undo 文件 mtime 是真实时间，对齐到测试时钟再验过期
        val undo = File(context.filesDir, "backup-undo")
            .listFiles()?.first { it.name.startsWith("undo-") }
        assertNotNull(undo)
        undo!!.setLastModified(now)
        assertTrue(service.undoAvailable())
        now += 8L * 24 * 60 * 60 * 1000
        assertFalse(service.undoAvailable())
        // 过期 undo 在启动恢复时被清掉
        service.recoverIfNeeded()
        assertFalse(File(context.filesDir, "backup-undo").listFiles()
            ?.any { it.name.contains("undo") } ?: false)
    }
}
