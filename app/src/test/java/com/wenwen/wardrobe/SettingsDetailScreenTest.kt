package com.wenwen.wardrobe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.ui.settingsdetail.AboutSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.BackupSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.NotificationPermission
import com.wenwen.wardrobe.ui.settingsdetail.SettingsOperationResult
import com.wenwen.wardrobe.ui.settingsdetail.NotificationSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.PrivacySettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.ReminderSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.ThemeSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdatePhase
import com.wenwen.wardrobe.ui.settingsdetail.UpdateChangelogScreen
import com.wenwen.wardrobe.ui.settingsdetail.UpdateSettingsScreen
import com.wenwen.wardrobe.ui.settingsdetail.demoSettingsDetailState
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.update.UpdateSourceConfig
import com.wenwen.wardrobe.update.UpdateSourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 23–29 设置二级菜单，361x800 同设计图定义（Issue #88）。
 * 独立成屏未接导航，未改 ScreenshotTest/manifest（共享热点串行化）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class SettingsDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun reminderDesignContentToggleAndTimeCancelKeepsValue() {
        var saved: SettingsDetailState? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ReminderSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onStateChange = { saved = it },
                )
            }
        }
        composeRule.onNodeWithText("提醒").assertIsDisplayed()
        composeRule.onNodeWithText("每天最多一条，不催不愧疚").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("每日搭配提醒，已开启").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("提醒时间，07:30").performClick()
        composeRule.onNodeWithText("每天 07:30 提醒一次").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("小时增加").performClick()
        composeRule.onNodeWithText("每天 08:30 提醒一次").assertIsDisplayed()
        // 取消不改值
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onNodeWithContentDescription("提醒时间，07:30").assertIsDisplayed()
        // 关闭后时间禁用
        composeRule.onNodeWithContentDescription("每日搭配提醒，已开启").performClick()
        assertEquals(false, saved?.dailyReminder)
        composeRule.onNodeWithContentDescription("提醒时间，07:30").assertIsNotEnabled()
    }

    @Test
    fun reminderPermissionDeniedIsExplicit() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                ReminderSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState.copy(
                        notificationPermission = NotificationPermission.DENIED,
                    ),
                )
            }
        }
        composeRule.onNodeWithText("通知权限被关，提醒发不出去。", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("站内备份提醒不受影响", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun updateDesignContentCheckAndChangelog() {
        var checks = 0
        var openedChangelog = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onCheckUpdate = { checks++ },
                    onOpenChangelog = { openedChangelog++ },
                )
            }
        }
        composeRule.onNodeWithText("应用更新").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("当前版本，test.14 · 已是最新 · 上次检查 今天 06:40")
            .assertIsDisplayed()
        // Issue #230：上面检查更新行已移除，只保留底部按钮
        composeRule.onNodeWithContentDescription("检查更新，上次检查 今天 06:40")
            .assertDoesNotExist()
        // Issue #400 方案 A：更新页不展开日志全文，点入口进二级页，
        // 悬浮主按钮不再压住日志文字（遮挡回归的自动化断言）。
        composeRule.onNodeWithText("多了什么：", substring = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("更新日志，查看本版变化 · 缓存于 今天 06:40")
            .performClick()
        assertEquals(1, openedChangelog)
        composeRule.onNodeWithText("多了什么：", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("检查更新").performClick()
        assertEquals(1, checks)
        composeRule.onNodeWithText("检查中…").assertIsDisplayed()
    }

    @Test
    fun updateChangelogScreenShowsFullTextAndBack() {
        var backs = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateChangelogScreen(
                    onBack = { backs++ },
                    initialState = demoSettingsDetailState,
                )
            }
        }
        composeRule.onNodeWithText("更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("vtest.14 更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("多了什么：\n- 本版变化摘要。").assertIsDisplayed()
        composeRule.onNodeWithText("改好了什么：\n- 更新日志可以看全文了。")
            .assertIsDisplayed()
        // 二级页无悬浮主按钮，长文不被遮挡
        composeRule.onNodeWithContentDescription("检查更新").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun updateChangelogScreenFallsBackToSummary() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                UpdateChangelogScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState.copy(changelogFull = null),
                )
            }
        }
        composeRule.onNodeWithText("vtest.14 更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("本版变化摘要").assertIsDisplayed()
    }

    @Test
    fun updateDownloadingShowsProgressAndCancel() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                UpdateSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState.copy(
                        updatePhase = UpdatePhase.Downloading("test.15", 0.5f),
                    ),
                )
            }
        }
        composeRule.onNodeWithContentDescription("下载进度 50%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("取消下载").performClick()
        composeRule.onNodeWithText("下载新版").assertIsDisplayed()
    }

    @Test
    fun updateNoCacheChangelogPlaceholder() {
        var openedChangelog = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(
                    onBack = {},
                    initialState = SettingsDetailState(),
                    onOpenChangelog = { openedChangelog++ },
                )
            }
        }
        // 生产默认不造假：无版本、无缓存日志如实显示
        composeRule.onNodeWithContentDescription("当前版本，暂无版本信息 · 尚未检查")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更新日志，暂无缓存日志").performClick()
        assertEquals(1, openedChangelog)
        // 空占位只在二级页出现，更新页内不展开（Issue #400）
        composeRule.onNodeWithText("还没有缓存的更新日志，检查更新后这里显示本版变化。")
            .assertDoesNotExist()
    }

    @Test
    fun updateChangelogScreenNoCachePlaceholder() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateChangelogScreen(onBack = {}, initialState = SettingsDetailState())
            }
        }
        composeRule.onNodeWithText("更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("暂无缓存日志").assertIsDisplayed()
        composeRule.onNodeWithText("还没有缓存的更新日志，检查更新后这里显示本版变化。")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("检查更新").assertDoesNotExist()
    }

    @Test
    fun updateSourceRowDialogSaveAndCustomValidation() {
        var saved: UpdateSourceConfig? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState.copy(
                        updateSourceNotice = "正在使用备用更新源检查",
                    ),
                    onUpdateSourceChange = { saved = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("更新源，GitHub · 点按切换")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("正在使用备用更新源检查").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更新源选项 主源（不开代理优先）")
            .performClick()
        composeRule.onNodeWithText("保存").performClick()
        assertEquals(UpdateSourceKind.Primary, saved?.kind)
    }

    @Test
    fun updateSourceCustomInvalidPrefixRejected() {
        // 弹窗内输入框光标闪烁让 Robolectric 不 idle，非法前缀的
        // 拒绝路径在这里按保存前同一校验断言，弹窗三选另有界面测试。
        val invalid = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "http://127.0.0.1/x",
        )
        val error = runCatching { invalid.normalized() }.exceptionOrNull()
        assertEquals("自定义更新源前缀必须使用 HTTPS", error?.message)
        assertEquals(
            "自定义 127.0.0.1 · 点按切换",
            com.wenwen.wardrobe.ui.settingsdetail.updateSourceLabel(invalid),
        )
    }

    @Test
    fun aboutDesignContentLicensesAndFeedback() {
        var feedback = ""
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                AboutSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onSubmitFeedback = { feedback = it; SettingsOperationResult.COMPLETED },
                )
            }
        }
        composeRule.onNodeWithText("关于").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("版本，test.14").performClick()
        composeRule.onNodeWithText("完整版本号 test.14", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("开源许可，查看第三方许可").performClick()
        composeRule.onNodeWithText("Apache License 2.0", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("反馈，告诉我们哪里不好用，记录在本机").performClick()
        composeRule.onNodeWithContentDescription("发送反馈").assertIsNotEnabled()
        assertEquals("", feedback)
    }

    @Test
    fun backupDesignContentConflictPreviewAndOverwriteConfirm() {
        var merged = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                BackupSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onRestoreMerge = { merged = true },
                )
            }
        }
        composeRule.onNodeWithText("备份与存储").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("立即备份，上次备份 昨天 21:03")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("从备份恢复，点选备份文件，默认合并，可选覆盖")
            .performClick()
        composeRule.onNodeWithText("备份于 2026-12-17 21:03", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("先预览冲突，逐项选择，不整包覆盖：").assertIsDisplayed()
        composeRule.onNodeWithText("米白针织开衫").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("覆盖恢复").performScrollTo().performClick()
        composeRule.onNodeWithText("覆盖会清掉本机现在的 2 件单品", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onNodeWithContentDescription("合并恢复").performScrollTo().performClick()
        assertTrue(merged)
    }

    @Test
    fun backupRestoreRowOpensPickerDirectlyWithoutPreview() {
        // Issue #566 入口提显眼：没预览时点「从备份恢复」直达选文件，
        // 不再先展开再找按钮；已有预览时点行只展开，不重复开选择器。
        var picks = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                BackupSettingsScreen(
                    onBack = {},
                    initialState = SettingsDetailState(),
                    onPickRestoreFile = { picks++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("从备份恢复，点选备份文件，默认合并，可选覆盖")
            .performClick()
        assertEquals(1, picks)
    }

    @Test
    fun backupStorageCleanSnapshotOnly() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                BackupSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onCleanSnapshot = { true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("存储占用，照片 128 MB · 快照可清理")
            .performClick()
        composeRule.onNodeWithText("只能清理每日快照", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("清理快照").performScrollTo().performClick()
        composeRule.onNodeWithText("快照 0 MB", substring = true).assertIsDisplayed()
    }

    @Test
    fun themeThreeWaySelectAndReduceMotion() {
        var saved: SettingsDetailState? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ThemeSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onStateChange = { saved = it },
                )
            }
        }
        composeRule.onNodeWithText("主题外观").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("暗色，暖近黑 · 蜜桃药丸").performClick()
        assertEquals(AppearanceMode.Dark, saved?.appearance)
        composeRule.onNodeWithContentDescription("减少动效，跟随系统").performClick()
        assertEquals(true, saved?.reduceMotionManual)
        // 底栏材质两行可选（Issue #613），默认贴底栏选中。
        composeRule.onNodeWithContentDescription("贴底栏，实心底栏，选中项浅色胶囊")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("悬浮胶囊，半透明，内容从下面透出")
            .performScrollTo().performClick()
        assertEquals(
            com.wenwen.wardrobe.ui.theme.BottomBarStyle.Glass,
            saved?.bottomBarStyle,
        )
    }

    @Test
    fun notificationSeparateSwitches() {
        var saved: SettingsDetailState? = null
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                NotificationSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                    onStateChange = { saved = it },
                )
            }
        }
        composeRule.onNodeWithText("通知").assertIsDisplayed()
        // 每日搭配提醒开关只在 23 提醒页，28 不再重复（Issue #239）。
        composeRule.onNodeWithContentDescription("每日搭配，每天最多一条")
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("备份提醒，超期时每月最多一条")
            .performClick()
        assertEquals(true, saved?.notifyBackup)
        assertEquals(true, saved?.dailyReminder)
        assertEquals(true, saved?.notifyUpdateAvailable)
    }

    @Test
    fun privacyExportAndClearAllTwoConfirms() {
        var cleared = false
        var exported = false
        composeRule.setContent {
            var external by remember { mutableStateOf(demoSettingsDetailState) }
            WenwenWardrobeTheme(darkTheme = false) {
                PrivacySettingsScreen(
                    onBack = {},
                    initialState = external,
                    onExportData = { exported = true },
                    onClearAllData = {
                        cleared = true
                        // 模拟宿主异步执行完成回填已清空
                        external = external.copy(
                            clearAllStep =
                                com.wenwen.wardrobe.ui.settingsdetail.ClearAllStep.DONE,
                        )
                    },
                )
            }
        }
        composeRule.onNodeWithText("隐私与数据").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("导出我的数据，打包衣橱与记录").performClick()
        composeRule.onNodeWithText("导出包不含账号凭据", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("打包衣橱、记录、设置和衣服照片", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("身体信息", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("开始导出").performClick()
        assertTrue(exported)
        composeRule.onNodeWithContentDescription("清空全部数据，二次确认，不可恢复")
            .performClick()
        composeRule.onNodeWithText("将清空衣橱单品", substring = true).assertIsDisplayed()
        assertFalse(cleared)
        composeRule.onNodeWithText("继续").performClick()
        composeRule.onNodeWithText("再次确认清空").assertIsDisplayed()
        assertFalse(cleared)
        composeRule.onNodeWithText("确认清空").performClick()
        assertTrue(cleared)
        composeRule.onNodeWithContentDescription("清空全部数据，已清空").assertIsDisplayed()
    }

    @Test
    fun privacyHasNoBodyInfoRow() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = true) {
                PrivacySettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState,
                )
            }
        }
        composeRule.onNodeWithContentDescription("照片，只存本机，不上传")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("身体信息，只用于尺码建议，可清空")
            .assertDoesNotExist()
        composeRule.onNodeWithText("清空身体信息").assertDoesNotExist()
    }


    @Test
    fun externalStateBackfillUpdatesScreen() {
        // 接线方异步结果经 initialState 回填，页面不停留在中间态。
        composeRule.setContent {
            var external by remember {
                mutableStateOf(
                    demoSettingsDetailState.copy(updatePhase = UpdatePhase.Checking),
                )
            }
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(onBack = {}, initialState = external)
                androidx.compose.material3.TextButton(onClick = {
                    external = demoSettingsDetailState.copy(
                        updatePhase = UpdatePhase.Available("test.15", "刚刚"),
                    )
                }) { androidx.compose.material3.Text("回填结果") }
            }
        }
        composeRule.onNodeWithText("检查中…").assertIsDisplayed()
        composeRule.onNodeWithText("回填结果").performClick()
        composeRule.onNodeWithText("下载新版").assertIsDisplayed()
    }

    @Test
    fun defaultCallbacksDoNotFakeSuccess() {
        // 未接线（默认回调不执行）不显示导出完成、不写已清空。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PrivacySettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
            }
        }
        composeRule.onNodeWithContentDescription("导出我的数据，打包衣橱与记录").performClick()
        composeRule.onNodeWithText("开始导出").performClick()
        composeRule.onNodeWithText("导出完成", substring = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空全部数据，二次确认，不可恢复")
            .performClick()
        composeRule.onNodeWithText("继续").performClick()
        composeRule.onNodeWithText("确认清空").performClick()
        composeRule.onNodeWithContentDescription("清空全部数据，已清空").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("清空全部数据，二次确认，不可恢复")
            .assertIsDisplayed()
    }

    @Test
    fun cancelDownloadInvokesExecutionCallback() {
        var cancelled = false
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                UpdateSettingsScreen(
                    onBack = {},
                    initialState = demoSettingsDetailState.copy(
                        updatePhase = UpdatePhase.Downloading("test.15", 0.5f),
                    ),
                    onCancelDownload = { cancelled = true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("取消下载").performClick()
        assertTrue(cancelled)
        composeRule.onNodeWithText("下载新版").assertIsDisplayed()
    }

    // ------------------------------------------------------------ 证据录制
    // 设环境变量 SETTINGS_DETAIL_EVIDENCE_DIR 后本地录制 23-29 亮暗十四张，
    // CI 不设该变量自动跳过，不改 ScreenshotTest/manifest 共享热点（与 #118 串行）。
    private fun captureEvidence(name: String, dark: Boolean, page: @Composable () -> Unit) {
        val dir = System.getenv("SETTINGS_DETAIL_EVIDENCE_DIR")
        assumeTrue("未设 SETTINGS_DETAIL_EVIDENCE_DIR，跳过证据录制", !dir.isNullOrBlank())
        val outDir = File(dir!!).apply { mkdirs() }
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = dark) { page() } }
        composeRule.onRoot().captureRoboImage(
            filePath = File(
                outDir,
                "settings-detail-$name-${if (dark) "dark" else "light"}.png",
            ).absolutePath,
        )
    }

    @Test fun captureReminderLight() = captureEvidence("23-reminder", false) {
        ReminderSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureReminderDark() = captureEvidence("23-reminder", true) {
        ReminderSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureUpdateLight() = captureEvidence("24-update", false) {
        UpdateSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureUpdateDark() = captureEvidence("24-update", true) {
        UpdateSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureAboutLight() = captureEvidence("25-about", false) {
        AboutSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureAboutDark() = captureEvidence("25-about", true) {
        AboutSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureBackupLight() = captureEvidence("26-backup", false) {
        BackupSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureBackupDark() = captureEvidence("26-backup", true) {
        BackupSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureThemeLight() = captureEvidence("27-theme", false) {
        ThemeSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureThemeDark() = captureEvidence("27-theme", true) {
        ThemeSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureNotificationLight() = captureEvidence("28-notification", false) {
        NotificationSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun captureNotificationDark() = captureEvidence("28-notification", true) {
        NotificationSettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun capturePrivacyLight() = captureEvidence("29-privacy", false) {
        PrivacySettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
    @Test fun capturePrivacyDark() = captureEvidence("29-privacy", true) {
        PrivacySettingsScreen(onBack = {}, initialState = demoSettingsDetailState)
    }
}
