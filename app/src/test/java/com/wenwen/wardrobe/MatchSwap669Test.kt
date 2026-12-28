package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchSwapOutcome
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #669：类别二级页直达试穿只保留本件锁定；试穿换一套
 * 锁定件不动、亲手留空不回填、无备选明示且不改状态。
 */
class MatchSwap669Test {

    @Test fun categoryUseClearsOtherLocksKeepsOnlyAnchor() {
        val controller = demoMatchController()
        assertTrue(controller.isLocked(MatchSlot.TOP))
        val bottom = controller.itemOf(MatchSlot.BOTTOM)!!
        assertTrue(controller.selectAndLock(bottom, clearOtherLocks = true))
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertEquals(listOf(bottom.id), controller.lockedItemIds())
    }

    @Test fun coreMissingSlotsGateDirectTryOn() {
        val controller = demoMatchController(emptySlot = MatchSlot.BOTTOM)
        assertEquals(
            listOf(MatchSlot.BOTTOM),
            controller.coreMissingSlots(),
        )
        // 亲手留空算用户选择，不拦直达试穿。
        assertTrue(controller.clearSlot(MatchSlot.BOTTOM))
        assertTrue(controller.coreMissingSlots().isEmpty())
        // 外套与鞋缺失不拦。
        val noShoes = demoMatchController(emptySlot = MatchSlot.SHOES)
        assertTrue(noShoes.coreMissingSlots().isEmpty())
    }

    @Test fun swapKeepsLockedAndExplicitEmptyChangesOthers() {
        val controller = demoMatchController()
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        val currentIds = controller.selectedItemIds()
        val lockedTop = controller.itemOf(MatchSlot.TOP)!!
        val outcome = controller.swapTryOnOutfit(
            currentItemIds = currentIds,
            lockedItemIds = setOf(lockedTop.id),
            explicitEmptySlots = setOf(MatchSlot.SHOES),
            random = Random(669),
        )
        assertTrue(outcome is MatchSwapOutcome.Swapped)
        val swapped = outcome as MatchSwapOutcome.Swapped
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        // 亲手留空的鞋不回填。
        assertFalse(MatchSlot.SHOES in swapped.changedSlots)
        assertNull(controller.itemOf(MatchSlot.SHOES))
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        assertTrue(swapped.changedSlots.isNotEmpty())
        assertTrue(swapped.outfit.items.any { it.id == lockedTop.id })
    }

    @Test fun swapFillsUnlockedEmptySlot() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val currentIds = controller.selectedItemIds()
        val outcome = controller.swapTryOnOutfit(
            currentItemIds = currentIds,
            lockedItemIds = controller.lockedItemIds().toSet(),
            explicitEmptySlots = emptySet(),
            random = Random(7),
        )
        assertTrue(outcome is MatchSwapOutcome.Swapped)
        assertTrue(controller.itemOf(MatchSlot.SHOES) != null)
    }

    @Test fun swapNoAlternativeLeavesStateUntouched() {
        // 每部位只有一件的池：无任何可换备选。
        val pool = listOf(
            demoMatchPool.first { it.slot == MatchSlot.TOP },
            demoMatchPool.first { it.slot == MatchSlot.BOTTOM },
            demoMatchPool.first { it.slot == MatchSlot.OUTERWEAR },
            demoMatchPool.first { it.slot == MatchSlot.SHOES },
        )
        val controller = MatchController(
            pool = pool,
            initialSelections = MatchSlot.entries.associateWith { slot ->
                pool.firstOrNull { it.slot == slot }
            },
            initialLocked = setOf(MatchSlot.TOP),
        )
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val revisionBefore = controller.revision
        val outcome = controller.swapTryOnOutfit(
            currentItemIds = controller.selectedItemIds(),
            lockedItemIds = controller.lockedItemIds().toSet(),
            explicitEmptySlots = emptySet(),
            random = Random(1),
        )
        assertTrue(outcome is MatchSwapOutcome.NoAlternative)
        assertEquals(
            before,
            MatchSlot.entries.associateWith { controller.itemOf(it) },
        )
        assertEquals(revisionBefore, controller.revision)
    }

    @Test fun swapAllLockedOrEmptyExplainsUnlockFirst() {
        val controller = demoMatchController()
        val ids = controller.selectedItemIds()
        val outcome = controller.swapTryOnOutfit(
            currentItemIds = ids,
            lockedItemIds = ids.toSet(),
            explicitEmptySlots = emptySet(),
            random = Random(2),
        )
        assertTrue(outcome is MatchSwapOutcome.NoAlternative)
        assertTrue(
            (outcome as MatchSwapOutcome.NoAlternative).message
                .contains("解锁"),
        )
    }

    @Test fun swapNeverPutsDressUnderTop() {
        repeat(40) { seed ->
            val controller = demoMatchController()
            controller.swapTryOnOutfit(
                currentItemIds = controller.selectedItemIds(),
                lockedItemIds = controller.lockedItemIds().toSet(),
                explicitEmptySlots = emptySet(),
                random = Random(seed),
            )
            if (controller.itemOf(MatchSlot.TOP) != null) {
                assertFalse(
                    controller.itemOf(MatchSlot.BOTTOM)?.category ==
                        Category.DRESS,
                )
            }
        }
    }

    @Test fun swapUnknownOutfitExplainsWithoutMutation() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val outcome = controller.swapTryOnOutfit(
            currentItemIds = listOf("not-in-pool"),
            lockedItemIds = emptySet(),
            explicitEmptySlots = emptySet(),
        )
        assertTrue(outcome is MatchSwapOutcome.NoAlternative)
        assertEquals(
            before,
            MatchSlot.entries.associateWith { controller.itemOf(it) },
        )
    }
}
