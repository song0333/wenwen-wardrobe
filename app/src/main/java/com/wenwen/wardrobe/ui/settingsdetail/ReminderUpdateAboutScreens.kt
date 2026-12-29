package com.wenwen.wardrobe.ui.settingsdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 23 提醒、24 应用更新、25 关于。由 09 设置页进入；
 * 状态由 [initialState] 注入，每次变更经 onStateChange 即时保存。
 */

@Composable
fun ReminderSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    onOpenSystemNotificationSettings: () -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val controller = binding.controller
    val state = binding.state
    var pickingTime by remember { mutableStateOf(false) }
    fun apply(next: SettingsDetailState) = binding.apply(next)
    SettingsDetailScaffold(
        title = "提醒",
        subtitle = "每天最多一条，不催不愧疚",
        onBack = onBack,
    ) {
        SettingsCardRow(
            title = "每日搭配提醒",
            description = if (state.dailyReminder) "已开启" else "已关闭",
            switchChecked = state.dailyReminder,
            onSwitchChange = { apply(controller.setDailyReminder(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "提醒时间",
            description = state.reminderTimeLabel,
            showChevron = true,
            enabled = state.reminderTimeEnabled,
            onClick = { pickingTime = true },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "备份提醒",
            description = "站内提示",
            switchChecked = state.backupReminderInApp,
            onSwitchChange = { apply(controller.setBackupReminderInApp(it)) },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "通知权限",
            description = when (state.notificationPermission) {
                NotificationPermission.GRANTED -> "已允许"
                NotificationPermission.DENIED -> "已被系统关闭，点这里去开启"
                NotificationPermission.UNKNOWN -> "未确认，点这里查看"
            },
            showChevron = true,
            onClick = onOpenSystemNotificationSettings,
        )
        if (state.notificationPermission == NotificationPermission.DENIED) {
            SettingsStatusText(
                "通知权限被关，提醒发不出去。站内备份提醒不受影响，" +
                    "点通知权限去系统设置开启后恢复。",
            )
        }
        SettingsFootnote("权限被关时这里明示，可去系统设置开启。")
    }
    if (pickingTime) {
        ReminderTimeDialog(
            hour = state.reminderHour,
            minute = state.reminderMinute,
            onCancel = { pickingTime = false },
            onConfirm = { hour, minute ->
                pickingTime = false
                apply(controller.setReminderTime(hour, minute))
            },
        )
    }
}

/** 时间选择：步进调整，取消不改值，确定才保存。热区 44。 */
@Composable
private fun ReminderTimeDialog(
    hour: Int,
    minute: Int,
    onCancel: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    var pickedHour by remember { mutableIntStateOf(hour) }
    var pickedMinute by remember { mutableIntStateOf(minute) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("提醒时间") },
        text = {
            Column {
                TimeStepper("小时", pickedHour) { pickedHour = (pickedHour + it + 24) % 24 }
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                TimeStepper("分钟", pickedMinute) { pickedMinute = (pickedMinute + it + 60) % 60 }
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    "每天 %02d:%02d 提醒一次".format(pickedHour, pickedMinute),
                    style = WenwenTokens.Typography.caption,
                    color = LocalWenwenColors.current.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickedHour, pickedMinute) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("取消") }
        },
    )
}

@Composable
private fun TimeStepper(label: String, value: Int, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = WenwenTokens.Typography.body)
        Spacer(Modifier.weight(1f))
        StepButton("${label}减少", "−") { onStep(-1) }
        Text(
            "%02d".format(value),
            style = WenwenTokens.Typography.bodyStrong,
            modifier = Modifier.width(WenwenTokens.Settings.timeValueWidth).semantics {
                contentDescription = "$label $value"
            },
        )
        StepButton("${label}增加", "+") { onStep(1) }
    }
}

@Composable
private fun StepButton(description: String, glyph: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.size(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
    }
}

@Composable
fun UpdateSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    /** 接线方执行真实检查并回填状态；本屏只负责发起与呈现。 */
    onCheckUpdate: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    /** 取消下载的执行入口；取消后迟到的进度回填会被控制器拒绝。 */
    onCancelDownload: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    /** 更新日志入口进二级页（Issue #400 方案 A），本页不再展开全文。 */
    onOpenChangelog: () -> Unit = {},
) {
    // 取消下载后，旧任务迟到的 Downloading 回填不得覆盖取消结果；
    // 再次发起下载时清除守卫。
    var cancelledVersion by remember { mutableStateOf<String?>(null) }
    val effectiveInitial = when (val external = initialState.updatePhase) {
        is UpdatePhase.Downloading ->
            if (external.newVersion == cancelledVersion) {
                initialState.copy(
                    updatePhase = UpdatePhase.Available(external.newVersion, "刚刚"),
                )
            } else {
                initialState
            }
        else -> initialState
    }
    val binding = rememberSettingsDetailBinding(effectiveInitial, onStateChange)
    val controller = binding.controller
    val state = binding.state
    fun apply(next: SettingsDetailState) = binding.apply(next)
    fun startCheck() {
        val next = controller.startCheck()
        if (next != state) {
            apply(next)
            onCheckUpdate()
        }
    }
    val phase = state.updatePhase
    val versionText = state.versionName.ifBlank { "暂无版本信息" }
    SettingsDetailScaffold(
        title = "应用更新",
        subtitle = "当前 $versionText",
        onBack = onBack,
        primaryButtonText = when (phase) {
            is UpdatePhase.Checking -> "检查中…"
            is UpdatePhase.Available -> "下载新版"
            is UpdatePhase.Downloading -> "取消下载"
            is UpdatePhase.VerifyFailed -> "重新下载"
            is UpdatePhase.InstallPendingAuth, is UpdatePhase.InstallCancelled -> "安装新版"
            else -> "检查更新"
        },
        primaryButtonEnabled = phase !is UpdatePhase.Checking &&
            phase !is UpdatePhase.Verifying &&
            phase !is UpdatePhase.InstallSystemConfirm,
        onPrimaryButton = {
            when (phase) {
                is UpdatePhase.Available, is UpdatePhase.VerifyFailed -> {
                    cancelledVersion = null
                    apply(controller.startDownload())
                    onDownloadUpdate()
                }
                is UpdatePhase.Downloading -> {
                    cancelledVersion = phase.newVersion
                    apply(controller.cancelDownload())
                    onCancelDownload()
                }
                is UpdatePhase.InstallPendingAuth -> {
                    // 只发起授权/安装请求；授权结果与系统确认经状态回填，
                    // 不在获得权限前先写成系统确认中。
                    onInstallUpdate()
                }
                is UpdatePhase.InstallCancelled -> {
                    apply(controller.retryInstall())
                    onInstallUpdate()
                }
                else -> startCheck()
            }
        },
    ) {
        // 版本在副标题，检查状态一行说清，不再单独成行（Issue #675）。
        SettingsStatusText(
            when (phase) {
                is UpdatePhase.UpToDate -> "已是最新 · 上次检查 ${phase.lastCheckedLabel}"
                is UpdatePhase.Available -> "有新版 ${phase.newVersion} · 上次检查 ${phase.lastCheckedLabel}"
                is UpdatePhase.NotChecked -> "尚未检查"
                is UpdatePhase.Checking -> "正在检查…"
                is UpdatePhase.Downloading -> "正在下载 ${phase.newVersion}…"
                is UpdatePhase.Verifying -> "正在校验…"
                else -> "点下方按钮检查更新"
            },
        )
        // 备用源切换提示走顶部浮层，不占行（Issue #675 删更新源行后保留）。
        ForwardTopNoticeAuto(state.updateSourceNotice)
        SettingsRowGap()
        // Issue #230 用户真机反馈：检查更新只保留底部主按钮，不再重复选项行。
        // Issue #400 方案 A：日志全文进二级页独立滚动，本页只留入口，
        // 悬浮主按钮不再压住日志文字；chevron 语义与进下一页一致。
        SettingsCardRow(
            title = "更新日志",
            description = state.changelogCachedLabel?.let { "查看本版变化 · 缓存于 $it" }
                ?: "暂无缓存日志",
            showChevron = true,
            onClick = onOpenChangelog,
        )
        if (phase is UpdatePhase.Downloading) {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Settings.progressHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(LocalWenwenColors.current.settingsSegmentTrack)
                    .semantics {
                        contentDescription = "下载进度 ${(phase.progress * 100).toInt()}%"
                    },
            ) {
                Box(
                    Modifier.fillMaxWidth(phase.progress.coerceIn(0f, 1f)).height(WenwenTokens.Settings.progressHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(LocalWenwenColors.current.accent),
                )
            }
        }
        when (phase) {
            is UpdatePhase.VerifyFailed -> SettingsStatusText(phase.message)
            is UpdatePhase.Failed -> SettingsStatusText(phase.message)
            else -> Unit
        }
        SettingsFootnote("下载校验失败保留旧版，可重试；安装需系统确认。")
    }
}

/**
 * 更新日志二级页（Issue #400 方案 A）：独立页面独立滚动，
 * 无底栏、无悬浮主按钮，长文任意滚动位置都不被遮挡，
 * 最后一行滚到末尾完整可见并留安全区底部留白。
 * 只读宿主状态：全文优先，无全文回退摘要，再无显示空占位，
 * 文案沿用页内展开时期口径，不造假、不发起检查、不写缓存。
 * 返回回应用更新页，更新页状态由宿主持有原样保留。
 */
@Composable
fun UpdateChangelogScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
) {
    val state = initialState
    val full = state.changelogFull?.trim()?.ifBlank { null }
    val body = full ?: state.changelogSummary?.trim()?.ifBlank { null }
        ?: "还没有缓存的更新日志，检查更新后这里显示本版变化。"
    SettingsDetailScaffold(
        title = "更新日志",
        subtitle = when {
            state.changelogVersion != null -> "v${state.changelogVersion} 更新日志"
            state.changelogCachedLabel != null -> "缓存于 ${state.changelogCachedLabel}"
            else -> "暂无缓存日志"
        },
        onBack = onBack,
    ) {
        // 正文是静态长文，不用状态提示的 liveRegion 语义，
        // 避免 TalkBack 把整篇日志当状态变化播报；按段落分节点可读。
        body.split(Regex("\\n\\s*\\n")).forEachIndexed { index, paragraph ->
            if (index > 0) Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            Text(
                paragraph.trim(),
                style = WenwenTokens.Typography.bodyCompact,
                color = LocalWenwenColors.current.textPrimary,
            )
        }
    }
}

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    val versionText = state.versionName.ifBlank { "暂无版本信息" }
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }
    SettingsDetailScaffold(
        title = "关于",
        subtitle = "文文衣橱",
        onBack = onBack,
    ) {
        SettingsCardRow(
            title = "版本",
            description = versionText,
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "开源许可",
            description = "查看第三方许可",
            showChevron = true,
            onClick = { toggle("licenses") },
        )
        if (expanded == "licenses") {
            SettingsStatusText(
                "文文衣橱本身按 GNU 通用公共许可证第 3 版（GPL-3.0）开源，" +
                    "源代码与许可全文见仓库 LICENSE。扇形菜单弹簧与窗口求解移植自 " +
                    "fluxdo（GPL-3.0），来源登记见仓库 THIRD-PARTY-NOTICES。" +
                    "第三方组件 AndroidX Compose " +
                    "2026.12.00、Material 3、Room 2.8.5、Core 1.13.1、" +
                    "Activity 1.9.2、Kotlin 标准库与协程 1.8.1，均按 " +
                    "Apache License 2.0 使用：保留版权与许可声明、注明修改、" +
                    "不提供担保。许可全文：apache.org/licenses/LICENSE-2.0",
            )
            Row {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                SettingsSmallButton("查看许可全文", onClick = {
                    uriHandler.openUri("https://www.apache.org/licenses/LICENSE-2.0")
                })
            }
        }
        SettingsFootnote("朋友本人使用，数据默认只存本机。")
    }
}
