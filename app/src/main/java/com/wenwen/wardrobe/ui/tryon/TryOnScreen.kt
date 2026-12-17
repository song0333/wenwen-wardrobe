package com.wenwen.wardrobe.ui.tryon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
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
            // 本页按设计图量测：361dp 宽内容区约 335dp，左右边距 13dp（全局令牌 20dp 不动）
            .padding(horizontal = 13.dp)
            .padding(
                top = WenwenTokens.Spacing.pageMargin,
                bottom = WenwenTokens.Spacing.sectionGap,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                // 设计图量测（361dp 换算）：标题字高约 13.8dp、行高 17dp
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "AI 智能搭配 · 真实上身效果",
                // 设计图副题字高约 8.1dp、行高 12dp
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                ),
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
            // 设计图顶栏图标字形高约 13.4-14.2dp，18dp 图标盒的字形与之接近
            modifier = Modifier.size(18.dp),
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

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
            hasPersonalPhoto = state.hasPersonalPhoto,
            useDemoPhoto = isDemo && outfit.id == "demo-1",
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
            // 设计图本套搭配行与卡片间距量测对齐：行视觉高 28，上下间距补足
            Spacer(modifier = Modifier.height(13.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "本套搭配",
                    // 设计图本套搭配字高约 11.4dp
                    style = WenwenTokens.Typography.body.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    "  共 ${outfit.items.size} 件",
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                    ),
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .height(WenwenTokens.Spacing.minTouchTarget)
                        .offset(y = (-8).dp)
                        .clickable { onNavigate(WenwenRoute.ItemDetail) }
                        .semantics {
                            role = Role.Button
                            contentDescription = "查看搭配详情"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "查看详情",
                        style = WenwenTokens.Typography.caption.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                        ),
                        color = colors.textSecondary,
                    )
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            TryOnItemStrip(
                items = outfit.items,
                useDemoPhoto = isDemo && outfit.id == "demo-1",
                onItemClick = { onNavigate(WenwenRoute.ItemDetail) },
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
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
                    modifier = Modifier.weight(1f),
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
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                    ),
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

/** 分段控件三段：上身、分解、图层。设计图量测外框高约 32dp、选中胶囊约 26dp、字高约 11.4dp；触摸区透明扩到 44dp。 */
@Composable
private fun TryOnSegmented(mode: TryOnViewMode, onSelect: (TryOnViewMode) -> Unit) {
    val colors = LocalWenwenColors.current
    val isDark = colors == WenwenTokens.darkColors
    Box(
        modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TryOnViewMode.entries.forEach { entry ->
                val selected = entry == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(WenwenTokens.Spacing.minTouchTarget)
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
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
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            entry.label,
                            style = WenwenTokens.Typography.body.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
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
    hasPersonalPhoto: Boolean,
    useDemoPhoto: Boolean,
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
    val photo = WenwenTokens.lightColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (immersive) 0.62f else 0.73f)
            .shadow(
                elevation = 6.dp,
                shape = WenwenTokens.Radius.cardLarge,
                ambientColor = photo.accentCamel.copy(alpha = 0.35f),
                spotColor = photo.accentCamel.copy(alpha = 0.35f),
            )
            .clip(WenwenTokens.Radius.cardLarge)
            // 占位素材用柔和渐变托底，不冒充真人照片；照片区不随暗色变暗。
            // 先铺不透明底色再叠渐变，暗色下半透明色不会透出页面深底
            .background(colors.productCardBackground)
            .background(
                Brush.verticalGradient(
                    listOf(
                        photo.pageBackground.copy(alpha = 0.55f),
                        Color.Transparent,
                        photo.accentCamel.copy(alpha = 0.14f),
                    ),
                ),
            )
            .semantics {
                contentDescription = if (hasPersonalPhoto) {
                    "$modeDescription，共 ${outfit.items.size} 件单品"
                } else {
                    "$modeDescription，共 ${outfit.items.size} 件单品。" +
                        "默认模特图，可上传本人照片，可选"
                }
            },
    ) {
        // 人物脚下柔和投影，压住占位图示的硬边；真人演示图不用
        if (!useDemoPhoto) Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 150.dp, height = 20.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(
                    Brush.radialGradient(
                        listOf(
                            photo.textPrimary.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        when (mode) {
            TryOnViewMode.ON_BODY -> if (useDemoPhoto) {
                // 演示真人试穿图，AI 生成，只对应 demo-1 这一套，带演示标签
                Image(
                    painter = painterResource(R.drawable.demo_tryon_hero),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTryOnFigure(outfit)
                }
            }
            TryOnViewMode.EXPLODED -> ExplodedView(
                items = outfit.items,
                useDemoPhoto = useDemoPhoto,
            )
            TryOnViewMode.LAYERS -> LayersView(
                items = outfit.items,
                useDemoPhoto = useDemoPhoto,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 7.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    // 设计图 AI 徽章高约 20dp、字高约 8.5dp、图标约 9.4dp
                    .height(20.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(10.dp),
                )
                Text(
                    when (mode) {
                        TryOnViewMode.ON_BODY -> "AI 生成试穿效果"
                        TryOnViewMode.EXPLODED -> "单品分解"
                        TryOnViewMode.LAYERS -> "穿搭图层"
                    },
                    style = WenwenTokens.Typography.label.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
            if (isDemo) {
                // 演示标签保留但更小更淡，不抢 AI 角标
                Box(
                    modifier = Modifier
                        .clip(WenwenTokens.Radius.capsule)
                        .background(photo.accentPink.copy(alpha = 0.40f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .semantics { contentDescription = "演示数据" },
                ) {
                    Text(
                        "演示",
                        style = WenwenTokens.Typography.label.copy(
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp,
                        ),
                        color = photo.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (mode == TryOnViewMode.ON_BODY) Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy((-9).dp),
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
                        style = WenwenTokens.Typography.caption.copy(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                        ),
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
private fun ExplodedView(items: List<TodayItem>, useDemoPhoto: Boolean) {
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
            ExplodedCell(item = items[0], index = 0, useDemoPhoto = useDemoPhoto, modifier = Modifier.weight(1.1f).fillMaxHeight())
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExplodedCell(item = items[1], index = 1, useDemoPhoto = useDemoPhoto, modifier = Modifier.weight(1f).fillMaxWidth())
                ExplodedCell(item = items[2], index = 2, useDemoPhoto = useDemoPhoto, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExplodedCell(item = items[3], index = 3, useDemoPhoto = useDemoPhoto, modifier = Modifier.weight(1f).fillMaxHeight())
            ExplodedCell(item = items[4], index = 4, useDemoPhoto = useDemoPhoto, modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun ExplodedCell(
    item: TodayItem,
    index: Int,
    useDemoPhoto: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .shadow(2.dp, WenwenTokens.Radius.cardSmall)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(
                Brush.verticalGradient(
                    listOf(
                        WenwenTokens.lightColors.pageBackground.copy(alpha = 0.92f),
                        WenwenTokens.lightColors.productCardBackground.copy(alpha = 0.85f),
                    ),
                ),
            )
            .semantics { contentDescription = "${item.name}，${item.detail}" },
    ) {
        if (useDemoPhoto) {
            Image(
                painter = painterResource(demoItemRes(index)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(bottom = 22.dp),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(bottom = 22.dp)) {
                drawGarment(item.kind, garmentColor(item.colorTier))
            }
        }
        Text(
            item.name,
            style = WenwenTokens.Typography.label.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
            ),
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
private fun LayersView(items: List<TodayItem>, useDemoPhoto: Boolean) {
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
                index = index,
                useDemoPhoto = useDemoPhoto,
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
    index: Int,
    useDemoPhoto: Boolean,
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
                style = WenwenTokens.Typography.label.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                ),
                color = colors.onPrimaryButton,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .shadow(2.dp, WenwenTokens.Radius.cardSmall)
                .clip(WenwenTokens.Radius.cardSmall)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            WenwenTokens.lightColors.pageBackground.copy(alpha = 0.92f),
                            WenwenTokens.lightColors.productCardBackground.copy(alpha = 0.85f),
                        ),
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { contentDescription = "$layerName，${item.name}，${item.detail}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (useDemoPhoto) {
                Image(
                    painter = painterResource(demoItemRes(index)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(WenwenTokens.Radius.cardSmall),
                )
            } else {
                Canvas(modifier = Modifier.size(44.dp)) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
            }
            Column {
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = WenwenTokens.lightColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                    ),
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
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                message,
                style = WenwenTokens.Typography.label.copy(
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                ),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        WenwenChip(label = "重试", selected = false, onClick = onRetry)
    }
}

/** 圆形图标按钮：设计图量测视觉直径约 26dp、图标字形约 12.6dp；可点区域透明扩到 44dp。 */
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
            .size(WenwenTokens.Spacing.minTouchTarget)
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
                .size(26.dp)
                .shadow(3.dp, WenwenTokens.Radius.capsule)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface.copy(alpha = 0.92f))
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint ?: colors.textPrimary,
                modifier = Modifier.size(16.dp),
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
            .background(photo.textPrimary.copy(alpha = 0.42f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            style = WenwenTokens.Typography.label.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
            ),
            color = photo.onPrimaryButton,
            maxLines = 1,
        )
    }
}

/** 单品横条：设计图量测卡高约 76dp、卡宽约 63dp、间距约 7dp，单品名字高约 8.9dp、详情约 7.7dp。第一件带选中描边和对勾。 */
@Composable
private fun TryOnItemStrip(
    items: List<TodayItem>,
    useDemoPhoto: Boolean,
    onItemClick: (TodayItem) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .shadow(2.dp, WenwenTokens.Radius.cardSmall)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(colors.productCardBackground)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    WenwenTokens.lightColors.pageBackground
                                        .copy(alpha = 0.5f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .border(
                            1.dp,
                            if (index == 0) {
                                colors.textPrimary
                            } else {
                                colors.iconBackground
                            },
                            WenwenTokens.Radius.cardSmall,
                        ),
                ) {
                    if (useDemoPhoto) {
                        Image(
                            painter = painterResource(demoItemRes(index)),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            drawGarment(item.kind, garmentColor(item.colorTier))
                        }
                    }
                    if (index == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(14.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.primaryButton),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.onPrimaryButton,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption.copy(
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 演示单品图，只对应 demo-1 五件，顺序和单品横条一致。 */
private fun demoItemRes(index: Int): Int = when (index) {
    0 -> R.drawable.demo_item_coat
    1 -> R.drawable.demo_item_top
    2 -> R.drawable.demo_item_bottom
    3 -> R.drawable.demo_item_shoes
    else -> R.drawable.demo_item_bag
}

/** 就穿这套主按钮。设计图量测双按钮视觉高约 38dp、等宽、字高约 11.4dp；触摸区透明扩到 44dp。确认后变已确认。 */
@Composable
private fun ConfirmButton(
    confirmed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.height(WenwenTokens.Spacing.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .shadow(4.dp, WenwenTokens.Radius.capsule)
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
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                if (confirmed) "已确认，就穿这套" else "就穿这套",
                style = WenwenTokens.Typography.body.copy(
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onPrimaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!confirmed) {
                Text(
                    "→",
                    style = WenwenTokens.Typography.body.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                    ),
                    color = colors.onPrimaryButton,
                    maxLines = 1,
                )
            }
        }
    }
    }
}

/** 换一套次按钮。与主按钮等宽，视觉高约 38dp，触摸区透明扩到 44dp。 */
@Composable
private fun SwapButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.height(WenwenTokens.Spacing.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.surface)
            .border(1.dp, colors.textSecondary.copy(alpha = 0.35f), WenwenTokens.Radius.capsule)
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
                modifier = Modifier.size(16.dp),
            )
            Text(
                "换一套",
                style = WenwenTokens.Typography.body.copy(
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                ),
                color = if (enabled) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
            )
        }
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
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.textPrimary,
            // 设计图次级入口图标高约 11dp、字高约 8.5dp
            modifier = Modifier.size(16.dp),
        )
        Text(
            " $label",
            style = WenwenTokens.Typography.caption.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
            ),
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
