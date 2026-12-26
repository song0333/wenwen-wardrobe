package com.wenwen.wardrobe.ui.style

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenEmptyState
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

/**
 * 13 我的风格页。版式按设计包 v20261217：居中衬线标题、风格标签胶囊、
 * 颜色色块带名称、品类占比条、一句小结。二级页无底栏，入口在设置。
 * 边距按设计图量测取 13，与令牌 pageMargin 20 的差值在元素契约和
 * PR 数值清单登记保留差异，不宣称图面尺寸达标。
 * 生产状态由宿主按真实衣橱统计显式传入（Issue #308），本页不设默认状态，
 * 防止再出现恒空死页；演示画像只在 Preview 与截图显式注入（Issue #170）。
 * 标签胶囊只读展示真实常见风格，不可点选、不影响推荐。
 */
@Composable
fun StyleScreen(
    onBack: () -> Unit,
    initialState: StyleUiState,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Style.styleScreenHorizontal)
            .padding(bottom = navigationBarBottom + WenwenTokens.Style.styleScreenSize),
    ) {
        WenwenSecondaryHeader(title = "我的风格", subtitle = "根据你衣橱里的衣服", onBack = onBack, parentMargin = WenwenTokens.Style.styleScreenParentMargin)
        when (val state = initialState) {
            StyleUiState.Loading -> StyleLoading()
            StyleUiState.Insufficient -> WenwenEmptyState(
                title = "还在了解你",
                message = "先录几件常穿的衣服，这里会按你衣橱里的衣服慢慢长出样子。",
            )
            is StyleUiState.Error -> Column(
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            ) {
                WenwenEmptyState(title = "风格没读出来", message = state.message)
                WenwenSecondaryButton(text = "重新读取", onClick = onRetry)
            }
            is StyleUiState.Content -> StyleContent(state.profile)
        }
    }
}

@Composable
private fun StyleLoading() {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxWidth().padding(top = WenwenTokens.Style.styleLoadingTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        CircularProgressIndicator(color = colors.accentCamel, modifier = Modifier.size(WenwenTokens.Style.styleLoadingSize))
        Text(
            "正在看你的风格",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun StyleContent(profile: StyleProfile) {
    // 某一维没有真实数据就整段不显示，连标题和段间距一起隐藏，
    // 不拿演示数据补位（Issue #308）。
    var firstSection = true
    fun sectionSpacer(): Modifier {
        val height = if (firstSection) WenwenTokens.Style.sectionSpacerSize else WenwenTokens.Style.sectionSpacerSize33
        firstSection = false
        return Modifier.height(height)
    }

    if (profile.tags.isNotEmpty()) {
        Spacer(sectionSpacer())
        SectionTitle("衣橱风格")
        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        // 设计图两行排布：第一行三枚，第二行三枚，行距 9
        profile.tags.chunked(3).forEachIndexed { rowIndex, rowTags ->
            if (rowIndex > 0) Spacer(Modifier.height(WenwenTokens.Spacing.badgeGap))
            Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap)) {
                rowTags.forEach { tag -> StyleTagChip(tag) }
            }
        }
    }

    if (profile.colors.isNotEmpty()) {
        Spacer(sectionSpacer())
        SectionTitle("衣橱颜色")
        Spacer(Modifier.height(WenwenTokens.Spacing.pageMargin))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (profile.colors.size >= 5) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.spacedBy(WenwenTokens.Spacing.contentGap)
            },
        ) {
            profile.colors.forEach { color ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    Box(
                        Modifier.size(WenwenTokens.Style.sectionSpacerSize54)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(swatchColor(color.colorTier))
                            .border(1.dp, LocalWenwenColors.current.outlineStrong, WenwenTokens.Radius.capsule)
                            .semantics { contentDescription = "衣橱颜色 ${color.name}" },
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    Text(
                        color.name,
                        style = WenwenTokens.Typography.captionDense,
                        color = LocalWenwenColors.current.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (profile.categories.isNotEmpty()) {
        Spacer(sectionSpacer())
        SectionTitle("主要品类占比")
        Spacer(Modifier.height(WenwenTokens.Spacing.sectionGap))
        profile.categories.forEachIndexed { index, category ->
            if (index > 0) Spacer(Modifier.height(WenwenTokens.Spacing.sectionGap))
            CategoryRow(category)
        }
    }

    Spacer(Modifier.height(WenwenTokens.Style.sectionSpacerHeight))
    SummaryCard(profile.summary)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = WenwenTokens.Typography.sectionTitleText,
        color = LocalWenwenColors.current.textPrimary,
        maxLines = 1,
        modifier = Modifier.semantics { heading() },
    )
}

/**
 * 常见风格胶囊。只读展示真实统计结果，无点击语义，
 * 不冒充可编辑偏好（Issue #308）。视觉高 36，容器高补足 44。
 */
@Composable
private fun StyleTagChip(tag: StyleTag) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.height(WenwenTokens.Spacing.minTouchTarget)
            .semantics(mergeDescendants = true) {
                contentDescription = "衣橱风格 ${tag.label}"
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(WenwenTokens.Size.capsuleHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.pageBackground)
                .border(1.dp, colors.outlineStrong, WenwenTokens.Radius.capsule)
                .padding(horizontal = WenwenTokens.Style.styleTagChipHorizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tag.label,
                style = WenwenTokens.Typography.styleTagChipText,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** 色块颜色只引用令牌。衣服颜色不随暗色变暗，统一取亮色令牌映射。 */
@Composable
private fun swatchColor(tier: Int): Color {
    val photo = WenwenTokens.lightColors
    return when (tier) {
        1 -> photo.settingsSegmentTrack
        2 -> photo.textSecondary.copy(alpha = WenwenTokens.Alpha.styleTagChipAlpha)
        3 -> photo.textPrimary
        4 -> photo.accentPink
        else -> photo.accentCamel
    }
}

@Composable
private fun CategoryRow(category: StyleCategory) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(WenwenTokens.Style.swatchColorHeight)
            .semantics { contentDescription = "${category.name}，占比 ${category.percentLabel}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            category.name,
            style = WenwenTokens.Typography.styleTagChipText,
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.width(WenwenTokens.Style.categoryRowWidth),
        )
        Box(
            Modifier.weight(1f).height(WenwenTokens.Style.categoryRowHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
        ) {
            Box(
                Modifier.fillMaxWidth(category.percent / 100f).height(WenwenTokens.Style.categoryRowHeight)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentPink),
            )
        }
        Text(
            category.percentLabel,
            style = WenwenTokens.Typography.styleTagChipText,
            color = colors.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(WenwenTokens.Style.categoryRowWidth45),
        )
    }
}

@Composable
private fun SummaryCard(summary: String) {
    val colors = LocalWenwenColors.current
    val dark = LocalWenwenDarkTheme.current
    Box(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(if (dark) colors.settingsCardSurface else colors.settingsSegmentTrack)
            .padding(horizontal = WenwenTokens.Style.summaryCardHorizontal, vertical = WenwenTokens.Spacing.pageMargin),
    ) {
        Column {
            Text(
                "衣橱小结",
                style = WenwenTokens.Typography.sectionTitleText,
                color = colors.textPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(WenwenTokens.Style.summaryCardHeight))
            Text(
                summary,
                style = WenwenTokens.Typography.summaryCardText,
                color = colors.textPrimary,
            )
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun StyleLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        StyleScreen(onBack = {}, initialState = StyleUiState.Content(demoStyleProfile))
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun StyleDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        StyleScreen(onBack = {}, initialState = StyleUiState.Content(demoStyleProfile))
    }
}
