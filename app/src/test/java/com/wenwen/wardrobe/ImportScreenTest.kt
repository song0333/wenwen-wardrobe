package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.flowimport.MuseImportFailure
import com.wenwen.wardrobe.ui.flowimport.MuseImportProgress
import com.wenwen.wardrobe.ui.flowimport.MuseImportStage
import com.wenwen.wardrobe.ui.flowimport.MuseImportState
import com.wenwen.wardrobe.ui.flowimport.MuseImportSummary
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.imports.demoImportState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 06 录入页：品类分布、标签包高亮、四宫格、待确认入口和权限拒绝替代入口，361x800 同截图定义。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun designContentIsShownAndEntriesRespond() {
        var navigated: com.wenwen.wardrobe.ui.navigation.WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, onNavigate = { navigated = it }, initialState = demoImportState)
            }
        }
        composeRule.onNodeWithText("录入衣服").assertIsDisplayed()
        // Issue #237：顶部改品类分布，zip 入口与常穿进度下线，标签包上移高亮。
        composeRule.onNodeWithText("衣橱共24件").assertIsDisplayed()
        composeRule.onNodeWithText("上衣 9").assertIsDisplayed()
        composeRule.onNodeWithText("Muse 标签包导入").assertIsDisplayed()
        composeRule.onNodeWithText("推荐").assertIsDisplayed()
        composeRule.onNodeWithText("压缩包导入").assertDoesNotExist()
        composeRule.onNodeWithText("常穿24/30件").assertDoesNotExist()
        listOf("连拍", "相册批量", "拍上身照片", "待确认").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        // 信任批 P0-5（Issue #311）：上身照入口降承诺，每张只核对一件，
        // 读屏文案同步新说法，旧「拍今日穿搭/逐件核对」承诺不再出现。
        composeRule.onNodeWithContentDescription(
            "拍上身照片，记录衣服穿着效果，每张只核对一件",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("拍今日穿搭").assertDoesNotExist()
        composeRule.onNodeWithText("拍完逐件核对").assertDoesNotExist()
        composeRule.onNodeWithText("开始连拍").assertIsDisplayed()
        // 二级流程接线（Issue #85）：待确认入口进 17 待确认表单。
        composeRule.onNodeWithContentDescription("待确认，标签待核对，确认后加入衣橱")
            .performClick()
        org.junit.Assert.assertEquals(
            com.wenwen.wardrobe.ui.navigation.WenwenRoute.PendingConfirm,
            navigated,
        )
    }

    /** Issue #297：待确认队列非空升第一行动，主按钮先去核对。 */
    @Test fun pendingQueueBecomesFirstAction() {
        var navigated: com.wenwen.wardrobe.ui.navigation.WenwenRoute? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    onNavigate = { navigated = it },
                    initialState = ImportUiState.Content(
                        importedCount = 24,
                        pendingCount = 5,
                    ),
                )
            }
        }
        composeRule.onNodeWithText("开始连拍").assertDoesNotExist()
        composeRule.onNodeWithText("先核对待确认 5 件").performClick()
        org.junit.Assert.assertEquals(
            com.wenwen.wardrobe.ui.navigation.WenwenRoute.PendingConfirm,
            navigated,
        )
    }

    @Test fun cameraDeniedOffersAlbumFallback() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ImportScreen(onBack = {}, initialState = ImportUiState.CameraDenied)
            }
        }
        composeRule.onNodeWithText("从相册批量导入").assertIsDisplayed().performClick()
        composeRule.onNodeWithText(
            "相机用来拍衣服录入，不开相机也能从相册批量导入，待确认照常核对。",
        ).assertIsDisplayed()
        // 被拒不整屏替换（Issue #312）：正常录入内容仍在。
        composeRule.onNodeWithText("开始连拍").assertExists()
    }

    @Test fun cameraDeniedKeepsPendingAndCountsReachable() {
        var navigated: com.wenwen.wardrobe.ui.navigation.WenwenRoute? = null
        var settings = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    onNavigate = { navigated = it },
                    initialState = ImportUiState.Content(
                        importedCount = 7,
                        pendingCount = 3,
                    ),
                    cameraDenied = true,
                    cameraPermanentlyDenied = true,
                    onOpenCameraSettings = { settings++ },
                )
            }
        }
        composeRule.onNodeWithText("去设置开启相机").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals(1, settings)
        composeRule.onNodeWithText("衣橱共7件").assertExists()
        composeRule.onNodeWithText("先核对待确认 3 件").assertExists()
            .performScrollTo().performClick()
        org.junit.Assert.assertEquals(
            com.wenwen.wardrobe.ui.navigation.WenwenRoute.PendingConfirm,
            navigated,
        )
    }

    @Test fun emptyStateStartsAtZero() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(onBack = {}, initialState = ImportUiState.Empty)
            }
        }
        composeRule.onNodeWithText("衣橱共0件").assertIsDisplayed()
        composeRule.onNodeWithText("先录常穿的，不用一次录完").assertIsDisplayed()
    }

    @Test fun categoryChipJumpsToWardrobeFilter() {
        var selected: com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onCategorySelected = { selected = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("外套 3 件，去衣橱看外套").performClick()
        org.junit.Assert.assertEquals(
            com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter.OUTERWEAR,
            selected,
        )
    }

    /** Issue #239：导入中报阶段件数，点取消先确认，确认才中断。 */
    @Test fun museImportingShowsProgressAndInterruptConfirm() {
        var cancelled = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onMuseImport = {},
                    museImporting = true,
                    onCancelMuseImport = { cancelled = true },
                    museProgress = MuseImportProgress(
                        stage = MuseImportStage.IMPORTING,
                        processed = 3,
                        total = 10,
                        queued = 3,
                    ),
                )
            }
        }
        composeRule.onNodeWithText("正在导入，已处理 3 / 共 10 件，点按取消")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Muse 标签包导入").performClick()
        composeRule.onNodeWithText("中断这次导入？").assertIsDisplayed()
        org.junit.Assert.assertFalse(cancelled)
        composeRule.onNodeWithContentDescription("继续导入").performClick()
        org.junit.Assert.assertFalse(cancelled)
        composeRule.onNodeWithText("Muse 标签包导入").performClick()
        composeRule.onNodeWithContentDescription("中断导入").performClick()
        org.junit.Assert.assertTrue(cancelled)
    }

    /** Issue #239：摘要弹窗报包详情件数与失败详情，给重新选择和去待确认。 */
    @Test fun museSummaryShowsPackageDetailFailuresAndActions() {
        var wentPending = false
        var reselected = false
        var dismissed = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onMuseImport = { reselected = true },
                    museSummary = MuseImportSummary(
                        packageId = "pkg-1",
                        state = MuseImportState.PARTIAL,
                        queued = 8,
                        skippedDuplicates = 1,
                        failed = 1,
                        totalItems = 10,
                        failures = listOf(
                            MuseImportFailure(
                                itemId = "item-002",
                                itemName = "黑色长裤",
                                reason = "这一件没存上，清出空间后重新导入这个包就能续上",
                            ),
                        ),
                    ),
                    onDismissMuseSummary = { dismissed = true },
                    onMuseSummaryGoPending = { wentPending = true },
                )
            }
        }
        composeRule.onNodeWithText("部分导入成功").assertIsDisplayed()
        composeRule.onNodeWithText(
            "这个包共 10 件：进待确认 8 件，重复跳过 1 件，没存上 1 件。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            "黑色长裤：这一件没存上，清出空间后重新导入这个包就能续上",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("重新选择标签包").performClick()
        org.junit.Assert.assertTrue(reselected)
        org.junit.Assert.assertTrue(dismissed)
        org.junit.Assert.assertFalse(wentPending)
    }

    /** 终审 P2：中断确认打开时导入自行完成，下一轮不误弹旧确认框。 */
    @Test fun interruptConfirmDoesNotLeakIntoNextImport() {
        val importing = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = demoImportState,
                    onMuseImport = {},
                    museImporting = importing.value,
                    onCancelMuseImport = {},
                )
            }
        }
        composeRule.onNodeWithText("Muse 标签包导入").performClick()
        composeRule.onNodeWithText("中断这次导入？").assertIsDisplayed()
        // 导入自行完成，确认框消失；下一轮导入开始不误弹。
        importing.value = false
        composeRule.onNodeWithText("中断这次导入？").assertDoesNotExist()
        importing.value = true
        composeRule.onNodeWithText("中断这次导入？").assertDoesNotExist()
    }
}
