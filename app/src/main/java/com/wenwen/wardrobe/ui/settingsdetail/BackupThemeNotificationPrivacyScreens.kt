package com.wenwen.wardrobe.ui.settingsdetail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.AppearanceMode

/**
 * 26 备份与存储、27 主题外观、28 通知、29 隐私与数据。
 * 由 09 设置页进入；状态注入、变更即时回调保存。
 */

@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    /** 接线方执行真实备份/恢复/清理并回填状态。 */
    onBackupNow: () -> Unit = {},
    /** 执行回调返回 true 才进入完成态；false 不报成功，结果经状态回填。 */
    onRestoreMerge: (List<RestoreConflict>) -> Boolean = { false },
    onRestoreOverwrite: () -> Boolean = { false },
    onCleanSnapshot: () -> Boolean = { false },
    onUndoRestore: () -> Boolean = { false },
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    var confirmOverwrite by remember { mutableStateOf(false) }
    fun apply(next: SettingsDetailState) = binding.apply(next)
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }
    fun startBackup() {
        val next = controller.startBackup()
        if (next != state) {
            apply(next)
            onBackupNow()
        }
    }
    SettingsDetailScaffold(
        title = "备份与存储",
        subtitle = "照片和记录都在本机",
        onBack = onBack,
        primaryButtonText = if (state.backupPhase is BackupPhase.Running) {
            "备份中…"
        } else {
            "立即备份"
        },
        primaryButtonEnabled = state.backupPhase !is BackupPhase.Running,
        onPrimaryButton = { startBackup() },
    ) {
        SettingsCardRow(
            title = "立即备份",
            description = when (val phase = state.backupPhase) {
                is BackupPhase.Running -> "正在备份…"
                is BackupPhase.Done -> "上次备份 ${phase.finishedLabel}"
                is BackupPhase.Failed -> "备份失败，原数据保留"
                BackupPhase.Idle ->
                    state.lastBackupLabel?.let { "上次备份 $it" } ?: "还没有备份过"
            },
            showChevron = true,
            showDot = state.backupOverdueDot,
            onClick = { startBackup() },
        )
        if (state.backupPhase is BackupPhase.Failed) {
            SettingsStatusText((state.backupPhase as BackupPhase.Failed).message)
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "从备份恢复",
            description = "默认合并，可选覆盖",
            showChevron = true,
            onClick = { toggle("restore") },
        )
        if (expanded == "restore") {
            if (state.restoreConflicts.isEmpty()) {
                SettingsStatusText("没有冲突。恢复默认合并，恢复前会自动临时备份，七天内可撤销。")
            } else {
                SettingsStatusText("先预览冲突，逐项选择，不整包覆盖：")
                state.restoreConflicts.forEach { conflict ->
                    SettingsCardRow(
                        title = conflict.label,
                        description = conflict.detail +
                            if (conflict.choice == ConflictChoice.KEEP_LOCAL) {
                                " · 保留本机"
                            } else {
                                " · 用备份"
                            },
                        showCheck = conflict.choice == ConflictChoice.USE_BACKUP,
                        onClick = {
                            apply(
                                controller.setConflictChoice(
                                    conflict.id,
                                    if (conflict.choice == ConflictChoice.KEEP_LOCAL) {
                                        ConflictChoice.USE_BACKUP
                                    } else {
                                        ConflictChoice.KEEP_LOCAL
                                    },
                                ),
                            )
                        },
                    )
                    SettingsRowGap()
                }
            }
            Row {
                SettingsSmallButton("合并恢复", filled = true, onClick = {
                    if (onRestoreMerge(state.restoreConflicts)) {
                        apply(controller.restoreDone())
                    }
                })
                Spacer(Modifier.width(10.dp))
                SettingsSmallButton("覆盖恢复", onClick = { confirmOverwrite = true })
            }
            if (state.undoRestoreAvailable) {
                Row {
                    SettingsSmallButton("撤销上次恢复", onClick = {
                        if (onUndoRestore()) apply(controller.undoRestoreDone())
                    })
                }
            }
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "回收站",
            description = if (state.recycleCount > 0) {
                "已删除 ${state.recycleCount} 件 · 三十天内找回"
            } else {
                "暂无已删除单品"
            },
            showChevron = true,
            onClick = { toggle("recycle") },
        )
        if (expanded == "recycle") {
            SettingsStatusText("删除的单品三十天内可找回，超过自动彻底删除。")
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "存储占用",
            description = state.storage?.let { "照片 ${it.photoLabel} · 快照可清理" }
                ?: "暂无统计",
            showChevron = true,
            onClick = { toggle("storage") },
        )
        if (expanded == "storage") {
            val storage = state.storage
            if (storage == null) {
                SettingsStatusText("还没有存储统计。")
            } else {
                SettingsStatusText(
                    "照片 ${storage.photoLabel}，数据 ${storage.dataLabel}，" +
                        "快照 ${storage.snapshotLabel}。只能清理快照，不清理衣服照片。",
                )
                Row {
                    SettingsSmallButton(
                        text = "清理快照",
                        enabled = storage.snapshotCleanable,
                        onClick = {
                            if (onCleanSnapshot()) apply(controller.cleanSnapshotDone())
                        },
                    )
                }
            }
        }
        SettingsFootnote("恢复前自动临时备份，七天内可撤销；提醒每月最多一次。")
    }
    if (confirmOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmOverwrite = false },
            title = { Text("覆盖恢复？") },
            text = {
                Text(
                    "覆盖会清除本机 ${state.overwriteClearCount} 件与备份不一致的记录，" +
                        "恢复前会自动临时备份，七天内可撤销。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmOverwrite = false
                    if (onRestoreOverwrite()) apply(controller.restoreDone())
                }) { Text("确认覆盖") }
            },
            dismissButton = {
                TextButton(onClick = { confirmOverwrite = false }) { Text("取消") }
            },
        )
    }
}

@Composable
fun ThemeSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    fun apply(next: SettingsDetailState) = binding.apply(next)
    SettingsDetailScaffold(
        title = "主题外观",
        subtitle = "亮暗跟随系统也可固定",
        onBack = onBack,
    ) {
        SettingsCardRow(
            title = "外观",
            description = "跟随系统",
            showCheck = state.appearance == AppearanceMode.System,
            selected = state.appearance == AppearanceMode.System,
            onClick = { apply(controller.setAppearance(AppearanceMode.System)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "亮色",
            description = "纯白底 · 驼棕药丸",
            showCheck = state.appearance == AppearanceMode.Light,
            selected = state.appearance == AppearanceMode.Light,
            onClick = { apply(controller.setAppearance(AppearanceMode.Light)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "暗色",
            description = "暖近黑 · 蜜桃药丸",
            showCheck = state.appearance == AppearanceMode.Dark,
            selected = state.appearance == AppearanceMode.Dark,
            onClick = { apply(controller.setAppearance(AppearanceMode.Dark)) },
        )
        SettingsRowGap()
        // 底栏形态是说明，不是切换入口
        SettingsCardRow(
            title = "底栏形态",
            description = "悬浮胶囊滑动药丸",
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "减少动效",
            description = when {
                state.reduceMotionSystem -> "系统已开启，减少动效生效中"
                state.reduceMotionManual -> "已开启，只留淡入淡出"
                else -> "跟随系统"
            },
            switchChecked = state.reduceMotionManual,
            onSwitchChange = { apply(controller.setReduceMotionManual(it)) },
        )
        SettingsFootnote("照片不随模式变暗；切换即时生效。")
    }
}

@Composable
fun NotificationSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    onOpenSystemNotificationSettings: () -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    fun apply(next: SettingsDetailState) = binding.apply(next)
    SettingsDetailScaffold(
        title = "通知",
        subtitle = "只发真正有用的",
        onBack = onBack,
    ) {
        SettingsCardRow(
            title = "每日搭配",
            description = "每天最多一条",
            switchChecked = state.dailyReminder,
            onSwitchChange = { apply(controller.setDailyReminder(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "更新可用",
            description = "有新版时提醒",
            switchChecked = state.notifyUpdateAvailable,
            onSwitchChange = { apply(controller.setNotifyUpdateAvailable(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "备份提醒",
            description = "站内为主",
            switchChecked = state.notifyBackup,
            onSwitchChange = { apply(controller.setNotifyBackup(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "系统通知权限",
            description = when (state.notificationPermission) {
                NotificationPermission.GRANTED -> "已允许"
                NotificationPermission.DENIED -> "已被系统关闭，点这里去开启"
                NotificationPermission.UNKNOWN -> "未确认，点这里查看"
            },
            showChevron = true,
            onClick = onOpenSystemNotificationSettings,
        )
        if (state.notificationPermission == NotificationPermission.DENIED) {
            SettingsStatusText("系统权限被关，推送发不出去，应用内功能不受影响。")
        }
        SettingsFootnote("关掉不影响应用内功能。")
    }
}

@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    /** 执行回调返回 true 才进入完成态；false 不报成功，结果经状态回填。 */
    onClearBodyInfo: () -> Boolean = { false },
    /** 结果写入状态呈现；异步完成经 initialState.exportResult 回填。 */
    onExportData: () -> SettingsOperationResult = { SettingsOperationResult.NOT_WIRED },
    onClearAllData: () -> Boolean = { false },
    onBackupFirst: () -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    var confirmClearBody by remember { mutableStateOf(false) }
    var confirmExport by remember { mutableStateOf(false) }
    fun apply(next: SettingsDetailState) = binding.apply(next)
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }
    SettingsDetailScaffold(
        title = "隐私与数据",
        subtitle = "数据只存本机",
        onBack = onBack,
    ) {
        SettingsCardRow(
            title = "身体信息",
            description = if (state.bodyInfoPresent) {
                "只用于尺码建议，可清空"
            } else {
                "暂无身体信息"
            },
            showChevron = true,
            onClick = { toggle("body") },
        )
        if (expanded == "body") {
            SettingsStatusText("身体信息只用于尺码建议，只存本机。")
            Row {
                SettingsSmallButton(
                    text = "清空身体信息",
                    enabled = state.bodyInfoPresent,
                    onClick = { confirmClearBody = true },
                )
            }
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "照片",
            description = "不上传，分享时去定位信息",
            showChevron = true,
            onClick = { toggle("photo") },
        )
        if (expanded == "photo") {
            SettingsStatusText("照片只存本机，分享出去的图会去掉定位信息。")
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "导出我的数据",
            description = "打包衣橱与记录",
            showChevron = true,
            onClick = { confirmExport = true },
        )
        when (state.exportResult) {
            SettingsOperationResult.COMPLETED ->
                SettingsStatusText("导出完成，导出包不含账号凭据。")
            SettingsOperationResult.IN_PROGRESS -> SettingsStatusText("正在导出…")
            SettingsOperationResult.FAILED -> SettingsStatusText("导出失败，原数据保留，可重试。")
            SettingsOperationResult.NOT_WIRED ->
                SettingsStatusText("导出入口未接线，尚未导出。")
            SettingsOperationResult.IDLE -> Unit
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "清空全部数据",
            description = if (state.clearAllStep == ClearAllStep.DONE) {
                "已清空"
            } else {
                "二次确认，不可恢复"
            },
            showChevron = true,
            enabled = state.clearAllStep != ClearAllStep.DONE,
            onClick = { apply(controller.requestClearAll()) },
        )
        SettingsFootnote("清空前建议先备份；导出不含账号凭据。")
    }
    if (confirmClearBody) {
        AlertDialog(
            onDismissRequest = { confirmClearBody = false },
            title = { Text("清空身体信息？") },
            text = { Text("尺码建议将不再使用身体信息，衣橱数据不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearBody = false
                    if (onClearBodyInfo()) apply(controller.clearBodyInfo())
                }) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearBody = false }) { Text("取消") }
            },
        )
    }
    if (confirmExport) {
        AlertDialog(
            onDismissRequest = { confirmExport = false },
            title = { Text("导出我的数据？") },
            text = { Text("打包衣橱与记录，导出包不含账号凭据。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExport = false
                    apply(state.copy(exportResult = onExportData()))
                }) { Text("开始导出") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExport = false }) { Text("取消") }
            },
        )
    }
    if (state.clearAllStep == ClearAllStep.FIRST_CONFIRM) {
        AlertDialog(
            onDismissRequest = { apply(controller.cancelClearAll()) },
            title = { Text("清空全部数据？") },
            text = {
                Text(
                    "将清空衣橱单品、搭配记录、身体信息与回收站，不可恢复。" +
                        "清空前建议先备份。",
                )
            },
            confirmButton = {
                TextButton(onClick = { apply(controller.confirmClearAllFirst()) }) {
                    Text("继续")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        apply(controller.cancelClearAll())
                        onBackupFirst()
                    }) { Text("先去备份") }
                    TextButton(onClick = { apply(controller.cancelClearAll()) }) {
                        Text("取消")
                    }
                }
            },
        )
    }
    if (state.clearAllStep == ClearAllStep.SECOND_CONFIRM) {
        AlertDialog(
            onDismissRequest = { apply(controller.cancelClearAll()) },
            title = { Text("再次确认清空") },
            text = { Text("清空后不可恢复，照片和记录都会删除。确定要清空吗？") },
            confirmButton = {
                TextButton(onClick = {
                    // 先执行、成功才写已清空；失败回到空闲，数据不动。
                    if (onClearAllData()) {
                        apply(controller.confirmClearAllSecond())
                    } else {
                        apply(controller.cancelClearAll())
                    }
                }) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { apply(controller.cancelClearAll()) }) {
                    Text("取消")
                }
            },
        )
    }
}
