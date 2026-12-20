package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayController
import com.wenwen.wardrobe.ui.today.TodaySavedState
import com.wenwen.wardrobe.ui.today.TodaySavedStateSaver
import com.wenwen.wardrobe.ui.today.TodayScreen
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import com.wenwen.wardrobe.ui.today.resolveTodaySavedState
import com.wenwen.wardrobe.ui.today.todayDeckKey
import com.wenwen.wardrobe.ui.today.todaySavedStateOf
import com.wenwen.wardrobe.ui.today.validated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 今日页状态恢复（Issue #185，159-3-01 至 04）：保存态编解码与
 * 失效回退、控制器恢复与牌组对齐、保存恢复和 holder 切页模拟、
 * 滚动恢复。宿主 #183 已合入，真实切 Tab 路径在本文件宿主集成项验；
 * 杀进程与真机路径仍待真机抽检。类名按 *ScreenTest 进 CI 测试名单。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TodaySavedStateScreenTest {
    @get:Rule val composeRule = createComposeRule()


    /** Issue #363 删可见喜欢按钮后，保存态用例走 TalkBack 自定义动作同义滑动。 */
    private fun swipeHeroByTalkBack(liked: Boolean) {
        val label = if (liked) "喜欢，等同向右滑" else "不喜欢，等同向左滑"
        composeRule.onNodeWithContentDescription("演示素材，试穿效果，共 5 件单品")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .first { it.label == label }.action()
    }

    private val saverScope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun fullState() = TodaySavedState(
        deckKey = todayDeckKey(demoDailyOutfits, isDemo = true),
        currentOutfitId = demoDailyOutfits[1].id,
        currentIndex = 1,
        confirmedOutfitId = demoDailyOutfits[1].id,
        finished = false,
        likedCount = 1,
        skippedCount = 0,
        lastSwipeLiked = true,
        yesterdayWore = false,
        scrollIndex = 0,
        scrollOffset = 240,
    )

    @Test
    fun saverRoundTripAndCorruptDataFallsBack() {
        val saved = with(TodaySavedStateSaver) { saverScope.save(fullState()) }
        assertEquals(fullState(), TodaySavedStateSaver.restore(saved!!))

        // 损坏字段、字段缺失与未知 schema 都回默认，不猜测恢复。
        assertEquals(
            TodaySavedState(),
            TodaySavedStateSaver.restore(listOf("1", "x")),
        )
        assertEquals(
            TodaySavedState(),
            TodaySavedStateSaver.restore(
                listOf("1", "k", "demo-2", "一", "", "0", "0", "0", "", "", "0", "0"),
            ),
        )
        assertEquals(
            TodaySavedState(),
            TodaySavedStateSaver.restore(
                listOf("99", "k", "demo-2", "1", "", "0", "0", "0", "", "", "0", "0"),
            ),
        )
        assertEquals(
            TodaySavedState(),
            TodaySavedStateSaver.restore(
                listOf("1", "k", "demo-2", "1", "", "2", "0", "0", "", "", "0", "0"),
            ),
        )
        // 负数归零，空 id 丢弃。
        val validated = TodaySavedState(
            currentOutfitId = "",
            currentIndex = -3,
            likedCount = -1,
            scrollOffset = -10,
        ).validated()
        assertNull(validated?.currentOutfitId)
        assertEquals(0, validated?.currentIndex)
        assertEquals(0, validated?.likedCount)
        assertEquals(0, validated?.scrollOffset)
    }

    @Test
    fun resolveAnchorsConfirmFirstAndDeletedFallsToNearest() {
        val deckKey = todayDeckKey(demoDailyOutfits, isDemo = true)
        // 同牌组：确认套优先于当前套，计数与昨天确认保留。
        val resolved = resolveTodaySavedState(
            fullState().copy(currentOutfitId = demoDailyOutfits[3].id, currentIndex = 3),
            demoDailyOutfits,
            deckKey,
        )
        assertEquals(1, resolved.currentIndex)
        assertEquals(demoDailyOutfits[1].id, resolved.confirmedOutfitId)
        assertEquals(1, resolved.likedCount)
        assertEquals(false, resolved.yesterdayWore)

        // 牌组重排：锚点按 id 跟套走，不按裸下标错位。
        val reordered = demoDailyOutfits.reversed()
        val reorderedResolved = resolveTodaySavedState(
            fullState(),
            reordered,
            todayDeckKey(reordered, isDemo = true),
        )
        assertEquals(reordered.indexOf(demoDailyOutfits[1]), reorderedResolved.currentIndex)
        assertEquals(demoDailyOutfits[1].id, reorderedResolved.confirmedOutfitId)
        // 换批重置轮次计数，昨天确认保留。
        assertEquals(0, reorderedResolved.likedCount)
        assertNull(reorderedResolved.lastSwipeLiked)
        assertEquals(false, reorderedResolved.yesterdayWore)

        // 159-3-03 数据失效：保存套与确认套都被删，落最近合法套
        // 不崩不造假，确认清除。
        val shrunk = demoDailyOutfits.take(1)
        val fallen = resolveTodaySavedState(
            fullState().copy(currentIndex = 9),
            shrunk,
            todayDeckKey(shrunk, isDemo = true),
        )
        assertEquals(0, fallen.currentIndex)
        assertEquals(shrunk[0].id, fallen.currentOutfitId)
        assertNull(fallen.confirmedOutfitId)
        assertFalse(fallen.finished)

        // 演示与真实牌组指纹不同，演示计数不串到真实牌组。
        val realResolved = resolveTodaySavedState(
            fullState(),
            demoDailyOutfits,
            todayDeckKey(demoDailyOutfits, isDemo = false),
        )
        assertEquals(0, realResolved.likedCount)
        assertEquals(1, realResolved.currentIndex)
    }

    @Test
    fun controllerRestoreAndReconcileKeepIndexAcrossEmissions() {
        val deckKey = todayDeckKey(demoDailyOutfits, isDemo = true)
        val controller = TodayController(demoDailyOutfits)
        controller.swipePreference(liked = true)
        controller.confirm()
        val snapshot = todaySavedStateOf(controller, deckKey, scrollOffset = 120)
        assertEquals(demoDailyOutfits[1].id, snapshot.currentOutfitId)
        assertEquals(demoDailyOutfits[1].id, snapshot.confirmedOutfitId)
        assertEquals(120, snapshot.scrollOffset)

        // 新控制器按保存态恢复：第 2 套、已确认、不可再滑、计数在。
        val restored = TodayController(demoDailyOutfits)
        restored.restoreSavedState(snapshot, deckKey)
        assertEquals("2 / 10", restored.pageLabel)
        assertTrue(restored.confirmed)
        assertFalse(restored.canSwap)
        assertEquals(1, restored.likedCount)
        assertEquals(true, restored.lastSwipeLiked)

        // 宿主重发新列表对象（同套序）：对齐不丢索引与确认，
        // 收藏覆盖按 id 跟套走，Room 标记追上后覆盖清掉。
        restored.setFavoritedFor(demoDailyOutfits[1].id, true)
        val reemitted = demoDailyOutfits.map { it.copy() }
        restored.reconcileOutfits(reemitted, deckKey, snapshot)
        assertEquals("2 / 10", restored.pageLabel)
        assertTrue(restored.confirmed)
        assertTrue(restored.favorited)
        val roomCaughtUp = demoDailyOutfits.map {
            if (it.id == demoDailyOutfits[1].id) it.copy(isFavorite = true) else it
        }
        restored.reconcileOutfits(roomCaughtUp, deckKey, snapshot)
        assertTrue(restored.favorited)

        // 刷完最后一套恢复仍是完成态，不可继续滑。
        val finisher = TodayController(demoDailyOutfits)
        repeat(10) { finisher.swipePreference(liked = it % 2 == 0) }
        assertTrue(finisher.finished)
        val finishedSnapshot = todaySavedStateOf(finisher, deckKey, scrollOffset = 0)
        val finishedRestored = TodayController(demoDailyOutfits)
        finishedRestored.restoreSavedState(finishedSnapshot, deckKey)
        assertTrue(finishedRestored.finished)
        assertFalse(finishedRestored.canSwap)
        assertEquals("10 / 10", finishedRestored.pageLabel)
        assertEquals(5, finishedRestored.likedCount)
        assertEquals(5, finishedRestored.skippedCount)
    }

    @Test
    fun indexAndConfirmSurviveSavedInstanceRestore() {
        // 159-3-01/02 页面内口径：滑到第 2 套并确认，保存恢复后
        // 仍第 2 套已确认；恢复本身不重复记喜好（159-3-04 演示口径）。
        val preferences = mutableListOf<Boolean>()
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                    onPreference = { _, liked -> preferences += liked },
                )
            }
        }
        swipeHeroByTalkBack(liked = true)
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("就穿这套").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("已确认，今天就穿这套").assertIsDisplayed()
        assertEquals(listOf(true), preferences)

        tester.emulateSavedInstanceStateRestore()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("已确认，今天就穿这套").assertIsDisplayed()
        assertEquals(listOf(true), preferences)
    }

    @Test
    fun indexSurvivesHolderTabSwitch() {
        // 模拟 #183 宿主 SaveableStateProvider：切走再回来停在原套。
        var showToday by mutableStateOf(true)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                val holder = rememberSaveableStateHolder()
                if (showToday) {
                    holder.SaveableStateProvider(key = "today") {
                        TodayScreen(
                            onNavigate = {},
                            initialState = TodayUiState.Content(demoDailyOutfits),
                            isDemo = true,
                        )
                    }
                } else {
                    TodayScreen(
                        onNavigate = {},
                        initialState = TodayUiState.Empty(missingLabels = listOf("下装"), wardrobeCount = 12),
                    )
                }
            }
        }
        swipeHeroByTalkBack(liked = false)
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        // 切走先断言确实离页防假绿，再切回仍第 2 套。
        composeRule.runOnIdle { showToday = false }
        composeRule.onNodeWithText("2 / 10").assertDoesNotExist()
        composeRule.runOnIdle { showToday = true }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
    }

    @Test
    fun hostTabSwitchKeepsTodayIndexAndConfirm() {
        // 159-3-01 真实宿主路径（#183 已合入）：今日滑到第 2 套
        // 并确认，切衣橱再切回今日，仍第 2 套已确认。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WenwenApp(demoSession = true)
            }
        }
        composeRule.onNodeWithText("今日穿搭").assertIsDisplayed()
        swipeHeroByTalkBack(liked = true)
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("就穿这套").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("已确认，今天就穿这套").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("衣橱").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("今日").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.onNodeWithText("已确认，今天就穿这套").assertIsDisplayed()
    }

    @Test
    fun scrollPositionSurvivesSavedInstanceRestore() {
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                )
            }
        }
        // 滚到昨天卡，采样落锚点后保存恢复，仍停在滚动位置。
        composeRule.onNodeWithText("昨天穿什么？").performScrollTo()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("昨天穿什么？").assertIsDisplayed()
        tester.emulateSavedInstanceStateRestore()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("昨天穿什么？").assertIsDisplayed()
    }

    @Test
    fun scrollThenSwipeKeepsScrollAndIndexAfterRestore() {
        // 终审阻断回归：先滚动再滑动，业务保存态的滚动镜像不许
        // 写回旧偏移；保存恢复后仍停在滚动位置与第 2 套。
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = TodayUiState.Content(demoDailyOutfits),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("昨天穿什么？").performScrollTo()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("昨天穿什么？").assertIsDisplayed()
swipeHeroByTalkBack(liked = true)
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertExists()
        tester.emulateSavedInstanceStateRestore()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertExists()
        // 滚动位置保留：昨天卡仍在屏内，不回顶部。
        composeRule.onNodeWithText("昨天穿什么？").assertIsDisplayed()
    }

    @Test
    fun errorRetainedDoesNotOverwriteSavedIndex() {
        // 内容态滑到第 2 套后宿主发射失败保留单套，再回内容仍
        // 第 2 套，保留段不把锚点覆盖成单套的第 1 套。
        var state by mutableStateOf<TodayUiState>(
            TodayUiState.Content(demoDailyOutfits),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TodayScreen(
                    onNavigate = {},
                    initialState = state,
                    isDemo = true,
                )
            }
        }
        swipeHeroByTalkBack(liked = true)
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
        composeRule.runOnIdle {
            state = TodayUiState.Error(
                message = "衣橱读不出来了，刚才那套还在，重新读取试试。",
                retainedOutfit = demoDailyOutfits[1],
            )
        }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("重试").assertExists()
        composeRule.runOnIdle { state = TodayUiState.Content(demoDailyOutfits) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText("2 / 10").assertIsDisplayed()
    }
}
