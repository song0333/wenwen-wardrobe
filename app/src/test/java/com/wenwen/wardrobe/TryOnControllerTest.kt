package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.tryon.TryOnController
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TryOnControllerTest {

    @Test fun segmentSwitchOnlyChangesModeAndNeverRegenerates() {
        val controller = TryOnController(demoTodayOutfits)
        assertEquals(TryOnViewMode.ON_BODY, controller.mode)
        controller.selectMode(TryOnViewMode.EXPLODED)
        assertEquals(TryOnViewMode.EXPLODED, controller.mode)
        controller.selectMode(TryOnViewMode.LAYERS)
        assertEquals(TryOnViewMode.LAYERS, controller.mode)
        controller.selectMode(TryOnViewMode.ON_BODY)
        // 分段切换只换大图区，不重新生成，单品不变
        assertEquals(0, controller.generationCount)
        assertEquals("羊绒大衣", controller.current.items.first().name)
        assertEquals(5, controller.current.items.size)
    }

    @Test fun swapChangesOutfitWithoutGeneratingAndStopsAtLast() {
        val controller = TryOnController(demoTodayOutfits)
        assertEquals("1 / 4", controller.pageLabel)
        assertTrue(controller.swap())
        assertEquals("2 / 4", controller.pageLabel)
        // 换一套先看分解，不自动生成真人图
        assertEquals(TryOnViewMode.EXPLODED, controller.mode)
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
        assertEquals(TryOnViewMode.ON_BODY, controller.mode)
    }

    @Test fun confirmOnBodyWithReadyImageDoesNotRegenerate() {
        val controller = TryOnController(demoTodayOutfits)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(0, controller.generationCount)
        assertEquals(TryOnGenerationState.Ready, controller.generation)
    }

    @Test fun swapSelectOnBodyConfirmStillStartsGeneration() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        // 换套后手动切回上身段，新套还没有试穿图，定版不能跳过生成
        controller.selectMode(TryOnViewMode.ON_BODY)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(1, controller.generationCount)
        assertTrue(controller.isGenerating)
    }

    @Test fun cancelSelectOnBodyConfirmStartsGenerationAgain() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        controller.startGeneration()
        controller.cancelGeneration()
        assertEquals(TryOnGenerationState.Ready, controller.generation)
        // 取消后仍无图，切上身定版要重新生成，不能被 Ready 骗过去
        controller.selectMode(TryOnViewMode.ON_BODY)
        controller.confirm()
        assertEquals(2, controller.generationCount)
        assertTrue(controller.isGenerating)
    }

    @Test fun completedImageConfirmDoesNotRegenerate() {
        val controller = TryOnController(demoTodayOutfits)
        assertTrue(controller.swap())
        controller.startGeneration()
        controller.completeGeneration()
        controller.selectMode(TryOnViewMode.ON_BODY)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertEquals(1, controller.generationCount)
        assertEquals(TryOnGenerationState.Ready, controller.generation)
    }

    @Test fun slowHintAtThirtySecondsAndTimeoutAtSixtyKeepsExploded() {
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
        // 失败保留分解视图和已选单品
        assertEquals(TryOnViewMode.EXPLODED, controller.mode)
        assertEquals(5, controller.current.items.size)
    }

    @Test fun failureRetryAndCancelKeepOutfit() {
        val controller = TryOnController(demoTodayOutfits)
        controller.startGeneration()
        controller.failGeneration()
        assertTrue(controller.generation is TryOnGenerationState.Failed)
        assertEquals(TryOnViewMode.EXPLODED, controller.mode)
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
}
