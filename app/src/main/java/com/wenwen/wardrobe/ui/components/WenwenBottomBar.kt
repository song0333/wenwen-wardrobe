package com.wenwen.wardrobe.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.abs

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
fun bottomBarPillX(barWidth: Dp, selectedTab: WenwenRoute): Dp {
    val slot = WenwenRoute.bottomBarSlotIndex(selectedTab).coerceAtLeast(0)
    val slotWidth = bottomBarSlotWidth(barWidth)
    return slotWidth * slot + (slotWidth - WenwenTokens.BottomBar.pillWidth) / 2
}

/**
 * 药丸跨中间加号时淡出、跨过后淡入，避免药丸滑到加号下面
 * 造成选中关系混淆。药丸中心离栏中心越近越淡，最低 0.15；
 * 停在任一 Tab 槽位中心时为 1。减少动效时药丸直接落位，
 * 不经过中间，透明度恒为停靠值。
 */
fun bottomBarPillAlpha(barWidth: Dp, pillX: Dp): Float {
    val pillCenter = pillX + WenwenTokens.BottomBar.pillWidth / 2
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
 * D2 毛玻璃悬浮胶囊底栏，2026-12-20 方案 A（Issue #291）：
 * 四 Tab（今日/衣橱/搭配/设置）加中间凸起加号总入口，五槽位。
 * 栏高 64dp、底距 12dp、栏体总占用 76dp 不压缩；加号圆钮
 * 56dp，顶边高出栏体 8dp；选中药丸 56x52dp。内容底部留白
 * 92dp 不变，凸起上方仍有 8dp 间距。
 * 外层完全透明，只负责导航栏避让和定位，不进胶囊本体；
 * 不许给外层加底色，否则亮色下胶囊下方会出现白色轨道条。
 * 阴影不用 Modifier.shadow：它的阴影层会透过半透明玻璃，
 * 在指示线那一排留下一条亮白横带（test.12 真机和模拟器实测，
 * 去掉 shadow 后胶囊均匀、白条消失）。改手工均匀阴影层垫在
 * 胶囊后面，模糊只 feather 边缘，内部暗化均匀，内容照常透出。
 * 选中态滑动药丸托底：药丸在四 Tab 间滑动 160ms，跨加号时
 * 淡出跨过，按下缩放 0.95、选中放大 1.04，无 ripple，切换
 * 轻震动。药丸颜色亮驼棕 12%/按下 18%，暗蜜桃 20%/按下 26%。
 * 图标文字加深加粗保留，不只靠药丸区分选中。
 * 加号点开录入抽屉，不改变当前 Tab 选中态；待确认件数大于
 * 零时加号右上带蜜桃粉点，件数在抽屉待确认行和读屏描述里。
 */
@Composable
fun WenwenBottomBar(
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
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
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val tabs = WenwenRoute.tabs
    val addInteraction = remember { MutableInteractionSource() }
    val addPressed by addInteraction.collectIsPressedAsState()
    val addScale by animateFloatAsState(
        targetValue = if (addPressed) WenwenTokens.BottomBar.pressScale else 1f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(WenwenTokens.BottomBar.pressFeedbackMs)
        },
        label = "bottomBarAddScale",
    )
    // 透明定位外层：导航栏 inset 只在这里避让，不进带背景的胶囊本体。
    // 外层高含加号凸起，栏体锚底，加号锚顶居中。
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(
                start = WenwenTokens.BottomBar.sideMargin,
                end = WenwenTokens.BottomBar.sideMargin,
                bottom = WenwenTokens.BottomBar.bottomMargin,
            )
            .fillMaxWidth()
            .height(
                WenwenTokens.BottomBar.height +
                    WenwenTokens.BottomBar.addButtonProtrusion,
            ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(WenwenTokens.BottomBar.height),
        ) {
            val barWidth = maxWidth
            // 手工均匀阴影：下移加模糊，内部 alpha 均匀，不留横带。
            // Issue #145 真机反馈胶囊下方灰影过重：下移 6 改 3dp、模糊
            // 10 改 6dp、黑 16% 改亮 8% 暗 6%，数值在底栏令牌里。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = WenwenTokens.BottomBar.shadowOffsetY)
                    .blur(WenwenTokens.BottomBar.shadowBlur)
                    .clip(RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                    .background(colors.bottomBarShadow),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                    .background(colors.bottomBarGlass)
                    .border(
                        1.dp,
                        colors.bottomBarBorder,
                        RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius),
                    ),
            ) {
                val pillX by animateDpAsState(
                    targetValue = bottomBarPillX(barWidth, selectedTab),
                    animationSpec = if (reduceMotion) {
                        snap()
                    } else {
                        tween(WenwenTokens.BottomBar.pillSlideMs)
                    },
                    label = "bottomBarPillX",
                )
                val pressedStates = tabs.map { tab ->
                    val source = remember(tab) { MutableInteractionSource() }
                    source to source.collectIsPressedAsState()
                }
                val anyPressed = pressedStates.any { it.second.value }
                Box(
                    modifier = Modifier
                        .offset(x = pillX)
                        .align(Alignment.CenterStart)
                        .width(WenwenTokens.BottomBar.pillWidth)
                        .height(WenwenTokens.BottomBar.pillHeight)
                        .graphicsLayer {
                            alpha = bottomBarPillAlpha(barWidth, pillX)
                        }
                        .clip(
                            RoundedCornerShape(
                                WenwenTokens.BottomBar.pillCornerRadius,
                            ),
                        )
                        .background(
                            if (anyPressed) {
                                colors.bottomBarPillPressed
                            } else {
                                colors.bottomBarPill
                            },
                        ),
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 五槽位：今日、衣橱、加号占位、搭配、设置。
                    // 加号本体画在栏体上方居中，占位槽不接点击，
                    // 四个 Tab 触摸区与加号互不重叠且都大于 44dp。
                    tabs.forEachIndexed { index, tab ->
                        if (index == 2) {
                            Spacer(Modifier.weight(1f))
                        }
                        val isSelected = selectedTab == tab
                        val label = tabLabel(tab)
                        val (interactionSource, pressedState) = pressedStates[index]
                        val scale by animateFloatAsState(
                            targetValue = when {
                                pressedState.value ->
                                    WenwenTokens.BottomBar.pressScale
                                isSelected ->
                                    WenwenTokens.BottomBar.selectedScale
                                else -> 1f
                            },
                            animationSpec = if (reduceMotion) {
                                snap()
                            } else {
                                tween(WenwenTokens.BottomBar.pressFeedbackMs)
                            },
                            label = "bottomBarTabScale",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(WenwenTokens.BottomBar.height)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    onSelectTab(tab)
                                }
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription =
                                        if (isSelected) "$label，已选中" else label
                                }
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                painterResource(tabIconRes(tab)),
                                contentDescription = null,
                                tint = if (isSelected) {
                                    colors.textPrimary
                                } else {
                                    colors.bottomBarUnselected
                                },
                                modifier = Modifier
                                    .size(WenwenTokens.BottomBar.iconSize),
                            )
                            Text(
                                label,
                                style = WenwenTokens.Typography.label.copy(
                                    fontWeight = if (isSelected) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                ),
                                color = if (isSelected) {
                                    colors.textPrimary
                                } else {
                                    colors.bottomBarUnselected
                                },
                            )
                        }
                    }
                }
            }
        }
        // 中间凸起加号：驼棕圆钮，顶边高出栏体 8dp。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(WenwenTokens.BottomBar.addButtonSize)
                .graphicsLayer {
                    scaleX = addScale
                    scaleY = addScale
                }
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
            // 圆钮本体单独裁剪，粉点画在裁剪外才不被圆边吃掉
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(colors.bottomBarAdd)
                    .border(2.dp, colors.bottomBarAddBorder, CircleShape),
            )
            Icon(
                painterResource(com.wenwen.wardrobe.R.drawable.ic_plus),
                contentDescription = null,
                tint = colors.onBottomBarAdd,
                modifier = Modifier.size(WenwenTokens.BottomBar.addIconSize),
            )
            if (pendingCount != null && pendingCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(WenwenTokens.BottomBar.addDotSize)
                        .clip(CircleShape)
                        .background(colors.accentPink)
                        .border(2.dp, colors.pageBackground, CircleShape),
                )
            }
        }
    }
}
