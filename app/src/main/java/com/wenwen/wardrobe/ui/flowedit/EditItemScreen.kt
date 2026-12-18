package com.wenwen.wardrobe.ui.flowedit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.flowimport.FlowChip
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowStatusText
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 20 编辑与身体信息（Issue #87）。设计图 design-package/v20261218-flow/
 * 20-编辑与身体信息 亮暗 361x800。几何实测：照片 x20 y92 w100 h130，
 * 名称字段 y258 h52，状态胶囊 y342 h32，身体字段 y436，完成钮 y700 h52。
 * 编辑即时生效可撤销，无保存钮，底部完成返回；删除与清空先确认；
 * 身体信息只存本机，单位校验失败保留输入。导航宿主接线见 WenwenApp。
 */
@Composable
fun EditItemScreen(
    onBack: () -> Unit,
    initialState: EditUiState = EditUiState.Loading,
    onReplacePhoto: () -> String? = { null },
    onDone: () -> Unit = onBack,
    /** 每次即时改动（含撤销/删除/清空）后回调，父层据此落本机存储。 */
    onItemChanged: (EditableItem, BodyInfo, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
    /** 演示会话数据带演示徽标，真实单品不带。 */
    isDemo: Boolean = false,
    /** 宿主回写失败提示，覆盖页面状态文案，不假报已保存。 */
    externalMessage: String? = null,
) {
    Box(modifier) {
        when (val state = initialState) {
            EditUiState.Loading -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(message = "正在打开这件单品…", actionText = null, onAction = {})
            }
            EditUiState.Missing -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(
                    message = "这件单品已经不在衣橱里了，相关搭配会提示调整，不会被删。",
                    actionText = "返回",
                    onAction = onBack,
                )
            }
            is EditUiState.Error -> FlowEditScaffold(
                title = "编辑单品", subtitle = "改动即时生效，可撤销", onBack = onBack,
                bottom = {},
            ) {
                FlowMessageCard(message = state.message, actionText = "返回", onAction = onBack)
            }
            is EditUiState.Content -> EditItemContent(
                state = state,
                onBack = onBack,
                onReplacePhoto = onReplacePhoto,
                onDone = onDone,
                onItemChanged = onItemChanged,
                externalMessage = externalMessage,
            )
        }
        if (isDemo) {
            DemoBadge(
                Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 20.dp),
            )
        }
    }
}

@Composable
private fun EditItemContent(
    state: EditUiState.Content,
    onBack: () -> Unit,
    onReplacePhoto: () -> String?,
    onDone: () -> Unit,
    onItemChanged: (EditableItem, BodyInfo, Boolean) -> Unit,
    externalMessage: String? = null,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state.item.id) {
        EditItemController(state.item, state.bodyInfo)
    }
    var version by remember { mutableStateOf(0) }
    fun refresh() {
        version++
        onItemChanged(controller.item, controller.bodyInfo, controller.deleted)
    }
    @Suppress("UNUSED_EXPRESSION") version

    var nameDraft by remember(state.item.id) { mutableStateOf(state.item.name) }
    var bodyExpanded by remember { mutableStateOf(false) }
    var heightDraft by remember(state.item.id) {
        mutableStateOf(state.bodyInfo.heightCm?.toString() ?: "")
    }
    var weightDraft by remember(state.item.id) {
        mutableStateOf(state.bodyInfo.weightKg?.toString() ?: "")
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmClearBody by remember { mutableStateOf(false) }

    // 名称草稿离开页面前先提交：点完成/返回不保证输入框先失焦，
    // 未提交草稿不能丢（编辑即时生效）。
    fun submitNameDraft() {
        if (nameDraft != controller.item.name) {
            controller.rename(nameDraft)
            nameDraft = controller.item.name
            refresh()
        }
    }

    FlowEditScaffold(
        title = "编辑单品",
        subtitle = "改动即时生效，可撤销",
        onBack = { submitNameDraft(); onBack() },
        bottom = {
            // 完成钮 y700 h52 与设计图一致；状态与撤销在内容区末尾。
            FlowPrimaryButton(
                text = "完成",
                onClick = { submitNameDraft(); onDone() },
            )
            Spacer(Modifier.height(32.dp))
        },
    ) {
        if (controller.deleted) {
            FlowMessageCard(
                message = "「${controller.item.name}」已删除。已保存的搭配和周计划不会被删，" +
                    "打开时会提示换一件或保留。",
                actionText = "撤销删除",
                onAction = {
                    controller.undo()
                    refresh()
                },
            )
            return@FlowEditScaffold
        }

        // 照片 + 名称/分类/换图删除，照片 y92 h130 与设计图一致。
        Row(Modifier.fillMaxWidth().height(130.dp)) {
            FlowPhotoPlaceholder(
                label = controller.item.photoLabel.ifBlank { "换图" },
                modifier = Modifier.width(100.dp).height(130.dp)
                    .clickable(role = Role.Button) {
                        val picked = onReplacePhoto()
                        if (picked != null) {
                            controller.replacePhoto(picked)
                        } else {
                            controller.note("还没选新照片，原照片保留")
                        }
                        refresh()
                    },
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Spacer(Modifier.height(14.dp))
                Text(
                    controller.item.name,
                    style = WenwenTokens.Typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${controller.item.categoryLabel} · ${controller.item.seasonLabel} · " +
                        controller.item.status.flowLabel(),
                    style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(14.dp))
                Row {
                    FlowChip(
                        label = "换照片",
                        selected = false,
                        onClick = {
                            val picked = onReplacePhoto()
                            if (picked != null) {
                                controller.replacePhoto(picked)
                            } else {
                                controller.note("还没选新照片，原照片保留")
                            }
                            refresh()
                        },
                    )
                    Spacer(Modifier.width(10.dp))
                    FlowChip(
                        label = "删除",
                        selected = false,
                        onClick = { confirmDelete = true },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        FlowFieldLabel("名称")
        Spacer(Modifier.height(6.dp))
        // 名称字段行内编辑，失焦或键盘完成即时生效，空名保留原名。
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accentCamel),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    controller.rename(nameDraft)
                    nameDraft = controller.item.name
                    refresh()
                }),
                modifier = Modifier.fillMaxWidth()
                    .onFocusChanged { focus ->
                        if (!focus.isFocused && nameDraft != controller.item.name) {
                            controller.rename(nameDraft)
                            nameDraft = controller.item.name
                            refresh()
                        }
                    }
                    .semantics { contentDescription = "单品名称" },
            )
        }

        Spacer(Modifier.height(16.dp))
        FlowFieldLabel("状态")
        Row {
            ItemStatus.entries.forEachIndexed { index, status ->
                if (index > 0) Spacer(Modifier.width(10.dp))
                FlowChip(
                    label = status.flowLabel(),
                    selected = controller.item.status == status,
                    stateStyle = true,
                    onClick = {
                        controller.changeStatus(status)
                        refresh()
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "身体信息（尺码建议用，可不填）",
            style = WenwenTokens.Typography.body.copy(
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(4.dp))
        FlowFieldLabel("身高 / 体重")
        Spacer(Modifier.height(2.dp))
        if (!bodyExpanded) {
            FlowFieldRow(
                text = controller.bodyInfo.displayText(),
                contentDescription = "身高体重，${controller.bodyInfo.displayText()}，点按编辑",
                onClick = { bodyExpanded = true },
            )
        } else {
            Row(Modifier.fillMaxWidth()) {
                BodyNumberField(
                    label = "身高 cm",
                    value = heightDraft,
                    onValueChange = { heightDraft = it },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                BodyNumberField(
                    label = "体重 kg",
                    value = weightDraft,
                    onValueChange = { weightDraft = it },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row {
                FlowChip(
                    label = "保存身体信息",
                    selected = true,
                    onClick = {
                        if (controller.saveBodyInfo(heightDraft, weightDraft)) {
                            bodyExpanded = false
                        }
                        refresh()
                    },
                )
                Spacer(Modifier.width(10.dp))
                FlowChip(
                    label = "清空",
                    selected = false,
                    onClick = { confirmClearBody = true },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "只存本机，不上传；清空后尺码建议停用",
            style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        FlowStatusText(text = externalMessage ?: controller.message)
        if (controller.canUndo) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button) {
                        controller.undo()
                        nameDraft = controller.item.name
                        heightDraft = controller.bodyInfo.heightCm?.toString() ?: ""
                        weightDraft = controller.bodyInfo.weightKg?.toString() ?: ""
                        refresh()
                    }
                    .semantics { contentDescription = "撤销上一步改动" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "撤销",
                    style = WenwenTokens.Typography.body.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accentCamel,
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${controller.item.name}」？") },
            text = {
                Text("删除后可撤销。已保存的搭配和周计划不会被删，打开时会提示换一件或保留。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    controller.confirmDelete()
                    refresh()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
    if (confirmClearBody) {
        AlertDialog(
            onDismissRequest = { confirmClearBody = false },
            title = { Text("清空身体信息？") },
            text = { Text("身高体重只存本机，清空后尺码建议停用，清空可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearBody = false
                    controller.clearBodyInfo()
                    heightDraft = ""
                    weightDraft = ""
                    bodyExpanded = false
                    refresh()
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearBody = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BodyNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Column(modifier) {
        FlowFieldLabel(label)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accentCamel),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = label },
            )
        }
    }
}
