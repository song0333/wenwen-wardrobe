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
    initialState: InvalidUiState,
    /** 换一件：宿主进 18 选择器，回写由宿主的会话真源完成，本页不双写。 */
    onReplaceItem: (InvalidOutfitItem) -> Unit,
    /** AI 补一件：宿主从同品类可穿候选补位并回写，无候选回填失败提示。 */
    onAiFill: () -> Unit,
    /** 先保留等恢复：宿主记录保留态，不删搭配、不假装已修复。 */
    onKeepWaiting: () -> Unit,
    /** 演示会话数据时副题带演示标记，不把内存回写说成已持久化。 */
    isDemo: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val subtitle = if (isDemo) "有单品不能穿了 · 演示数据" else "有单品不能穿了"
    Box(modifier) {
        when (val state = initialState) {
            InvalidUiState.Loading -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = subtitle, onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = "正在看看这套哪里不能穿…", actionText = null, onAction = {})
            }
            InvalidUiState.OutfitMissing -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = subtitle, onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(
                    message = "这套搭配已经不在了，回到刚才的列表看看别的。",
                    actionText = "返回来源列表",
                    onAction = onBack,
                )
            }
            is InvalidUiState.Error -> FlowEditScaffold(
                title = "搭配需要调整", subtitle = subtitle, onBack = onBack, bottom = {},
            ) {
                FlowMessageCard(message = state.message, actionText = "返回", onAction = onBack)
            }
            is InvalidUiState.Content -> InvalidOutfitContent(
                state = state,
                subtitle = subtitle,
                onBack = onBack,
                onReplaceItem = onReplaceItem,
                onAiFill = onAiFill,
                onKeepWaiting = onKeepWaiting,
            )
        }
    }
}

@Composable
private fun InvalidOutfitContent(
    state: InvalidUiState.Content,
    subtitle: String,
    onBack: () -> Unit,
    onReplaceItem: (InvalidOutfitItem) -> Unit,
    onAiFill: () -> Unit,
    onKeepWaiting: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 宿主真源每次回写都重解析 state，控制器按新 state 重建，
    // 已修复/保留/提示都从 state 来，不在页面里留第二份搭配状态。
    val controller = remember(
        state.items, state.affectedLabels, state.repairs,
        state.keptWaiting, state.notice,
    ) {
        InvalidOutfitController(
            initialItems = state.items,
            affectedLabels = state.affectedLabels,
            initialRepairs = state.repairs,
            initialKeptWaiting = state.keptWaiting,
            initialMessage = state.notice,
        )
    }
    var version by remember { mutableStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") version

    val firstBroken = controller.brokenItems.firstOrNull()

    FlowEditScaffold(
        title = "搭配需要调整",
        subtitle = subtitle,
        onBack = onBack,
        bottom = {
            // 双钮 y620/y684 h52 与设计图一致；状态在内容区末尾。
            Spacer(Modifier.height(6.dp))
            FlowPrimaryButton(
                text = "AI 补一件相近的",
                enabled = firstBroken != null,
                onClick = { onAiFill() },
            )
            Spacer(Modifier.height(12.dp))
            FlowSecondaryButton(
                text = firstBroken?.keepLabel ?: "先保留",
                onClick = {
                    controller.keepWaiting()
                    version++
                    onKeepWaiting()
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
                    // 换一件进 18 选择器：宿主导航并回写，取消回来提示未改。
                    Box(
                        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
                            .clickable(role = Role.Button) { onReplaceItem(item) }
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
        if (controller.repairs.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                "已修复：" + controller.repairs.joinToString("、") {
                    "${it.oldName}换成「${it.newName}」"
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
