package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.shuffle.ShuffleViewModel
import com.wenwen.wardrobe.ui.shuffle.shuffleLockNotice
import com.wenwen.wardrobe.ui.shuffle.shuffleSkipNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Issue #344：洗牌牌组状态迁 ViewModel 的状态回归。
 * 预期逐条对拆分前 ShuffleDeck 组合函数内的原默认值与文案，
 * 本 PR 行为零变化。
 */
class ShuffleViewModel344Test {

    @Test fun initialStateMatchesPreSplitDefaults() {
        val viewModel = ShuffleViewModel()
        assertEquals(0, viewModel.version)
        assertNull(viewModel.notice)
        assertFalse(viewModel.animating)
        assertFalse(viewModel.likeBusy)
        assertFalse(viewModel.gestureEligible)
        viewModel.bumpVersion()
        assertEquals(1, viewModel.version)
    }

    @Test fun skipNoticeOnlyWhenLockHint() {
        assertEquals(
            "跳过好几套了，可以锁定一件喜欢的再洗。",
            shuffleSkipNotice(showLockHint = true),
        )
        assertNull(shuffleSkipNotice(showLockHint = false))
    }

    @Test fun lockNoticeByNewLockState() {
        assertEquals(
            "已锁定针织打底，洗牌时保留它，其余继续换。",
            shuffleLockNotice(locked = true, itemName = "针织打底"),
        )
        assertEquals(
            "已取消锁定针织打底。",
            shuffleLockNotice(locked = false, itemName = "针织打底"),
        )
    }
}
