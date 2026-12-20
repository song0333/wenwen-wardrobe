package com.wenwen.wardrobe.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.update.UpdateInstaller

/**
 * 仅供设计截图使用，不作为生产版本、备份日期、存储统计的数据源。
 * 正式页面显示真实 versionName，备份和存储未接线时显示暂无。
 */
data class SettingsScreenshotFixture(
    val versionName: String,
    val backupSummary: String,
    val storageSummary: String,
) {
    companion object {
        val Design09 = SettingsScreenshotFixture(
            versionName = "0.1.0",
            backupSummary = "上次备份 12月15日",
            storageSummary = "186 MB",
        )
    }
}

/** 09 设置页。严格按设计包：居中衬线标题、细 chevron、白卡细描边、蜜桃小开关、分段米底。 */
@Composable
fun SettingsScreen(
    appearance: AppearanceMode = AppearanceMode.System,
    onAppearanceChange: (AppearanceMode) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    screenshotFixture: SettingsScreenshotFixture? = null,
    onNavigate: (WenwenRoute) -> Unit = {},
    /** 宿主共享状态（与 23/27/28 同一真源）；为空时读本机偏好，截图与独立预览用。 */
    sharedReminder: Boolean? = null,
    onReminderChange: ((Boolean) -> Unit)? = null,
    sharedReduceMotion: Boolean? = null,
    onReduceMotionChange: ((Boolean) -> Unit)? = null,
    reminderTimeLabel: String = "早上 7:30",
    /** 宿主真数据摘要（26 备份页同一数据源）；为空显示暂无，不冒充已统计。 */
    backupSummary: String? = null,
    storageSummary: String? = null,
) {
    val context = LocalContext.current
    val colors = LocalWenwenColors.current
    val prefs = remember { context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE) }
    var localReduceMotion by remember { mutableStateOf(prefs.getBoolean("reduce-motion", false)) }
    var localReminder by remember { mutableStateOf(prefs.getBoolean("reminder", true)) }
    val reduceMotion = sharedReduceMotion ?: localReduceMotion
    val reminder = sharedReminder ?: localReminder
    val version = screenshotFixture?.versionName
        ?: remember { UpdateInstaller.currentVersion(context).first }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = navigationBarBottom + WenwenTokens.Spacing.sectionGap),
    ) {
        // 居中衬线标题，左细 chevron，标题相对整页居中不受箭头影响
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                "设置",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                modifier = Modifier.align(Alignment.Center).semantics { heading() },
            )
        }
        Spacer(Modifier.height(27.dp))

        Group("外观") {
            Row(
                Modifier.fillMaxWidth().height(47.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("外观模式", style = WenwenTokens.Typography.body, color = colors.textPrimary)
                Spacer(Modifier.weight(1f))
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.width(190.dp).height(28.dp).align(Alignment.Center)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.settingsSegmentTrack),
                    )
                    Row(
                        Modifier.width(190.dp).height(44.dp).padding(horizontal = 2.dp).selectableGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    AppearanceMode.entries.forEach { item ->
                        val selected = appearance == item
                        Box(
                            Modifier.height(44.dp)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onAppearanceChange(item) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.clip(WenwenTokens.Radius.capsule)
                                    .background(
                                        if (selected) colors.chipSelected
                                        else colors.settingsSegmentTrack,
                                    )
                                    .padding(horizontal = 12.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    item.label,
                                    style = WenwenTokens.Typography.caption,
                                    color = if (selected) colors.onChipSelected
                                    else colors.textSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    }
                }
            }
            Divider()
            SwitchRow("减少动效", reduceMotion) {
                if (onReduceMotionChange != null) {
                    onReduceMotionChange(it)
                } else {
                    localReduceMotion = it
                    prefs.edit().putBoolean("reduce-motion", it).apply()
                }
            }
        }
        Spacer(Modifier.height(22.dp))

        // 我的风格从衣橱网格移入设置（Issue #236），衣橱只管单品本身。
        Group("我的风格") {
            ValueRow(
                "风格偏好",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.Style) },
            )
        }
        Spacer(Modifier.height(22.dp))

        Group("提醒") {
            SwitchRow("每日搭配提醒", reminder) {
                if (onReminderChange != null) {
                    onReminderChange(it)
                } else {
                    localReminder = it
                    prefs.edit().putBoolean("reminder", it).apply()
                }
            }
            Divider()
            ValueRow(
                "提醒时间",
                reminderTimeLabel,
                chevron = true,
                onClick = { onNavigate(WenwenRoute.ReminderSettings) },
            )
        }
        Spacer(Modifier.height(22.dp))

        Group("数据") {
            ValueRow(
                "备份衣橱",
                screenshotFixture?.backupSummary ?: backupSummary ?: "暂无备份",
                chevron = true,
                demoValue = screenshotFixture != null,
                onClick = { onNavigate(WenwenRoute.BackupSettings) },
            )
            Divider()
            ValueRow(
                "从备份恢复",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.BackupSettings) },
            )
            Divider()
            ValueRow(
                "存储占用",
                screenshotFixture?.storageSummary ?: storageSummary ?: "暂无统计",
                demoValue = screenshotFixture != null,
                onClick = { onNavigate(WenwenRoute.BackupSettings) },
            )
            Divider()
            ValueRow(
                "回收站",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.BackupSettings) },
            )
        }
        Spacer(Modifier.height(22.dp))

        Group("应用更新") {
            ValueRow("当前版本", version, demoValue = screenshotFixture != null)
            Divider()
            // 24 是唯一检查更新入口：09 只进二级页，不再内嵌第二套更新状态。
            ValueRow(
                "检查更新",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.UpdateSettings) },
            )
        }
        Spacer(Modifier.height(22.dp))

        Group("关于") {
            ValueRow(
                "关于文文衣橱",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.AboutSettings) },
            )
        }
        Spacer(Modifier.height(22.dp))

        // 27/28/29 在 09 设计图没有对应行，滚动底部补入口，首屏不变。
        Group("更多设置") {
            ValueRow(
                "主题外观",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.ThemeSettings) },
            )
            Divider()
            ValueRow(
                "通知",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.NotificationSettings) },
            )
            Divider()
            ValueRow(
                "隐私与数据",
                "",
                chevron = true,
                onClick = { onNavigate(WenwenRoute.PrivacySettings) },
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
            modifier = Modifier.padding(start = 12.dp).height(17.dp),
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Column(
            Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
                .background(colors.settingsCardSurface)
                .border(1.dp, colors.bottomBarBorder, WenwenTokens.Radius.cardSmall)
                .padding(horizontal = 16.dp),
        ) { content() }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = LocalWenwenColors.current.bottomBarBorder)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = WenwenTokens.Typography.body, color = colors.textPrimary)
        Spacer(Modifier.weight(1f))
        // 蜜桃小开关：轨道 44x26，拇指 22，整行是触摸目标
        Box(
            Modifier.size(width = 44.dp, height = 26.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(if (checked) colors.accentPink else colors.settingsSegmentTrack)
                .padding(2.dp),
        ) {
            Box(
                Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .size(22.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.settingsSwitchThumb),
            )
        }
    }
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
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
