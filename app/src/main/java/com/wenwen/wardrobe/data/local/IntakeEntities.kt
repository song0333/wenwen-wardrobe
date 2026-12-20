package com.wenwen.wardrobe.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemRecord
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.domain.intake.IntakeJob
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.ui.flowimport.CaptureSource

/**
 * 治追踪第一片（Issue #160）：录入批次与单件状态两表。
 * 每行带唯一 id、创建/修改时间、删除标记、同步状态，与仓库数据约定一致。
 * 枚举存枚举名文本，转换器在 Entities.kt 的 Converters 里补。
 */

@Entity(tableName = "intake_jobs", indices = [Index("deleted_at"), Index("created_at")])
data class IntakeJobEntity(
    @PrimaryKey val id: String,
    val source: CaptureSource,
    @ColumnInfo(name = "total_count") val totalCount: Int,
    @ColumnInfo(name = "completed_count") val completedCount: Int = 0,
    @ColumnInfo(name = "cancelled_at") val cancelledAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_state") val syncState: SyncState = SyncState.SYNCED,
)

@Entity(
    tableName = "intake_items",
    indices = [Index("job_id"), Index("status"), Index("photo_hash"), Index("deleted_at")],
)
data class IntakeItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "job_id") val jobId: String,
    @ColumnInfo(name = "photo_hash") val photoHash: String? = null,
    val status: IntakeItemStatus = IntakeItemStatus.QUEUED,
    val confidence: Float? = null,
    @ColumnInfo(name = "failure_code") val failureCode: IntakeFailureCode? = null,
    @ColumnInfo(name = "failure_message") val failureMessage: String? = null,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int = 0,
    @ColumnInfo(name = "draft_json") val draftJson: String? = null,
    @ColumnInfo(name = "saved_item_id") val savedItemId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_state") val syncState: SyncState = SyncState.SYNCED,
)

fun IntakeJob.toEntity() = IntakeJobEntity(
    id, source, totalCount, completedCount, cancelledAt,
    createdAt, updatedAt, deletedAt, syncState,
)

fun IntakeJobEntity.toDomain() = IntakeJob(
    id = id, source = source, totalCount = totalCount, completedCount = completedCount,
    cancelledAt = cancelledAt, createdAt = createdAt, updatedAt = updatedAt,
    deletedAt = deletedAt, syncState = syncState,
)

fun IntakeItemRecord.toEntity() = IntakeItemEntity(
    id, jobId, photoHash, status, confidence, failureCode, failureMessage,
    attemptCount, draftJson, savedItemId, createdAt, updatedAt, deletedAt, syncState,
)

fun IntakeItemEntity.toDomain() = IntakeItemRecord(
    id = id, jobId = jobId, photoHash = photoHash, status = status,
    confidence = confidence, failureCode = failureCode, failureMessage = failureMessage,
    attemptCount = attemptCount, draftJson = draftJson, savedItemId = savedItemId,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt, syncState = syncState,
)
