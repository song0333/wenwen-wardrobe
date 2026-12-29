package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.notice.TopNoticeKind
import com.wenwen.wardrobe.ui.notice.TopNoticeQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 顶部浮层单通道队列（Issue #547）：优先级、排队、脉冲、时序。 */
class TopNoticeQueueTest {
    @Test fun infoShowsAndDismisses() {
        val q = TopNoticeQueue()
        assertTrue(q.show("已锁定奶油开衫"))
        assertEquals("已锁定奶油开衫", q.current?.text)
        assertTrue(q.dismiss(q.current!!.seq))
        assertNull(q.current)
    }

    @Test fun errorPreemptsInfoAndInfoDoesNotReturn() {
        val q = TopNoticeQueue()
        q.show("已换一件")
        assertTrue(q.show("保存没成功", TopNoticeKind.ERROR))
        assertEquals("保存没成功", q.current?.text)
        q.dismiss(q.current!!.seq)
        assertNull(q.current)
    }

    @Test fun infoQueuesBehindErrorAndShowsAfter() {
        val q = TopNoticeQueue()
        q.show("保存没成功", TopNoticeKind.ERROR)
        assertFalse(q.show("已换一件"))
        assertEquals("保存没成功", q.current?.text)
        q.dismiss(q.current!!.seq)
        assertEquals("已换一件", q.current?.text)
    }

    @Test fun queuedSlotKeepsOnlyLatest() {
        val q = TopNoticeQueue()
        q.show("错误一", TopNoticeKind.ERROR)
        q.show("普通一")
        q.show("普通二")
        q.dismiss(q.current!!.seq)
        assertEquals("普通二", q.current?.text)
    }

    @Test fun repeatSameTextPulsesWithoutNewEntry() {
        val q = TopNoticeQueue()
        q.show("已锁定")
        val seq = q.current!!.seq
        assertTrue(q.show("已锁定"))
        assertEquals(seq, q.current?.seq)
        assertEquals(1, q.pulseSeq)
    }

    @Test fun durationsByKindAndAction() {
        val q = TopNoticeQueue()
        q.show("普通")
        assertEquals(3000L, q.current!!.durationMs)
        q.show("错误", TopNoticeKind.ERROR)
        assertEquals(5000L, q.current!!.durationMs)
        q.dismiss(q.current!!.seq)
        q.show("已移除", actionLabel = "撤销") {}
        assertEquals(5000L, q.current!!.durationMs)
    }

    @Test fun actionItemNotPreemptedByInfo() {
        val q = TopNoticeQueue()
        q.show("已移除", actionLabel = "撤销") {}
        assertFalse(q.show("普通一句"))
        assertEquals("已移除", q.current?.text)
    }

    @Test fun blankTextIgnoredAndStaleDismissNoop() {
        val q = TopNoticeQueue()
        assertFalse(q.show("  "))
        assertNull(q.current)
        q.show("一句")
        assertFalse(q.dismiss(9999))
        assertEquals("一句", q.current?.text)
    }

    @Test fun successKindDurationAndPreemptedByError() {
        val q = TopNoticeQueue()
        assertTrue(q.show("已添加 12 件", TopNoticeKind.SUCCESS))
        assertEquals(3000L, q.current!!.durationMs)
        assertTrue(q.show("导入失败", TopNoticeKind.ERROR))
        assertEquals(TopNoticeKind.ERROR, q.current?.kind)
    }

    @Test fun progressResidentAndTransientYieldsSecondSlot() {
        val q = TopNoticeQueue()
        assertTrue(q.showProgress("试穿生成中"))
        assertEquals(TopNoticeKind.PROGRESS, q.progress?.kind)
        assertEquals(Long.MAX_VALUE, q.progress!!.durationMs)
        // 普通提示不抢主槽，进次槽与进度并存。
        assertTrue(q.show("已收藏"))
        assertEquals("试穿生成中", q.progress?.text)
        assertEquals("已收藏", q.current?.text)
        // 进度不可被 dismiss 划走。
        assertFalse(q.dismiss(q.progress!!.seq))
        assertEquals("试穿生成中", q.progress?.text)
    }

    @Test fun progressUpdateInPlaceAndFinishMorphsSameSeq() {
        val q = TopNoticeQueue()
        q.showProgress("导入中")
        val seq = q.progress!!.seq
        q.showProgress("导入中，已完成一半")
        assertEquals(seq, q.progress?.seq)
        assertEquals("导入中，已完成一半", q.progress?.text)
        assertTrue(q.finishProgress("已添加 12 件", actionLabel = "查看") {})
        assertNull(q.progress)
        assertEquals(seq, q.current?.seq)
        assertEquals(TopNoticeKind.SUCCESS, q.current?.kind)
        assertEquals(5000L, q.current!!.durationMs)
    }

    @Test fun finishWithoutProgressFallsBackAndCancelClears() {
        val q = TopNoticeQueue()
        assertTrue(q.finishProgress("已添加", TopNoticeKind.SUCCESS))
        assertEquals(TopNoticeKind.SUCCESS, q.current?.kind)
        q.showProgress("生成中")
        assertTrue(q.cancelProgress())
        assertNull(q.progress)
        assertFalse(q.cancelProgress())
    }

    @Test fun finishProgressQueuesBehindErrorInsteadOfOverwriting() {
        val q = TopNoticeQueue()
        q.showProgress("导入中")
        q.show("保存没成功", TopNoticeKind.ERROR)
        assertTrue(q.finishProgress("已添加 12 件"))
        assertNull(q.progress)
        assertEquals("保存没成功", q.current?.text)
        q.dismiss(q.current!!.seq)
        assertEquals("已添加 12 件", q.current?.text)
        assertEquals(TopNoticeKind.SUCCESS, q.current?.kind)
    }

    @Test fun finishProgressMorphsOverOrdinaryNotice() {
        val q = TopNoticeQueue()
        q.showProgress("导入中")
        val seq = q.progress!!.seq
        q.show("已收藏")
        assertTrue(q.finishProgress("已添加 12 件", actionLabel = "查看") {})
        assertEquals(seq, q.current?.seq)
        assertEquals("已添加 12 件", q.current?.text)
    }
}
