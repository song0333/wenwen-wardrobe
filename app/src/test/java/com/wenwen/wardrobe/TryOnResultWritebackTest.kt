package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.data.photo.TierEncoder
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueueController
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import com.wenwen.wardrobe.ui.tryon.TryOnResultWriteback
import com.wenwen.wardrobe.ui.tryon.TryOnWritebackResult
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 导入试穿结果回写 tryOnPhotoHash（Issue #309）：挂上、已保存未挂上、
 * 失败保留重试三口径分开，已删行不复活，旧请求无快照不猜。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnResultWritebackTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val bytes = "fake-tryon-result".toByteArray()

    private class FakeOutfitRepository(
        initial: List<Outfit> = emptyList(),
    ) : OutfitRepository {
        val rows = initial.associateBy { it.id }.toMutableMap()

        override fun observeOutfits(): Flow<List<Outfit>> =
            flowOf(rows.values.filter { it.deletedAt == null })

        override fun observeFavoriteOutfits(): Flow<List<Outfit>> =
            flowOf(rows.values.filter { it.deletedAt == null && it.isFavorite })

        override fun observeLikedOutfits(): Flow<List<Outfit>> =
            flowOf(rows.values.filter { it.deletedAt == null && it.isLiked })

        override suspend fun getOutfit(id: String): Outfit? =
            rows[id]?.takeIf { it.deletedAt == null }

        override suspend fun getOutfitIncludingDeleted(id: String): Outfit? = rows[id]

        override suspend fun upsertOutfit(outfit: Outfit): Outfit {
            check(rows[outfit.id]?.deletedAt == null) { "搭配已删除，不能再更新" }
            val existing = rows[outfit.id]
            val saved = outfit.copy(
                isFavorite = existing?.isFavorite ?: outfit.isFavorite,
                isLiked = existing?.isLiked ?: outfit.isLiked,
            )
            rows[saved.id] = saved
            return saved
        }

        override suspend fun deleteOutfit(id: String) {
            rows[id]?.let { rows[id] = it.copy(deletedAt = 1L) }
        }

        override suspend fun updateFavorite(id: String, value: Boolean): Outfit? =
            getOutfit(id)?.let { upsertOutfit(it.copy(isFavorite = value)) }

        override suspend fun updateLiked(id: String, value: Boolean): Outfit? =
            getOutfit(id)?.let { upsertOutfit(it.copy(isLiked = value)) }
    }

    private fun photoStore(dir: File, fail: Boolean = false) = PhotoStore(
        File(dir, "photos"),
        TierEncoder { source, tier ->
            if (fail) throw IllegalStateException("encode failed")
            "webp-${tier.suffix}-${source.size}".toByteArray()
        },
    )

    private fun writeback(
        repository: FakeOutfitRepository,
        store: PhotoStore?,
        realItemIds: Set<String>? = setOf("item-1", "item-2"),
    ) = TryOnResultWriteback(
        outfitRepository = { repository },
        photoStore = { store },
        realItemIds = { realItemIds },
        mutex = Mutex(),
    )

    @Test fun existingOutfitLinkedAndMainOnlyStored() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository(
            listOf(
                Outfit(
                    id = "outfit-1", name = "通勤一套",
                    itemIds = listOf("item-1", "item-2"), isFavorite = true,
                ),
            ),
        )
        val store = photoStore(dir)
        val result = writeback(repository, store)
            .writeback("outfit-1", listOf("item-1", "item-2"), bytes)
        assertTrue(result is TryOnWritebackResult.Linked)
        val hash = (result as TryOnWritebackResult.Linked).photoHash
        assertEquals(hash, repository.rows["outfit-1"]!!.tryOnPhotoHash)
        // 只改哈希：收藏标记与名称不动。
        assertTrue(repository.rows["outfit-1"]!!.isFavorite)
        assertEquals("通勤一套", repository.rows["outfit-1"]!!.name)
        // 只落 MAIN 档，LIST/THUMB 不多存。
        assertTrue(store.resolve(hash, PhotoTier.MAIN).isFile)
        assertFalse(store.resolve(hash, PhotoTier.LIST).exists())
        assertFalse(store.resolve(hash, PhotoTier.THUMB).exists())
    }

    @Test fun absentOutfitCreatedFromItemSnapshot() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository()
        val result = writeback(repository, photoStore(dir))
            .writeback("recommended-item-1-item-2", listOf("item-1", "item-2"), bytes)
        assertTrue(result is TryOnWritebackResult.Linked)
        val created = repository.rows["recommended-item-1-item-2"]!!
        assertEquals(listOf("item-1", "item-2"), created.itemIds)
        assertEquals(
            (result as TryOnWritebackResult.Linked).photoHash,
            created.tryOnPhotoHash,
        )
    }

    @Test fun sameItemSetLinksExistingRowInsteadOfCreating() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository(
            listOf(Outfit(id = "saved-1", name = "已存", itemIds = listOf("item-2", "item-1"))),
        )
        val result = writeback(repository, photoStore(dir))
            .writeback("recommended-item-1-item-2", listOf("item-1", "item-2"), bytes)
        assertTrue(result is TryOnWritebackResult.Linked)
        assertEquals(1, repository.rows.size)
        assertTrue(repository.rows["saved-1"]!!.tryOnPhotoHash != null)
    }

    @Test fun idMatchWinsOverEarlierSameItemSetRow() = runBlocking {
        val dir = tempFolder.newFolder()
        // 同单品集合行排在前面、请求 id 行排在后面：必须挂 id 行，
        // 不能被先命中的同集合行抢走（终审 P1 回归）。
        val repository = FakeOutfitRepository(
            listOf(
                Outfit(id = "saved-other", name = "同集合", itemIds = listOf("item-2", "item-1")),
                Outfit(id = "outfit-1", name = "请求套", itemIds = listOf("item-1", "item-2")),
            ),
        )
        val result = writeback(repository, photoStore(dir))
            .writeback("outfit-1", listOf("item-1", "item-2"), bytes)
        assertTrue(result is TryOnWritebackResult.Linked)
        val hash = (result as TryOnWritebackResult.Linked).photoHash
        assertEquals(hash, repository.rows["outfit-1"]!!.tryOnPhotoHash)
        assertEquals(null, repository.rows["saved-other"]!!.tryOnPhotoHash)
    }

    @Test fun legacyRequestWithoutSnapshotSavedNotLinked() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository()
        val result = writeback(repository, photoStore(dir))
            .writeback("outfit-legacy", emptyList(), bytes)
        assertTrue(result is TryOnWritebackResult.SavedNotLinked)
        assertTrue(repository.rows.isEmpty())
    }

    @Test fun itemNoLongerInWardrobeSavedNotLinked() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository()
        val result = writeback(repository, photoStore(dir))
            .writeback("outfit-1", listOf("item-1", "item-gone"), bytes)
        assertTrue(result is TryOnWritebackResult.SavedNotLinked)
        assertTrue(repository.rows.isEmpty())
    }

    @Test fun deletedOutfitNotRevived() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository(
            listOf(
                Outfit(
                    id = "outfit-1", name = "已删",
                    itemIds = listOf("item-1"), deletedAt = 5L,
                ),
            ),
        )
        val result = writeback(repository, photoStore(dir))
            .writeback("outfit-1", listOf("item-1"), bytes)
        assertTrue(result is TryOnWritebackResult.SavedNotLinked)
        assertEquals(5L, repository.rows["outfit-1"]!!.deletedAt)
        assertNull(repository.rows["outfit-1"]!!.tryOnPhotoHash)
    }

    @Test fun photoStoreFailureIsFailedNotSaved() = runBlocking {
        val dir = tempFolder.newFolder()
        val repository = FakeOutfitRepository(
            listOf(Outfit(id = "outfit-1", name = "一套", itemIds = listOf("item-1"))),
        )
        val result = writeback(repository, photoStore(dir, fail = true))
            .writeback("outfit-1", listOf("item-1"), bytes)
        assertTrue(result is TryOnWritebackResult.Failed)
        assertNull(repository.rows["outfit-1"]!!.tryOnPhotoHash)
    }

    @Test fun manualImportWritebackFailureKeepsPendingForRetry() {
        val dir = tempFolder.newFolder()
        val controller = TryOnManualQueueController(
            TryOnQueueStore(dir),
            resultWriteback = { _, _, _ ->
                TryOnWritebackResult.Failed("试穿图已保存，但没挂到搭配上，可以再试一次。")
            },
        )
        val created = controller.createRequest(
            "outfit-1", listOf("羊绒大衣"), 1_800_000_000_000L,
            itemIds = listOf("item-1"),
        )
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val outcome = controller.importResult("${created.id}-result.webp", "webp") {
            ByteArrayInputStream(png)
        }
        assertTrue(outcome is TryOnManualQueueController.ImportOutcome.Rejected)
        assertEquals(TryOnRequestStatus.PENDING, controller.requests()[0].status)
    }

    @Test fun manualImportLinkedCarriesWritebackAndItemIds() {
        val dir = tempFolder.newFolder()
        var seenItemIds: List<String>? = null
        val controller = TryOnManualQueueController(
            TryOnQueueStore(dir),
            resultWriteback = { _, itemIds, _ ->
                seenItemIds = itemIds
                TryOnWritebackResult.Linked("a".repeat(64))
            },
        )
        val created = controller.createRequest(
            "outfit-1", listOf("羊绒大衣"), 1_800_000_000_000L,
            itemIds = listOf("item-1"),
        )
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )
        val outcome = controller.importResult("${created.id}-result.webp", "webp") {
            ByteArrayInputStream(png)
        }
        assertTrue(outcome is TryOnManualQueueController.ImportOutcome.Done)
        outcome as TryOnManualQueueController.ImportOutcome.Done
        assertTrue(outcome.writeback is TryOnWritebackResult.Linked)
        assertEquals(listOf("item-1"), seenItemIds)
        assertEquals(TryOnRequestStatus.DONE, controller.requests()[0].status)
    }

    @Test fun queueStoreItemIdsRoundTripAndLegacyLineLoads() {
        val dir = tempFolder.newFolder()
        val store = TryOnQueueStore(dir)
        store.upsert(
            TryOnRequest(
                id = "tryon-aaaa0001", createdAtMillis = 1L,
                outfitId = "outfit-1", itemNames = listOf("大衣"),
                itemIds = listOf("item-1", "item-2"),
            ),
        )
        assertEquals(listOf("item-1", "item-2"), TryOnQueueStore(dir).load()[0].itemIds)
        // 旧记录没有 itemIds 字段，照常读出且为空表。
        val queueFile = File(dir, "tryon-queue/requests.jsonl")
        queueFile.appendText(
            """{"id":"tryon-bbbb0002","createdAtMillis":2,"outfitId":"outfit-2",""" +
                """"itemNames":["针织"],"status":"pending","resultPath":null,""" +
                """"failureReason":null}""" + "\n",
        )
        val loaded = TryOnQueueStore(dir).load()
        assertEquals(2, loaded.size)
        assertEquals(emptyList<String>(), loaded.first { it.id == "tryon-bbbb0002" }.itemIds)
    }
}
