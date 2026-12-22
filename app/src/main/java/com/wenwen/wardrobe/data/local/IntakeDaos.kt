package com.wenwen.wardrobe.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import kotlinx.coroutines.flow.Flow

/**
 * 治追踪第一片（Issue #160）：录入批次与单件状态 DAO。
 * 查询一律过滤已删除；状态推进用带前置状态条件的更新，非法迁移返回 0 行不静默跳转。
 */

@Dao
interface IntakeJobDao {
    @Query("SELECT * FROM intake_jobs WHERE deleted_at IS NULL ORDER BY created_at DESC")
    fun observeAll(): Flow<List<IntakeJobEntity>>

    @Query("SELECT * FROM intake_jobs WHERE id = :id AND deleted_at IS NULL")
    fun observeById(id: String): Flow<IntakeJobEntity?>

    @Query("SELECT * FROM intake_jobs WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): IntakeJobEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: IntakeJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IntakeJobEntity)

    @Query(
        "UPDATE intake_jobs SET completed_count = :completed, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateProgress(id: String, completed: Int, now: Long): Int

    @Query(
        "UPDATE intake_jobs SET cancelled_at = :now, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL AND cancelled_at IS NULL",
    )
    suspend fun markCancelled(id: String, now: Long): Int

    @Query("UPDATE intake_jobs SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("SELECT * FROM intake_jobs ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<IntakeJobEntity>

    @Query("DELETE FROM intake_jobs")
    suspend fun deleteAll()
}

@Dao
interface IntakeItemDao {
    @Query(
        "SELECT * FROM intake_items WHERE job_id = :jobId AND deleted_at IS NULL " +
            "ORDER BY created_at ASC, id ASC",
    )
    fun observeForJob(jobId: String): Flow<List<IntakeItemEntity>>

    @Query("SELECT * FROM intake_items WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): IntakeItemEntity?

    @Query(
        "SELECT * FROM intake_items WHERE photo_hash = :photoHash AND deleted_at IS NULL " +
            "ORDER BY created_at ASC LIMIT 1",
    )
    suspend fun getByPhotoHash(photoHash: String): IntakeItemEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: IntakeItemEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<IntakeItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IntakeItemEntity)

    /**
     * 带前置状态的状态推进：当前状态不在 [from] 里时 0 行受影响，
     * 调用方据此判定非法迁移并保留原状态。所属批次已取消时只许收尾到
     * CANCELLED/SKIPPED，不许再推进处理（终审 P1）。
     */
    @Query(
        "UPDATE intake_items SET status = :to, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL AND status IN (:from) " +
            "AND (:to IN ('CANCELLED','SKIPPED') " +
            "OR job_id IN (SELECT id FROM intake_jobs " +
            "WHERE cancelled_at IS NULL AND deleted_at IS NULL))",
    )
    suspend fun transition(id: String, from: List<IntakeItemStatus>, to: IntakeItemStatus, now: Long): Int

    @Query(
        "UPDATE intake_items SET status = 'FAILED', failure_code = :code, " +
            "failure_message = :message, attempt_count = attempt_count + 1, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL AND status IN ('QUEUED','RECOGNIZING','SAVING') " +
            "AND job_id IN (SELECT id FROM intake_jobs WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun markFailed(id: String, code: IntakeFailureCode, message: String?, now: Long): Int

    @Query(
        "UPDATE intake_items SET status = 'SAVED', saved_item_id = :savedItemId, " +
            "failure_code = NULL, failure_message = NULL, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL AND status IN ('SAVING','NEEDS_CONFIRMATION') " +
            "AND job_id IN (SELECT id FROM intake_jobs WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun markSaved(id: String, savedItemId: String, now: Long): Int

    /** 进程中断恢复：停在识别中/保存中的件回到排队；已取消批次的件不恢复（终审 P1）。 */
    @Query(
        "UPDATE intake_items SET status = 'QUEUED', updated_at = :now " +
            "WHERE deleted_at IS NULL AND status IN ('RECOGNIZING','SAVING') " +
            "AND job_id IN (SELECT id FROM intake_jobs WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun resetInterrupted(now: Long): Int


    /** 识别完成待确认：只许 RECOGNIZING 推进，落置信度与草稿并清失败信息（片 1 仓储接线）。 */
    @Query(
        "UPDATE intake_items SET status = 'NEEDS_CONFIRMATION', confidence = :confidence, " +
            "draft_json = :draftJson, failure_code = NULL, failure_message = NULL, " +
            "updated_at = :now WHERE id = :id AND deleted_at IS NULL " +
            "AND status = 'RECOGNIZING' " +
            "AND job_id IN (SELECT id FROM intake_jobs " +
            "WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun markNeedsConfirmation(
        id: String,
        confidence: Float?,
        draftJson: String?,
        now: Long,
    ): Int

    /** 只重试失败件：FAILED 回 RECOGNIZING，清失败信息，尝试次数保留（片 1）。 */
    @Query(
        "UPDATE intake_items SET status = 'RECOGNIZING', failure_code = NULL, " +
            "failure_message = NULL, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL AND status = 'FAILED' " +
            "AND job_id IN (SELECT id FROM intake_jobs " +
            "WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun retryFailed(id: String, now: Long): Int

    /** 按批次恢复中断件：该批次 RECOGNIZING、SAVING 回 QUEUED（片 1）。 */
    @Query(
        "UPDATE intake_items SET status = 'QUEUED', updated_at = :now " +
            "WHERE job_id = :jobId AND deleted_at IS NULL " +
            "AND status IN ('RECOGNIZING','SAVING') " +
            "AND job_id IN (SELECT id FROM intake_jobs " +
            "WHERE cancelled_at IS NULL AND deleted_at IS NULL)",
    )
    suspend fun resetInterruptedForJob(jobId: String, now: Long): Int

    /**
     * 取消整批收尾：非终态件全部到 CANCELLED，已 SAVED、SKIPPED 保持（片 1）。
     * 本方法在批次记取消时间之后调用，故不带未取消条件。
     */
    @Query(
        "UPDATE intake_items SET status = 'CANCELLED', updated_at = :now " +
            "WHERE job_id = :jobId AND deleted_at IS NULL " +
            "AND status IN ('QUEUED','RECOGNIZING','NEEDS_CONFIRMATION','SAVING','FAILED')",
    )
    suspend fun cancelUnfinishedForJob(jobId: String, now: Long): Int

    @Query(
        "SELECT status, COUNT(*) AS count FROM intake_items " +
            "WHERE job_id = :jobId AND deleted_at IS NULL GROUP BY status",
    )
    fun observeStatusCounts(jobId: String): Flow<List<IntakeStatusCountRow>>

    @Query("UPDATE intake_items SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("SELECT * FROM intake_items ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<IntakeItemEntity>

    @Query("DELETE FROM intake_items")
    suspend fun deleteAll()
}

/** [IntakeItemDao.observeStatusCounts] 的投影行，批量 x/y 进度用。 */
data class IntakeStatusCountRow(val status: IntakeItemStatus, val count: Int)
