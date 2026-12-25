package com.wenwen.wardrobe

import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.TodayPreferenceState
import com.wenwen.wardrobe.ui.today.TodayPreferenceStore
import com.wenwen.wardrobe.ui.today.TodaySavedState
import com.wenwen.wardrobe.ui.today.TodaySavedStateSaver
import com.wenwen.wardrobe.ui.today.TodaySwipe
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.applyTodayPreference
import com.wenwen.wardrobe.ui.today.captureTodayPreferenceUndo
import com.wenwen.wardrobe.ui.today.decodeTodayItemScores
import com.wenwen.wardrobe.ui.today.encodeTodayItemScores
import com.wenwen.wardrobe.ui.today.resolveTodaySavedState
import com.wenwen.wardrobe.ui.today.todayDateLine
import com.wenwen.wardrobe.ui.today.todayDeckKey
import com.wenwen.wardrobe.ui.today.todayOutfitKey
import com.wenwen.wardrobe.ui.today.todaySavedStateOf
import com.wenwen.wardrobe.ui.today.todayShortItemName
import com.wenwen.wardrobe.ui.today.todaySwipeDecision
import com.wenwen.wardrobe.ui.today.undoTodayPreference
import com.wenwen.wardrobe.ui.today.validated
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Issue #561（B2A）：TodayModels/TodayPreferenceStore 补分支。
 * 主流程对应「推荐」：洗牌滑动、换一套、确认、保存态恢复、喜好信号持久化。
 * ui 包不在 Kover 门禁口径内，本文件以行为矩阵为准，不报门禁分子分母。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TodayBranch561Test {

    private fun outfit(
        id: String,
        itemIds: List<String> = listOf("$id-a", "$id-b"),
        favorite: Boolean = false,
        liked: Boolean = false,
    ) = TodayOutfit(
        id = id, weatherLine = "", reason = "理由$id",
        items = itemIds.map { TodayItem(it, "细节", GarmentKind.TOP, id = it) },
        isFavorite = favorite, isLiked = liked,
    )

    private fun deck(n: Int = 3): List<TodayOutfit> =
        (1..n).map { outfit("o$it") }

    @Test fun controllerRequiresNonEmptyDeckAndItems() {
        try {
            TodayController(emptyList())
            fail("empty deck should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("至少要有一套"))
        }
        try {
            TodayController(listOf(outfit("x", itemIds = emptyList())))
            fail("empty items should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("至少一件"))
        }
    }

    @Test fun swipeSwapConfirmAndUndoFlow() {
        val c = TodayController(deck(3))
        assertEquals("o1", c.current.id)
        assertEquals("1 / 3", c.pageLabel)
        assertEquals(3, c.outfitCount)
        assertTrue(c.canSwap)
        assertFalse(c.canUndoSwipe)
        assertNull(c.confirmedOutfitId)
        assertNull(c.lastSwipeLiked)
        assertNull(c.yesterdayWore)

        // 右滑喜欢进下一套并计数；撤销原样恢复。
        assertEquals("o1", c.swipePreference(liked = true)?.id)
        assertEquals(1, c.likedCount)
        assertEquals(true, c.lastSwipeLiked)
        assertTrue(c.canUndoSwipe)
        val undone = c.undoSwipe()
        assertEquals("o1", undone?.outfit?.id)
        assertEquals(true, undone?.liked)
        assertEquals(0, c.likedCount)
        assertNull(c.lastSwipeLiked)
        assertNull(c.undoSwipe())

        // 左滑跳过；换一套只换不记态度且清撤销记录。
        assertEquals("o1", c.swipePreference(liked = false)?.id)
        assertEquals(1, c.skippedCount)
        assertTrue(c.swap())
        assertEquals("o3", c.current.id)
        assertEquals(1, c.skippedCount)
        assertEquals(0, c.likedCount)
        assertTrue(c.swapExhausted)
        assertFalse(c.canUndoSwipe)
        // 最后一套换一套返回 false 并保留当前套。
        assertFalse(c.swap())
        assertEquals("o3", c.current.id)
        // 最后一套滑过进入完成态，不再记录。
        assertEquals("o3", c.swipePreference(liked = true)?.id)
        assertTrue(c.finished)
        assertFalse(c.canSwap)
        assertNull(c.swipePreference(liked = true))
        assertFalse(c.advance())
        // 完成态撤销恢复到最后一套未完成。
        assertEquals("o3", c.undoSwipe()?.outfit?.id)
        assertFalse(c.finished)

        // 确认后滑动与换一套停用，重复确认不改变状态。
        c.confirm()
        assertTrue(c.confirmed)
        assertEquals("o3", c.confirmedOutfitId)
        assertNull(c.swipePreference(liked = false))
        assertFalse(c.swap())
        assertFalse(c.canUndoSwipe)
        assertNull(c.undoSwipe())
        c.confirm()
        assertEquals("o3", c.confirmedOutfitId)
    }

    @Test fun likedFavoriteOverridesFollowOutfitId() {
        val outfits = listOf(
            outfit("o1", favorite = true, liked = false),
            outfit("o2", favorite = false, liked = true),
        )
        val c = TodayController(outfits)
        assertTrue(c.favorited)
        assertFalse(c.liked)
        c.toggleLike()
        assertTrue(c.liked)
        c.toggleFavorite()
        assertFalse(c.favorited)
        // 按 id 回写不串卡；未知 id 忽略。
        c.setLikedFor("o2", false)
        c.setFavoritedFor("o2", true)
        c.setLikedFor("ghost", true)
        c.setFavoritedFor("ghost", true)
        assertTrue(c.swap())
        assertFalse(c.liked)
        assertTrue(c.favorited)
        c.setLiked(true)
        c.setFavorited(false)
        assertTrue(c.liked)
        assertFalse(c.favorited)
        // 昨天确认只记第一次。
        c.confirmYesterday(wore = true)
        c.confirmYesterday(wore = false)
        assertEquals(true, c.yesterdayWore)
    }

    @Test fun reconcileSameDeckKeepsProgressNewDeckResets() {
        val c = TodayController(deck(3))
        c.swipePreference(liked = true)
        c.setLikedFor("o2", true)
        val saved = todaySavedStateOf(c, c.deckKey, scrollOffset = -5)
        assertEquals(0, saved.scrollOffset)
        assertEquals("o2", saved.currentOutfitId)
        // 同牌组重发（套对象新建、标记与覆盖一致）：索引计数保留。
        val sameDeck = listOf(outfit("o1"), outfit("o2", liked = true), outfit("o3"))
        c.reconcileOutfits(sameDeck, c.deckKey, saved)
        assertEquals("o2", c.current.id)
        assertEquals(1, c.likedCount)
        assertTrue(c.liked)
        // 换牌组：按新保存态落点，旧计数清零，旧套覆盖清除。
        val newDeck = listOf(outfit("n1"), outfit("n2"))
        val newKey = todayDeckKey(newDeck)
        c.reconcileOutfits(newDeck, newKey, TodaySavedState(deckKey = newKey))
        assertEquals("n1", c.current.id)
        assertEquals(0, c.likedCount)
        assertFalse(c.liked)
        assertEquals(newKey, c.deckKey)
        try {
            c.reconcileOutfits(emptyList(), newKey, TodaySavedState())
            fail("empty reconcile should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("至少要有一套"))
        }
    }

    @Test fun savedStateValidatedAndResolveMatrix() {
        assertNull(TodaySavedState(schemaVersion = 2).validated())
        assertNull(TodaySavedState(schemaVersion = 0).validated())
        val cleaned = TodaySavedState(
            deckKey = "", currentOutfitId = "", currentIndex = -3,
            confirmedOutfitId = "", likedCount = -1, skippedCount = -2,
            scrollIndex = -1, scrollOffset = -9,
        ).validated()!!
        assertNull(cleaned.deckKey)
        assertNull(cleaned.currentOutfitId)
        assertNull(cleaned.confirmedOutfitId)
        assertEquals(0, cleaned.currentIndex)
        assertEquals(0, cleaned.likedCount)
        assertEquals(0, cleaned.scrollOffset)

        val outfits = deck(3)
        val key = todayDeckKey(outfits)
        assertFalse(key == todayDeckKey(outfits, isDemo = true))
        assertFalse(key == todayDeckKey(outfits.reversed()))
        // 确认锚点优先于当前锚点。
        val confirmed = resolveTodaySavedState(
            TodaySavedState(
                deckKey = key, currentOutfitId = "o1", confirmedOutfitId = "o3",
                likedCount = 1, skippedCount = 1, lastSwipeLiked = true,
                yesterdayWore = false, scrollOffset = 40,
            ),
            outfits, key,
        )
        assertEquals(2, confirmed.currentIndex)
        assertEquals("o3", confirmed.confirmedOutfitId)
        assertEquals(1, confirmed.likedCount)
        assertEquals(false, confirmed.yesterdayWore)
        assertEquals(40, confirmed.scrollOffset)
        // 确认套已删清确认，落当前锚点。
        val anchorGone = resolveTodaySavedState(
            TodaySavedState(deckKey = key, currentOutfitId = "o2", confirmedOutfitId = "gone"),
            outfits, key,
        )
        assertEquals(1, anchorGone.currentIndex)
        assertNull(anchorGone.confirmedOutfitId)
        // 双锚点失效按序号钳制；计数超套数整组重置。
        val clamped = resolveTodaySavedState(
            TodaySavedState(deckKey = key, currentIndex = 99, likedCount = 3, skippedCount = 1),
            outfits, key,
        )
        assertEquals(2, clamped.currentIndex)
        assertEquals(0, clamped.likedCount)
        assertEquals(0, clamped.skippedCount)
        // 完成态不在最后一套视为损坏丢弃；同牌组最后一套保留。
        val badFinished = resolveTodaySavedState(
            TodaySavedState(deckKey = key, currentOutfitId = "o1", finished = true),
            outfits, key,
        )
        assertFalse(badFinished.finished)
        val goodFinished = resolveTodaySavedState(
            TodaySavedState(deckKey = key, currentOutfitId = "o3", finished = true),
            outfits, key,
        )
        assertTrue(goodFinished.finished)
        // 换批重置计数、完成态与最近滑动，昨天确认保留。
        val newBatch = resolveTodaySavedState(
            TodaySavedState(
                deckKey = "old", currentOutfitId = "o3", finished = true,
                likedCount = 2, lastSwipeLiked = true, yesterdayWore = true,
            ),
            outfits, key,
        )
        assertFalse(newBatch.finished)
        assertEquals(0, newBatch.likedCount)
        assertNull(newBatch.lastSwipeLiked)
        assertEquals(true, newBatch.yesterdayWore)
        // 未知 schema 整份回退默认落点。
        val unknown = resolveTodaySavedState(
            TodaySavedState(schemaVersion = 9, currentIndex = 2), outfits, key,
        )
        assertEquals(0, unknown.currentIndex)
        try {
            resolveTodaySavedState(TodaySavedState(), emptyList(), key)
            fail("empty outfits should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("至少要有一套"))
        }
        // 控制器恢复保存态落点一致。
        val c = TodayController(outfits)
        c.restoreSavedState(
            TodaySavedState(deckKey = key, confirmedOutfitId = "o2", likedCount = 1),
            key,
        )
        assertEquals("o2", c.current.id)
        assertTrue(c.confirmed)
        assertEquals(1, c.likedCount)
    }

    @Test fun savedStateSaverRoundTripAndCorruption() {
        val state = TodaySavedState(
            deckKey = "k", currentOutfitId = "o2", currentIndex = 1,
            confirmedOutfitId = "o2", finished = true, likedCount = 2,
            skippedCount = 1, lastSwipeLiked = false, yesterdayWore = null,
            scrollIndex = 0, scrollOffset = 123,
        )
        @Suppress("UNCHECKED_CAST")
        val saved = with(TodaySavedStateSaver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(state)
        } as List<String>
        assertEquals(12, saved.size)
        assertEquals(state, TodaySavedStateSaver.restore(saved))
        // 三态与完成态损坏、数字损坏、未知 schema 都回默认，不猜测恢复。
        listOf(
            saved.toMutableList().also { it[8] = "x" },
            saved.toMutableList().also { it[9] = "2" },
            saved.toMutableList().also { it[5] = "yes" },
            saved.toMutableList().also { it[3] = "abc" },
            saved.toMutableList().also { it[0] = "9" },
            saved.dropLast(3),
        ).forEach { corrupted ->
            assertEquals(TodaySavedState(), TodaySavedStateSaver.restore(corrupted))
        }
        // 空 id 与负数经校验清洗后恢复。
        val cleaned = TodaySavedStateSaver.restore(
            listOf("1", "", "", "-2", "", "0", "-1", "0", "", "1", "0", "-5"),
        )!!
        assertNull(cleaned.currentOutfitId)
        assertEquals(0, cleaned.currentIndex)
        assertEquals(true, cleaned.yesterdayWore)
    }

    @Test fun preferenceApplyCaptureUndoMatrix() {
        val a = outfit("o1", itemIds = listOf("i2", "i1", ""))
        assertEquals(",i1,i2", todayOutfitKey(a))
        val empty = TodayPreferenceState()
        val liked = applyTodayPreference(empty, a, liked = true)
        assertEquals(setOf(todayOutfitKey(a)), liked.likedOutfitKeys)
        assertEquals(mapOf("i1" to 1, "i2" to 1), liked.itemScores)
        // 同向重复不重复计分，状态原样。
        assertEquals(liked, applyTodayPreference(liked, a, liked = true))
        // 反向覆盖净变化两分，方向互斥。
        val skipped = applyTodayPreference(liked, a, liked = false)
        assertTrue(skipped.likedOutfitKeys.isEmpty())
        assertEquals(setOf(todayOutfitKey(a)), skipped.skippedOutfitKeys)
        assertEquals(mapOf("i1" to -1, "i2" to -1), skipped.itemScores)
        // 分数钳制在 ±5，零分不留条目。
        val saturated = TodayPreferenceState(itemScores = mapOf("i1" to 5, "i2" to -5))
        val clamped = applyTodayPreference(saturated, a, liked = true)
        assertEquals(5, clamped.itemScores["i1"])
        assertEquals(-4, clamped.itemScores["i2"])

        // 撤销凭据：同向 delta 0、反向 ±2、饱和实际增量小于名义。
        assertEquals(0, captureTodayPreferenceUndo(liked, a, liked = true).delta)
        assertEquals(0, captureTodayPreferenceUndo(skipped, a, liked = false).delta)
        assertEquals(2, captureTodayPreferenceUndo(skipped, a, liked = true).delta)
        assertEquals(-2, captureTodayPreferenceUndo(liked, a, liked = false).delta)
        val undoSaturated = captureTodayPreferenceUndo(saturated, a, liked = true)
        assertEquals(0, undoSaturated.itemDeltas["i1"])
        assertEquals(1, undoSaturated.itemDeltas["i2"])
        // 撤销只反转本次，期间其他写入保留；delta 0 原样。
        val after = applyTodayPreference(empty, a, liked = true)
        val other = after.copy(itemScores = after.itemScores + ("other" to 3))
        val undo = captureTodayPreferenceUndo(empty, a, liked = true)
        val reverted = undoTodayPreference(other, undo)
        assertTrue(reverted.likedOutfitKeys.isEmpty())
        assertEquals(mapOf("other" to 3), reverted.itemScores)
        assertEquals(
            other,
            undoTodayPreference(other, captureTodayPreferenceUndo(liked, a, liked = true)),
        )
        // 撤销恢复跳过方向。
        val skipUndo = captureTodayPreferenceUndo(empty, a, liked = false)
        val skipAfter = applyTodayPreference(empty, a, liked = false)
        val skipReverted = undoTodayPreference(skipAfter, skipUndo)
        assertTrue(skipReverted.skippedOutfitKeys.isEmpty())
        assertTrue(skipReverted.itemScores.isEmpty())
    }

    @Test fun preferenceScoreCodecBadLinesSkipped() {
        assertEquals(
            setOf("i1:3", "i2:-2"),
            encodeTodayItemScores(mapOf("i1" to 3, "i2" to -2, "i3" to 0, "" to 4)),
        )
        assertEquals(
            mapOf("i1" to 5, "i2" to -5, "a:b" to 2),
            decodeTodayItemScores(
                setOf("i1:99", "i2:-99", "a:b:2", ":3", "i3:0", "i4:abc", "nocolon", ""),
            ),
        )
        assertTrue(decodeTodayItemScores(emptySet()).isEmpty())
        assertTrue(encodeTodayItemScores(emptyMap()).isEmpty())
    }

    @Test fun preferenceStorePersistsAcrossLoads() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences(TodayPreferenceStore.PREFS_NAME, 0).edit().clear().commit()
        assertEquals(TodayPreferenceState(), TodayPreferenceStore.load(context))
        val a = outfit("o1", itemIds = listOf("i1", "i2"))
        val recorded = TodayPreferenceStore.record(context, a, liked = true)
        assertEquals(recorded, TodayPreferenceStore.load(context))
        val undo = captureTodayPreferenceUndo(TodayPreferenceState(), a, liked = true)
        val reverted = TodayPreferenceStore.undo(context, undo)
        assertTrue(reverted.likedOutfitKeys.isEmpty())
        assertEquals(reverted, TodayPreferenceStore.load(context))
        // 滑动提示计数只增、钳到 3、负存量读回归零。
        assertEquals(0, TodayPreferenceStore.loadSwipeHintShownCount(context))
        repeat(5) { TodayPreferenceStore.recordSwipeHintShown(context) }
        assertEquals(3, TodayPreferenceStore.loadSwipeHintShownCount(context))
        context.getSharedPreferences(TodayPreferenceStore.PREFS_NAME, 0).edit()
            .putInt("swipe-hint-shown-count", -7).commit()
        assertEquals(0, TodayPreferenceStore.loadSwipeHintShownCount(context))
        // 坏的分数行持久化后读回跳过不崩。
        context.getSharedPreferences(TodayPreferenceStore.PREFS_NAME, 0).edit()
            .putStringSet("item-scores", setOf("bad", "i1:2")).commit()
        assertEquals(mapOf("i1" to 2), TodayPreferenceStore.load(context).itemScores)
    }

    @Test fun swipeDecisionShortNameDateLineAndUiStates() {
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(100f, 0f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(100f, -1f))
        assertEquals(TodaySwipe.LIKE, todaySwipeDecision(72f, 72f))
        assertEquals(TodaySwipe.SKIP, todaySwipeDecision(-72f, 72f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(71f, 72f))
        // 带速度：轻扫提交、强反向不反向提交、静止不提交。
        assertEquals(TodaySwipe.LIKE, todaySwipeDecision(30f, 72f, 900f, 800f, 24f))
        assertEquals(TodaySwipe.SKIP, todaySwipeDecision(-30f, 72f, -900f, 800f, 24f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(30f, 72f, -900f, 800f, 24f))
        assertEquals(TodaySwipe.NONE, todaySwipeDecision(10f, 72f, 900f, 800f, 24f))
        assertEquals(TodaySwipe.LIKE, todaySwipeDecision(80f, 72f, 0f, 800f, 24f))

        assertEquals("针织开衫", todayShortItemName(" 针织开衫 "))
        assertEquals("123456", todayShortItemName("123456"))
        assertEquals("12345…", todayShortItemName("1234567"))
        assertEquals("", todayShortItemName("   "))

        // 2026-12-21 是周一，逐日核对星期文案与真实日期。
        val expected = listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
        expected.forEachIndexed { offset, weekday ->
            val date = LocalDate.of(2026, 12, 21).plusDays(offset.toLong())
            assertEquals("${date.monthValue}月${date.dayOfMonth}日 $weekday", todayDateLine(date))
        }

        assertEquals(listOf("上装", "下装"), TodayUiState.Empty().missingLabels)
        assertEquals(0, TodayUiState.Empty().wardrobeCount)
        assertNull(TodayUiState.Error("失败").retainedOutfit)
        assertEquals(1, TodayUiState.Content(deck(1)).outfits.size)
        assertEquals("Loading", TodayUiState.Loading.toString())
        org.junit.Assert.assertNotEquals(TodayUiState.Loading, TodayUiState.Empty())
    }
}
