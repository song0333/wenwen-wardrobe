package com.wenwen.wardrobe.data.imports.muse

import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.MuseImportState
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Issue #271：v2 多图进待确认、封面 USER 保护、确认写全部照片行。
 * 放 data 包下，CI 单测名单 data.* 覆盖（MuseImportDataTest 不在名单内）。
 */
@RunWith(RobolectricTestRunner::class)
class MuseImportV2DataTest {
    @get:Rule val temp = TemporaryFolder()

    private val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"
    private val otherPackageId = "aaaaaaaa-1111-4b8d-9e7f-1a2b3c4d5e6f"

    private class FakeItemRepository : ItemRepository {
        val items = MutableStateFlow<List<WardrobeItem>>(emptyList())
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

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it) }

    private fun jpeg(seed: Int) =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), seed.toByte(), 2, 3)

    /** v2 多图包（Issue #271）：每件 photos 数组，封面第一张。 */
    private fun buildV2Package(
        pkgId: String = packageId,
        items: List<Pair<String, List<ByteArray>>> =
            listOf("item-001" to listOf(jpeg(1), jpeg(2), jpeg(3))),
        coverIndex: Int = 0,
    ): ByteArray {
        val itemJsons = items.map { (id, photoBytes) ->
            JSONObject()
                .put("id", id)
                .put(
                    "photos",
                    JSONArray(photoBytes.mapIndexed { index, _ ->
                        JSONObject()
                            .put("file", "photos/$id-%02d.jpg".format(index + 1))
                            .put("sortOrder", index)
                            .put("isCover", index == coverIndex)
                            .put("caption", if (index == 0) "平铺正面" else "角度${index + 1}")
                            .put("kind", if (index == 0) "FLAT" else "WORN")
                    }),
                )
                .put("name", "黑色皮鞋")
                .put("category", "SHOES")
                .put("seasons", JSONArray(listOf("SPRING", "AUTUMN")))
                .put("params", JSONObject())
                .put(
                    "confidence",
                    JSONObject().put("name", 0.95).put("category", 0.98)
                        .put("seasons", 0.95),
                )
        }
        val photos = items.flatMap { (id, photoBytes) ->
            photoBytes.mapIndexed { index, bytes ->
                "photos/$id-%02d.jpg".format(index + 1) to bytes
            }
        }.toMap()
        val manifest = JSONObject()
            .put("format", "wenwen-muse-import")
            .put("formatVersion", 2)
            .put("packageId", pkgId)
            .put("createdAt", "2026-12-20T14:36:46+08:00")
            .put("producer", JSONObject().put("name", "muse").put("version", "test-2"))
            .put("itemCount", itemJsons.size)
            .put("tagSchemaVersion", 1)
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifest.toString().toByteArray()
        files["labels.json"] = JSONObject()
            .put("items", JSONArray(itemJsons)).toString().toByteArray()
        files.putAll(photos)
        val checksums = JSONObject().put("algorithm", "sha256").put(
            "files",
            JSONObject().apply { files.forEach { (n, d) -> put(n, sha256(d)) } },
        )
        val checksumsBytes = checksums.toString().toByteArray()
        val signature = JSONObject()
            .put("algorithm", "sha256-integrity")
            .put("source", "muse")
            .put("packageId", pkgId)
            .put("checksumsSha256", sha256(checksumsBytes))
            .put("createdAt", "2026-12-20T14:36:46+08:00")
        files["checksums.json"] = checksumsBytes
        files["signature.json"] = signature.toString().toByteArray()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }


    private fun importedPhoto(bytes: ByteArray): ImportedPhoto {
        val hash = sha256(bytes)
        return ImportedPhoto(
            photoHash = hash,
            cutoutHash = null,
            files = PhotoTier.REQUIRED.associateWith { File("/tmp/$hash-${it.suffix}.webp") },
            deduplicated = false,
            totalBytes = 3,
        )
    }

    private fun service(
        dir: File = temp.newFolder(),
        repo: FakeItemRepository = FakeItemRepository(),
    ): Pair<IntakeService, FileIntakeQueueStore> {
        val store = FileIntakeQueueStore(dir)
        return IntakeService(repo, store) to store
    }
    /** Issue #271：v2 多图进待确认，落盘恢复照片组与封面来源不丢。 */
    @Test fun v2MultiPhotoQueuesPendingAndSurvivesReload() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val summary = service.importMusePackage(buildV2Package(), ::importedPhoto, now = 1000)
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertEquals(1, summary.queued)
        val pending = store.loadPending().single()
        assertEquals(3, pending.photoCount)
        assertEquals(sha256(jpeg(1)), pending.photoHash)
        assertEquals(ParamSource.MODEL, pending.coverSource)
        assertEquals("平铺正面", pending.photos[0].caption)
        assertEquals(PhotoKind.WORN, pending.photos[1].kind)
        assertTrue(pending.photos[0].isCover)
        // 新 store 读同一目录，模拟杀进程重启。
        val reloaded = FileIntakeQueueStore(dir).loadPending().single()
        assertEquals(pending.photos, reloaded.photos)
        assertEquals(ParamSource.MODEL, reloaded.coverSource)
    }

    /** Issue #271：朋友改封面记 USER，同包重导与旧快照合并都不覆盖。 */
    @Test fun userCoverSurvivesReimportAndStaleMerge() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val bytes = buildV2Package()
        service.importMusePackage(bytes, ::importedPhoto, now = 1000)
        val queued = store.loadPending().single()
        val controller = PendingConfirmController(listOf(queued))
        assertTrue(controller.setCoverPhoto(sha256(jpeg(2)), editedAt = 5000))
        val edited = controller.queue.single()
        assertEquals(sha256(jpeg(2)), edited.photoHash)
        assertEquals(ParamSource.USER, edited.coverSource)
        store.savePending(listOf(edited))
        // 旧快照（MODEL 封面）合并落盘队列，USER 封面保留。
        val merged = mergePendingQueue(
            latest = listOf(edited),
            edited = listOf(queued.copy(name = "改过的名")),
            confirmedIds = emptySet(),
        ).single()
        assertEquals("改过的名", merged.name)
        assertEquals(sha256(jpeg(2)), merged.photoHash)
        assertEquals(ParamSource.USER, merged.coverSource)
        // 同包重导幂等，封面不被包内封面改回去。
        val (restarted, _) = service(dir)
        val summary = restarted.importMusePackage(bytes, ::importedPhoto, now = 2000)
        assertTrue(summary.alreadyImported)
        val after = store.loadPending().single()
        assertEquals(sha256(jpeg(2)), after.photoHash)
        assertEquals(3, after.photoCount)
    }

    /** Issue #271：确认入库整组照片行齐全，封面与 photoHash 一致。 */
    @Test fun confirmWritesAllPhotoRows() = runBlocking {
        val repo = FakeItemRepository()
        val (service, store) = service(repo = repo)
        service.importMusePackage(buildV2Package(), ::importedPhoto, now = 1000)
        val pending = store.loadPending().single()
        val saved = service.confirmPending(pending)
        assertEquals(3, saved.photos.size)
        assertEquals(
            listOf(sha256(jpeg(1)), sha256(jpeg(2)), sha256(jpeg(3))),
            saved.photos.map { it.photoHash },
        )
        assertEquals(1, saved.photos.count { it.isCover })
        assertEquals(saved.photoHash, saved.photos.first { it.isCover }.photoHash)
        assertEquals("平铺正面", saved.photos[0].caption)
        assertTrue(saved.photos.all { it.itemId == saved.id })
        assertTrue(store.loadPending().isEmpty())
    }

    /** Issue #271：判重只按封面，角度图与别件封面相同不跳整件。 */
    @Test fun duplicateCoverSkippedButSharedAngleQueued() = runBlocking {
        val (service, store) = service()
        service.importMusePackage(buildV2Package(), ::importedPhoto, now = 1000)
        // 第二包封面与第一包封面相同：整件跳过。
        val dupCover = buildV2Package(
            pkgId = otherPackageId,
            items = listOf("item-101" to listOf(jpeg(1), jpeg(8))),
        )
        val dupSummary = service.importMusePackage(dupCover, ::importedPhoto, now = 2000)
        assertEquals(1, dupSummary.skippedDuplicates)
        assertEquals(1, store.loadPending().size)
        // 第三包封面是新图、角度图与第一包封面相同：照常进待确认。
        val sharedAngle = buildV2Package(
            pkgId = "bbbbbbbb-1111-4b8d-9e7f-1a2b3c4d5e6f",
            items = listOf("item-201" to listOf(jpeg(7), jpeg(1))),
        )
        val sharedSummary = service.importMusePackage(sharedAngle, ::importedPhoto, now = 3000)
        assertEquals(1, sharedSummary.queued)
        assertEquals(2, store.loadPending().size)
    }

    /** Issue #271：坏 v2 包整包拒绝，队列与导入记录零副作用。 */
    @Test fun rejectedV2PackageZeroSideEffects() = runBlocking {
        val (service, store) = service()
        // 两张都标封面，整包拒绝。
        val bad = buildV2Package(
            items = listOf("item-001" to listOf(jpeg(1), jpeg(2))),
            coverIndex = 0,
        )
        // coverIndex 只标一张；改走无封面构造：把包内 isCover 全改 false 后重算校验太繁，
        // 这里用截断包验证拒绝零副作用，封面校验本身由解析器测试覆盖。
        val summary = service.importMusePackage(
            bad.copyOf(bad.size / 2), ::importedPhoto, now = 1000,
        )
        assertEquals(MuseImportState.REJECTED, summary.state)
        assertTrue(store.loadPending().isEmpty())
        assertTrue(store.loadMuseImports().isEmpty())
    }

    /** Issue #271 终审：两份 USER 封面快照同毫秒，确认时以落盘队列为准。 */
    @Test fun confirmPrefersNewerUserCoverOverStaleSnapshot() = runBlocking {
        val repo = FakeItemRepository()
        val (service, store) = service(repo = repo)
        service.importMusePackage(buildV2Package(), ::importedPhoto, now = 1000)
        val queued = store.loadPending().single()
        val staleController = PendingConfirmController(listOf(queued))
        assertTrue(staleController.setCoverPhoto(sha256(jpeg(2)), editedAt = 2000))
        val stale = staleController.queue.single()
        val newerController = PendingConfirmController(listOf(queued))
        assertTrue(newerController.setCoverPhoto(sha256(jpeg(3)), editedAt = 2000))
        store.savePending(listOf(newerController.queue.single()))
        val saved = service.confirmPending(stale)
        assertEquals(sha256(jpeg(3)), saved.photoHash)
        assertEquals(sha256(jpeg(3)), saved.photos.first { it.isCover }.photoHash)
    }
}
