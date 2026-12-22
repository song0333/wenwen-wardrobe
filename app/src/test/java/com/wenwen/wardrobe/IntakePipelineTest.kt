package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeCodec
import com.wenwen.wardrobe.ui.flowimport.IntakeDraftPersister
import com.wenwen.wardrobe.ui.flowimport.IntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.drainAfterPersist
import com.wenwen.wardrobe.ui.flowimport.IntakeRestoreBuffer
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.ShotCommitState
import com.wenwen.wardrobe.ui.flowimport.mergeDraftShots
import com.wenwen.wardrobe.ui.flowimport.MockClothingRecognizer
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.flowimport.SourceCleanupResult
import com.wenwen.wardrobe.ui.flowimport.importAfterSourcePersisted
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import com.wenwen.wardrobe.ui.flowimport.toWardrobeItem
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 线 C 录入管线：模拟识别、汇总分流、队列落盘、确认写库与失败保留。
 * 队列编解码走 TagParamsCodec 的 org.json，须 Robolectric 环境；
 * 本类此前不在 CI 测试名单内，两条 codec 用例潜伏失败（Issue #300
 * 点名进 CI 后暴露），不许再靠不跑保持绿。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntakePipelineTest {
    @get:Rule val temp = TemporaryFolder()

    private class FakeItemRepository : ItemRepository {
        val items = MutableStateFlow<List<WardrobeItem>>(emptyList())
        var failNextUpsert = false
        var failNextDelete = false
        var upsertCount = 0
        var nowMillis = 1_000L
        override fun observeItems(): Flow<List<WardrobeItem>> =
            MutableStateFlow(items.value.filter { it.deletedAt == null })

        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id && it.deletedAt == null }

        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            if (failNextUpsert) {
                failNextUpsert = false
                throw IllegalStateException("模拟写库失败")
            }
            val existing = items.value.firstOrNull { it.id == item.id }
            check(existing?.deletedAt == null) { "单品已删除，不能再更新" }
            upsertCount++
            val saved = item.copy(
                id = item.id.ifBlank { "item-${items.value.size + 1}" },
                createdAt = existing?.createdAt ?: nowMillis,
                updatedAt = nowMillis,
                deletedAt = null,
            )
            items.value = items.value.filterNot { it.id == saved.id } + saved
            return saved
        }

        override suspend fun deleteItem(id: String) {
            if (failNextDelete) {
                failNextDelete = false
                throw IllegalStateException("模拟删库失败")
            }
            items.value = items.value.map {
                if (it.id == id && it.deletedAt == null) {
                    it.copy(deletedAt = nowMillis, updatedAt = nowMillis)
                } else {
                    it
                }
            }
        }

        override suspend fun restoreItem(id: String) {
            items.value = items.value.map {
                if (it.id == id && it.deletedAt != null) {
                    it.copy(deletedAt = null, updatedAt = nowMillis)
                } else {
                    it
                }
            }
        }
    }

    private fun photo(hash: String) = ImportedPhoto(
        photoHash = hash,
        cutoutHash = null,
        files = PhotoTier.REQUIRED.associateWith { File("/tmp/$hash-${it.suffix}.webp") },
        deduplicated = false,
        totalBytes = 3,
    )

    private fun pending(
        id: String = "pending-1",
        hash: String = "a".repeat(64),
        itemId: String? = null,
    ) = PendingItem(
        id = id,
        name = "米白针织开衫",
        aiLine = "演示识别：米白针织开衫，春秋可穿",
        confidencePercent = 82,
        categoryLabel = "上衣 · 针织衫",
        category = Category.TOP,
        seasons = setOf(Season.SPRING, Season.AUTUMN),
        uncertainFields = setOf(PendingField.SEASON),
        photoHash = hash,
        photoPath = "/tmp/list.webp",
        lowConfidenceReason = "演示识别：季节拿不准，请核对",
        isDemoRecognition = true,
        itemId = itemId,
        colorName = "米白",
        colorHex = "#E8DFD2",
        tags = listOf("针织"),
    )

    @Test fun mockRecognizerIsDeterministicDemoAndRequiredThreeFields() = runBlocking {
        val recognizer = MockClothingRecognizer()
        val hash = "0123456789abcdef".repeat(4)
        val first = recognizer.recognize(photo(hash), CaptureSource.ALBUM)
        val second = recognizer.recognize(photo(hash), CaptureSource.ALBUM)
        assertEquals(first, second)
        assertTrue(first.pending.isDemoRecognition)
        assertTrue(first.pending.aiLine.startsWith("演示识别"))
        assertTrue(first.pending.canConfirm)
        assertEquals(3, PendingField.entries.size)
        // 演示识别预填结构化参数并明示演示，不冒充真 AI。
        val params = first.pending.tagParams!!
        assertTrue(params.subcategory != null)
        assertTrue(params.pattern != null)
        assertEquals("demo-recognizer", params.modelVersion)
        assertEquals(hash, params.photoHash)
        assertTrue(first.pending.tags.size <= 3)
        assertEquals(hash, first.pending.photoHash)
        if (first.confidence < 0.90f) {
            assertNotNull(first.pending.lowConfidenceReason)
            assertTrue(first.pending.uncertainFields.isNotEmpty())
        } else {
            assertNull(first.pending.lowConfidenceReason)
        }
        // 哈希不同结果可不同；遍历一批哈希应同时出现高置信与请核对两档。
        val confidences = (0 until 40).map { i ->
            recognizer.recognize(photo("%064x".format(i * 2654435761L)), CaptureSource.BURST)
                .confidence
        }
        assertTrue(confidences.any { it >= 0.90f })
        assertTrue(confidences.any { it < 0.90f })
    }

    @Test fun wornSingleMockPromisesOnePendingItem() = runBlocking {
        val outcome = MockClothingRecognizer()
            .recognize(photo("b".repeat(64)), CaptureSource.WORN_SINGLE)
        org.junit.Assert.assertEquals("演示识别：上身照生成一件待确认", outcome.pending.aiLine)
    }

    @Test fun queueAndDraftSurviveReloadAndCorruptFileThrows() {
        val dir = temp.newFolder("intake")
        val store = FileIntakeQueueStore(dir)
        val item = pending()
        val shot = CapturedShot(
            id = "shot-1",
            label = "第1件",
            status = ShotStatus.READY,
            confidence = 0.82f,
            photoHash = item.photoHash,
            thumbPath = "/tmp/thumb.webp",
            recognition = item,
        )
        store.savePending(listOf(item))
        store.saveDraft(listOf(shot))
        val reloaded = FileIntakeQueueStore(dir)
        assertEquals(listOf(item), reloaded.loadPending())
        assertEquals(listOf(shot), reloaded.loadDraft())
        File(dir, FileIntakeQueueStore.PENDING_FILE).writeText("坏文件\n")
        assertThrows(IllegalArgumentException::class.java) { reloaded.loadPending() }
    }

    @Test fun commitSendsAllToPendingOverviewAndPersistsQueue() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake2"))
        val service = IntakeService(repo, store)
        val highItem = pending(id = "pending-high", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-low", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = highItem.photoHash, recognition = highItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
            CapturedShot("s3", "第3件", ShotStatus.FAILED, null, "照片没存上"),
        )
        val result = service.commitSummary(shots)
        // 高置信也不直入库（Issue #300）：两件都进总览，Room 还没有行。
        assertEquals(2, result.pending.size)
        assertEquals(1, result.failed.size)
        assertTrue(repo.items.value.isEmpty())
        assertEquals(listOf(highItem, lowItem), store.loadPending())
        // 同一批重试提交不重复排队、不写 Room。
        val again = service.commitSummary(result.pending + result.failed)
        assertEquals(2, again.pending.size)
        assertTrue(repo.items.value.isEmpty())
        assertEquals(2, store.loadPending().size)
    }

    @Test fun samePhotoCanBecomeTwoItems() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake3"))
        val service = IntakeService(repo, store)
        val hash = "e".repeat(64)
        val shots = listOf("s1", "s2").map { id ->
            CapturedShot(
                id, id, ShotStatus.READY, 0.96f,
                photoHash = hash,
                recognition = pending(id = "pending-$id", hash = hash),
            )
        }
        val result = service.commitSummary(shots)
        assertEquals(2, result.pending.size)
        assertTrue(repo.items.value.isEmpty())
        // 总览逐件确认后同照片成两件，id 不撞。
        store.loadPending().forEach { service.confirmPending(it) }
        assertEquals(2, repo.items.value.size)
        assertEquals(2, repo.items.value.map { it.id }.distinct().size)
    }

    @Test fun confirmWritesThenDequeuesAndFailureKeepsQueueAndInput() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake4"))
        val service = IntakeService(repo, store)
        val item = pending()
        store.savePending(listOf(item))
        repo.failNextUpsert = true
        assertThrows(IllegalStateException::class.java) {
            runBlocking { service.confirmPending(item) }
        }
        // 失败后队列还在，用户选择保留；单品 id 已写回队列，重试不重复建行。
        val kept = store.loadPending().single()
        assertEquals(item.category, kept.category)
        assertEquals(item.seasons, kept.seasons)
        assertNotNull(kept.itemId)
        assertTrue(repo.items.value.isEmpty())
        val saved = service.confirmPending(kept)
        assertEquals(kept.itemId, saved.id)
        assertEquals(1, repo.items.value.size)
        assertTrue(store.loadPending().isEmpty())
    }

    /** Issue #239 整批撤销：回队列、删本批新建 Room 行、幂等、可重新确认。 */
    @Test fun batchUndoRestoresQueueDeletesRoomIdempotentAndReconfirm() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("undo1"))
        val service = IntakeService(repo, store)
        val items = listOf(
            pending(id = "pending-a", hash = "a".repeat(64)),
            pending(id = "pending-b", hash = "b".repeat(64)),
        )
        store.savePending(items)
        repo.nowMillis = 2_000L
        items.forEach { service.confirmPending(it) }
        assertTrue(store.loadPending().isEmpty())
        assertEquals(2, repo.items.value.count { it.deletedAt == null })

        val undo = service.undoConfirmBatch(items, confirmedSinceMillis = 1_500L)
        assertEquals(listOf("pending-a", "pending-b"), undo.restoredIds)
        assertTrue(undo.failedIds.isEmpty())
        assertEquals(
            listOf("pending-a", "pending-b"),
            store.loadPending().map { it.id },
        )
        assertNull(repo.getItem("item-pending-a"))
        assertNull(repo.getItem("item-pending-b"))

        // 重复撤销幂等：队列不重复入队，结果仍报已撤销。
        val again = service.undoConfirmBatch(items, confirmedSinceMillis = 1_500L)
        assertEquals(undo.restoredIds, again.restoredIds)
        assertEquals(2, store.loadPending().size)

        // 撤销后重新确认同 id 可行，不被软删行拦住，也不重复建行。
        val reconfirmed = service.confirmPending(store.loadPending().first())
        assertEquals("item-pending-a", reconfirmed.id)
        assertNotNull(repo.getItem("item-pending-a"))
        assertEquals(2, repo.items.value.size)
    }

    /** Issue #239：纠正件确认前原行保留，撤销只回队列不误删衣橱。 */
    @Test fun batchUndoKeepsPreExistingCorrectionRow() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("undo2"))
        val service = IntakeService(repo, store)
        val item = pending(itemId = "item-9")
        repo.items.value = listOf(
            item.toWardrobeItem()!!.copy(createdAt = 100L, updatedAt = 100L),
        )
        service.enqueueCorrection(item.copy(name = "改名开衫"))
        repo.nowMillis = 2_000L
        service.confirmPending(store.loadPending().single())

        // 起始时间与原行 createdAt 相等也不误删：快照带 itemId
        // 即纠正件，原行保留不靠时间戳猜归属（codex 终审 P2）。
        val undo = service.undoConfirmBatch(
            listOf(item.copy(name = "改名开衫")),
            confirmedSinceMillis = 100L,
        )
        assertEquals(listOf(item.id), undo.restoredIds)
        assertEquals(1, store.loadPending().size)
        assertNotNull(repo.getItem("item-9"))
        // 原行随后被删，队列纠正件明示带目标 id，重新确认可收敛。
        repo.deleteItem("item-9")
        service.confirmPending(store.loadPending().single())
        assertNotNull(repo.getItem("item-9"))
        assertEquals(0, store.loadPending().size)
    }

    /** Issue #239：删 Room 失败诚实报 failed，队列已恢复可原样重试。 */
    @Test fun batchUndoDeleteFailureHonestAndRetry() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("undo3"))
        val service = IntakeService(repo, store)
        val item = pending()
        store.savePending(listOf(item))
        repo.nowMillis = 2_000L
        service.confirmPending(item)
        repo.failNextDelete = true

        val undo = service.undoConfirmBatch(listOf(item), confirmedSinceMillis = 1_500L)
        assertTrue(undo.restoredIds.isEmpty())
        assertEquals(listOf(item.id), undo.failedIds)
        assertEquals(1, store.loadPending().size)
        assertNotNull(repo.getItem("item-${item.id}"))

        val retry = service.undoConfirmBatch(listOf(item), confirmedSinceMillis = 1_500L)
        assertEquals(listOf(item.id), retry.restoredIds)
        assertEquals(1, store.loadPending().size)
        assertNull(repo.getItem("item-${item.id}"))
    }

    /** Issue #239：队列落盘失败该件 Room 不动，不先删库再丢队列。 */
    @Test fun batchUndoQueueSaveFailureKeepsRoom() = runBlocking {
        val repo = FakeItemRepository()
        val backing = FileIntakeQueueStore(temp.newFolder("undo4"))
        var failSave = false
        val store = object : IntakeQueueStore {
            override fun loadPending() = backing.loadPending()
            override fun savePending(items: List<PendingItem>) {
                if (failSave) throw IllegalStateException("模拟队列落盘失败")
                backing.savePending(items)
            }
            override fun loadDraft() = backing.loadDraft()
            override fun saveDraft(shots: List<CapturedShot>) = backing.saveDraft(shots)
            override fun loadCommitStates() = backing.loadCommitStates()
            override fun saveCommitStates(states: Map<String, ShotCommitState>) =
                backing.saveCommitStates(states)
        }
        val service = IntakeService(repo, store)
        val item = pending()
        store.savePending(listOf(item))
        repo.nowMillis = 2_000L
        service.confirmPending(item)
        failSave = true

        val undo = service.undoConfirmBatch(listOf(item), confirmedSinceMillis = 1_500L)
        assertEquals(listOf(item.id), undo.failedIds)
        assertNotNull(repo.getItem("item-${item.id}"))
        assertTrue(backing.loadPending().isEmpty())
    }

    @Test fun correctionReusesItemIdWithoutDuplicate() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake5"))
        val service = IntakeService(repo, store)
        val item = pending(itemId = "item-9")
        repo.items.value = listOf(item.toWardrobeItem()!!)
        service.enqueueCorrection(item.copy(name = "改名开衫"))
        val saved = service.confirmPending(store.loadPending().single())
        assertEquals("item-9", saved.id)
        assertEquals(1, repo.items.value.size)
        assertEquals("改名开衫", repo.items.value.single().name)
        assertFalse(store.loadPending().isNotEmpty())
    }

    @Test fun commitQueueSaveFailureRetryQueuesOnceWithoutRoomWrite() = runBlocking {
        val repo = FakeItemRepository()
        val dir = temp.newFolder("intake6")
        val realStore = FileIntakeQueueStore(dir)
        var failSave = true
        val flaky = object : com.wenwen.wardrobe.ui.flowimport.IntakeQueueStore {
            override fun loadPending() = realStore.loadPending()
            override fun savePending(items: List<PendingItem>) {
                if (failSave) {
                    failSave = false
                    throw IllegalStateException("模拟队列保存失败")
                }
                realStore.savePending(items)
            }
            override fun loadDraft() = realStore.loadDraft()
            override fun saveDraft(shots: List<CapturedShot>) = realStore.saveDraft(shots)
            override fun loadCommitStates() = realStore.loadCommitStates()
            override fun saveCommitStates(states: Map<String, ShotCommitState>) =
                realStore.saveCommitStates(states)
        }
        val service = IntakeService(repo, flaky)
        val item = pending(id = "pending-high", hash = "f".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = item.photoHash, recognition = item,
            ),
        )
        assertThrows(IllegalStateException::class.java) {
            runBlocking { service.commitSummary(shots) }
        }
        // 汇总只入队不写 Room，队列没存上就什么都没落定。
        assertTrue(repo.items.value.isEmpty())
        assertTrue(realStore.loadPending().isEmpty())
        // 原草稿重试只入队一次，仍不写 Room。
        val retry = service.commitSummary(shots)
        assertEquals(1, retry.pending.size)
        assertEquals(listOf(item), realStore.loadPending())
        assertTrue(repo.items.value.isEmpty())
    }

    @Test fun confirmRetryWithStaleObjectReusesPersistedId() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake7"))
        val service = IntakeService(repo, store)
        val item = pending()
        store.savePending(listOf(item))
        service.confirmPending(item)
        // 页面旧对象（itemId 仍为 null）再次确认不重复建行。
        store.savePending(listOf(item))
        val again = service.confirmPending(item)
        assertEquals(1, repo.items.value.size)
        assertEquals(repo.items.value.single().id, again.id)
    }

    @Test fun zeroByteQueueFileIsCorruptNotEmpty() {
        val dir = temp.newFolder("intake8")
        File(dir, FileIntakeQueueStore.PENDING_FILE).writeText("")
        assertThrows(IllegalArgumentException::class.java) {
            FileIntakeQueueStore(dir).loadPending()
        }
    }

    @Test fun mergeQueueKeepsNewArrivalsAndDropsConfirmed() {
        val a = pending(id = "a")
        val b = pending(id = "b", hash = "b".repeat(64))
        val c = pending(id = "c", hash = "c".repeat(64))
        // 页面快照只有 A、B（B 已编辑），期间 C 新入队、A 已确认出队。
        val editedB = b.copy(name = "改名")
        val merged = mergePendingQueue(
            latest = listOf(b, c),
            edited = listOf(a, editedB),
            confirmedIds = setOf("a"),
        )
        assertEquals(listOf("b", "c"), merged.map { it.id })
        assertEquals("改名", merged.first().name)
    }

    @Test fun mergeQueueDoesNotResurrectDeleted() {
        val a = pending(id = "a")
        val b = pending(id = "b", hash = "b".repeat(64))
        // 页面已删 A，落盘里还有 A：靠 deletedIds 不复活（Issue #234）。
        val merged = mergePendingQueue(
            latest = listOf(a, b),
            edited = listOf(b),
            confirmedIds = emptySet(),
            deletedIds = setOf("a"),
        )
        assertEquals(listOf("b"), merged.map { it.id })
        // 撤销后 A 回到编辑队列且 deletedIds 清空，合并保留 A。
        val undone = mergePendingQueue(
            latest = listOf(b),
            edited = listOf(a, b),
            confirmedIds = emptySet(),
            deletedIds = emptySet(),
        )
        assertEquals(listOf("a", "b"), undone.map { it.id })
    }

    @Test fun cameraSourceUriSurvivesCopyFailureAndRestartUntilHashStored() {
        val dir = temp.newFolder("intake-source")
        val store = FileIntakeQueueStore(dir)
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-1.jpg"
        // 相机拍成先落草稿来源，再复制；复制失败后进程重启仍能重试同一张。
        val failed = CapturedShot(
            id = "shot-cam",
            label = "第1件",
            status = ShotStatus.FAILED,
            failureReason = "照片没存上",
            sourceUri = cameraUri,
        )
        store.saveDraft(listOf(failed))
        val recovered = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals(failed, recovered)
        assertEquals(cameraUri, recovered.retrySourceUri)
        // 重试成功、哈希落盘后来源引用清理，重启不再指向缓存原图。
        val done = recovered.copy(
            status = ShotStatus.READY,
            confidence = 0.82f,
            failureReason = null,
            photoHash = "a".repeat(64),
            sourceUri = null,
        )
        store.saveDraft(listOf(done))
        val reloaded = FileIntakeQueueStore(dir).loadDraft().single()
        assertNull(reloaded.sourceUri)
        assertNull(reloaded.retrySourceUri)
    }

    @Test fun oldDraftWithoutSourceUriFieldStillLoads() {
        val dir = temp.newFolder("intake-old-draft")
        val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        fun enc(v: String?) =
            if (v == null) "" else encoder.encodeToString(v.toByteArray(Charsets.UTF_8))
        // 旧版 9 字段草稿行（无来源 Uri 字段）升级后照常恢复。
        val oldLine = listOf(
            enc("shot-old"), enc("第1件"), enc("READY"), enc("0.82"),
            enc(null), enc("a".repeat(64)), enc("/tmp/thumb.webp"), enc(null), enc(null),
        ).joinToString(".")
        File(dir, FileIntakeQueueStore.DRAFT_FILE).writeText(
            FileIntakeQueueStore.HEADER + "\n" + oldLine + "\n",
        )
        val shot = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals("shot-old", shot.id)
        assertNull(shot.sourceUri)
        // 新编码往返不丢字段。
        assertEquals(shot, IntakeCodec.decodeShot(IntakeCodec.encodeShot(shot)))
    }

    @Test fun restoreBufferHoldsNewInputAndMergeKeepsOldDraft() {
        val buffer = IntakeRestoreBuffer<String>()
        // 草稿延迟读取期间投递相机结果：先暂存，不基于空列表覆盖旧草稿。
        assertTrue(buffer.offer("camera-result"))
        assertEquals(listOf("camera-result"), buffer.markRestored())
        assertFalse(buffer.offer("album-result"))
        val old = CapturedShot("old", "第1件", ShotStatus.READY, 0.82f)
        val dupOld = CapturedShot("dup", "第2件", ShotStatus.RECOGNIZING)
        val dupNew = dupOld.copy(status = ShotStatus.FAILED, failureReason = "复制失败")
        val new = CapturedShot("new", "第3件", ShotStatus.RECOGNIZING)
        val merged = mergeDraftShots(listOf(old, dupOld), listOf(new, dupNew))
        assertEquals(listOf("old", "dup", "new"), merged.map { it.id })
        assertEquals(ShotStatus.FAILED, merged[1].status)
    }

    @Test fun commitInterruptedBeforeDraftCleanupDoesNotReviveAfterCorrection() = runBlocking {
        val repo = FakeItemRepository()
        val dir = temp.newFolder("intake-commit-state")
        val store = FileIntakeQueueStore(dir)
        val service = IntakeService(repo, store)
        val highItem = pending(id = "pending-s1", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-s2", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = highItem.photoHash, recognition = highItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
        )
        store.saveDraft(shots)
        val result = service.commitSummary(shots)
        assertEquals(2, result.pending.size)
        assertTrue(repo.items.value.isEmpty())
        // 队列已保存、草稿清理前中断：草稿文件仍是提交前整表。
        assertEquals(shots.map { it.id }, store.loadDraft().map { it.id })
        // 重启对账：已分流草稿不再成为可提交输入。
        val store2 = FileIntakeQueueStore(dir)
        val service2 = IntakeService(repo, store2)
        assertTrue(service2.reconcileDraft(store2.loadDraft()).isEmpty())
        // 总览确认高置信件后纠正改名，再确认低置信件。
        val savedHigh = service2.confirmPending(
            store2.loadPending().first { it.id == "pending-s1" },
        )
        val correction = highItem.copy(
            name = "纠正后开衫",
            itemId = savedHigh.id,
        )
        service2.enqueueCorrection(correction)
        service2.confirmPending(store2.loadPending().first { it.id == correction.id })
        service2.confirmPending(store2.loadPending().single())
        val itemsBefore = repo.items.value
        // 旧草稿再次提交：不复活队列、不覆盖纠正结果。
        service2.commitSummary(shots)
        assertEquals(itemsBefore, repo.items.value)
        assertEquals(
            "纠正后开衫",
            repo.items.value.first { it.id == correction.itemId }.name,
        )
        assertTrue(store2.loadPending().isEmpty())
    }

    @Test fun committingStateResumesInterruptedCommit() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake-committing"))
        val service = IntakeService(repo, store)
        val highItem = pending(id = "pending-s1", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-s2", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = highItem.photoHash, recognition = highItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
        )
        // 提交中途被杀：状态已登记，去向还没落定，重启后对账保留、重提交续完。
        store.saveCommitStates(
            mapOf(
                "s1" to ShotCommitState.COMMITTING,
                "s2" to ShotCommitState.COMMITTING,
            ),
        )
        assertEquals(shots, service.reconcileDraft(shots))
        val result = service.commitSummary(shots)
        assertEquals(2, result.pending.size)
        assertTrue(repo.items.value.isEmpty())
        assertEquals(listOf(highItem, lowItem), store.loadPending())
        assertEquals(
            ShotCommitState.COMMITTED,
            store.loadCommitStates()["s1"],
        )
        assertEquals(
            ShotCommitState.COMMITTED,
            store.loadCommitStates()["s2"],
        )
    }

    @Test fun incompletePendingCannotBecomeWardrobeItem() {
        assertNull(pending().copy(category = null).toWardrobeItem())
        assertNull(pending().copy(seasons = emptySet()).toWardrobeItem())
        assertNull(pending().copy(photoHash = null).toWardrobeItem())
        assertNull(pending().copy(name = "  ").toWardrobeItem())
    }

    @Test fun pendingTagParamsSurviveCodecAndConvertToItem() {
        val params = com.wenwen.wardrobe.domain.model.ItemTagParams(
            subcategory = com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
            warmth = 2,
            source = mapOf(
                "warmth" to com.wenwen.wardrobe.domain.model.ParamSource.USER,
            ),
        )
        val item = pending().copy(tagParams = params)
        val decoded = IntakeCodec.decodePending(IntakeCodec.encodePending(item))
        assertEquals(item, decoded)
        // 转单品时参数照片哈希以封面哈希补齐（#271），其余参数原样带入。
        assertEquals(
            params.copy(photoHash = item.photoHash),
            item.toWardrobeItem()!!.tagParams,
        )
    }

    @Test fun legacy16FieldPendingDecodesWithEmptyParams() {
        val item = pending()
        val fields = IntakeCodec.encodePending(item).split(".")
        // 现行 24 字段（#271 角度图组三项，#339 克隆来源/备注/抠图三项）。
        assertEquals(24, fields.size)
        val legacy = fields.take(16).joinToString(".")
        assertEquals(item, IntakeCodec.decodePending(legacy))
    }
    @Test fun legacyPendingRecordWithStatusDecodesWithoutStatus() {
        // 减法前旧队列 17 字段（第 8 个是单品状态、不确定字段含 STATUS），
        // 升级后照常恢复，状态丢弃、不确定只留现行两项。
        val item = pending()
        val enc = { v: String ->
            java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(v.toByteArray(Charsets.UTF_8))
        }
        val fields = IntakeCodec.encodePending(item).split(".")
            .take(16).toMutableList()
        assertEquals(16, fields.size)
        fields[7] = enc("SEASON,STATUS")
        fields.add(7, enc("WEARABLE"))
        assertEquals(item, IntakeCodec.decodePending(fields.joinToString(".")))
    }
    @Test fun draftCleanupDeletesCameraSourceOnlyAfterClearedDraftPersisted() = runBlocking {
        val dir = temp.newFolder("intake-persist-gate")
        val store = FileIntakeQueueStore(dir)
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-1.jpg"
        // 复制前草稿已落盘：无哈希、带相机来源，缓存原图是唯一原图。
        val beforeCopy = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        store.saveDraft(listOf(beforeCopy))
        val cleared = beforeCopy.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            photoHash = "a".repeat(64), sourceUri = null,
        )
        var failSave = true
        val persister = IntakeDraftPersister { shots ->
            if (failSave) throw IllegalStateException("模拟草稿保存失败")
            store.saveDraft(shots)
        }
        var deleted = false
        // 复制成功后、草稿清理落盘前保存失败（或此时被杀）：不删缓存，
        // 磁盘仍是带来源的草稿，重启可凭来源重试。
        val failed = persister.persistAndDeleteSource(
            persister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.PERSIST_FAILED, failed)
        assertFalse(deleted)
        val afterFailure = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals(cameraUri, afterFailure.sourceUri)
        assertEquals(cameraUri, afterFailure.retrySourceUri)
        assertNull(afterFailure.photoHash)
        // 保存恢复后确认落盘，才删缓存，磁盘草稿带哈希且来源已清。
        failSave = false
        val persisted = persister.persistAndDeleteSource(
            persister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.DELETED, persisted)
        assertTrue(deleted)
        val afterSuccess = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals("a".repeat(64), afterSuccess.photoHash)
        assertNull(afterSuccess.sourceUri)
    }

    @Test fun draftPersisterStaleSnapshotNeverOverwritesNewer() = runBlocking {
        val dir = temp.newFolder("intake-persist-stale")
        val store = FileIntakeQueueStore(dir)
        var saveCalls = 0
        val persister = IntakeDraftPersister { shots ->
            saveCalls++
            store.saveDraft(shots)
        }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-2.jpg"
        val stale = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        val cleared = stale.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            photoHash = "b".repeat(64), sourceUri = null,
        )
        // 旧快照先领序号但后执行（异步保存乱序）：新快照先落盘后，
        // 旧快照不许把磁盘写回无哈希带来源，缓存已删也不丢件。
        val staleSequence = persister.nextSequence()
        val clearedSequence = persister.nextSequence()
        assertTrue(persister.persist(clearedSequence, listOf(cleared)))
        assertTrue(persister.persist(staleSequence, listOf(stale)))
        assertEquals(1, saveCalls)
        val onDisk = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals("b".repeat(64), onDisk.photoHash)
        assertNull(onDisk.sourceUri)
    }

    @Test fun cleanupSupersededBySourceSnapshotNeverDeletesSource() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-superseded")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-3.jpg"
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.FAILED,
            failureReason = "这张没处理成功，照片已保留，只重试这一件",
            sourceUri = cameraUri,
        )
        val cleared = withSource.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            failureReason = null, photoHash = "e".repeat(64), sourceUri = null,
        )
        // 清理快照先领序号，失败恢复把来源引用加回的更新快照后领
        // 序号并先落盘：清理保存被取代，persist 语义是 true，
        // 但实际落盘草稿仍引用来源，绝不执行删除回调，
        // 否则重启恢复引用指向已删的相机缓存。
        val cleanupSequence = persister.nextSequence()
        val restoredSequence = persister.nextSequence()
        assertTrue(persister.persist(restoredSequence, listOf(withSource)))
        var deleted = false
        val result = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, result)
        assertFalse(deleted)
        val onDisk = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals(cameraUri, onDisk.sourceUri)
        assertEquals(cameraUri, onDisk.retrySourceUri)
    }

    @Test fun cleanupSupersededByClearedSnapshotDeletesSource() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-superseded-cleared")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-4.jpg"
        val cleared = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.READY,
            confidence = 0.82f, photoHash = "f".repeat(64), sourceUri = null,
        )
        // 反方向：清理快照被更新的已清来源快照取代落盘，
        // 实际落盘草稿不再引用来源，删除回调照常执行。
        val cleanupSequence = persister.nextSequence()
        val newerSequence = persister.nextSequence()
        assertTrue(persister.persist(newerSequence, listOf(cleared)))
        var deleted = false
        val result = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared.copy(sourceUri = cameraUri)), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.DELETED, result)
        assertTrue(deleted)
        assertNull(FileIntakeQueueStore(dir).loadDraft().single().sourceUri)
        // 移除一件同理：落盘快照里这一件不存在，来源可删。
        val removeCleanupSequence = persister.nextSequence()
        var removedDeleted = false
        val removedResult = persister.persistAndDeleteSource(
            removeCleanupSequence, emptyList(), cleared.id,
        ) { removedDeleted = true }
        assertEquals(SourceCleanupResult.DELETED, removedResult)
        assertTrue(removedDeleted)
        assertTrue(FileIntakeQueueStore(dir).loadDraft().isEmpty())
    }

    @Test fun cleanupWaitsForNewerUnpersistedSnapshot() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-pending")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cleared = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.READY,
            confidence = 0.82f, photoHash = "0".repeat(64), sourceUri = null,
        )
        // 已领序号未落盘的更新快照内容未知，可能仍引用来源：
        // 清理先不删；等它落盘确认已清来源后，新的清理才删。
        val cleanupSequence = persister.nextSequence()
        val pendingSequence = persister.nextSequence()
        var deleted = false
        val blocked = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blocked)
        assertFalse(deleted)
        assertTrue(persister.persist(pendingSequence, listOf(cleared)))
        val result = persister.persistAndDeleteSource(
            persister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.DELETED, result)
        assertTrue(deleted)
    }

    @Test fun sequenceAllocationCannotInterleaveWithSourceDeletion() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-alloc-window")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cleared = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.READY,
            confidence = 0.82f, photoHash = "1".repeat(64), sourceUri = null,
        )
        // 删除判定与删除回调在 pending-sequence 状态锁内执行：
        // 删除回调进行中，另一线程领不到更高序号，不存在
        // 「检查时没有更新快照、删除前却领号准备保存带来源
        // 快照」的窗口。回调放行后领号才完成，序号更高，
        // 之后保存的已清来源快照正常落盘。
        val cleanupSequence = persister.nextSequence()
        val deleteStarted = CountDownLatch(1)
        val releaseDelete = CountDownLatch(1)
        var deleted = false
        val deletion = async(Dispatchers.Default) {
            persister.persistAndDeleteSource(
                cleanupSequence, listOf(cleared), cleared.id,
            ) {
                deleted = true
                deleteStarted.countDown()
                releaseDelete.await(5, TimeUnit.SECONDS)
            }
        }
        assertTrue(deleteStarted.await(5, TimeUnit.SECONDS))
        val allocated = CompletableDeferred<Long>()
        val allocator = async(Dispatchers.Default) {
            val sequence = persister.nextSequence()
            allocated.complete(sequence)
            sequence
        }
        delay(250)
        assertFalse(allocated.isCompleted)
        releaseDelete.countDown()
        assertEquals(SourceCleanupResult.DELETED, deletion.await())
        assertTrue(deleted)
        val allocatedSequence = allocator.await()
        assertTrue(allocatedSequence > cleanupSequence)
        assertTrue(persister.persist(allocatedSequence, listOf(cleared)))
        assertNull(FileIntakeQueueStore(dir).loadDraft().single().sourceUri)
    }

    @Test fun failedOrAbandonedNewerSequenceDoesNotBlockCleanup() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-resolved-pending")
        val store = FileIntakeQueueStore(dir)
        var failSave = false
        val persister = IntakeDraftPersister { shots ->
            if (failSave) throw IllegalStateException("模拟草稿保存失败")
            store.saveDraft(shots)
        }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-5.jpg"
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        val cleared = withSource.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            photoHash = "2".repeat(64), sourceUri = null,
        )
        var deleteCount = 0
        // 更新序号未解除时清理被拦；它保存失败后解除 pending，
        // 失败快照不会落盘，后续清理不被永久阻塞。
        val cleanupSequence = persister.nextSequence()
        val failingSequence = persister.nextSequence()
        val blocked = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blocked)
        assertEquals(0, deleteCount)
        failSave = true
        assertFalse(persister.persist(failingSequence, listOf(withSource)))
        failSave = false
        val afterFailure = persister.persistAndDeleteSource(
            persister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.DELETED, afterFailure)
        assertEquals(1, deleteCount)
        // 调用方放弃的序号同理：放弃后解除 pending，
        // 重复放弃已解除的序号无副作用，清理照常执行。
        val secondCleanupSequence = persister.nextSequence()
        val abandonedSequence = persister.nextSequence()
        val blockedAgain = persister.persistAndDeleteSource(
            secondCleanupSequence, listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blockedAgain)
        persister.abandonSequence(abandonedSequence)
        persister.abandonSequence(abandonedSequence)
        val afterAbandon = persister.persistAndDeleteSource(
            persister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.DELETED, afterAbandon)
        assertEquals(2, deleteCount)
        assertNull(FileIntakeQueueStore(dir).loadDraft().single().sourceUri)
        // 保存本身抛取消异常同理：序号解除 pending，
        // 后续清理不被已取消的更高序号拦截。
        var cancelSave = false
        val cancellingPersister = IntakeDraftPersister { shots ->
            if (cancelSave) {
                throw kotlinx.coroutines.CancellationException("模拟保存取消")
            }
            store.saveDraft(shots)
        }
        val thirdCleanupSequence = cancellingPersister.nextSequence()
        val cancellingSequence = cancellingPersister.nextSequence()
        val blockedThird = cancellingPersister.persistAndDeleteSource(
            thirdCleanupSequence, listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blockedThird)
        cancelSave = true
        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            runBlocking {
                cancellingPersister.persist(cancellingSequence, listOf(withSource))
            }
        }
        cancelSave = false
        val afterCancel = cancellingPersister.persistAndDeleteSource(
            cancellingPersister.nextSequence(), listOf(cleared), cleared.id,
        ) { deleteCount++ }
        assertEquals(SourceCleanupResult.DELETED, afterCancel)
        assertEquals(3, deleteCount)
    }

    @Test fun cancelledPersistWaitingForWriteLockResolvesSequence() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-cancelled-pending")
        val store = FileIntakeQueueStore(dir)
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-6.jpg"
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        val cleared = withSource.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            photoHash = "3".repeat(64), sourceUri = null,
        )
        // 第一份保存占住写盘锁，清理排队，带来源的更新保存
        // 排在清理之后并在等锁时被取消：取消解除它的序号
        // pending，清理判定不被已取消的更高序号拦截，
        // 被取消的快照也不会落盘把来源引用写回来。
        val saveStarted = CountDownLatch(1)
        val releaseSave = CountDownLatch(1)
        var firstSave = true
        val persister = IntakeDraftPersister { shots ->
            if (firstSave) {
                firstSave = false
                saveStarted.countDown()
                releaseSave.await(5, TimeUnit.SECONDS)
            }
            store.saveDraft(shots)
        }
        val blockerSequence = persister.nextSequence()
        val blocker = async(Dispatchers.Default) {
            persister.persist(blockerSequence, listOf(cleared))
        }
        assertTrue(saveStarted.await(5, TimeUnit.SECONDS))
        val cleanupSequence = persister.nextSequence()
        var deleted = false
        val cleanup = async(Dispatchers.Default) {
            persister.persistAndDeleteSource(
                cleanupSequence, listOf(cleared), cleared.id,
            ) { deleted = true }
        }
        delay(150)
        val cancelledSequence = persister.nextSequence()
        val cancelled = async(Dispatchers.Default) {
            persister.persist(cancelledSequence, listOf(withSource))
        }
        // 与 WenwenApp 可等待保存同口径：任务在真正调用保存
        // 之前被取消时由调用方放弃序号，等锁时被取消由
        // persist 内部解除，两条路径都不留 pending。
        cancelled.invokeOnCompletion { cause ->
            if (cause is kotlinx.coroutines.CancellationException) {
                persister.abandonSequence(cancelledSequence)
            }
        }
        delay(150)
        cancelled.cancel()
        withTimeout(2_000) { cancelled.join() }
        assertTrue(cancelled.isCancelled)
        releaseSave.countDown()
        assertTrue(blocker.await())
        assertEquals(SourceCleanupResult.DELETED, cleanup.await())
        assertTrue(deleted)
        val onDisk = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals("3".repeat(64), onDisk.photoHash)
        assertNull(onDisk.sourceUri)
    }

    @Test fun importGateRequiresPersistedShotSourceReference() = runBlocking {
        val dir = temp.newFolder("intake-import-source-gate")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-7.jpg"
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        val cleared = withSource.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            photoHash = "4".repeat(64), sourceUri = null,
        )
        // 实际落盘快照含这一件且 sourceUri 对上，才许导入。
        assertTrue(
            persister.persistAndConfirmSourceReference(
                persister.nextSequence(), listOf(withSource),
                withSource.id, cameraUri,
            ),
        )
        val persisted = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals(cameraUri, persisted.sourceUri)
        assertEquals(cameraUri, persisted.retrySourceUri)
        // 更新快照已移除这一件并先落盘：旧序号 persist 语义
        // 仍是成功，但带 shot 校验的门禁返回 false，导入不
        // 开始，杀进程后不会出现无恢复引用却已导入一半。
        val staleSequence = persister.nextSequence()
        val removedSequence = persister.nextSequence()
        assertTrue(persister.persist(removedSequence, emptyList()))
        var importCalls = 0
        val stopped = importAfterSourcePersisted(
            persistSourceDraft = {
                persister.persistAndConfirmSourceReference(
                    staleSequence, listOf(withSource),
                    withSource.id, cameraUri,
                )
            },
            onPersistFailed = { },
        ) {
            importCalls++
            "imported"
        }
        assertNull(stopped)
        assertEquals(0, importCalls)
        assertTrue(FileIntakeQueueStore(dir).loadDraft().isEmpty())
        // 更新快照已清掉 sourceUri 并先落盘：同样不许导入。
        val staleClearedSequence = persister.nextSequence()
        val clearedSequence = persister.nextSequence()
        assertTrue(persister.persist(clearedSequence, listOf(cleared)))
        assertFalse(
            persister.persistAndConfirmSourceReference(
                staleClearedSequence, listOf(withSource),
                withSource.id, cameraUri,
            ),
        )
        assertNull(FileIntakeQueueStore(dir).loadDraft().single().sourceUri)
        // 落盘的来源与待导入来源对不上、保存失败，都不许导入。
        val otherUri = "content://com.wenwen.wardrobe.fileprovider/camera/other.jpg"
        assertFalse(
            persister.persistAndConfirmSourceReference(
                persister.nextSequence(),
                listOf(withSource.copy(sourceUri = otherUri)),
                withSource.id, cameraUri,
            ),
        )
        val failingPersister = IntakeDraftPersister {
            throw IllegalStateException("模拟草稿保存失败")
        }
        assertFalse(
            failingPersister.persistAndConfirmSourceReference(
                failingPersister.nextSequence(), listOf(withSource),
                withSource.id, cameraUri,
            ),
        )
    }

    @Test fun cleanupChecksRetrySourceUriDerivedFromSourceUri() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-retry-source")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-8.jpg"
        // retrySourceUri 是派生字段不是独立持久化字段：
        // 无哈希时等于 sourceUri，有哈希时为 null；草稿编码
        // 只有 sourceUri 一个来源字段，往返后派生值不变。
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.FAILED,
            failureReason = "这张没处理成功，照片已保留，只重试这一件",
            sourceUri = cameraUri,
        )
        assertEquals(cameraUri, withSource.retrySourceUri)
        val encoded = IntakeCodec.encodeShot(withSource)
        // 13 字段：原 10 字段加质检警告、硬拦截标记与近似提示（#336/#337）。
        assertEquals(13, encoded.split(".").size)
        val decoded = IntakeCodec.decodeShot(encoded)
        assertEquals(cameraUri, decoded.sourceUri)
        assertEquals(cameraUri, decoded.retrySourceUri)
        val cleared = withSource.copy(
            status = ShotStatus.READY, confidence = 0.82f,
            failureReason = null, photoHash = "5".repeat(64), sourceUri = null,
        )
        // 落盘快照仍带恢复引用（sourceUri 与 retrySourceUri
        // 都指向相机缓存）：清理被拦，不删唯一原图。
        val cleanupSequence = persister.nextSequence()
        val restoredSequence = persister.nextSequence()
        assertTrue(persister.persist(restoredSequence, listOf(withSource)))
        var deleted = false
        val blocked = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blocked)
        assertFalse(deleted)
        assertEquals(
            cameraUri,
            FileIntakeQueueStore(dir).loadDraft().single().retrySourceUri,
        )
        // 有哈希时 retrySourceUri 为 null，但 sourceUri 还在
        // 落盘快照里：判定同时检查 sourceUri，同样不删，
        // 不留指向已删文件的引用。
        val withHashAndSource = cleared.copy(sourceUri = cameraUri)
        assertNull(withHashAndSource.retrySourceUri)
        val secondCleanupSequence = persister.nextSequence()
        val hashSequence = persister.nextSequence()
        assertTrue(persister.persist(hashSequence, listOf(withHashAndSource)))
        val blockedAgain = persister.persistAndDeleteSource(
            secondCleanupSequence, listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blockedAgain)
        assertFalse(deleted)
        assertEquals(
            cameraUri,
            FileIntakeQueueStore(dir).loadDraft().single().sourceUri,
        )
    }

    @Test fun blockedCleanupRepersistKeepsMemoryAndDiskConsistent() = runBlocking {
        val dir = temp.newFolder("intake-cleanup-repersist")
        val store = FileIntakeQueueStore(dir)
        val persister = IntakeDraftPersister { shots -> store.saveDraft(shots) }
        val cameraUri = "content://com.wenwen.wardrobe.fileprovider/camera/intake-9.jpg"
        val cleared = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.READY,
            confidence = 0.82f, photoHash = "6".repeat(64), sourceUri = null,
        )
        val restored = cleared.copy(sourceUri = cameraUri)
        // 清理被 pending 序号拦截、来源没删：调用方把来源
        // 引用恢复回内存并可等待地重新持久化（新序号更高），
        // pending 的旧快照之后到达只会被取代跳过，磁盘最终
        // 与内存一致都带来源引用，不出现内存有、磁盘无的分叉。
        val cleanupSequence = persister.nextSequence()
        val pendingSequence = persister.nextSequence()
        var deleted = false
        val blocked = persister.persistAndDeleteSource(
            cleanupSequence, listOf(cleared), cleared.id,
        ) { deleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, blocked)
        assertFalse(deleted)
        assertTrue(persister.persist(persister.nextSequence(), listOf(restored)))
        assertTrue(persister.persist(pendingSequence, listOf(cleared)))
        val onDisk = FileIntakeQueueStore(dir).loadDraft().single()
        assertEquals(restored, onDisk)
        assertEquals(cameraUri, onDisk.sourceUri)
        // 移除一件同理：清理被拦截后重新持久化当前内存
        // （这一件已移除），pending 的带来源旧快照之后到达
        // 不把已移除的件写回磁盘，重启不复活。
        val removeDir = temp.newFolder("intake-cleanup-repersist-remove")
        val removeStore = FileIntakeQueueStore(removeDir)
        val removePersister = IntakeDraftPersister { shots ->
            removeStore.saveDraft(shots)
        }
        val withSource = CapturedShot(
            id = "shot-cam", label = "第1件", status = ShotStatus.RECOGNIZING,
            sourceUri = cameraUri,
        )
        val removeCleanupSequence = removePersister.nextSequence()
        val removePendingSequence = removePersister.nextSequence()
        var removeDeleted = false
        val removeBlocked = removePersister.persistAndDeleteSource(
            removeCleanupSequence, emptyList(), withSource.id,
        ) { removeDeleted = true }
        assertEquals(SourceCleanupResult.SOURCE_STILL_REFERENCED, removeBlocked)
        assertFalse(removeDeleted)
        assertTrue(
            removePersister.persist(removePersister.nextSequence(), emptyList()),
        )
        assertTrue(
            removePersister.persist(removePendingSequence, listOf(withSource)),
        )
        assertTrue(FileIntakeQueueStore(removeDir).loadDraft().isEmpty())
    }

    @Test fun importStopsWhenInitialSourceDraftPersistFails() = runBlocking {
        var importCalls = 0
        var persistFailedCalls = 0
        // 初始带来源草稿没存上：不开始复制导入，留可重试状态明示，
        // 复制中途被回收后重启仍有来源引用可恢复的前提不被破坏。
        val stopped = importAfterSourcePersisted(
            persistSourceDraft = { false },
            onPersistFailed = { persistFailedCalls++ },
        ) {
            importCalls++
            "imported"
        }
        assertNull(stopped)
        assertEquals(0, importCalls)
        assertEquals(1, persistFailedCalls)
        // 草稿确认落盘后才导入，导入结果原样返回。
        val imported = importAfterSourcePersisted(
            persistSourceDraft = { true },
            onPersistFailed = { persistFailedCalls++ },
        ) {
            importCalls++
            "imported"
        }
        assertEquals("imported", imported)
        assertEquals(1, importCalls)
        assertEquals(1, persistFailedCalls)
    }

    @Test fun concurrentQueueEditsDoNotLoseUpdates() = runBlocking {
        val dir = temp.newFolder("intake-queue-atomic-edit")
        val store = FileIntakeQueueStore(dir)
        val service = IntakeService(FakeItemRepository(), store)
        store.savePending(listOf(pending(id = "pending-base")))
        // 两个编辑并发读改写：原子编辑在 service 互斥内串行，
        // 后一个以落盘最新队列为准，两件都保留不丢更新。
        // transform 内停顿放大锁外读改写的交错窗口。
        val edits = listOf("pending-a", "pending-b").map { id ->
            async(Dispatchers.Default) {
                service.editQueue { latest ->
                    Thread.sleep(50)
                    latest + pending(id = id)
                }
            }
        }
        edits.awaitAll()
        assertEquals(
            setOf("pending-base", "pending-a", "pending-b"),
            service.loadQueue().map { it.id }.toSet(),
        )
        assertEquals(3, FileIntakeQueueStore(dir).loadPending().size)
    }

    @Test fun restoreBarrierHoldsInputUntilMergedPersistCompletes() = runBlocking {
        val buffer = IntakeRestoreBuffer<String>()
        assertTrue(buffer.offer("camera-result"))
        val order = mutableListOf<String>()
        val gate = CompletableDeferred<Boolean>()
        val draining = async {
            buffer.drainAfterPersist(
                persistMerged = {
                    order += "persist-start"
                    val ok = gate.await()
                    order += "persist-done"
                    ok
                },
                handle = { order += "handle-$it" },
            )
        }
        delay(50)
        // 合并保存未完成：暂存输入不放行，期间新输入继续暂存。
        assertEquals(listOf("persist-start"), order)
        assertTrue(buffer.offer("album-result"))
        gate.complete(true)
        assertTrue(draining.await())
        assertEquals(
            listOf(
                "persist-start", "persist-done",
                "handle-camera-result", "handle-album-result",
            ),
            order,
        )
        assertFalse(buffer.offer("late-result"))
    }

    @Test fun restoreBarrierDrainsAfterPersistFailureSoInputNotStuck() = runBlocking {
        val buffer = IntakeRestoreBuffer<String>()
        assertTrue(buffer.offer("camera-result"))
        val handled = mutableListOf<String>()
        // 合并保存失败已明示时仍在保存完成之后放行，后续保存整表重试，
        // 暂存输入不永久堵在门禁里；顺序仍是先保存后放行。
        val persisted = buffer.drainAfterPersist(
            persistMerged = { false },
            handle = { handled += it },
        )
        assertFalse(persisted)
        assertEquals(listOf("camera-result"), handled)
        assertTrue(buffer.restored)
    }

    /** 故障注入存储：指定保存动作抛错一次，其余走真文件存储。 */
    private fun flakyStore(
        real: FileIntakeQueueStore,
        failSavePending: () -> Boolean = { false },
        failCommittedState: () -> Boolean = { false },
    ): IntakeQueueStore = object : IntakeQueueStore {
        override fun loadPending() = real.loadPending()
        override fun savePending(items: List<PendingItem>) {
            if (failSavePending()) throw IllegalStateException("模拟队列保存失败")
            real.savePending(items)
        }
        override fun loadDraft() = real.loadDraft()
        override fun saveDraft(shots: List<CapturedShot>) = real.saveDraft(shots)
        override fun loadCommitStates() = real.loadCommitStates()
        override fun saveCommitStates(states: Map<String, ShotCommitState>) {
            if (states.values.any { it == ShotCommitState.COMMITTED } &&
                failCommittedState()
            ) {
                throw IllegalStateException("模拟提交状态保存失败")
            }
            real.saveCommitStates(states)
        }
    }

    private fun highAndLowShots(): List<CapturedShot> {
        val highItem = pending(id = "pending-s1", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-s2", hash = "d".repeat(64))
        return listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = highItem.photoHash, recognition = highItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
        )
    }

    @Test fun queueSavedButCommittedStateSaveFailsRestartDoesNotRevive() = runBlocking {
        val repo = FakeItemRepository()
        val dir = temp.newFolder("intake-committed-save-fail")
        val realStore = FileIntakeQueueStore(dir)
        var failCommitted = true
        val service = IntakeService(
            repo,
            flakyStore(realStore, failCommittedState = {
                val fail = failCommitted
                failCommitted = false
                fail
            }),
        )
        val shots = highAndLowShots()
        realStore.saveDraft(shots)
        // 队列写成功、登记 COMMITTED 失败/中断：提交抛错，登记停在
        // COMMITTING，但两件都已入队、Room 还没有行。
        assertThrows(IllegalStateException::class.java) {
            runBlocking { service.commitSummary(shots) }
        }
        assertTrue(repo.items.value.isEmpty())
        assertEquals(
            listOf("pending-s1", "pending-s2"),
            realStore.loadPending().map { it.id },
        )
        assertEquals(ShotCommitState.COMMITTING, realStore.loadCommitStates()["s1"])
        assertEquals(ShotCommitState.COMMITTING, realStore.loadCommitStates()["s2"])
        // 重启对账：已分流草稿全部剔除并补登记 COMMITTED。
        val store2 = FileIntakeQueueStore(dir)
        val service2 = IntakeService(repo, store2)
        assertTrue(service2.reconcileDraft(store2.loadDraft()).isEmpty())
        assertEquals(ShotCommitState.COMMITTED, store2.loadCommitStates()["s1"])
        assertEquals(ShotCommitState.COMMITTED, store2.loadCommitStates()["s2"])
        // 总览确认高置信件后纠正改名，再确认低置信件，旧草稿重提交
        // 不复活队列、不覆盖纠正结果。
        val savedHigh = service2.confirmPending(
            store2.loadPending().first { it.id == "pending-s1" },
        )
        val correction = shots[0].recognition!!.copy(
            name = "纠正后开衫", itemId = savedHigh.id,
        )
        service2.enqueueCorrection(correction)
        service2.confirmPending(store2.loadPending().first { it.id == correction.id })
        service2.confirmPending(store2.loadPending().single())
        val itemsBefore = repo.items.value
        val upsertsBefore = repo.upsertCount
        service2.commitSummary(shots)
        assertEquals(itemsBefore, repo.items.value)
        assertEquals(upsertsBefore, repo.upsertCount)
        assertEquals(
            "纠正后开衫",
            repo.items.value.first { it.id == savedHigh.id }.name,
        )
        assertTrue(store2.loadPending().isEmpty())
    }

    @Test fun legacyDirectImportInterruptedDoesNotDuplicateOnResubmit() = runBlocking {
        val repo = FakeItemRepository()
        val dir = temp.newFolder("intake-legacy-direct")
        val store = FileIntakeQueueStore(dir)
        val service = IntakeService(repo, store)
        val shots = highAndLowShots()
        // 旧版直入库已写 Room、登记落定前被杀：高置信件已在衣橱，
        // 登记停在 COMMITTING，低置信件还没进队列。
        repo.upsertItem(
            shots[0].recognition!!.toWardrobeItem()!!.copy(id = "item-s1"),
        )
        store.saveDraft(shots)
        store.saveCommitStates(
            mapOf(
                "s1" to ShotCommitState.COMMITTING,
                "s2" to ShotCommitState.COMMITTING,
            ),
        )
        // 重启对账：旧直入库件凭 Room 证据剔除，低置信件保留续提交。
        val kept = service.reconcileDraft(store.loadDraft())
        assertEquals(listOf("s2"), kept.map { it.id })
        // 旧整表草稿重提交：已入库件不补队列造重复，低置信只入队一次。
        val result = service.commitSummary(shots)
        assertEquals(listOf("s2"), result.pending.map { it.id })
        assertEquals(1, repo.upsertCount)
        assertEquals(listOf("pending-s2"), store.loadPending().map { it.id })
        assertEquals(ShotCommitState.COMMITTED, store.loadCommitStates()["s1"])
        assertEquals(ShotCommitState.COMMITTED, store.loadCommitStates()["s2"])
    }

    @Test fun concurrentCommitSummarySerializedInsideService() = runBlocking {
        val backing = FakeItemRepository()
        var activeUpserts = 0
        var maxActiveUpserts = 0
        val slowRepo = object : ItemRepository {
            override fun observeItems() = backing.observeItems()
            override suspend fun getItem(id: String) = backing.getItem(id)
            override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
                activeUpserts++
                maxActiveUpserts = maxOf(maxActiveUpserts, activeUpserts)
                delay(80)
                val saved = backing.upsertItem(item)
                activeUpserts--
                return saved
            }
            override suspend fun deleteItem(id: String) = backing.deleteItem(id)
            override suspend fun restoreItem(id: String) = backing.restoreItem(id)
        }
        val store = FileIntakeQueueStore(temp.newFolder("intake-concurrent"))
        val service = IntakeService(slowRepo, store)
        val shots = highAndLowShots()
        // 两个入口并发提交同一批：service 内串行，不靠宿主持锁，
        // 不写 Room、不重复排队。
        val first = async { service.commitSummary(shots) }
        val second = async { service.commitSummary(shots) }
        first.await()
        second.await()
        assertEquals(0, maxActiveUpserts)
        assertTrue(backing.items.value.isEmpty())
        assertEquals(0, backing.upsertCount)
        assertEquals(
            listOf("pending-s1", "pending-s2"),
            store.loadPending().map { it.id },
        )
    }
}
