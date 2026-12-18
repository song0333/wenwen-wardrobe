package com.wenwen.wardrobe.ui.flowselector

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 18/19 二级流程共用件。几何按 docs/FLOW-DESIGN-SPEC.md 元素契约与
 * design-package/v20261218-flow 设计图实测（361x800）：
 * 页边距 20，标题衬线 19sp 居中，副题 10.5sp，返回热区 44，
 * 主按钮 18 页高 52 圆角 26、19 页高 48，胶囊视觉高 32 圆角 16 字 12sp。
 * 颜色只引用 DesignTokens，字体以七档令牌为基底按契约字号 copy。
 * 与 ui/flowimport 的内部件同口径，本包独立实现，不改共享组件。
 */

@Composable
internal fun SelectorHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack)
                    .semantics { contentDescription = "返回" },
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
                title,
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).semantics { heading() },
            )
            // 演示数据全链路标识，徽标放标题行右侧，不挤占标题居中坐标
            if (isDemo) {
                com.wenwen.wardrobe.ui.components.DemoBadge(
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
        Text(
            subtitle,
            style = WenwenTokens.Typography.label.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 主按钮。18 页高 52，19 页高 48，亮黑底白字、暗奶油底深字。 */
@Composable
internal fun SelectorPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 52,
    enabled: Boolean = true,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.fillMaxWidth().height(heightDp.dp)
            .clip(RoundedCornerShape((heightDp / 2).dp))
            .background(colors.primaryButton.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onPrimaryButton,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = WenwenTokens.Spacing.pageMargin),
        )
    }
}

@Composable
internal fun SelectorSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.fillMaxWidth()
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.body,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
            modifier = Modifier.height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(background)
                .border(
                    1.dp,
                    if (selected) background else colors.iconBackground,
                    RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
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
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 20.dp)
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
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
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
