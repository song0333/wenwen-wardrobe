package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodaySwipe
import com.wenwen.wardrobe.ui.today.TodayPreferenceState
import com.wenwen.wardrobe.ui.today.applyTodayPreference
import com.wenwen.wardrobe.ui.today.decodeTodayItemScores
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.today.encodeTodayItemScores
import com.wenwen.wardrobe.ui.today.todayOutfitKey
import com.wenwen.wardrobe.ui.today.captureTodayPreferenceUndo
import com.wenwen.wardrobe.ui.today.pickWeatherPackage
import com.wenwen.wardrobe.ui.today.todayDateLine
import com.wenwen.wardrobe.ui.today.undoTodayPreference
import com.wenwen.wardrobe.ui.today.todayShortItemName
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
            assertTrue(outfit.weatherLine.isBlank())
        }
        assertEquals("羊绒大衣", demoTodayOutfits.first().items.first().name)
        // 每日推荐演示 10 套（Issue #137），套套五件、id 不重复
        assertEquals(10, demoDailyOutfits.size)
        assertEquals(10, demoDailyOutfits.map { it.id }.distinct().size)
        demoDailyOutfits.forEach { outfit ->
            assertEquals(5, outfit.items.size)
            assertTrue(outfit.reason.length <= 30)
        }
    }

    @Test fun dailyTenSwipeThroughAndFinish() {
        val controller = TodayController(demoDailyOutfits)
        assertEquals("1 / 10", controller.pageLabel)
        // 左滑跳过、右滑喜欢都进下一套并计数
        assertEquals(demoDailyOutfits[0], controller.swipePreference(liked = false))
        assertEquals("2 / 10", controller.pageLabel)
        assertEquals(demoDailyOutfits[1], controller.swipePreference(liked = true))
        assertEquals(1, controller.skippedCount)
        assertEquals(1, controller.likedCount)
        assertEquals(true, controller.lastSwipeLiked)
        // 换一套只换不记态度（Issue #232）：不加不喜欢计数
        assertTrue(controller.swap())
        assertEquals(1, controller.skippedCount)
        assertEquals(1, controller.likedCount)
        assertEquals("4 / 10", controller.pageLabel)
        // 刷完剩余进入完成态，保留最后一套，不循环、不重复记录
        repeat(7) { controller.swipePreference(liked = true) }
        assertEquals("10 / 10", controller.pageLabel)
        assertTrue(controller.finished)
        assertFalse(controller.canSwap)
        assertNull(controller.swipePreference(liked = true))
        assertFalse(controller.swap())
        assertEquals(8, controller.likedCount)
    }

    @Test fun swipeDecisionLeftSkipRightLikeBelowThresholdNone() {
        // 左滑（负位移）不喜欢、右滑喜欢，阈值 72dp（Issue #363）
        // 换算后的像素口径：71 不提交，72 才提交
        assertEquals(TodaySwipe.SKIP, todaySwipeDecision(-72f, 72f))
        assertEquals(TodaySwipe.SKIP, todaySwipeDecision(-200f, 72f))
        assertEquals(TodaySwipe.LIKE, todaySwipeDecision(72f, 72f))
        assertEquals(TodaySwipe.LIKE, todaySwipeDecision(200f, 72f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(-71f, 72f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(71f, 72f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(0f, 56f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(-200f, 0f))
    }

    @Test fun shortItemNameTruncatesOverSixChars() {
        // Issue #363 单品短名一行 4-6 字，超长省略不改卡高
        assertEquals("羊绒大衣", todayShortItemName("羊绒大衣"))
        assertEquals("小号托特包", todayShortItemName("小号托特包"))
        assertEquals("浅灰色长款…", todayShortItemName("浅灰色长款针织开衫"))
        assertEquals("白衬衫", todayShortItemName("  白衬衫  "))
    }

    @Test fun singleOutfitStillCollectsPreferenceAndFinishes() {
        // 真实组合只有一套时也能左右滑收集喜好，不被套数门控禁用
        val controller = TodayController(listOf(demoDailyOutfits.first()))
        assertTrue(controller.canSwap)
        assertEquals(demoDailyOutfits.first(), controller.swipePreference(liked = true))
        assertTrue(controller.finished)
        assertEquals(1, controller.likedCount)
        assertEquals("1 / 1", controller.pageLabel)
    }

    @Test fun preferenceStateCollectsLikeSkipAndItemScores() {
        val outfit = demoDailyOutfits.first()
        val key = todayOutfitKey(outfit)
        var state = applyTodayPreference(TodayPreferenceState(), outfit, liked = true)
        assertEquals(setOf(key), state.likedOutfitKeys)
        assertTrue(state.skippedOutfitKeys.isEmpty())
        outfit.items.forEach { assertEquals(1, state.itemScores[it.id]) }
        // 同一套重复喜欢不重复计分
        state = applyTodayPreference(state, outfit, liked = true)
        outfit.items.forEach { assertEquals(1, state.itemScores[it.id]) }
        // 后滑覆盖先滑：同一套改跳过，喜欢记录移除、分数净为负一
        state = applyTodayPreference(state, outfit, liked = false)
        assertTrue(state.likedOutfitKeys.isEmpty())
        assertEquals(setOf(key), state.skippedOutfitKeys)
        outfit.items.forEach { assertEquals(-1, state.itemScores[it.id]) }
        // 再改回喜欢净为正一；分数钳制与编码往返，坏行跳过
        state = applyTodayPreference(state, outfit, liked = true)
        outfit.items.forEach { assertEquals(1, state.itemScores[it.id]) }
        val capped = applyTodayPreference(
            TodayPreferenceState(itemScores = outfit.items.associate { it.id to 5 }),
            outfit,
            liked = true,
        )
        outfit.items.forEach { assertEquals(5, capped.itemScores[it.id]) }
        state = capped
        assertEquals(
            state.itemScores,
            decodeTodayItemScores(encodeTodayItemScores(state.itemScores) + "坏行"),
        )
    }

    @Test fun confirmLocksOutfitAndStopsSwap() {
        val controller = TodayController(demoTodayOutfits)
        controller.confirm()
        assertTrue(controller.confirmed)
        assertFalse(controller.canSwap)
        assertFalse(controller.swap())
        assertEquals("1 / 4", controller.pageLabel)
        // 已确认后滑动不记录喜好
        assertNull(controller.swipePreference(liked = true))
        assertEquals(0, controller.likedCount)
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

    @Test fun savedFlagsArePerOutfitAndSetAfterWrite() {
        // Issue #169：收藏/喜欢初值来自 Room 标记，按套记不串套；
        // 回写成功后 set 更新当前套，滑走再滑回仍在。
        val outfits = listOf(
            demoDailyOutfits[0].copy(isFavorite = true),
            demoDailyOutfits[1].copy(isLiked = true),
        )
        val controller = TodayController(outfits)
        assertTrue(controller.favorited)
        assertFalse(controller.liked)
        controller.setLiked(true)
        assertTrue(controller.swipePreference(liked = false) != null)
        assertFalse(controller.favorited)
        assertTrue(controller.liked)
    }

    @Test fun asyncFlagWriteLandsOnOriginalOutfitNotCurrent() {
        // Issue #169 复评 P1：点收藏后滑到下一套，异步完成按套 id
        // 落状态，不把标记串到当前卡。
        val controller = TodayController(demoDailyOutfits.take(3))
        val firstId = controller.current.id
        assertTrue(controller.swipePreference(liked = false) != null)
        controller.setFavoritedFor(firstId, true)
        controller.setLikedFor(firstId, true)
        assertFalse(controller.favorited)
        assertFalse(controller.liked)
    }

    @Test fun dateLineUsesRealDateAndWeatherPickerPrefersExactName() {
        // Issue #232：日期按真实日期生成，不写死、不带假温度
        assertEquals(
            "12月20日 星期日",
            todayDateLine(java.time.LocalDate.of(2026, 12, 20)),
        )
        assertEquals(
            "1月1日 星期四",
            todayDateLine(java.time.LocalDate.of(2026, 1, 1)),
        )
        assertEquals(
            "pkg.weather",
            pickWeatherPackage(mapOf("pkg.a" to "天气通", "pkg.weather" to "天气")),
        )
        assertEquals(
            "pkg.a",
            pickWeatherPackage(mapOf("pkg.a" to "天气通", "pkg.b" to "日历")),
        )
        assertNull(pickWeatherPackage(mapOf("pkg.b" to "日历")))
    }

    @Test fun undoSwipeRestoresIndexCountsAndPreference() {
        // Issue #232：撤销恢复索引、完成态与计数，喜好分只反转这次
        val controller = TodayController(demoDailyOutfits.take(2))
        assertTrue(controller.swipePreference(liked = true) != null)
        assertTrue(controller.swipePreference(liked = false) != null)
        assertTrue(controller.finished)
        val undone = controller.undoSwipe()
        assertEquals(demoDailyOutfits[1], undone?.outfit)
        assertEquals(false, undone?.liked)
        assertFalse(controller.finished)
        assertTrue(controller.canSwap)
        assertEquals("2 / 2", controller.pageLabel)
        assertEquals(1, controller.likedCount)
        assertEquals(0, controller.skippedCount)
        assertEquals(true, controller.lastSwipeLiked)
        // 撤销凭据用完即失效，换一套后旧滑动不可撤销
        assertNull(controller.undoSwipe())

        val outfit = demoDailyOutfits.first()
        val before = TodayPreferenceState(
            itemScores = mapOf(outfit.items.first().id to 3),
        )
        val undo = captureTodayPreferenceUndo(before, outfit, liked = false)
        val after = applyTodayPreference(before, outfit, liked = false)
        // 期间另一套的写入保留，只反转这次操作
        val other = demoDailyOutfits[1]
        val withOther = applyTodayPreference(after, other, liked = true)
        val restored = undoTodayPreference(withOther, undo)
        assertEquals(3, restored.itemScores[outfit.items.first().id])
        assertTrue(restored.skippedOutfitKeys.isEmpty())
        assertEquals(setOf(todayOutfitKey(other)), restored.likedOutfitKeys)
        // 同向重复滑 delta 为零，撤销不误伤先前记录
        val repeatUndo = captureTodayPreferenceUndo(after, outfit, liked = false)
        assertEquals(0, repeatUndo.delta)
        assertEquals(after, undoTodayPreference(after, repeatUndo))

        // 分数饱和时撤销只减实际增量（终审 P2）：5 分右滑仍 5，
        // 撤销不能变成 4；-5 分左滑同理，撤销不能变成 -4。
        val saturated = TodayPreferenceState(
            itemScores = outfit.items.associate { it.id to 5 },
        )
        val satUndo = captureTodayPreferenceUndo(saturated, outfit, liked = true)
        val satAfter = applyTodayPreference(saturated, outfit, liked = true)
        assertEquals(saturated.itemScores, satAfter.itemScores)
        assertEquals(saturated, undoTodayPreference(satAfter, satUndo))
        val floor = TodayPreferenceState(
            itemScores = outfit.items.associate { it.id to -5 },
        )
        val floorUndo = captureTodayPreferenceUndo(floor, outfit, liked = false)
        val floorAfter = applyTodayPreference(floor, outfit, liked = false)
        assertEquals(floor, undoTodayPreference(floorAfter, floorUndo))
    }
}
