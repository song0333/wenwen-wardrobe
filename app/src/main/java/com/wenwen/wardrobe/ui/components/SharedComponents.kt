package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/** 页面标题栏。二级页传 onBack 显示返回；Tab 页不传。右侧放图标按钮等操作。 */
@Composable
fun WenwenTitleBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.iconBackground)
                    .clickable { onBack() }
                    .semantics { contentDescription = "返回" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_chevron_left), // D3 已补齐 chevron-left，返回用细线尖角
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(WenwenTokens.Size.iconGrid),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = WenwenTokens.Typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

/**
 * 主按钮。每屏一个，默认高 56，执行中显示加载并禁用重复点击。
 * Issue #124 第一批：内部换 Material 3 Button，几何与语义保持原契约；
 * 二级流程传 height 52/48 与水平内边距保留各自设计契约，不另造重复件。
 * 禁用只降背景透明度到 0.4，文字保持原色，与原自绘实现一致。
 */
@Composable
fun WenwenPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = WenwenTokens.Size.primaryButtonHeight,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val colors = LocalWenwenColors.current
    val clickable = enabled && !loading
    // Button 会提供自己的文字样式，未指定行高字距会被它改掉；
    // 先取外层样式合并，文字量测与原自绘实现保持一致。
    val outerTextStyle = LocalTextStyle.current
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = if (loading) "$text，正在处理" else text
            },
        enabled = clickable,
        shape = WenwenTokens.Radius.capsule,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryButton,
            contentColor = colors.onPrimaryButton,
            disabledContainerColor = colors.primaryButton.copy(alpha = 0.4f),
            disabledContentColor = colors.onPrimaryButton,
        ),
        elevation = null,
        contentPadding = contentPadding,
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = colors.onPrimaryButton,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        } else {
            Text(
                text,
                style = outerTextStyle.merge(
                    WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                ),
                color = colors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 次按钮。高 48，描边加表面底，不和主按钮抢视觉。
 * Issue #124 第一批：内部换 Material 3 OutlinedButton；
 * 禁用底色描边不变、文字转次级色，与原自绘实现一致。
 * contentDescription 供二级流程保留原有读屏与测试定位契约。
 */
@Composable
fun WenwenSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val colors = LocalWenwenColors.current
    val outerTextStyle = LocalTextStyle.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
        enabled = enabled,
        shape = WenwenTokens.Radius.capsule,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
            disabledContainerColor = colors.surface,
            disabledContentColor = colors.textSecondary,
        ),
        border = BorderStroke(1.dp, colors.iconBackground),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(
            text,
            style = outerTextStyle.merge(WenwenTokens.Typography.body),
            color = if (enabled) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 分类胶囊。视觉高 36，可点区补足到 44。选中带底色加粗，不只靠颜色。
 * stateStyle 为真时用单品四态选中色（暗色驼色），否则用分类选中色（暗色奶油）。
 */
@Composable
fun WenwenChip(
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
        !selected -> colors.textSecondary
        stateStyle -> colors.onStateSelected
        else -> colors.onChipSelected
    }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = if (selected) "$label，已选中" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(WenwenTokens.Size.capsuleHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(background)
                .padding(horizontal = WenwenTokens.Spacing.pageMargin),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = WenwenTokens.Typography.caption.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = foreground,
                maxLines = 1,
            )
        }
    }
}

/** 通用卡片。大卡圆角 24，表面底；传 onClick 时整卡可点。 */
@Composable
fun WenwenCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalWenwenColors.current
    var cardModifier = modifier
        .fillMaxWidth()
        .clip(WenwenTokens.Radius.cardLarge)
        .background(colors.surface)
    if (onClick != null) cardModifier = cardModifier.clickable { onClick() }
    Box(modifier = cardModifier.padding(WenwenTokens.Spacing.pageMargin)) { content() }
}

/** 演示标签。模拟数据必须带文字标签，不只靠颜色区分。 */
@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.accentPink.copy(alpha = 0.35f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .semantics { contentDescription = "演示数据" },
    ) {
        Text("演示", style = WenwenTokens.Typography.label, color = colors.textPrimary)
    }
}

/** 文字角标。带文字不只靠颜色区分。 */
@Composable
fun StatusBadge(label: String, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.iconBackground)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(label, style = WenwenTokens.Typography.label, color = colors.textSecondary)
    }
}

/** 空状态。一句说明加一个主按钮，不用警告色，不用愧疚话术。 */
@Composable
fun WenwenEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(WenwenTokens.Spacing.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(title, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Text(message, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        if (actionLabel != null && onAction != null) {
            WenwenPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

/** 共享组件展示页，只给 Preview 和截图测试用，不进正式导航。 */
@Composable
fun SharedComponentsShowcase() {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        WenwenTitleBar(title = "共享组件", subtitle = "标题栏、胶囊、卡片、按钮", onBack = {})
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WenwenChip(label = "全部", selected = true, onClick = {})
            WenwenChip(label = "上衣", selected = false, onClick = {})
            WenwenChip(label = "通勤", selected = true, onClick = {}, stateStyle = true)
            WenwenChip(label = "日常", selected = false, onClick = {}, stateStyle = true)
        }
        WenwenCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "通勤搭配",
                        style = WenwenTokens.Typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    DemoBadge()
                    StatusBadge("已收藏")
                }
                Text(
                    "羊绒大衣配直筒裤，保暖又利落。",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
        }
        ItemStrip(items = sampleOutfitItems, onItemClick = {})
        WenwenPrimaryButton(text = "就穿这套", onClick = {})
        WenwenSecondaryButton(text = "换一套", onClick = {})
        WenwenEmptyState(
            title = "还没有收藏",
            message = "去洗牌看看，喜欢的搭配会收在这里。",
            actionLabel = "去洗牌看看",
            onAction = {},
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun SharedComponentsLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { SharedComponentsShowcase() }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun SharedComponentsDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { SharedComponentsShowcase() }
}
