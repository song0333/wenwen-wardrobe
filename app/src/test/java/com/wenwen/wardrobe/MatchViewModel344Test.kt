package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.match.MatchCompleteOutcome
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSaveState
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchViewModel
import com.wenwen.wardrobe.ui.match.completeNotice
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.shuffleUnlockedNotice
import com.wenwen.wardrobe.ui.match.saveNoRequestNotice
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

    }

    /** 锁定替换回归：骰子洗牌永不动锁定件（Issue #520）。 */
    @Test fun shuffleUnlockedKeepsLockedItem() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = shuffleUnlockedNotice(controller, saving = false)
        assertTrue(notice.startsWith("已洗牌换了"))
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        val changed = MatchSlot.entries.count {
            controller.itemOf(it) != before[it]
        }
        assertTrue(changed >= 1)
    }

    /** 保存中短路优先：不调用洗牌，选择原样不动。 */
    @Test fun shuffleSavingShortCircuits() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = shuffleUnlockedNotice(controller, saving = true)
        assertEquals("正在收藏，稍等一下再洗牌。", notice)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test fun shuffleAllLockedNotice() {
        val controller = demoMatchController()
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val notice = shuffleUnlockedNotice(controller, saving = false)
        assertEquals("都锁定了，先取消一件的锁定再洗牌。", notice)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test fun shuffleNoAlternativeNotice() {
        val onlyTop = demoMatchPool.first { it.slot == MatchSlot.TOP }
        val controller = MatchController(
            pool = listOf(onlyTop),
            initialSelections = mapOf(MatchSlot.TOP to onlyTop),
        )
        val notice = shuffleUnlockedNotice(controller, saving = false)
        assertEquals("没有可洗牌的单品，同部位要有备选才能换。", notice)
        assertEquals(onlyTop, controller.itemOf(MatchSlot.TOP))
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
            "已经选齐了，想换一件横滑部位带或长按选动作。",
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
