package com.wenwen.wardrobe.domain.intake

import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.ui.flowimport.CaptureSource

/**
 * 治追踪第一片（Issue #160）：录入批次与单件状态的持久化模型。
 * 只定数据形状，不接页面、不改现有内存控制器；状态机管线在后续片接入。
 * 草稿先存 JSON 文本（draftJson），结构化草稿类型随管线片再定，避免本片编造字段。
 */

enum class IntakeItemStatus {
    QUEUED,
    RECOGNIZING,
    NEEDS_CONFIRMATION,
    SAVING,
    SAVED,
    FAILED,
    SKIPPED,
    CANCELLED,
}

enum class IntakeFailureCode {
    PHOTO_INVALID,
    STORAGE_FULL,
    RECOGNITION_TIMEOUT,
    RECOGNITION_FAILED,
    SAVE_FAILED,
    CANCELLED,
    UNKNOWN,
}

data class IntakeJob(
    val id: String,
    val source: CaptureSource,
    val totalCount: Int,
    val completedCount: Int = 0,
    val cancelledAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
)

data class IntakeItemRecord(
    val id: String,
    val jobId: String,
    val photoHash: String? = null,
    val status: IntakeItemStatus = IntakeItemStatus.QUEUED,
    val confidence: Float? = null,
    val failureCode: IntakeFailureCode? = null,
    val failureMessage: String? = null,
    val attemptCount: Int = 0,
    val draftJson: String? = null,
    val savedItemId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
)
