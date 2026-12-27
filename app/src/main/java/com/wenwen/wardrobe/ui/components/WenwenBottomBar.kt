package com.wenwen.wardrobe.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToInt

/** 底栏细线图标用共享图标集（assets/icons），不用 Material 实心图标。 */
private fun tabIconRes(route: WenwenRoute): Int = when (route) {
    WenwenRoute.Today -> com.wenwen.wardrobe.R.drawable.ic_today
    WenwenRoute.Wardrobe -> com.wenwen.wardrobe.R.drawable.ic_wardrobe
    WenwenRoute.Settings -> com.wenwen.wardrobe.R.drawable.ic_settings
    else -> com.wenwen.wardrobe.R.drawable.ic_match
}

private fun tabLabel(route: WenwenRoute): String = when (route) {
    WenwenRoute.Today -> "今日"
    WenwenRoute.Wardrobe -> "衣橱"
    WenwenRoute.Settings -> "设置"
    else -> "搭配"
}

/** 五槽位均分栏宽：361dp 视口栏宽 329dp，单槽 65.8dp，触摸区不重叠。 */
fun bottomBarSlotWidth(barWidth: Dp): Dp =
    barWidth / WenwenTokens.BottomBar.slotCount

/** 药丸左边缘 x：药丸中心对齐选中 Tab 槽位中心。 */
fun bottomBarPillX(
    barWidth: Dp,
    selectedTab: WenwenRoute,
    pillWidth: Dp = WenwenTokens.BottomBar.pillWidth,
): Dp {
    val slot = WenwenRoute.bottomBarSlotIndex(selectedTab).coerceAtLeast(0)
    val slotWidth = bottomBarSlotWidth(barWidth)
    return slotWidth * slot + (slotWidth - pillWidth) / 2
}

/**
 * 滑动选择落点槽位（Issue #630）：胶囊中心按五槽四舍五入
 * 到最近槽位（含中间加号槽 2），越界钳到首尾槽。快甩只按
 * 位置不加格，速度不参与落点。
 */
fun bottomBarDragSlot(pillCenterX: Dp, barWidth: Dp): Int {
    val slotWidth = bottomBarSlotWidth(barWidth).value
    if (slotWidth <= 0f) return 0
    return (pillCenterX.value / slotWidth - 0.5f).roundToInt()
        .coerceIn(0, WenwenTokens.BottomBar.slotCount - 1)
}

/**
 * 滑动选择预览与落点 Tab（Issue #630）：最近槽是加号槽时
 * 回退拖拽起点 Tab，加号永不呈选中态、拖过加号不触发录入；
 * 其余槽位映射对应 Tab。
 */
fun bottomBarDragTargetTab(
    pillCenterX: Dp,
    barWidth: Dp,
    originTab: WenwenRoute,
): WenwenRoute = when (bottomBarDragSlot(pillCenterX, barWidth)) {
    0 -> WenwenRoute.Today
    1 -> WenwenRoute.Wardrobe
    3 -> WenwenRoute.Match
    4 -> WenwenRoute.Settings
    else -> originTab
}

/** 拖中胶囊左边缘（Issue #630）：起点加累计位移，钳在栏内。 */
fun bottomBarDragPillX(
    startPillX: Dp,
    dragDx: Dp,
    barWidth: Dp,
    pillWidth: Dp = WenwenTokens.BottomBar.pillWidth,
): Dp {
    val maxX = (barWidth - pillWidth).value.coerceAtLeast(0f)
    return (startPillX.value + dragDx.value).coerceIn(0f, maxX).dp
}

/**
 * 底栏轮廓（Issue #613 建、#625 几何修正）：两种材质共用
 * 椭圆凸起，顶边在加号处以余弦剖面平滑隆起成浅鼓包
 * （底宽 60dp、高出栏顶 6dp），加号圆基本嵌在栏内。毛玻璃四角圆角 28dp 悬浮；
 * 实心全宽贴底、顶角 20dp、底边方角，栏体向下延伸进
 * 导航栏区（容器高含导航栏 inset）。坐标系含鼓包
 * 区：栏顶在 bumpHeight 处，栏高 64dp 在其下。
 */
fun bottomBarShape(style: BottomBarStyle): Shape =
    object : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: androidx.compose.ui.unit.LayoutDirection,
            density: androidx.compose.ui.unit.Density,
        ): Outline {
            val path = Path()
            with(density) {
                buildBottomBarPath(path, style, size)
            }
            return Outline.Generic(path)
        }
    }

private fun androidx.compose.ui.unit.Density.buildBottomBarPath(
    path: Path,
    style: BottomBarStyle,
    size: Size,
) {
    with(path) {
        val bumpH = WenwenTokens.BottomBar.bumpHeight.toPx()
        val bumpHalf = WenwenTokens.BottomBar.bumpWidth.toPx() / 2f
        val topR = if (style == BottomBarStyle.Solid) {
            WenwenTokens.BottomBar.solidTopCornerRadius.toPx()
        } else {
            WenwenTokens.BottomBar.cornerRadius.toPx()
        }
        val bottomR = if (style == BottomBarStyle.Solid) {
            0f
        } else {
            WenwenTokens.BottomBar.cornerRadius.toPx()
        }
        val w = size.width
        val h = size.height
        val topY = bumpH
        val cx = w / 2f
        moveTo(0f, topY + topR)
        arcTo(Rect(0f, topY, topR * 2f, topY + topR * 2f), 180f, 90f, false)
        lineTo(cx - bumpHalf, topY)
        // 余弦剖面采样：两端切线水平，与平直顶边平滑相接，
        // 顶端切线水平成椭圆鼓包。
        val steps = 24
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val x = cx - bumpHalf + bumpHalf * 2f * t
            val y = topY - bumpH * ((cos(PI * (2.0 * t - 1.0)) + 1.0) / 2.0).toFloat()
            lineTo(x, y)
        }
        lineTo(w - topR, topY)
        arcTo(Rect(w - topR * 2f, topY, w, topY + topR * 2f), 270f, 90f, false)
        if (bottomR > 0f) {
            lineTo(w, h - bottomR)
            arcTo(Rect(w - bottomR * 2f, h - bottomR * 2f, w, h), 0f, 90f, false)
            lineTo(bottomR, h)
            arcTo(Rect(0f, h - bottomR * 2f, bottomR * 2f, h), 90f, 90f, false)
        } else {
            lineTo(w, h)
            lineTo(0f, h)
        }
        close()
    }
}

/**
 * 选中胶囊跨中间加号时淡出、跨过后淡入，避免胶囊滑到
 * 加号下面造成选中关系混淆。胶囊中心离栏中心越近越淡，
 * 最低 0.15；
 * 停在任一 Tab 槽位中心时为 1。减少动效时药丸直接落位，
 * 不经过中间，透明度恒为停靠值。
 */
fun bottomBarPillAlpha(
    barWidth: Dp,
    pillX: Dp,
    pillWidth: Dp = WenwenTokens.BottomBar.pillWidth,
): Float {
    val pillCenter = pillX + pillWidth / 2
    val distance = abs((pillCenter - barWidth / 2).value)
    val fadeStart = WenwenTokens.BottomBar.addButtonSize.value / 2
    val fadeSpan = bottomBarSlotWidth(barWidth).value - fadeStart
    if (fadeSpan <= 0f) return 1f
    return (0.15f + 0.85f * ((distance - fadeStart) / fadeSpan).coerceIn(0f, 1f))
}

/**
 * 加号 TalkBack 描述。待确认件数大于零时读出件数；
 * 件数未知（队列读取失败）不报零，只读入口本身。
 */
fun bottomBarAddDescription(pendingCount: Int?): String =
    if (pendingCount != null && pendingCount > 0) {
        "添加，按钮，打开录入菜单，${pendingCount}件待确认"
    } else {
        "添加，按钮，打开录入菜单"
    }

/**
 * 底栏双材质（Issue #605/#613，用户 2026-12-27 确认；
 * 加号几何 #625 修正对齐预期效果图）：实心贴底栏为默认，
 * 毛玻璃悬浮胶囊可选，设置页切换持久化。两式共用椭圆
 * 凸起轮廓：顶边在加号处浅隆起鼓包（宽 60dp、高出栏顶
 * 6dp），加号圆 34dp 基本嵌在栏内，圆心在栏顶下 20dp、
 * 圆顶低于栏顶 3dp，触摸热区 48dp 不缩。栏高 64dp、
 * 五槽位、内容底部留白 92dp 两式不变。
 * 毛玻璃：左右内缩 16dp、底距 12dp、四角圆角 28dp，内容
 * 从半透明栏体后透出；外层透明只定位，不加底色（亮色下
 * 会出现白色轨道条，test.4 实测）。
 * 实心：全宽贴底、顶角圆角 20dp、底边方角，栏体背景
 * 向下延伸进导航栏区，手势条区域与栏体同色；槽位区仍
 * 抬升在导航栏 inset 之上。
 * 阴影不用 Modifier.shadow：阴影层会透过半透明玻璃留亮白
 * 横带（test.12 实测），手工均匀阴影层同轮廓垫在栏体后。
 * 选中胶囊两式共用滑动逻辑：160ms、跨加号淡出、按下
 * 缩放 0.95、选中放大 1.04、无 ripple、轻震动；胶囊
 * 56x52dp 圆角 26dp 罩图标+标签（#625 用户新裁决），顶距栏顶 6 上下留白，顶距栏顶
 * 13dp 对齐图标中心，选中图标标签 accentStrong、未选中
 * textSecondary 口径。
 * 滑动选择（Issue #630，参考 kudo 拖拽透镜机制）：容器横向
 * 拖拽超 touchSlop 接管并消费后续事件防误点击，胶囊 snap
 * 跟手、预览高亮最近 Tab、页面松手才切；落点五槽四舍五入，
 * 落加号槽回原选中不触发录入；松手临界阻尼弹簧落定，拖中
 * 胶囊放大不超过 1.05；与自动隐藏互锁，拖中底栏 hold 常驻、
 * 回顶态拖中恢复原图标且拖拽不触发回顶。
 * 加号点开录入抽屉，不改变当前 Tab 选中态；待确认件数
 * 大于零时加号右上带粉点，件数在抽屉行和读屏描述里。
 */
@Composable
fun WenwenBottomBar(
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    /** 底栏材质（Issue #613）：默认实心贴底栏。 */
    style: BottomBarStyle = BottomBarStyle.Solid,
    /** 减少动效（Issue #239）：药丸滑动与按压缩放直接落位，不动画。 */
    reduceMotion: Boolean = false,
    /** 待确认真实件数；为空表示未知（读取失败），不显粉点不报零。 */
    pendingCount: Int? = null,
    /** 录入抽屉是否展开，读屏报展开状态。 */
    addExpanded: Boolean = false,
    /** 点加号打开录入抽屉，宿主接线；不切换 Tab。 */
    onAddClick: () -> Unit = {},
    /** 抽屉关闭后焦点回加号，脚手架持有并传入。 */
    addFocusRequester: FocusRequester? = null,
    /** 衣橱回顶态（Issue #627/#639）：只换 B 半圆代钩图标，可见标签保持「衣橱」，读屏报回到顶部。 */
    backToTop: Boolean = false,
    /** 点回顶态衣橱 Tab 平滑回顶，不走 Tab 切换。 */
    onBackToTop: () -> Unit = {},
    /** 滑动选择拖拽进行中（Issue #630）：宿主据此 hold 底栏常驻。 */
    onDragActiveChange: (Boolean) -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val tabs = WenwenRoute.tabs
    val solid = style == BottomBarStyle.Solid
    val density = LocalDensity.current
    // 实心栏体延伸进导航栏区：inset 只加背景高度，槽位不上移。
    val navInset = if (solid) {
        with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    } else {
        0.dp
    }
    val shape = bottomBarShape(style)
    val pillWidth = if (solid) {
        WenwenTokens.BottomBar.solidPillWidth
    } else {
        WenwenTokens.BottomBar.pillWidth
    }
    val addInteraction = remember { MutableInteractionSource() }
    val addPressed by addInteraction.collectIsPressedAsState()
    val addScale by animateFloatAsState(
        targetValue = if (addPressed) WenwenTokens.BottomBar.pressScale else 1f,
        animationSpec = WenwenMotion.bottomBarPressSpec(reduceMotion),
        label = "bottomBarAddScale",
    )
    Box(
        modifier = modifier
            .then(
                if (solid) {
                    Modifier
                } else {
                    Modifier.navigationBarsPadding().padding(
                        start = WenwenTokens.BottomBar.sideMargin,
                        end = WenwenTokens.BottomBar.sideMargin,
                        bottom = WenwenTokens.BottomBar.bottomMargin,
                    )
                },
            )
            .fillMaxWidth()
            .height(
                WenwenTokens.BottomBar.bumpHeight +
                    WenwenTokens.BottomBar.height + navInset,
            ),
    ) {
        // 滑动选择状态（Issue #630）：胶囊位置单一所有权归
        // pillAnim，拖中 snap 跟手、松手弹簧落定、点按切页走
        // 同一动画，不双驱动。suppressClickUntil 吞掉拖拽结束
        // 后可能迟到的点按（落加号不开抽屉、落点以预览为准）。
        var dragging by remember { mutableStateOf(false) }
        var previewTab by remember { mutableStateOf<WenwenRoute?>(null) }
        var settleTab by remember { mutableStateOf<WenwenRoute?>(null) }
        var suppressClickUntil by remember { mutableStateOf(0L) }
        // 拖中胶囊位置同步写状态跟手，不逐事件 launch snapTo，
        // 避免协程排队与松手 settle 动画竞态（终审 P2）。
        var dragPillX by remember { mutableStateOf<Float?>(null) }
        DisposableEffect(Unit) {
            onDispose { onDragActiveChange(false) }
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val barWidth = maxWidth
            val pillAnim = remember {
                Animatable(bottomBarPillX(barWidth, selectedTab, pillWidth).value)
            }
            LaunchedEffect(selectedTab, settleTab, barWidth, pillWidth, reduceMotion, dragging) {
                if (dragging) return@LaunchedEffect
                val targetTab = settleTab ?: selectedTab
                val target = bottomBarPillX(barWidth, targetTab, pillWidth).value
                // 先把拖拽终点同步进 Animatable 再落定，渲染在
                // 清除 dragPillX 前后同值，不闪回拖前位置。
                dragPillX?.let { pillAnim.snapTo(it) }
                dragPillX = null
                if (reduceMotion) {
                    pillAnim.snapTo(target)
                } else if (settleTab != null) {
                    pillAnim.animateTo(
                        target,
                        WenwenMotion.bottomBarPillSettleSpec(reduceMotion),
                    )
                } else {
                    pillAnim.animateTo(
                        target,
                        WenwenMotion.bottomBarPillSpec(reduceMotion),
                    )
                }
                if (settleTab != null && settleTab == targetTab) {
                    settleTab = null
                }
            }
            // 手工均匀阴影：同轮廓下移加模糊，内部 alpha 均匀。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = WenwenTokens.BottomBar.shadowOffsetY)
                    .blur(WenwenTokens.BottomBar.shadowBlur)
                    .clip(shape)
                    .background(colors.bottomBarShadow),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(
                        if (solid) colors.bottomBarSolid else colors.bottomBarGlass,
                    )
                    .border(
                        1.dp,
                        if (solid) colors.bottomBarSolidBorder else colors.bottomBarBorder,
                        shape,
                    )
                    .pointerInput(barWidth, pillWidth, selectedTab, reduceMotion) {
                        var originTab = selectedTab
                        var startPillX = 0.dp
                        var totalDx = 0.dp
                        detectHorizontalDragGestures(
                            onDragStart = {
                                originTab = selectedTab
                                startPillX = pillAnim.value.dp
                                totalDx = 0.dp
                                dragging = true
                                dragPillX = startPillX.value
                                previewTab = originTab
                                settleTab = null
                                onDragActiveChange(true)
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                totalDx += with(density) { dragAmount.toDp() }
                                val nextX = bottomBarDragPillX(
                                    startPillX, totalDx, barWidth, pillWidth,
                                )
                                dragPillX = nextX.value
                                previewTab = bottomBarDragTargetTab(
                                    nextX + pillWidth / 2, barWidth, originTab,
                                )
                            },
                            onDragEnd = {
                                val target = previewTab ?: originTab
                                dragging = false
                                previewTab = null
                                suppressClickUntil =
                                    System.currentTimeMillis() + 350L
                                onDragActiveChange(false)
                                settleTab = target
                                if (target != originTab) {
                                    haptic.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                    onSelectTab(target)
                                }
                            },
                            onDragCancel = {
                                dragging = false
                                previewTab = null
                                suppressClickUntil =
                                    System.currentTimeMillis() + 350L
                                onDragActiveChange(false)
                                settleTab = originTab
                            },
                        )
                    },
            ) {
                val pillX = (dragPillX ?: pillAnim.value).dp
                val pillScale by animateFloatAsState(
                    targetValue = if (dragging && !reduceMotion) {
                        WenwenTokens.BottomBar.dragPillScale
                    } else {
                        1f
                    },
                    animationSpec = WenwenMotion.bottomBarPressSpec(reduceMotion),
                    label = "bottomBarDragPillScale",
                )
                val pressedStates = tabs.map { tab ->
                    val source = remember(tab) { MutableInteractionSource() }
                    source to source.collectIsPressedAsState()
                }
                val anyPressed = dragging || pressedStates.any { it.second.value }
                Box(
                    modifier = Modifier
                        .offset(
                            x = pillX,
                            y = WenwenTokens.BottomBar.bumpHeight +
                                WenwenTokens.BottomBar.pillTopInset,
                        )
                        .width(pillWidth)
                        .height(WenwenTokens.BottomBar.pillHeight)
                        .graphicsLayer {
                            alpha = bottomBarPillAlpha(barWidth, pillX, pillWidth)
                            scaleX = pillScale
                            scaleY = pillScale
                        }
                        .clip(
                            RoundedCornerShape(
                                WenwenTokens.BottomBar.pillCornerRadius,
                            ),
                        )
                        .background(
                            when {
                                solid && anyPressed ->
                                    colors.bottomBarSolidPillPressed
                                solid -> colors.bottomBarSolidPill
                                anyPressed -> colors.bottomBarPillPressed
                                else -> colors.bottomBarPill
                            },
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WenwenTokens.BottomBar.height)
                        .offset(y = WenwenTokens.BottomBar.bumpHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 五槽位：今日、衣橱、加号占位、搭配、设置。
                    // 加号本体画在鼓包内居中，占位槽不接点击，
                    // 四个 Tab 触摸区与加号互不重叠且都大于 44dp。
                    tabs.forEachIndexed { index, tab ->
                        if (index == 2) {
                            Spacer(Modifier.weight(1f))
                        }
                        val isSelected = selectedTab == tab
                        // 拖中预览高亮最近 Tab（#630），语义选中仍报真实 Tab。
                        val isVisualSelected =
                            (if (dragging) previewTab else null) == tab ||
                                (!dragging && isSelected)
                        val isBackToTopTab = backToTop && !dragging &&
                            isSelected && tab == WenwenRoute.Wardrobe
                        // 可见标签恒为 Tab 名（Issue #639 用户定版：
                        // 回顶态只换图标）；读屏描述与可见标签解耦，
                        // 回顶态保留「回到顶部」说明点按动作。
                        val label = tabLabel(tab)
                        val a11yLabel = if (isBackToTopTab) {
                            "回到顶部"
                        } else {
                            label
                        }
                        val (interactionSource, pressedState) = pressedStates[index]
                        val scale by animateFloatAsState(
                            targetValue = when {
                                pressedState.value ->
                                    WenwenTokens.BottomBar.pressScale
                                isVisualSelected ->
                                    WenwenTokens.BottomBar.selectedScale
                                else -> 1f
                            },
                            animationSpec = WenwenMotion.bottomBarPressSpec(reduceMotion),
                            label = "bottomBarTabScale",
                        )
                        val contentColor = when {
                            isVisualSelected && solid ->
                                colors.bottomBarSolidSelected
                            isVisualSelected -> colors.accentStrong
                            solid -> colors.bottomBarSolidUnselected
                            else -> colors.bottomBarUnselected
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(WenwenTokens.BottomBar.height)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    if (System.currentTimeMillis() <
                                        suppressClickUntil
                                    ) {
                                        return@clickable
                                    }
                                    if (!isSelected || isBackToTopTab) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    if (isBackToTopTab) {
                                        onBackToTop()
                                    } else {
                                        onSelectTab(tab)
                                    }
                                }
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription =
                                        if (isSelected) {
                                            "$a11yLabel，已选中"
                                        } else {
                                            a11yLabel
                                        }
                                }
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AnimatedContent(
                                targetState = isBackToTopTab,
                                transitionSpec = {
                                    val spec = WenwenMotion
                                        .wardrobeBottomBarIconMorphSpec<Float>(
                                            reduceMotion,
                                        )
                                    (fadeIn(spec) + scaleIn(spec)) togetherWith
                                        (fadeOut(spec) + scaleOut(spec))
                                },
                                label = "bottomBarBackToTopIcon",
                            ) { top ->
                                Icon(
                                    painterResource(
                                        if (top) {
                                            com.wenwen.wardrobe.R.drawable
                                                .ic_wardrobe_top
                                        } else {
                                            tabIconRes(tab)
                                        },
                                    ),
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(WenwenTokens.BottomBar.iconSize),
                                )
                            }
                            Text(
                                label,
                                style = WenwenTokens.Typography.label.copy(
                                    fontWeight = if (isVisualSelected) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                ),
                                color = contentColor,
                            )
                        }
                    }
                }
            // 中间加号：渐变圆钮基本嵌在栏内，热区 48dp 圆心在
            // 栏顶下 20dp（容器顶即鼓包顶，栏顶在容器顶下
            // bumpHeight，热区顶偏移由此推导，不写死）。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(
                        y = WenwenTokens.BottomBar.bumpHeight +
                            WenwenTokens.BottomBar.addCenterOffset -
                            WenwenTokens.BottomBar.addTouchSize / 2,
                    )
                    .size(WenwenTokens.BottomBar.addTouchSize)
                    .then(
                        if (addFocusRequester != null) {
                            Modifier.focusRequester(addFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = addInteraction,
                        indication = null,
                    ) {
                        if (System.currentTimeMillis() < suppressClickUntil) {
                            return@clickable
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAddClick()
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = bottomBarAddDescription(pendingCount)
                        stateDescription = if (addExpanded) "已展开" else "已收起"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = addScale
                        scaleY = addScale
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    // 圆钮本体单独裁剪，粉点画在裁剪外才不被圆边吃掉
                    Box(
                        modifier = Modifier
                            .size(WenwenTokens.BottomBar.addButtonSize)
                            .clip(CircleShape)
                            .background(colors.addBrush())
                            .border(
                                WenwenTokens.BottomBar.ringBorderWidth,
                                colors.bottomBarAddBorder,
                                CircleShape,
                            ),
                    )
                    Icon(
                        painterResource(com.wenwen.wardrobe.R.drawable.ic_plus),
                        contentDescription = null,
                        tint = colors.onBottomBarAdd,
                        modifier = Modifier.size(WenwenTokens.BottomBar.addIconSize),
                    )
                }
                if (pendingCount != null && pendingCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(
                                x = -WenwenTokens.BottomBar.addDotSize / 2,
                                y = WenwenTokens.BottomBar.addDotSize / 2,
                            )
                            .size(WenwenTokens.BottomBar.addDotSize)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .border(
                                WenwenTokens.BottomBar.ringBorderWidth,
                                colors.pageBackground,
                                CircleShape,
                            ),
                    )
                }
            }
        }
        }
    }
}
