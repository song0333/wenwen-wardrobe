package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.wenwen.wardrobe.ui.flowselector.DemoSelectorFilters
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.demoSelectorItems
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 18 单品选择器 + 19 锁定抽屉，361x800 同设计图定义。
 * 生产默认空数据，演示数据显式注入；证据见 PR 数值清单。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FlowSelectorScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun selectorDesignContentSelectAndSubmit() {
        var submitted: String? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(demoSelectorItems()),
                    filters = DemoSelectorFilters,
                    lockedItemIds = setOf("coat-camel", "jeans-straight"),
                    initialSelectedId = "top-knit-cream",
                    isDemo = true,
                    onSubmit = { submitted = it.selectedId; true },
                )
            }
        }
        composeRule.onNodeWithText("换一件上衣").assertIsDisplayed()
        composeRule.onNodeWithText("亲手换、留空、AI 挑都行").assertIsDisplayed()
        composeRule.onNodeWithText("搜索名称或颜色").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("米白针织，春秋，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("条纹衬衫，春秋").performClick()
        composeRule.onNodeWithContentDescription("条纹衬衫，春秋，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithText("没有合适的？去衣橱看看").assertIsDisplayed()
        composeRule.onNodeWithText("就换这件").performClick()
        assertEquals("top-shirt-stripe", submitted)
    }

    @Test fun selectorSearchFilterEmptyAndClear() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(demoSelectorItems()),
                    filters = DemoSelectorFilters,
                    initialSelectedId = "top-knit-cream",
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("搜索名称或颜色")
            .performTextInput("不存在的衣服")
        composeRule.onNodeWithText("没有符合的上衣，清掉筛选看看").assertIsDisplayed()
        composeRule.onNodeWithText("清除筛选").performClick()
        composeRule.onNodeWithContentDescription("米白针织，春秋，已选中")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("筛选针织").performClick()
        composeRule.onNodeWithContentDescription("条纹衬衫，春秋")
            .assertDoesNotExist()
    }

    @Test fun selectorSubmitRecheckFailureKeepsScreen() {
        val stale = demoSelectorItems().filterNot { it.id == "top-knit-cream" }
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = SelectorUiState.Content(demoSelectorItems()),
                    filters = DemoSelectorFilters,
                    initialSelectedId = "top-knit-cream",
                    freshItems = { stale },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("就换这件").performClick()
        composeRule.onNodeWithText("这件刚刚不在衣橱里了，换一件吧").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("就换这件").assertIsNotEnabled()
    }

    @Test fun selectorErrorRetryKeepsQuery() {
        var retryCount = 0
        val state = androidx.compose.runtime.mutableStateOf<SelectorUiState>(
            SelectorUiState.Error("衣橱没读出来，请再试一次。"),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemSelectorScreen(
                    onBack = {},
                    initialState = state.value,
                    onRetry = {
                        retryCount++
                        state.value =
                            SelectorUiState.Content(demoSelectorItems())
                    },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("衣橱没读出来，请再试一次。").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retryCount)
        composeRule.onNodeWithText("换一件上衣").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("米白针织，春秋").assertIsDisplayed()
    }








    @Test fun selectorProductionDefaultIsEmptyNotDemo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { ItemSelectorScreen(onBack = {}) }
        }
        composeRule.onNodeWithText("衣橱里还没有衣服，先录入几件再来选")
            .assertIsDisplayed()
        composeRule.onNodeWithText("去录入衣服").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("演示数据").assertDoesNotExist()
    }
}
