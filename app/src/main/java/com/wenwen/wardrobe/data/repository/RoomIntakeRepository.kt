package com.wenwen.wardrobe.data.repository

import androidx.room.withTransaction
import com.wenwen.wardrobe.data.local.IntakeItemEntity
import com.wenwen.wardrobe.data.local.IntakeJobEntity
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.domain.intake.IntakeEnqueueResult
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemRecord
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.domain.intake.IntakeJob
import com.wenwen.wardrobe.domain.intake.IntakeJobPipeline
import com.wenwen.wardrobe.domain.intake.IntakePipelineException
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * 治追踪片 1 仓储接线（Issue #160）：把已在仓的 Intake DAO 接成
 * [IntakeJobPipeline] 的 Room 实现，本地库是唯一数据源。
 * 状态推进全部走 DAO 带前置状态条件的更新，非法迁移 0 行受影响，
 * 本层据此返回 failure 并保留原状态。clock 与 id 生成可注入，测试固定断言。
 * 不写流程事件：片 4 复用 #156 本地事件模型时在迁移成功后插桩。
 */
class RoomIntakeRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = IdGenerator::newId,
) : IntakeJobPipeline {
    private val jobDao = db.intakeJobDao()
    private val itemDao = db.intakeItemDao()

    override fun observeJob(jobId: String): Flow<IntakeJob?> =
        combine(jobDao.observeById(jobId), itemDao.observeStatusCounts(jobId)) { job, counts ->
            job?.toDomain()?.copy(
                completedCount = counts
                    .filter { it.status in TERMINAL_STATUSES }
                    .sumOf { it.count },
            )
        }

    override fun observeItems(jobId: String): Flow<List<IntakeItemRecord>> =
        itemDao.observeForJob(jobId).map { list -> list.map { it.toDomain() } }

    override fun observeStatusCounts(
        jobId: String,
    ): Flow<Map<IntakeItemStatus, Int>> =
        itemDao.observeStatusCounts(jobId).map { rows ->
            rows.associate { it.status to it.count }
        }

    override suspend fun enqueue(
        source: CaptureSource,
        photoHashes: List<String?>,
    ): Result<IntakeEnqueueResult> {
        if (photoHashes.isEmpty()) {
            return Result.failure(IllegalArgumentException("入队照片不能为空"))
        }
        val now = clock()
        val jobId = newId()
        val itemIds = mutableListOf<String>()
        val newItems = mutableListOf<IntakeItemEntity>()
        // 事务内查哈希再建行，同哈希并发入队不重复建行。
        db.withTransaction {
            val seenInBatch = mutableMapOf<String, String>()
            for (hash in photoHashes) {
                val existingId = when {
                    hash == null -> null
                    seenInBatch.containsKey(hash) -> seenInBatch[hash]
                    else -> itemDao.getByPhotoHash(hash)?.id
                }
                if (existingId != null) {
                    if (hash != null) seenInBatch[hash] = existingId
                    itemIds += existingId
                } else {
                    val itemId = newId()
                    if (hash != null) seenInBatch[hash] = itemId
                    itemIds += itemId
                    newItems += IntakeItemEntity(
                        id = itemId,
                        jobId = jobId,
                        photoHash = hash,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
            }
            jobDao.insert(
                IntakeJobEntity(
                    id = jobId,
                    source = source,
                    totalCount = newItems.size,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            if (newItems.isNotEmpty()) itemDao.insertAll(newItems)
        }
        return Result.success(IntakeEnqueueResult(jobId = jobId, itemIds = itemIds))
    }

    override suspend fun start(jobId: String): Result<Int> {
        val job = jobDao.getById(jobId)
            ?: return Result.failure(IntakePipelineException.NotFound("批次", jobId))
        if (job.cancelledAt != null) {
            return Result.failure(IntakePipelineException.JobCancelled(jobId))
        }
        return Result.success(itemDao.resetInterruptedForJob(jobId, clock()))
    }

    override suspend fun resetInterrupted(): Result<Int> =
        Result.success(itemDao.resetInterrupted(clock()))

    override suspend fun beginRecognition(itemId: String): Result<Unit> =
        transition(itemId, listOf(IntakeItemStatus.QUEUED), IntakeItemStatus.RECOGNIZING)

    override suspend fun markNeedsConfirmation(
        itemId: String,
        confidence: Float?,
        draftJson: String?,
    ): Result<Unit> {
        val rows = itemDao.markNeedsConfirmation(itemId, confidence, draftJson, clock())
        return if (rows == 1) {
            Result.success(Unit)
        } else {
            failureFor(itemId, IntakeItemStatus.NEEDS_CONFIRMATION)
        }
    }

    override suspend fun markFailed(
        itemId: String,
        code: IntakeFailureCode,
        message: String?,
    ): Result<Unit> {
        val rows = itemDao.markFailed(itemId, code, message, clock())
        return if (rows == 1) {
            Result.success(Unit)
        } else {
            failureFor(itemId, IntakeItemStatus.FAILED)
        }
    }

    override suspend fun retry(itemId: String): Result<Unit> {
        val rows = itemDao.retryFailed(itemId, clock())
        return if (rows == 1) {
            Result.success(Unit)
        } else {
            failureFor(itemId, IntakeItemStatus.RECOGNIZING)
        }
    }

    override suspend fun skip(itemId: String): Result<Unit> = transition(
        itemId,
        listOf(
            IntakeItemStatus.QUEUED,
            IntakeItemStatus.RECOGNIZING,
            IntakeItemStatus.NEEDS_CONFIRMATION,
            IntakeItemStatus.FAILED,
        ),
        IntakeItemStatus.SKIPPED,
    )

    override suspend fun cancel(jobId: String): Result<Unit> {
        val job = jobDao.getById(jobId)
            ?: return Result.failure(IntakePipelineException.NotFound("批次", jobId))
        val now = clock()
        db.withTransaction {
            // 重复取消时 markCancelled 返回 0 行，收尾更新照常跑，保证幂等。
            if (job.cancelledAt == null) jobDao.markCancelled(jobId, now)
            itemDao.cancelUnfinishedForJob(jobId, now)
        }
        return Result.success(Unit)
    }

    override suspend fun beginSaving(itemId: String): Result<Unit> = transition(
        itemId,
        listOf(IntakeItemStatus.NEEDS_CONFIRMATION),
        IntakeItemStatus.SAVING,
    )

    override suspend fun confirm(itemId: String, savedItemId: String): Result<String> {
        if (savedItemId.isBlank()) {
            return Result.failure(IllegalArgumentException("savedItemId 不能为空"))
        }
        val existing = itemDao.getById(itemId)
            ?: return Result.failure(IntakePipelineException.NotFound("单件", itemId))
        if (existing.status == IntakeItemStatus.SAVED) {
            // 幂等：重复确认返回原 savedItemId，不覆盖已入库关联。
            val original = existing.savedItemId
            return if (original != null) {
                Result.success(original)
            } else {
                Result.failure(
                    IllegalStateException("单件 $itemId 已 SAVED 但缺 savedItemId"),
                )
            }
        }
        val rows = itemDao.markSaved(itemId, savedItemId, clock())
        return if (rows == 1) {
            Result.success(savedItemId)
        } else {
            failureFor(itemId, IntakeItemStatus.SAVED)
        }
    }

    override suspend fun cancelConfirmation(itemId: String): Result<Unit> = transition(
        itemId,
        listOf(IntakeItemStatus.SAVING),
        IntakeItemStatus.NEEDS_CONFIRMATION,
    )

    private suspend fun transition(
        itemId: String,
        from: List<IntakeItemStatus>,
        to: IntakeItemStatus,
    ): Result<Unit> {
        val rows = itemDao.transition(itemId, from, to, clock())
        return if (rows == 1) Result.success(Unit) else failureFor(itemId, to)
    }

    /** 条件更新 0 行时查现状，区分不存在、批次已取消与非法迁移。 */
    private suspend fun <T> failureFor(
        itemId: String,
        to: IntakeItemStatus,
    ): Result<T> {
        val item = itemDao.getById(itemId)
            ?: return Result.failure(IntakePipelineException.NotFound("单件", itemId))
        val job = jobDao.getById(item.jobId)
        if (job?.cancelledAt != null &&
            to != IntakeItemStatus.CANCELLED && to != IntakeItemStatus.SKIPPED
        ) {
            return Result.failure(IntakePipelineException.JobCancelled(item.jobId))
        }
        return Result.failure(
            IntakePipelineException.IllegalTransition(itemId, item.status, to),
        )
    }

    private companion object {
        val TERMINAL_STATUSES = setOf(
            IntakeItemStatus.SAVED,
            IntakeItemStatus.SKIPPED,
            IntakeItemStatus.CANCELLED,
        )
    }
}
