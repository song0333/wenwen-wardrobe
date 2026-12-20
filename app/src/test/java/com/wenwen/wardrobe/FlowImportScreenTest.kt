package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.CaptureUiState
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.flowimport.demoCaptureState
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 16 录入过程 + 17 待确认表单，361x800 同设计图定义。
 * 截图基准见 ScreenshotTest 的 flow-import 四张，元素量测见 docs/pr-evidence。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class FlowImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun captureDesignContentAndShutter() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
        }
        composeRule.onNodeWithText("连拍录入").assertIsDisplayed()
        composeRule.onNodeWithText("已拍 3 件 · 识别中 1 件").assertIsDisplayed()
        composeRule.onNodeWithText("拍完了，去确认（3）").assertIsDisplayed()
        // Issue #237：假闪光下线，换重拍；最近一张预览可删除。
        composeRule.onNodeWithText("闪光").assertDoesNotExist()
        composeRule.onNodeWithText("重拍").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("最近一张预览，第3件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("快门，拍一件").performClick()
        composeRule.onNodeWithText("已拍 4 件 · 识别中 2 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("删除最近一张").performClick()
        composeRule.onNodeWithText("已删除第4件").assertIsDisplayed()
    }

    @Test fun captureFinishShowsSplitSummary() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) { CaptureFlowScreen(onBack = {}, initialState = demoCaptureState) }
        }
        composeRule.onNodeWithText("拍完了，去确认（3）").performClick()
        composeRule.onNodeWithText(
            "拍完了：直入库 1 件，待确认 2 件，失败 0 件。",
            substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("查看并修改").assertIsDisplayed()
        composeRule.onNodeWithText("去确认待确认的 2 件").assertIsDisplayed()
    }

    @Test fun captureEmptyDisablesFinishAndDeniedOffersAlbum() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(emptyList()),
                )
            }
        }
        composeRule.onNodeWithText("还没拍，先拍一件常穿的").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("拍完了，去确认（0）").assertIsNotEnabled()
    }

    @Test fun captureCameraDeniedOffersAlbumFallback() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(onBack = {}, initialState = CaptureUiState.CameraDenied)
            }
        }
        composeRule.onNodeWithText("从相册批量导入").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("已切换到相册批量导入").assertIsDisplayed()
    }

    @Test fun capturePartialFailureRetriesOnlyFailed() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(
                        listOf(
                            CapturedShot("a", "第1件", ShotStatus.READY, 0.96f),
                            CapturedShot("b", "第2件", ShotStatus.FAILED, null, "识别失败"),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("只重试失败件").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("只重试失败的 1 件，成功件保留").assertIsDisplayed()
    }

    @Test fun pendingDesignContentConfirmAndSkip() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) { PendingConfirmScreen(onBack = {}, initialState = demoPendingState) }
        }
        composeRule.onNodeWithText("待确认").assertIsDisplayed()
        // 总览先行（Issue #234）：筛选计数实时，点件进逐件表单。
        composeRule.onNodeWithText("共 3 件，点一件开始核对").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("全部，共 3 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春秋 · 米棕 · 温柔/休闲，点开核对")
            .performClick()
        composeRule.onNodeWithText("拿不准才要确认 · 还剩 3 件").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫，适合春秋").assertIsDisplayed()
        composeRule.onNodeWithText("有拿不准的地方，已标请核对").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("季节（必填），不确定，请核对")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一件").performClick()
        composeRule.onNodeWithText("黑色直筒裤，四季都行").assertIsDisplayed()
        composeRule.onNodeWithText("确认入库，下一件").performClick()
        composeRule.onNodeWithText("碎花连衣裙，适合夏季").assertIsDisplayed()
    }

    @Test fun pendingIncompleteBlocksConfirm() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(
                        listOf(
                            PendingItem(
                                id = "x",
                                name = "未知单品",
                                aiLine = "没认出来，请补两项",
                                confidencePercent = 40,
                                categoryLabel = "请选择品类",
                            ),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithContentDescription("未知单品，请选择品类，季节待定，点开核对")
            .performClick()
        composeRule.onNodeWithContentDescription("确认入库").assertIsNotEnabled()
        composeRule.onNodeWithText("还差品类、季节，填完就能入库").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("春").performClick()
        composeRule.onNodeWithText("还差品类，填完就能入库").assertIsDisplayed()
    }

    @Test fun pendingSummaryOffersCorrection() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Summary(
                        directImported = listOf(
                            PendingItem(
                                id = "a",
                                name = "米白针织开衫",
                                aiLine = "米白针织开衫，适合春秋",
                                confidencePercent = 96,
                                categoryLabel = "上衣 · 针织衫",
                            ),
                        ),
                        pendingLeft = 2,
                        failed = listOf(
                            CapturedShot("b", "第2件", ShotStatus.FAILED, null, "空间不足"),
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("查看并修改").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("米白针织开衫，适合春秋").assertIsDisplayed()
    }

    @Test fun pendingEmptyState() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(onBack = {}, initialState = PendingUiState.Empty)
            }
        }
        composeRule.onNodeWithText(
            "暂时没有待确认的单品，识别拿不准的件会出现在这里。",
        ).assertIsDisplayed()
    }
}
