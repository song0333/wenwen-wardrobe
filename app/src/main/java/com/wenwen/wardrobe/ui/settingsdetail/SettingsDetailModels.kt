package com.wenwen.wardrobe.ui.settingsdetail

import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.ContentFontScale
import com.wenwen.wardrobe.update.UpdateSourceConfig

/**
 * 23–29 设置二级菜单的状态与纯逻辑（Issue #88）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md「设置二级七页」与评审修正、双会话清单：
 * 设置即时保存、无统一保存按钮；23 与 28 的每日搭配是同一开关；
 * 全部推送合计每天最多一条；24 更新四态齐全且校验失败保留旧版；
 * 26 恢复先预览冲突逐项选择、默认合并、可选覆盖二次确认、失败保留原数据；
 * 27 减少动效有效值等于系统或手动任一开启；29 清空二次确认、导出不含凭据。
 *
 * 本包由 09 设置页导航进入（Issue #88 集成）；真实数据由接线方
 * 通过 [SettingsDetailState] 注入并在 onStateChange 即时落盘。
 * 生产默认不造假：版本、备份时间、存储占用无数据时显示暂无；
 * [demoSettingsDetailState] 只供设计图同屏对比与截图证据，文案与设计图一致。
 */

enum class NotificationPermission { UNKNOWN, GRANTED, DENIED }

/**
 * 导出/反馈等执行结果。完成与失败都经状态回填呈现，
 * 未接线与进行中分开，不把未执行写成成功。
 */
enum class SettingsOperationResult { IDLE, IN_PROGRESS, COMPLETED, FAILED, NOT_WIRED }

/** 24 应用更新状态机：未检查/检查中/最新/有新版/下载/校验/安装/失败。 */
sealed interface UpdatePhase {
    /** 从未检查或缓存过期。lastCheckedLabel 为空表示从未检查。 */
    data class NotChecked(val lastCheckedLabel: String? = null) : UpdatePhase

    data object Checking : UpdatePhase

    data class UpToDate(val lastCheckedLabel: String) : UpdatePhase

    data class Available(val newVersion: String, val lastCheckedLabel: String) : UpdatePhase

    /** 下载中，progress 0..1，可取消，取消回到 Available。 */
    data class Downloading(val newVersion: String, val progress: Float) : UpdatePhase

    data class Verifying(val newVersion: String) : UpdatePhase

    /** 校验失败保留旧版，可重试下载。 */
    data class VerifyFailed(val newVersion: String, val message: String) : UpdatePhase

    /** 安装待用户授权（未知来源安装权限）。 */
    data class InstallPendingAuth(val newVersion: String) : UpdatePhase

    /** 系统安装确认中。 */
    data class InstallSystemConfirm(val newVersion: String) : UpdatePhase

    /** 用户在系统确认时取消，旧版不受影响，可再次安装。 */
    data class InstallCancelled(val newVersion: String) : UpdatePhase

    /** 检查或下载失败，保留输入与旧状态，可重试。 */
    data class Failed(val message: String, val lastCheckedLabel: String? = null) : UpdatePhase
}

/** 26 备份执行状态。失败保留原数据，不显示已备份。 */
sealed interface BackupPhase {
    data object Idle : BackupPhase
    data object Running : BackupPhase
    data class Done(val finishedLabel: String) : BackupPhase
    data class Failed(val message: String) : BackupPhase
}

/** 恢复冲突逐项选择：保留本机或用备份覆盖这一件。 */
enum class ConflictChoice { KEEP_LOCAL, USE_BACKUP }

data class RestoreConflict(
    val id: String,
    val label: String,
    val detail: String,
    val choice: ConflictChoice = ConflictChoice.KEEP_LOCAL,
)

/** 回收站一条：已删除单品，可找回或彻底删除。 */
data class RecycleItem(
    val id: String,
    val label: String,
    val deletedLabel: String,
)

/** 存储明细：照片/数据/快照。只有快照可清理，衣服照片不许清理。 */
data class StorageBreakdown(
    val photoLabel: String,
    val dataLabel: String,
    val snapshotLabel: String,
    val snapshotCleanable: Boolean = true,
    /** 三项合计文案，09 设置页摘要用。 */
    val totalLabel: String = "",
)

/** 29 清空二次确认状态机：空闲 → 第一次确认（列范围）→ 第二次确认 → 已清空。 */
enum class ClearAllStep { IDLE, FIRST_CONFIRM, SECOND_CONFIRM, DONE }

data class SettingsDetailState(
    // 23 提醒 / 28 通知共用每日搭配开关
    val dailyReminder: Boolean = true,
    val reminderHour: Int = 7,
    val reminderMinute: Int = 30,
    /** 23 备份提醒是站内提示，与 28 的备份推送开关分开。 */
    val backupReminderInApp: Boolean = true,
    val notificationPermission: NotificationPermission = NotificationPermission.UNKNOWN,
    // 28 通知分开开关
    val notifyUpdateAvailable: Boolean = true,
    val notifyBackup: Boolean = false,
    // 24 应用更新 / 25 关于
    val versionName: String = "",
    val channelLabel: String = "",
    /** 当前更新源（Issue #184）：默认 GitHub，主源未通验不自动启用。 */
    val updateSourceConfig: UpdateSourceConfig = UpdateSourceConfig.Github,
    /** 备用源切换或切源被拒的一次性提示，不持久化。 */
    val updateSourceNotice: String? = null,
    val updatePhase: UpdatePhase = UpdatePhase.NotChecked(),
    /** 更新日志缓存摘要与时间；为空显示空占位，不造假。 */
    val changelogSummary: String? = null,
    /** 更新日志全文与所属版本（Issue #230）：展开显示全文，不只摘要。 */
    val changelogFull: String? = null,
    val changelogVersion: String? = null,
    val changelogCachedLabel: String? = null,
    // 26 备份与存储
    val lastBackupLabel: String? = null,
    val backupPhase: BackupPhase = BackupPhase.Idle,
    val restoreConflicts: List<RestoreConflict> = emptyList(),
    /** 覆盖恢复会清除的本机件数，二次确认必须写清。 */
    val overwriteClearCount: Int = 0,
    val storage: StorageBreakdown? = null,
    val recycleCount: Int = 0,
    val recycleItems: List<RecycleItem> = emptyList(),
    /** 已选备份文件并校验通过的预览摘要；为空表示还没选文件。 */
    val restorePreviewLabel: String? = null,
    /** 恢复/撤销/回收站的执行结果或失败原因，经宿主回填。 */
    val restoreMessage: String? = null,
    /** 备份恢复清空等执行服务是否已接线；未接线页面明示，不报成功。 */
    val executionWired: Boolean = true,
    /** 恢复后七天内可撤销。 */
    val undoRestoreAvailable: Boolean = false,
    /** 距上次备份超过 30 天显示小红点，每月最多提示一次（由接线方判定）。 */
    val backupOverdueDot: Boolean = false,
    // 27 主题外观
    val appearance: AppearanceMode = AppearanceMode.System,
    /** 底栏材质（Issue #613）：默认实心贴底栏，切换即时生效落盘。 */
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.Solid,
    /** 内容字体缩放百分比（Issue #122）：80–140，5 步进，默认 100。 */
    val contentFontScalePercent: Int = ContentFontScale.DEFAULT_PERCENT,
    val reduceMotionManual: Boolean = false,
    val reduceMotionSystem: Boolean = false,
    // 29 隐私与数据
    val exportResult: SettingsOperationResult = SettingsOperationResult.IDLE,
    val feedbackResult: SettingsOperationResult = SettingsOperationResult.IDLE,
    val clearAllStep: ClearAllStep = ClearAllStep.IDLE,
    /** 清空全部的失败/部分完成提示；成功走 clearAllStep DONE。 */
    val clearAllMessage: String? = null,
) {
    /** 每日搭配关闭后提醒时间禁用。 */
    val reminderTimeEnabled: Boolean get() = dailyReminder

    /** 权限被拒时提醒实际发不出去，页面必须明示并给系统设置入口。 */
    val reminderBlockedByPermission: Boolean
        get() = dailyReminder &&
            notificationPermission == NotificationPermission.DENIED

    val reminderTimeLabel: String
        get() = "%02d:%02d".format(reminderHour, reminderMinute)

    /** 减少动效有效值：系统或手动任一开启即生效。 */
    val reduceMotionEffective: Boolean get() = reduceMotionSystem || reduceMotionManual

    /** 导出包不含账号凭据，固定为真，界面明示。 */
    val exportExcludesCredentials: Boolean get() = true
}

/** 设计图 23–29 演示数据，只供同屏对比/截图，生产接线不得使用。 */
val demoSettingsDetailState = SettingsDetailState(
    dailyReminder = true,
    reminderHour = 7,
    reminderMinute = 30,
    backupReminderInApp = true,
    notificationPermission = NotificationPermission.GRANTED,
    notifyUpdateAvailable = true,
    notifyBackup = false,
    versionName = "test.14",
    channelLabel = "test 测试渠道",
    updatePhase = UpdatePhase.UpToDate(lastCheckedLabel = "今天 06:40"),
    changelogSummary = "本版变化摘要",
    changelogFull = "多了什么：\n- 本版变化摘要。\n\n改好了什么：\n- 更新日志可以看全文了。",
    changelogVersion = "test.14",
    changelogCachedLabel = "今天 06:40",
    lastBackupLabel = "昨天 21:03",
    restoreConflicts = listOf(
        RestoreConflict("c1", "米白针织开衫", "本机已改状态，备份里是旧状态"),
        RestoreConflict("c2", "黑色直筒裤", "本机与备份标签不同"),
    ),
    overwriteClearCount = 2,
    restorePreviewLabel = "备份于 2026-12-17 21:03 · 24 件单品 · 72 张照片，校验已通过",
    recycleItems = listOf(
        RecycleItem("r1", "旧牛仔裤", "删除于 2026-12-15 10:20 · 三十天内找回"),
        RecycleItem("r2", "灰色卫衣", "删除于 2026-12-16 09:12 · 三十天内找回"),
    ),
    storage = StorageBreakdown(
        photoLabel = "128 MB",
        dataLabel = "6 MB",
        snapshotLabel = "24 MB",
    ),
    recycleCount = 2,
    appearance = AppearanceMode.System,
    reduceMotionManual = false,
)

/**
 * 七页共用控制器。所有变更返回新状态，调用方即时保存；
 * 非法状态转换直接拒绝（返回原状态），不假装成功。
 */
class SettingsDetailController(initial: SettingsDetailState = SettingsDetailState()) {
    var state: SettingsDetailState = initial
        private set

    private fun update(next: SettingsDetailState): SettingsDetailState {
        state = next
        return next
    }

    // ---- 23 提醒 / 28 通知 ----

    /** 23 与 28 同一开关，改一处两页同步。 */
    fun setDailyReminder(enabled: Boolean): SettingsDetailState =
        update(state.copy(dailyReminder = enabled))

    /** 时间选择器确定才调用；取消不调用，值不变。非法时间拒绝。 */
    fun setReminderTime(hour: Int, minute: Int): SettingsDetailState {
        if (hour !in 0..23 || minute !in 0..59) return state
        if (!state.reminderTimeEnabled) return state
        return update(state.copy(reminderHour = hour, reminderMinute = minute))
    }

    fun setBackupReminderInApp(enabled: Boolean): SettingsDetailState =
        update(state.copy(backupReminderInApp = enabled))

    fun setNotifyUpdateAvailable(enabled: Boolean): SettingsDetailState =
        update(state.copy(notifyUpdateAvailable = enabled))

    fun setNotifyBackup(enabled: Boolean): SettingsDetailState =
        update(state.copy(notifyBackup = enabled))

    fun setNotificationPermission(permission: NotificationPermission): SettingsDetailState =
        update(state.copy(notificationPermission = permission))

    // ---- 24 应用更新 ----

    /** 检查中、下载中、校验中、安装中不重复发起检查。 */
    fun startCheck(): SettingsDetailState = when (state.updatePhase) {
        is UpdatePhase.Checking, is UpdatePhase.Downloading, is UpdatePhase.Verifying,
        is UpdatePhase.InstallPendingAuth, is UpdatePhase.InstallSystemConfirm -> state
        else -> update(state.copy(updatePhase = UpdatePhase.Checking))
    }

    fun checkUpToDate(lastCheckedLabel: String): SettingsDetailState =
        if (state.updatePhase is UpdatePhase.Checking) {
            update(state.copy(updatePhase = UpdatePhase.UpToDate(lastCheckedLabel)))
        } else {
            state
        }

    fun checkAvailable(newVersion: String, lastCheckedLabel: String): SettingsDetailState =
        if (state.updatePhase is UpdatePhase.Checking) {
            update(
                state.copy(
                    updatePhase = UpdatePhase.Available(newVersion, lastCheckedLabel),
                ),
            )
        } else {
            state
        }

    fun checkFailed(message: String, lastCheckedLabel: String? = null): SettingsDetailState =
        if (state.updatePhase is UpdatePhase.Checking) {
            update(state.copy(updatePhase = UpdatePhase.Failed(message, lastCheckedLabel)))
        } else {
            state
        }

    fun startDownload(): SettingsDetailState = when (val phase = state.updatePhase) {
        is UpdatePhase.Available ->
            update(state.copy(updatePhase = UpdatePhase.Downloading(phase.newVersion, 0f)))
        is UpdatePhase.VerifyFailed ->
            update(state.copy(updatePhase = UpdatePhase.Downloading(phase.newVersion, 0f)))
        else -> state
    }

    fun downloadProgress(progress: Float): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.Downloading ?: return state
        return update(
            state.copy(
                updatePhase = phase.copy(progress = progress.coerceIn(0f, 1f)),
            ),
        )
    }

    /** 取消下载回到有新版，不丢检查结果。 */
    fun cancelDownload(): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.Downloading ?: return state
        return update(
            state.copy(
                updatePhase = UpdatePhase.Available(phase.newVersion, "刚刚"),
            ),
        )
    }

    fun downloadFinished(): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.Downloading ?: return state
        return update(state.copy(updatePhase = UpdatePhase.Verifying(phase.newVersion)))
    }

    /** 校验失败保留旧版，版本名不变。 */
    fun verifyFailed(message: String): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.Verifying ?: return state
        return update(
            state.copy(updatePhase = UpdatePhase.VerifyFailed(phase.newVersion, message)),
        )
    }

    fun verifyPassed(): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.Verifying ?: return state
        return update(
            state.copy(updatePhase = UpdatePhase.InstallPendingAuth(phase.newVersion)),
        )
    }

    fun installAuthorized(): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.InstallPendingAuth ?: return state
        return update(
            state.copy(updatePhase = UpdatePhase.InstallSystemConfirm(phase.newVersion)),
        )
    }

    fun installCancelledByUser(): SettingsDetailState {
        // 待授权阶段拒绝授权与系统确认阶段取消，都回到已取消、旧版不受影响。
        val phase = when (val current = state.updatePhase) {
            is UpdatePhase.InstallSystemConfirm ->
                UpdatePhase.InstallCancelled(current.newVersion)
            is UpdatePhase.InstallPendingAuth ->
                UpdatePhase.InstallCancelled(current.newVersion)
            else -> return state
        }
        return update(
            state.copy(updatePhase = phase),
        )
    }

    /** 取消后可再次走安装授权，不用重新下载校验。 */
    fun retryInstall(): SettingsDetailState {
        val phase = state.updatePhase as? UpdatePhase.InstallCancelled ?: return state
        return update(
            state.copy(updatePhase = UpdatePhase.InstallPendingAuth(phase.newVersion)),
        )
    }

    // ---- 26 备份与存储 ----

    fun startBackup(): SettingsDetailState =
        if (state.backupPhase is BackupPhase.Running) {
            state
        } else {
            update(state.copy(backupPhase = BackupPhase.Running))
        }

    fun backupDone(finishedLabel: String): SettingsDetailState =
        if (state.backupPhase is BackupPhase.Running) {
            update(
                state.copy(
                    backupPhase = BackupPhase.Done(finishedLabel),
                    lastBackupLabel = finishedLabel,
                    backupOverdueDot = false,
                ),
            )
        } else {
            state
        }

    /** 备份失败保留原数据与上次备份时间。 */
    fun backupFailed(message: String): SettingsDetailState =
        if (state.backupPhase is BackupPhase.Running) {
            update(state.copy(backupPhase = BackupPhase.Failed(message)))
        } else {
            state
        }

    fun setConflictChoice(id: String, choice: ConflictChoice): SettingsDetailState =
        update(
            state.copy(
                restoreConflicts = state.restoreConflicts.map {
                    if (it.id == id) it.copy(choice = choice) else it
                },
            ),
        )

    /** 空间不足先提示，不开始恢复。requiredBytes/availableBytes 由接线方实测。 */
    fun restoreSpaceSufficient(requiredBytes: Long, availableBytes: Long): Boolean =
        availableBytes >= requiredBytes

    /** 恢复完成：七天内可撤销，冲突预览清空。 */
    fun restoreDone(message: String? = null): SettingsDetailState = update(
        state.copy(
            restoreConflicts = emptyList(),
            restorePreviewLabel = null,
            restoreMessage = message,
            undoRestoreAvailable = true,
        ),
    )

    /** 恢复失败：预览保留可重试，原数据不动的说明经 message 明示。 */
    fun restoreFailed(message: String): SettingsDetailState =
        update(state.copy(restoreMessage = message))

    /** 清空失败回到空闲并明示，不写已清空。 */
    fun clearAllFailed(message: String): SettingsDetailState = update(
        state.copy(clearAllStep = ClearAllStep.IDLE, clearAllMessage = message),
    )

    fun undoRestoreDone(): SettingsDetailState =
        update(state.copy(undoRestoreAvailable = false))

    /** 只清理快照，照片与数据明细不动。 */
    fun cleanSnapshotDone(): SettingsDetailState {
        val storage = state.storage ?: return state
        return update(
            state.copy(
                storage = storage.copy(snapshotLabel = "0 MB", snapshotCleanable = false),
            ),
        )
    }

    // ---- 27 主题外观 ----

    /** 切换即时生效，调用方同步 AppearancePrefs。 */
    fun setAppearance(mode: AppearanceMode): SettingsDetailState =
        update(state.copy(appearance = mode))

    fun setBottomBarStyle(
        style: BottomBarStyle,
    ): SettingsDetailState = update(state.copy(bottomBarStyle = style))

    fun setContentFontScalePercent(percent: Int): SettingsDetailState =
        update(state.copy(contentFontScalePercent = ContentFontScale.normalizePercent(percent)))

    fun setReduceMotionManual(enabled: Boolean): SettingsDetailState =
        update(state.copy(reduceMotionManual = enabled))

    // ---- 29 隐私与数据 ----


    fun requestClearAll(): SettingsDetailState =
        if (state.clearAllStep == ClearAllStep.IDLE) {
            update(state.copy(clearAllStep = ClearAllStep.FIRST_CONFIRM))
        } else {
            state
        }

    fun confirmClearAllFirst(): SettingsDetailState =
        if (state.clearAllStep == ClearAllStep.FIRST_CONFIRM) {
            update(state.copy(clearAllStep = ClearAllStep.SECOND_CONFIRM))
        } else {
            state
        }

    /** 第二次确认才真正清空；任一步取消都回到空闲，数据不动。 */
    fun confirmClearAllSecond(): SettingsDetailState =
        if (state.clearAllStep == ClearAllStep.SECOND_CONFIRM) {
            update(
                state.copy(
                    clearAllStep = ClearAllStep.DONE,
                    clearAllMessage = null,
                    recycleItems = emptyList(),
                    restorePreviewLabel = null,
                    recycleCount = 0,
                    restoreConflicts = emptyList(),
                    undoRestoreAvailable = false,
                ),
            )
        } else {
            state
        }

    fun cancelClearAll(): SettingsDetailState =
        if (state.clearAllStep == ClearAllStep.DONE) {
            state
        } else {
            update(state.copy(clearAllStep = ClearAllStep.IDLE))
        }
}
