package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.match.MatchBuilderViewModel
import com.wenwen.wardrobe.ui.match.MatchCompleteOutcome
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSaveState
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchViewModel
import com.wenwen.wardrobe.ui.match.completeNotice
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.randomReplaceNotice
import com.wenwen.wardrobe.ui.match.saveNoRequestNotice
import com.wenwen.wardrobe.ui.match.toggleLockNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #344：搭配页状态迁 ViewModel 的状态回归。
 * 预期逐条对拆分前 MatchScreen 组合函数内的原判定与文案，
 * 本 PR 行为零变化，任何一条变红都说明拆分改了语义。
 */
class MatchViewModel344Test {

    @Test fun initialStateMatchesPreSplitDefaults() {
        val viewModel = MatchViewModel()
        assertNull(viewModel.notice)
        assertFalse(viewModel.unfavoriting)
        assertEquals(0, viewModel.version)
        viewModel.bumpVersion()
        assertEquals(1, viewModel.version)

        val builder = MatchBuilderViewModel()
        assertFalse(builder.completing)
        assertNull(builder.pickerSlot)
    }

    @Test fun pickerToggleSameSlotClosesOtherSlotSwitches() {
        val builder = MatchBuilderViewModel()
        builder.togglePicker(MatchSlot.TOP)
        assertEquals(MatchSlot.TOP, builder.pickerSlot)
        builder.togglePicker(MatchSlot.BOTTOM)
        assertEquals(MatchSlot.BOTTOM, builder.pickerSlot)
        builder.togglePicker(MatchSlot.BOTTOM)
        assertNull(builder.pickerSlot)
    }

    /** 锁定替换回归：随机换一件永不动锁定件，只换未锁定一件。 */
    @Test fun randomReplaceKeepsLockedItem() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = randomReplaceNotice(controller, saving = false)
        assertEquals("已随机换一件，锁定的没动。", notice)
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        val changed = MatchSlot.entries.count {
            controller.itemOf(it) != before[it]
        }
        assertEquals(1, changed)
    }

    /** 保存中短路优先：不调用随机替换，选择原样不动。 */
    @Test fun randomReplaceSavingShortCircuits() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = randomReplaceNotice(controller, saving = true)
        assertEquals("正在收藏，稍等一下再换。", notice)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test fun randomReplaceAllLockedNotice() {
        val controller = demoMatchController()
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = randomReplaceNotice(controller, saving = false)
        assertEquals("都锁定了，先取消一件的锁定再换。", notice)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test fun randomReplaceNoAlternativeNotice() {
        val onlyTop = demoMatchPool.first { it.slot == MatchSlot.TOP }
        val controller = MatchController(
            pool = listOf(onlyTop),
            initialSelections = mapOf(MatchSlot.TOP to onlyTop),
        )
        val notice = randomReplaceNotice(controller, saving = false)
        assertEquals("没有可换的单品，同部位要有备选才能换。", notice)
        assertEquals(onlyTop, controller.itemOf(MatchSlot.TOP))
    }

    @Test fun toggleLockNoticesAndEmptySlotKeepsNotice() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        // 演示初始上衣锁定：先解锁再锁定，文案按新锁态。
        assertEquals(
            "已取消锁定上衣。",
            toggleLockNotice(controller, MatchSlot.TOP, saving = false),
        )
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertEquals(
            "已锁定上衣，随机换一件不会动它。",
            toggleLockNotice(controller, MatchSlot.TOP, saving = false),
        )
        assertTrue(controller.isLocked(MatchSlot.TOP))
        // 空部位切换失败返回 null，调用方保持原提示。
        assertNull(
            toggleLockNotice(controller, MatchSlot.ACCESSORY, saving = false),
        )
        // 保存中先提示，不翻转锁态。
        assertEquals(
            "正在收藏，稍等一下再改锁定。",
            toggleLockNotice(controller, MatchSlot.TOP, saving = true),
        )
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    /** 锁定替换回归：亲手替换锁定部位放行且保持锁态。 */
    @Test fun manualReplaceLockedSlotKeepsLock() {
        val controller = demoMatchController()
        val alternative = controller.optionsOf(MatchSlot.TOP)
            .first { it.id != controller.itemOf(MatchSlot.TOP)?.id }
        assertTrue(controller.replace(MatchSlot.TOP, alternative))
        assertEquals(alternative, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertNotEquals("针织打底", controller.itemOf(MatchSlot.TOP)?.name)
    }

    @Test fun completeNoticeFourBranches() {
        assertEquals(
            "已补全空位，已选的单品没动。",
            completeNotice(MatchCompleteOutcome(true, emptyList())),
        )
        assertEquals(
            "补上了能补的空位，鞋、配饰还没有可补的单品。",
            completeNotice(
                MatchCompleteOutcome(
                    true,
                    listOf(MatchSlot.SHOES, MatchSlot.ACCESSORY),
                ),
            ),
        )
        assertEquals(
            "已经选齐了，想换一件用随机换一件。",
            completeNotice(MatchCompleteOutcome(false, emptyList())),
        )
        assertEquals(
            "鞋还没有可补的单品，先录入或手动挑选。",
            completeNotice(
                MatchCompleteOutcome(false, listOf(MatchSlot.SHOES)),
            ),
        )
    }

    @Test fun saveNoRequestNoticeBranches() {
        assertEquals(
            "已收藏，可在收藏里查看。",
            saveNoRequestNotice(MatchSaveState.Saved("outfit-1")),
        )
        assertEquals(
            "正在收藏，稍等一下。",
            saveNoRequestNotice(MatchSaveState.Saving),
        )
        assertEquals(
            "先选一件单品，再收藏搭配。",
            saveNoRequestNotice(MatchSaveState.Idle),
        )
        assertEquals(
            "先选一件单品，再收藏搭配。",
            saveNoRequestNotice(MatchSaveState.Failed("失败")),
        )
    }
}
