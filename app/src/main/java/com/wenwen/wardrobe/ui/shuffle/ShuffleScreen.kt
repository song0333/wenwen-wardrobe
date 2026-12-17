package com.wenwen.wardrobe.ui.shuffle

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import kotlinx.coroutines.launch

/**
 * 05 洗牌页。对齐 visual-baseline/v0.1.0 洗牌页亮暗基准图：
 * 居中标题、真人卡含卡内下方 5 件单品、跳过喜欢锁定三个圆形按钮、悬浮底栏。
 * 左滑跳过、右滑喜欢，跟手旋转不超 8 度，滑过三成确认，下一张在下方预加载露出。
 * 锁定单品在后续洗牌里保留，其余继续换。数据先演示并带演示标签。
 * 第一套演示搭配有生成素材：真人图和五件单品图入仓在 drawable-nodpi，
 * 文件名带 demo 前缀，只在演示模式显示。其余五套暂无素材，保留图示占位。
 * 真数据接线后删演示素材和本页映射，照片走数据层三档 WebP。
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
            // 本页边距按设计图量测取 16，单品卡宽才够 57；其余页仍用 20 令牌
            .padding(horizontal = 16.dp)
            .padding(
                top = 2.dp,
                bottom = WenwenTokens.BottomBar.contentBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                isDemo = isDemo,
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
            contentAlignment = Alignment.CenterStart,
        ) {
            // 图标集 back.svg（设计图是 chevron，图标集无 chevron-left，待确认）
            Icon(
                painterResource(R.drawable.ic_back),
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
                // 设计图标题字形高约 14，取正文档 15 衬线，行高 18
                style = WenwenTokens.Typography.body.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                "滑动发现新组合",
                // 设计图副题字形高约 8，五档里取最小的 11 档，行高 14
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isDemo) {
                // 演示标签小而淡，不和标题抢视觉；文字仍在，不只靠颜色
                Box(
                    modifier = Modifier
                        .alpha(0.55f)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink.copy(alpha = 0.22f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .semantics { contentDescription = "演示数据" },
                ) {
                    Text(
                        "演示",
                        style = WenwenTokens.Typography.label,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShuffleDeck(
    outfits: List<TodayOutfit>,
    initialFinished: Boolean,
    isDemo: Boolean,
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
            Box(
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
                    },
            ) {
                ShuffleCard(
                    outfit = outfit,
                    isDemo = isDemo,
                    selectedSlot = controller.selectedSlot,
                    lockedSlots = controller.lockedSlots,
                    onItemClick = { slot ->
                        controller.selectSlot(slot)
                        version++
                    },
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
            }
        }
        val selectedItem = outfit.items[controller.selectedSlot]
        val selectedLocked = controller.isLocked(controller.selectedSlot)
        Row(
            // 内缩后三圆中心对齐设计图 98/180/261
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            ShuffleActionButton(
                icon = { tint ->
                    Icon(painterResource(R.drawable.ic_skip), null, tint = tint,
                        modifier = Modifier.size(22.dp))
                },
                label = "跳过",
                description = "跳过这套",
                diameter = 42,
                container = colors.iconBackground,
                content = colors.textPrimary,
                onClick = { advance(SwipeDecision.SKIP) },
            )
            ShuffleActionButton(
                // 图标集无实心爱心变体，暂保留原图标，待确认后再换
                icon = { tint ->
                    Icon(Icons.Filled.Favorite, null, tint = tint,
                        modifier = Modifier.size(22.dp))
                },
                label = "喜欢",
                description = "喜欢这套搭配，存下来并看下一套",
                diameter = 48,
                container = colors.primaryButton,
                content = colors.onPrimaryButton,
                onClick = { advance(SwipeDecision.LIKE) },
            )
            ShuffleActionButton(
                icon = { tint ->
                    Icon(painterResource(R.drawable.ic_lock), null, tint = tint,
                        modifier = Modifier.size(22.dp))
                },
                label = if (selectedLocked) "已锁定" else "锁定单品",
                description = if (selectedLocked) {
                    "已锁定${selectedItem.name}，点按取消"
                } else {
                    "锁定这件单品：${selectedItem.name}"
                },
                diameter = 42,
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
            notice ?: "左滑跳过 · 右滑喜欢",
            style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * 洗牌主卡，对齐基准图 05：真人照片内嵌卡片上部，
 * 五件单品在卡内下方成行，名称和颜色尺码在图下。
 * 第一套演示搭配显示生成素材，其余套保留图示占位。
 */
@Composable
private fun ShuffleCard(
    outfit: TodayOutfit,
    isDemo: Boolean,
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
    liked: Boolean,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = WenwenTokens.Radius.cardLarge,
                ambientColor = colors.accentCamel.copy(alpha = 0.28f),
                spotColor = colors.accentCamel.copy(alpha = 0.28f),
            )
            .clip(WenwenTokens.Radius.cardLarge)
            // 卡面照基准图：亮色纯白靠阴影分层，暗色用暖黑表面托住照片
            .background(
                if (colors == WenwenTokens.darkColors) {
                    colors.surface
                } else {
                    colors.pageBackground
                },
            )
            .border(
                1.dp,
                colors.iconBackground.copy(alpha = 0.7f),
                WenwenTokens.Radius.cardLarge,
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShuffleHeroPhoto(
            outfit = outfit,
            isDemo = isDemo,
            liked = liked,
            onLikeClick = onLikeClick,
        )
        ShuffleItemStrip(
            items = outfit.items,
            isDemo = isDemo,
            selectedSlot = selectedSlot,
            lockedSlots = lockedSlots,
            onItemClick = onItemClick,
        )
    }
}

@Composable
private fun ShuffleHeroPhoto(
    outfit: TodayOutfit,
    isDemo: Boolean,
    liked: Boolean,
    onLikeClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 演示素材只对应第一套的五件单品组合，锁定换件后不再冒充整套效果
    val demoHero = if (isDemo && outfit.items == demoShuffleOutfits.first().items) {
        R.drawable.demo_shuffle_hero
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.685f)
            .clip(WenwenTokens.Radius.cardLarge)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.productCardBackground,
                        colors.productCardBackground,
                        WenwenTokens.lightColors.iconBackground,
                    ),
                ),
            )
            .semantics {
                contentDescription = if (demoHero != null) {
                    "AI 试穿效果演示图，共 ${outfit.items.size} 件单品"
                } else {
                    "AI 生成试穿效果图示，共 ${outfit.items.size} 件单品"
                }
            },
    ) {
        if (demoHero != null) {
            // 照片不随暗色模式变暗，亮暗共用同一张演示图
            Image(
                painter = painterResource(demoHero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) { drawShufflePlaceholder(outfit) }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface.copy(alpha = 0.92f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(12.dp),
            )
            Text(
                "AI 试穿效果",
                style = WenwenTokens.Typography.label.copy(lineHeight = 14.sp),
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 4.dp)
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
            // 收藏圆形托底对齐设计图，亮色白托、暗色深托
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface.copy(alpha = 0.92f))
                    .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
                contentAlignment = Alignment.Center,
            ) {
                if (liked) {
                    // 图标集无实心爱心变体，暂保留原图标，待确认后再换
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = colors.accentPink,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Icon(
                        painterResource(R.drawable.ic_like),
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * 演示单品图映射。只认演示数据里的五件单品名，
 * 同名单品在后续演示套里出现时显示同一张图，保持单品身份一致。
 * 非演示模式不显示，避免真数据同名衣服误用演示照片。
 */
private fun demoItemImage(itemName: String): Int? = when (itemName) {
    "奶油开衫" -> R.drawable.demo_shuffle_item_cardigan
    "白衬衫" -> R.drawable.demo_shuffle_item_shirt
    "百褶长裙" -> R.drawable.demo_shuffle_item_skirt
    "乐福鞋" -> R.drawable.demo_shuffle_item_loafers
    "托特包" -> R.drawable.demo_shuffle_item_tote
    else -> null
}

/**
 * 洗牌页演示图示占位。真人试穿图接线前用柔和扁平图示，不冒充真人照片：
 * 渐变光晕和地面投影托住人物，衣服颜色随当前套变化并压低饱和，
 * 下装按裙装和裤装区分轮廓，裙摆带褶线。
 */
private fun DrawScope.drawShufflePlaceholder(outfit: TodayOutfit) {
    val photo = WenwenTokens.lightColors
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    fun soft(color: Color, alpha: Float) = color.copy(alpha = alpha)
    val coat = garmentColor(outfit.items[0].colorTier)
    val top = garmentColor(outfit.items[1].colorTier)
    val bottom = garmentColor(outfit.items[2].colorTier)
    val shoes = garmentColor(outfit.items[3].colorTier)
    val bag = garmentColor(outfit.items[4].colorTier)
    val outline = soft(photo.textSecondary, 0.20f)

    // 背景光晕和地面：多层低透明椭圆叠出柔和过渡
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(soft(photo.accentCamel, 0.16f), Color.Transparent),
            center = Offset(cx, h * 0.42f),
            radius = w * 0.46f,
        ),
        radius = w * 0.46f,
        center = Offset(cx, h * 0.42f),
    )
    listOf(0.24f to 0.03f, 0.19f to 0.045f, 0.14f to 0.06f).forEach { (rx, alpha) ->
        drawOval(
            soft(photo.textPrimary, alpha),
            topLeft = Offset(cx - w * rx, h * 0.905f),
            size = Size(w * rx * 2f, h * 0.045f),
        )
    }

    // 长发：圆润轮廓垂到肩下
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.078f, h * 0.09f)
            quadraticBezierTo(cx - w * 0.07f, h * 0.03f, cx, h * 0.03f)
            quadraticBezierTo(cx + w * 0.07f, h * 0.03f, cx + w * 0.078f, h * 0.09f)
            quadraticBezierTo(cx + w * 0.10f, h * 0.22f, cx + w * 0.082f, h * 0.345f)
            quadraticBezierTo(cx, h * 0.325f, cx - w * 0.082f, h * 0.345f)
            quadraticBezierTo(cx - w * 0.10f, h * 0.22f, cx - w * 0.078f, h * 0.09f)
            close()
        },
        soft(photo.textPrimary, 0.88f),
    )
    // 脸和脖子：浅肤色图示，不画五官
    drawOval(
        photo.onPrimaryButton,
        topLeft = Offset(cx - w * 0.052f, h * 0.085f),
        size = Size(w * 0.104f, h * 0.115f),
    )
    drawOval(
        soft(photo.accentPink, 0.38f),
        topLeft = Offset(cx - w * 0.052f, h * 0.085f),
        size = Size(w * 0.104f, h * 0.115f),
    )
    drawRect(
        photo.onPrimaryButton,
        topLeft = Offset(cx - w * 0.02f, h * 0.185f),
        size = Size(w * 0.04f, h * 0.045f),
    )
    drawRect(
        soft(photo.accentPink, 0.38f),
        topLeft = Offset(cx - w * 0.02f, h * 0.185f),
        size = Size(w * 0.04f, h * 0.045f),
    )
    // 内搭
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.07f, h * 0.235f)
            quadraticBezierTo(cx, h * 0.265f, cx + w * 0.07f, h * 0.235f)
            lineTo(cx + w * 0.062f, h * 0.45f)
            lineTo(cx - w * 0.062f, h * 0.45f)
            close()
        },
        soft(top, 0.95f),
    )
    // 下装：裙装梯形加褶线，裤装两腿
    if (outfit.items[2].kind == GarmentKind.DRESS) {
        drawPath(
            Path().apply {
                moveTo(cx - w * 0.075f, h * 0.445f)
                lineTo(cx + w * 0.075f, h * 0.445f)
                quadraticBezierTo(cx + w * 0.13f, h * 0.68f, cx + w * 0.145f, h * 0.845f)
                quadraticBezierTo(cx, h * 0.875f, cx - w * 0.145f, h * 0.845f)
                quadraticBezierTo(cx - w * 0.13f, h * 0.68f, cx - w * 0.075f, h * 0.445f)
                close()
            },
            soft(bottom, 0.90f),
        )
        listOf(-0.09f, -0.045f, 0f, 0.045f, 0.09f).forEach { dx ->
            drawLine(
                soft(photo.onPrimaryButton, 0.16f),
                Offset(cx + w * dx * 0.55f, h * 0.47f),
                Offset(cx + w * dx, h * 0.84f),
                strokeWidth = w * 0.006f,
            )
        }
    } else {
        drawPath(
            Path().apply {
                moveTo(cx - w * 0.082f, h * 0.445f)
                lineTo(cx - w * 0.006f, h * 0.445f)
                lineTo(cx - w * 0.016f, h * 0.885f)
                lineTo(cx - w * 0.088f, h * 0.885f)
                close()
            },
            soft(bottom, 0.90f),
        )
        drawPath(
            Path().apply {
                moveTo(cx + w * 0.006f, h * 0.445f)
                lineTo(cx + w * 0.082f, h * 0.445f)
                lineTo(cx + w * 0.096f, h * 0.885f)
                lineTo(cx + w * 0.024f, h * 0.885f)
                close()
            },
            soft(bottom, 0.82f),
        )
    }
    // 外套左右两片：圆肩、微收腰、衣摆弧线，内侧加一层阴影
    listOf(-1f, 1f).forEach { side ->
        drawPath(
            Path().apply {
                moveTo(cx + side * w * 0.062f, h * 0.23f)
                quadraticBezierTo(
                    cx + side * w * 0.155f, h * 0.245f,
                    cx + side * w * 0.165f, h * 0.33f,
                )
                quadraticBezierTo(
                    cx + side * w * 0.15f, h * 0.55f,
                    cx + side * w * 0.145f, h * 0.71f,
                )
                quadraticBezierTo(
                    cx + side * w * 0.10f, h * 0.73f,
                    cx + side * w * 0.052f, h * 0.715f,
                )
                lineTo(cx + side * w * 0.055f, h * 0.38f)
                close()
            },
            soft(coat, if (side < 0) 0.78f else 0.70f),
        )
        // 袖子
        drawPath(
            Path().apply {
                moveTo(cx + side * w * 0.165f, h * 0.33f)
                lineTo(cx + side * w * 0.112f, h * 0.33f)
                quadraticBezierTo(
                    cx + side * w * 0.122f, h * 0.48f,
                    cx + side * w * 0.128f, h * 0.575f,
                )
                lineTo(cx + side * w * 0.178f, h * 0.575f)
                quadraticBezierTo(
                    cx + side * w * 0.175f, h * 0.45f,
                    cx + side * w * 0.165f, h * 0.33f,
                )
                close()
            },
            soft(coat, if (side < 0) 0.78f else 0.70f),
        )
        // 翻领阴影
        drawPath(
            Path().apply {
                moveTo(cx + side * w * 0.062f, h * 0.23f)
                lineTo(cx + side * w * 0.018f, h * 0.30f)
                lineTo(cx + side * w * 0.055f, h * 0.38f)
                close()
            },
            soft(coat, 0.28f),
        )
    }
    // 手提包：弧形提手加梯形包身
    drawArc(
        soft(bag, 0.85f),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - w * 0.215f, h * 0.545f),
        size = Size(w * 0.09f, h * 0.13f),
        style = Stroke(width = w * 0.009f),
    )
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.235f, h * 0.635f)
            lineTo(cx - w * 0.105f, h * 0.635f)
            quadraticBezierTo(cx - w * 0.115f, h * 0.72f, cx - w * 0.13f, h * 0.745f)
            lineTo(cx - w * 0.21f, h * 0.745f)
            quadraticBezierTo(cx - w * 0.225f, h * 0.72f, cx - w * 0.235f, h * 0.635f)
            close()
        },
        soft(bag, 0.80f),
    )
    drawLine(
        outline,
        Offset(cx - w * 0.235f, h * 0.635f),
        Offset(cx - w * 0.105f, h * 0.635f),
        strokeWidth = w * 0.005f,
    )
    // 鞋
    drawOval(
        soft(shoes, 0.92f),
        topLeft = Offset(cx - w * 0.115f, h * 0.885f),
        size = Size(w * 0.105f, h * 0.028f),
    )
    drawOval(
        soft(shoes, 0.92f),
        topLeft = Offset(cx + w * 0.012f, h * 0.885f),
        size = Size(w * 0.105f, h * 0.028f),
    )
}

@Composable
private fun ShuffleItemStrip(
    items: List<TodayItem>,
    isDemo: Boolean,
    selectedSlot: Int,
    lockedSlots: Set<Int>,
    onItemClick: (Int) -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .shadow(
                            elevation = 3.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = colors.accentCamel.copy(alpha = 0.22f),
                            spotColor = colors.accentCamel.copy(alpha = 0.22f),
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.productCardBackground,
                                    WenwenTokens.lightColors.iconBackground,
                                ),
                            ),
                        )
                        .then(
                            if (slot == selectedSlot) {
                                Modifier.border(
                                    1.dp,
                                    colors.textPrimary,
                                    RoundedCornerShape(12.dp),
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    val demoImage = if (isDemo) demoItemImage(item.name) else null
                    if (demoImage != null) {
                        // 演示商品图浅灰底，暗色下不压暗，和设计图一致
                        Image(
                            painter = painterResource(demoImage),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // 单品下方柔和投影，图卡不再是平贴色块
                            drawOval(
                                WenwenTokens.lightColors.textPrimary.copy(alpha = 0.08f),
                                topLeft = Offset(size.width * 0.22f, size.height * 0.86f),
                                size = Size(size.width * 0.56f, size.height * 0.07f),
                            )
                            drawGarment(
                                item.kind,
                                garmentColor(item.colorTier).copy(alpha = 0.88f),
                            )
                        }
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
                                painterResource(R.drawable.ic_lock),
                                contentDescription = null,
                                tint = colors.onPrimaryButton,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                Text(
                    item.name,
                    // 设计图单品名字形高约 8.5，取 11 档，行高 14
                    style = WenwenTokens.Typography.label.copy(
                        lineHeight = 14.sp,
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
                    style = WenwenTokens.Typography.label.copy(lineHeight = 13.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 操作圆钮。视觉直径按设计图量测：跳过和锁定 42、喜欢 48，
 * 图标 22。跳过和锁定的可点区用透明外框补到 48，
 * 三个圆底边对齐，标签在同一行高上，和设计图一致。
 */
@Composable
private fun ShuffleActionButton(
    icon: @Composable (Color) -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier.height(48.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable { onClick() }
                    .semantics {
                        role = Role.Button
                        this.selected = selected
                        contentDescription = description
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(diameter.dp)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(container)
                        .then(
                            if (bordered) {
                                Modifier.border(
                                    1.dp,
                                    colors.iconBackground,
                                    WenwenTokens.Radius.capsule,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    icon(content)
                }
            }
        }
        Text(
            label,
            // 设计图标签字形高约 9，取 11 档，行高 14
            style = WenwenTokens.Typography.label.copy(
                lineHeight = 14.sp,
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
                painterResource(R.drawable.ic_ai_sparkle),
                contentDescription = null,
                tint = Color.Unspecified,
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
