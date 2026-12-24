package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScrollAnchor
import com.wenwen.wardrobe.ui.wardrobe.resolveWardrobeScrollTarget
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSearchRect
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchBackgroundAlpha
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchHintAlpha
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchProgressForPosition
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchRectLerp
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchScrub
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchSnapTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        // 提示先淡完、灰底后隐。
        assertEquals(1f, wardrobeSearchHintAlpha(0f), 0f)
        assertEquals(0f, wardrobeSearchHintAlpha(0.35f), 0f)
        assertEquals(0.5f, wardrobeSearchBackgroundAlpha(0.65f, 0.5f), 0f)
        assertEquals(0f, wardrobeSearchBackgroundAlpha(1f, 0.5f), 0f)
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
}
