package com.wenwen.wardrobe.ui.shuffle

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.drawTryOnFigure
import com.wenwen.wardrobe.ui.today.garmentColor
import kotlinx.coroutines.launch

/**
 * 05 洗牌页。对齐 visual-baseline/v0.1.0 洗牌页亮暗基准图：
 * 居中标题、真人卡、5 件单品横条、跳过喜欢锁定三个圆形按钮、底栏。
 * 左滑跳过、右滑喜欢，跟手旋转不超 8 度，滑过三成确认，下一张在下方预加载露出。
 * 锁定单品在后续洗牌里保留，其余继续换。数据先演示并带演示标签。
 * 减少动效时关掉拖动位移，改按钮切换。所有滑动都有按钮替代。
 */
@Composable
fun ShuffleScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    initialState: ShuffleUiState = ShuffleUiState.Content(demoShuffleOutfits),
    isDemo: Boolean = true,
    initialFinished: Boolean = false,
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
                bottom = WenwenTokens.BottomBar.contentBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        ShuffleHeader(onBack = onBack, isDemo = isDemo)
        when (val state = initialState) {
            ShuffleUiState.Loading -> ShuffleLoadingCard()
            is ShuffleUiState.Empty -> ShuffleEmptyCard(
                wearableCount = state.wearableCount,
                onImportClick = { onNavigate(WenwenRoute.Import) },
                onWardrobeClick = { onNavigate(WenwenRoute.Wardrobe) },
            )
            is ShuffleUiState.Content -> ShuffleDeck(
                outfits = state.outfits,
                initialFinished = initialFinished,
                onNavigate = onNavigate,
            )
        }
    }
}

@Composable
private fun ShuffleHeader(onBack: () -> Unit, isDemo: Boolean) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable { onBack() }
                .semantics {
                    role = Role.Button
                    contentDescription = "返回"
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Size.iconGrid),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "洗牌搭配",
                style = WenwenTokens.Typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "滑动发现新组合",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isDemo) DemoBadge()
        }
    }
}

@Composable
private fun ShuffleDeck(
    outfits: List<TodayOutfit>,
    initialFinished: Boolean,
    onNavigate: (WenwenRoute) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val controller = remember(outfits, initialFinished) {
        ShuffleController(outfits).also { deck ->
            if (initialFinished) {
                while (!deck.finished) deck.skip()
            }
        }
    }
    var version by remember(outfits, initialFinished) { mutableIntStateOf(0) }
    var notice by remember(outfits, initialFinished) { mutableStateOf<String?>(null) }
    var animating by remember(outfits, initialFinished) { mutableStateOf(false) }
    var cardWidthPx by remember { mutableIntStateOf(0) }
    val offsetX = remember(outfits, initialFinished) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    @Suppress("UNUSED_EXPRESSION")
    version

    fun applyDecision(decision: SwipeDecision) {
        when (decision) {
            SwipeDecision.SKIP -> {
                controller.skip()
                notice = if (controller.showLockHint) {
                    "跳过好几套了，可以锁定一件喜欢的再洗。"
                } else {
                    null
                }
            }
            SwipeDecision.LIKE -> {
                controller.like()
                notice = "已存到喜欢，共 ${controller.likedOutfits.size} 套。"
            }
            SwipeDecision.NONE -> Unit
        }
        version++
    }

    fun advance(decision: SwipeDecision) {
        if (animating || controller.finished || decision == SwipeDecision.NONE) return
        if (reducedMotion || cardWidthPx <= 0) {
            applyDecision(decision)
            return
        }
        animating = true
        scope.launch {
            val target = if (decision == SwipeDecision.LIKE) {
                cardWidthPx * 1.2f
            } else {
                -cardWidthPx * 1.2f
            }
            offsetX.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = WenwenTokens.Motion.durationFeedback,
                    easing = WenwenTokens.Motion.easingStandard,
                ),
            )
            applyDecision(decision)
            offsetX.snapTo(0f)
            animating = false
        }
    }

    if (controller.finished) {
        ShuffleFinishedCard(
            likedCount = controller.likedOutfits.size,
            skippedCount = controller.skippedCount,
            onRestart = {
                controller.restart()
                notice = null
                version++
            },
            onLikesClick = { onNavigate(WenwenRoute.Likes) },
        )
        return
    }

    val outfit = controller.current
    Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (controller.next != null) {
                // 下一张预加载露出下沿，滑走当前张时从下方补上
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 10.dp)
                        .alpha(0.55f)
                        .clip(WenwenTokens.Radius.cardLarge)
                        .background(colors.surface),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { cardWidthPx = it.width }
                    .graphicsLayer {
                        translationX = if (reducedMotion) 0f else offsetX.value
                        rotationZ = if (reducedMotion) {
                            0f
                        } else {
                            swipeRotationDegrees(offsetX.value, cardWidthPx.toFloat())
                        }
                    }
                    .clip(WenwenTokens.Radius.cardLarge)
                    .background(colors.surface)
                    .pointerInput(reducedMotion, controller.currentIndex) {
                        if (!reducedMotion) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val decision = swipeDecision(
                                        offsetX.value,
                                        cardWidthPx.toFloat(),
                                    )
                                    if (decision == SwipeDecision.NONE) {
                                        scope.launch {
                                            offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(
                                                    durationMillis =
                                                        WenwenTokens.Motion.durationFeedback,
                                                    easing = WenwenTokens.Motion.easingStandard,
                                                ),
                                            )
                                        }
                                    } else {
                                        advance(decision)
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { offsetX.animateTo(0f) }
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                if (!animating) {
                                    scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                                }
                            }
                        }
                    }
                    .padding(WenwenTokens.Spacing.cardGap),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            ) {
                ShuffleHero(
                    outfit = outfit,
                    pageLabel = controller.pageLabel,
                    liked = controller.currentLiked,
                    onLikeClick = {
                        val saved = controller.toggleSaveCurrent()
                        notice = if (saved) {
                            "已存到喜欢，共 ${controller.likedOutfits.size} 套。"
                        } else {
                            "已从喜欢里拿掉这一套。"
                        }
                        version++
                    },
                )
                ShuffleItemStrip(
                    items = outfit.items,
                    selectedSlot = controller.selectedSlot,
                    lockedSlots = controller.lockedSlots,
                    onItemClick = { slot ->
                        controller.selectSlot(slot)
                        version++
                    },
                )
            }
        }
        Text(
            notice ?: outfit.reason,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        val selectedItem = outfit.items[controller.selectedSlot]
        val selectedLocked = controller.isLocked(controller.selectedSlot)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            ShuffleActionButton(
                icon = Icons.Filled.Close,
                label = "跳过",
                description = "跳过这套",
                diameter = 52,
                container = colors.iconBackground,
                content = colors.textPrimary,
                onClick = { advance(SwipeDecision.SKIP) },
            )
            ShuffleActionButton(
                icon = Icons.Filled.Favorite,
                label = "喜欢",
                description = "喜欢这套搭配，存下来并看下一套",
                diameter = 64,
                container = colors.primaryButton,
                content = colors.onPrimaryButton,
                onClick = { advance(SwipeDecision.LIKE) },
            )
            ShuffleActionButton(
                icon = if (selectedLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                label = if (selectedLocked) "已锁定" else "锁定单品",
                description = if (selectedLocked) {
                    "已锁定${selectedItem.name}，点按取消"
                } else {
                    "锁定这件单品：${selectedItem.name}"
                },
                diameter = 52,
                container = if (selectedLocked) colors.primaryButton else colors.pageBackground,
                content = if (selectedLocked) colors.onPrimaryButton else colors.textPrimary,
                bordered = !selectedLocked,
                selected = selectedLocked,
                onClick = {
                    val locked = controller.toggleLockSelected()
                    notice = if (locked) {
                        "已锁定${selectedItem.name}，洗牌时保留它，其余继续换。"
                    } else {
                        "已取消锁定${selectedItem.name}。"
                    }
                    version++
                },
            )
        }
        Text(
            "左滑跳过 · 右滑喜欢",
            style = WenwenTokens.Typography.label,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ShuffleHero(
    outfit: TodayOutfit,
    pageLabel: String,
    liked: Boolean,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.8f)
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
                "AI 试穿效果",
                style = WenwenTokens.Typography.label,
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(48.dp)
                .clickable { onLikeClick() }
                .semantics {
                    role = Role.Button
                    selected = liked
                    contentDescription = if (liked) {
                        "已喜欢，点按取消喜欢"
                    } else {
                        "喜欢这套搭配"
                    }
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
                    if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = if (liked) colors.accentPink else colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(WenwenTokens.lightColors.textPrimary.copy(alpha = 0.48f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                pageLabel,
                style = WenwenTokens.Typography.label,
                color = WenwenTokens.lightColors.onPrimaryButton,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ShuffleItemStrip(
    items: List<TodayItem>,
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { slot, item ->
            val locked = slot in lockedSlots
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onItemClick(slot) }
                    .semantics {
                        role = Role.Button
                        selected = slot == selectedSlot
                        contentDescription = buildString {
                            append("${item.name}，${item.detail}，可穿")
                            if (locked) append("，已锁定")
                            if (slot == selectedSlot) append("，已选中")
                        }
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
                            if (slot == selectedSlot) {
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
                    if (locked) {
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
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = colors.onPrimaryButton,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption.copy(
                        fontWeight = if (slot == selectedSlot) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (locked) "已锁定" else item.detail,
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
private fun ShuffleActionButton(
    icon: ImageVector,
    label: String,
    description: String,
    diameter: Int,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    bordered: Boolean = false,
    selected: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(diameter.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(container)
                .then(
                    if (bordered) {
                        Modifier.border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                    } else {
                        Modifier
                    },
                )
                .clickable { onClick() }
                .semantics {
                    role = Role.Button
                    this.selected = selected
                    contentDescription = description
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(if (diameter >= 64) 28.dp else 24.dp),
            )
        }
        Text(
            label,
            style = WenwenTokens.Typography.caption.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ShuffleLoadingCard() {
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
        CircularProgressIndicator(
            color = colors.textPrimary,
            modifier = Modifier.size(WenwenTokens.Size.iconGrid),
        )
        Text(
            "正在洗牌…",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "下一张已经在准备了，马上就好。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun ShuffleEmptyCard(
    wearableCount: Int,
    onImportClick: () -> Unit,
    onWardrobeClick: () -> Unit,
) {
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
            "可穿的衣服还不够凑一套",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
        )
        Text(
            "现在可穿的有 $wearableCount 件。先录几件常穿的，" +
                "或把洗衣中的改回可穿，就能开始洗牌。",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        WenwenPrimaryButton(text = "去录入衣服", onClick = onImportClick)
        WenwenSecondaryButton(text = "去衣橱看看", onClick = onWardrobeClick)
    }
}

@Composable
private fun ShuffleFinishedCard(
    likedCount: Int,
    skippedCount: Int,
    onRestart: () -> Unit,
    onLikesClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface)
            .padding(WenwenTokens.Spacing.pageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            "这一轮看完了",
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            if (likedCount > 0) {
                "喜欢了 $likedCount 套，跳过了 $skippedCount 套。喜欢的都存好了。"
            } else {
                "跳过了 $skippedCount 套。可以锁定一件再洗，组合会不一样。"
            },
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        WenwenPrimaryButton(text = "重新洗牌", onClick = onRestart)
        WenwenSecondaryButton(text = "看看喜欢的", onClick = onLikesClick)
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun ShuffleLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ShuffleScreen(onBack = {}, onNavigate = {})
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun ShuffleDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        ShuffleScreen(onBack = {}, onNavigate = {})
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ShuffleFinishedPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ShuffleScreen(onBack = {}, onNavigate = {}, initialFinished = true)
    }
}
