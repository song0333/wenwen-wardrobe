package com.wenwen.wardrobe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilterDraft
import com.wenwen.wardrobe.ui.wardrobe.WardrobeParamFilter
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import com.wenwen.wardrobe.ui.wardrobe.WardrobeSort
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import com.wenwen.wardrobe.ui.wardrobe.wardrobeAppliedFilterCount
import com.wenwen.wardrobe.ui.wardrobe.wardrobeSortSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 衣橱筛选一行（Issue #361）：抽屉草稿、角标口径、已选胶囊、双图标。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeFilterOneRowTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun badgeCountIncludesCategoryAndParamsExcludesSortAndQuery() {
        assertEquals(0, wardrobeAppliedFilterCount(
            WardrobeFilter.ALL, WardrobeParamFilter(),
        ))
        assertEquals(3, wardrobeAppliedFilterCount(
            WardrobeFilter.TOP,
            WardrobeParamFilter(seasons = setOf(Season.SPRING), warmth = 2),
        ))
        assertNull(wardrobeSortSummary(WardrobeSort.RECENT))
        assertEquals("按名称", wardrobeSortSummary(WardrobeSort.NAME))
        val draft = WardrobeFilterDraft(
            WardrobeFilter.TOP,
            WardrobeParamFilter(seasons = setOf(Season.SPRING)),
            WardrobeSort.NAME,
        )
        assertEquals(2, draft.filterCount)
        assertEquals(WardrobeFilterDraft(), draft.reset())
    }

    private fun setWardrobe(
        initialQuery: String = "",
        initialFilter: WardrobeFilter = WardrobeFilter.ALL,
        initialParamFilter: WardrobeParamFilter = WardrobeParamFilter(),
    ) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    initialQuery = initialQuery,
                    initialFilter = initialFilter,
                    initialParamFilter = initialParamFilter,
                    isDemo = true,
                    reduceMotion = true,
                )
            }
        }
    }

    @Test
    fun defaultOneRowNoChipsFilterButton48dp() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .assertIsDisplayed()
        val bounds = composeRule.onNodeWithContentDescription("筛选")
            .fetchSemanticsNode().boundsInRoot
        with(composeRule.density) {
            assertTrue(bounds.width.toDp() >= 48.dp)
            assertTrue(bounds.height.toDp() >= 48.dp)
        }
        // 旧两行平铺入口不在，无已选胶囊行。
        composeRule.onNodeWithText("更多筛选").assertDoesNotExist()
        composeRule.onNodeWithText("最近录入 ▾").assertDoesNotExist()
        composeRule.onNodeWithText("清空").assertDoesNotExist()
    }

    @Test
    fun drawerCancelDiscardsDraftBadgeUnchanged() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("筛选").performClick()
        composeRule.onNodeWithContentDescription("上衣").performClick()
        composeRule.onNodeWithContentDescription("春").performClick()
        composeRule.onNodeWithText("已选 2 项").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("取消").performClick()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
        composeRule.onNodeWithText("清空").assertDoesNotExist()
    }

    @Test
    fun drawerApplyCommitsCategorySeasonSortBadgeAndChips() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("筛选").performClick()
        composeRule.onNodeWithContentDescription("上衣").performClick()
        composeRule.onNodeWithContentDescription("春").performClick()
        // 排序在抽屉滚动区最下方，先滚进可视区再点：直接点屏外节点
        // 落点会误触底部按钮行，抽屉被关掉后找不到「应用」。
        composeRule.onNodeWithContentDescription("按名称")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("应用").performClick()
        // 角标含品类加季节共 2 项，排序不混进数量，单独胶囊摘要。
        composeRule.onNodeWithContentDescription("筛选，已应用 2 项")
            .assertIsDisplayed()
        composeRule.onNodeWithText("品类·上衣 ×").assertIsDisplayed()
        composeRule.onNodeWithText("排序·按名称 ×").assertIsDisplayed()
        composeRule.onNodeWithText("清空").assertIsDisplayed()
    }

    @Test
    fun resetThenApplyKeepsSearchQuery() {
        setWardrobe(
            initialQuery = "针织",
            initialFilter = WardrobeFilter.TOP,
            initialParamFilter = WardrobeParamFilter(
                seasons = setOf(Season.SPRING),
            ),
        )
        composeRule.onNodeWithContentDescription("筛选，已应用 2 项")
            .performClick()
        composeRule.onNodeWithContentDescription("重置").performClick()
        composeRule.onNodeWithText("未选条件").assertIsDisplayed()
        composeRule.onNodeWithText("应用").performClick()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
        composeRule.onNodeWithText("针织").assertIsDisplayed()
    }

    @Test
    fun resetThenCancelKeepsAppliedAndQuery() {
        setWardrobe(
            initialQuery = "针织",
            initialFilter = WardrobeFilter.TOP,
        )
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项")
            .performClick()
        composeRule.onNodeWithContentDescription("重置").performClick()
        composeRule.onNodeWithContentDescription("取消").performClick()
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项")
            .assertIsDisplayed()
        composeRule.onNodeWithText("针织").assertIsDisplayed()
    }

    @Test
    fun chipsRemoveOneAndClearAllKeepsQuery() {
        setWardrobe(
            initialQuery = "针织",
            initialFilter = WardrobeFilter.TOP,
            initialParamFilter = WardrobeParamFilter(
                seasons = setOf(Season.SPRING),
            ),
        )
        composeRule.onNodeWithText("品类·上衣 ×").performClick()
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项")
            .assertIsDisplayed()
        composeRule.onNodeWithText("清空").performClick()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
        composeRule.onNodeWithText("清空").assertDoesNotExist()
        composeRule.onNodeWithText("针织").assertIsDisplayed()
    }

    @Test
    fun clearSearchKeepsFilter() {
        setWardrobe(
            initialQuery = "针织",
            initialFilter = WardrobeFilter.TOP,
        )
        composeRule.onNodeWithContentDescription("清空搜索").performClick()
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项")
            .assertIsDisplayed()
        composeRule.onNodeWithText("品类·上衣 ×").assertIsDisplayed()
    }

    @Test
    fun externalFilterWhileDrawerOpenSyncsDraftAndApplied() {
        var request by mutableStateOf<Pair<Long, WardrobeFilter>?>(null)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    reduceMotion = true,
                    externalFilterRequest = request,
                )
            }
        }
        composeRule.onNodeWithContentDescription("筛选").performClick()
        composeRule.runOnIdle { request = 1L to WardrobeFilter.BOTTOM }
        composeRule.onNodeWithContentDescription("下装，已选中").assertExists()
        composeRule.onNodeWithContentDescription("取消").performClick()
        // 取消不撤外部入口效果。
        composeRule.onNodeWithText("品类·下装 ×").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("筛选，已应用 1 项")
            .assertIsDisplayed()
    }
}
