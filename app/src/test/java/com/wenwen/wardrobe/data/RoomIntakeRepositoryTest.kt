package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.repository.RoomIntakeRepository
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.domain.intake.IntakePipelineException
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 治追踪片 1 仓储接线（Issue #160）：入队幂等、状态迁移守卫、
 * 失败重试、取消收尾、中断恢复、确认幂等、完成数派生。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomIntakeRepositoryTest {
    private lateinit var db: WardrobeDatabase
    private lateinit var repo: RoomIntakeRepository
    private var now = 1_700_000_000_000L
    private var idSeq = 0

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WardrobeDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = RoomIntakeRepository(
            db,
            clock = { now },
            newId = { "id-${++idSeq}" },
        )
    }

    @After fun tearDown() = db.close()

    private suspend fun enqueue(vararg hashes: String?): Pair<String, List<String>> {
        val result = repo.enqueue(CaptureSource.ALBUM, hashes.toList()).getOrThrow()
        return result.jobId to result.itemIds
    }

    private suspend fun statusOf(jobId: String, itemId: String): IntakeItemStatus =
        repo.observeItems(jobId).first().first { it.id == itemId }.status

    @Test fun enqueueThirtyCreatesOneJobAndThirtyQueued() = runBlocking {
        val hashes = (1..30).map { "hash-$it" }
        val result = repo.enqueue(CaptureSource.ALBUM, hashes).getOrThrow()
        assertEquals(30, result.itemIds.size)
        assertEquals(30, result.itemIds.distinct().size)
        val job = repo.observeJob(result.jobId).first()!!
        assertEquals(30, job.totalCount)
        assertEquals(0, job.completedCount)
        val items = repo.observeItems(result.jobId).first()
        assertEquals(30, items.size)
        assertTrue(items.all { it.status == IntakeItemStatus.QUEUED })
        assertEquals(
            mapOf(IntakeItemStatus.QUEUED to 30),
            repo.observeStatusCounts(result.jobId).first(),
        )
    }

    @Test fun enqueueSameHashIsIdempotentWithinAndAcrossBatches() = runBlocking {
        val (job1, ids1) = enqueue("hash-a", "hash-a", null)
        // 批内重复哈希只建一行，null 哈希照常建行。
        assertEquals(ids1[0], ids1[1])
        assertEquals(2, repo.observeItems(job1).first().size)
        assertEquals(2, repo.observeJob(job1).first()!!.totalCount)

        val (job2, ids2) = enqueue("hash-a", "hash-b")
        // 跨批次同哈希返回既有单件 id，不重复建行；新批次只数新建行。
        assertEquals(ids1[0], ids2[0])
        assertEquals(1, repo.observeItems(job2).first().size)
        assertEquals(1, repo.observeJob(job2).first()!!.totalCount)
        assertEquals(3, db.intakeItemDao().getAllIncludingDeleted().size)
    }

    @Test fun enqueueEmptyFails() = runBlocking {
        assertTrue(repo.enqueue(CaptureSource.BURST, emptyList()).isFailure)
    }

    @Test fun legalPathAndIllegalTransitionKeepsState() = runBlocking {
        val (jobId, ids) = enqueue("hash-a")
        val itemId = ids.single()
        assertTrue(repo.beginRecognition(itemId).isSuccess)
        assertTrue(repo.markNeedsConfirmation(itemId, 0.8f, "{\"name\":\"大衣\"}").isSuccess)
        val item = repo.observeItems(jobId).first().single()
        assertEquals(IntakeItemStatus.NEEDS_CONFIRMATION, item.status)
        assertEquals(0.8f, item.confidence)
        assertEquals("{\"name\":\"大衣\"}", item.draftJson)

        assertEquals("item-1", repo.confirm(itemId, "item-1").getOrThrow())
        // SAVED 后不许再识别，状态保留，失败类型可区分。
        val illegal = repo.beginRecognition(itemId)
        assertTrue(illegal.isFailure)
        assertTrue(illegal.exceptionOrNull() is IntakePipelineException.IllegalTransition)
        assertEquals(IntakeItemStatus.SAVED, statusOf(jobId, itemId))
        assertTrue(repo.skip(itemId).isFailure)
        assertEquals(IntakeItemStatus.SAVED, statusOf(jobId, itemId))
    }

    @Test fun markFailedIncrementsAttemptAndRetryOnlyFromFailed() = runBlocking {
        val (jobId, ids) = enqueue("hash-a", "hash-b")
        val (a, b) = ids
        // QUEUED 件不许 retry。
        assertTrue(repo.retry(a).isFailure)
        repo.beginRecognition(a).getOrThrow()
        repo.markFailed(a, IntakeFailureCode.RECOGNITION_TIMEOUT, "超时").getOrThrow()
        var itemA = repo.observeItems(jobId).first().first { it.id == a }
        assertEquals(IntakeItemStatus.FAILED, itemA.status)
        assertEquals(IntakeFailureCode.RECOGNITION_TIMEOUT, itemA.failureCode)
        assertEquals(1, itemA.attemptCount)

        repo.retry(a).getOrThrow()
        itemA = repo.observeItems(jobId).first().first { it.id == a }
        assertEquals(IntakeItemStatus.RECOGNIZING, itemA.status)
        assertNull(itemA.failureCode)
        assertEquals(1, itemA.attemptCount)
        // 另一件不受影响。
        assertEquals(IntakeItemStatus.QUEUED, statusOf(jobId, b))
    }

    @Test fun skipFromPendingStatesOnly() = runBlocking {
        val (jobId, ids) = enqueue("hash-a", "hash-b")
        repo.skip(ids[0]).getOrThrow()
        assertEquals(IntakeItemStatus.SKIPPED, statusOf(jobId, ids[0]))
        // 已 SKIPPED 再跳过非法。
        assertTrue(repo.skip(ids[0]).isFailure)
        repo.beginRecognition(ids[1]).getOrThrow()
        repo.markNeedsConfirmation(ids[1], null, null).getOrThrow()
        repo.skip(ids[1]).getOrThrow()
        assertEquals(IntakeItemStatus.SKIPPED, statusOf(jobId, ids[1]))
    }

    @Test fun cancelKeepsSavedAndSkippedCancelsRestIdempotently() = runBlocking {
        val (jobId, ids) = enqueue("hash-a", "hash-b", "hash-c", "hash-d")
        repo.beginRecognition(ids[0]).getOrThrow()
        repo.markNeedsConfirmation(ids[0], 0.9f, null).getOrThrow()
        repo.confirm(ids[0], "item-1").getOrThrow()
        repo.skip(ids[1]).getOrThrow()
        repo.beginRecognition(ids[2]).getOrThrow()

        repo.cancel(jobId).getOrThrow()
        assertEquals(IntakeItemStatus.SAVED, statusOf(jobId, ids[0]))
        assertEquals(IntakeItemStatus.SKIPPED, statusOf(jobId, ids[1]))
        assertEquals(IntakeItemStatus.CANCELLED, statusOf(jobId, ids[2]))
        assertEquals(IntakeItemStatus.CANCELLED, statusOf(jobId, ids[3]))
        assertTrue(repo.observeJob(jobId).first()!!.cancelledAt != null)
        // 重复取消幂等成功；取消后不许再推进。
        assertTrue(repo.cancel(jobId).isSuccess)
        val advance = repo.beginRecognition(ids[3])
        assertTrue(advance.exceptionOrNull() is IntakePipelineException.JobCancelled)
        assertTrue(repo.start(jobId).exceptionOrNull() is IntakePipelineException.JobCancelled)
    }

    @Test fun resetInterruptedOnlyForUncancelledJobs() = runBlocking {
        val (job1, ids1) = enqueue("hash-a")
        val (job2, ids2) = enqueue("hash-b")
        repo.beginRecognition(ids1.single()).getOrThrow()
        repo.beginRecognition(ids2.single()).getOrThrow()
        // job2 取消后其识别中件被收尾 CANCELLED，不参与恢复。
        repo.cancel(job2).getOrThrow()
        assertEquals(1, repo.resetInterrupted().getOrThrow())
        assertEquals(IntakeItemStatus.QUEUED, statusOf(job1, ids1.single()))
        assertEquals(IntakeItemStatus.CANCELLED, statusOf(job2, ids2.single()))
        // start 按批次恢复：再进识别中后 start 重置回排队。
        repo.beginRecognition(ids1.single()).getOrThrow()
        assertEquals(1, repo.start(job1).getOrThrow())
        assertEquals(IntakeItemStatus.QUEUED, statusOf(job1, ids1.single()))
    }

    @Test fun confirmIdempotentReturnsOriginalSavedItemId() = runBlocking {
        val (jobId, ids) = enqueue("hash-a")
        val itemId = ids.single()
        // QUEUED 不许直接确认。
        assertTrue(repo.confirm(itemId, "item-1").isFailure)
        repo.beginRecognition(itemId).getOrThrow()
        repo.markNeedsConfirmation(itemId, 0.7f, null).getOrThrow()
        repo.beginSaving(itemId).getOrThrow()
        assertEquals(IntakeItemStatus.SAVING, statusOf(jobId, itemId))
        // 放弃保存回待确认，再确认成功。
        repo.cancelConfirmation(itemId).getOrThrow()
        assertEquals(IntakeItemStatus.NEEDS_CONFIRMATION, statusOf(jobId, itemId))
        assertEquals("item-1", repo.confirm(itemId, "item-1").getOrThrow())
        // 重复确认传不同 id 也返回原值，不覆盖。
        assertEquals("item-1", repo.confirm(itemId, "item-2").getOrThrow())
        assertEquals(
            "item-1",
            repo.observeItems(jobId).first().single().savedItemId,
        )
        assertTrue(repo.confirm(itemId, " ").isFailure)
    }

    @Test fun completedCountDerivedFromTerminalStates() = runBlocking {
        val (jobId, ids) = enqueue("hash-a", "hash-b", "hash-c", "hash-d")
        repo.beginRecognition(ids[0]).getOrThrow()
        repo.markNeedsConfirmation(ids[0], 0.9f, null).getOrThrow()
        repo.confirm(ids[0], "item-1").getOrThrow()
        repo.skip(ids[1]).getOrThrow()
        repo.beginRecognition(ids[2]).getOrThrow()
        repo.markFailed(ids[2], IntakeFailureCode.UNKNOWN, null).getOrThrow()
        // SAVED 加 SKIPPED 算完成，FAILED 可重试不算，QUEUED 不算。
        assertEquals(2, repo.observeJob(jobId).first()!!.completedCount)
        assertEquals(4, repo.observeJob(jobId).first()!!.totalCount)
    }

    @Test fun notFoundIsDistinguishable() = runBlocking {
        assertNull(repo.observeJob("nope").first())
        assertTrue(
            repo.beginRecognition("nope").exceptionOrNull()
                is IntakePipelineException.NotFound,
        )
        assertTrue(
            repo.confirm("nope", "item-1").exceptionOrNull()
                is IntakePipelineException.NotFound,
        )
        assertTrue(
            repo.cancel("nope").exceptionOrNull()
                is IntakePipelineException.NotFound,
        )
        assertTrue(
            repo.start("nope").exceptionOrNull()
                is IntakePipelineException.NotFound,
        )
    }
}
