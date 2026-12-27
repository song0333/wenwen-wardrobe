package com.wenwen.wardrobe.ui.settingsdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.FileProvider
import com.wenwen.wardrobe.ui.flowimport.CameraAccess
import com.wenwen.wardrobe.ui.flowimport.classifyCameraAccess
import com.wenwen.wardrobe.ui.tryon.TryOnQrImageDecoder
import com.wenwen.wardrobe.ui.tryon.TryOnQrScanDialog
import java.io.File
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.data.analytics.AnalyticsPrefs
import com.wenwen.wardrobe.data.tryon.TryOnCacheScope
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnPhotoPreparer
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.ContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.tryon.PersonPhotoPreviewDialog
import com.wenwen.wardrobe.ui.tryon.PersonPhotoThumbnail
import com.wenwen.wardrobe.ui.tryon.displayNameOf
import com.wenwen.wardrobe.ui.tryon.isSuspectedScreenshotName
import com.wenwen.wardrobe.ui.tryon.TryOnImportConfirmDialog
import com.wenwen.wardrobe.ui.tryon.TryOnImportFailureDialog
import com.wenwen.wardrobe.ui.tryon.TryOnQueueConfigCard
import com.wenwen.wardrobe.ui.tryon.TryOnQueueConfigDialog
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import com.wenwen.wardrobe.ui.tryon.TryOnShortCodeDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** 打开系统文件选择器选备份包，校验与冲突预览经状态回填。 */
    onPickRestoreFile: () -> Unit = {},
    onCancelRestorePreview: () -> Unit = {},
    /** 异步执行，结果经 initialState 回填；页面不先报成功。 */
    onRestoreMerge: (List<RestoreConflict>) -> Unit = {},
    onRestoreOverwrite: () -> Unit = {},
    /** 清理快照同步执行，返回 true 才更新明细。 */
    onCleanSnapshot: () -> Boolean = { false },
    onUndoRestore: () -> Unit = {},
    onRestoreRecycleItem: (String) -> Unit = {},
    onPurgeRecycleItem: (String) -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    var confirmOverwrite by remember { mutableStateOf(false) }
    var purgeTarget by remember { mutableStateOf<RecycleItem?>(null) }
    fun apply(next: SettingsDetailState) = binding.apply(next)
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }
    fun startBackup() {
        if (!state.executionWired) return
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
            description = "点选备份文件，默认合并，可选覆盖",
            showChevron = true,
            onClick = {
                // 入口提显眼（Issue #566）：没预览时点行直达选文件，
                // 不再先展开再找「选择备份文件」；已有预览或可撤销时
                // 点行只展开收起，不重复打开选择器盖掉预览。
                if (state.executionWired && state.restorePreviewLabel == null &&
                    !state.undoRestoreAvailable
                ) {
                    expanded = "restore"
                    onPickRestoreFile()
                } else {
                    toggle("restore")
                }
            },
        )
        if (expanded == "restore") {
            if (!state.executionWired) {
                SettingsStatusText("备份恢复执行未接线，尚未恢复。")
            } else if (state.restorePreviewLabel == null) {
                SettingsStatusText(
                    "先选备份文件校验，再预览冲突逐项选择。默认合并，恢复前自动临时备份，七天内可撤销。",
                )
                Row {
                    SettingsSmallButton("选择备份文件", filled = true, onClick = onPickRestoreFile)
                }
            } else {
                SettingsStatusText(state.restorePreviewLabel)
                if (state.restoreConflicts.isEmpty()) {
                    SettingsStatusText("没有冲突，可以直接合并恢复。")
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
                        onRestoreMerge(state.restoreConflicts)
                    })
                    Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
                    SettingsSmallButton("覆盖恢复", onClick = { confirmOverwrite = true })
                    Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
                    SettingsSmallButton("取消预览", onClick = onCancelRestorePreview)
                }
            }
            ForwardTopNoticeAuto(state.restoreMessage)
            if (state.undoRestoreAvailable) {
                Row {
                    SettingsSmallButton("撤销上次恢复", onClick = onUndoRestore)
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
            if (state.recycleItems.isEmpty()) {
                SettingsStatusText("删除的单品三十天内可找回，超过自动彻底删除。")
            } else {
                state.recycleItems.forEach { item ->
                    SettingsCardRow(
                        title = item.label,
                        description = item.deletedLabel,
                    )
                    Row {
                        SettingsSmallButton("找回", filled = true, onClick = {
                            onRestoreRecycleItem(item.id)
                        })
                        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
                        SettingsSmallButton("彻底删除", onClick = { purgeTarget = item })
                    }
                    SettingsRowGap()
                }
            }
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "存储占用",
            description = state.storage?.let {
                "照片 ${it.photoLabel} · " +
                    if (it.snapshotCleanable) "快照可清理" else "暂无快照"
            }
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
                        "快照 ${storage.snapshotLabel}（含恢复撤销临时备份）。" +
                        "只能清理每日快照，不清理衣服照片和撤销备份。",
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
                    "覆盖会清掉本机现在的 ${state.overwriteClearCount} 件单品和全部记录，" +
                        "换成备份里的。恢复前会自动临时备份，七天内可撤销。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmOverwrite = false
                    onRestoreOverwrite()
                }) { Text("确认覆盖") }
            },
            dismissButton = {
                TextButton(onClick = { confirmOverwrite = false }) { Text("取消") }
            },
        )
    }
    purgeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { purgeTarget = null },
            title = { Text("彻底删除？") },
            text = { Text("「${target.label}」会彻底删除，照片没有其他单品在用时一起删，不可找回。") },
            confirmButton = {
                TextButton(onClick = {
                    purgeTarget = null
                    onPurgeRecycleItem(target.id)
                }) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { purgeTarget = null }) { Text("取消") }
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
        ContentFontScaleCard(
            percent = state.contentFontScalePercent,
            onPercentChange = { percent ->
                if (percent != state.contentFontScalePercent) {
                    apply(controller.setContentFontScalePercent(percent))
                }
            },
        )
        SettingsRowGap()
        // 底栏材质两行可选（Issue #613）：点选即时生效，默认贴底栏。
        SettingsCardRow(
            title = "贴底栏",
            description = "实心底栏，选中项浅色胶囊",
            showCheck = state.bottomBarStyle == BottomBarStyle.Solid,
            selected = state.bottomBarStyle == BottomBarStyle.Solid,
            onClick = { apply(controller.setBottomBarStyle(BottomBarStyle.Solid)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "悬浮胶囊",
            description = "半透明，内容从下面透出",
            showCheck = state.bottomBarStyle == BottomBarStyle.Glass,
            selected = state.bottomBarStyle == BottomBarStyle.Glass,
            onClick = { apply(controller.setBottomBarStyle(BottomBarStyle.Glass)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "减少动效",
            description = when {
                state.reduceMotionSystem -> "系统已开启，减少动效生效中"
                state.reduceMotionManual -> "已开启，页面直接切换"
                else -> "跟随系统"
            },
            switchChecked = state.reduceMotionManual,
            onSwitchChange = { apply(controller.setReduceMotionManual(it)) },
        )
        SettingsFootnote("照片不随模式变暗；字体与亮暗切换即时生效。")
    }
}

@Composable
private fun ContentFontScaleCard(percent: Int, onPercentChange: (Int) -> Unit) {
    val colors = LocalWenwenColors.current
    val normalized = ContentFontScale.normalizePercent(percent)
    Column(
        Modifier.fillMaxWidth()
            .background(colors.settingsCardSurface, WenwenTokens.Radius.cardSmall)
            .border(1.dp, colors.outlineSubtle, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.cardGap),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // 视觉标签与百分比只给眼睛看：滑杆 contentDescription/stateDescription
            // 已播报名称与当前值，重复节点会让 TalkBack 连读三遍（Issue #122b）。
            Text(
                "内容字体大小",
                style = WenwenTokens.Typography.rowTitle,
                color = colors.textPrimary,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Text(
                "$normalized%",
                style = WenwenTokens.Typography.captionStrong,
                color = colors.accentStrong,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Slider(
            value = normalized.toFloat(),
            onValueChange = { onPercentChange(ContentFontScale.normalizePercent(it)) },
            valueRange = ContentFontScale.MIN_PERCENT.toFloat()..ContentFontScale.MAX_PERCENT.toFloat(),
            steps = (ContentFontScale.MAX_PERCENT - ContentFontScale.MIN_PERCENT) /
                ContentFontScale.STEP_PERCENT - 1,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.settingsSegmentTrack,
            ),
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Size.touchLarge)
                .semantics {
                    contentDescription = "内容字体大小"
                    stateDescription = "$normalized%"
                },
        )
        // 100% 在量程三分之一处（中点是 110%），按数值位置对齐，不居中。
        // 刻度文案同理退出语义树，量程由滑杆 range 语义播报（Issue #122b）。
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            Text("80%", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text("100%", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            Spacer(Modifier.weight(2f))
            Text("140%", style = WenwenTokens.Typography.label, color = colors.textSecondary)
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        val contentScale = LocalContentFontScale.current
        Text(
            "米白针织开衫",
            style = WenwenTokens.Typography.titleSmall.scaledContent(contentScale),
            color = colors.textPrimary,
        )
        Text(
            "可在 80% 到 140% 之间调整衣服名称、搭配理由和说明文字，底栏小字不变。",
            style = WenwenTokens.Typography.body.scaledContent(contentScale),
            color = colors.textSecondary,
        )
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
        // 每日搭配提醒开关只在 23 提醒页，28 不再重复（Issue #239）。
        SettingsCardRow(
            title = "更新可用",
            description = "有新版时提醒",
            switchChecked = state.notifyUpdateAvailable,
            onSwitchChange = { apply(controller.setNotifyUpdateAvailable(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "备份提醒",
            description = "超期时每月最多一条",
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
    /** 异步导出，结果经 initialState.exportResult 回填。 */
    onExportData: () -> Unit = {},
    /** 异步清空，结果经 initialState.clearAllStep 回填。 */
    onClearAllData: () -> Unit = {},
    onBackupFirst: () -> Unit = {},
    /**
     * 半自动试穿队列（Issue #264）：宿主注入真控制器才显示配置、同意撤回
     * 与人物照入口；不注入时页面与基准图不变，默认关闭不影响手动队列。
     */
    semiAuto: TryOnSemiAutoController? = null,
    /** 本地埋点（Issue #156 B）：宿主注入才显示体验日志区。 */
    analyticsLogger: AnalyticsLogger? = null,
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var clearingInProgress by remember { mutableStateOf(false) }
    // 宿主回填完成或失败后复位，失败可再次确认重试。
    LaunchedEffect(state.clearAllStep) {
        if (state.clearAllStep != ClearAllStep.SECOND_CONFIRM) {
            clearingInProgress = false
        }
    }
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
            title = "照片",
            description = if (semiAuto == null) {
                "只存本机，不上传"
            } else {
                "默认只存本机，同意后才上传试穿队列"
            },
            showChevron = true,
            onClick = { toggle("photo") },
        )
        if (expanded == "photo") {
            SettingsStatusText(
                if (semiAuto == null) {
                    "照片只存本机，不上传。"
                } else {
                    "照片默认只存本机。只有你同意并点上传时，人物照和选中单品照" +
                        "才会压缩去掉位置信息后发到试穿队列；不同意就继续手动转发。"
                },
            )
        }
        if (semiAuto != null) {
            TryOnSemiAutoPrivacySection(semiAuto)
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
        if (analyticsLogger != null) {
            SettingsRowGap()
            AnalyticsPrivacySection(analyticsLogger)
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
        ForwardTopNoticeAuto(state.clearAllMessage)
        SettingsFootnote("清空前建议先备份；导出不含账号凭据。")
    }
    if (confirmExport) {
        AlertDialog(
            onDismissRequest = { confirmExport = false },
            title = { Text("导出我的数据？") },
            text = {
                Text("打包衣橱、记录、设置和衣服照片，导出包不含账号凭据。存到自己放心的地方。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmExport = false
                    onExportData()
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
                    "将清空衣橱单品、搭配、穿着记录、照片、回收站、" +
                        "喜欢、体验日志和备份快照，不可恢复。" +
                        "外观与提醒设置保留。清空前建议先备份。",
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
                TextButton(
                    enabled = !clearingInProgress,
                    onClick = {
                        // 异步执行，结果经状态回填；完成前不写已清空。
                        clearingInProgress = true
                        onClearAllData()
                    },
                ) { Text(if (clearingInProgress) "清空中…" else "确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { apply(controller.cancelClearAll()) }) {
                    Text("取消")
                }
            },
        )
    }
}

/** 29 隐私页半自动队列区（Issue #264）：配置、同意状态与撤回、人物照选择删除。 */
@Composable
private fun TryOnSemiAutoPrivacySection(semiAuto: TryOnSemiAutoController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notice by remember(semiAuto) { mutableStateOf<String?>(null) }
    var showConfig by remember(semiAuto) { mutableStateOf(false) }
    var refreshKey by remember(semiAuto) { mutableStateOf(0) }
    var config by remember(semiAuto, refreshKey) {
        mutableStateOf(TryOnSemiAuto.Config("", ""))
    }
    var consented by remember(semiAuto, refreshKey) { mutableStateOf(false) }
    var hasPerson by remember(semiAuto, refreshKey) { mutableStateOf(false) }
    // 配置文件导入（Issue #402）：暂存、失败分类、连通性三步与忙碌态。
    var staged by remember(semiAuto) {
        mutableStateOf<TryOnConfigImport.StagedConfig?>(null)
    }
    var importFailure by remember(semiAuto) {
        mutableStateOf<TryOnConfigImport.Failure?>(null)
    }
    var health by remember(semiAuto) {
        mutableStateOf<TryOnConfigImport.HealthResult?>(null)
    }
    var configBusy by remember(semiAuto) { mutableStateOf(false) }
    // 短码兑换（Issue #645 片 2）：弹窗开关与上次兑换失败的简短
    // 提示，暂存来源决定成功提示与失败重试出口。兑换与验签失败
    // 与文件导入共用失败弹窗（旧配置保留说明加手动填写出口），
    // 输码框内只留简短提示，不单独承担失败说明（终审 P1）。
    var showShortCode by remember(semiAuto) { mutableStateOf(false) }
    var shortCodeFailure by remember(semiAuto) {
        mutableStateOf<TryOnConfigImport.Failure?>(null)
    }
    // 暂存来源（文件/短码/扫码）：决定成功提示是否提醒删原件、
    // 失败弹窗点重试回哪个入口。扫码片 3 加入后三通道共用。
    var importSource by remember(semiAuto) {
        mutableStateOf(ConfigImportSource.FILE)
    }
    // 扫码导入（Issue #645 片 3）：弹窗开关、解码失败提示（留在
    // 扫码弹窗内明说并保留相册/短码/文件出口）、相机拒绝提示
    // （拒绝后相册仍可用）、拍照临时文件引用。
    var showQrScan by remember(semiAuto) { mutableStateOf(false) }
    var qrFailure by remember(semiAuto) {
        mutableStateOf<TryOnConfigImport.Failure?>(null)
    }
    var qrCameraNotice by remember(semiAuto) { mutableStateOf<String?>(null) }
    var pendingQrPhotoFile by remember(semiAuto) { mutableStateOf<File?>(null) }
    var personCache by remember(semiAuto, refreshKey) { mutableStateOf(false) }
    var itemCache by remember(semiAuto, refreshKey) { mutableStateOf(false) }
    var cacheConsentScope by remember(semiAuto) {
        mutableStateOf<TryOnCacheScope?>(null)
    }
    LaunchedEffect(semiAuto, refreshKey) {
        val snapshot = withContext(Dispatchers.IO) {
            val config = semiAuto.config()
            val cache = semiAuto.cacheConsent()
            Triple(config, semiAuto.consent().isConsented, semiAuto.hasPersonPhoto()) to
                (cache.isConsented(TryOnCacheScope.PERSON) to
                    cache.isConsented(TryOnCacheScope.ITEM))
        }
        config = snapshot.first.first
        consented = snapshot.first.second
        hasPerson = snapshot.first.third
        personCache = snapshot.second.first
        itemCache = snapshot.second.second
    }
    var showPersonPreview by remember(semiAuto) { mutableStateOf(false) }
    var pendingPersonBytes by remember(semiAuto) {
        mutableStateOf<ByteArray?>(null)
    }
    var pendingPersonSuspect by remember(semiAuto) { mutableStateOf(false) }
    val personLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use {
                    TryOnPhotoPreparer.prepareStream(it)
                }
            }
            if (bytes == null) {
                notice = "这张人物照读不出来，换一张再试。"
            } else {
                // 先预览确认再落槽（Issue #437），取消保留旧照。
                pendingPersonBytes = bytes
                pendingPersonSuspect = isSuspectedScreenshotName(
                    displayNameOf(context.contentResolver, uri),
                )
                showPersonPreview = true
            }
        }
    }
    // 配置文件导入（Issue #402）：选本地文件，内容解析加验签为准，
    // 不只认扩展名；大小上限在解析层封顶，读取也只读上限加一字节。
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        configBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(TryOnConfigImport.MAX_FILE_BYTES + 1)
                    var total = 0
                    while (total < buffer.size) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read < 0) break
                        total += read
                    }
                    buffer.copyOf(total)
                }
                if (bytes == null) {
                    TryOnConfigImport.ParseResult.Failed(
                        TryOnConfigImport.Failure.FILE_DAMAGED,
                    )
                } else {
                    TryOnConfigImport.parse(bytes, System.currentTimeMillis())
                }
            }
            configBusy = false
            when (result) {
                is TryOnConfigImport.ParseResult.Ok -> {
                    staged = result.staged
                    importSource = ConfigImportSource.FILE
                }
                is TryOnConfigImport.ParseResult.Failed -> {
                    importSource = ConfigImportSource.FILE
                    importFailure = result.failure
                }
            }
        }
    }
    fun launchImport() {
        importFailure = null
        importSource = ConfigImportSource.FILE
        importLauncher.launch(
            arrayOf("application/json", "application/octet-stream", "text/plain"),
        )
    }
    fun redeemShortCode(code: String) {
        configBusy = true
        shortCodeFailure = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                semiAuto.redeemShortCode(code)
            }
            configBusy = false
            when (outcome) {
                is TryOnSemiAutoController.ConfigCodeRedeemOutcome.Staged -> {
                    showShortCode = false
                    staged = outcome.staged
                    importSource = ConfigImportSource.SHORT_CODE
                }
                is TryOnSemiAutoController.ConfigCodeRedeemOutcome.Failed -> {
                    // 兑换类失败（码无效、限流、连不上）与验签失败
                    // 统一走文件导入失败弹窗：明示旧配置仍保留，
                    // 给重试与改用手动填写出口（终审 P1）。关输码
                    // 弹窗避免双弹窗叠放；简短提示留在输码框，
                    // 点重试重开时还能看到上次失败原因。
                    shortCodeFailure = outcome.failure
                    staged = null
                    importSource = ConfigImportSource.SHORT_CODE
                    showShortCode = false
                    importFailure = outcome.failure
                }
            }
        }
    }
    // 扫码导入（Issue #645 片 3）：相册选图主路径、系统拍照覆盖
    // 二维码在另一台设备屏幕上的情况；解码在本机、扫到合法载荷
    // 自动兑换，兑换与验签失败走共用失败弹窗（旧配置保留加手动
    // 填写出口，点重试重开扫码弹窗）。解码失败留在扫码弹窗明说，
    // 相册、短码、文件出口都在；相机拒绝后相册仍可用。
    fun decodeQrImage(uri: Uri, tempFile: File?) {
        configBusy = true
        qrFailure = null
        scope.launch {
            try {
                val decoded = withContext(Dispatchers.IO) {
                    TryOnQrImageDecoder.decode(context, uri)
                }
                when (decoded) {
                    is TryOnQrImageDecoder.Result.Failed ->
                        qrFailure = decoded.failure
                    is TryOnQrImageDecoder.Result.Code -> {
                        val outcome = withContext(Dispatchers.IO) {
                            semiAuto.redeemQrCode(decoded.code)
                        }
                        when (outcome) {
                            is TryOnSemiAutoController
                                .ConfigCodeRedeemOutcome.Staged -> {
                                showQrScan = false
                                staged = outcome.staged
                                importSource = ConfigImportSource.QR
                            }
                            is TryOnSemiAutoController
                                .ConfigCodeRedeemOutcome.Failed -> {
                                staged = null
                                importSource = ConfigImportSource.QR
                                showQrScan = false
                                importFailure = outcome.failure
                            }
                        }
                    }
                }
            } finally {
                // 拍照临时图只为解码，解完即删，不留原图。
                tempFile?.delete()
                configBusy = false
            }
        }
    }
    val qrAlbumLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        // 取消选图留在扫码弹窗，相册、拍照、短码出口都还在。
        if (uri != null) decodeQrImage(uri, tempFile = null)
    }
    fun launchQrAlbum() {
        try {
            qrAlbumLauncher.launch(
                PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        } catch (e: Exception) {
            qrCameraNotice = "相册打不开，可以拍照扫码，或改用输入短码。"
        }
    }
    val qrCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingQrPhotoFile
        pendingQrPhotoFile = null
        if (success && file != null) {
            decodeQrImage(Uri.fromFile(file), tempFile = file)
        } else {
            file?.delete()
            qrCameraNotice = "已取消拍照，可以从相册选二维码图片。"
        }
    }
    fun launchQrCamera() {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "config-qr-${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            pendingQrPhotoFile = file
            qrCameraNotice = null
            qrCameraLauncher.launch(uri)
        } catch (e: Exception) {
            pendingQrPhotoFile?.delete()
            pendingQrPhotoFile = null
            qrCameraNotice = "相机打不开，可以从相册选二维码图片，或改用输入短码。"
        }
    }
    fun qrCameraAccessNow(): CameraAccess {
        val prefs = context.getSharedPreferences(
            "settings-ui", Context.MODE_PRIVATE,
        )
        return classifyCameraAccess(
            granted = context.checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
            askedBefore = prefs.getBoolean("camera-permission-asked", false),
            shouldShowRationale = (context as? Activity)
                ?.shouldShowRequestPermissionRationale(
                    Manifest.permission.CAMERA,
                ) ?: false,
        )
    }
    val qrCameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            qrCameraNotice = null
            launchQrCamera()
        } else {
            // 相机拒绝不堵扫码：相册选图仍可用，明说出口。
            qrCameraNotice =
                if (qrCameraAccessNow() == CameraAccess.DENIED_PERMANENT) {
                    "相机权限已关闭。仍可从相册选二维码图片，" +
                        "或去系统设置里开启相机。"
                } else {
                    "相机权限没开。仍可从相册选二维码图片。"
                }
        }
    }
    fun launchQrPhoto() {
        when (qrCameraAccessNow()) {
            CameraAccess.GRANTED -> launchQrCamera()
            CameraAccess.DENIED_PERMANENT -> {
                qrCameraNotice = "相机权限已关闭。仍可从相册选二维码图片，" +
                    "或去系统设置里开启相机。"
            }
            CameraAccess.DENIED_RETRYABLE -> {
                context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("camera-permission-asked", true)
                    .apply()
                qrCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
    fun confirmImport() {
        val pending = staged ?: return
        configBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                semiAuto.importStagedConfig(pending)
            }
            configBusy = false
            health = result
            if (result.allPassed) {
                staged = null
                val expiry = java.time.format.DateTimeFormatter
                    .ofPattern("yyyy-MM-dd")
                    .withZone(java.time.ZoneId.systemDefault())
                    .format(java.time.Instant.ofEpochMilli(pending.expiresAtMillis))
                notice = "试穿队列配置导入成功，连接测试三步都通过。" +
                    "令牌尾号 •••• ${pending.tokenTail}，有效期到 $expiry。" +
                    (if (importSource == ConfigImportSource.FILE) "请删除刚才的配置文件原件。" else "") +
                    "同意仍单独处理，未同意前照片不会上传。"
                importSource = ConfigImportSource.FILE
                refreshKey++
            } else {
                importFailure = result.failure
            }
        }
    }
    fun retest() {
        // 重测的是已保存配置，失败重试不回输码弹窗。
        importSource = ConfigImportSource.FILE
        configBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { semiAuto.testConnection() }
            configBusy = false
            health = result
            notice = if (result.allPassed) {
                "连接测试三步都通过，队列可用。"
            } else {
                null
            }
            if (!result.allPassed) importFailure = result.failure
        }
    }
    SettingsRowGap()
    TryOnQueueConfigCard(
        config = config,
        freshness = TryOnConfigImport.freshness(config, System.currentTimeMillis()),
        health = health,
        busy = configBusy,
        onImport = { launchImport() },
        onScan = {
            importFailure = null
            qrFailure = null
            qrCameraNotice = null
            showQrScan = true
        },
        onShortCode = {
            importFailure = null
            shortCodeFailure = null
            showShortCode = true
        },
        onManual = { showConfig = true },
        onRetest = { retest() },
        onClear = {
            scope.launch {
                withContext(Dispatchers.IO) {
                    semiAuto.saveConfig(TryOnSemiAuto.Config("", ""))
                }
                health = null
                notice = "试穿队列配置已清空，半自动上传已关闭，手动转发照常可用。"
                refreshKey++
            }
        },
    )
    SettingsRowGap()
    SettingsCardRow(
        title = "上传知情同意",
        description = if (consented) "已同意，可撤回" else "未同意，照片不会上传",
        showChevron = consented,
        onClick = if (consented) {
            {
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        semiAuto.revokeConsent(System.currentTimeMillis())
                    }
                    notice = when (outcome) {
                        is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                        is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                    }
                    refreshKey++
                }
            }
        } else {
            null
        },
    )
    SettingsRowGap()
    SettingsCardRow(
        title = "人物照缓存",
        description = if (personCache) {
            "已打开，试穿只发标记，关掉即撤销并删除缓存"
        } else {
            "默认关闭，打开后下次试穿不用重复上传人物照"
        },
        switchChecked = personCache,
        onSwitchChange = { enabled ->
            if (enabled) {
                cacheConsentScope = TryOnCacheScope.PERSON
            } else {
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        semiAuto.setCacheConsent(
                            TryOnCacheScope.PERSON, false,
                            System.currentTimeMillis(),
                        )
                    }
                    notice = when (outcome) {
                        is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                        is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                    }
                    refreshKey++
                }
            }
        },
    )
    SettingsRowGap()
    SettingsCardRow(
        title = "单品照缓存",
        description = if (itemCache) {
            "已打开，同一件再试穿只发标记，关掉即撤销并删除缓存"
        } else {
            "默认关闭，打开后只缓存试穿选中的单品照"
        },
        switchChecked = itemCache,
        onSwitchChange = { enabled ->
            if (enabled) {
                cacheConsentScope = TryOnCacheScope.ITEM
            } else {
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        semiAuto.setCacheConsent(
                            TryOnCacheScope.ITEM, false,
                            System.currentTimeMillis(),
                        )
                    }
                    notice = when (outcome) {
                        is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                        is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                    }
                    refreshKey++
                }
            }
        },
    )
    SettingsRowGap()
    SettingsCardRow(
        title = "人物照",
        description = if (hasPerson) "已存本机，点按预览或更换" else "还没选，点按选择",
        showChevron = true,
        onClick = {
            if (hasPerson) {
                pendingPersonBytes = null
                showPersonPreview = true
            } else {
                personLauncher.launch("image/*")
            }
        },
        leadingContent = {
            PersonPhotoThumbnail(
                file = if (hasPerson) semiAuto.personPhotoFile() else null,
            )
        },
    )
    if (showPersonPreview) {
        PersonPhotoPreviewDialog(
            currentFile = semiAuto.personPhotoFile(),
            pendingBytes = pendingPersonBytes,
            suspectedScreenshot = pendingPersonSuspect,
            onReselect = {
                pendingPersonBytes = null
                pendingPersonSuspect = false
                showPersonPreview = false
                personLauncher.launch("image/*")
            },
            onConfirm = {
                val bytes = pendingPersonBytes
                pendingPersonBytes = null
                pendingPersonSuspect = false
                showPersonPreview = false
                if (bytes != null) {
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            semiAuto.savePersonPhoto(bytes)
                        }
                        notice = when (outcome) {
                            is TryOnSemiAutoController.Outcome.Ok ->
                                outcome.message + "上传前会再压缩并去掉位置信息。"
                            is TryOnSemiAutoController.Outcome.Failed ->
                                outcome.message
                        }
                        refreshKey++
                    }
                }
            },
            onDismiss = {
                pendingPersonBytes = null
                pendingPersonSuspect = false
                showPersonPreview = false
            },
        )
    }
    if (hasPerson) {
        SettingsRowGap()
        SettingsCardRow(
            title = "删除人物照",
            description = "只删本机这份，不影响已下载结果",
            showChevron = true,
            onClick = {
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        semiAuto.deletePersonPhoto()
                    }
                    notice = when (outcome) {
                        is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                        is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                    }
                    refreshKey++
                }
            },
        )
    }
    if (notice != null) {
        SettingsStatusText(notice!!)
    }
    SettingsFootnote(
        "试穿队列与照片缓存都默认关闭。上传同意版本 ${TryOnSemiAuto.CONSENT_VERSION}，" +
            "缓存同意版本 ${TryOnSemiAuto.CACHE_CONSENT_VERSION}，人物照与单品照分开开关；" +
            "撤回上传同意会一并关掉缓存并撤销标记。手动转发一直可用。",
    )
    cacheConsentScope?.let { cacheScope ->
        AlertDialog(
            onDismissRequest = { cacheConsentScope = null },
            title = { Text("打开${cacheScope.label}缓存？") },
            text = {
                Text(
                    if (cacheScope == TryOnCacheScope.PERSON) {
                        TryOnSemiAuto.CACHE_CONSENT_TEXT_PERSON
                    } else {
                        TryOnSemiAuto.CACHE_CONSENT_TEXT_ITEM
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    cacheConsentScope = null
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            semiAuto.setCacheConsent(
                                cacheScope, true, System.currentTimeMillis(),
                            )
                        }
                        notice = when (outcome) {
                            is TryOnSemiAutoController.Outcome.Ok -> outcome.message
                            is TryOnSemiAutoController.Outcome.Failed -> outcome.message
                        }
                        refreshKey++
                    }
                }) { Text("同意并打开") }
            },
            dismissButton = {
                TextButton(onClick = { cacheConsentScope = null }) {
                    Text("先不打开")
                }
            },
        )
    }
    staged?.let { pending ->
        TryOnImportConfirmDialog(
            staged = pending,
            oldHostLabel = if (config.isConfigured) {
                runCatching { java.net.URI(config.baseUrl).host }.getOrNull()
                    ?: config.baseUrl
            } else {
                null
            },
            busy = configBusy,
            onConfirm = { confirmImport() },
            onDismiss = {
                staged = null
                importSource = ConfigImportSource.FILE
            },
        )
    }
    if (showQrScan) {
        TryOnQrScanDialog(
            busy = configBusy,
            failure = qrFailure,
            cameraNotice = qrCameraNotice,
            onPickAlbum = { launchQrAlbum() },
            onTakePhoto = { launchQrPhoto() },
            onShortCode = {
                showQrScan = false
                shortCodeFailure = null
                showShortCode = true
            },
            onImportFile = {
                showQrScan = false
                launchImport()
            },
            onDismiss = {
                showQrScan = false
                qrFailure = null
                qrCameraNotice = null
            },
        )
    }
    if (showShortCode) {
        TryOnShortCodeDialog(
            busy = configBusy,
            failure = shortCodeFailure,
            onRedeem = { code -> redeemShortCode(code) },
            onDismiss = {
                showShortCode = false
                shortCodeFailure = null
            },
        )
    }
    importFailure?.let { failure ->
        TryOnImportFailureDialog(
            failure = failure,
            hadConfig = config.isConfigured,
            onRetry = {
                importFailure = null
                when {
                    staged != null -> confirmImport()
                    importSource == ConfigImportSource.SHORT_CODE -> {
                        // 重开输码弹窗，保留简短失败提示供核对改码。
                        showShortCode = true
                    }
                    importSource == ConfigImportSource.QR -> {
                        // 重开扫码弹窗，可换图或拍照再识别。
                        showQrScan = true
                    }
                    else -> launchImport()
                }
            },
            onManual = {
                importFailure = null
                staged = null
                importSource = ConfigImportSource.FILE
                shortCodeFailure = null
                showShortCode = false
                showQrScan = false
                showConfig = true
            },
            onDismiss = {
                importFailure = null
                staged = null
                importSource = ConfigImportSource.FILE
                shortCodeFailure = null
                showShortCode = false
                showQrScan = false
            },
        )
    }
    if (showConfig) {
        TryOnQueueConfigDialog(
            initialBaseUrl = config.baseUrl,
            // 从导入配置切手动填写须重新输入令牌（#402），不无意
            // 沿用导入令牌；手动配置之间留空不改。
            hasToken = config.token.isNotBlank() && config.keyId == null,
            onSave = { url, token ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val current = semiAuto.config()
                        // 手动保存不带导入元数据，不继承旧有效期（#402）。
                        semiAuto.saveConfig(
                            TryOnSemiAuto.Config(
                                baseUrl = url,
                                token = token.ifBlank { current.token },
                            ),
                        )
                    }
                    showConfig = false
                    health = null
                    notice = "试穿队列配置已保存到本机。同意后才能上传照片。"
                    refreshKey++
                }
            },
            onClear = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        semiAuto.saveConfig(TryOnSemiAuto.Config("", ""))
                    }
                    showConfig = false
                    notice = "试穿队列配置已清空，半自动上传已关闭，手动转发照常可用。"
                    refreshKey++
                }
            },
            onDismiss = { showConfig = false },
        )
    }
}

/**
 * 体验日志区（Issue #156 B）：默认关，首次开启先看说明确认；
 * 只记闭环动作枚举计数，不记照片名称搜索词；只存本机，
 * 导出经系统分享由本人决定去向，清除只删日志不改开关。
 */
@Composable
private fun AnalyticsPrivacySection(logger: AnalyticsLogger) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(AnalyticsPrefs.isEnabled(context)) }
    var count by remember { mutableStateOf(0) }
    var confirmEnable by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmExport by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(expanded, enabled) {
        if (expanded) count = logger.count()
    }
    SettingsCardRow(
        title = "体验日志",
        description = if (enabled) "已开启，只存本机" else "默认关，只存本机",
        showChevron = true,
        onClick = { expanded = !expanded },
    )
    if (expanded) {
        SettingsStatusText(
            "只记录入、穿了、收藏这类动作，不记照片、衣服名称和搜索词。" +
                "日志只存本机不上传，导出时由你自己分享。共 $count 条。",
        )
        SettingsCardRow(
            title = if (enabled) "关闭体验日志" else "开启体验日志",
            description = if (enabled) {
                "关闭后立即停止记录，已有日志保留"
            } else {
                "开启前先看说明"
            },
            showChevron = true,
            onClick = {
                if (enabled) {
                    AnalyticsPrefs.setEnabled(context, false)
                    enabled = false
                    status = "已关闭，已有日志保留，可单独清除"
                } else {
                    confirmEnable = true
                }
            },
        )
        SettingsCardRow(
            title = "导出体验日志",
            description = "JSON 文件，分享给谁由你决定",
            showChevron = true,
            onClick = { confirmExport = true },
        )
        if (confirmExport) {
            AlertDialog(
                onDismissRequest = { confirmExport = false },
                title = { Text("导出体验日志？") },
                text = {
                    Text(
                        "日志含试穿各阶段耗时与随机任务编号，不含照片、" +
                            "衣服名称和搜索词。导出后分享给谁由你决定，" +
                            "离开本机后无法撤回。",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmExport = false
                        scope.launch {
                            val json = withContext(Dispatchers.IO) {
                                logger.exportJson()
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                                putExtra(
                                    Intent.EXTRA_SUBJECT, "文文衣橱体验日志",
                                )
                            }
                            context.startActivity(
                                Intent.createChooser(intent, "导出体验日志"),
                            )
                        }
                    }) { Text("同意导出") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmExport = false }) {
                        Text("不导出")
                    }
                },
            )
        }
        SettingsCardRow(
            title = "清除体验日志",
            description = "只删日志，开关状态不变",
            showChevron = true,
            onClick = { confirmClear = true },
        )
        status?.let { SettingsStatusText(it) }
    }
    if (confirmEnable) {
        AlertDialog(
            onDismissRequest = { confirmEnable = false },
            title = { Text("开启体验日志？") },
            text = {
                Text(
                    "只记录录入、穿了、收藏这类动作的次数和结果，" +
                        "不记录照片、衣服名称和搜索词。日志只存本机，" +
                        "不上传；导出时由你自己分享，随时可以关闭和清除。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmEnable = false
                    AnalyticsPrefs.setEnabled(context, true)
                    enabled = true
                    status = "已开启，只存本机"
                }) { Text("开启") }
            },
            dismissButton = {
                TextButton(onClick = { confirmEnable = false }) {
                    Text("先不开")
                }
            },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除体验日志？") },
            text = { Text("将删除全部体验日志，开关状态不变。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        val cleared = withContext(Dispatchers.IO) {
                            logger.clear()
                        }
                        if (cleared) {
                            count = 0
                            status = "体验日志已清除"
                        } else {
                            status = "清除没成功，日志还在，可以再试一次"
                        }
                    }
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("取消")
                }
            },
        )
    }
}

/** 配置导入来源（Issue #645）：文件、短码、扫码三通道共用管线。 */
private enum class ConfigImportSource { FILE, SHORT_CODE, QR }
