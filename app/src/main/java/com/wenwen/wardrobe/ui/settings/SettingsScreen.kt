package com.wenwen.wardrobe.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.WenwenTitleBar
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.update.UpdateCard
import com.wenwen.wardrobe.update.UpdateInstaller

/** 09 设置页。只做界面和本机偏好，更新复用现有 UpdateCard。 */
@Composable
fun SettingsScreen(
    appearance: AppearanceMode = AppearanceMode.System,
    onAppearanceChange: (AppearanceMode) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showUpdateCard: Boolean = true,
) {
    val context = LocalContext.current
    val colors = LocalWenwenColors.current
    val prefs = remember { context.getSharedPreferences("settings-ui", Context.MODE_PRIVATE) }
    var reduceMotion by remember { mutableStateOf(prefs.getBoolean("reduce-motion", false)) }
    var reminder by remember { mutableStateOf(prefs.getBoolean("reminder", true)) }
    val version = remember { UpdateInstaller.currentVersion(context).first }

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = WenwenTokens.Spacing.pageMargin, bottom = navigationBarBottom + WenwenTokens.Spacing.sectionGap),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        WenwenTitleBar(title = "设置", onBack = onBack)

        Group("外观") {
            Row(
                Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("外观模式", style = WenwenTokens.Typography.body, color = colors.textPrimary)
                Row(
                    Modifier.clip(WenwenTokens.Radius.capsule).background(colors.iconBackground).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    AppearanceMode.entries.forEach { item ->
                        val selected = appearance == item
                        Box(
                            Modifier.clip(WenwenTokens.Radius.capsule)
                                .background(if (selected) colors.primaryButton else colors.iconBackground)
                                .clickable { onAppearanceChange(item) }.padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                item.label,
                                style = WenwenTokens.Typography.caption.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = if (selected) colors.onPrimaryButton else colors.textSecondary,
                            )
                        }
                    }
                }
            }
            Divider()
            SwitchRow("减少动效", reduceMotion) {
                reduceMotion = it
                prefs.edit().putBoolean("reduce-motion", it).apply()
            }
        }

        Group("提醒") {
            SwitchRow("每日搭配提醒", reminder) {
                reminder = it
                prefs.edit().putBoolean("reminder", it).apply()
            }
            Divider()
            ValueRow("提醒时间", "早上 7:30", chevron = true)
        }

        Group("数据") {
            ValueRow("备份衣橱", "暂无备份", chevron = true)
            Divider()
            ValueRow("从备份恢复", "", chevron = true)
            Divider()
            ValueRow("回收站", "保留 30 天", chevron = true)
            Divider()
            ValueRow("存储占用", "暂无统计")
        }

        Group("关于") {
            ValueRow("版本", version)
            Divider()
            ValueRow("关于文文衣橱", "", chevron = true)
        }
        if (showUpdateCard) UpdateCard()
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        Column(
            Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardLarge)
                .padding(horizontal = WenwenTokens.Spacing.pageMargin),
        ) { content() }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = LocalWenwenColors.current.iconBackground)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = WenwenTokens.Typography.body, color = colors.textPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.accentPink,
                checkedThumbColor = colors.surface,
                uncheckedTrackColor = colors.iconBackground,
                uncheckedThumbColor = colors.surface,
                uncheckedBorderColor = colors.iconBackground,
            ),
        )
    }
}

@Composable
private fun ValueRow(label: String, value: String, chevron: Boolean = false) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = WenwenTokens.Typography.body, color = colors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (value.isNotBlank()) {
                Text(value, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
            if (chevron) {
                Text("›", style = WenwenTokens.Typography.body, color = colors.textSecondary)
            }
        }
    }
}
