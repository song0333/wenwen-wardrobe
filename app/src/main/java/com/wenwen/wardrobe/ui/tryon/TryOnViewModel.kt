package com.wenwen.wardrobe.ui.tryon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import java.io.File

/**
 * 试穿页队列状态持有类（Issue #346）。
 *
 * 只迁状态所有权与纯状态转移，行为零变化：不继承 AndroidX
 * ViewModel、不引入 viewModelScope，仍由组合函数 remember 持有，
 * 离页丢弃、配置变更重建、协程随 rememberCoroutineScope 取消，
 * 与拆分前完全一致。IO 编排（上传、轮询、launcher、分享、导航）
 * 仍留在 TryOnScreen，只读写这里的字段。
 *
 * 按拆分前的 remember key 分两个持有类，不合并生命周期：
 * 手动队列状态原为 remember(manualQueue)，半自动状态原为
 * remember(semiAuto)，各自独立重置。currentOutfit 原为无 key
 * remember，不是队列状态，仍留在组合函数。
 */
class TryOnManualQueueViewModel {

    /** 手动队列请求记录，宿主注入控制器后由页面加载刷新。 */
    var queueRequests by mutableStateOf<List<TryOnRequest>>(emptyList())

    /** 队列临时提示，状态区已表达的不重复说（Issue #438）。 */
    var queueNotice by mutableStateOf<String?>(null)

    /**
     * 本套最新已导入结果图（拆分前在组合函数内派生）：
     * 只认本套已完成请求里最新一条，文件解析不出来就不展示。
     */
    fun importedResultFor(
        outfitId: String?,
        resultFile: (TryOnRequest) -> File?,
    ): Pair<TryOnRequest, File>? = queueRequests
        .filter {
            it.outfitId == outfitId &&
                it.status == TryOnRequestStatus.DONE
        }
        .maxByOrNull { it.createdAtMillis }
        ?.let { request -> resultFile(request)?.let { request to it } }
}

/**
 * 半自动队列状态（Issue #346）：记录、页面状态契约、乐观瞬时态、
 * 取消标记、同意与人物照弹窗态，字段与初始值同拆分前逐一对应。
 */
class TryOnSemiAutoViewModel {

    var semiRecords by mutableStateOf<List<TryOnRemoteRecord>>(emptyList())

    // 本套页面状态契约（Issue #420 片 1）：状态行与主按钮的唯一来源，
    // 记录或当前套变化时重算，等待时长只在刷新时更新不做假进度。
    var pageState by mutableStateOf<TryOnPageState?>(null)

    // 乐观瞬时态（Issue #438）：点击同步置位，真实记录交接后清除；
    // 发送中取消先记标记，落盘后走墓碑取消，不假装没发过。
    var optimistic by mutableStateOf<TryOnOptimisticState?>(null)

    // 取消标记绑定原发送搭配 id（Issue #438）：换套不串扰新单。
    var cancelRequestedOutfitId by mutableStateOf<String?>(null)

    var sendSeq by mutableStateOf(0L)

    var optimisticOutfitId by mutableStateOf<String?>(null)

    var showConsent by mutableStateOf(false)

    var pendingSemiUpload by mutableStateOf(false)

    // 人物照预览确认（Issue #437）：待确认新照只在内存，确认才落槽。
    var hasPersonPhoto by mutableStateOf(false)

    var showPersonPreview by mutableStateOf(false)

    var pendingPersonBytes by mutableStateOf<ByteArray?>(null)

    var pendingPersonSuspect by mutableStateOf(false)

    // 临时提示被新状态覆盖（Issue #438）：状态区已表达的不重复说。
    var previousPhase by mutableStateOf<TryOnPagePhase?>(null)

    /** 前台轮询开关（Issue #265）：有待处理请求才轮询，派生不存储。 */
    val hasActiveSemi: Boolean
        get() = semiRecords.any {
            it.state.isActive || it.ackPending || it.cancelUnconfirmed
        }

    fun clearCancelRequestFor(outfitId: String?) {
        if (cancelRequestedOutfitId == outfitId) {
            cancelRequestedOutfitId = null
        }
    }

    /**
     * 发送中换套（Issue #438）：乐观态只属于原套，清掉不串套；
     * 取消标记保留，原套落盘后仍走墓碑取消。
     */
    fun onCurrentOutfitChanged(outfitId: String?) {
        if (optimisticOutfitId != null && optimisticOutfitId != outfitId) {
            optimistic = null
            optimisticOutfitId = null
        }
    }

    /**
     * 乐观态交接（Issue #438）：真实记录进入排队/生成/取回后
     * 清发送中，取消收敛到终态后清取消中，不双源打架。
     */
    fun onPageStateHandover(currentOutfitId: String?) {
        when (optimistic) {
            TryOnOptimisticState.SENDING -> if (
                pageState?.phase == TryOnPagePhase.GENERATING ||
                pageState?.phase == TryOnPagePhase.RESULT_READY ||
                (pageState?.phase == TryOnPagePhase.QUEUED &&
                    pageState?.record?.state !=
                    TryOnRemoteState.LOCAL_PENDING)
            ) {
                optimistic = null
            }
            TryOnOptimisticState.CANCELLING -> if (
                pageState?.phase == TryOnPagePhase.CANCELLED ||
                pageState?.phase == TryOnPagePhase.FAILED ||
                pageState?.phase == TryOnPagePhase.RESULT_READY
            ) {
                optimistic = null
                clearCancelRequestFor(optimisticOutfitId ?: currentOutfitId)
            }
            null -> Unit
        }
    }

    /**
     * phase 真变化时返回 true，调用方清临时提示（Issue #438）；
     * previousPhase 只在 phase 非空时更新，时机同拆分前。
     */
    fun onPhaseChanged(phase: TryOnPagePhase?): Boolean {
        val changed = previousPhase != null &&
            phase != null && phase != previousPhase
        if (phase != null) previousPhase = phase
        return changed
    }

    /** 同意/人物照续发路径也立即给发送反馈（Issue #438）。 */
    fun beginSendingIfIdle(outfitId: String) {
        if (optimistic == null) {
            optimistic = TryOnOptimisticState.SENDING
            optimisticOutfitId = outfitId
        }
    }

    /**
     * 主按钮点击同步乐观反馈（Issue #438，≤200ms 首帧）。
     * 返回 false 表示已有乐观态、本次点击不发请求；返回 true 时
     * 调用方随即走原上传入口，顺序与拆分前一致。
     */
    fun onPrimaryClicked(currentOutfitId: String?, nowMillis: Long): Boolean {
        if (optimistic != null) return false
        // 记点击时刻（Issue #438）：上传入口在控制器锁内只清
        // 点击之前的旧取消意图，不误杀新单也不丢本次取消。
        // 序号以毫秒时刻为底单调递增（Issue #438）：页面重建
        // 后新序号必大于旧意图，同毫秒连点靠 +1 区分。
        sendSeq = maxOf(nowMillis, sendSeq + 1)
        val state = pageState
        val canOptimistic = when (state?.phase) {
            TryOnPagePhase.READY, TryOnPagePhase.FAILED -> true
            TryOnPagePhase.CANCELLED, TryOnPagePhase.RESULT_READY ->
                state.canSubmitNew
            TryOnPagePhase.QUEUED ->
                state.record?.state == TryOnRemoteState.LOCAL_PENDING
            else -> false
        }
        if (canOptimistic) {
            optimistic = TryOnOptimisticState.SENDING
            optimisticOutfitId = currentOutfitId
        }
        return true
    }
}
