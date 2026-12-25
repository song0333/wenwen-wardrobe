package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.IntakeItemEntity
import com.wenwen.wardrobe.data.local.IntakeJobEntity
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.data.repository.RoomIntakeRepository
import com.wenwen.wardrobe.data.repository.RoomItemPhotoRepository
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.domain.intake.IntakePipelineException
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Issue #561（B2A）：repository/local 边界契约补分支。
 * 真 Room 内存库，不 mock DAO；断言结果、库中副作用与失败文案。
 * 主流程对应：录入（intake 队列）、搭配（outfit 标记）、心动收藏、穿了记录、备份恢复的数据底座。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryBranch561Test {

    private lateinit var db: WardrobeDatabase
    private var now = 1_700_000_000_000L
    private val clock = { now }
    private lateinit var items: RoomItemRepository
    private lateinit var outfits: RoomOutfitRepository
    private lateinit var wears: RoomWearRecordRepository
    private lateinit var photos: RoomItemPhotoRepository
    private lateinit var intake: RoomIntakeRepository
    private var idSeq = 0

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        items = RoomItemRepository(db, clock)
        outfits = RoomOutfitRepository(db, clock)
        wears = RoomWearRecordRepository(db, clock)
        photos = RoomItemPhotoRepository(db, clock)
        intake = RoomIntakeRepository(db, clock) { "gen-${++idSeq}" }
    }

    @After fun tearDown() = db.close()

    private fun item(
        id: String = "",
        hash: String = "cover.webp",
        photos: List<ItemPhoto> = emptyList(),
    ) = WardrobeItem(
        id = id, name = "白色上衣", category = Category.TOP,
        seasons = listOf(Season.SPRING), photoHash = hash, photos = photos,
    )

    private fun photo(
        id: String = "",
        itemId: String = "",
        hash: String,
        cover: Boolean = false,
        createdAt: Long = 0L,
    ) = ItemPhoto(
        id = id, itemId = itemId, photoHash = hash, isCover = cover,
        createdAt = createdAt,
    )

    private suspend fun expectThrows(messagePart: String, block: suspend () -> Unit) {
        try {
            block()
            fail("expected throw containing '$messagePart'")
        } catch (e: Exception) {
            assertTrue(
                "message '${e.message}' should contain '$messagePart'",
                (e.message ?: "").contains(messagePart),
            )
        }
    }

    // ---- 单品与封面同步 ----

    @Test fun itemUpsertIdentityAndDeletedGuard() = runBlocking {
        val saved = items.upsertItem(item())
        assertTrue(saved.id.isNotBlank())
        assertEquals(now, saved.createdAt)
        assertEquals(now, saved.updatedAt)
        // 空照片组自动补封面行，哈希等于封面缓存。
        val rows = photos.getPhotos(saved.id)
        assertEquals(1, rows.size)
        assertTrue(rows.single().isCover)
        assertEquals("cover.webp", rows.single().photoHash)

        now += 1000
        val updated = items.upsertItem(saved.copy(name = "改名上衣", createdAt = 1L))
        assertEquals(saved.createdAt, updated.createdAt)
        assertEquals(now, updated.updatedAt)
        assertEquals("改名上衣", items.getItem(saved.id)?.name)
        assertEquals(1, items.observeItems().first().size)

        items.deleteItem(saved.id)
        assertNull(items.getItem(saved.id))
        expectThrows("单品已删除") { items.upsertItem(updated) }
        items.restoreItem(saved.id)
        assertEquals("改名上衣", items.getItem(saved.id)?.name)
        // 不存在 id 查询返回 null 不抛错。
        assertNull(items.getItem("missing"))
    }

    @Test fun itemPhotosSyncInvariants() = runBlocking {
        // 封面数不为一、哈希重复、照片属于他人：整组拒绝且不落库。
        expectThrows("恰好一张封面") {
            items.upsertItem(
                item(id = "i1", photos = listOf(photo(hash = "a", cover = true), photo(hash = "b", cover = true))),
            )
        }
        expectThrows("恰好一张封面") {
            items.upsertItem(item(id = "i1", photos = listOf(photo(hash = "a"))))
        }
        expectThrows("照片不能重复") {
            items.upsertItem(
                item(id = "i1", photos = listOf(photo(hash = "a", cover = true), photo(hash = "a"))),
            )
        }
        assertNull(items.getItem("i1"))

        val owner = items.upsertItem(
            item(id = "owner", hash = "a", photos = listOf(photo(id = "p-owner", hash = "a", cover = true))),
        )
        expectThrows("属于其他单品") {
            items.upsertItem(
                item(id = "thief", hash = "a", photos = listOf(photo(id = "p-owner", hash = "a", cover = true))),
            )
        }
        assertNull(items.getItem("thief"))

        // 正常整组：空 id 生成、createdAt 保留/补齐、排序重排、封面缓存同步。
        now += 5000
        val synced = items.upsertItem(
            owner.copy(
                photoHash = "stale.webp",
                photos = listOf(
                    photo(hash = "b", createdAt = 42L),
                    photo(id = "p-owner", hash = "a", cover = true),
                ),
            ),
        )
        val rows = photos.getPhotos("owner")
        assertEquals(listOf("b", "a"), rows.map { it.photoHash })
        assertEquals(listOf(1000, 2000), rows.map { it.sortOrder })
        assertEquals(42L, rows.first().createdAt)
        assertTrue(rows.first().id.isNotBlank())
        assertEquals("a", items.getItem("owner")?.photoHash)
        assertEquals(synced.id, "owner")

        // 整组缩减：被移除的照片软删，不再出现在照片组。
        items.upsertItem(
            owner.copy(photoHash = "a", photos = listOf(photo(id = "p-owner", hash = "a", cover = true))),
        )
        assertEquals(listOf("a"), photos.getPhotos("owner").map { it.photoHash })
    }

    @Test fun itemEmptyPhotosCoverRepairPaths() = runBlocking {
        val saved = items.upsertItem(item(id = "i1", hash = "a"))
        val coverRow = photos.getPhotos("i1").single()
        // 直接改库造无封面状态：封面行降级，再空组保存应按哈希找回封面。
        db.itemPhotoDao().upsert(
            com.wenwen.wardrobe.data.local.ItemPhotoEntity(
                id = coverRow.id, itemId = "i1", photoHash = "a", sortOrder = 1000,
                isCover = false, caption = null, kind = PhotoKind.UNKNOWN,
                createdAt = now, updatedAt = now, deletedAt = null,
                syncState = com.wenwen.wardrobe.domain.model.SyncState.SYNCED,
            ),
        )
        items.upsertItem(saved.copy(photos = emptyList()))
        assertTrue(photos.getPhotos("i1").single().isCover)

        // 无封面且哈希对不上任何行：第一行递补封面并同步缓存。
        db.itemPhotoDao().clearCover("i1", now)
        items.upsertItem(saved.copy(photoHash = "zzz", photos = emptyList()))
        val repaired = photos.getPhotos("i1").single()
        assertTrue(repaired.isCover)
        assertEquals("a", items.getItem("i1")?.photoHash)

        // 有封面但换了封面哈希且新哈希已有角度行：角度行升封面。
        photos.addPhotos("i1", listOf(photo(hash = "b")))
        items.upsertItem(items.getItem("i1")!!.copy(photoHash = "b", photos = emptyList()))
        val promoted = photos.getPhotos("i1")
        assertEquals("b", promoted.first { it.isCover }.photoHash)
        assertEquals(2, promoted.size)

        // 有封面换新哈希且无对应行：封面行改哈希，不新增行。
        items.upsertItem(items.getItem("i1")!!.copy(photoHash = "c", photos = emptyList()))
        val renamed = photos.getPhotos("i1")
        assertEquals(2, renamed.size)
        assertEquals("c", renamed.first { it.isCover }.photoHash)
    }

    // ---- 搭配与标记 ----

    @Test fun outfitMarkersAndDeletedGuards() = runBlocking {
        val saved = outfits.upsertOutfit(
            Outfit(name = "通勤套", itemIds = listOf("i1"), isFavorite = true),
        )
        assertTrue(saved.id.isNotBlank())
        assertTrue(saved.isFavorite)
        assertFalse(saved.isLiked)
        // 整体保存保留库中标记，旧快照不清标记。
        outfits.updateLiked(saved.id, true)
        val resaved = outfits.upsertOutfit(saved.copy(name = "改名套", isFavorite = false, isLiked = false))
        assertTrue(resaved.isFavorite)
        assertTrue(resaved.isLiked)
        assertEquals("改名套", outfits.getOutfit(saved.id)?.name)
        assertEquals(1, outfits.observeOutfits().first().size)
        assertEquals(1, outfits.observeFavoriteOutfits().first().size)
        assertEquals(1, outfits.observeLikedOutfits().first().size)

        // 标记更新返回更新后搭配；不存在返回 null。
        assertEquals(false, outfits.updateFavorite(saved.id, false)?.isFavorite)
        assertEquals(false, outfits.updateLiked(saved.id, false)?.isLiked)
        assertNull(outfits.updateFavorite("missing", true))
        assertNull(outfits.updateLiked("missing", true))
        assertEquals("tryon.webp", outfits.updateTryOnPhotoHash(saved.id, "tryon.webp")?.tryOnPhotoHash)
        assertNull(outfits.updateTryOnPhotoHash("missing", "x"))
        assertNull(outfits.getOutfit("missing"))
        assertNull(outfits.getOutfitIncludingDeleted("missing"))

        outfits.deleteOutfit(saved.id)
        assertNull(outfits.getOutfit(saved.id))
        assertEquals(saved.id, outfits.getOutfitIncludingDeleted(saved.id)?.id)
        assertNull(outfits.updateFavorite(saved.id, true))
        assertNull(outfits.updateTryOnPhotoHash(saved.id, "y"))
        expectThrows("搭配已删除") { outfits.upsertOutfit(resaved) }
    }

    // ---- 穿了记录 ----

    @Test fun wearRecordsBatchAtomicity() = runBlocking {
        items.upsertItem(item(id = "i1"))
        items.upsertItem(item(id = "i2"))
        val single = wears.addWearRecord(WearRecord(itemId = "i1", wornDate = 20000))
        assertTrue(single.id.isNotBlank())
        assertEquals(now, single.createdAt)
        val explicit = wears.addWearRecord(
            WearRecord(id = "w-fixed", itemId = "i2", outfitId = "o1", wornDate = 20001),
        )
        assertEquals("w-fixed", explicit.id)
        assertEquals(1, wears.observeWearRecords("i1").first().size)
        assertEquals(2, wears.observeAllWearRecords().first().size)

        expectThrows("不存在或已删除") {
            wears.addWearRecord(WearRecord(itemId = "ghost", wornDate = 20000))
        }
        // 整批任一失败整批回滚：合法那条也不落库。
        expectThrows("不存在或已删除") {
            wears.addWearRecords(
                listOf(
                    WearRecord(id = "w-batch-ok", itemId = "i1", wornDate = 20002),
                    WearRecord(itemId = "ghost", wornDate = 20002),
                ),
            )
        }
        assertEquals(2, wears.observeAllWearRecords().first().size)
        val batch = wears.addWearRecords(
            listOf(
                WearRecord(itemId = "i1", wornDate = 20003),
                WearRecord(itemId = "i2", wornDate = 20003),
            ),
        )
        assertEquals(2, batch.size)
        assertTrue(batch.all { it.id.isNotBlank() && it.createdAt == now })

        wears.deleteWearRecords(batch.map { it.id })
        assertEquals(2, wears.observeAllWearRecords().first().size)
        wears.deleteWearRecord(single.id)
        assertEquals(1, wears.observeAllWearRecords().first().size)
        // 已删除单品不能再记穿着。
        items.deleteItem("i2")
        expectThrows("不存在或已删除") {
            wears.addWearRecord(WearRecord(itemId = "i2", wornDate = 20004))
        }
    }

    // ---- 照片组仓库 ----

    @Test fun photoRepositoryGuardsAndCoverFlow() = runBlocking {
        items.upsertItem(item(id = "i1", hash = "a"))
        expectThrows("没有要添加") { photos.addPhotos("i1", emptyList()) }
        expectThrows("哈希不能为空") { photos.addPhotos("i1", listOf(photo(hash = " "))) }
        expectThrows("角度说明最长") {
            photos.addPhotos("i1", listOf(photo(hash = "b").copy(caption = "长".repeat(31))))
        }
        expectThrows("单品不存在") { photos.addPhotos("ghost", listOf(photo(hash = "b"))) }
        expectThrows("照片不能重复") { photos.addPhotos("i1", listOf(photo(hash = "a"))) }
        expectThrows("照片不能重复") {
            photos.addPhotos("i1", listOf(photo(hash = "b"), photo(hash = "b")))
        }
        val added = photos.addPhotos(
            "i1",
            listOf(photo(hash = "b"), photo(id = "p-c", hash = "c", createdAt = 7L)),
        )
        assertEquals(listOf("a", "b", "c"), added.map { it.photoHash })
        assertEquals("a", added.first { it.isCover }.photoHash)
        assertEquals(mapOf("i1" to 3), photos.observePhotoCounts().first())
        assertEquals(3, photos.observePhotos("i1").first().size)

        // 删非封面不递补；删封面递补下一张并同步缓存。
        val bRow = added.first { it.photoHash == "b" }
        val afterRemoveB = photos.removePhoto(bRow.id)
        assertEquals(listOf("a", "c"), afterRemoveB.map { it.photoHash })
        val aRow = afterRemoveB.first { it.photoHash == "a" }
        val afterRemoveCover = photos.removePhoto(aRow.id)
        assertEquals(listOf("c"), afterRemoveCover.map { it.photoHash })
        assertTrue(afterRemoveCover.single().isCover)
        assertEquals("c", items.getItem("i1")?.photoHash)
        expectThrows("最后一张") { photos.removePhoto(afterRemoveCover.single().id) }
        expectThrows("照片不存在") { photos.removePhoto("missing") }
        expectThrows("照片不存在") { photos.setCover("missing") }

        // 说明与种类：去空白、空存 null、超长与不存在拒绝。
        val captioned = photos.updateCaption("p-c", "  侧面  ", PhotoKind.FLAT)
        assertEquals("侧面", captioned.single().caption)
        assertEquals(PhotoKind.FLAT, captioned.single().kind)
        assertNull(photos.updateCaption("p-c", "   ", PhotoKind.UNKNOWN).single().caption)
        assertNull(photos.updateCaption("p-c", null, PhotoKind.UNKNOWN).single().caption)
        expectThrows("角度说明最长") {
            photos.updateCaption("p-c", "长".repeat(31), PhotoKind.FLAT)
        }
        expectThrows("照片不存在") { photos.updateCaption("missing", "x", PhotoKind.FLAT) }

        // 重排须含全部照片。
        photos.addPhotos("i1", listOf(photo(id = "p-d", hash = "d")))
        expectThrows("排序须包含全部") { photos.reorderPhotos("i1", listOf("p-c")) }
        expectThrows("排序须包含全部") { photos.reorderPhotos("i1", listOf("p-c", "p-x")) }
        val reordered = photos.reorderPhotos("i1", listOf("p-d", "p-c"))
        assertEquals(listOf("d", "c"), reordered.map { it.photoHash })
        val covered = photos.setCover("p-d")
        assertEquals("d", covered.first { it.isCover }.photoHash)
        assertEquals("d", items.getItem("i1")?.photoHash)
    }

    @Test fun photoRestoreAndReplaceCoverPaths() = runBlocking {
        items.upsertItem(item(id = "i1", hash = "a"))
        photos.addPhotos("i1", listOf(photo(id = "p-b", hash = "b")))
        val coverRow = photos.getPhotos("i1").first { it.isCover }
        val afterRemove = photos.removePhoto(coverRow.id)
        val promotedId = afterRemove.single().id
        // 撤销删封面：当前封面仍是递补者，封面身份一并恢复。
        val restored = photos.restorePhoto(coverRow, promotedId)
        assertTrue(restored.coverRestored)
        assertEquals("a", restored.photos.first { it.isCover }.photoHash)
        assertEquals("a", items.getItem("i1")?.photoHash)
        // 重复撤销幂等返回现状。
        val again = photos.restorePhoto(coverRow, promotedId)
        assertEquals(2, again.photos.size)
        assertTrue(again.coverRestored)

        // 用户改选封面后撤销：不抢回封面。
        val bRow = photos.getPhotos("i1").first { it.photoHash == "b" }
        photos.removePhoto(bRow.id)
        photos.addPhotos("i1", listOf(photo(id = "p-e", hash = "e")))
        photos.setCover("p-e")
        val notReclaimed = photos.restorePhoto(bRow, promotedCoverId = null)
        assertFalse(notReclaimed.coverRestored)
        assertEquals("e", notReclaimed.photos.first { it.isCover }.photoHash)

        expectThrows("照片不存在") {
            photos.restorePhoto(photo(id = "missing", itemId = "i1", hash = "z"), null)
        }
        expectThrows("不属于这件单品") {
            photos.restorePhoto(coverRow.copy(itemId = "other"), null)
        }
        // 同哈希已在组里时撤销被拦。
        val eRow = photos.getPhotos("i1").first { it.photoHash == "e" }
        photos.removePhoto(eRow.id)
        photos.addPhotos("i1", listOf(photo(hash = "e")))
        expectThrows("已经在照片组里") { photos.restorePhoto(eRow, null) }
        // 单品已删除先撤销单品。
        items.deleteItem("i1")
        expectThrows("先撤销删除单品") { photos.restorePhoto(eRow, null) }
        items.restoreItem("i1")

        // replaceCoverPhoto 各路径。
        expectThrows("哈希不能为空") { photos.replaceCoverPhoto("i1", " ") }
        expectThrows("单品不存在") { photos.replaceCoverPhoto("ghost", "x") }
        val dupCover = photos.replaceCoverPhoto("i1", "b")
        assertEquals("b", dupCover.first { it.isCover }.photoHash)
        val newCover = photos.replaceCoverPhoto("i1", "brand-new")
        assertEquals("brand-new", newCover.first { it.isCover }.photoHash)
        assertEquals("brand-new", items.getItem("i1")?.photoHash)
        // 无照片行单品直接建封面行。
        db.itemDao().upsert(
            item(id = "bare", hash = "bare.webp").toEntity(),
        )
        val bare = photos.replaceCoverPhoto("bare", "bare.webp")
        assertEquals(1, bare.size)
        assertTrue(bare.single().isCover)
        // addPhotos 到无图单品：第一张自动封面并同步缓存。
        db.itemDao().upsert(
            item(id = "bare2", hash = "old.webp").toEntity(),
        )
        val firstAdded = photos.addPhotos("bare2", listOf(photo(hash = "n1"), photo(hash = "n2")))
        assertEquals("n1", firstAdded.first { it.isCover }.photoHash)
        assertEquals("n1", items.getItem("bare2")?.photoHash)
    }

    // ---- 录入队列仓库 ----

    @Test fun intakeEnqueueDedupAndObserve() = runBlocking {
        assertTrue(intake.enqueue(CaptureSource.ALBUM, emptyList()).isFailure)
        val first = intake.enqueue(
            CaptureSource.BURST,
            listOf("h1", "h1", null, "h2"),
        ).getOrThrow()
        // 批内同哈希只建一行，null 哈希各建一行。
        assertEquals(4, first.itemIds.size)
        assertEquals(first.itemIds[0], first.itemIds[1])
        assertEquals(3, intake.observeItems(first.jobId).first().size)
        assertEquals(
            mapOf(IntakeItemStatus.QUEUED to 3),
            intake.observeStatusCounts(first.jobId).first(),
        )
        val job = intake.observeJob(first.jobId).first()
        assertEquals(3, job?.totalCount)
        assertEquals(0, job?.completedCount)
        assertNull(intake.observeJob("missing").first())

        // 跨批同哈希复用既有行，不重复建。
        val second = intake.enqueue(CaptureSource.ALBUM, listOf("h1", "h3")).getOrThrow()
        assertEquals(first.itemIds[0], second.itemIds[0])
        assertEquals(1, intake.observeItems(second.jobId).first().size)
    }

    @Test fun intakeTransitionsAndFailures() = runBlocking {
        val enq = intake.enqueue(CaptureSource.ALBUM, listOf("h1", "h2", "h3")).getOrThrow()
        val (a, b, c) = enq.itemIds
        assertTrue(intake.start("missing").exceptionOrNull() is IntakePipelineException.NotFound)
        assertEquals(0, intake.start(enq.jobId).getOrThrow())

        assertTrue(intake.beginRecognition(a).isSuccess)
        // 非法迁移保留原状态并报 IllegalTransition。
        val illegal = intake.beginRecognition(a)
        assertTrue(illegal.exceptionOrNull() is IntakePipelineException.IllegalTransition)
        assertTrue(intake.beginRecognition("missing").exceptionOrNull() is IntakePipelineException.NotFound)

        assertTrue(intake.markNeedsConfirmation(a, 0.9f, "{}").isSuccess)
        assertTrue(intake.markNeedsConfirmation(a, null, null).isFailure)
        assertTrue(intake.beginSaving(a).isSuccess)
        assertTrue(intake.cancelConfirmation(a).isSuccess)
        assertTrue(intake.beginSaving(a).isSuccess)
        assertTrue(intake.confirm(a, " ").isFailure)
        assertTrue(intake.confirm("missing", "item-x").exceptionOrNull() is IntakePipelineException.NotFound)
        assertEquals("item-x", intake.confirm(a, "item-x").getOrThrow())
        // 重复确认幂等返回原关联，不覆盖。
        assertEquals("item-x", intake.confirm(a, "item-y").getOrThrow())
        assertEquals(1, intake.observeJob(enq.jobId).first()?.completedCount)

        // 失败与重试、跳过终态。
        assertTrue(intake.beginRecognition(b).isSuccess)
        assertTrue(
            intake.markFailed(b, IntakeFailureCode.UNKNOWN, "识别失败").isSuccess,
        )
        assertTrue(intake.markFailed(b, IntakeFailureCode.UNKNOWN, null).isFailure)
        assertTrue(intake.retry(b).isSuccess)
        assertTrue(intake.skip(b).isSuccess)
        assertTrue(intake.skip(b).isFailure)
        assertTrue(intake.skip(c).isSuccess)
        assertEquals(3, intake.observeJob(enq.jobId).first()?.completedCount)
        assertEquals(0, intake.resetInterrupted().getOrThrow())
    }

    @Test fun intakeCancelAndSavedWithoutId() = runBlocking {
        val enq = intake.enqueue(CaptureSource.WORN_SINGLE, listOf("h1", "h2")).getOrThrow()
        val (a, b) = enq.itemIds
        assertTrue(intake.cancel("missing").exceptionOrNull() is IntakePipelineException.NotFound)
        assertTrue(intake.cancel(enq.jobId).isSuccess)
        // 重复取消幂等。
        assertTrue(intake.cancel(enq.jobId).isSuccess)
        assertTrue(intake.start(enq.jobId).exceptionOrNull() is IntakePipelineException.JobCancelled)
        // 取消后推进报 JobCancelled，跳过收尾仍允许口径由状态决定（已取消终态不可再跳）。
        val after = intake.beginRecognition(a)
        assertTrue(after.exceptionOrNull() is IntakePipelineException.JobCancelled)
        assertTrue(intake.skip(b).isFailure)

        // 已 SAVED 但缺 savedItemId 的脏行：确认明确失败不假成功。
        db.intakeJobDao().insert(
            IntakeJobEntity(
                id = "job-dirty", source = CaptureSource.ALBUM, totalCount = 1,
                createdAt = now, updatedAt = now,
            ),
        )
        db.intakeItemDao().insert(
            IntakeItemEntity(
                id = "dirty-1", jobId = "job-dirty", photoHash = null,
                status = IntakeItemStatus.SAVED, createdAt = now, updatedAt = now,
            ),
        )
        val dirty = intake.confirm("dirty-1", "item-z")
        assertTrue(dirty.isFailure)
        assertTrue((dirty.exceptionOrNull()?.message ?: "").contains("缺 savedItemId"))
        // null 字段行可正常读回（local 层空列分支）。
        val rows = intake.observeItems("job-dirty").first()
        assertEquals(1, rows.size)
        assertNull(rows.single().photoHash)
        assertNull(rows.single().confidence)
    }
}

/** 默认构造与接口默认实现、DAO 直查契约（备份恢复底座）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryDefaults561Test {

    private lateinit var db: WardrobeDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    @Test fun defaultClockConstructorsWork() = runBlocking {
        val item = RoomItemRepository(db).upsertItem(
            WardrobeItem(name = "上衣", category = Category.TOP, photoHash = "a"),
        )
        assertTrue(item.createdAt > 0)
        val outfit = RoomOutfitRepository(db).upsertOutfit(
            Outfit(name = "套", itemIds = listOf(item.id)),
        )
        assertTrue(outfit.createdAt > 0)
        val wear = RoomWearRecordRepository(db)
            .addWearRecord(WearRecord(itemId = item.id, wornDate = 1))
        assertTrue(wear.createdAt > 0)
        assertEquals(1, RoomItemPhotoRepository(db).getPhotos(item.id).size)
        val enq = RoomIntakeRepository(db)
            .enqueue(CaptureSource.ALBUM, listOf("h")).getOrThrow()
        assertTrue(enq.jobId.isNotBlank())
        assertTrue(enq.itemIds.single().isNotBlank())
    }

    @Test fun interfaceDefaultsForTestDoubles() = runBlocking {
        val store = mutableMapOf<String, Outfit>()
        val outfitRepo = object : com.wenwen.wardrobe.domain.repository.OutfitRepository {
            override fun observeOutfits() = kotlinx.coroutines.flow.flowOf(store.values.toList())
            override fun observeFavoriteOutfits() = observeOutfits()
            override fun observeLikedOutfits() = observeOutfits()
            override suspend fun getOutfit(id: String) = store[id]
            override suspend fun upsertOutfit(outfit: Outfit): Outfit {
                store[outfit.id] = outfit
                return outfit
            }
            override suspend fun deleteOutfit(id: String) { store.remove(id) }
            override suspend fun updateFavorite(id: String, value: Boolean) =
                store[id]?.copy(isFavorite = value)?.also { store[id] = it }
            override suspend fun updateLiked(id: String, value: Boolean) =
                store[id]?.copy(isLiked = value)?.also { store[id] = it }
        }
        outfitRepo.upsertOutfit(Outfit(id = "o1", name = "套", itemIds = listOf("i1")))
        assertEquals("hash", outfitRepo.updateTryOnPhotoHash("o1", "hash")?.tryOnPhotoHash)
        assertNull(outfitRepo.updateTryOnPhotoHash("missing", "hash"))
        assertEquals("o1", outfitRepo.getOutfitIncludingDeleted("o1")?.id)
        assertNull(outfitRepo.getOutfitIncludingDeleted("missing"))

        val wearStore = mutableMapOf<String, WearRecord>()
        val wearRepo = object : com.wenwen.wardrobe.domain.repository.WearRecordRepository {
            override fun observeWearRecords(itemId: String) =
                kotlinx.coroutines.flow.flowOf(wearStore.values.filter { it.itemId == itemId })
            override fun observeAllWearRecords() =
                kotlinx.coroutines.flow.flowOf(wearStore.values.toList())
            override suspend fun addWearRecord(record: WearRecord): WearRecord {
                wearStore[record.id] = record
                return record
            }
            override suspend fun deleteWearRecord(id: String) { wearStore.remove(id) }
        }
        val added = wearRepo.addWearRecords(
            listOf(
                WearRecord(id = "w1", itemId = "i1", wornDate = 1),
                WearRecord(id = "w2", itemId = "i1", wornDate = 2),
            ),
        )
        assertEquals(2, added.size)
        wearRepo.deleteWearRecords(listOf("w1", "w2"))
        assertTrue(wearRepo.observeAllWearRecords().first().isEmpty())

        val photoRepo = object : com.wenwen.wardrobe.domain.repository.ItemPhotoRepository {
            override fun observePhotos(itemId: String) =
                kotlinx.coroutines.flow.flowOf(emptyList<ItemPhoto>())
            override suspend fun getPhotos(itemId: String) = emptyList<ItemPhoto>()
            override suspend fun addPhotos(itemId: String, photos: List<ItemPhoto>) = photos
            override suspend fun removePhoto(photoId: String) = emptyList<ItemPhoto>()
            override suspend fun setCover(photoId: String) = emptyList<ItemPhoto>()
            override suspend fun reorderPhotos(itemId: String, orderedIds: List<String>) =
                emptyList<ItemPhoto>()
            override suspend fun replaceCoverPhoto(itemId: String, hash: String) =
                emptyList<ItemPhoto>()
            override fun observePhotoCounts() =
                kotlinx.coroutines.flow.flowOf(emptyMap<String, Int>())
            override suspend fun updateCaption(
                photoId: String,
                caption: String?,
                kind: PhotoKind,
            ) = emptyList<ItemPhoto>()
        }
        try {
            photoRepo.restorePhoto(ItemPhoto(itemId = "i1", photoHash = "a"), null)
            fail("default restore should throw")
        } catch (e: UnsupportedOperationException) {
            assertTrue((e.message ?: "").contains("不能撤销"))
        }
    }

    @Test fun daoDirectQueriesNullAndNonNullRows() = runBlocking {
        val items = RoomItemRepository(db) { 1000L }
        val withNulls = items.upsertItem(
            WardrobeItem(id = "i-null", name = "空字段", category = Category.TOP, photoHash = "a"),
        )
        val full = items.upsertItem(
            WardrobeItem(
                id = "i-full", name = "全字段", category = Category.BOTTOM,
                colorName = "黑", colorHex = "#000000", seasons = listOf(Season.WINTER),
                photoHash = "b", cutoutHash = "cut", tags = listOf("通勤"),
                note = "备注",
            ),
        )
        assertEquals(2, db.itemDao().observeAll().first().size)
        assertEquals("i-null", db.itemDao().getById("i-null")?.id)
        assertNull(db.itemDao().getById("missing"))
        assertEquals(2, db.itemDao().getAllIncludingDeleted().size)
        assertEquals(1, db.itemDao().softDelete("i-null", 2000L))
        assertEquals(listOf("i-null"), db.itemDao().getDeleted().map { it.id })
        assertEquals("i-null", db.itemDao().getByIdIncludingDeleted("i-null")?.id)
        assertEquals(1, db.itemDao().restore("i-null", 3000L))
        assertTrue(db.itemDao().getDeleted().isEmpty())
        assertEquals(withNulls.id, "i-null")
        assertEquals(full.id, "i-full")

        val outfits = RoomOutfitRepository(db) { 1000L }
        outfits.upsertOutfit(Outfit(id = "o-null", name = "空", itemIds = listOf("i-null")))
        outfits.upsertOutfit(
            Outfit(
                id = "o-full", name = "全", itemIds = listOf("i-full"),
                lockedItemIds = listOf("i-full"), aiReason = "理由",
                tryOnPhotoHash = "t", isFavorite = true, isLiked = true,
            ),
        )
        assertEquals(2, db.outfitDao().observeAll().first().size)
        assertEquals(1, db.outfitDao().observeFavorites().first().size)
        assertEquals(1, db.outfitDao().observeLikes().first().size)
        assertEquals("o-null", db.outfitDao().getById("o-null")?.id)
        assertNull(db.outfitDao().getById("missing"))
        assertEquals(2, db.outfitDao().getAllIncludingDeleted().size)
        assertEquals(1, db.outfitDao().softDelete("o-null", 2000L))
        assertEquals("o-null", db.outfitDao().getByIdIncludingDeleted("o-null")?.id)

        val wears = RoomWearRecordRepository(db) { 1000L }
        wears.addWearRecord(WearRecord(id = "w1", itemId = "i-null", wornDate = 10))
        wears.addWearRecord(
            WearRecord(id = "w2", itemId = "i-null", outfitId = "o-full", wornDate = 12),
        )
        assertEquals(2, db.wearRecordDao().observeForItem("i-null").first().size)
        assertEquals(2, db.wearRecordDao().observeAll().first().size)
        assertEquals("w1", db.wearRecordDao().getById("w1")?.id)
        assertNull(db.wearRecordDao().getById("missing"))
        assertEquals(2, db.wearRecordDao().countForItem("i-null"))
        assertEquals(0, db.wearRecordDao().countForItem("missing"))
        assertEquals(12L, db.wearRecordDao().lastWornDateForItem("i-null"))
        assertNull(db.wearRecordDao().lastWornDateForItem("missing"))
        assertEquals(2, db.wearRecordDao().getAllIncludingDeleted().size)
        assertEquals(1, db.wearRecordDao().softDelete("w1", 2000L))

        val photoDao = db.itemPhotoDao()
        assertEquals(2, photoDao.getAllIncludingDeleted().size)
        val cover = photoDao.getForItem("i-null").single()
        assertEquals(cover.id, photoDao.getById(cover.id)?.id)
        assertNull(photoDao.getById("missing"))
        assertEquals(1, photoDao.softDeleteForItem("i-null", 5000L))
        assertNull(photoDao.getById(cover.id))
        assertEquals(cover.id, photoDao.getByIdIncludingDeleted(cover.id)?.id)
        assertEquals(1, photoDao.restoreForItem("i-null", 5000L, 6000L))
        assertEquals(cover.id, photoDao.getById(cover.id)?.id)
        assertEquals(1, photoDao.deleteForItem("i-full"))
        assertEquals(1, photoDao.deleteRow(cover.id))
        assertTrue(photoDao.getAllIncludingDeleted().isEmpty())

        // intake DAO 直查：空字段与全字段行、进度与软删。
        val jobDao = db.intakeJobDao()
        val intakeItemDao = db.intakeItemDao()
        jobDao.insert(
            IntakeJobEntity(
                id = "job1", source = CaptureSource.ALBUM, totalCount = 2,
                createdAt = 1, updatedAt = 1,
            ),
        )
        jobDao.upsert(
            IntakeJobEntity(
                id = "job1", source = CaptureSource.BURST, totalCount = 2,
                completedCount = 1, cancelledAt = 9, createdAt = 1, updatedAt = 2,
                deletedAt = null,
            ),
        )
        assertEquals(1, jobDao.observeAll().first().size)
        assertEquals("job1", jobDao.observeById("job1").first()?.id)
        assertNull(jobDao.observeById("missing").first())
        assertEquals("job1", jobDao.getById("job1")?.id)
        assertNull(jobDao.getById("missing"))
        assertEquals(1, jobDao.updateProgress("job1", 2, 3))
        assertEquals(0, jobDao.updateProgress("missing", 2, 3))
        assertEquals(1, jobDao.getAllIncludingDeleted().size)
        intakeItemDao.insert(
            IntakeItemEntity(
                id = "in1", jobId = "job1", photoHash = null, createdAt = 1, updatedAt = 1,
            ),
        )
        intakeItemDao.upsert(
            IntakeItemEntity(
                id = "in1", jobId = "job1", photoHash = "h",
                status = IntakeItemStatus.FAILED, confidence = 0.5f,
                failureCode = IntakeFailureCode.UNKNOWN, failureMessage = "错",
                attemptCount = 2, draftJson = "{}", savedItemId = "i-null",
                createdAt = 1, updatedAt = 2,
            ),
        )
        assertEquals("in1", intakeItemDao.getById("in1")?.id)
        assertNull(intakeItemDao.getById("missing"))
        assertEquals("in1", intakeItemDao.getByPhotoHash("h")?.id)
        assertNull(intakeItemDao.getByPhotoHash("missing"))
        assertEquals(1, intakeItemDao.getAllIncludingDeleted().size)
        assertEquals(1, intakeItemDao.softDelete("in1", 5))
        // 已取消批次重复标记 0 行；新批次首次取消 1 行、重复 0 行。
        assertEquals(0, jobDao.markCancelled("job1", 6))
        jobDao.insert(
            IntakeJobEntity(
                id = "job2", source = CaptureSource.ALBUM, totalCount = 0,
                createdAt = 1, updatedAt = 1,
            ),
        )
        assertEquals(1, jobDao.markCancelled("job2", 6))
        assertEquals(0, jobDao.markCancelled("job2", 7))
        assertEquals(1, jobDao.softDelete("job1", 5))

        // deleteAll 清空各表（备份覆盖恢复前置）。
        db.wearRecordDao().deleteAll()
        db.outfitDao().deleteAll()
        intakeItemDao.deleteAll()
        jobDao.deleteAll()
        photoDao.deleteAll()
        assertEquals(1, db.itemDao().deleteRow("i-full"))
        db.itemDao().deleteAll()
        assertTrue(db.itemDao().getAllIncludingDeleted().isEmpty())
        assertTrue(db.outfitDao().getAllIncludingDeleted().isEmpty())
        assertTrue(db.wearRecordDao().getAllIncludingDeleted().isEmpty())
        assertTrue(jobDao.getAllIncludingDeleted().isEmpty())
        assertTrue(intakeItemDao.getAllIncludingDeleted().isEmpty())
    }
}
