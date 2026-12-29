package com.wenwen.wardrobe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.navigation.WenwenRoute

/**
 * 仅供设计截图使用，不作为备份日期、存储统计的数据源。
 * 备份未接线时显示暂无。
 */
data class SettingsScreenshotFixture(
    val backupSummary: String,
) {
    companion object {
        val Design09 = SettingsScreenshotFixture(
            backupSummary = "上次备份 12月15日",
        )
    }
}

/** 09 设置页。一级共享 Header 左对齐标题加副标题（Issue #401 方案 C）、白卡细描边；每项设置只有一个入口，开关本体在二级页（Issue #239 重复入口清理）。设置是底栏第 4 个 Tab（Issue #291），根页无返回箭头，系统返回回今日由宿主管；旧 showBack 非根复用形态已删，不留第三种顶栏。 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    screenshotFixture: SettingsScreenshotFixture? = null,
    onNavigate: (WenwenRoute) -> Unit = {},
    /** 每日提醒摘要：开启时是时间，关闭时宿主传"已关闭"。开关本体只在 23 页。 */
    reminderTimeLabel: String = "早上 7:30",
    /** 宿主真数据摘要（26 备份页同一数据源）；为空显示暂无，不冒充已统计。 */
    backupSummary: String? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Settings.pageMargin)
            .padding(bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding),
    ) {
        // 一级共享 Header：边距 16，内容卡片边距保留 12 登记差异，
        // 故 Header 在 12 内容边距内再补 4。无动作槽不占位。
        WenwenPrimaryHeader(
            title = "设置",
            subtitle = "日常 · 偏好 · 数据",
            modifier = Modifier.padding(
                horizontal = WenwenTokens.Header.sideMargin - WenwenTokens.Settings.pageMargin,
            ),
        )
        Spacer(Modifier.height(WenwenTokens.Settings.headerContentGap))

        // 四组一屏（Issue #675）：日常 / 我的偏好 / 数据与隐私 / 应用。
        // 每项只有一个入口，开关本体在二级页。
        Group("日常") {
            ValueRow(
                "每日搭配提醒",
                reminderTimeLabel,
                chevron = true,
                onClick = { onNavigate(WenwenRoute.ReminderSettings) },
            )
            Divider()
            ValueRow(
                "通知",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.NotificationSettings) },
            )
        }
        Spacer(Modifier.height(WenwenTokens.Settings.groupGap))

        Group("我的偏好") {
            ValueRow(
                "主题外观",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.ThemeSettings) },
            )
            Divider()
            ValueRow(
                "风格偏好",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.Style) },
            )
            Divider()
            ValueRow(
                "试穿设置",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.TryOnSettings) },
            )
        }
        Spacer(Modifier.height(WenwenTokens.Settings.groupGap))

        Group("数据与隐私") {
            ValueRow(
                "备份与恢复",
                screenshotFixture?.backupSummary ?: backupSummary ?: "暂无备份",
                chevron = true,
                demoValue = screenshotFixture != null,
                onClick = { onNavigate(WenwenRoute.BackupSettings) },
            )
            Divider()
            ValueRow(
                "隐私与数据",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.PrivacySettings) },
            )
        }
        Spacer(Modifier.height(WenwenTokens.Settings.groupGap))

        Group("应用") {
            ValueRow(
                "检查更新",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.UpdateSettings) },
            )
            Divider()
            ValueRow(
                "关于文文衣橱",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.AboutSettings) },
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val colors = LocalWenwenColors.current
    Column {
        Text(
            title,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = WenwenTokens.Settings.pageMargin).height(WenwenTokens.Settings.groupTitleHeight),
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Column(
            Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
                .background(colors.settingsCardSurface)
                .border(1.dp, colors.outlineSubtle, WenwenTokens.Radius.cardSmall)
                .padding(horizontal = WenwenTokens.Spacing.contentGap),
        ) { content() }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = LocalWenwenColors.current.outlineSubtle)
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
    chevron: Boolean = false,
    demoValue: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    val clickModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget).then(clickModifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = WenwenTokens.Typography.body, color = colors.textPrimary)
        Spacer(Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(
                value,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = if (demoValue) {
                    Modifier.semantics { contentDescription = "$value，设计截图演示值" }
                } else {
                    Modifier
                },
            )
        }
        if (chevron) {
            Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(WenwenTokens.Size.iconMedium),
            )
        }
    }
}
