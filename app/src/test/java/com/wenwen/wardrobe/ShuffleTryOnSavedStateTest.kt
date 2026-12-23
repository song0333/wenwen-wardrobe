package com.wenwen.wardrobe

import androidx.compose.runtime.saveable.SaverScope
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.ShuffleSavedState
import com.wenwen.wardrobe.ui.shuffle.ShuffleSavedStateSaver
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.tryon.TryOnController
import com.wenwen.wardrobe.ui.tryon.TryOnGenerationState
import com.wenwen.wardrobe.ui.tryon.TryOnSavedState
import com.wenwen.wardrobe.ui.tryon.TryOnSavedStateSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #188：洗牌游标/锁定/用完与试穿分段/生成恢复。 */
class ShuffleTryOnSavedStateTest {

    private val saverScope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun outfit(id: String, prefix: String): TodayOutfit = TodayOutfit(
        id = id,
        weatherLine = "测试",
        reason = "测试理由。",
        // 五件部位各异，与真实牌组一致：锁定按部位存（Issue #307），
        // 全标同一部位会让锁一个部位派生出全部下标（Issue #514）。
        items = listOf(
            GarmentKind.COAT,
            GarmentKind.TOP,
            GarmentKind.BOTTOM,
            GarmentKind.SHOES,
            GarmentKind.BAG,
        ).mapIndexed { slot, kind ->
            TodayItem(
                name = "$prefix-$slot",
                detail = "米白",
                kind = kind,
                id = "$prefix-item-$slot",
            )
        },
    )

    private val deck = listOf(
        outfit("outfit-1", "a"),
        outfit("outfit-2", "b"),
        outfit("outfit-3", "c"),
        outfit("outfit-4", "d"),
    )

    @Test fun shuffleCursorLockAndCountsRestore() {
        val controller = ShuffleController(deck)
        controller.like()
        controller.skip()
        controller.selectSlot(2)
        assertTrue(controller.toggleLockSelected())
        val saved = controller.snapshot()

        val restored = ShuffleController(deck)
        restored.restoreSavedState(saved)
        assertEquals("3 / 4", restored.pageLabel)
        assertEquals(setOf(2), restored.lockedSlots)
        assertEquals("c-item-2", restored.current.items[2].id)
        assertEquals(1, restored.likedOutfits.size)
        assertEquals(1, restored.skippedCount)
        assertFalse(restored.finished)
    }

    @Test fun shuffleFinishedRestoresWithoutLooping() {
        val controller = ShuffleController(deck)
        repeat(4) { controller.skip() }
        assertTrue(controller.finished)
        val restored = ShuffleController(deck)
        restored.restoreSavedState(controller.snapshot())
        assertTrue(restored.finished)
        assertEquals("4 / 4", restored.pageLabel)
        assertFalse(restored.skip())
    }

    @Test fun shuffleCursorClampsWhenDeckShrinksAndDropsMissingLock() {
        val saved = ShuffleSavedState(
            cursorOutfitId = "gone",
            cursorIndex = 9,
            lockedItemIdsBySlot = mapOf(1 to "gone-item"),
            finished = true,
        )
        val restored = ShuffleController(deck.take(2))
        restored.restoreSavedState(saved)
        assertEquals("2 / 2", restored.pageLabel)
        assertTrue(restored.lockedSlots.isEmpty())
        assertTrue(restored.finished)
    }

    @Test fun shuffleSaverRoundTripsAndUnknownSchemaFallsBack() {
        val saved = ShuffleSavedState(
            cursorOutfitId = "outfit-3",
            cursorIndex = 2,
            cursorItemIds = setOf("c-item-0", "c-item-1"),
            lockedItemIdsBySlot = mapOf(2 to "c-item-2"),
            lockedSlots = setOf(2),
            likedOutfitIds = setOf("outfit-1"),
            skippedCount = 1,
            finished = false,
            selectedSlot = 2,
        )
        val encoded = with(saverScope) { with(ShuffleSavedStateSaver) { save(saved) } }
        assertEquals(saved, ShuffleSavedStateSaver.restore(encoded!!))

        val restored = ShuffleController(deck)
        restored.restoreSavedState(saved.copy(schemaVersion = 99))
        assertEquals("1 / 4", restored.pageLabel)
    }

    @Test fun demoLockWithBlankItemIdRestoresBySlot() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.selectSlot(1)
        assertTrue(controller.toggleLockSelected())
        val restored = ShuffleController(demoShuffleOutfits)
        assertTrue(restored.isFreshSession)
        restored.restoreSavedState(controller.snapshot())
        assertEquals(setOf(1), restored.lockedSlots)
        assertFalse(restored.isFreshSession)
    }

    @Test fun freshSessionIgnoresRoomLikedSync() {
        val restored = ShuffleController(deck)
        restored.setLikedOutfits(listOf(deck[0]))
        assertTrue(restored.isFreshSession)
    }

    @Test fun tryOnGeneratingRestoresAsRetryableFailure() {
        val controller = TryOnController(deck)
        controller.startGeneration()
        val saved = controller.snapshot()
        assertEquals(TryOnSavedState.KIND_GENERATING, saved.generationKind)

        val restored = TryOnController(deck)
        restored.restoreSavedState(saved)
        assertFalse(restored.isGenerating)
        assertTrue(restored.generation is TryOnGenerationState.Failed)
        restored.retryGeneration()
        assertTrue(restored.isGenerating)
    }

    @Test fun tryOnLegacySegmentNormalizesAndMismatchedOutfitKeepsGeneration() {
        val saved = TryOnSavedState(
            segment = "LAYERS",
            outfitId = "other-outfit",
            generationKind = TryOnSavedState.KIND_GENERATING,
        )
        val restored = TryOnController(deck)
        restored.restoreSavedState(saved)
        // 旧保存态图层段归一单线（Issue #525），不丢搭配、不恢复生成态
        assertTrue(restored.generation is TryOnGenerationState.Ready)
    }

    @Test fun tryOnLegacyFailureMessageMigratesExplodedCopy() {
        // Issue #525 终审：旧版本保存的分解文案恢复时迁移，不再上屏。
        val saved = TryOnSavedState(
            segment = "EXPLODED",
            outfitId = deck.first().id,
            generationKind = TryOnSavedState.KIND_FAILED,
            failureMessage = "试穿图没生成成功，先看分解图。",
        )
        val restored = TryOnController(deck)
        restored.restoreSavedState(saved)
        val failed = restored.generation as TryOnGenerationState.Failed
        assertEquals("试穿图没生成成功，先看本套单品。", failed.message)
    }

    @Test fun tryOnSaverRoundTripsAndUnknownSchemaFallsBack() {
        val saved = TryOnSavedState(
            segment = "EXPLODED",
            outfitId = "outfit-1",
            generationKind = TryOnSavedState.KIND_FAILED,
            failureMessage = "没生成成功",
        )
        val encoded = with(saverScope) { with(TryOnSavedStateSaver) { save(saved) } }
        // 旧分段值经 Saver 恢复归一单线（Issue #525），其余字段原样。
        assertEquals(saved.copy(segment = "ON_BODY"), TryOnSavedStateSaver.restore(encoded!!))

        val restored = TryOnController(deck)
        restored.restoreSavedState(saved.copy(schemaVersion = 99))
        assertTrue(restored.generation is TryOnGenerationState.Ready)
    }
}
