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

/** 搜索胶囊（Issue #255）：下滑收图标、点图标展开、有词不收、筛选常驻。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeSearchCapsuleScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun collapseDecisionNeedsThresholdEmptyQueryAndNoFocus() {
        val threshold = 72f
        assertFalse(
            wardrobeSearchShouldCollapse(71f, threshold, "", false, true),
        )
        assertTrue(
            wardrobeSearchShouldCollapse(72f, threshold, "", false, true),
        )
        // 有词不收，空格也算词；聚焦输入不收；非内容态不收。
        assertFalse(
            wardrobeSearchShouldCollapse(200f, threshold, "针织", false, true),
        )
        assertFalse(
            wardrobeSearchShouldCollapse(200f, threshold, " ", false, true),
        )
        assertFalse(
            wardrobeSearchShouldCollapse(200f, threshold, "", true, true),
        )
        assertFalse(
            wardrobeSearchShouldCollapse(200f, threshold, "", false, false),
        )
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
    fun collapsedShowsSearchButtonAndResidentFiltersThenExpandsOnClick() {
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
        // 收起态：标题行放大镜圆钮在，筛选行常驻，搜索框不在。
        composeRule.onNodeWithContentDescription("展开搜索").assertIsDisplayed()
        composeRule.onNodeWithText("季节").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertDoesNotExist()
        // 点圆钮原地展开回完整搜索框。
        composeRule.onNodeWithContentDescription("展开搜索").performClick()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开搜索")
            .assertDoesNotExist()
    }

    @Test
    fun queryKeepsSearchExpanded() {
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
        // 有搜索词强制展开，词留着显示，不收成图标。
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开搜索")
            .assertDoesNotExist()
    }
}
