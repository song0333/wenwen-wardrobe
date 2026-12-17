package com.wenwen.wardrobe.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

private fun tabIcon(route: WenwenRoute): ImageVector = when (route) {
    WenwenRoute.Today -> Icons.Filled.CalendarMonth
    WenwenRoute.Wardrobe -> Icons.Filled.Checkroom
    else -> Icons.Filled.AutoAwesome
}

private fun tabLabel(route: WenwenRoute): String = when (route) {
    WenwenRoute.Today -> "今日"
    WenwenRoute.Wardrobe -> "衣橱"
    else -> "搭配"
}

/**
 * D2 毛玻璃悬浮胶囊底栏定版：栏高 64dp、底距 12dp、总占用 76dp 不压缩。
 * 外层完全透明，只负责导航栏避让和定位，不进胶囊本体；
 * 不许给外层加底色，否则亮色下胶囊下方会出现白色轨道条。
 * 阴影不用 Modifier.shadow：它的阴影层会透过半透明玻璃，
 * 在指示线那一排留下一条亮白横带（test.12 真机和模拟器实测，
 * 去掉 shadow 后胶囊均匀、白条消失）。改手工均匀阴影层垫在
 * 胶囊后面，模糊只 feather 边缘，内部暗化均匀，内容照常透出。
 * 选中态滑动药丸托底（2026-12-17 用户定，借鉴 Bettbox 思路自研实现）：
 * 药丸在三 Tab 间滑动 160ms，按下缩放 0.95、选中放大 1.04，无 ripple，
 * 切换轻震动。药丸颜色亮驼棕 12%/按下 18%，暗蜜桃 20%/按下 26%。
 * 图标文字加深加粗加蜜桃粉短线保留，不只靠药丸区分选中。
 */
@Composable
fun WenwenBottomBar(
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val tabs = WenwenRoute.tabs
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    // 透明定位外层：导航栏 inset 只在这里避让，不进带背景的胶囊本体
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(
                start = WenwenTokens.BottomBar.sideMargin,
                end = WenwenTokens.BottomBar.sideMargin,
                bottom = WenwenTokens.BottomBar.bottomMargin,
            )
            .fillMaxWidth()
            .height(WenwenTokens.BottomBar.height),
    ) {
        // 手工均匀阴影：下移加模糊，内部 alpha 均匀，不留横带
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 6.dp)
                .blur(10.dp)
                .clip(RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                .background(Color.Black.copy(alpha = 0.16f)),
        )
        BoxWithConstraints(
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
            // 药丸中心对齐 Tab 列中心：列宽 88dp，SpaceEvenly 间距均分
            val tabWidth = 88.dp
            val gap = (maxWidth - tabWidth * tabs.size) / (tabs.size + 1)
            val pillCenter = gap + tabWidth / 2 + (tabWidth + gap) * selectedIndex
            val pillX by animateDpAsState(
                targetValue = pillCenter - WenwenTokens.BottomBar.pillWidth / 2,
                animationSpec = tween(WenwenTokens.BottomBar.pillSlideMs),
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
                    .clip(RoundedCornerShape(WenwenTokens.BottomBar.pillCornerRadius))
                    .background(
                        if (anyPressed) colors.bottomBarPillPressed else colors.bottomBarPill,
                    ),
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selectedTab == tab
                    val label = tabLabel(tab)
                    val (interactionSource, pressedState) = pressedStates[index]
                    val scale by animateFloatAsState(
                        targetValue = when {
                            pressedState.value -> WenwenTokens.BottomBar.pressScale
                            isSelected -> WenwenTokens.BottomBar.selectedScale
                            else -> 1f
                        },
                        animationSpec = tween(WenwenTokens.BottomBar.pillSlideMs),
                        label = "bottomBarTabScale",
                    )
                    Column(
                        modifier = Modifier
                            .width(tabWidth)
                            .height(WenwenTokens.BottomBar.height)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                            ) {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectTab(tab)
                            }
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = if (isSelected) "$label，已选中" else label
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            tabIcon(tab),
                            contentDescription = null,
                            tint = if (isSelected) colors.textPrimary else colors.bottomBarUnselected,
                            modifier = Modifier.size(WenwenTokens.BottomBar.iconSize),
                        )
                        Text(
                            label,
                            style = WenwenTokens.Typography.label.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isSelected) colors.textPrimary else colors.bottomBarUnselected,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(WenwenTokens.BottomBar.indicatorWidth)
                                .height(WenwenTokens.BottomBar.indicatorHeight)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) {
                                        colors.accentPink
                                    } else {
                                        colors.bottomBarGlass.copy(alpha = 0f)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}
