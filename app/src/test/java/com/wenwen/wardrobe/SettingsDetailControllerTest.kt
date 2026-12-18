package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.settingsdetail.BackupPhase
import com.wenwen.wardrobe.ui.settingsdetail.ClearAllStep
import com.wenwen.wardrobe.ui.settingsdetail.ConflictChoice
import com.wenwen.wardrobe.ui.settingsdetail.NotificationPermission
import com.wenwen.wardrobe.ui.settingsdetail.RestoreConflict
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailController
import com.wenwen.wardrobe.ui.settingsdetail.SettingsDetailState
import com.wenwen.wardrobe.ui.settingsdetail.StorageBreakdown
import com.wenwen.wardrobe.ui.settingsdetail.UpdatePhase
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 23–29 设置二级菜单纯逻辑（Issue #88）。 */
class SettingsDetailControllerTest {

    @Test
    fun dailyReminderSharedAndTimeDisabledWhenOff() {
        val controller = SettingsDetailController()
        assertTrue(controller.state.reminderTimeEnabled)
        controller.setDailyReminder(false)
        assertFalse(controller.state.dailyReminder)
        assertFalse(controller.state.reminderTimeEnabled)
        // 关闭时改时间被拒绝
        controller.setReminderTime(8, 0)
        assertEquals("07:30", controller.state.reminderTimeLabel)
        controller.setDailyReminder(true)
        controller.setReminderTime(8, 5)
        assertEquals("08:05", controller.state.reminderTimeLabel)
        // 非法时间拒绝
        controller.setReminderTime(24, 0)
        assertEquals("08:05", controller.state.reminderTimeLabel)
    }

    @Test
    fun permissionDeniedBlocksReminderVisibly() {
        val controller = SettingsDetailController()
        controller.setNotificationPermission(NotificationPermission.DENIED)
        assertTrue(controller.state.reminderBlockedByPermission)
        controller.setDailyReminder(false)
        assertFalse(controller.state.reminderBlockedByPermission)
    }

    @Test
    fun notificationSwitchesAreIndependent() {
        val controller = SettingsDetailController()
        controller.setNotifyUpdateAvailable(false)
        controller.setNotifyBackup(true)
        assertTrue(controller.state.dailyReminder)
        assertFalse(controller.state.notifyUpdateAvailable)
        assertTrue(controller.state.notifyBackup)
        // 23 站内备份提示与 28 备份推送分开
        assertTrue(controller.state.backupReminderInApp)
    }

    @Test
    fun updateHappyPathAndCancelDownload() {
        val controller = SettingsDetailController(
            SettingsDetailState(versionName = "test.14"),
        )
        controller.startCheck()
        assertTrue(controller.state.updatePhase is UpdatePhase.Checking)
        // 检查中重复发起被拒绝
        controller.startCheck()
        controller.checkAvailable("test.15", "今天 06:40")
        controller.startDownload()
        controller.downloadProgress(0.5f)
        assertEquals(
            0.5f,
            (controller.state.updatePhase as UpdatePhase.Downloading).progress,
        )
        controller.downloadProgress(2f)
        assertEquals(
            1f,
            (controller.state.updatePhase as UpdatePhase.Downloading).progress,
        )
        // 取消下载回到有新版
        controller.cancelDownload()
        assertTrue(controller.state.updatePhase is UpdatePhase.Available)
        controller.startDownload()
        controller.downloadFinished()
        assertTrue(controller.state.updatePhase is UpdatePhase.Verifying)
        controller.verifyPassed()
        assertTrue(controller.state.updatePhase is UpdatePhase.InstallPendingAuth)
        controller.installAuthorized()
        assertTrue(controller.state.updatePhase is UpdatePhase.InstallSystemConfirm)
        controller.installCancelledByUser()
        assertTrue(controller.state.updatePhase is UpdatePhase.InstallCancelled)
        controller.retryInstall()
        assertTrue(controller.state.updatePhase is UpdatePhase.InstallPendingAuth)
    }

    @Test
    fun verifyFailureKeepsOldVersionAndAllowsRetry() {
        val controller = SettingsDetailController(
            SettingsDetailState(versionName = "test.14"),
        )
        controller.startCheck()
        controller.checkAvailable("test.15", "今天 06:40")
        controller.startDownload()
        controller.downloadFinished()
        controller.verifyFailed("校验失败，旧版保留")
        assertEquals("test.14", controller.state.versionName)
        assertTrue(controller.state.updatePhase is UpdatePhase.VerifyFailed)
        controller.startDownload()
        assertTrue(controller.state.updatePhase is UpdatePhase.Downloading)
    }

    @Test
    fun checkFailureAndUpToDate() {
        val controller = SettingsDetailController()
        // 未检查时不能直接报最新
        controller.checkUpToDate("今天 06:40")
        assertTrue(controller.state.updatePhase is UpdatePhase.NotChecked)
        controller.startCheck()
        controller.checkFailed("网络不可用")
        assertTrue(controller.state.updatePhase is UpdatePhase.Failed)
        controller.startCheck()
        controller.checkUpToDate("今天 07:00")
        assertTrue(controller.state.updatePhase is UpdatePhase.UpToDate)
    }

    @Test
    fun backupFailureKeepsLastBackupAndDoneClearsDot() {
        val controller = SettingsDetailController(
            SettingsDetailState(lastBackupLabel = "昨天 21:03", backupOverdueDot = true),
        )
        controller.startBackup()
        controller.backupFailed("空间不足")
        assertEquals("昨天 21:03", controller.state.lastBackupLabel)
        assertTrue(controller.state.backupPhase is BackupPhase.Failed)
        controller.startBackup()
        controller.backupDone("今天 08:00")
        assertEquals("今天 08:00", controller.state.lastBackupLabel)
        assertFalse(controller.state.backupOverdueDot)
    }

    @Test
    fun restoreConflictsPerItemAndUndoWindow() {
        val controller = SettingsDetailController(
            SettingsDetailState(
                restoreConflicts = listOf(
                    RestoreConflict("c1", "开衫", "状态不同"),
                    RestoreConflict("c2", "长裤", "标签不同"),
                ),
            ),
        )
        controller.setConflictChoice("c1", ConflictChoice.USE_BACKUP)
        assertEquals(
            ConflictChoice.USE_BACKUP,
            controller.state.restoreConflicts[0].choice,
        )
        assertEquals(
            ConflictChoice.KEEP_LOCAL,
            controller.state.restoreConflicts[1].choice,
        )
        assertFalse(controller.restoreSpaceSufficient(200, 100))
        assertTrue(controller.restoreSpaceSufficient(100, 100))
        controller.restoreDone()
        assertTrue(controller.state.restoreConflicts.isEmpty())
        assertTrue(controller.state.undoRestoreAvailable)
        controller.undoRestoreDone()
        assertFalse(controller.state.undoRestoreAvailable)
    }

    @Test
    fun cleanSnapshotOnly() {
        val controller = SettingsDetailController(
            SettingsDetailState(
                storage = StorageBreakdown("128 MB", "6 MB", "24 MB"),
            ),
        )
        controller.cleanSnapshotDone()
        val storage = controller.state.storage!!
        assertEquals("128 MB", storage.photoLabel)
        assertEquals("6 MB", storage.dataLabel)
        assertEquals("0 MB", storage.snapshotLabel)
        assertFalse(storage.snapshotCleanable)
    }

    @Test
    fun themeAndReduceMotionEffective() {
        val controller = SettingsDetailController(
            SettingsDetailState(reduceMotionSystem = true),
        )
        assertTrue(controller.state.reduceMotionEffective)
        controller.setReduceMotionManual(false)
        // 系统开着，手动关也仍生效
        assertTrue(controller.state.reduceMotionEffective)
        controller.setAppearance(AppearanceMode.Dark)
        assertEquals(AppearanceMode.Dark, controller.state.appearance)
    }

    @Test
    fun clearAllNeedsTwoConfirmsAndCancelKeepsData() {
        val controller = SettingsDetailController(
            SettingsDetailState(bodyInfoPresent = true, recycleCount = 2),
        )
        // 跳过第一步直接第二步被拒绝
        controller.confirmClearAllSecond()
        assertEquals(ClearAllStep.IDLE, controller.state.clearAllStep)
        controller.requestClearAll()
        controller.cancelClearAll()
        assertEquals(ClearAllStep.IDLE, controller.state.clearAllStep)
        assertTrue(controller.state.bodyInfoPresent)
        controller.requestClearAll()
        controller.confirmClearAllFirst()
        assertEquals(ClearAllStep.SECOND_CONFIRM, controller.state.clearAllStep)
        controller.confirmClearAllSecond()
        assertEquals(ClearAllStep.DONE, controller.state.clearAllStep)
        assertFalse(controller.state.bodyInfoPresent)
        assertEquals(0, controller.state.recycleCount)
        assertTrue(controller.state.exportExcludesCredentials)
    }
}
