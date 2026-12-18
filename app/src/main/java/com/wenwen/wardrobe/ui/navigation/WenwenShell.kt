package com.wenwen.wardrobe.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors

/**
 * 页面脚手架：整屏底色加底栏悬浮叠加，和路由接线分开。
 * 今日页整屏截图的渲染依赖包含本文件，截图指纹覆盖它；
 * WenwenApp 只做路由分发，加页面改接线不触发今日页重截。
 * 细则见 scripts/screenshot-fingerprint.py 与 docs/SPEC-CHANGELOG.md。
 */
@Composable
fun WenwenShell(
    showsBottomBar: Boolean,
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalWenwenColors.current
    // 不用 Scaffold 的 bottomBar 槽位，也不给内容区外层预留底部高度：
    // 预留会把滚动内容截断在胶囊上方，胶囊周围只剩页面底色，
    // 毛玻璃透不出内容，看起来就是白色遮罩。页面铺满整屏滚到胶囊后面，
    // 最后一行靠各页面滚动内容内部的底部留白滚出胶囊上方。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBackground),
    ) {
        content()
        if (showsBottomBar) {
            WenwenBottomBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
