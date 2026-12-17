package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
 * 半透明底透出滚动内容；Android 13 起可用原生模糊，低性能场景降级为半透明实色。
 * 选中态图标文字加深加粗，下方蜜桃粉短线，不只靠颜色区分。
 */
@Composable
fun WenwenBottomBar(
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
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
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                .background(colors.bottomBarGlass)
                .border(
                    1.dp,
                    colors.bottomBarBorder,
                    RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius),
                ),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
        WenwenRoute.tabs.forEach { tab ->
            val isSelected = selectedTab == tab
            val label = tabLabel(tab)
            Column(
                modifier = Modifier
                    .width(88.dp)
                    .height(WenwenTokens.BottomBar.height)
                    .clickable { onSelectTab(tab) }
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                        contentDescription = if (isSelected) "$label，已选中" else label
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
