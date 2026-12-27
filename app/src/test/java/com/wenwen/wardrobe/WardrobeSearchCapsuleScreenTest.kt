package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScrollAnchor
import com.wenwen.wardrobe.ui.wardrobe.resolveWardrobeScrollTarget
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchRect
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchBackgroundAlpha
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchClearAlpha
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchHintAlpha
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchIconTintFraction
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchProgressForPosition
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchRectLerp
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchScrub
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchGestureState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchIntent
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchOnFling
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchOnPosition
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchOnScrollSettled
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchOnScrub
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchOnUserCollapseDrag
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchSnapTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlin.math.abs
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 搜索胶囊完整版（Issue #255）：位置驱动擦洗、矩形飞行、吸附、点图标展开、有词可收。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeSearchCapsuleScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun progressFollowsGridPosition() {
        // 位置真相三点：0/24/48dp（此处像素同值）对应 0/0.5/1，
        // 超出头部钳制，深处不越界。
        assertEquals(0f, wardrobeSearchProgressForPosition(0f, 48f), 0f)
        assertEquals(0.5f, wardrobeSearchProgressForPosition(24f, 48f), 0f)
        assertEquals(1f, wardrobeSearchProgressForPosition(48f, 48f), 0f)
        assertEquals(1f, wardrobeSearchProgressForPosition(480f, 48f), 0f)
    }

    @Test
    fun scrubConsumesEqualToHeaderShrink() {
        // 头部下滑擦洗：消费量与头部收缩等额，进度跟手。
        val down = wardrobeSearchScrub(
            currentTarget = 0f, deltaYPx = -24f, headerPx = 48f,
            gridAtTop = true, gridInHead = true, manualExpanded = false,
            isFocused = false, enabled = true,
        )
        assertEquals(0.5f, down.targetProgress, 0f)
        assertEquals(-24f, down.consumedYPx, 0f)
        // 擦满后多余滚动量不消费，留给网格。
        val full = wardrobeSearchScrub(
            currentTarget = 0.75f, deltaYPx = -48f, headerPx = 48f,
            gridAtTop = true, gridInHead = true, manualExpanded = false,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, full.targetProgress, 0f)
        assertEquals(-12f, full.consumedYPx, 0f)
        // 回顶上滑擦洗展开，消费量等额对冲头部生长。
        val up = wardrobeSearchScrub(
            currentTarget = 1f, deltaYPx = 24f, headerPx = 48f,
            gridAtTop = true, gridInHead = true, manualExpanded = false,
            isFocused = false, enabled = true,
        )
        assertEquals(0.5f, up.targetProgress, 0f)
        assertEquals(24f, up.consumedYPx, 0f)
    }

    @Test
    fun deepScrollUpDoesNotExpandAndFocusBlocksCollapse() {
        // 深处上滑不冒出：未回顶不消费不展开。
        val deepUp = wardrobeSearchScrub(
            currentTarget = 1f, deltaYPx = 48f, headerPx = 48f,
            gridAtTop = false, gridInHead = false, manualExpanded = false,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, deepUp.targetProgress, 0f)
        assertEquals(0f, deepUp.consumedYPx, 0f)
        // 聚焦输入不收；有词可收由判定不看词保证（页面层同口径）。
        val focused = wardrobeSearchScrub(
            currentTarget = 0f, deltaYPx = -48f, headerPx = 48f,
            gridAtTop = true, gridInHead = true, manualExpanded = false,
            isFocused = true, enabled = true,
        )
        assertEquals(0f, focused.targetProgress, 0f)
        assertEquals(0f, focused.consumedYPx, 0f)
        // 深处点图标手动展开后下滑可擦洗收回。
        val manual = wardrobeSearchScrub(
            currentTarget = 0f, deltaYPx = -48f, headerPx = 48f,
            gridAtTop = false, gridInHead = false, manualExpanded = true,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, manual.targetProgress, 0f)
        assertEquals(-48f, manual.consumedYPx, 0f)
    }

    @Test
    fun snapTargetByVelocityThenHalf() {
        // 快甩按方向、慢放过半定落点。
        assertEquals(1f, wardrobeSearchSnapTarget(0.2f, -800f, 400f), 0f)
        assertEquals(0f, wardrobeSearchSnapTarget(0.8f, 800f, 400f), 0f)
        assertEquals(1f, wardrobeSearchSnapTarget(0.5f, 0f, 400f), 0f)
        assertEquals(0f, wardrobeSearchSnapTarget(0.49f, 0f, 400f), 0f)
    }

    @Test
    fun rectLerpAndFadeOrder() {
        val start = WardrobeSearchRect(13f, 100f, 296f, 140f)
        val end = WardrobeSearchRect(253f, 20f, 297f, 60f)
        assertEquals(start, wardrobeSearchRectLerp(start, end, 0f))
        assertEquals(end, wardrobeSearchRectLerp(start, end, 1f))
        val mid = wardrobeSearchRectLerp(start, end, 0.5f)
        assertEquals(133f, mid.left, 0f)
        assertEquals(60f, mid.top, 0f)
        // 提示先淡完、胶囊底与描边同步后隐（Issue #626）：
        // 底色与描边共用同一 alpha 返回值，尾段中间帧同值
        // 渐隐，描边不先于底色消失，落稳同归零。
        assertEquals(1f, wardrobeSearchHintAlpha(0f), 0f)
        assertEquals(0f, wardrobeSearchHintAlpha(0.55f), 0f)
        assertEquals(1f, wardrobeSearchBackgroundAlpha(0f, 1f), 0f)
        assertEquals(1f, wardrobeSearchBackgroundAlpha(0.65f, 1f), 0f)
        assertEquals(0.5f, wardrobeSearchBackgroundAlpha(0.825f, 1f), 0.001f)
        assertEquals(0f, wardrobeSearchBackgroundAlpha(1f, 1f), 0f)
        var prevCapsule = 1f
        for (i in 0..1000) {
            val p = i / 1000f
            val capsule = wardrobeSearchBackgroundAlpha(p, 1f)
            assertTrue(capsule in 0f..1f)
            assertTrue("capsule jump at $p", prevCapsule - capsule in 0f..0.01f)
            prevCapsule = capsule
        }
    }

    @Test
    fun handoffCurvesAreContinuousAtEndpoints() {
        // 交接曲线连续（Issue #549）：提示/清空 alpha 与图标 tint
        // 比例端点精确命中旧值，密集采样无单点跳变，单调不回头。
        assertEquals(1f, wardrobeSearchHintAlpha(0f), 0f)
        assertEquals(0f, wardrobeSearchHintAlpha(1f), 0f)
        assertEquals(0.5f, wardrobeSearchHintAlpha(0.275f), 0.001f)
        assertEquals(1f, wardrobeSearchClearAlpha(0f), 0f)
        assertEquals(0f, wardrobeSearchClearAlpha(0.25f), 0f)
        assertEquals(0f, wardrobeSearchIconTintFraction(0.65f), 0f)
        assertEquals(0.5f, wardrobeSearchIconTintFraction(0.825f), 0.001f)
        assertEquals(1f, wardrobeSearchIconTintFraction(1f), 0f)
        var prevHint = 1f
        var prevClear = 1f
        var prevTint = 0f
        for (i in 0..1000) {
            val p = i / 1000f
            val hint = wardrobeSearchHintAlpha(p)
            val clear = wardrobeSearchClearAlpha(p)
            val tint = wardrobeSearchIconTintFraction(p)
            assertTrue(hint in 0f..1f && clear in 0f..1f && tint in 0f..1f)
            assertTrue("hint jump at $p", prevHint - hint in 0f..0.01f)
            assertTrue("clear jump at $p", prevClear - clear in 0f..0.01f)
            assertTrue("tint jump at $p", tint - prevTint in 0f..0.01f)
            prevHint = hint
            prevClear = clear
            prevTint = tint
        }
    }

    @Test
    fun legacyAnchorMigratesAfterHeaderMovedOutOfGrid() {
        val ids = (0 until 24).map { "item-$it" }
        // 旧结构版本 1 的结构项锚点回网格顶，单品序号减旧前缀。
        assertEquals(
            0 to 0,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 1, 12, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
        assertEquals(
            5 to 30,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 8, 30, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
        // 旧序号 2 分不清警告行还是第一件，回网格顶清偏移。
        assertEquals(
            0 to 0,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor(null, 2, 12, gridVersion = 1),
                ids, hasWarning = true,
            ),
        )
        assertEquals(
            6 to 30,
            resolveWardrobeScrollTarget(
                WardrobeScrollAnchor("item-6", 8, 30, gridVersion = 1),
                ids, hasWarning = false,
            ),
        )
    }

    @Test
    fun collapsedShowsDualIconsThenExpandsOnSearchClick() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    reduceMotion = true,
                    initialSearchCollapsed = true,
                )
            }
        }
        // 收起态：胶囊落标题行图标格与筛选并排，真输入框不在。
        composeRule.onNodeWithContentDescription("搜索").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
        composeRule.onNodeWithText("季节").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        // 点放大镜原地展开回搜索加筛选一行。
        composeRule.onNodeWithContentDescription("搜索").performClick()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
    }

    @Test
    fun queryCanCollapseAndExpandKeepsQuery() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    initialQuery = "针织",
                    isDemo = true,
                    reduceMotion = true,
                    initialSearchCollapsed = true,
                )
            }
        }
        // 有搜索词也可收起（Issue #361），词继续生效；点放大镜展开原词保留。
        composeRule.onNodeWithContentDescription("搜索").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("搜索").performClick()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
        composeRule.onNodeWithText("针织").assertIsDisplayed()
    }

    // Issue #544 四手势状态机：慢拖、快甩收、快甩回顶展、半拖吸附。

    private fun gesture(
        target: Float,
        manual: Boolean = false,
        intent: WardrobeSearchIntent = WardrobeSearchIntent.NONE,
    ) = WardrobeSearchGestureState(target, manual, intent)

    @Test
    fun slowDragScrubsBothWaysAndManualCollapseCancelsPending() {
        // 慢拖收起：消费收起方向记手动收起，取消待到顶展开。
        val pending = gesture(
            1f, intent = WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP,
        )
        val scrubbed = wardrobeSearchOnScrub(
            pending,
            wardrobeSearchScrub(
                currentTarget = 0.5f, deltaYPx = -24f, headerPx = 48f,
                gridAtTop = true, gridInHead = true, manualExpanded = false,
                isFocused = false, enabled = true,
            ),
        )
        assertEquals(1f, scrubbed.targetProgress, 0f)
        assertEquals(WardrobeSearchIntent.USER_COLLAPSED, scrubbed.intent)
        // 手动收起后回顶位置校正不展开，保留手动收起。
        val atTop = wardrobeSearchOnPosition(
            scrubbed, atTop = true, deep = false,
        )
        assertEquals(1f, atTop.targetProgress, 0f)
        // 慢拖展开：回顶消费展开方向清意图。
        val expanded = wardrobeSearchOnScrub(
            gesture(1f),
            wardrobeSearchScrub(
                currentTarget = 1f, deltaYPx = 48f, headerPx = 48f,
                gridAtTop = true, gridInHead = true, manualExpanded = false,
                isFocused = false, enabled = true,
            ),
        )
        assertEquals(0f, expanded.targetProgress, 0f)
        assertEquals(WardrobeSearchIntent.NONE, expanded.intent)
    }

    @Test
    fun fastFlingUpCollapsesAndDeepPositionKeepsCollapsed() {
        val flung = wardrobeSearchOnFling(
            gesture(0.3f), velocityYPxPerSec = -1200f,
            flingThresholdPxPerSec = 400f, isFocused = false, enabled = true,
        )
        assertEquals(1f, flung.targetProgress, 0f)
        assertEquals(WardrobeSearchIntent.USER_COLLAPSED, flung.intent)
        val deep = wardrobeSearchOnPosition(
            gesture(0f, intent = WardrobeSearchIntent.USER_COLLAPSED),
            atTop = false, deep = true,
        )
        assertEquals(1f, deep.targetProgress, 0f)
    }

    @Test
    fun fastFlingDownFromDeepExpandsWhenInertiaReachesTop() {
        // 收起态深处朝顶快甩记待展开，不再直接丢方向（根因 2）。
        val flung = wardrobeSearchOnFling(
            gesture(1f), velocityYPxPerSec = 1600f,
            flingThresholdPxPerSec = 400f, isFocused = false, enabled = true,
        )
        assertEquals(1f, flung.targetProgress, 0f)
        assertEquals(
            WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP, flung.intent,
        )
        // 惯性途中深处校正不打回，仍待展开。
        val midway = wardrobeSearchOnPosition(
            flung, atTop = false, deep = true,
        )
        assertEquals(
            WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP, midway.intent,
        )
        // 到顶兑现展开。
        val atTop = wardrobeSearchOnPosition(
            midway, atTop = true, deep = false,
        )
        assertEquals(0f, atTop.targetProgress, 0f)
        assertEquals(WardrobeSearchIntent.NONE, atTop.intent)
        // 半程快甩先吸附展开，深处校正不打回收起。
        val half = wardrobeSearchOnFling(
            gesture(0.7f), velocityYPxPerSec = 1600f,
            flingThresholdPxPerSec = 400f, isFocused = false, enabled = true,
        )
        assertEquals(0f, half.targetProgress, 0f)
        val halfDeep = wardrobeSearchOnPosition(
            half, atTop = false, deep = true,
        )
        assertEquals(0f, halfDeep.targetProgress, 0f)
    }

    @Test
    fun flingDownNotReachingTopRestoresCollapsedOnSettle() {
        val flung = wardrobeSearchOnFling(
            gesture(0.7f), velocityYPxPerSec = 1600f,
            flingThresholdPxPerSec = 400f, isFocused = false, enabled = true,
        )
        val settled = wardrobeSearchOnScrollSettled(
            flung, atTop = false, userSession = true,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, settled.targetProgress, 0f)
        assertEquals(WardrobeSearchIntent.NONE, settled.intent)
        // 惯性途中用户反向抓住拖动，取消待展开保留手动收起。
        val grabbed = wardrobeSearchOnUserCollapseDrag(
            gesture(
                1f, intent = WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP,
            ),
        )
        assertEquals(WardrobeSearchIntent.USER_COLLAPSED, grabbed.intent)
        val grabbedAtTop = wardrobeSearchOnPosition(
            grabbed, atTop = true, deep = false,
        )
        assertEquals(1f, grabbedAtTop.targetProgress, 0f)
        // 聚焦中快甩不记待展开。
        val focused = wardrobeSearchOnFling(
            gesture(1f), velocityYPxPerSec = 1600f,
            flingThresholdPxPerSec = 400f, isFocused = true, enabled = true,
        )
        assertEquals(WardrobeSearchIntent.NONE, focused.intent)
    }

    @Test
    fun halfDragReleaseWithoutFlingSnapsOnScrollSettled() {
        // 拖半路停住松手无 fling：滚动停止按过半吸附（根因 3）。
        val overHalf = wardrobeSearchOnScrollSettled(
            gesture(0.6f), atTop = true, userSession = true,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, overHalf.targetProgress, 0f)
        val underHalf = wardrobeSearchOnScrollSettled(
            gesture(0.4f), atTop = true, userSession = true,
            isFocused = false, enabled = true,
        )
        assertEquals(0f, underHalf.targetProgress, 0f)
        // 程序滚动无用户 session 不吸附，锚点恢复不被误吸。
        val programmatic = wardrobeSearchOnScrollSettled(
            gesture(0.6f), atTop = false, userSession = false,
            isFocused = false, enabled = true,
        )
        assertEquals(0.6f, programmatic.targetProgress, 0f)
        // 已落稳幂等，不重复吸附。
        val settled = wardrobeSearchOnScrollSettled(
            gesture(1f), atTop = false, userSession = true,
            isFocused = false, enabled = true,
        )
        assertEquals(1f, settled.targetProgress, 0f)
    }

    @Test
    fun collapsedShellLandsAlignedWithHeaderSlotUnderStatusBarInset() {
        // 带状态栏 inset 量测（Issue #544 根因 1）：注入 24.2dp 顶部
        // inset，收起落点中心与标题行筛选格中心 y 差不超过 1dp，
        // x 中心距一个 48dp 图标格。修复前恒低 24.2dp。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    reduceMotion = true,
                    initialSearchCollapsed = true,
                    safeDrawingInsetsOverride = WindowInsets(
                        left = 0.dp, top = 24.2.dp,
                        right = 0.dp, bottom = 0.dp,
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        val shell = composeRule.onNodeWithContentDescription("搜索")
            .fetchSemanticsNode().boundsInRoot
        val filter = composeRule.onNodeWithContentDescription("筛选")
            .fetchSemanticsNode().boundsInRoot
        val oneDpPx = with(composeRule.density) { 1.dp.toPx() }
        val slotPx = with(composeRule.density) { 48.dp.toPx() }
        assertTrue(
            "shell center y ${shell.center.y} vs filter ${filter.center.y}",
            abs(shell.center.y - filter.center.y) <= oneDpPx,
        )
        assertTrue(
            "shell center x ${shell.center.x} vs filter ${filter.center.x}",
            abs((filter.center.x - shell.center.x) - slotPx) <= oneDpPx,
        )
    }
}
