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
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchDownwardAccumulation
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScrollAnchor
import com.wenwen.wardrobe.ui.wardrobe.resolveWardrobeScrollTarget
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSearchShouldCollapse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 搜索与筛选收起（Issue #255/#361）：下滑双图标收标题行、点放大镜展开、有词可收。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeSearchCapsuleScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun collapseDecisionNeedsThresholdAndNoFocus() {
        val threshold = 144f
        assertFalse(wardrobeSearchShouldCollapse(143f, threshold, false, true))
        assertTrue(wardrobeSearchShouldCollapse(144f, threshold, false, true))
        // 有搜索词也可收起（判定不看词）；聚焦输入不收；非内容态不收。
        assertFalse(wardrobeSearchShouldCollapse(400f, threshold, true, true))
        assertFalse(wardrobeSearchShouldCollapse(400f, threshold, false, false))
    }

    @Test
    fun downwardAccumulationResetsOnReverseScroll() {
        assertEquals(30f, wardrobeSearchDownwardAccumulation(0f, -30f), 0f)
        assertEquals(55f, wardrobeSearchDownwardAccumulation(30f, -25f), 0f)
        assertEquals(0f, wardrobeSearchDownwardAccumulation(55f, 10f), 0f)
        assertEquals(0f, wardrobeSearchDownwardAccumulation(55f, 0f), 0f)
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
        // 收起态：标题行搜索与筛选双图标并排，搜索框不在，旧筛选行不平铺。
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
