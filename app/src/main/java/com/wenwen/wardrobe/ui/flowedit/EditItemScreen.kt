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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.flowimport.FlowChip
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowStatusText
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 20 编辑单品（Issue #87）。状态胶囊与身体信息已随减法删除（Issue #132），
 * 只维护名称等基本标签，空缺由状态提示上移收拢，不硬挤。
 * 编辑即时生效可撤销，无保存钮，底部完成返回；删除先确认。
 * 导航宿主接线见 WenwenApp。
 */
@Composable
fun EditItemScreen(
    onBack: () -> Unit,
    initialState: EditUiState = EditUiState.Loading,
    onReplacePhoto: () -> String? = { null },
    onDone: () -> Unit = onBack,
    /** 每次即时改动（含撤销/删除）后回调，父层据此落本机存储。 */
    onItemChanged: (EditableItem, Boolean) -> Unit = { _, _ -> },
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
                    message = "这件单品已经不在衣橱里了，收藏里会提示移除，不会被删。",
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
    onItemChanged: (EditableItem, Boolean) -> Unit,
    externalMessage: String? = null,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state.item.id) {
        EditItemController(state.item)
    }
    var version by remember { mutableStateOf(0) }
    fun refresh() {
        version++
        onItemChanged(controller.item, controller.deleted)
    }
    @Suppress("UNUSED_EXPRESSION") version

    var nameDraft by remember(state.item.id) { mutableStateOf(state.item.name) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                message = "「${controller.item.name}」已删除。已保存的搭配不会被删，" +
                    "收藏里会提示移除。",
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
                    "${controller.item.categoryLabel} · ${controller.item.seasonLabel}",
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
        FlowStatusText(text = externalMessage ?: controller.message)
        if (controller.canUndo) {
            Box(
                Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button) {
                        controller.undo()
                        nameDraft = controller.item.name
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
                Text("删除后可撤销。已保存的搭配不会被删，收藏里会提示移除。")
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
}
