package com.wenwen.wardrobe.ui.museimport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlin.math.roundToInt

/**
 * Muse 结果包导入待确认组件（Issue #221，用户已确认设计修正版）。
 * 缺 import/warning/batch/select-all 图标 drawable 未入共享集，
 * 按 AGENTS 不顶替，用文字胶囊；图标入仓留 #222 接线。
 */

@Composable
fun MuseImportFilterBar(
    counts: MuseImportCounts,
    selected: MuseImportFilter,
    onSelect: (MuseImportFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    .padding(horizontal = 14.dp),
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

/** 低置信蜜桃高亮徽标：颜色加文字，无障碍读出件数。 */
@Composable
fun MuseAttentionBadge(item: MuseImportItem, modifier: Modifier = Modifier) {
    if (!item.needsAttention) return
    val colors = LocalWenwenColors.current
    val parts = buildList {
        if (item.lowConfidenceCount > 0) add("${item.lowConfidenceCount} 项请核对")
        if (item.missingRequiredCount > 0) add("缺 ${item.missingRequiredCount} 项必填")
        if (item.hasConflict) add("与现有衣服冲突")
    }
    Box(
        modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.accentPink.copy(alpha = 0.35f))
            .semantics { contentDescription = parts.joinToString("，") }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(parts.joinToString(" · "), style = WenwenTokens.Typography.label, color = colors.textPrimary)
    }
}

@Composable
fun MuseImportFieldRow(field: MuseImportField, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    val highlight = (field.band == MuseConfidenceBand.LOW || field.invalidSeason) && field.source != MuseFieldSource.USER
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(if (highlight) colors.accentPink.copy(alpha = 0.22f) else colors.surface)
            .semantics {
                contentDescription = buildString {
                    append("${field.label}，${field.value.ifBlank { "未填写" }}")
                    if (field.source == MuseFieldSource.USER) append("，你已修改")
                    else append("，置信度 ${(field.safeConfidence * 100).roundToInt()}%")
                    if (highlight) append("，请核对")
                    if (field.missingRequired) append("，必填未填")
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(field.label, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            field.value.ifBlank { "未填写" },
            style = WenwenTokens.Typography.body,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        when {
            field.source == MuseFieldSource.USER ->
                Text("已修改", style = WenwenTokens.Typography.label, color = colors.accentCamel)
            highlight ->
                Text("请核对", style = WenwenTokens.Typography.label, color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold)
            field.band == MuseConfidenceBand.CHECK ->
                Text("建议核对", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            else ->
                Text("${(field.safeConfidence * 100).roundToInt()}%",
                    style = WenwenTokens.Typography.label, color = colors.textSecondary)
        }
    }
}

/** 批量栏：已选件数、全选、批量处理、撤销。 */
@Composable
fun MuseBatchBar(
    selectedCount: Int,
    totalCount: Int,
    canUndo: Boolean,
    onSelectAll: () -> Unit,
    onBatchEdit: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("已选 $selectedCount / $totalCount 件",
            style = WenwenTokens.Typography.caption, color = colors.textPrimary,
            modifier = Modifier.weight(1f))
        TextButton(onClick = onSelectAll) { Text("全选", color = colors.accentCamel) }
        if (canUndo) TextButton(onClick = onUndo) { Text("撤销", color = colors.accentCamel) }
        TextButton(onClick = onBatchEdit, enabled = selectedCount > 0) {
            Text("批量处理", color = if (selectedCount > 0) colors.accentCamel else colors.textSecondary)
        }
    }
}

@Composable
fun MuseBatchPreviewDialog(
    preview: MuseBatchPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("批量处理预览") },
        text = {
            Text(
                "将修改 ${preview.itemCount} 件衣服的 ${preview.fieldCount} 个字段。" +
                    if (preview.skippedUserFieldCount > 0)
                        "你改过的 ${preview.skippedUserFieldCount} 个字段会跳过，不覆盖。"
                    else "",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("确认修改") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 冲突弹窗，默认跳过：安全默认不覆盖现有衣服。 */
@Composable
fun MuseConflictDialog(
    itemName: String,
    onChoice: (MuseConflictChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    var choice by remember { mutableStateOf(MuseConflictChoice.SKIP) }
    val colors = LocalWenwenColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("这件衣服已经有了") },
        text = {
            Column {
                Text("「$itemName」和衣橱里现有的一件很像，怎么处理？")
                Spacer(Modifier.height(12.dp))
                listOf(
                    MuseConflictChoice.SKIP to "跳过这件（推荐）",
                    MuseConflictChoice.KEEP_EXISTING to "保留现有的",
                    MuseConflictChoice.USE_IMPORT to "用导入的替换",
                ).forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                            .clickable(role = Role.RadioButton) { choice = value }
                            .semantics { selected = choice == value },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(20.dp).clip(CircleShape)
                                .border(2.dp, colors.accentCamel, CircleShape)
                                .background(
                                    if (choice == value) colors.accentCamel
                                    else colors.pageBackground,
                                    CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(label, style = WenwenTokens.Typography.body, color = colors.textPrimary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onChoice(choice) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun MuseInterruptDialog(onConfirmExit: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("先离开一下？") },
        text = { Text("已导入的衣服会留在待确认里，下次回来接着核对，不会丢。") },
        confirmButton = { TextButton(onClick = onConfirmExit) { Text("离开") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("继续核对") } },
    )
}

/** 包详情字段映射二级页内容：逐字段值、置信度、来源。 */
@Composable
fun MusePackageDetail(
    packageName: String,
    items: List<MuseImportItem>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin),
    ) {
        Text(packageName, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "共 ${items.size} 件，低置信字段已标请核对，你改过的不被覆盖。",
            style = WenwenTokens.Typography.caption, color = colors.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.name, style = WenwenTokens.Typography.body,
                    fontWeight = FontWeight.Medium, color = colors.textPrimary,
                    modifier = Modifier.weight(1f))
                MuseAttentionBadge(item)
            }
            Spacer(Modifier.height(8.dp))
            item.fields.forEach { field ->
                MuseImportFieldRow(field)
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun MuseImportSummaryView(
    summary: MuseImportSummary,
    onRetryFailed: (() -> Unit)? = null,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = WenwenTokens.Spacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(summary.title, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        Text(summary.detail, style = WenwenTokens.Typography.body, color = colors.textSecondary)
        Spacer(Modifier.height(20.dp))
        if (summary.kind == MuseImportSummaryKind.PARTIAL && onRetryFailed != null) {
            TextButton(onClick = onRetryFailed) { Text("只重试失败的", color = colors.accentCamel) }
        }
        Box(
            Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                .clickable(role = Role.Button) { onDone() },
            contentAlignment = Alignment.Center,
        ) {
            Text("知道了", style = WenwenTokens.Typography.body, color = colors.onPrimaryButton)
        }
    }
}
