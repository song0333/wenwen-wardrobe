package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搭配页规则：锁定不动、空部位补齐、补全失败保留已选、只列未删除单品。 */
class MatchControllerTest {

    @Test
    fun demoMatchesDesignFiveItemsTopLocked() {
        val controller = demoMatchController()
        assertEquals(5, controller.selectedCount)
        assertEquals(100, controller.completionPercent)
        assertEquals("针织打底", controller.itemOf(MatchSlot.TOP)?.name)
        assertEquals("直筒西裤", controller.itemOf(MatchSlot.BOTTOM)?.name)
        assertEquals("羊绒大衣", controller.itemOf(MatchSlot.OUTERWEAR)?.name)
        assertEquals("乐福鞋", controller.itemOf(MatchSlot.SHOES)?.name)
        assertEquals("小号托特包", controller.itemOf(MatchSlot.ACCESSORY)?.name)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(1, controller.lockedCount)
    }

    @Test
    fun optionsListAllItemsForSlot() {
        val controller = demoMatchController()
        val topOptions = controller.optionsOf(MatchSlot.TOP)
        assertTrue(topOptions.any { it.name == "白衬衫" })
        assertEquals(demoMatchPool.count { it.slot == MatchSlot.TOP }, topOptions.size)
    }

    @Test
    fun aiCompleteKeepsLockedAndRotatesUnlocked() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        val beforeBottom = controller.itemOf(MatchSlot.BOTTOM)
        assertTrue(controller.aiComplete())
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertNotEquals(beforeBottom, controller.itemOf(MatchSlot.BOTTOM))
        assertEquals(100, controller.completionPercent)
    }

    @Test
    fun aiCompleteFillsEmptySlot() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertEquals(80, controller.completionPercent)
        assertTrue(controller.aiComplete())
        assertEquals("小号托特包", controller.itemOf(MatchSlot.ACCESSORY)?.name)
        assertEquals(100, controller.completionPercent)
    }

    @Test
    fun aiCompleteFailureKeepsSelections() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertFalse(controller.aiComplete(fail = true))
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    @Test
    fun lockedSlotCannotReplaceOrRotate() {
        val controller = demoMatchController()
        val alternative = controller.optionsOf(MatchSlot.TOP)[1]
        assertFalse(controller.replace(MatchSlot.TOP, alternative))
        assertFalse(controller.rotate(MatchSlot.TOP))
        assertEquals("针织打底", controller.itemOf(MatchSlot.TOP)?.name)
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertTrue(controller.replace(MatchSlot.TOP, alternative))
        assertEquals(alternative, controller.itemOf(MatchSlot.TOP))
    }

    @Test
    fun replaceRejectsWrongSlot() {
        val controller = demoMatchController()
        val shoes = controller.optionsOf(MatchSlot.SHOES).first()
        assertFalse(controller.replace(MatchSlot.BOTTOM, shoes))
        val whiteShirt = demoMatchPool.first { it.name == "白衬衫" }
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertTrue(controller.replace(MatchSlot.TOP, whiteShirt))
    }

    @Test
    fun randomReplaceOneSkipsLocked() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        assertTrue(controller.randomReplaceOne())
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        // 全部锁定后随机换一件无事可做
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertFalse(controller.randomReplaceOne())
    }

    @Test
    fun emptySlotCannotLockAndSaveNeedsComplete() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertFalse(controller.toggleLock(MatchSlot.ACCESSORY))
        assertFalse(controller.save())
        assertFalse(controller.saved)
        assertTrue(controller.aiComplete())
        assertTrue(controller.save())
        assertTrue(controller.saved)
    }

    @Test
    fun initialSelectionWithWrongSlotIsRejected() {
        val shoes = demoMatchPool.first { it.slot == MatchSlot.SHOES }
        val controller = MatchController(
            pool = demoMatchPool,
            initialSelections = mapOf(MatchSlot.TOP to shoes),
        )
        assertNull(controller.itemOf(MatchSlot.TOP))
        assertEquals(0, controller.selectedCount)
    }

    @Test
    fun aiCompleteAllLockedKeepsSavedAndReturnsFalse() {
        val controller = demoMatchController()
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertTrue(controller.save())
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertFalse(controller.aiComplete())
        assertTrue(controller.saved)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test
    fun aiCompleteNoAlternativeKeepsSavedAndReturnsFalse() {
        val only = MatchSlot.entries.map { slot ->
            demoMatchPool.first { it.slot == slot }
        }
        val controller = MatchController(
            pool = only,
            initialSelections = only.associateBy { it.slot },
        )
        assertTrue(controller.save())
        assertFalse(controller.aiComplete())
        assertTrue(controller.saved)
    }

    @Test
    fun outerwearSlotOrderAndEmptyOuterwearBlocksSave() {
        assertEquals(
            listOf("上衣", "下装", "外套", "鞋", "配饰"),
            MatchSlot.entries.map { it.label },
        )
        val controller = demoMatchController(emptySlot = MatchSlot.OUTERWEAR)
        assertNull(controller.itemOf(MatchSlot.OUTERWEAR))
        assertEquals(80, controller.completionPercent)
        assertFalse(controller.save())
        assertTrue(controller.aiComplete())
        assertEquals("羊绒大衣", controller.itemOf(MatchSlot.OUTERWEAR)?.name)
        assertEquals(100, controller.completionPercent)
        assertTrue(controller.save())
    }

    /**
     * 穿了记录后台信号影响补全排序（Issue #132）：无信号时下装轮换到
     * 牛仔裤；牛仔裤穿得多、半裙没穿过时，补全改选半裙。空配饰部位
     * 同样选穿得最少的包。锁定上衣不受信号影响。
     */
    @Test
    fun aiCompleteRanksByWearSignal() {
        val plain = demoMatchController()
        assertTrue(plain.aiComplete())
        assertEquals("bottom-jeans", plain.itemOf(MatchSlot.BOTTOM)?.id)

        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        controller.wearSignals = mapOf(
            "bottom-jeans" to WearSignal(count = 9, lastWornEpochDay = 20_000L),
            "bottom-trousers" to WearSignal(count = 3, lastWornEpochDay = 19_990L),
            "bag-tote" to WearSignal(count = 5, lastWornEpochDay = 20_000L),
            "bag-canvas" to WearSignal(count = 1, lastWornEpochDay = 19_900L),
            "top-knit" to WearSignal(count = 99, lastWornEpochDay = 20_000L),
        )
        assertTrue(controller.aiComplete())
        assertEquals("bottom-skirt", controller.itemOf(MatchSlot.BOTTOM)?.id)
        assertEquals("bag-underarm", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertEquals("top-knit", controller.itemOf(MatchSlot.TOP)?.id)
    }

    @Test
    fun uiStatesAreDistinct() {
        val states: List<MatchUiState> = listOf(
            MatchUiState.Loading,
            MatchUiState.EmptyWardrobe,
            MatchUiState.Error("已选单品都保留着，网络好了再重试。"),
            MatchUiState.Content,
        )
        assertEquals(4, states.distinct().size)
    }
}
