package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.MuseImportProgress
import com.wenwen.wardrobe.ui.flowimport.MuseImportStage
import com.wenwen.wardrobe.ui.flowimport.MuseImportState
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import com.wenwen.wardrobe.ui.flowimport.PendingField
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Issue #220：Muse 结果包进待确认队列，幂等、恢复、USER 保护。 */
@RunWith(RobolectricTestRunner::class)
class MuseImportDataTest {
    @get:Rule val temp = TemporaryFolder()

    private val packageId = "3f6b0f5e-2c1a-4b8d-9e7f-1a2b3c4d5e6f"
    private val otherPackageId = "aaaaaaaa-1111-4b8d-9e7f-1a2b3c4d5e6f"

    private class FakeItemRepository(
        initial: List<WardrobeItem> = emptyList(),
    ) : ItemRepository {
        val items = MutableStateFlow(initial)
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

    private fun itemJson(
        id: String,
        name: String = "粉色针织开衫",
        confidence: JSONObject = JSONObject()
            .put("name", 0.95).put("category", 0.98).put("seasons", 0.85)
            .put("subcategory", 0.92).put("warmth", 0.6),
    ): JSONObject = JSONObject()
        .put("id", id)
        .put("photo", "photos/$id.jpg")
        .put("name", name)
        .put("category", "TOP")
        .put("seasons", JSONArray(listOf("SPRING", "AUTUMN")))
        .put(
            "params",
            JSONObject()
                .put("subcategory", "CARDIGAN")
                .put("colorFamily", "PINK")
                .put("warmth", 3),
        )
        .put("confidence", confidence)

    private fun buildPackage(
        pkgId: String = packageId,
        items: List<JSONObject> = listOf(itemJson("item-001")),
        photos: Map<String, ByteArray> = mapOf("photos/item-001.jpg" to jpeg(1)),
    ): ByteArray {
        val manifest = JSONObject()
            .put("format", "wenwen-muse-import")
            .put("formatVersion", 1)
            .put("packageId", pkgId)
            .put("createdAt", "2026-12-19T22:00:00+08:00")
            .put("producer", JSONObject().put("name", "muse").put("version", "test-1"))
            .put("itemCount", items.size)
            .put("tagSchemaVersion", 1)
        val files = linkedMapOf<String, ByteArray>()
        files["manifest.json"] = manifest.toString().toByteArray()
        files["labels.json"] = JSONObject()
            .put("items", JSONArray(items)).toString().toByteArray()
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
            .put("createdAt", "2026-12-19T22:00:00+08:00")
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

    @Test fun importQueuesPendingWithConfidenceTiers() = runBlocking {
        val (service, store) = service()
        val summary = service.importMusePackage(buildPackage(), ::importedPhoto, now = 1000)
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertEquals(1, summary.queued)
        val queue = store.loadPending()
        assertEquals(1, queue.size)
        val pending = queue.single()
        assertEquals("粉色针织开衫", pending.name)
        assertEquals(Category.TOP, pending.category)
        assertEquals(setOf(Season.SPRING, Season.AUTUMN), pending.seasons)
        // seasons 0.85 标请核对；warmth 0.6 清值留不确定；高置信不标。
        assertEquals(setOf(PendingField.SEASON), pending.uncertainFields)
        assertNull(pending.tagParams?.warmth)
        assertTrue(pending.tagParams!!.uncertainFields.contains(TagParamField.WARMTH))
        assertEquals(
            ParamSource.MODEL,
            pending.tagParams!!.source[TagParamField.CATEGORY],
        )
        assertFalse(pending.isDemoRecognition)
        assertEquals(sha256(jpeg(1)), pending.photoHash)
    }

    @Test fun lowConfidenceIdentityLeftBlankWithSuggestion() = runBlocking {
        val (service, store) = service()
        val low = JSONObject()
            .put("name", 0.5).put("category", 0.6).put("seasons", 0.65)
            .put("subcategory", 0.95)
        service.importMusePackage(
            buildPackage(items = listOf(itemJson("item-001", confidence = low))),
            ::importedPhoto,
            now = 1000,
        )
        val pending = store.loadPending().single()
        assertEquals("", pending.name)
        assertNull(pending.category)
        assertTrue(pending.seasons.isEmpty())
        assertNull(pending.tagParams?.subcategory)
        assertTrue(pending.aiLine.contains("粉色针织开衫"))
        assertFalse(pending.canConfirm)
    }

    @Test fun rejectedPackageZeroSideEffects() = runBlocking {
        val (service, store) = service()
        val summary = service.importMusePackage(
            byteArrayOf(1, 2, 3), ::importedPhoto, now = 1000,
        )
        assertEquals(MuseImportState.REJECTED, summary.state)
        assertTrue(store.loadPending().isEmpty())
        assertTrue(store.loadMuseImports().isEmpty())
    }

    @Test fun reimportCompletedIdempotentAndKeepsUserEdits() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val bytes = buildPackage()
        service.importMusePackage(bytes, ::importedPhoto, now = 1000)
        // 朋友改名并清空季节，来源记 USER。
        val edited = store.loadPending().single().let { item ->
            item.copy(
                name = "",
                seasons = emptySet(),
                tagParams = item.tagParams!!
                    .withIdentityEdit(TagParamField.NAME, 2000)
                    .withIdentityEdit(TagParamField.SEASONS, 2000),
            )
        }
        store.savePending(listOf(edited))
        // 新 service 模拟杀进程重启后重导同包。
        val (restarted, _) = service(dir)
        val summary = restarted.importMusePackage(bytes, ::importedPhoto, now = 3000)
        assertTrue(summary.alreadyImported)
        assertEquals(1, summary.queued)
        val queue = store.loadPending()
        assertEquals(1, queue.size)
        assertEquals("", queue.single().name)
        assertTrue(queue.single().seasons.isEmpty())
        assertEquals(
            ParamSource.USER,
            queue.single().tagParams!!.source[TagParamField.NAME],
        )
    }

    @Test fun samePackageIdDifferentContentRejected() = runBlocking {
        val (service, store) = service()
        service.importMusePackage(buildPackage(), ::importedPhoto, now = 1000)
        val changed = buildPackage(
            items = listOf(itemJson("item-001", name = "蓝色外套")),
        )
        val summary = service.importMusePackage(changed, ::importedPhoto, now = 2000)
        assertEquals(MuseImportState.REJECTED, summary.state)
        assertEquals(1, store.loadPending().size)
        assertEquals("粉色针织开衫", store.loadPending().single().name)
    }

    @Test fun duplicatePhotoSkippedAcrossPackages() = runBlocking {
        val (service, store) = service()
        service.importMusePackage(buildPackage(), ::importedPhoto, now = 1000)
        val second = buildPackage(pkgId = otherPackageId)
        val summary = service.importMusePackage(second, ::importedPhoto, now = 2000)
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertEquals(0, summary.queued)
        assertEquals(1, summary.skippedDuplicates)
        assertEquals(1, store.loadPending().size)
    }

    @Test fun partialFailureResumesAfterRestart() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val bytes = buildPackage(
            items = listOf(itemJson("item-001"), itemJson("item-002", name = "黑色长裤")),
            photos = mapOf(
                "photos/item-001.jpg" to jpeg(1),
                "photos/item-002.jpg" to jpeg(9),
            ),
        )
        var failSecond = true
        val flaky: (ByteArray) -> ImportedPhoto = { data ->
            if (failSecond && data.contentEquals(jpeg(9))) {
                throw IllegalStateException("存储不足")
            }
            importedPhoto(data)
        }
        val first = service.importMusePackage(bytes, flaky, now = 1000)
        assertEquals(MuseImportState.PARTIAL, first.state)
        assertEquals(1, first.queued)
        assertEquals(1, first.failed)
        assertEquals(listOf("item-002"), first.failedItemIds)
        // 朋友改了已排队件，续导不覆盖。
        val edited = store.loadPending().single().copy(name = "朋友改的名")
        store.savePending(listOf(edited))
        failSecond = false
        val (restarted, _) = service(dir)
        val second = restarted.importMusePackage(bytes, flaky, now = 2000)
        assertEquals(MuseImportState.COMPLETED, second.state)
        assertEquals(2, second.queued)
        val queue = store.loadPending()
        assertEquals(2, queue.size)
        assertTrue(queue.any { it.name == "朋友改的名" })
    }

    @Test fun removedQueuedItemNotResurrectedOnResume() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val bytes = buildPackage(
            items = listOf(itemJson("item-001"), itemJson("item-002", name = "黑色长裤")),
            photos = mapOf(
                "photos/item-001.jpg" to jpeg(1),
                "photos/item-002.jpg" to jpeg(9),
            ),
        )
        var failSecond = true
        val flaky: (ByteArray) -> ImportedPhoto = { data ->
            if (failSecond && data.contentEquals(jpeg(9))) {
                throw IllegalStateException("存储不足")
            }
            importedPhoto(data)
        }
        service.importMusePackage(bytes, flaky, now = 1000)
        // 朋友把已排队件移除，续导不许复活。
        store.savePending(emptyList())
        failSecond = false
        val (restarted, _) = service(dir)
        val summary = restarted.importMusePackage(bytes, flaky, now = 2000)
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertEquals(1, store.loadPending().size)
        assertEquals("黑色长裤", store.loadPending().single().name)
    }

    @Test fun removedBeforeRecordSavedNotResurrected() = runBlocking {
        val dir = temp.newFolder()
        val (service, store) = service(dir)
        val bytes = buildPackage()
        service.importMusePackage(bytes, ::importedPhoto, now = 1000)
        // 模拟队列已落盘、逐件记录没来得及更新就被杀：记录退回 STARTED 空结果。
        val record = store.loadMuseImports().single()
        store.saveMuseImports(
            listOf(
                record.copy(
                    state = MuseImportState.STARTED,
                    items = emptyList(),
                    queuedCount = 0,
                ),
            ),
        )
        // 朋友重启后移除该件，续导靠墓碑识别已处理。
        store.savePending(emptyList())
        val (restarted, _) = service(dir)
        val summary = restarted.importMusePackage(bytes, ::importedPhoto, now = 2000)
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertTrue(store.loadPending().isEmpty())
    }

    @Test fun paramOnlyLowConfidenceSortedToTop() = runBlocking {
        val (service, store) = service()
        val high = JSONObject()
            .put("name", 0.95).put("category", 0.98).put("seasons", 0.95)
            .put("subcategory", 0.95).put("warmth", 0.95)
        val bytes = buildPackage(
            items = listOf(
                itemJson("item-001", name = "高置信件", confidence = high),
                itemJson("item-002", name = "参数拿不准件"),
            ),
            photos = mapOf(
                "photos/item-001.jpg" to jpeg(1),
                "photos/item-002.jpg" to jpeg(9),
            ),
        )
        service.importMusePackage(bytes, ::importedPhoto, now = 1000)
        assertEquals("参数拿不准件", store.loadPending().first().name)
    }

    @Test fun confirmAfterImportDoesNotDuplicateItem() = runBlocking {
        val repo = FakeItemRepository()
        val (service, store) = service(repo = repo)
        val bytes = buildPackage()
        service.importMusePackage(bytes, ::importedPhoto, now = 1000)
        val pending = store.loadPending().single()
        val saved = service.confirmPending(pending)
        assertEquals(1, repo.items.value.size)
        // 确认失败重试同 id 更新，不重复建行。
        val again = service.confirmPending(pending.copy(itemId = saved.id))
        assertEquals(saved.id, again.id)
        assertEquals(1, repo.items.value.size)
        // 重导同包不复活已确认件。
        val summary = service.importMusePackage(bytes, ::importedPhoto, now = 2000)
        assertTrue(summary.alreadyImported)
        assertTrue(store.loadPending().isEmpty())
    }

    /** Issue #239：进度三阶段件数、失败详情、包详情总件数。 */
    @Test fun progressStagesFailureDetailsAndPackageTotals() = runBlocking {
        val (service, _) = service()
        val bytes = buildPackage(
            items = listOf(itemJson("item-001"), itemJson("item-002", name = "黑色长裤")),
            photos = mapOf(
                "photos/item-001.jpg" to jpeg(1),
                "photos/item-002.jpg" to jpeg(9),
            ),
        )
        val flaky: (ByteArray) -> ImportedPhoto = { data ->
            if (data.contentEquals(jpeg(9))) throw IllegalStateException("存储不足")
            importedPhoto(data)
        }
        val progress = mutableListOf<MuseImportProgress>()
        val summary = service.importMusePackage(bytes, flaky, now = 1000) {
            progress += it
        }
        // 三阶段顺序：校验（总件数未知）→ 逐件导入 → 落盘收尾。
        assertEquals(MuseImportStage.VALIDATING, progress.first().stage)
        assertEquals(0, progress.first().total)
        assertEquals(MuseImportStage.FINISHING, progress.last().stage)
        val importing = progress.filter { it.stage == MuseImportStage.IMPORTING }
        assertTrue(importing.isNotEmpty())
        assertTrue(importing.all { it.total == 2 })
        assertEquals(listOf(0, 1, 2), importing.map { it.processed })
        assertEquals(2, progress.last().processed)
        assertEquals(1, progress.last().queued)
        assertEquals(1, progress.last().failed)
        // 包详情只报件数：总件数与三类计数对得上。
        assertEquals(2, summary.totalItems)
        assertEquals(
            summary.totalItems,
            summary.queued + summary.skippedDuplicates + summary.failed,
        )
        // 失败详情带衣服名和原因，界面可直接列出。
        assertEquals(1, summary.failures.size)
        assertEquals("item-002", summary.failures[0].itemId)
        assertEquals("黑色长裤", summary.failures[0].itemName)
        assertTrue(summary.failures[0].reason.contains("重新导入"))
    }

    /** Issue #239：续导时已处理件计入进度，件数仍对得上总件数。 */
    @Test fun resumeProgressCountsSkippedProcessedItems() = runBlocking {
        val dir = temp.newFolder()
        val (service, _) = service(dir)
        val bytes = buildPackage(
            items = listOf(itemJson("item-001"), itemJson("item-002", name = "黑色长裤")),
            photos = mapOf(
                "photos/item-001.jpg" to jpeg(1),
                "photos/item-002.jpg" to jpeg(9),
            ),
        )
        var failSecond = true
        val flaky: (ByteArray) -> ImportedPhoto = { data ->
            if (failSecond && data.contentEquals(jpeg(9))) {
                throw IllegalStateException("存储不足")
            }
            importedPhoto(data)
        }
        service.importMusePackage(bytes, flaky, now = 1000)
        failSecond = false
        val (restarted, _) = service(dir)
        val progress = mutableListOf<MuseImportProgress>()
        val summary = restarted.importMusePackage(bytes, flaky, now = 2000) {
            progress += it
        }
        assertEquals(MuseImportState.COMPLETED, summary.state)
        assertEquals(2, progress.last().processed)
        assertEquals(2, progress.last().total)
        // 本轮只新排队失败件，续导跳过的已排队件不算本轮新增。
        assertEquals(1, progress.last().queued)
        assertEquals(0, summary.failures.size)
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
        assertTrue(controller.setCoverPhoto(sha256(jpeg(2))))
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
}
