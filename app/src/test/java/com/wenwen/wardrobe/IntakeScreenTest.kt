package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.CaptureUiState
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.imports.ImportEntry
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 线 C 页面委托：16 快门/相册走宿主，17 确认失败保留，06 入口分流。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class IntakeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun captureExternalShutterAndAlbumDelegateToHost() {
        var shutter = 0
        var album = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(emptyList()),
                    externalShots = listOf(
                        CapturedShot("s1", "第1件", ShotStatus.READY, 0.96f),
                    ),
                    cameraDenied = false,
                    onAlbumImport = { album++ },
                    onShutterRequest = { shutter++ },
                )
            }
        }
        composeRule.onNodeWithText("已拍 1 件 · 识别中 0 件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("快门，拍一件").performClick()
        assertEquals(1, shutter)
        composeRule.onNodeWithContentDescription("相册").performClick()
        assertEquals(1, album)
    }

    @Test fun captureDeniedOffersAlbumAndRetryCamera() {
        var album = 0
        var retry = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(emptyList()),
                    externalShots = emptyList(),
                    cameraDenied = true,
                    onAlbumImport = { album++ },
                    onRetryOpenCamera = { retry++ },
                    showRetryCamera = true,
                )
            }
        }
        composeRule.onNodeWithText("从相册批量导入").assertIsDisplayed().performClick()
        assertEquals(1, album)
        composeRule.onNodeWithText("重新申请相机权限").assertIsDisplayed().performClick()
        assertEquals(1, retry)
    }

    @Test fun captureDeniedWithShotsCanFinishAndRemove() {
        var finishRequests = 0
        var shutter = 0
        val removed = mutableListOf<String>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(emptyList()),
                    externalShots = listOf(
                        CapturedShot("s1", "第1件", ShotStatus.READY, 0.96f),
                        CapturedShot("s2", "第2件", ShotStatus.READY, 0.96f),
                    ),
                    cameraDenied = true,
                    onAlbumImport = {},
                    onRetryOpenCamera = {},
                    showRetryCamera = true,
                    onRemoveShot = { removed += it.id },
                    onShutterRequest = { shutter++ },
                    onFinishRequest = { _, _ -> finishRequests++ },
                )
            }
        }
        // 已拍不被拒绝横幅藏掉（Issue #312）：计数、移除、确认都在。
        composeRule.onNodeWithText("已拍 2 件 · 识别中 0 件").assertExists()
        composeRule.onNodeWithContentDescription("移除第1件").assertExists()
            .performScrollTo().performClick()
        assertEquals(listOf("s1"), removed)
        // 可重试拒绝点快门也不反复弹框，只走横幅重新申请按钮。
        composeRule.onNodeWithContentDescription("快门，拍一件").assertExists()
            .performScrollTo().performClick()
        assertEquals(0, shutter)
        composeRule.onNodeWithContentDescription("拍完了，去确认（1）")
            .assertExists().performScrollTo().performClick()
        assertEquals(1, finishRequests)
    }

    @Test fun capturePermanentlyDeniedOffersSettingsAndShutterDoesNotRequest() {
        var shutter = 0
        var settings = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(emptyList()),
                    externalShots = listOf(
                        CapturedShot("s1", "第1件", ShotStatus.READY, 0.96f),
                    ),
                    cameraDenied = true,
                    cameraPermanentlyDenied = true,
                    onShutterRequest = { shutter++ },
                    onOpenCameraSettings = { settings++ },
                    showRetryCamera = true,
                )
            }
        }
        composeRule.onNodeWithText("去设置开启相机").assertIsDisplayed()
            .performClick()
        assertEquals(1, settings)
        composeRule.onNodeWithText("重新申请相机权限").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("快门，拍一件").assertExists()
            .performScrollTo().performClick()
        // 永久拒绝点快门不盲目申请，系统不会弹窗。
        assertEquals(0, shutter)
        composeRule.onNodeWithText("相机权限已关闭，点上面去设置开启，或从相册导入")
            .assertExists()
    }

    @Test fun pendingConfirmFailureKeepsItemAndInput() {
        val item = PendingItem(
            id = "p1",
            name = "米白针织开衫",
            aiLine = "演示识别：米白针织开衫，春秋可穿",
            confidencePercent = 82,
            categoryLabel = "上衣 · 针织衫",
            category = Category.TOP,
            seasons = setOf(Season.SPRING),
            uncertainFields = setOf(PendingField.SEASON),
            photoHash = "a".repeat(64),
            lowConfidenceReason = "演示识别：季节拿不准，请核对",
            isDemoRecognition = true,
        )
        var attempts = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    onConfirmRequest = { _, done ->
                        attempts++
                        done(false)
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("米白针织开衫，上衣 · 针织衫，春，点开核对")
            .performClick()
        composeRule.onNodeWithText("演示识别：季节拿不准，请核对")
            .assertIsDisplayed()
        composeRule.onNodeWithText("有拿不准的地方，已标请核对 · 演示识别")
            .assertIsDisplayed()
        composeRule.onNodeWithText("确认入库").performClick()
        assertEquals(1, attempts)
        // 失败后当前件和已填选择保留，还能再试。
        composeRule.onNodeWithText("入库没成功，这件和已填的都保留，再试一次")
            .assertExists()
        composeRule.onNodeWithText("确认入库").assertIsDisplayed().performClick()
        assertEquals(2, attempts)
    }

    @Test fun importRealCountsAndEntryDelegation() {
        val entries = mutableListOf<ImportEntry>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = ImportUiState.Content(
                        importedCount = 2,
                        pendingCount = 3,
                    ),
                    onEntrySelected = { entries += it },
                )
            }
        }
        composeRule.onNodeWithText("衣橱共2件").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("相册批量，从相册选择多张图片，一次导入多件")
            .performClick()
        composeRule.onNodeWithContentDescription("待确认，标签待核对，确认后加入衣橱，3 件待确认")
            .performClick()
        assertTrue(ImportEntry.ALBUM in entries)
        assertTrue(ImportEntry.PENDING in entries)
    }
    @Test fun pendingRetakeDeniedShowsFeedbackAndAlbumReplace() {
        val item = PendingItem(
            id = "p1",
            name = "米白针织开衫",
            aiLine = "演示识别：米白针织开衫，春秋可穿",
            confidencePercent = 82,
            categoryLabel = "上衣 · 针织衫",
            category = Category.TOP,
            seasons = setOf(Season.SPRING),
            photoHash = "a".repeat(64),
            isDemoRecognition = true,
        )
        var albumReplace = 0
        var retryCamera = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    onRetake = { retryCamera++ },
                    retakeNotice = "相机权限没开，重拍没成功。原来的照片和选择保留。",
                    onRetakeAlbum = { albumReplace++ },
                )
            }
        }
        composeRule.onNodeWithText("相机权限没开，重拍没成功。原来的照片和选择保留。")
            .assertIsDisplayed()
        composeRule.onNodeWithText("从相册选一张替换").assertIsDisplayed().performClick()
        assertEquals(1, albumReplace)
        composeRule.onNodeWithText("重新申请相机权限").assertIsDisplayed().performClick()
        assertEquals(1, retryCamera)
    }
}
