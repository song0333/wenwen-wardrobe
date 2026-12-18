package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodaySwipe
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.today.todaySubtitle
import com.wenwen.wardrobe.ui.today.todaySwipeDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayControllerTest {

    @Test fun demoOutfitsHaveFiveItemsAndOneLineReason() {
        assertEquals(4, demoTodayOutfits.size)
        demoTodayOutfits.forEach { outfit ->
            assertEquals(5, outfit.items.size)
            assertTrue(outfit.reason.length <= 30)
            assertTrue(outfit.weatherLine.isNotBlank())
        }
        assertEquals("羊绒大衣", demoTodayOutfits.first().items.first().name)
    }

    @Test fun swapMovesToNextOutfitAndStopsAtLast() {
        val controller = TodayController(demoTodayOutfits)
        assertEquals("1 / 4", controller.pageLabel)
        assertTrue(controller.swap())
        assertEquals("2 / 4", controller.pageLabel)
        assertTrue(controller.swap())
        assertTrue(controller.swap())
        assertEquals("4 / 4", controller.pageLabel)
        assertTrue(controller.swapExhausted)
        // 换完保留当前套，不循环回第一套
        assertFalse(controller.swap())
        assertEquals("4 / 4", controller.pageLabel)
    }

    @Test fun swipeDecisionLeftNextRightPreviousBelowThresholdNone() {
        // 左滑（负位移）下一套、右滑上一套，阈值 56dp 换算后的像素口径
        assertEquals(TodaySwipe.NEXT, todaySwipeDecision(-56f, 56f))
        assertEquals(TodaySwipe.NEXT, todaySwipeDecision(-200f, 56f))
        assertEquals(TodaySwipe.PREVIOUS, todaySwipeDecision(56f, 56f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(-55f, 56f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(0f, 56f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(-200f, 0f))
    }

    @Test fun previousReturnsToEarlierOutfitAndStopsAtFirst() {
        val controller = TodayController(demoTodayOutfits)
        // 第一套右滑停住不循环
        assertFalse(controller.previous())
        assertEquals("1 / 4", controller.pageLabel)
        assertTrue(controller.swap())
        assertTrue(controller.swap())
        assertEquals("3 / 4", controller.pageLabel)
        controller.toggleLike()
        assertTrue(controller.previous())
        assertEquals("2 / 4", controller.pageLabel)
        assertFalse(controller.liked)
        // 换到最后一套再右滑，换完提示解除
        assertTrue(controller.swap())
        assertTrue(controller.swap())
        assertTrue(controller.swapExhausted)
        assertTrue(controller.previous())
        assertFalse(controller.swapExhausted)
        // 已确认后右滑停用
        controller.confirm()
        assertFalse(controller.previous())
    }

    @Test fun confirmLocksOutfitAndStopsSwap() {
        val controller = TodayController(demoTodayOutfits)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertFalse(controller.canSwap)
        assertFalse(controller.swap())
        assertEquals("1 / 4", controller.pageLabel)
        // 重复确认不改变状态
        controller.confirm()
        assertTrue(controller.confirmed)
    }

    @Test fun yesterdayConfirmOnlyRecordsOnce() {
        val controller = TodayController(demoTodayOutfits)
        assertNull(controller.yesterdayWore)
        controller.confirmYesterday(true)
        assertEquals(true, controller.yesterdayWore)
        controller.confirmYesterday(false)
        assertEquals(true, controller.yesterdayWore)
    }

    @Test fun likeAndFavoriteResetOnSwap() {
        val controller = TodayController(demoTodayOutfits)
        controller.toggleLike()
        controller.toggleFavorite()
        assertTrue(controller.liked)
        assertTrue(controller.favorited)
        assertTrue(controller.swap())
        assertFalse(controller.liked)
        assertFalse(controller.favorited)
    }

    @Test fun weatherFailureFallsBackToDateOnly() {
        assertEquals("12月17日 星期四", todaySubtitle(null, "12月17日 星期四"))
        assertEquals("12月17日 星期四", todaySubtitle(" ", "12月17日 星期四"))
        assertEquals(
            "今天 12°C 多云 · 微风，适合穿羊绒大衣",
            todaySubtitle("今天 12°C 多云 · 微风，适合穿羊绒大衣", "12月17日 星期四"),
        )
    }
}
