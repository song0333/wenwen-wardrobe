package com.wenwen.wardrobe.ui.museimport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 待确认总览组件（Issue #221 建、#234 接线生产）。
 * 筛选栏、请核对徽标、完成汇总三件已接入待确认页；
 * 批量复杂版组件已删（后批再建），不留死代码。
 */

@Composable
fun MuseImportFilterBar(
    counts: MuseImportCounts,
    selected: MuseImportFilter,
    onSelect: (MuseImportFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
        MuseImportFilter.entries.forEach { filter ->
            val count = when (filter) {
                MuseImportFilter.ALL -> counts.all
                MuseImportFilter.LOW_CONFIDENCE -> counts.lowConfidence
                MuseImportFilter.MISSING_REQUIRED -> counts.missingRequired
                MuseImportFilter.CONFLICT -> counts.conflict
            }
            val isSelected = filter == selected
            Box(
                Modifier
                    .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(if (isSelected) colors.chipSelected else colors.surface)
                    .clickable(role = Role.Tab) { onSelect(filter) }
                    .semantics {
                        this.selected = isSelected
                        contentDescription = "${filter.label}，共 $count 件"
                    }
                    .padding(horizontal = WenwenTokens.Spacing.cardGap),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${filter.label} $count",
                    style = WenwenTokens.Typography.caption,
                    color = if (isSelected) colors.onChipSelected else colors.textPrimary,
                )
            }
        }
    }
}

/** 请核对徽标：颜色加文字，不显示置信百分比，无障碍读出件数。 */
@Composable
fun MuseAttentionBadge(
    lowConfidenceCount: Int,
    missingRequiredCount: Int,
    hasConflict: Boolean,
    modifier: Modifier = Modifier,
) {
    if (lowConfidenceCount <= 0 && missingRequiredCount <= 0 && !hasConflict) return
    val colors = LocalWenwenColors.current
    val parts = buildList {
        if (missingRequiredCount > 0) add("缺 $missingRequiredCount 项必填")
        if (lowConfidenceCount > 0) add("$lowConfidenceCount 项请核对")
        if (hasConflict) add("可能重复，请核对")
    }
    Box(
        modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.accentPink.copy(alpha = WenwenTokens.Alpha.museAttentionBadgeAlpha))
            .semantics { contentDescription = parts.joinToString("，") }
            .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
    ) {
        Text(parts.joinToString(" · "), style = WenwenTokens.Typography.label, color = colors.textPrimary)
    }
}

/** 完成汇总：标题、明细、主按钮去衣橱、次按钮回今日（回调为空不显示，不假装到达）。 */
@Composable
fun MuseImportSummaryView(
    title: String,
    detail: String,
    primaryLabel: String?,
    onPrimary: (() -> Unit)?,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = WenwenTokens.Spacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        Text(detail, style = WenwenTokens.Typography.body, color = colors.textSecondary)
        Spacer(Modifier.height(WenwenTokens.Spacing.pageMargin))
        if (primaryLabel != null && onPrimary != null) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                    .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                    .clickable(role = Role.Button) { onPrimary() }
                    .semantics { contentDescription = primaryLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    primaryLabel,
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                )
            }
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            Box(
                Modifier.fillMaxWidth()
                    .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable(role = Role.Button) { onSecondary() }
                    .semantics { contentDescription = secondaryLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(secondaryLabel, style = WenwenTokens.Typography.body, color = colors.accentCamel)
            }
        }
    }
}
