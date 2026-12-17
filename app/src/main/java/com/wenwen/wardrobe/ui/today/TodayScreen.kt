package com.wenwen.wardrobe.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 01 今日页。对齐 visual-baseline/v0.1.0 今日页亮暗基准图：
 * 标题和天气一句、真人试穿大图、5 件单品横条、就穿这套和换一套、
 * 收藏尺码分享次级入口、昨天穿什么同屏确认。数据先演示并带演示标签。
 * 四种状态互斥：加载、空、失败、有内容，天气失败只显示日期。
 */
@Composable
fun TodayScreen(
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    initialState: TodayUiState = TodayUiState.Content(demoTodayOutfits),
    dateLine: String = "12月17日 星期四",
    weatherAvailable: Boolean = true,
    isDemo: Boolean = true,
) {
    val colors = LocalWenwenColors.current
    var uiState by remember(initialState) { mutableStateOf(initialState) }
    val weatherLine = when (val state = uiState) {
        is TodayUiState.Content -> state.outfits.firstOrNull()?.weatherLine
        is TodayUiState.Error -> state.retainedOutfit?.weatherLine
        else -> null
    }

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(
                top = WenwenTokens.Spacing.pageMargin,
                bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        TodayHeader(
            subtitle = todaySubtitle(if (weatherAvailable) weatherLine else null, dateLine),
            isDemo = isDemo,
            onCalendarClick = { onNavigate(WenwenRoute.WeekPlan) },
        )
        when (val state = uiState) {
            TodayUiState.Loading -> TodayLoadingCard()
            is TodayUiState.Empty -> TodayEmptyGuide(
                state = state,
                onImportClick = { onNavigate(WenwenRoute.Import) },
            )
            is TodayUiState.Error -> {
                TodayErrorBanner(
                    message = state.message,
                    onRetry = { uiState = TodayUiState.Content(demoTodayOutfits) },
                )
                if (state.retainedOutfit != null) {
                    TodayOutfitSection(
                        outfits = listOf(state.retainedOutfit),
                        onNavigate = onNavigate,
                    )
                }
            }
            is TodayUiState.Content -> TodayOutfitSection(
                outfits = state.outfits,
                onNavigate = onNavigate,
            )
        }
    }
}

@Composable
private fun TodayHeader(subtitle: String, isDemo: Boolean, onCalendarClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "今日搭配",
                    style = WenwenTokens.Typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                if (isDemo) DemoBadge()
            }
            Text(
                subtitle,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CircleIconButton(
            icon = Icons.Filled.CalendarMonth,
            description = "查看周计划",
            onClick = onCalendarClick,
        )
    }
}

/** 圆形图标按钮：视觉直径 36，可点区域补到 48。 */
@Composable
private fun CircleIconButton(
    icon: ImageVector? = null,
    iconRes: Int? = null,
    description: String,
    onClick: () -> Unit,
    tint: Color? = null,
    filled: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
                if (filled) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    if (filled) colors.accentPink.copy(alpha = 0.35f)
                    else colors.surface.copy(alpha = 0.92f),
                )
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
            contentAlignment = Alignment.Center,
        ) {
            if (iconRes != null) {
                Icon(
                    painterResource(iconRes),
                    contentDescription = null,
                    tint = tint ?: colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            } else if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = tint ?: colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TodayOutfitSection(
    outfits: List<TodayOutfit>,
    onNavigate: (WenwenRoute) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(outfits) { TodayController(outfits) }
    var version by remember(outfits) { mutableIntStateOf(0) }
    var swapping by remember(outfits) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    val outfit = controller.current

    Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
        TryOnHero(
            outfit = outfit,
            pageLabel = controller.pageLabel,
            liked = controller.liked,
            swapping = swapping,
            onFullscreenClick = { onNavigate(WenwenRoute.TryOn) },
            onLikeClick = {
                controller.toggleLike()
                version++
            },
        )
        Text(
            outfit.reason,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "本套搭配",
                style = WenwenTokens.Typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                "  共 ${outfit.items.size} 件",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable { onNavigate(WenwenRoute.TryOn) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "查看搭配详情"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "查看详情",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        TodayItemStrip(
            items = outfit.items,
            onItemClick = { onNavigate(WenwenRoute.ItemDetail) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WenwenPrimaryButton(
                text = if (controller.confirmed) "已确认，今天就穿这套" else "就穿这套",
                onClick = {
                    controller.confirm()
                    version++
                },
                enabled = !controller.confirmed && !swapping,
                modifier = Modifier.weight(1.7f),
            )
            SwapButton(
                enabled = controller.canSwap && !swapping && controller.outfitCount > 1,
                onClick = {
                    if (controller.currentIndex >= controller.outfitCount - 1) {
                        controller.swap()
                        version++
                    } else {
                        swapping = true
                        scope.launch {
                            delay(WenwenTokens.Motion.durationSwap.toLong())
                            controller.swap()
                            swapping = false
                            version++
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        val notice = when {
            controller.confirmed -> "已记录今天穿这套，明天再给你搭新的。"
            controller.swapExhausted -> "就这几套了，选一套喜欢的吧。"
            else -> null
        }
        if (notice != null) {
            Text(
                notice,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        SecondaryEntries(
            favorited = controller.favorited,
            onFavoriteClick = {
                controller.toggleFavorite()
                version++
            },
            onNavigate = onNavigate,
        )
        YesterdayCard(
            wore = controller.yesterdayWore,
            onConfirm = {
                controller.confirmYesterday(it)
                version++
            },
        )
    }
}

@Composable
private fun SwapButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(WenwenTokens.Size.primaryButtonHeight)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = "换一套搭配"
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = null,
                tint = if (enabled) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                "换一套",
                style = WenwenTokens.Typography.body,
                color = if (enabled) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SecondaryEntries(
    favorited: Boolean,
    onFavoriteClick: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        SecondaryEntry(
            iconRes = if (favorited) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            label = if (favorited) "已收藏" else "收藏搭配",
            description = if (favorited) "已收藏，点按取消收藏" else "收藏这套搭配",
            onClick = onFavoriteClick,
            modifier = Modifier.weight(1f),
        )
        SecondaryEntry(
            iconRes = R.drawable.ic_ruler,
            label = "尺码建议",
            description = "查看尺码建议",
            onClick = { onNavigate(WenwenRoute.SizeAdvice) },
            modifier = Modifier.weight(1f),
        )
        SecondaryEntry(
            iconRes = R.drawable.ic_share,
            label = "分享",
            description = "分享这套搭配",
            onClick = { onNavigate(WenwenRoute.Share) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SecondaryEntry(
    iconRes: Int,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .height(WenwenTokens.Size.secondaryButtonHeight)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            " $label",
            style = WenwenTokens.Typography.caption,
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun YesterdayCard(wore: Boolean?, onConfirm: (Boolean) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.pageBackground)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardSmall)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "昨天穿什么？",
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "昨天的通勤搭配，穿了吗？",
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (wore == null) {
            WenwenChip(label = "穿了", selected = false, onClick = { onConfirm(true) })
            WenwenChip(label = "没穿", selected = false, onClick = { onConfirm(false) })
        } else {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                if (wore) "已记录：昨天穿了" else "已记录：昨天没穿",
                style = WenwenTokens.Typography.caption,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun TryOnHero(
    outfit: TodayOutfit,
    pageLabel: String,
    liked: Boolean,
    swapping: Boolean,
    onFullscreenClick: () -> Unit,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.productCardBackground)
            .semantics {
                contentDescription = "AI 生成试穿效果，共 ${outfit.items.size} 件单品"
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawTryOnFigure(outfit) }
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface.copy(alpha = 0.92f))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                "AI 生成试穿效果",
                style = WenwenTokens.Typography.label,
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
        ) {
            CircleIconButton(
                iconRes = R.drawable.ic_expand,
                description = "全屏看试穿效果",
                onClick = onFullscreenClick,
            )
            CircleIconButton(
                iconRes = if (liked) R.drawable.ic_like_filled else R.drawable.ic_like, // D3 已补齐实心爱心
                description = if (liked) "已喜欢，点按取消喜欢" else "喜欢这套搭配",
                onClick = onLikeClick,
                tint = if (liked) colors.accentPink else null,
                filled = liked,
            )
        }
        HeroPill(
            text = outfit.sizeHint,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
        HeroPill(
            text = pageLabel,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
        )
        if (swapping) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = 0.94f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "正在换一套…",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun HeroPill(text: String, modifier: Modifier = Modifier) {
    val photo = WenwenTokens.lightColors
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.capsule)
            .background(photo.textPrimary.copy(alpha = 0.48f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.label,
            color = photo.onPrimaryButton,
            maxLines = 1,
        )
    }
}

@Composable
private fun TodayItemStrip(items: List<TodayItem>, onItemClick: (TodayItem) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onItemClick(item) }
                    .semantics {
                        role = Role.Button
                        contentDescription = "${item.name}，${item.detail}，可穿"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(colors.productCardBackground)
                        .then(
                            if (index == 0) {
                                Modifier.border(
                                    1.dp,
                                    colors.textPrimary,
                                    WenwenTokens.Radius.cardSmall,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawGarment(item.kind, garmentColor(item.colorTier))
                    }
                    if (index == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.primaryButton),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.onPrimaryButton,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TodayLoadingCard() {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
        Text(
            "正在为你搭配今天的衣服…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "天气和搭配一起准备，马上就好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun TodayEmptyGuide(state: TodayUiState.Empty, onImportClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            "先录常穿的衣服",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "常穿的录满 ${state.targetCount} 件，就能开始给你搭了。" +
                "现在已录 ${state.commonCount} 件。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground)
                .semantics {
                    contentDescription =
                        "常穿已录 ${state.commonCount} 件，共需 ${state.targetCount} 件"
                },
        ) {
            val fraction = (state.commonCount.toFloat() / state.targetCount).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentCamel),
            )
        }
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
    }
}

@Composable
private fun TodayErrorBanner(message: String, onRetry: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Filled.Info,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "推荐没更新成功",
                style = WenwenTokens.Typography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.label,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WenwenChip(label = "重试", selected = false, onClick = onRetry)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { TodayScreen(onNavigate = {}) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { TodayScreen(onNavigate = {}) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun TodayEmptyPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TodayScreen(onNavigate = {}, initialState = TodayUiState.Empty(commonCount = 12))
    }
}
