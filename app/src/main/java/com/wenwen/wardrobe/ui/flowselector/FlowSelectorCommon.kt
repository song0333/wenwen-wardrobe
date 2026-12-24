package com.wenwen.wardrobe.ui.flowselector

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * 18/19 二级流程共用件。几何按 docs/FLOW-DESIGN-SPEC.md 元素契约与
 * design-package/v20261218-flow 设计图实测（361x800）：
 * 页边距 20，标题衬线 15sp 居中，副题 13sp（#524 三档），返回热区 44，
 * 主按钮 18 页高 52 圆角 26、19 页高 48，胶囊视觉高 32 圆角 16 字 13sp。
 * 颜色只引用 DesignTokens，字体以三档令牌为基底（#524）。
 * 与 ui/flowimport 的内部件同口径，本包独立实现，不改共享组件。
 */

/**
 * 主按钮。18 页高 52，19 页高 48，亮黑底白字、暗奶油底深字。
 * Issue #124 第一批：委托共享 WenwenPrimaryButton（内部 Material 3 Button），
 * 本包只保留 heightDp 参数与左右 20dp 文字内边距的契约差异。
 */
@Composable
internal fun SelectorPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 52,
    enabled: Boolean = true,
) {
    WenwenPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        height = heightDp.dp,
        contentPadding = PaddingValues(
            horizontal = WenwenTokens.Spacing.pageMargin,
        ),
    )
}

/** 次按钮。委托共享件，保留原读屏描述。 */
@Composable
internal fun SelectorSecondaryButton(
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

/** 胶囊。视觉高 32 圆角 16 字 12sp，可点区补足 44，选中黑底或奶油底。 */
@Composable
internal fun SelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = label,
) {
    val colors = LocalWenwenColors.current
    val background = if (selected) colors.chipSelected else colors.surface
    val foreground = if (selected) colors.onChipSelected else colors.textPrimary
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                this.contentDescription =
                    if (selected) "$contentDescription，已选中" else contentDescription
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier.height(WenwenTokens.Selector.selectorChipHeight)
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
internal fun SelectorStatusText(text: String?, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = WenwenTokens.Selector.selectorStatusTextMinHeight)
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

/** 整页消息卡：加载、失败、空状态共用。失败保留输入，只重试。 */
@Composable
internal fun SelectorMessageCard(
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
            SelectorSecondaryButton(text = actionText, onClick = onAction)
        }
    }
}

/**
 * 商品图占位衣形，和设计包占位图同口径：浅米底上驼色上衣描边。
 * 真照片接入后替换图区，图片失败时仍用这个占位，名称状态不丢。
 */
@Composable
internal fun GarmentPlaceholder(modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.36f, h * 0.16f)
            lineTo(w * 0.64f, h * 0.16f)
            lineTo(w * 0.88f, h * 0.38f)
            lineTo(w * 0.72f, h * 0.50f)
            lineTo(w * 0.72f, h * 0.86f)
            lineTo(w * 0.28f, h * 0.86f)
            lineTo(w * 0.28f, h * 0.50f)
            lineTo(w * 0.12f, h * 0.38f)
            close()
        }
        drawPath(
            path = path,
            color = colors.accentCamel,
            style = Stroke(
                width = 2.2f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        drawLine(
            color = colors.accentCamel,
            start = Offset(w * 0.36f, h * 0.16f),
            end = Offset(w * 0.64f, h * 0.16f),
            strokeWidth = 2.2f,
            cap = StrokeCap.Round,
        )
    }
}
