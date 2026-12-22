package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueueViewModel
import com.wenwen.wardrobe.ui.tryon.TryOnOptimisticState
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #346：试穿队列状态迁 ViewModel 的状态回归。
 * 预期逐条对拆分前 TryOnScreen 组合函数内的原转移逻辑，
 * 本 PR 行为零变化，任何一条变红都说明拆分改了语义。
 */
class TryOnViewModel346Test {

    private fun record(
        state: TryOnRemoteState,
        ackPending: Boolean = false,
        cancelUnconfirmed: Boolean = false,
    ) = TryOnRemoteRecord(
        id = "req-1",
        state = state,
        ackPending = ackPending,
        cancelUnconfirmed = cancelUnconfirmed,
        outfitId = "outfit-1",
    )

    private fun pageState(
        phase: TryOnPagePhase,
        record: TryOnRemoteRecord? = null,
    ) = TryOnPageState(phase = phase, record = record)

    @Test fun initialStateMatchesPreSplitDefaults() {
        val manual = TryOnManualQueueViewModel()
        assertTrue(manual.queueRequests.isEmpty())
        assertNull(manual.queueNotice)

        val semi = TryOnSemiAutoViewModel()
        assertTrue(semi.semiRecords.isEmpty())
        assertNull(semi.pageState)
        assertNull(semi.optimistic)
        assertNull(semi.cancelRequestedOutfitId)
        assertEquals(0L, semi.sendSeq)
        assertNull(semi.optimisticOutfitId)
        assertFalse(semi.showConsent)
        assertFalse(semi.pendingSemiUpload)
        assertFalse(semi.hasPersonPhoto)
        assertFalse(semi.showPersonPreview)
        assertNull(semi.pendingPersonBytes)
        assertFalse(semi.pendingPersonSuspect)
        assertNull(semi.previousPhase)
        assertFalse(semi.hasActiveSemi)
    }

    @Test fun hasActiveSemiDerivedFromRecords() {
        val semi = TryOnSemiAutoViewModel()
        semi.semiRecords = listOf(record(TryOnRemoteState.DONE))
        assertFalse(semi.hasActiveSemi)
        semi.semiRecords = listOf(record(TryOnRemoteState.QUEUED))
        assertTrue(semi.hasActiveSemi)
        semi.semiRecords = listOf(
            record(TryOnRemoteState.DONE, ackPending = true),
        )
        assertTrue(semi.hasActiveSemi)
        semi.semiRecords = listOf(
            record(TryOnRemoteState.CANCELLED, cancelUnconfirmed = true),
        )
        assertTrue(semi.hasActiveSemi)
    }

    @Test fun outfitChangeClearsOptimisticButKeepsCancelMark() {
        val semi = TryOnSemiAutoViewModel()
        semi.optimistic = TryOnOptimisticState.SENDING
        semi.optimisticOutfitId = "outfit-1"
        semi.cancelRequestedOutfitId = "outfit-1"
        semi.onCurrentOutfitChanged("outfit-1")
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
        semi.onCurrentOutfitChanged("outfit-2")
        assertNull(semi.optimistic)
        assertNull(semi.optimisticOutfitId)
        // 取消标记保留，原套落盘后仍走墓碑取消（Issue #438）。
        assertEquals("outfit-1", semi.cancelRequestedOutfitId)
        // 无乐观套时换套不误清。
        semi.optimistic = TryOnOptimisticState.CANCELLING
        semi.onCurrentOutfitChanged("outfit-3")
        assertEquals(TryOnOptimisticState.CANCELLING, semi.optimistic)
    }

    @Test fun sendingHandoverClearsOnlyAfterRealRecordTakesOver() {
        val semi = TryOnSemiAutoViewModel()
        fun sendingWith(state: TryOnPageState?) {
            semi.optimistic = TryOnOptimisticState.SENDING
            semi.pageState = state
            semi.onPageStateHandover("outfit-1")
        }
        // 还没发出去的本地待发送不清发送中。
        sendingWith(
            pageState(
                TryOnPagePhase.QUEUED,
                record(TryOnRemoteState.LOCAL_PENDING),
            ),
        )
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
        sendingWith(
            pageState(TryOnPagePhase.QUEUED, record(TryOnRemoteState.QUEUED)),
        )
        assertNull(semi.optimistic)
        sendingWith(pageState(TryOnPagePhase.GENERATING))
        assertNull(semi.optimistic)
        sendingWith(pageState(TryOnPagePhase.RESULT_READY))
        assertNull(semi.optimistic)
        // 失败态不清发送中，失败提示路径自己清（同拆分前）。
        sendingWith(pageState(TryOnPagePhase.FAILED))
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
    }

    @Test fun cancellingHandoverClearsOptimisticAndCancelMark() {
        val semi = TryOnSemiAutoViewModel()
        fun cancellingWith(phase: TryOnPagePhase) {
            semi.optimistic = TryOnOptimisticState.CANCELLING
            semi.optimisticOutfitId = "outfit-1"
            semi.cancelRequestedOutfitId = "outfit-1"
            semi.pageState = pageState(phase)
            semi.onPageStateHandover("outfit-2")
        }
        cancellingWith(TryOnPagePhase.GENERATING)
        assertEquals(TryOnOptimisticState.CANCELLING, semi.optimistic)
        assertEquals("outfit-1", semi.cancelRequestedOutfitId)
        cancellingWith(TryOnPagePhase.CANCELLED)
        assertNull(semi.optimistic)
        assertNull(semi.cancelRequestedOutfitId)
        cancellingWith(TryOnPagePhase.FAILED)
        assertNull(semi.optimistic)
        assertNull(semi.cancelRequestedOutfitId)
        cancellingWith(TryOnPagePhase.RESULT_READY)
        assertNull(semi.optimistic)
        assertNull(semi.cancelRequestedOutfitId)
    }

    @Test fun phaseChangeSignalsNoticeClearOnlyOnRealChange() {
        val semi = TryOnSemiAutoViewModel()
        assertFalse(semi.onPhaseChanged(null))
        assertNull(semi.previousPhase)
        // 首次有 phase 不清提示。
        assertFalse(semi.onPhaseChanged(TryOnPagePhase.READY))
        assertEquals(TryOnPagePhase.READY, semi.previousPhase)
        assertFalse(semi.onPhaseChanged(TryOnPagePhase.READY))
        assertTrue(semi.onPhaseChanged(TryOnPagePhase.QUEUED))
        assertEquals(TryOnPagePhase.QUEUED, semi.previousPhase)
        // phase 变空不清提示也不丢 previousPhase。
        assertFalse(semi.onPhaseChanged(null))
        assertEquals(TryOnPagePhase.QUEUED, semi.previousPhase)
    }

    @Test fun primaryClickOptimisticByPhaseAndSendSeqMonotonic() {
        val semi = TryOnSemiAutoViewModel()
        semi.pageState = pageState(TryOnPagePhase.READY)
        assertTrue(semi.onPrimaryClicked("outfit-1", nowMillis = 1_000L))
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
        assertEquals("outfit-1", semi.optimisticOutfitId)
        assertEquals(1_000L, semi.sendSeq)
        // 已有乐观态连点不发新请求，序号不动。
        assertFalse(semi.onPrimaryClicked("outfit-1", nowMillis = 2_000L))
        assertEquals(1_000L, semi.sendSeq)

        // 同毫秒连点靠 +1 区分，序号单调递增。
        semi.optimistic = null
        assertTrue(semi.onPrimaryClicked("outfit-1", nowMillis = 500L))
        assertEquals(1_001L, semi.sendSeq)

        // 生成中点击不给乐观态，但仍走上传入口做同套幂等拦截。
        semi.optimistic = null
        semi.optimisticOutfitId = null
        semi.pageState = pageState(TryOnPagePhase.GENERATING)
        assertTrue(semi.onPrimaryClicked("outfit-1", nowMillis = 3_000L))
        assertNull(semi.optimistic)
        assertNull(semi.optimisticOutfitId)

        // 本地待发送重试给乐观态；已排队不给。
        semi.pageState = pageState(
            TryOnPagePhase.QUEUED,
            record(TryOnRemoteState.LOCAL_PENDING),
        )
        assertTrue(semi.onPrimaryClicked("outfit-1", nowMillis = 4_000L))
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
        semi.optimistic = null
        semi.pageState = pageState(
            TryOnPagePhase.QUEUED,
            record(TryOnRemoteState.QUEUED),
        )
        assertTrue(semi.onPrimaryClicked("outfit-1", nowMillis = 5_000L))
        assertNull(semi.optimistic)
    }

    @Test fun beginSendingIfIdleDoesNotStealExistingOptimistic() {
        val semi = TryOnSemiAutoViewModel()
        semi.beginSendingIfIdle("outfit-1")
        assertEquals(TryOnOptimisticState.SENDING, semi.optimistic)
        assertEquals("outfit-1", semi.optimisticOutfitId)
        semi.optimistic = TryOnOptimisticState.CANCELLING
        semi.beginSendingIfIdle("outfit-2")
        assertEquals(TryOnOptimisticState.CANCELLING, semi.optimistic)
        assertEquals("outfit-1", semi.optimisticOutfitId)
    }

    @Test fun clearCancelRequestOnlyForMatchingOutfit() {
        val semi = TryOnSemiAutoViewModel()
        semi.cancelRequestedOutfitId = "outfit-1"
        semi.clearCancelRequestFor("outfit-2")
        assertEquals("outfit-1", semi.cancelRequestedOutfitId)
        semi.clearCancelRequestFor(null)
        assertEquals("outfit-1", semi.cancelRequestedOutfitId)
        semi.clearCancelRequestFor("outfit-1")
        assertNull(semi.cancelRequestedOutfitId)
    }

    @Test fun importedResultPicksLatestDoneOfCurrentOutfit() {
        val manual = TryOnManualQueueViewModel()
        fun request(
            id: String,
            outfitId: String,
            createdAt: Long,
            status: TryOnRequestStatus,
        ) = TryOnRequest(
            id = id,
            createdAtMillis = createdAt,
            outfitId = outfitId,
            itemNames = listOf("上装"),
            status = status,
        )
        manual.queueRequests = listOf(
            request("tryon-00000001", "outfit-1", 100L, TryOnRequestStatus.DONE),
            request("tryon-00000002", "outfit-1", 300L, TryOnRequestStatus.PENDING),
            request("tryon-00000003", "outfit-1", 200L, TryOnRequestStatus.DONE),
            request("tryon-00000004", "outfit-2", 400L, TryOnRequestStatus.DONE),
        )
        val picked = manual.importedResultFor("outfit-1") { File(it.id) }
        assertEquals("tryon-00000003", picked?.first?.id)
        assertEquals("tryon-00000003", picked?.second?.name)
        // 文件解析不出来就不展示，不退而求其次挑旧的（同拆分前）。
        assertNull(manual.importedResultFor("outfit-1") { null })
        assertNull(manual.importedResultFor(null) { File(it.id) })
        assertNull(manual.importedResultFor("outfit-9") { File(it.id) })
    }
}
