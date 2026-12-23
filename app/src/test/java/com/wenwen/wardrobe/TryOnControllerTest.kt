package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.tryon.TryOnController
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnResultSeenTracker
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TryOnControllerTest {

    @Test fun singleLineHasNoSegmentSwitchAndNeverRegeneratesOnSwap() {
        // Issue #525 单线：无分段切换，换一套不重新生成、单品不变
        val controller = TryOnController(demoTodayOutfits)
        assertEquals(0, controller.generationCount)
        assertEquals("羊绒大衣", controller.current.items.first().name)
        assertEquals(5, controller.current.items.size)
    }

    @Test fun swapChangesOutfitWithoutGeneratingAndStopsAtLast() {
        val controller = TryOnController(demoTodayOutfits)
        assertEquals("1 / 4", controller.pageLabel)
        assertTrue(controller.swap())
        assertEquals("2 / 4", controller.pageLabel)
        // 换一套先确认单品，不自动生成真人图
        assertEquals(0, controller.generationCount)
        assertTrue(controller.swap())
        assertTrue(controller.swap())
        assertEquals("4 / 4", controller.pageLabel)
        assertTrue(controller.swapExhausted)
        assertFalse(controller.swap())
        assertEquals("4 / 4", controller.pageLabel)
    }

    @Test fun confirmLocksOutfitAndGeneratesOnlyAtFinalize() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        controller.confirm()
        assertTrue(controller.confirmed)
        assertFalse(controller.canSwap)
        // 定版才生成
        assertEquals(1, controller.generationCount)
        assertTrue(controller.isGenerating)
        // 生成中不能换一套，重复确认不重复生成
        assertFalse(controller.swap())
        controller.confirm()
        assertEquals(1, controller.generationCount)
        controller.completeGeneration()
        assertEquals(TryOnGenerationState.Ready, controller.generation)
    }

    @Test fun confirmOnBodyWithReadyImageDoesNotRegenerate() {
        val controller = TryOnController(demoTodayOutfits)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(0, controller.generationCount)
        assertEquals(TryOnGenerationState.Ready, controller.generation)
    }

    @Test fun swapConfirmStillStartsGeneration() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        // 换套后新套还没有试穿图，定版不能跳过生成
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(1, controller.generationCount)
        assertTrue(controller.isGenerating)
    }

    @Test fun cancelConfirmStartsGenerationAgain() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        controller.startGeneration()
        controller.cancelGeneration()
        assertEquals(TryOnGenerationState.Ready, controller.generation)
        // 取消后仍无图，定版要重新生成，不能被 Ready 骗过去
        controller.confirm()
        assertEquals(2, controller.generationCount)
        assertTrue(controller.isGenerating)
    }

    @Test fun completedImageConfirmDoesNotRegenerate() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        controller.startGeneration()
        controller.completeGeneration()
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(1, controller.generationCount)
        assertEquals(TryOnGenerationState.Ready, controller.generation)
    }

    @Test fun slowHintAtThirtySecondsAndTimeoutAtSixtyKeepsItems() {
        val controller = TryOnController(demoTodayOutfits)
        controller.startGeneration()
        controller.advanceGeneration(29)
        var generating = controller.generation as TryOnGenerationState.Generating
        assertFalse(generating.showSlowHint)
        controller.advanceGeneration(1)
        generating = controller.generation as TryOnGenerationState.Generating
        assertTrue(generating.showSlowHint)
        controller.advanceGeneration(30)
        assertTrue(controller.generation is TryOnGenerationState.Failed)
        // 失败保留确认区和已选单品
        assertEquals(5, controller.current.items.size)
    }

    @Test fun failureRetryAndCancelKeepOutfit() {
        val controller = TryOnController(demoTodayOutfits)
        controller.startGeneration()
        controller.failGeneration()
        assertTrue(controller.generation is TryOnGenerationState.Failed)
        controller.retryGeneration()
        assertTrue(controller.isGenerating)
        assertEquals(2, controller.generationCount)
        controller.cancelGeneration()
        assertEquals(TryOnGenerationState.Ready, controller.generation)
        assertEquals("1 / 4", controller.pageLabel)
    }

    @Test fun likeAndFavoriteResetOnSwap() {
        val controller = TryOnController(demoTodayOutfits)
        controller.toggleLike()
        controller.toggleFavorite()
        assertTrue(controller.liked)
        assertTrue(controller.favorited)
        assertTrue(controller.swap())
        assertFalse(controller.liked)
        assertFalse(controller.favorited)
    }

    @Test fun resultSeenOnlyWhenDoneImageActuallyVisible() {
        // Issue #525 终审：旧图可见、完成图 bitmap 未就绪时不清红点。
        val tracker = TryOnResultSeenTracker()
        assertNull(tracker.onFrame("a", candidateKey = null, visibleKey = null))
        assertNull(tracker.onFrame("a", candidateKey = "done-1", visibleKey = null))
        assertEquals("done-1", tracker.onFrame("a", "done-1", "done-1"))
        assertNull(tracker.onFrame("a", "done-1", "done-1"))
    }

    @Test fun resultSeenSwapToExistingResultNeverClearsEvenWhenBitmapLate() {
        val tracker = TryOnResultSeenTracker()
        assertNull(tracker.onFrame("a", null, null))
        // 换到已有结果的 b 套，bitmap 未就绪；迟到后仍不记 seen。
        assertNull(tracker.onFrame("b", candidateKey = "done-b", visibleKey = null))
        assertNull(tracker.onFrame("b", "done-b", "done-b"))
        // 同套新完成身份不同，实际显示时记一次。
        assertNull(tracker.onFrame("b", candidateKey = "done-b2", visibleKey = null))
        assertEquals("done-b2", tracker.onFrame("b", "done-b2", "done-b2"))
    }

    @Test fun resultSeenSwapIdentityAndBitmapBothLateNeverClears() {
        // Issue #525 终审：换套时来源已在、记录身份与 bitmap 都晚到。
        val tracker = TryOnResultSeenTracker()
        assertNull(tracker.onFrame("a", null, null))
        assertNull(
            tracker.onFrame("b", candidateKey = null, visibleKey = null, sourceExists = true),
        )
        assertNull(
            tracker.onFrame("b", candidateKey = "done-b", visibleKey = null, sourceExists = true),
        )
        assertNull(tracker.onFrame("b", "done-b", "done-b", sourceExists = true))
        // 之后同套新完成仍记一次。
        assertEquals(
            "done-b2",
            tracker.onFrame("b", "done-b2", "done-b2", sourceExists = true),
        )
    }

    @Test fun resultSeenInitialEntryLateBitmapStillClears() {
        val tracker = TryOnResultSeenTracker()
        assertNull(tracker.onFrame("a", candidateKey = "done-1", visibleKey = null))
        assertEquals("done-1", tracker.onFrame("a", "done-1", "done-1"))
    }
}
