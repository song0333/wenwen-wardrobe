package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.photo.ImportedPhoto
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeCodec
import com.wenwen.wardrobe.ui.flowimport.IntakeRestoreBuffer
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.ShotCommitState
import com.wenwen.wardrobe.ui.flowimport.mergeDraftShots
import com.wenwen.wardrobe.ui.flowimport.MockClothingRecognizer
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import com.wenwen.wardrobe.ui.flowimport.toWardrobeItem
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 线 C 录入管线：模拟识别、汇总分流、队列落盘、确认写库与失败保留。 */
class IntakePipelineTest {
    @get:Rule val temp = TemporaryFolder()

    private class FakeItemRepository : ItemRepository {
        val items = MutableStateFlow<List<WardrobeItem>>(emptyList())
        var failNextUpsert = false
        override fun observeItems(): Flow<List<WardrobeItem>> = items
        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id }

        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            if (failNextUpsert) {
                failNextUpsert = false
                throw IllegalStateException("模拟写库失败")
            }
            val saved = item.copy(id = item.id.ifBlank { "item-${items.value.size + 1}" })
            items.value = items.value.filterNot { it.id == saved.id } + saved
            return saved
        }

        override suspend fun deleteItem(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun restoreItem(id: String) = Unit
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
        status = ItemStatus.WEARABLE,
        uncertainFields = setOf(PendingField.SEASON),
        photoHash = hash,
        photoPath = "/tmp/list.webp",
        lowConfidenceReason = "演示识别置信度 82%，季节拿不准，请核对",
        isDemoRecognition = true,
        itemId = itemId,
        colorName = "米白",
        colorHex = "#E8DFD2",
        tags = listOf("针织"),
    )

    @Test fun mockRecognizerIsDeterministicDemoAndRequiredAtMostThree() = runBlocking {
        val recognizer = MockClothingRecognizer()
        val hash = "0123456789abcdef".repeat(4)
        val first = recognizer.recognize(photo(hash), CaptureSource.ALBUM)
        val second = recognizer.recognize(photo(hash), CaptureSource.ALBUM)
        assertEquals(first, second)
        assertTrue(first.pending.isDemoRecognition)
        assertTrue(first.pending.aiLine.startsWith("演示识别"))
        assertTrue(first.pending.canConfirm)
        assertEquals(3, PendingField.entries.size)
        assertTrue(first.pending.tags.size <= 3)
        assertEquals(hash, first.pending.photoHash)
        if (first.confidence < 0.90f) {
            assertNotNull(first.pending.lowConfidenceReason)
            assertTrue(first.pending.uncertainFields.isNotEmpty())
        } else {
            assertNull(first.pending.lowConfidenceReason)
        }
        // 哈希不同结果可不同；遍历一批哈希应同时出现直入库与待确认分流。
        val confidences = (0 until 40).map { i ->
            recognizer.recognize(photo("%064x".format(i * 2654435761L)), CaptureSource.BURST)
                .confidence
        }
        assertTrue(confidences.any { it >= 0.90f })
        assertTrue(confidences.any { it < 0.90f })
    }

    @Test fun outfitSplitMockDoesNotClaimRealSplit() = runBlocking {
        val outcome = MockClothingRecognizer()
            .recognize(photo("b".repeat(64)), CaptureSource.OUTFIT_SPLIT)
        assertTrue(outcome.pending.aiLine.contains("穿搭拆分未接真 AI"))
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

    @Test fun commitSplitsDirectPendingFailedAndPersistsQueue() = runBlocking {
        val repo = FakeItemRepository()
        val store = FileIntakeQueueStore(temp.newFolder("intake2"))
        val service = IntakeService(repo, store)
        val directItem = pending(id = "pending-direct", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-low", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = directItem.photoHash, recognition = directItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
            CapturedShot("s3", "第3件", ShotStatus.FAILED, null, "照片没存上"),
        )
        val result = service.commitSummary(shots)
        assertEquals(1, result.directImported.size)
        assertEquals(1, result.pending.size)
        assertEquals(1, result.failed.size)
        assertEquals(1, repo.items.value.size)
        assertEquals(directItem.photoHash, repo.items.value.single().photoHash)
        assertEquals(listOf(lowItem), store.loadPending())
        // 同一 shot 带着已生成的单品 id 重试提交，不重复建行、不重复排队。
        val again = service.commitSummary(
            result.directImported + result.pending + result.failed,
        )
        assertEquals(1, again.directImported.size)
        assertEquals(1, repo.items.value.size)
        assertEquals(1, store.loadPending().size)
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
        assertEquals(2, result.directImported.size)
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

    @Test fun commitQueueSaveFailureRetryDoesNotDuplicateDirectImport() = runBlocking {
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
        val item = pending(id = "pending-direct", hash = "f".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = item.photoHash, recognition = item,
            ),
        )
        assertThrows(IllegalStateException::class.java) {
            runBlocking { service.commitSummary(shots) }
        }
        assertEquals(1, repo.items.value.size)
        // 原草稿重试（没有拿到上次生成的 id）仍不重复建行。
        val retry = service.commitSummary(shots)
        assertEquals(1, retry.directImported.size)
        assertEquals(1, repo.items.value.size)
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
        val directItem = pending(id = "pending-s1", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-s2", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = directItem.photoHash, recognition = directItem,
            ),
            CapturedShot(
                "s2", "第2件", ShotStatus.READY, 0.82f,
                photoHash = lowItem.photoHash, recognition = lowItem,
            ),
        )
        store.saveDraft(shots)
        val result = service.commitSummary(shots)
        // 队列已保存、草稿清理前中断：草稿文件仍是提交前整表。
        assertEquals(shots.map { it.id }, store.loadDraft().map { it.id })
        // 重启对账：已分流草稿不再成为可提交输入。
        val store2 = FileIntakeQueueStore(dir)
        val service2 = IntakeService(repo, store2)
        assertTrue(service2.reconcileDraft(store2.loadDraft()).isEmpty())
        // 用户纠正直入库件并确认，再确认低置信件。
        val correction = result.directImported.single().recognition!!.copy(
            name = "纠正后开衫",
            itemId = result.directImported.single().itemId,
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
        val directItem = pending(id = "pending-s1", hash = "c".repeat(64))
        val lowItem = pending(id = "pending-s2", hash = "d".repeat(64))
        val shots = listOf(
            CapturedShot(
                "s1", "第1件", ShotStatus.READY, 0.96f,
                photoHash = directItem.photoHash, recognition = directItem,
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
        assertEquals(1, result.directImported.size)
        assertEquals(1, result.pending.size)
        assertEquals(1, repo.items.value.size)
        assertEquals(listOf(lowItem), store.loadPending())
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
        assertNull(pending().copy(status = null).toWardrobeItem())
        assertNull(pending().copy(photoHash = null).toWardrobeItem())
    }
}
