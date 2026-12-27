package com.wenwen.wardrobe.ui.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import com.wenwen.wardrobe.ui.notice.LocalTopNotice
import com.wenwen.wardrobe.ui.notice.TopNoticeController
import com.wenwen.wardrobe.ui.notice.TopNoticeHost
import com.wenwen.wardrobe.ui.components.AddEntry
import com.wenwen.wardrobe.ui.components.AddEntryDrawer
import com.wenwen.wardrobe.ui.components.WenwenBottomBar
import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.ShuffleScreen
import com.wenwen.wardrobe.ui.shuffle.ShuffleUiState
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.wardrobe.LocalWardrobeBottomBarGeneration
import com.wenwen.wardrobe.ui.wardrobe.WardrobeBottomBarController
import com.wenwen.wardrobe.ui.wardrobe.wardrobeBottomBarHiddenOffset
import java.io.File

/**
 * 页面脚手架：整屏底色加底栏悬浮叠加和加号录入抽屉，
 * 和路由接线分开。抽屉只在带底栏的四个根页打开，关闭不改
 * 导航栈；抽屉入口交宿主进现有流程，返回落回原根页。
 * 今日页整屏截图的渲染依赖包含本文件，截图指纹覆盖它；
 * WenwenApp 只做路由分发，加页面改接线不触发今日页重截。
 * 细则见 scripts/screenshot-fingerprint.py 与 docs/SPEC-CHANGELOG.md。
 */
@Composable
fun WenwenShell(
    showsBottomBar: Boolean,
    selectedTab: WenwenRoute,
    onSelectTab: (WenwenRoute) -> Unit,
    reduceMotion: Boolean = false,
    /** 底栏材质（Issue #613）：默认实心贴底栏。 */
    bottomBarStyle: BottomBarStyle = BottomBarStyle.Solid,
    /** 待确认真实件数；为空表示未知（读取失败），粉点与件数都不报。 */
    pendingCount: Int? = null,
    /** 抽屉入口接线，宿主进现有录入流程；预览与截图可不接。 */
    onAddEntry: (AddEntry) -> Unit = {},
    /** 内容区不透明度（Issue #370）：只作用内容，底色与底栏不参与淡入。 */
    contentAlpha: Float = 1f,
    /** 顶部浮层通道（#547）：宿主可注入与试穿横幅共用同一条。 */
    topNoticeController: TopNoticeController? = null,
    /** 衣橱底栏自动隐藏控制器（Issue #627）：只在衣橱根页传入。 */
    wardrobeBottomBarController: WardrobeBottomBarController? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val topNotice = topNoticeController ?: remember { TopNoticeController() }
    val colors = LocalWenwenColors.current
    var addDrawerOpen by remember { mutableStateOf(false) }
    val addFocusRequester = remember { FocusRequester() }
    fun closeAddDrawer() {
        addDrawerOpen = false
    }
    // 关闭后焦点回加号，读屏不丢位置；等抽屉窗口退出组合后再请求，
    // 在 onDismiss 里立刻请求会被模态窗口的焦点回收覆盖。
    var addDrawerWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(addDrawerOpen) {
        if (addDrawerOpen) {
            addDrawerWasOpen = true
        } else if (addDrawerWasOpen) {
            addDrawerWasOpen = false
            kotlinx.coroutines.delay(350)
            runCatching { addFocusRequester.requestFocus() }
        }
    }
    // 衣橱底栏代次（Issue #627）：进入衣橱领取、离开复位，
    // AnimatedContent 旧帧迟到 dispose 不误清新代次。代次经
    // CompositionLocal 传给内容区衣橱页喂拖拽与位置。
    val bottomBarGeneration = androidx.compose.runtime.remember(
        wardrobeBottomBarController,
        selectedTab,
        showsBottomBar,
    ) {
        if (wardrobeBottomBarController != null &&
            selectedTab == WenwenRoute.Wardrobe && showsBottomBar
        ) {
            wardrobeBottomBarController.activate()
        } else {
            -1
        }
    }
    DisposableEffect(wardrobeBottomBarController, bottomBarGeneration) {
        onDispose {
            if (bottomBarGeneration >= 0) {
                wardrobeBottomBarController?.deactivate(bottomBarGeneration)
            }
        }
    }
    LaunchedEffect(addDrawerOpen, wardrobeBottomBarController) {
        wardrobeBottomBarController?.setDrawerHold(addDrawerOpen)
    }
    val bottomBarState = wardrobeBottomBarController?.state
    val bottomBarVisible = bottomBarState?.visible ?: true
    val density = LocalDensity.current
    // 两式都含导航栏 inset：毛玻璃 navigationBarsPadding、
    // 实心栏体延伸，隐藏滑出距离都要算进去（Issue #627）。
    val navInset = with(density) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val bottomBarOffset by animateDpAsState(
        targetValue = if (bottomBarVisible) {
            0.dp
        } else {
            wardrobeBottomBarHiddenOffset(bottomBarStyle, navInset)
        },
        animationSpec = WenwenMotion.wardrobeBottomBarAutoHideSpec(reduceMotion),
        label = "wardrobeBottomBarOffset",
    )
    // 不用 Scaffold 的 bottomBar 槽位，也不给内容区外层预留底部高度：
    // 预留会把滚动内容截断在胶囊上方，胶囊周围只剩页面底色，
    // 毛玻璃透不出内容，看起来就是白色遮罩。页面铺满整屏滚到胶囊后面，
    // 最后一行靠各页面滚动内容内部的底部留白滚出胶囊上方。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBackground),
    ) {
        CompositionLocalProvider(
            LocalTopNotice provides topNotice,
            LocalWardrobeBottomBarGeneration provides bottomBarGeneration,
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha }) {
                content()
            }
        }
        if (showsBottomBar) {
            WenwenBottomBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                style = bottomBarStyle,
                reduceMotion = reduceMotion,
                pendingCount = pendingCount,
                addExpanded = addDrawerOpen,
                onAddClick = { addDrawerOpen = true },
                addFocusRequester = addFocusRequester,
                backToTop = bottomBarState?.backToTop ?: false,
                onBackToTop = {
                    wardrobeBottomBarController?.requestBackToTop()
                },
                onDragActiveChange = { active ->
                    wardrobeBottomBarController?.setTabDragHold(active)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .offset(y = bottomBarOffset)
                    .then(
                        if (bottomBarVisible) {
                            Modifier
                        } else {
                            // 隐藏目标一开始即移出无障碍树，动画仍滑出。
                            Modifier.clearAndSetSemantics {}
                        },
                    ),
            )
        }
        // 顶部浮层宿主（#547）：Overlay 不占布局，z 序高于底栏，
        // 低于抽屉与更新弹窗（独立窗口）。
        TopNoticeHost(topNotice, reduceMotion = reduceMotion)
    }
    if (showsBottomBar && addDrawerOpen) {
        AddEntryDrawer(
            pendingCount = pendingCount,
            onEntrySelected = { entry ->
                closeAddDrawer()
                onAddEntry(entry)
            },
            onDismiss = { closeAddDrawer() },
        )
    }
}

/**
 * 今日页组装入口：今日路由渲染什么、传什么参数都在这里，
 * 与脚手架同文件进截图指纹。WenwenApp 只分发到这里，
 * 改今日页组装必触发今日页重截，改其他页面接线不触发。
 * 今日只洗牌（Issue #521）：内容换现有洗牌页原样四宫格拼图、
 * 卡内单品条与跳过/喜欢/锁定三圆，底栏不动；试穿次入口带
 * 当前套，左右滑喜好信号保留。
 */
@Composable
fun TodayRouteContent(
    onNavigate: (WenwenRoute) -> Unit,
    onSelectTab: (WenwenRoute) -> Unit,
    /** 宿主洗牌牌组状态（Issue #521）；预览与截图用演示初值。 */
    shuffleState: ShuffleUiState = ShuffleUiState.Loading,
    isDemo: Boolean = false,
    /** 宿主上提的洗牌会话：切页再回来牌组、锁定、喜欢不重置。 */
    shuffleController: ShuffleController? = null,
    /** 喜欢或取消喜欢经宿主落库；为空只用于显式演示会话内存喜欢。 */
    onToggleLikeOutfit: (suspend (outfit: TodayOutfit, liked: Boolean) -> Boolean)? = null,
    /** 左右滑喜好信号，宿主持久化并喂后续推荐排序。 */
    onPreference: (TodayOutfit, Boolean) -> Unit = { _, _ -> },
    photoFileFor: (String) -> File? = { null },
    photoHashForItem: (String) -> String? = { null },
    onRetry: () -> Unit = {},
    /** 进试穿带当前套（Issue #521）。 */
    onOpenTryOn: (TodayOutfit) -> Unit = { onNavigate(WenwenRoute.TryOn) },
    reduceMotion: Boolean = false,
    pendingCount: Int? = null,
    /** 今日页日期行覆盖：截图固定，生产为空走真实日期。 */
    dateLine: String? = null,
    /** 状态浮层初值：截图固定浮层态，生产为空（Issue #536）。 */
    initialNotice: String? = null,
    onAddEntry: (AddEntry) -> Unit = {},
    contentAlpha: Float = 1f,
    topNoticeController: TopNoticeController? = null,
    bottomBarStyle: BottomBarStyle = BottomBarStyle.Solid,
) {
    // 底栏显隐与选中 Tab 在这里定死并进指纹，WenwenApp 接线改动
    // 不能改变今日页整屏图；改这里必触发今日页重截。
    WenwenShell(
        showsBottomBar = true,
        selectedTab = WenwenRoute.Today,
        onSelectTab = onSelectTab,
        reduceMotion = reduceMotion,
        pendingCount = pendingCount,
        onAddEntry = onAddEntry,
        contentAlpha = contentAlpha,
        topNoticeController = topNoticeController,
        bottomBarStyle = bottomBarStyle,
    ) {
        ShuffleScreen(
            onBack = {}, // 根页无返回箭头，二级洗牌页才用
            onNavigate = onNavigate,
            modifier = Modifier.fillMaxSize(),
            initialState = shuffleState,
            isDemo = isDemo,
            initialController = shuffleController,
            onRetry = onRetry,
            photoFileFor = photoFileFor,
            photoHashForItem = photoHashForItem,
            onToggleLikeOutfit = onToggleLikeOutfit,
            reduceMotion = reduceMotion,
            embeddedInToday = true,
            dateLine = dateLine,
            initialNotice = initialNotice,
            onOpenTryOn = onOpenTryOn,
            onPreference = onPreference,
        )
    }
}
