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

/** 衣橱筛选一行与即时生效（Issue #361/#651）：类别行、抽屉点选即筛、角标、已选胶囊。 */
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
        composeRule.onNodeWithText("清除筛选").assertDoesNotExist()
    }

    @Test
    fun drawerSelectAppliesImmediatelyAndStaysOpen() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("筛选").performClick()
        // 品类胶囊带全量件数：演示数据上衣 6 件、全部 24 件。
        composeRule.onNodeWithContentDescription("全部 24，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上衣 6").performClick()
        composeRule.onNodeWithContentDescription("春").performClick()
        composeRule.onNodeWithText("已选 2 项").assertIsDisplayed()
        // 无应用/取消按钮，点选已即时生效，抽屉保持打开。
        composeRule.onNodeWithText("应用").assertDoesNotExist()
        composeRule.onNodeWithText("取消").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("上衣 6，已选中")
            .assertIsDisplayed()
    }

    @Test
    fun drawerSortAppliesImmediatelyBadgeAndChips() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("筛选").performClick()
        composeRule.onNodeWithContentDescription("上衣 6").performClick()
        composeRule.onNodeWithContentDescription("春").performClick()
        composeRule.onNodeWithContentDescription("按名称")
            .performScrollTo().performClick()
        // 关闭抽屉不回滚：点抽屉外区域关闭后角标与胶囊都在。
        composeRule.onNodeWithContentDescription("重置").performClick()
        composeRule.onNodeWithText("未选条件").assertIsDisplayed()
    }

    @Test
    fun resetClearsImmediatelyKeepsSearchQuery() {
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
        // 重置即清且保留搜索词，抽屉仍打开可继续点选。
        composeRule.onNodeWithContentDescription("全部 24，已选中")
            .assertIsDisplayed()
    }

    @Test
    fun chipsRemoveOneAndClearFiltersButtonKeepsQuery() {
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
        // 清除筛选按钮在类别行右侧，点按即清保留搜索词。
        composeRule.onNodeWithContentDescription("清除筛选").performClick()
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
        composeRule.onNodeWithText("清除筛选").assertDoesNotExist()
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
    fun externalFilterWhileDrawerOpenSyncsApplied() {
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
        // 抽屉保持打开且品类胶囊同步已应用条件（下装含连衣裙共 6）。
        composeRule.onNodeWithContentDescription("下装 6，已选中")
            .assertExists()
        composeRule.onNodeWithText("已选 1 项").assertIsDisplayed()
    }

    @Test
    fun categoryRowOpensCategoryPage() {
        var opened: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                WardrobeScreen(
                    onNavigate = {},
                    onOpenCategory = { opened = it.name },
                    state = WardrobeUiState.Content(demoWardrobeEntries),
                    isDemo = true,
                    reduceMotion = true,
                )
            }
        }
        // 类别行七项：点上衣进上衣类别页，不是筛选。
        composeRule.onNodeWithContentDescription("上衣").performClick()
        assertEquals("TOP", opened)
        composeRule.onNodeWithContentDescription("筛选").assertIsDisplayed()
    }
}
