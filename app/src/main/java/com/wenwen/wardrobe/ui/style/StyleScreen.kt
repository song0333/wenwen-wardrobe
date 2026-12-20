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
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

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
            .padding(horizontal = 13.dp)
            .padding(top = 6.dp, bottom = navigationBarBottom + 16.dp),
    ) {
        StyleHeader(onBack = onBack)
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
private fun StyleHeader(onBack: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(Modifier.fillMaxWidth().height(52.dp)) {
        Box(
            Modifier.align(Alignment.TopStart)
                .size(WenwenTokens.Spacing.minTouchTarget)
                .clickable(role = Role.Button, onClickLabel = "返回", onClick = onBack)
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_left),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            Modifier.align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "我的风格",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "根据你衣橱里的衣服",
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StyleLoading() {
    val colors = LocalWenwenColors.current
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        CircularProgressIndicator(color = colors.accentCamel, modifier = Modifier.size(28.dp))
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
        val height = if (firstSection) 28.dp else 33.dp
        firstSection = false
        return Modifier.height(height)
    }

    if (profile.tags.isNotEmpty()) {
        Spacer(sectionSpacer())
        SectionTitle("衣橱风格")
        Spacer(Modifier.height(14.dp))
        // 设计图两行排布：第一行三枚，第二行三枚，行距 9
        profile.tags.chunked(3).forEachIndexed { rowIndex, rowTags ->
            if (rowIndex > 0) Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowTags.forEach { tag -> StyleTagChip(tag) }
            }
        }
    }

    if (profile.colors.isNotEmpty()) {
        Spacer(sectionSpacer())
        SectionTitle("衣橱颜色")
        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (profile.colors.size >= 5) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.spacedBy(16.dp)
            },
        ) {
            profile.colors.forEach { color ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    Box(
                        Modifier.size(54.dp)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(swatchColor(color.colorTier))
                            .border(1.dp, LocalWenwenColors.current.iconBackground, WenwenTokens.Radius.capsule)
                            .semantics { contentDescription = "衣橱颜色 ${color.name}" },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        color.name,
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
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
        Spacer(Modifier.height(24.dp))
        profile.categories.forEachIndexed { index, category ->
            if (index > 0) Spacer(Modifier.height(24.dp))
            CategoryRow(category)
        }
    }

    Spacer(Modifier.height(38.dp))
    SummaryCard(profile.summary)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = WenwenTokens.Typography.titleSmall.copy(
            fontSize = 17.5.sp,
            lineHeight = 22.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
        ),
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
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tag.label,
                style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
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
        2 -> photo.textSecondary.copy(alpha = 0.45f)
        3 -> photo.textPrimary
        4 -> photo.accentPink
        else -> photo.accentCamel
    }
}

@Composable
private fun CategoryRow(category: StyleCategory) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().height(18.dp)
            .semantics { contentDescription = "${category.name}，占比 ${category.percentLabel}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            category.name,
            style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.width(49.dp),
        )
        Box(
            Modifier.weight(1f).height(4.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
        ) {
            Box(
                Modifier.fillMaxWidth(category.percent / 100f).height(4.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentPink),
            )
        }
        Text(
            category.percentLabel,
            style = WenwenTokens.Typography.body.copy(lineHeight = 18.sp),
            color = colors.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(45.dp),
        )
    }
}

@Composable
private fun SummaryCard(summary: String) {
    val colors = LocalWenwenColors.current
    val dark = colors == WenwenTokens.darkColors
    Box(
        Modifier.fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(if (dark) colors.settingsCardSurface else colors.settingsSegmentTrack)
            .padding(horizontal = 17.dp, vertical = 20.dp),
    ) {
        Column {
            Text(
                "衣橱小结",
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 17.5.sp,
                    lineHeight = 22.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(13.dp))
            Text(
                summary,
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                ),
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
