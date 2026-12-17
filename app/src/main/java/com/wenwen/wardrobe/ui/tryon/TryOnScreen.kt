package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenEmptyState
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.drawTryOnFigure
import com.wenwen.wardrobe.ui.today.garmentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 04 试穿页，全 App 的风格锚点。对齐 visual-baseline/v0.1.0 试穿页亮暗基准图：
 * 居中标题、分段控件上身分解图层、真人大图、5 件单品横条、
 * 就穿这套和换一套双按钮、收藏尺码分享次级入口。无底部导航。
 * 分段切换只换大图区，单品横条不变；真人试穿只在定版时生成，
 * 生成中保留旧图和进度文案，失败保留分解视图加重试。演示数据带演示标签。
 */
@Composable
fun TryOnScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    initialState: TryOnUiState = TryOnUiState.Content(demoTodayOutfits),
    isDemo: Boolean = true,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(
                top = WenwenTokens.Spacing.pageMargin,
                bottom = WenwenTokens.Spacing.sectionGap,
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        TryOnHeader(onBack = onBack, onNavigate = onNavigate)
        when (val state = initialState) {
            TryOnUiState.Empty -> WenwenEmptyState(
                title = "还没有可以试穿的搭配",
                message = "先去搭配页选几件衣服，定版后就能看上身效果。",
                actionLabel = "去搭配看看",
                onAction = { onNavigate(WenwenRoute.Match) },
            )
            is TryOnUiState.Content -> TryOnContent(
                state = state,
                isDemo = isDemo,
                onNavigate = onNavigate,
            )
        }
    }
}

@Composable
private fun TryOnHeader(onBack: () -> Unit, onNavigate: (WenwenRoute) -> Unit) {
    val colors = LocalWenwenColors.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            description = "返回",
            onClick = onBack,
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "虚拟试穿",
                style = WenwenTokens.Typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "AI 智能搭配 · 真实上身效果",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HeaderIconButton(
            icon = Icons.Filled.IosShare,
            description = "分享这套搭配",
            onClick = { onNavigate(WenwenRoute.Share) },
        )
        Box {
            HeaderIconButton(
                icon = Icons.Filled.MoreVert,
                description = "更多操作",
                onClick = { menuOpen = true },
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("收藏搭配") },
                    onClick = {
                        menuOpen = false
                        onNavigate(WenwenRoute.Favorites)
                    },
                )
                DropdownMenuItem(
                    text = { Text("尺码建议") },
                    onClick = {
                        menuOpen = false
                        onNavigate(WenwenRoute.SizeAdvice)
                    },
                )
                DropdownMenuItem(
                    text = { Text("分享") },
                    onClick = {
                        menuOpen = false
                        onNavigate(WenwenRoute.Share)
                    },
                )
            }
        }
    }
}

/** 顶部栏图标按钮：视觉无底，触摸目标 44dp。 */
@Composable
private fun HeaderIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .size(WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.capsule)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Size.iconGrid),
        )
    }
}

@Composable
private fun TryOnContent(
    state: TryOnUiState.Content,
    isDemo: Boolean,
    onNavigate: (WenwenRoute) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(state) {
        TryOnController(state.outfits, state.initialMode, state.initialGeneration)
    }
    var version by remember(state) { mutableIntStateOf(0) }
    var swapping by remember(state) { mutableStateOf(false) }
    var immersive by remember(state) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    @Suppress("UNUSED_EXPRESSION")
    version
    val outfit = controller.current
    val generation = controller.generation

    Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
        if (!immersive) {
            TryOnSegmented(
                mode = controller.mode,
                onSelect = {
                    controller.selectMode(it)
                    version++
                },
            )
        }
        TryOnHero(
            outfit = outfit,
            mode = controller.mode,
            generation = generation,
            pageLabel = controller.pageLabel,
            liked = controller.liked,
            immersive = immersive,
            isDemo = isDemo,
            onFullscreenClick = { immersive = !immersive },
            onLikeClick = {
                controller.toggleLike()
                version++
            },
            onCancelGeneration = {
                controller.cancelGeneration()
                version++
            },
        )
        if (!state.hasPersonalPhoto && !immersive) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    "默认模特图，可上传本人照片（可选）",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (generation is TryOnGenerationState.Failed && !immersive) {
            GenerationFailedBanner(
                message = generation.message,
                onRetry = {
                    controller.retryGeneration()
                    version++
                    scope.launch {
                        delay(WenwenTokens.Motion.sparkleLoop.toLong())
                        controller.completeGeneration()
                        version++
                    }
                },
            )
        }
        if (!immersive) {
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
                        .clickable { onNavigate(WenwenRoute.ItemDetail) }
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
            TryOnItemStrip(
                items = outfit.items,
                onItemClick = { onNavigate(WenwenRoute.ItemDetail) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfirmButton(
                    confirmed = controller.confirmed,
                    enabled = !controller.confirmed && !swapping && !controller.isGenerating,
                    onClick = {
                        controller.confirm()
                        version++
                        if (controller.isGenerating) {
                            scope.launch {
                                delay(WenwenTokens.Motion.sparkleLoop.toLong())
                                controller.completeGeneration()
                                version++
                            }
                        }
                    },
                    modifier = Modifier.weight(1.5f),
                )
                SwapButton(
                    enabled = controller.canSwap && !swapping &&
                        !controller.isGenerating && controller.outfitCount > 1,
                    onClick = {
                        if (controller.currentIndexIsLast()) {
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
                controller.confirmed && controller.isGenerating ->
                    "已定版，正在生成上身效果…"
                controller.confirmed -> "已记录今天穿这套，明天再给你搭新的。"
                controller.swapExhausted -> "就这几套了，选一套喜欢的吧。"
                controller.mode == TryOnViewMode.EXPLODED &&
                    generation is TryOnGenerationState.Ready ->
                    "先看分解，点就穿这套定版后生成上身效果。"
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
        }
    }
}

/** 是否已换到最后一套。换完只提示，不再走换一套过渡。 */
private fun TryOnController.currentIndexIsLast(): Boolean =
    pageLabel.substringBefore(" /").toInt() >= outfitCount

/** 分段控件三段：上身、分解、图层。高 40，可点区补足，选中带底色加粗。 */
@Composable
private fun TryOnSegmented(mode: TryOnViewMode, onSelect: (TryOnViewMode) -> Unit) {
    val colors = LocalWenwenColors.current
    val isDark = colors == WenwenTokens.darkColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TryOnViewMode.entries.forEach { entry ->
            val selected = entry == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(WenwenTokens.Size.segmentedHeight)
                    .then(
                        if (selected && !isDark) {
                            Modifier.shadow(2.dp, WenwenTokens.Radius.capsule)
                        } else {
                            Modifier
                        },
                    )
                    .clip(WenwenTokens.Radius.capsule)
                    .background(
                        when {
                            !selected -> Color.Transparent
                            isDark -> colors.primaryButton
                            else -> colors.pageBackground
                        },
                    )
                    .clickable { onSelect(entry) }
                    .semantics {
                        role = Role.Button
                        this.selected = selected
                        contentDescription = if (selected) {
                            "${entry.label}，已选中"
                        } else {
                            entry.label
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    entry.label,
                    style = WenwenTokens.Typography.body.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = when {
                        selected && isDark -> colors.onPrimaryButton
                        selected -> colors.textPrimary
                        else -> colors.textSecondary
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/** 大图区。三段共用同一块区域，切换只换这里，单品横条不变。 */
@Composable
private fun TryOnHero(
    outfit: TodayOutfit,
    mode: TryOnViewMode,
    generation: TryOnGenerationState,
    pageLabel: String,
    liked: Boolean,
    immersive: Boolean,
    isDemo: Boolean,
    onFullscreenClick: () -> Unit,
    onLikeClick: () -> Unit,
    onCancelGeneration: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val modeDescription = when (mode) {
        TryOnViewMode.ON_BODY -> "AI 生成试穿效果"
        TryOnViewMode.EXPLODED -> "单品分解平铺"
        TryOnViewMode.LAYERS -> "穿搭图层"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (immersive) 0.62f else 0.75f)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.productCardBackground)
            .semantics {
                contentDescription = "$modeDescription，共 ${outfit.items.size} 件单品"
            },
    ) {
        when (mode) {
            TryOnViewMode.ON_BODY -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawTryOnFigure(outfit)
            }
            TryOnViewMode.EXPLODED -> ExplodedView(items = outfit.items)
            TryOnViewMode.LAYERS -> LayersView(items = outfit.items)
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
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
                    when (mode) {
                        TryOnViewMode.ON_BODY -> "AI 生成试穿效果"
                        TryOnViewMode.EXPLODED -> "单品分解"
                        TryOnViewMode.LAYERS -> "穿搭图层"
                    },
                    style = WenwenTokens.Typography.label,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            if (isDemo) {
                Box(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface.copy(alpha = 0.92f))
                        .padding(2.dp),
                ) {
                    DemoBadge()
                }
            }
        }
        if (mode == TryOnViewMode.ON_BODY) Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
        ) {
            CircleIconButton(
                icon = if (immersive) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                description = if (immersive) "退出全屏" else "全屏看试穿效果",
                onClick = onFullscreenClick,
            )
            CircleIconButton(
                icon = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                description = if (liked) "已喜欢，点按取消喜欢" else "喜欢这套搭配",
                onClick = onLikeClick,
                tint = if (liked) colors.accentPink else null,
                filled = liked,
            )
        }
        if (mode == TryOnViewMode.ON_BODY) {
            HeroPill(
                text = outfit.sizeHint,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
        if (mode == TryOnViewMode.ON_BODY) {
            HeroPill(
                text = pageLabel,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            )
        }
        if (generation is TryOnGenerationState.Generating) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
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
                        if (generation.showSlowHint) {
                            "还在生成，稍等一下…"
                        } else {
                            "正在生成上身效果…"
                        },
                        style = WenwenTokens.Typography.caption,
                        color = colors.textPrimary,
                    )
                }
                WenwenChip(label = "取消生成", selected = false, onClick = onCancelGeneration)
            }
        }
    }
}

/** 分解视图：5 件单品平铺，大衣占左大格，其余四件分格，带单品名。 */
@Composable
private fun ExplodedView(items: List<TodayItem>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 52.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1.6f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExplodedCell(item = items[0], modifier = Modifier.weight(1.1f).fillMaxHeight())
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExplodedCell(item = items[1], modifier = Modifier.weight(1f).fillMaxWidth())
                ExplodedCell(item = items[2], modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExplodedCell(item = items[3], modifier = Modifier.weight(1f).fillMaxHeight())
            ExplodedCell(item = items[4], modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun ExplodedCell(item: TodayItem, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .clip(WenwenTokens.Radius.cardSmall)
            .background(WenwenTokens.lightColors.pageBackground.copy(alpha = 0.72f))
            .semantics { contentDescription = "${item.name}，${item.detail}" },
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(bottom = 22.dp)) {
            drawGarment(item.kind, garmentColor(item.colorTier))
        }
        Text(
            item.name,
            style = WenwenTokens.Typography.label,
            color = WenwenTokens.lightColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 5.dp),
        )
    }
}

/** 图层视图：从外到内逐层排开，层名加单品名，看清穿搭层次。 */
@Composable
private fun LayersView(items: List<TodayItem>) {
    val layerNames = listOf("外层", "内搭", "下装", "鞋履", "配饰")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 52.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item ->
            LayerRow(
                layerName = layerNames.getOrElse(index) { "单品" },
                item = item,
                offsetDp = if (index % 2 == 0) 0 else 18,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LayerRow(
    layerName: String,
    item: TodayItem,
    offsetDp: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .offset(x = offsetDp.dp)
            .padding(end = offsetDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.primaryButton)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                layerName,
                style = WenwenTokens.Typography.label,
                color = colors.onPrimaryButton,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(WenwenTokens.Radius.cardSmall)
                .background(WenwenTokens.lightColors.pageBackground.copy(alpha = 0.72f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { contentDescription = "$layerName，${item.name}，${item.detail}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(modifier = Modifier.size(44.dp)) {
                drawGarment(item.kind, garmentColor(item.colorTier))
            }
            Column {
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = WenwenTokens.lightColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label,
                    color = WenwenTokens.lightColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 生成失败提示条。保留分解视图，点重试重新生成。 */
@Composable
private fun GenerationFailedBanner(message: String, onRetry: () -> Unit) {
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
                "试穿图没生成成功",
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
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        WenwenChip(label = "重试", selected = false, onClick = onRetry)
    }
}

/** 圆形图标按钮：视觉直径 36，可点区域补到 48。 */
@Composable
private fun CircleIconButton(
    icon: ImageVector,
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
                .background(colors.surface.copy(alpha = 0.92f))
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint ?: colors.textPrimary,
                modifier = Modifier.size(20.dp),
            )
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

/** 单品横条，和今日页同规格：5 件均分，图高 72，第一件带选中描边和对勾。 */
@Composable
private fun TryOnItemStrip(items: List<TodayItem>, onItemClick: (TodayItem) -> Unit) {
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

/** 就穿这套主按钮。双按钮高 52，主按钮占约六成宽，确认后变已确认。 */
@Composable
private fun ConfirmButton(
    confirmed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton.copy(alpha = if (enabled || confirmed) 1f else 0.4f))
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = if (confirmed) "已确认，今天就穿这套" else "就穿这套"
                if (confirmed) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (confirmed) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                if (confirmed) "已确认，就穿这套" else "就穿这套",
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!confirmed) {
                Text(
                    "→",
                    style = WenwenTokens.Typography.body,
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 换一套次按钮。双按钮高 52，占约四成宽。 */
@Composable
private fun SwapButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .height(52.dp)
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
            icon = if (favorited) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            label = if (favorited) "已收藏" else "收藏搭配",
            description = if (favorited) "已收藏，点按取消收藏" else "收藏这套搭配",
            onClick = onFavoriteClick,
            modifier = Modifier.weight(1f),
        )
        SecondaryEntry(
            icon = Icons.Filled.Straighten,
            label = "尺码建议",
            description = "查看尺码建议",
            onClick = { onNavigate(WenwenRoute.SizeAdvice) },
            modifier = Modifier.weight(1f),
        )
        SecondaryEntry(
            icon = Icons.Filled.IosShare,
            label = "分享",
            description = "分享这套搭配",
            onClick = { onNavigate(WenwenRoute.Share) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SecondaryEntry(
    icon: ImageVector,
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
            icon,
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

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun TryOnLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TryOnScreen(onBack = {}, onNavigate = {})
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun TryOnDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TryOnScreen(onBack = {}, onNavigate = {})
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun TryOnExplodedPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits,
                initialMode = TryOnViewMode.EXPLODED,
            ),
        )
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun TryOnLayersPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        TryOnScreen(
            onBack = {},
            onNavigate = {},
            initialState = TryOnUiState.Content(
                demoTodayOutfits,
                initialMode = TryOnViewMode.LAYERS,
            ),
        )
    }
}
