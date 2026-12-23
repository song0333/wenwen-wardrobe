package com.wenwen.wardrobe.ui.flowimport

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 16/17 二级流程共用件。几何按 docs/FLOW-DESIGN-SPEC.md 元素契约：
 * 页边距 20，标题衬线 19sp 居中，副题 10.5sp，返回热区 44，
 * 主按钮高 52 圆角 26 字 15sp，胶囊视觉高 32 圆角 16 字 12sp。
 * 字体以七档令牌为基底，只按契约字号 copy 调整（与 06 页先例一致），
 * 颜色只引用 DesignTokens，不写死色值。
 * 契约尺寸与共享组件令牌（主按钮 56、胶囊 36）不一致，
 * 本包局部实现契约尺寸，不改共享组件，差值在 PR 里如实标注。
 */

/**
 * 主按钮。契约高 52 圆角 26，亮黑底白字、暗奶油底深字，走 primaryButton 令牌。
 * Issue #124 第一批：委托共享 WenwenPrimaryButton（内部 Material 3 Button），
 * 本包只保留 52dp 高与左右 20dp 文字内边距的契约差异。
 */
@Composable
internal fun FlowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    WenwenPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        height = WenwenTokens.Capture.flowPrimaryButtonHeight,
        contentPadding = PaddingValues(
            horizontal = WenwenTokens.Spacing.pageMargin,
        ),
    )
}

/** 次按钮。surface 底描边，高 48；委托共享件，保留原读屏描述。 */
@Composable
internal fun FlowSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WenwenSecondaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        contentDescription = text,
    )
}

/**
 * 胶囊。视觉高 32 圆角 16 字 12sp，可点区补足 44。
 * stateStyle 为真时用单品四态选中色，否则用分类选中色。
 */
@Composable
internal fun FlowChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stateStyle: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val background = when {
        !selected -> colors.surface
        stateStyle -> colors.stateSelected
        else -> colors.chipSelected
    }
    val foreground = when {
        !selected -> colors.textPrimary
        stateStyle -> colors.onStateSelected
        else -> colors.onChipSelected
    }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = if (selected) "$label，已选中" else label
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier.height(WenwenTokens.Capture.flowChipHeight)
                .clip(WenwenTokens.Radius.cardSmall)
                .background(background)
                .border(
                    1.dp,
                    if (selected) background else colors.iconBackground,
                    WenwenTokens.Radius.cardSmall,
                )
                .padding(horizontal = WenwenTokens.Spacing.contentGap),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = WenwenTokens.Typography.labelLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = foreground,
                maxLines = 1,
            )
        }
    }
}

/** 状态提示行。liveRegion 播报，不抢焦点。 */
@Composable
internal fun FlowStatusText(text: String?, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = WenwenTokens.Capture.flowStatusTextMinHeight)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) {
            Text(
                text,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 整页消息卡：加载、失败、权限拒绝、空状态共用。失败保留输入，只重试。 */
@Composable
internal fun FlowMessageCard(
    message: String,
    actionText: String?,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(WenwenTokens.Spacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.body,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (actionText != null) {
            Box(Modifier.height(WenwenTokens.Spacing.cardGap))
            FlowSecondaryButton(text = actionText, onClick = onAction)
        }
    }
}
