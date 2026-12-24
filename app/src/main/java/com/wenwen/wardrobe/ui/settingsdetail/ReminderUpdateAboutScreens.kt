package com.wenwen.wardrobe.ui.settingsdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.notice.ForwardTopNoticeAuto
import com.wenwen.wardrobe.update.UpdateSourceConfig
import com.wenwen.wardrobe.update.UpdateSourceKind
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
            style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
    /** 渠道切换由接线方持久化并回填 channelLabel；忙碌时接线方拒绝切换。 */
    onChannelChange: () -> Unit = {},
    /** 更新源保存由接线方持久化；忙碌时接线方拒绝并回填提示。 */
    onUpdateSourceChange: (UpdateSourceConfig) -> Unit = {},
    /** 更新日志入口进二级页（Issue #400 方案 A），本页不再展开全文。 */
    onOpenChangelog: () -> Unit = {},
) {
    var pickingSource by remember { mutableStateOf(false) }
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
        SettingsCardRow(
            title = "当前版本",
            description = when (phase) {
                is UpdatePhase.UpToDate -> "$versionText · 已是最新 · 上次检查 ${phase.lastCheckedLabel}"
                is UpdatePhase.Available -> "$versionText · 有新版 ${phase.newVersion} · 上次检查 ${phase.lastCheckedLabel}"
                is UpdatePhase.NotChecked -> "$versionText · 尚未检查"
                else -> versionText
            },
            showChevron = true,
            onClick = { startCheck() },
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "更新渠道",
            description = state.channelLabel.ifBlank { "暂无渠道信息" },
            showChevron = true,
            onClick = onChannelChange,
        )
        SettingsRowGap()
        SettingsCardRow(
            title = "更新源",
            description = updateSourceLabel(state.updateSourceConfig),
            showChevron = true,
            onClick = { pickingSource = true },
        )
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
                        .background(LocalWenwenColors.current.accentPink),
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
    if (pickingSource) {
        UpdateSourceDialog(
            current = state.updateSourceConfig,
            onCancel = { pickingSource = false },
            onConfirm = { config ->
                pickingSource = false
                onUpdateSourceChange(config)
            },
        )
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

/** 更新源行说明：自定义只显示域名，不展示完整前缀路径。 */
internal fun updateSourceLabel(config: UpdateSourceConfig): String = when (config.kind) {
    UpdateSourceKind.Primary -> "主源 · 点按切换"
    UpdateSourceKind.Github -> "GitHub · 点按切换"
    UpdateSourceKind.Custom -> {
        val host = config.customPrefix
            ?.substringAfter("://")?.substringBefore('/') ?: ""
        "自定义 $host · 点按切换"
    }
}

/**
 * 更新源三选弹窗（Issue #184）：单选行 48dp，自定义前缀保存前校验，
 * 无效显示原因且保存不可用，旧配置不提前写入。
 */
@Composable
private fun UpdateSourceDialog(
    current: UpdateSourceConfig,
    onCancel: () -> Unit,
    onConfirm: (UpdateSourceConfig) -> Unit,
) {
    var picked by remember { mutableStateOf(current.kind) }
    var prefix by remember { mutableStateOf(current.customPrefix.orEmpty()) }
    val candidate = UpdateSourceConfig(picked, prefix.ifBlank { null })
    val error = if (picked == UpdateSourceKind.Custom) {
        runCatching { candidate.normalized() }.exceptionOrNull()?.message
    } else {
        null
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("更新源") },
        text = {
            Column {
                listOf(
                    UpdateSourceKind.Primary to "主源（不开代理优先）",
                    UpdateSourceKind.Github to "GitHub 直连",
                    UpdateSourceKind.Custom to "自定义反代前缀",
                ).forEach { (kind, label) ->
                    Row(
                        Modifier.fillMaxWidth().height(WenwenTokens.Size.touchLarge)
                            .selectable(
                                selected = picked == kind,
                                role = Role.RadioButton,
                            ) { picked = kind }
                            .semantics {
                                contentDescription = "更新源选项 $label"
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (picked == kind) "●" else "○",
                            style = WenwenTokens.Typography.body,
                            color = LocalWenwenColors.current.accentCamel,
                        )
                        Spacer(Modifier.width(WenwenTokens.Spacing.looseGap))
                        Text(label, style = WenwenTokens.Typography.body)
                    }
                }
                if (picked == UpdateSourceKind.Custom) {
                    val colors = LocalWenwenColors.current
                    Box(
                        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
                            .background(colors.surface).padding(WenwenTokens.Spacing.contentGap),
                    ) {
                        if (prefix.isEmpty()) {
                            Text(
                                "https://example.com/prefix",
                                style = WenwenTokens.Typography.caption,
                                color = colors.textSecondary,
                            )
                        }
                        BasicTextField(
                            value = prefix,
                            onValueChange = { prefix = it },
                            singleLine = true,
                            textStyle = WenwenTokens.Typography.caption.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.accentCamel),
                            modifier = Modifier.fillMaxWidth()
                                .semantics { contentDescription = "自定义更新源前缀" },
                        )
                    }
                    error?.let {
                        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
                        Text(
                            it,
                            style = WenwenTokens.Typography.caption,
                            color = colors.accentPink,
                        )
                    }
                }
                Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                Text(
                    "更新清单和安装包本身公开；主源站长可见访问 IP 与升级时间，" +
                        "域名可公开解析。安装仍校验签名、哈希、包名与证书，" +
                        "校验失败不会安装；主源不可用时自动切 GitHub。",
                    style = WenwenTokens.Typography.caption,
                    color = LocalWenwenColors.current.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = error == null,
                onClick = { onConfirm(candidate.normalized()) },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("取消") }
        },
    )
}

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    initialState: SettingsDetailState = SettingsDetailState(),
    onStateChange: (SettingsDetailState) -> Unit = {},
    /** 结果写入状态呈现；异步完成经 initialState.feedbackResult 回填。 */
    onSubmitFeedback: (String) -> SettingsOperationResult =
        { SettingsOperationResult.NOT_WIRED },
) {
    val binding = rememberSettingsDetailBinding(initialState, onStateChange)
    val state = binding.state
    var expanded by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf("") }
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
            showChevron = true,
            onClick = { toggle("version") },
        )
        if (expanded == "version") {
            SettingsStatusText(
                "完整版本号 $versionText，渠道 ${state.channelLabel.ifBlank { "暂无" }}。" +
                    "无账号、无登录，数据默认只存本机。",
            )
        }
        SettingsRowGap()
        SettingsCardRow(
            title = "设计与规范",
            description = "十五页加二级流程设计包",
            showChevron = true,
            onClick = { toggle("design") },
        )
        if (expanded == "design") {
            SettingsStatusText("十五页加 16–29 二级流程，361x800 亮暗设计包为视觉真源。")
        }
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
        SettingsRowGap()
        SettingsCardRow(
            title = "反馈",
            description = "告诉我们哪里不好用，记录在本机",
            showChevron = true,
            onClick = { toggle("feedback") },
        )
        if (expanded == "feedback") {
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            val colors = LocalWenwenColors.current
            Box(
                Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.surface)
                    .padding(WenwenTokens.Spacing.contentGap),
            ) {
                if (feedback.isEmpty()) {
                    Text(
                        "写下哪里不好用…",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                }
                BasicTextField(
                    value = feedback,
                    onValueChange = {
                        feedback = it
                        // 编辑新内容后旧结果不再代表当前反馈。
                        if (state.feedbackResult != SettingsOperationResult.IDLE) {
                            binding.apply(
                                state.copy(
                                    feedbackResult = SettingsOperationResult.IDLE,
                                ),
                            )
                        }
                    },
                    textStyle = WenwenTokens.Typography.caption.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentCamel),
                    modifier = Modifier.fillMaxWidth().height(WenwenTokens.Settings.feedbackInputHeight)
                        .semantics { contentDescription = "反馈内容" },
                )
            }
            Row {
                SettingsSmallButton(
                    text = "发送反馈",
                    enabled = feedback.isNotBlank(),
                    filled = true,
                    onClick = {
                        binding.apply(
                            state.copy(feedbackResult = onSubmitFeedback(feedback)),
                        )
                    },
                )
            }
            when (state.feedbackResult) {
                SettingsOperationResult.COMPLETED ->
                    ForwardTopNoticeAuto("反馈已记录在本机，谢谢。")
                SettingsOperationResult.IN_PROGRESS ->
                    SettingsStatusText("反馈发送中…")
                SettingsOperationResult.FAILED ->
                    ForwardTopNoticeAuto("反馈没记录上，可重试。")
                SettingsOperationResult.NOT_WIRED ->
                    SettingsStatusText("反馈入口未接线，尚未发送。")
                SettingsOperationResult.IDLE -> Unit
            }
        }
        SettingsFootnote("朋友本人使用，数据默认只存本机。")
    }
}
