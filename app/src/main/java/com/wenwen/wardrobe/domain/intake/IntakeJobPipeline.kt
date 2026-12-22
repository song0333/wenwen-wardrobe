package com.wenwen.wardrobe.domain.intake

import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import kotlinx.coroutines.flow.Flow

/**
 * 治追踪片 1 仓储接线（Issue #160）：录入批次管线接口。
 *
 * 命名用 IntakeJobPipeline，不用 IntakePipeline：ui/flowimport 已有同名文件
 * （队列存储加识别器），两个同名类并存容易认错，本片不改 UI 文件。
 * 本接口只管批次与单件状态的持久化推进，不驱动识别、不写衣橱单品表、
 * 不写流程事件（事件在片 4 复用 #156 本地事件模型时再插桩）。
 * 页面与 ViewModel 在片 2、片 3 接入，本片不改任何 Screen。
 *
 * 约定：非法状态迁移返回 Result.failure 并保留原状态，不静默跳转；
 * 批次已取消后只许收尾到 CANCELLED 或 SKIPPED，不许再推进处理。
 */
interface IntakeJobPipeline {
    /**
     * 观察批次。批次不存在时发 null，如实反映，不编造空批次。
     * completedCount 由单件状态计数派生（终态 SAVED、SKIPPED、CANCELLED
     * 之和，FAILED 可重试不算完成），不单独维护计数防漂移。
     */
    fun observeJob(jobId: String): Flow<IntakeJob?>

    /** 观察批次内全部未删除单件，按入队顺序。 */
    fun observeItems(jobId: String): Flow<List<IntakeItemRecord>>

    /** 观察批次内各状态件数，批量 x/y 进度用。 */
    fun observeStatusCounts(jobId: String): Flow<Map<IntakeItemStatus, Int>>

    /**
     * 新建批次并把照片哈希入队为 QUEUED 单件。
     * photoHash 幂等：同哈希已有未删除记录时不重复建行，返回既有单件 id；
     * 复用件属于旧批次，不出现在新批次的 observeItems 里，调用方按返回的
     * itemIds 对照。批内重复哈希同样只建一行。哈希为 null 时无法幂等，
     * 照常建行。job 的 totalCount 只数本次新建行数。
     */
    suspend fun enqueue(
        source: CaptureSource,
        photoHashes: List<String?>,
    ): Result<IntakeEnqueueResult>

    /**
     * 开始或恢复处理一个批次：校验批次存在且未取消，并把该批次停在
     * RECOGNIZING、SAVING 的中断件重置回 QUEUED，返回重置件数。
     * 识别本身由调用方逐件 beginRecognition 驱动，本方法不跑识别。
     */
    suspend fun start(jobId: String): Result<Int>

    /** 启动恢复：全部未取消批次的中断件（RECOGNIZING、SAVING）回 QUEUED，返回件数。 */
    suspend fun resetInterrupted(): Result<Int>

    /** QUEUED 到 RECOGNIZING。 */
    suspend fun beginRecognition(itemId: String): Result<Unit>

    /** RECOGNIZING 到 NEEDS_CONFIRMATION，落置信度与草稿 JSON，清失败信息。 */
    suspend fun markNeedsConfirmation(
        itemId: String,
        confidence: Float?,
        draftJson: String?,
    ): Result<Unit>

    /** QUEUED、RECOGNIZING、SAVING 到 FAILED，尝试次数加一并落失败码。 */
    suspend fun markFailed(
        itemId: String,
        code: IntakeFailureCode,
        message: String?,
    ): Result<Unit>

    /** 只许 FAILED 到 RECOGNIZING，清失败信息，尝试次数保留。 */
    suspend fun retry(itemId: String): Result<Unit>

    /** QUEUED、RECOGNIZING、NEEDS_CONFIRMATION、FAILED 到 SKIPPED。 */
    suspend fun skip(itemId: String): Result<Unit>

    /**
     * 取消整批：批次记取消时间，全部非终态件到 CANCELLED，
     * 已 SAVED、SKIPPED 的件保持不变。重复取消幂等成功。
     */
    suspend fun cancel(jobId: String): Result<Unit>

    /** NEEDS_CONFIRMATION 到 SAVING：确认入库开始，调用方随后建单品。 */
    suspend fun beginSaving(itemId: String): Result<Unit>

    /**
     * NEEDS_CONFIRMATION、SAVING 到 SAVED，记已入库单品 id。
     * 单品本体由调用方先建好再传 savedItemId，本接口不写衣橱单品表。
     * 已 SAVED 时重复调用幂等成功，返回原 savedItemId，不覆盖。
     */
    suspend fun confirm(itemId: String, savedItemId: String): Result<String>

    /** SAVING 到 NEEDS_CONFIRMATION：放弃本次保存，回到待确认。 */
    suspend fun cancelConfirmation(itemId: String): Result<Unit>
}

/** enqueue 结果：新批次 id 与每张照片对应的单件 id（复用件为既有 id）。 */
data class IntakeEnqueueResult(
    val jobId: String,
    val itemIds: List<String>,
)

/** 管线操作失败的统一异常类型，调用方按子类给用户提示。 */
sealed class IntakePipelineException(message: String) : Exception(message) {

    /** 批次或单件不存在（或已删除）。 */
    class NotFound(val kind: String, val id: String) :
        IntakePipelineException("$kind 不存在：$id")

    /** 当前状态不许迁移到目标状态，原状态保留。 */
    class IllegalTransition(
        val itemId: String,
        val from: IntakeItemStatus,
        val to: IntakeItemStatus,
    ) : IntakePipelineException("单件 $itemId 状态 $from 不能迁移到 $to")

    /** 批次已取消，不许再推进处理。 */
    class JobCancelled(val jobId: String) :
        IntakePipelineException("批次已取消：$jobId")
}
