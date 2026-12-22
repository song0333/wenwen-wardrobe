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
import com.wenwen.wardrobe.ui.flowselector.DemoLockedIds
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorScreen
import com.wenwen.wardrobe.ui.flowselector.LockDrawerScreen
import com.wenwen.wardrobe.ui.flowselector.LockUiState
import com.wenwen.wardrobe.ui.flowselector.SelectorUiState
import com.wenwen.wardrobe.ui.flowselector.demoLockItems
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
                    lockedItemIds = DemoLockedIds,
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

    @Test fun lockDrawerDesignContentToggleAndApply() {
        var applied: Set<String>? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    outfitName = "驼色大衣 + 米白针织 + 直筒裤",
                    canCombine = { true },
                    applyLocks = { true },
                    onApplied = { applied = it },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("洗牌").assertIsDisplayed()
        composeRule.onNodeWithText("锁定喜欢的单品").assertIsDisplayed()
        composeRule.onNodeWithText("锁定后洗牌只换其他部位，可多件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("驼色大衣，外套，已锁定，点按解除")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("米白针织，上衣，未锁定，点按锁定")
            .performClick()
        // 第二行在抽屉列表视口下沿，状态以节点存在加应用结果双证
        composeRule.onNodeWithContentDescription("米白针织，上衣，已锁定，点按解除")
            .assertExists()
        composeRule.onNodeWithText("按锁定继续洗牌").performClick()
        assertEquals(setOf("coat-camel", "knit-cream", "jeans-straight"), applied)
    }

    @Test fun lockDrawerAllLockedHintBlocksApply() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = demoLockItems().map { it.id }.toSet(),
                    canCombine = { locked -> locked.size < 3 },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("锁得太满了，没有可组合的搭配，解锁一件试试")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("米白针织，上衣，已锁定，点按解除")
            .performClick()
        composeRule.onNodeWithText("锁得太满了，没有可组合的搭配，解锁一件试试")
            .assertDoesNotExist()
    }

    @Test fun lockDrawerApplyFailureKeepsChecks() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { false },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithText("按锁定继续洗牌").performClick()
        composeRule.onNodeWithText("应用失败，勾选都保留着，再试一次").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("驼色大衣，外套，已锁定，点按解除")
            .assertIsDisplayed()
    }

    @Test fun lockDrawerLikeUndoReturnsToCard() {
        var undoCallbacks = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onLikeChange = { true },
                    onUndoLike = { undoCallbacks++ },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("喜欢这套")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        // 喜欢行在预览卡下沿，状态以节点存在加撤销回调双证
        composeRule.onNodeWithText("已喜欢这套").assertExists()
        composeRule.onNodeWithContentDescription("撤销喜欢，回到原卡").performClick()
        composeRule.onNodeWithText("已喜欢这套").assertDoesNotExist()
        assertEquals(1, undoCallbacks)
        composeRule.onNodeWithContentDescription("驼色大衣，外套，已锁定，点按解除")
            .assertIsDisplayed()
    }

    @Test fun lockDrawerLikeBusyBlocksApplyUntilPersisted() {
        // 回归 #180：喜欢落库未完成时不许按锁定推进，
        // 避免推进到下一套后回调错套；落库结束按钮恢复。
        val gate = kotlinx.coroutines.CompletableDeferred<Boolean>()
        var applied: Set<String>? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onApplied = { applied = it },
                    onLikeChange = { gate.await() },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsEnabled()
        composeRule.onNodeWithContentDescription("喜欢这套")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsNotEnabled()
        gate.complete(true)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已喜欢这套").assertExists()
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsEnabled()
        // 喜欢行出现后按钮在视口下沿，用语义点击验证应用回调
        composeRule.onNodeWithContentDescription("按锁定继续洗牌")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        assertEquals(DemoLockedIds, applied)
    }

    @Test fun lockDrawerLikeFailureKeepsStateAndApplyEnabled() {
        // 回归 #180：落库失败不翻喜欢状态，按钮恢复可用，可重试。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onLikeChange = { false },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("喜欢这套")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("喜欢没存上，这套还在，再试一次").assertExists()
        composeRule.onNodeWithText("已喜欢这套").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsEnabled()
    }

    @Test fun lockDrawerEmptyState() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(emptyList()),
                    initialLockedIds = emptySet(),
                )
            }
        }
        composeRule.onNodeWithText("这套还没有单品，先去搭配选几件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("按锁定继续洗牌").assertIsNotEnabled()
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

    @Test fun lockDrawerHandleDragDownDismisses() {
        // Issue #386：把手下拉跟手，位移过阈值松手关闭一次。
        var dismissCount = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onDismiss = { dismissCount++ },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("抽屉把手，下滑关闭")
            .performTouchInput {
                // 把手热区只有 44dp，须滑出节点边界才过 72dp 阈值
                swipeDown(
                    startY = centerY,
                    endY = centerY + 300f,
                    durationMillis = 300,
                )
            }
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    @Test fun lockDrawerHandleSmallDragReboundsWithoutDismiss() {
        // 小位移慢拖松手回弹，不关闭，抽屉内容仍在。
        var dismissCount = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                LockDrawerScreen(
                    onBack = {},
                    initialState = LockUiState.Content(demoLockItems()),
                    initialLockedIds = DemoLockedIds,
                    canCombine = { true },
                    applyLocks = { true },
                    onDismiss = { dismissCount++ },
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("抽屉把手，下滑关闭")
            .performTouchInput {
                swipeDown(
                    startY = centerY,
                    endY = centerY + 30f,
                    durationMillis = 1000,
                )
            }
        composeRule.waitForIdle()
        assertEquals(0, dismissCount)
        composeRule.onNodeWithText("锁定喜欢的单品").assertIsDisplayed()
    }

    @Test fun lockDrawerProductionDefaultIsEmptyNotDemo() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { LockDrawerScreen(onBack = {}) }
        }
        composeRule.onNodeWithText("这套还没有单品，先去搭配选几件").assertIsDisplayed()
        composeRule.onNodeWithText("驼色大衣").assertDoesNotExist()
    }
}
