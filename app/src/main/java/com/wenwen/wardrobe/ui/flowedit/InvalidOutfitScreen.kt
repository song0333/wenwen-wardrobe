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
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.ui.flowimport.FlowMessageCard
import com.wenwen.wardrobe.ui.flowimport.FlowPrimaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowSecondaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowStatusText
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 22 失效搭配处理（Issue #87）。设计图 design-package/v20261218-flow/
 * 22-失效搭配处理 亮暗 361x800。几何实测：提示卡 y92 h58，
 * 单品行 h72 间距 84（y168/252/336），受影响 y429，
 * 双钮 y620/y684 h52，说明 y759。
 * 单品不可穿/删除不删搭配与计划；受影响明示；换一件进选择器，
 * AI 补相近一件，或保留等恢复；已修复与仍不可用分列，
 * 全部修复才恢复可用；搭配已不存在返回来源列表。导航宿主接线见 WenwenApp。
 */
@Composable
fun InvalidOutfitScreen(
    onBack: () -> Unit,
    initialState: InvalidUiState = InvalidUiState.Loading,
    onReplaceItem: (InvalidOutfitItem) -> String? = { null },
    onAiFill: () -> String? = { null },
    /** 修复或保留后回调当前搭配件，父层据此落本机存储。 */
    onOutfitChanged: (List<InvalidOutfitItem>, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        when (val state = initialState) {
            InvalidUiState.Loading -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = "有单品不能穿了", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = "正在看看这套哪里不能穿…", actionText = null, onAction = {})
            }
            InvalidUiState.OutfitMissing -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = "有单品不能穿了", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(
                    message = "这套搭配已经不在了，回到刚才的列表看看别的。",
                    actionText = "返回来源列表",
                    onAction = onBack,
                )
            }
            is InvalidUiState.Error -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = "有单品不能穿了", onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = state.message, actionText = "返回", onAction = onBack)
            }
            is InvalidUiState.Content -> InvalidOutfitContent(
                state = state,
                onBack = onBack,
                onReplaceItem = onReplaceItem,
                onAiFill = onAiFill,
                onOutfitChanged = onOutfitChanged,
            )
        }
    }
}

@Composable
private fun InvalidOutfitContent(
    state: InvalidUiState.Content,
    onBack: () -> Unit,
    onReplaceItem: (InvalidOutfitItem) -> String?,
    onAiFill: () -> String?,
    onOutfitChanged: (List<InvalidOutfitItem>, Boolean) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state.items, state.affectedLabels) {
        InvalidOutfitController(state.items, state.affectedLabels)
    }
    var version by remember { mutableStateOf(0) }
    fun refresh() {
        version++
        onOutfitChanged(controller.items, controller.keptWaiting)
    }
    @Suppress("UNUSED_EXPRESSION") version

    val firstBroken = controller.brokenItems.firstOrNull()

    FlowEditScaffold(
        title = "搭配需要调整",
        subtitle = "有单品不能穿了",
        onBack = onBack,
        bottom = {
            // 双钮 y620/y684 h52 与设计图一致；状态在内容区末尾。
            Spacer(Modifier.height(6.dp))
            FlowPrimaryButton(
                text = "AI 补一件相近的",
                enabled = firstBroken != null,
                onClick = {
                    controller.aiFill(onAiFill())
                    refresh()
                },
            )
            Spacer(Modifier.height(12.dp))
            FlowSecondaryButton(
                text = firstBroken?.keepLabel ?: "先保留",
                onClick = {
                    controller.keepWaiting()
                    refresh()
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "删除单品时同样提示，可撤销",
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        },
    ) {
        // 提示卡 y92 h58 起，文案长时卡片增高不截断。
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                controller.bannerText(),
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
        }

        Spacer(Modifier.height(10.dp))
        controller.items.forEachIndexed { index, item ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.pageBackground)
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp)
                    .semantics {
                        contentDescription = "${item.name}，${item.statusLabel}"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowPhotoPlaceholder(
                    label = null,
                    modifier = Modifier.size(52.dp),
                    iconSize = 36,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = WenwenTokens.Typography.body.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.statusLabel,
                        style = WenwenTokens.Typography.caption.copy(fontSize = 11.sp),
                        color = if (item.isUsable) {
                            colors.accentCamel
                        } else {
                            colors.textSecondary
                        },
                        maxLines = 1,
                    )
                }
                if (!item.isUsable) {
                    // 换一件进选择器（18 页，未接导航时回调返回空，保留原选择）。
                    Box(
                        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                            .clickable(role = Role.Button) {
                                val picked = onReplaceItem(item)
                                if (picked != null) {
                                    controller.replaceItem(item.id, picked)
                                } else {
                                    controller.noteReplaceCancelled(item)
                                }
                                refresh()
                            }
                            .semantics { contentDescription = "换一件，替换${item.name}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.primaryButton)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "换一件",
                                style = WenwenTokens.Typography.caption.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.onPrimaryButton,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        controller.affectedText()?.let { affected ->
            Spacer(Modifier.height(21.dp))
            Text(
                affected,
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = colors.textSecondary,
            )
        }

        // 已修复与仍不可用分列，全部修复才恢复可用。
        if (controller.repairedItems.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                "已修复：" + controller.repairedItems.joinToString("、") {
                    "${it.name}换成「${it.replacedWith}」"
                },
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = colors.accentCamel,
            )
            Text(
                if (controller.outfitUsable) {
                    "仍不可用：无，这套恢复可用"
                } else {
                    "仍不可用：" + controller.stillBrokenItems.joinToString("、") { it.name }
                },
                style = WenwenTokens.Typography.caption.copy(fontSize = 12.sp),
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
        FlowStatusText(text = controller.message)
    }
}
