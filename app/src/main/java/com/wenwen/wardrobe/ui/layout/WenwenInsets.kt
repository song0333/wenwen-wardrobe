package com.wenwen.wardrobe.ui.layout

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 输入页底部避让的唯一算法（Issue #193）：底部 inset 只算一次。
 *
 * 键盘收起时取导航栏加页面既有底部占用（[bottomOccupied]，如编辑页
 * 16dp、衣橱页底栏内容留白 92dp），几何与迁移前一致；键盘打开时
 * ime inset 自窗口底边量起、已含导航栏区域，取 ime 加键盘上方间距
 * （[imeBottomSpacing]），不再叠加导航栏和底栏占用，收起也不留空洞。
 * 两者取大，键盘动画中间值小于收起占用时不跳动。
 */
fun wenwenBottomInsetDp(
    imeBottom: Dp,
    navigationBarBottom: Dp,
    bottomOccupied: Dp,
    imeBottomSpacing: Dp = bottomOccupied,
): Dp = maxOf(imeBottom + imeBottomSpacing, navigationBarBottom + bottomOccupied)

/** 当前窗口的底部避让值，供 Lazy 列表 contentPadding 等非 Modifier 场景。 */
@Composable
fun wenwenBottomContentPadding(
    bottomOccupied: Dp,
    imeBottomSpacing: Dp = bottomOccupied,
): Dp {
    val density = LocalDensity.current
    return wenwenBottomInsetDp(
        imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() },
        navigationBarBottom = with(density) {
            WindowInsets.navigationBars.getBottom(density).toDp()
        },
        bottomOccupied = bottomOccupied,
        imeBottomSpacing = imeBottomSpacing,
    )
}

/**
 * 输入页统一底部避让：作用在含滚动区与固定主按钮的根容器上，
 * 键盘弹出时整页可用区缩到键盘上方，主按钮可见可点；收起时
 * 只剩导航栏加 [bottomOccupied]，与迁移前几何一致。
 * 已应用的底部 inset 在此消费，子级不再重复计算。
 * 顶部避让仍归各页 safeDrawing，与本 Modifier 分工不重叠。
 * 本文件放 ui/layout 而非 ui/components：今日页不依赖键盘避让，
 * 不进今日页截图指纹，避免 manifest 共享热点排队（Issue #193）。
 */
@Composable
fun Modifier.wenwenScrollableContent(
    bottomOccupied: Dp = 0.dp,
    imeBottomSpacing: Dp = bottomOccupied,
): Modifier {
    val density = LocalDensity.current
    val bottom = wenwenBottomContentPadding(bottomOccupied, imeBottomSpacing)
    val bottomPx = with(density) { bottom.roundToPx() }
    return this
        .padding(bottom = bottom)
        .consumeWindowInsets(WindowInsets(bottom = bottomPx))
}

