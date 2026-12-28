package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.tryon.TryOnOptimisticState
import com.wenwen.wardrobe.ui.tryon.tryOnCategoryLabel
import com.wenwen.wardrobe.ui.tryon.tryOnElapsedClockLabel
import com.wenwen.wardrobe.ui.tryon.tryOnStatusZoneModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Issue #654：生成中粉紫渐变蒙版忙碌判定、真实计时与部位标注。
 * 状态只在蒙版说一遍，本地待发送不误判生成中，不编百分比。
 */
class TryOnGradientMask654Test {

    private fun record(state: TryOnRemoteState) = TryOnRemoteRecord(
        id = "req-654",
        state = state,
        outfitId = "outfit-1",
        enqueuedAtMillis = 1_000_000L,
        updatedAtMillis = 1_000_000L,
    )

    private fun state(phase: TryOnPagePhase, record: TryOnRemoteRecord? = null) =
        TryOnPageState(phase = phase, record = record)

    @Test fun busyMaskLabelsCoverGeneratingStates() {
        assertEquals(
            "生成中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
            ).busyMaskLabel,
        )
        assertEquals(
            "排队中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.QUEUED)),
            ).busyMaskLabel,
        )
        assertEquals(
            "取回中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.RESULT_READY, record(TryOnRemoteState.RESULT_READY)),
            ).busyMaskLabel,
        )
        assertEquals(
            "发送中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                optimistic = TryOnOptimisticState.SENDING,
            ).busyMaskLabel,
        )
        assertEquals(
            "正在取消",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
                optimistic = TryOnOptimisticState.CANCELLING,
            ).busyMaskLabel,
        )
        assertEquals(
            "生成中",
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                legacyGenerating = true,
            ).busyMaskLabel,
        )
    }

    @Test fun localPendingAndIdleStatesHaveNoMask() {
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.LOCAL_PENDING)),
            ).busyMaskLabel,
        )
        assertNull(tryOnStatusZoneModel(state(TryOnPagePhase.READY)).busyMaskLabel)
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.RESULT_READY, record(TryOnRemoteState.DONE)),
            ).busyMaskLabel,
        )
        assertNull(
            tryOnStatusZoneModel(
                state(TryOnPagePhase.FAILED, record(TryOnRemoteState.FAILED)),
            ).busyMaskLabel,
        )
    }

    @Test fun elapsedClockLabelIsRealTime() {
        assertEquals("0:00", tryOnElapsedClockLabel(1_000L, 1_000L))
        assertEquals("0:00", tryOnElapsedClockLabel(2_000L, 1_000L))
        assertEquals("1:02", tryOnElapsedClockLabel(0L, 62_000L))
        assertEquals("3:01", tryOnElapsedClockLabel(0L, 181_500L))
        assertEquals("1:02:03", tryOnElapsedClockLabel(0L, 3_723_000L))
    }

    @Test fun categoryLabelsForItemStrip() {
        assertEquals("外套", tryOnCategoryLabel(Category.OUTERWEAR))
        assertEquals("上衣", tryOnCategoryLabel(Category.TOP))
        assertEquals("下装", tryOnCategoryLabel(Category.BOTTOM))
        assertEquals("连衣裙", tryOnCategoryLabel(Category.DRESS))
        assertEquals("鞋", tryOnCategoryLabel(Category.SHOES))
        assertEquals("单品", tryOnCategoryLabel(null))
    }

    @Test fun primarySubtitlesAreNotColloquial() {
        val ready = tryOnStatusZoneModel(state(TryOnPagePhase.READY))
        assertEquals("生成上身效果图", ready.primary.subtitle)
        val generating = tryOnStatusZoneModel(
            state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
        )
        assertEquals("生成完成后显示上身效果图", generating.primary.subtitle)
    }
}
