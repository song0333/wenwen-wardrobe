package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.wardrobe.WardrobeScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 衣橱页交互：搜索筛选、入口跳转、长按改状态。361dp 宽和截图同一定义。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class WardrobeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private fun setWardrobe(onNavigate: (WenwenRoute) -> Unit = {}) {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { WardrobeScreen(onNavigate = onNavigate) }
        }
    }

    @Test
    fun searchFiltersGridByKeyword() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色 · M，可穿").assertExists()
        composeRule.onNodeWithContentDescription("搜索单品、颜色、标签")
            .performTextInput("大衣")
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色 · M，可穿").assertExists()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，洗衣中").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空搜索").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，洗衣中").assertExists()
    }

    @Test
    fun categoryChipAndStatusFilterStack() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("上衣").performClick()
        composeRule.onNodeWithContentDescription("针织打底，奶白 · M，可穿").assertExists()
        composeRule.onNodeWithContentDescription("羊绒大衣，驼色 · M，可穿").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("按状态筛选").performClick()
        composeRule.onNodeWithContentDescription("洗衣中").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，洗衣中").assertExists()
        composeRule.onNodeWithContentDescription("针织打底，奶白 · M，可穿").assertDoesNotExist()
    }

    @Test
    fun headerAndEntryCardsNavigate() {
        val visited = mutableListOf<WenwenRoute>()
        setWardrobe { visited.add(it) }
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithContentDescription("录入衣服").performClick()
        // 361x800 首屏六件两行后两个入口行都可见，不滚动直接点
        composeRule.onNodeWithContentDescription("我的风格").performClick()
        composeRule.onNodeWithContentDescription("穿着统计").performClick()
        assertEquals(
            listOf(
                WenwenRoute.Settings,
                WenwenRoute.Import,
                WenwenRoute.Style,
                WenwenRoute.Stats,
            ),
            visited,
        )
    }

    @Test
    fun longPressChangesStatusAndDeleteCanUndo() {
        setWardrobe()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，洗衣中")
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("改为可穿").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，可穿").assertExists()

        composeRule.onNodeWithContentDescription("衬衫，白色 · M，可穿")
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("删除这件").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，可穿").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("撤销删除").performClick()
        composeRule.onNodeWithContentDescription("衬衫，白色 · M，可穿").assertExists()
    }

    @Test
    fun layoutBoundsWithinContract() {
        setWardrobe()
        fun bounds(description: String) =
            composeRule.onNodeWithContentDescription(description)
                .fetchSemanticsNode().boundsInRoot

        val search = bounds("搜索框")
        assertTrue("搜索框 y=${search.top}", search.top in 68f..78f)
        assertTrue("搜索框 x=${search.left}", search.left in 12f..14f)

        val plus = bounds("录入衣服")
        assertTrue("加号触摸盒 x=${plus.left}", plus.left in 271f..273f)
        assertTrue("加号触摸盒 y=${plus.top}", plus.top in 2f..10f)

        composeRule.onNodeWithText("共 24 件 · 按季节智能整理").assertExists()
        val style = bounds("我的风格")
        assertTrue("入口行 y=${style.top}", style.top in 544f..562f)
        val stats = bounds("穿着统计")
        assertTrue("穿着统计底=${stats.bottom}", stats.bottom <= 692f)
    }
}
