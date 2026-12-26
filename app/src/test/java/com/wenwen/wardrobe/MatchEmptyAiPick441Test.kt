package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSavedStateSaver
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Issue #441：选择页留空 / AI 挑。亲手留空 AI 不回填、AI 挑填入带
 * 一句话理由、锁定下手动三操作放行且锁态保持、随机与 AI 自动改
 * 仍被锁拦、留空与锁态一起存档恢复。
 */
class MatchEmptyAiPick441Test {

    @Test fun explicitEmptyNotRefilledByAiComplete() {
        val controller = demoMatchController()
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        val outcome = controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.SHOES))
        assertFalse(MatchSlot.SHOES in outcome.missingSlots)
        assertFalse(MatchSlot.ACCESSORY in outcome.missingSlots)
    }

    @Test fun aiPickFillsSlotWithOneSentenceReason() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val outcome = controller.aiPickForSlot(MatchSlot.SHOES)
        assertTrue(outcome.changed)
        assertNotNull(controller.itemOf(MatchSlot.SHOES))
        assertEquals(controller.itemOf(MatchSlot.SHOES)?.id, outcome.item?.id)
        assertTrue(outcome.reason.isNotBlank())
        assertFalse(controller.isExplicitEmpty(MatchSlot.SHOES))
    }

    @Test fun lockedSlotManualOpsAllowedAndLockKept() {
        val controller = demoMatchController()
        // demo 控制器上衣默认锁定
        assertTrue(controller.isLocked(MatchSlot.TOP))
        val otherTop = demoMatchPool.first {
            it.slot == MatchSlot.TOP && it.id != controller.itemOf(MatchSlot.TOP)?.id
        }
        assertTrue(controller.replace(MatchSlot.TOP, otherTop))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.clearSlot(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.isExplicitEmpty(MatchSlot.TOP))
        val outcome = controller.aiPickForSlot(MatchSlot.TOP)
        assertTrue(outcome.changed)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertNotNull(controller.itemOf(MatchSlot.TOP))
    }

    @Test fun randomAndAiCompleteStillRespectLock() {
        val controller = demoMatchController()
        val lockedTopId = controller.itemOf(MatchSlot.TOP)?.id
        repeat(20) { controller.randomReplaceOne(Random(it)) }
        assertEquals(lockedTopId, controller.itemOf(MatchSlot.TOP)?.id)
        // 锁定留空后 AI 补全不回填
        assertTrue(controller.clearSlot(MatchSlot.TOP))
        controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.TOP))
    }

    @Test fun aiPickFailureRestoresExplicitEmpty() {
        // 终审 P1：已留空部位 AI 挑失败，留空标记恢复不被补全回填
        val poolWithoutShoes = demoMatchPool.filter {
            it.slot != MatchSlot.SHOES
        }
        val controller = MatchController(
            pool = poolWithoutShoes,
            initialSelections = MatchSlot.entries.associateWith { slot ->
                poolWithoutShoes.firstOrNull { it.slot == slot }
            },
            initialExplicitEmpty = setOf(MatchSlot.SHOES),
        )
        val outcome = controller.aiPickForSlot(MatchSlot.SHOES)
        assertFalse(outcome.changed)
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    @Test fun explicitEmptyAndLockSurviveSavedState() {
        val controller = demoMatchController()
        assertTrue(controller.clearSlot(MatchSlot.TOP))
        val state = controller.savedState(menuExpanded = false)
        assertTrue("TOP" in state.explicitEmptySlots)
        assertTrue("TOP" in state.lockedSlots)
        val scope = object : androidx.compose.runtime.saveable.SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(MatchSavedStateSaver) { scope.save(state) }
        val restored = MatchSavedStateSaver.restore(saved!!)
        assertNotNull(restored)
        assertTrue("TOP" in restored!!.explicitEmptySlots)
        assertTrue("TOP" in restored.lockedSlots)

        val fresh = MatchController(pool = demoMatchPool)
        fresh.restoreSavedState(restored)
        assertTrue(fresh.isExplicitEmpty(MatchSlot.TOP))
        assertTrue(fresh.isLocked(MatchSlot.TOP))
        fresh.aiComplete()
        assertNull(fresh.itemOf(MatchSlot.TOP))
    }
}
