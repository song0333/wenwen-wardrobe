/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * 搜索胶囊位置驱动收起、矩形插值飞行、临界阻尼弹簧跟随与松手
 * 吸附机制移植自 fluxdo（Lingyan000/fluxdo，GPL-3.0）源文件
 * lib/pages/topics_page.dart、lib/widgets/common/search_capsule.dart、
 * lib/utils/motion_springs.dart；真输入框规则与 Compose 绘制层
 * 为本项目自写，显示进度由常驻 Animatable 临界阻尼弹簧驱动。
 * 来源登记见仓库根 THIRD-PARTY-NOTICES。
 */
package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.layout.wenwenBottomContentPadding
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import com.wenwen.wardrobe.ui.category.WardrobeCategory
import com.wenwen.wardrobe.ui.category.wardrobeCategoryCounts
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.navigation.WenwenSharedTransition
import com.wenwen.wardrobe.ui.navigation.rememberSharedItemBoundsModifier
import com.wenwen.wardrobe.ui.navigation.rememberSharedItemImageModifier
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// 搜索胶囊完整版（Issue #255）：位置驱动跟手擦洗、矩形插值飞行、
// 临界阻尼弹簧跟随（刚度令牌 Motion.searchSpringStiffness）、松手
// 吸附继承速度；reduce-motion 直切。旧 180ms 布尔收起已退役。

/**
 * 02 衣橱页。标题和件数、搜索框加筛选钮一行，搜索框下类别行
 * （Issue #651 A2：全部/外套/上衣/下装/鞋/包/配饰，点类别进
 * 该类二级页，点瀑布流单品进所属类别页定位；有筛选时类别行
 * 右侧固定「清除筛选」）。品类、季节、色系、参数、排序进底部
 * 抽屉即时生效：点选即筛、重置即清、无应用/取消按钮，品类
 * 胶囊带真实件数；已选胶囊行有已应用筛选才出现，横滑单行
 * 逐项可删，随网格内容滚动。下滑累计满
 * 阈值后搜索与筛选双图标收进右上角标题行并排，筛选带已应用角标
 * （含品类与参数，不含搜索词，排序单独摘要）；有词可收起，点放大镜
 * 展开聚焦原词，聚焦或键盘打开时不强制收起。录入走底栏中间加号、
 * 设置走底栏设置 Tab，右上无重复圆钮（Issue #291）。
 * 生产宿主传 Room 真实状态（Issue #164）：空/加载/错误诚实显示，
 * 删除软删除落库后才报已删除并给五秒撤销，失败保留条目可重试，
 * 重试只回调宿主真读，不塞演示数据。演示只在 Preview/截图显式注入。
 */
@Composable
fun WardrobeScreen(
    onNavigate: (WenwenRoute) -> Unit,
    /** 点单品进所属类别二级页定位那件，带单品 id（Issue #651）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
    /** 点类别行进该类二级页（Issue #651）。 */
    onOpenCategory: (WardrobeCategory) -> Unit = {},
    modifier: Modifier = Modifier,
    /** 当前状态，生产由宿主按 Room 观察结果传入，默认空态不冒充有衣服。 */
    state: WardrobeUiState = WardrobeUiState.Empty,
    initialQuery: String = "",
    initialFilter: WardrobeFilter = WardrobeFilter.ALL,
    initialParamFilter: WardrobeParamFilter = WardrobeParamFilter(),
    /** 只有 Preview/截图显式传演示数据时才为 true，生产恒 false。 */
    isDemo: Boolean = false,
    /** 错误态/旧数据警告的重新读取，宿主真重订 Room Flow。 */
    onRetry: () -> Unit = {},
    /** 删除/撤销状态，宿主落库后推进，页面只显示。 */
    deleteState: WardrobeDeleteState = WardrobeDeleteState.Idle,
    onDeleteRequested: (String) -> Unit = {},
    onUndoDelete: () -> Unit = {},
    onDismissDeleteNotice: () -> Unit = {},
    /** 按照片哈希解析本地文件，宿主走 PhotoStore LIST 档；解析不到显示占位。 */
    photoFileFor: (String) -> File? = { null },
    /** 待确认队列件数，宿主传真实队列大小；大于零时网格上方显横幅。 */
    pendingCount: Int = 0,
    /** 长按编辑入口，宿主接 EditItem 路由；未接线时菜单不显编辑项。 */
    onEditItem: ((String) -> Unit)? = null,
    /** 长按围绕它搭配入口，宿主把单品预锁定带进搭配页；未接线时菜单不显该项。 */
    onUseInOutfit: ((String) -> Unit)? = null,
    /** 宿主动作失败提示（如用它搭未生效），页面只显示，不静默失败。 */
    actionMessage: String? = null,
    onDismissActionMessage: () -> Unit = {},
    /**
     * 外部筛选请求（Issue #237 录入品类分布点跳）：序号加筛选，
     * 消费后只改分类并回顶，搜索与更多筛选保留，不靠重挂清状态。
     */
    externalFilterRequest: Pair<Long, WardrobeFilter>? = null,
    /** 长按预览按单品 id 读照片组（Issue #292），宿主走照片仓库。 */
    itemPhotosFor: suspend (String) -> List<ItemPhoto> = { emptyList() },
    /** 减少动效（Issue #255/#292）：胶囊收放与预览翻图直接切换，不动画。 */
    reduceMotion: Boolean = false,
    /** 只有 Preview/截图显式注入收起态时为 true，生产恒 false。 */
    initialSearchCollapsed: Boolean = false,
    /** 只有截图注入中间帧进度时非空（Issue #549），生产恒 null。 */
    initialSearchProgress: Float? = null,
    /**
     * 衣橱到详情共享转场上下文（Issue #390）：宿主在衣橱 Tab 内
     * 传入，网格图片挂共享 modifier；为空时不挂，静态布局不变。
     */
    sharedTransition: WenwenSharedTransition? = null,
    /**
     * 安全区 inset 注入 seam（Issue #544）：生产恒 null 走
     * safeDrawing，测试注入固定状态栏 inset 量飞行落点。
     */
    safeDrawingInsetsOverride: WindowInsets? = null,
    /** 衣橱底栏自动隐藏控制器（Issue #627）：宿主持有，预览可空。 */
    bottomBarController: WardrobeBottomBarController? = null,
) {
    val colors = LocalWenwenColors.current
    val uiState = state
    // 删除已落库但 Room 发射还没到时先藏起该件，件数同步减一；
    // 删除失败不藏，条目保留。撤销失败仍是已删除，继续藏。
    val hiddenDeletedId = when (val current = deleteState) {
        is WardrobeDeleteState.UndoAvailable -> current.id
        is WardrobeDeleteState.Restoring -> current.id
        is WardrobeDeleteState.Failed ->
            current.id.takeIf { current.operation == WardrobeDeleteOperation.UNDO }
        else -> null
    }
    val entries = (uiState as? WardrobeUiState.Content)?.entries
        ?.filterNot { it.id == hiddenDeletedId } ?: emptyList()
    // 搜索与筛选可保存（Issue #186）：切 Tab、进详情返回、进程被杀后恢复。
    // initial 参数只作首次初值（Preview/截图注入），有恢复值时恢复值优先。
    // 宿主 SaveableStateHolder 由 Issue #183 接入，本页不碰导航。
    var savedState by rememberSaveable(stateSaver = WardrobeSavedStateSaver) {
        mutableStateOf(
            wardrobeSavedStateOf(initialQuery, initialFilter, initialParamFilter),
        )
    }
    // 滚动锚点单独保存：滚动采样只写这里，不连带筛选态触发全屏重组。
    var scrollAnchor by rememberSaveable(stateSaver = WardrobeScrollAnchorSaver) {
        mutableStateOf(WardrobeScrollAnchor())
    }
    // 排序会话内保存（Issue #236）：切 Tab 回来不丢，不进筛选保存态结构。
    var sortName by rememberSaveable { mutableStateOf(WardrobeSort.RECENT.name) }
    val sort = WardrobeSort.entries.firstOrNull { it.name == sortName }
        ?: WardrobeSort.RECENT
    // 搜索手势状态独立保存（Issue #656）：目标进度、手动展开、意图
    // 照滚动锚点先例单独 rememberSaveable，持有者不进快照状态，
    // snapshotFlow 采样写入不连带重组。重建时恢复值同时种子化
    // ViewModel 与弹簧 Animatable，首帧目标即当前值不播收缩动画；
    // 从未保存过才认 Preview/截图注入初值。
    val searchGestureHolder: WardrobeSearchGestureHolder =
        rememberSaveable(
            stateSaver = WardrobeSearchGestureSaver,
        ) {
            WardrobeSearchGestureHolder()
        }
    val restoredSearchGesture = remember { searchGestureHolder.gesture }
    val viewModel = remember {
        WardrobeViewModel(
            initialSearchCollapsed, entries, initialSearchProgress,
            initialSearchGesture = restoredSearchGesture,
        )
    }
    val controller = viewModel.controller
    // Room 发射换数据不重建控制器；保存态是唯一真源，控制器每轮按它派生，
    // 恢复条件先定，结果集再重算，空结果不闪旧列表。
    viewModel.syncController(entries, sort, savedState)
    val query = savedState.query
    // 可见列表在组合作用域里算，保存态变化必重算；放进网格 DSL 里算会漏刷新
    val visibleEntries = controller.visibleEntries
    val emptyReason = controller.emptyReason
    val totalCount = controller.totalCount
    val activeFilter = controller.filter
    val hasWarning = (uiState as? WardrobeUiState.Content)?.warning != null
    // 网格状态只用本页锚点恢复，不叠 rememberLazyGridState 的内置恢复，
    // 两个恢复来源不互相覆盖（Issue #186）。
    val gridState = remember { LazyStaggeredGridState() }
    val scope = rememberCoroutineScope()
    // 搜索胶囊状态在 WardrobeViewModel（Issue #345），弹簧与焦点
    // 请求器是执行器，仍在本页 remember，初值口径不变。
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val searchHeaderPx = with(density) {
        WenwenTokens.Wardrobe.searchHeaderHeight.toPx()
    }
    // 显示进度单一控制源（Issue #544）：Animatable 常驻，单收集器
    // 按目标重定向临界阻尼弹簧（刚度令牌 500），擦洗只改目标不
    // 直接写 Animatable，每目标变化不再重启 LaunchedEffect；甩动
    // 初速度在目标变更前登记、收集器消费一次。reduce-motion 直切。
    val collapseAnimatable = remember {
        Animatable(
            restoredSearchGesture?.targetProgress?.coerceIn(0f, 1f)
                ?: initialSearchProgress?.coerceIn(0f, 1f)
                ?: if (initialSearchCollapsed) 1f else 0f,
        )
    }
    // 手势状态采样写回保存态（Issue #656）：只写普通持有者，
    // 目标进度擦洗逐帧变化不触发重组；切 Tab、进详情、进程被杀
    // 保存时 Saver 读到的就是最新手势。
    LaunchedEffect(viewModel, searchGestureHolder) {
        snapshotFlow {
            Triple(
                viewModel.searchTargetProgress,
                viewModel.manualSearchExpanded,
                viewModel.searchIntent,
            )
        }.collect { (target, manual, intent) ->
            searchGestureHolder.gesture = WardrobeSearchGestureState(
                targetProgress = target,
                manualExpanded = manual,
                intent = intent,
            )
        }
    }
    LaunchedEffect(collapseAnimatable) {
        snapshotFlow { collapseAnimatable.value }.collect { value ->
            viewModel.collapseProgress = value.coerceIn(0f, 1f)
        }
    }
    LaunchedEffect(collapseAnimatable, reduceMotion) {
        snapshotFlow { viewModel.searchTargetProgress }
            .collectLatest { target ->
                if (reduceMotion) {
                    collapseAnimatable.snapTo(target)
                } else {
                    val velocity = viewModel.pendingSpringVelocity
                    viewModel.pendingSpringVelocity = 0f
                    collapseAnimatable.animateTo(
                        targetValue = target,
                        animationSpec = WenwenMotion.searchCollapseSpec(),
                        initialVelocity = velocity,
                    )
                }
            }
    }
    val latestSearchEnabled by rememberUpdatedState(uiState is WardrobeUiState.Content)
    val latestSearchFocused by rememberUpdatedState(viewModel.searchFocused)
    val latestPendingFocus by rememberUpdatedState(viewModel.pendingSearchFocus)
    val latestManualExpanded by rememberUpdatedState(viewModel.manualSearchExpanded)
    // 有搜索词也可收起（Issue #361）：词继续生效，点放大镜展开聚焦原词。
    // 展开落稳、真输入框回组合后再聚焦弹键盘，飞行途中不抢焦点。
    // snapshotFlow 收集落稳事件，不随进度逐帧重启 effect（Issue #544）。
    LaunchedEffect(viewModel) {
        snapshotFlow {
            Triple(
                viewModel.pendingSearchFocus,
                viewModel.collapseProgressState.value,
                latestSearchEnabled,
            )
        }.collect { (pending, progress, isContent) ->
            if (pending && progress == 0f && isContent) {
                viewModel.pendingSearchFocus = false
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }
    // 用户滚动 session（Issue #544）：用户输入开启，滚动停止处理
    // 一次松手吸附后关闭；程序化回顶与锚点恢复不开 session。
    var userScrollSession by remember { mutableStateOf(false) }
    // 锚点恢复是否已消费（Issue #656）：恢复落位前网格位置不是
    // 真相（新鲜网格恒在顶部），位置校正不得拿顶部假象清掉恢复的
    // 手动展开与意图，落位后补跑一次校正。声明提前供位置校正读。
    var restoreConsumed by remember { mutableStateOf(false) }
    // 底栏自动隐藏接线（Issue #627）：代次由脚手架领取，旧帧
    // 回调被控制器代次守卫拦截。整页顶部为网格回顶且搜索
    // 头部展开落稳；回顶动作联合展开搜索与网格回顶，不提前
    // 恢复原图标，等真实位置报告。
    val bottomBarGeneration = LocalWardrobeBottomBarGeneration.current
    val latestBottomBarController by rememberUpdatedState(bottomBarController)
    val latestBottomBarGeneration by rememberUpdatedState(bottomBarGeneration)
    DisposableEffect(bottomBarController, bottomBarGeneration, reduceMotion) {
        val controller = bottomBarController
        if (controller != null && bottomBarGeneration >= 0) {
            controller.registerPageActions(
                generation = bottomBarGeneration,
                scrollToTop = {
                    viewModel.expandSearch()
                    scrollAnchor = WardrobeScrollAnchor()
                    scope.launch {
                        if (reduceMotion) {
                            gridState.scrollToItem(0)
                        } else {
                            gridState.animateScrollToItem(0)
                        }
                    }
                },
                atTopProvider = {
                    gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset == 0 &&
                        viewModel.collapseProgressState.value == 0f
                },
            )
            controller.onPosition(
                bottomBarGeneration,
                gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0 &&
                    viewModel.collapseProgressState.value == 0f,
            )
        }
        onDispose {
            if (controller != null && bottomBarGeneration >= 0) {
                controller.setHold(
                    bottomBarGeneration,
                    WardrobeBottomBarHold.SEARCH,
                    false,
                )
                controller.unregisterPageActions(bottomBarGeneration)
            }
        }
    }
    LaunchedEffect(
        bottomBarController,
        bottomBarGeneration,
        viewModel.searchFocused,
        viewModel.pendingSearchFocus,
    ) {
        if (bottomBarGeneration >= 0) {
            bottomBarController?.setHold(
                bottomBarGeneration,
                WardrobeBottomBarHold.SEARCH,
                viewModel.searchFocused || viewModel.pendingSearchFocus,
            )
        }
    }
    LaunchedEffect(bottomBarController, bottomBarGeneration, gridState) {
        if (bottomBarController == null || bottomBarGeneration < 0) {
            return@LaunchedEffect
        }
        snapshotFlow {
            Triple(
                gridState.firstVisibleItemIndex,
                gridState.firstVisibleItemScrollOffset,
                viewModel.collapseProgressState.value,
            )
        }.collect { (index, offset, progress) ->
            bottomBarController.onPosition(
                bottomBarGeneration,
                index == 0 && offset == 0 && progress == 0f,
            )
        }
    }
    // 离开内容态（加载/空/错误）取消待聚焦并复位收起，
    // 不留残留请求回内容态抢焦点，圆钮也不在无搜索态出现。
    // 本组合还没见过内容时不复位（Issue #656）：进程重建首帧
    // 加载态不是离开内容，恢复的收起/手动展开要留到内容到达；
    // 见过内容后再离开才复位，与原口径一致。
    var hasSeenContent by remember { mutableStateOf(false) }
    LaunchedEffect(uiState is WardrobeUiState.Content) {
        if (uiState is WardrobeUiState.Content) {
            hasSeenContent = true
        } else if (hasSeenContent) {
            viewModel.onLeaveContent()
        }
    }
    // 位置驱动跟手擦洗（Issue #255）：onPreScroll 在网格头 48dp
    // 内消费滚动量驱动目标进度，消费量与头部收缩等额对冲防网格
    // 跳；深处上滑不消费不冒出，回顶后才擦洗展开。程序化回顶与
    // 锚点恢复不走用户输入源，不额外驱动。松手吸附在 onPreFling
    // 与滚动停止处理（Issue #544）。
    val searchNestedScroll = remember(gridState, searchHeaderPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // 底栏状态机观察原始增量只观察不消费（Issue #627）：
                // 与搜索胶囊共用本连接，返回值只有搜索真实消费量。
                if (available.y != 0f && latestSearchEnabled &&
                    !latestSearchFocused && !latestPendingFocus
                ) {
                    val generation = latestBottomBarGeneration
                    if (generation >= 0) {
                        latestBottomBarController?.onUserDrag(
                            generation,
                            with(density) { available.y.toDp().value },
                        )
                    }
                }
                if (available.y != 0f && latestSearchEnabled) {
                    userScrollSession = true
                }
                if (available.y < 0f && latestSearchEnabled &&
                    !latestSearchFocused && !latestPendingFocus
                ) {
                    viewModel.onUserCollapseDrag()
                }
                val result = wardrobeSearchScrub(
                    currentTarget = viewModel.searchTargetProgress,
                    deltaYPx = available.y,
                    headerPx = searchHeaderPx,
                    gridAtTop = gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset == 0,
                    gridInHead = gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset <= searchHeaderPx,
                    manualExpanded = latestManualExpanded,
                    isFocused = latestSearchFocused || latestPendingFocus,
                    enabled = latestSearchEnabled,
                )
                if (result.consumedYPx != 0f) {
                    viewModel.applyScrub(result)
                }
                return Offset(0f, result.consumedYPx)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                // 松手清零累计（Issue #627），惯性不进状态机。
                val generation = latestBottomBarGeneration
                if (generation >= 0) {
                    latestBottomBarController?.onScrollSettled(generation)
                }
                if (!latestSearchEnabled || latestSearchFocused ||
                    latestPendingFocus
                ) {
                    return Velocity.Zero
                }
                userScrollSession = true
                val thresholdPx = with(density) {
                    WARDROBE_SEARCH_FLING_THRESHOLD_DP.dp.toPx()
                }
                val targetBefore = viewModel.searchTargetProgress
                // 吸附继承松手速度：进度速度 = -vy / 头部高。速度在
                // 目标变更前登记，动画收集器消费一次（Issue #544）。
                // 朝顶快甩记待到顶展开，收起态也不再直接 return。
                if (!reduceMotion && searchHeaderPx > 0f) {
                    viewModel.pendingSpringVelocity =
                        (-available.y / searchHeaderPx)
                            .coerceIn(-8f, 8f)
                }
                viewModel.onSearchFling(
                    velocityYPxPerSec = available.y,
                    flingThresholdPxPerSec = thresholdPx,
                    enabled = latestSearchEnabled,
                )
                if (viewModel.searchTargetProgress == targetBefore) {
                    viewModel.pendingSpringVelocity = 0f
                }
                // 不消费甩动量：网格继续惯性，位置真相随后校正目标。
                return Velocity.Zero
            }
        }
    }
    // 网格真实位置校正与松手吸附（Issue #255/#544）：深处（含锚点
    // 恢复落深处、惯性甩入深处）目标收起；惯性回顶兑现待到顶展
    // 开；用户滚动停止时半程吸附收齐、待展开未到顶恢复收起。
    // 聚焦与待聚焦期间不校正，有词可收词不参与。
    LaunchedEffect(gridState) {
        snapshotFlow {
            Triple(
                gridState.firstVisibleItemIndex,
                gridState.firstVisibleItemScrollOffset,
                gridState.isScrollInProgress,
            )
        }.collect { (index, offset, scrolling) ->
            if (!latestSearchEnabled || latestSearchFocused ||
                latestPendingFocus
            ) {
                return@collect
            }
            val atTop = index == 0 && offset == 0
            // 锚点恢复落位前不做位置校正（Issue #656）：新鲜网格
            // 恒在顶部，拿它校正会清掉恢复的手动展开与意图，随后
            // 锚点跳深处再打回收起播动画。落位后恢复 effect 补跑
            // 一次校正；用户已亲手滚动的松手吸附不受此门控。
            if (restoreConsumed) {
                viewModel.onSearchPosition(
                    atTop = atTop,
                    deep = index > 0 || offset > searchHeaderPx,
                )
            }
            if (!scrolling && userScrollSession) {
                userScrollSession = false
                // 慢放无甩动时停稳兜底清零（Issue #627）。
                val generation = latestBottomBarGeneration
                if (generation >= 0) {
                    latestBottomBarController?.onScrollSettled(generation)
                }
                viewModel.onSearchScrollSettled(
                    atTop = atTop,
                    userSession = true,
                    enabled = latestSearchEnabled,
                )
            }
        }
    }
    // 主动改搜索或筛选回顶并清锚点，新结果不从中间开始；数据增删不走这里，
    // 靠网格 key 和锚点保持位置不跳顶。
    fun updateSavedState(
        next: WardrobeSavedState,
        scrollToTop: Boolean = true,
        expand: Boolean = true,
    ) {
        if (expand) viewModel.expandSearch()
        savedState = next
        if (scrollToTop) {
            scrollAnchor = WardrobeScrollAnchor()
            scope.launch { gridState.scrollToItem(0) }
        }
    }
    // 筛选即时生效（Issue #651）：点选、重置、清除筛选、外部
    // 请求共用同一提交口径，立即写保存态与排序、清锚点回顶，
    // 搜索展开或收起状态保持原值；抽屉保持打开，关闭不回滚。
    val appliedFilterCount = wardrobeAppliedFilterCount(
        activeFilter, controller.paramFilter,
    )
    val hasAppliedChips = appliedFilterCount > 0 || sort != WardrobeSort.RECENT
    fun openFilterDrawer() {
        viewModel.openFilterDrawer()
    }
    fun commitFilter(
        category: WardrobeFilter,
        paramFilter: WardrobeParamFilter,
        nextSort: WardrobeSort,
    ) {
        val commit = viewModel.filterCommit(
            query, category, paramFilter, nextSort,
        )
        sortName = commit.sort.name
        updateSavedState(commit.savedState, expand = false)
    }
    fun clearAppliedFilters() {
        val commit = viewModel.clearAppliedFilters(query)
        sortName = commit.sort.name
        updateSavedState(commit.savedState, expand = false)
    }
    var previewEntry by remember { mutableStateOf<WardrobeEntry?>(null) }
    // 照片组状态绑单品 id（Issue #292 终审）：快速切换不串图，
    // 读取失败保留失败态给重试，不冒充单图成功。
    var previewPhotoState by remember {
        mutableStateOf<Triple<String, List<ItemPhoto>, Boolean>?>(null)
    }
    var previewPhotoFailed by remember { mutableStateOf(false) }
    var previewRetrySeq by remember { mutableStateOf(0) }
    LaunchedEffect(previewEntry?.id, previewRetrySeq) {
        val entry = previewEntry ?: return@LaunchedEffect
        previewPhotoState = Triple(entry.id, emptyList(), false)
        previewPhotoFailed = false
        try {
            val photos = itemPhotosFor(entry.id)
            if (previewEntry?.id == entry.id) {
                previewPhotoState = Triple(entry.id, photos, true)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            if (previewEntry?.id == entry.id) {
                previewPhotoState = Triple(entry.id, emptyList(), true)
                previewPhotoFailed = true
            }
        }
    }
    var consumedFilterSeq by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(externalFilterRequest) {
        val request = externalFilterRequest ?: return@LaunchedEffect
        if (request.first <= consumedFilterSeq) return@LaunchedEffect
        consumedFilterSeq = request.first
        val result = viewModel.onExternalFilterRequest(request, savedState)
        updateSavedState(
            result.savedState,
            scrollToTop = result.scrollToTop,
            expand = result.expand,
        )
    }
    // 首次真实内容到达才恢复滚动：加载期不消费锚点，临时空列表不覆盖它。
    // 进详情返回或切 Tab 回来时组合重建，恢复重新执行一次；同一组合内
    // 数据发射不重复恢复，不和用户滚动打架。restoreConsumed 声明在
    // 位置校正 effect 之前（Issue #656）。
    val isContent = uiState is WardrobeUiState.Content
    // 筛选后空结果不消费锚点：结果集为空时先保留待恢复位置，
    // 数据到达或结果非空后再恢复一次，采样也不覆盖它。
    val hasVisibleEntries = visibleEntries.isNotEmpty()
    LaunchedEffect(isContent, hasVisibleEntries) {
        if (isContent && hasVisibleEntries && !restoreConsumed) {
            val (targetIndex, targetOffset) = resolveWardrobeScrollTarget(
                scrollAnchor,
                visibleEntries.map { it.id },
                hasWarning,
                hasAppliedChips,
            )
            if (targetIndex > 0 || targetOffset > 0) {
                gridState.scrollToItem(targetIndex, targetOffset)
            }
            // 滚动落位后才开采样，采样不把恢复前的旧位置写回锚点。
            restoreConsumed = true
            // 落位后补跑一次位置校正（Issue #656）：恢复的手势
            // 状态按真实落位判定，深处手动展开不被打回收起，
            // 深处收起目标已是 1 不播动画，顶部待展开在此兑现。
            if (latestSearchEnabled && !latestSearchFocused &&
                !latestPendingFocus
            ) {
                viewModel.onSearchPosition(
                    atTop = gridState.firstVisibleItemIndex == 0 &&
                        gridState.firstVisibleItemScrollOffset == 0,
                    deep = gridState.firstVisibleItemIndex > 0 ||
                        gridState.firstVisibleItemScrollOffset >
                        searchHeaderPx,
                )
            }
        }
    }
    // 恢复完成后才采样滚动位置。锚点状态没有组合读者，逐帧写入不触发
    // 重组，保存时拿到的就是最新偏移，同行内未停稳也不丢。非内容态
    // （加载骨架）不采样，不覆盖待恢复锚点。
    val latestVisibleIds by rememberUpdatedState(visibleEntries.map { it.id })
    val latestHasWarning by rememberUpdatedState(hasWarning)
    val latestHasChips by rememberUpdatedState(hasAppliedChips)
    val latestIsContent by rememberUpdatedState(isContent)
    LaunchedEffect(gridState, restoreConsumed) {
        if (!restoreConsumed) return@LaunchedEffect
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (!latestIsContent) return@collect
            scrollAnchor = captureWardrobeScrollAnchor(
                index, offset, latestVisibleIds, latestHasWarning, latestHasChips,
            )
        }
    }

    // 飞行共同宿主坐标（Issue #544）：根内容 Column 作宿主，展开
    // 胶囊与标题动作槽报告 LayoutCoordinates，壳用宿主
    // localPositionOf 转换放置，测量与放置同系，状态栏 inset
    // 只算一次。坐标对象身份不变不写状态，飞行中不逐帧写矩形。
    var flightHostCoordinates by remember {
        mutableStateOf<LayoutCoordinates?>(null)
    }
    var capsuleCoordinates by remember {
        mutableStateOf<LayoutCoordinates?>(null)
    }
    var headerActionsCoordinates by remember {
        mutableStateOf<LayoutCoordinates?>(null)
    }
    Box(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                (safeDrawingInsetsOverride ?: WindowInsets.safeDrawing)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        // 常驻层（Issue #255）：标题、搜索、筛选提出网格，
        // 间距逐段对齐原网格结构项，展开态与原基准零差异。
        Column(
            modifier = Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                if (flightHostCoordinates !== coordinates) {
                    flightHostCoordinates = coordinates
                }
            },
        ) {
            Column {
                WardrobeHeader(
                    subtitle = when (uiState) {
                        WardrobeUiState.Loading -> "正在整理衣橱"
                        WardrobeUiState.Empty -> "还没有衣服，先录常穿的"
                        is WardrobeUiState.Error -> "衣橱没能读出来"
                        is WardrobeUiState.Content ->
                            if (controller.isFiltering) {
                                "筛出 ${visibleEntries.size} 件 · 共 $totalCount 件"
                            } else {
                                "共 $totalCount 件"
                            }
                    },
                    isDemo = isDemo,
                    searchCollapseProgressState = viewModel.collapseProgressState,
                    appliedFilterCount = appliedFilterCount,
                    onFilterClick = {
                        if (uiState is WardrobeUiState.Content) openFilterDrawer()
                    },
                    onActionsCoordinates = { coordinates ->
                        if (headerActionsCoordinates !== coordinates) {
                            headerActionsCoordinates = coordinates
                        }
                    },
                )
                if (pendingCount > 0) {
                    Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
                    Box(Modifier.padding(start = WenwenTokens.Wardrobe.pageMargin, end = WenwenTokens.Wardrobe.pageMargin)) {
                        WardrobePendingBanner(
                            pendingCount = pendingCount,
                            onClick = { onNavigate(WenwenRoute.PendingConfirm) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
            when (uiState) {
                WardrobeUiState.Loading -> WardrobeSearchAndFilters(
                    query = query,
                    onQueryChange = {},
                    appliedFilterCount = appliedFilterCount,
                    onFilterClick = {},
                    enabled = false,
                    modifier = Modifier.padding(start = WenwenTokens.Wardrobe.pageMargin, end = WenwenTokens.Wardrobe.pageMargin),
                )
                is WardrobeUiState.Content -> WardrobeSearchAndFilters(
                    query = query,
                    onQueryChange = {
                        updateSavedState(savedState.copy(query = it))
                    },
                    appliedFilterCount = appliedFilterCount,
                    onFilterClick = { openFilterDrawer() },
                    enabled = true,
                    collapseProgressState = viewModel.collapseProgressState,
                    onCapsuleCoordinates = { coordinates ->
                        if (capsuleCoordinates !== coordinates) {
                            capsuleCoordinates = coordinates
                        }
                    },
                    focusRequester = searchFocusRequester,
                    onSearchFocusChanged = { focused ->
                        viewModel.onSearchFocusChanged(focused)
                    },
                    modifier = Modifier.padding(start = WenwenTokens.Wardrobe.pageMargin, end = WenwenTokens.Wardrobe.pageMargin),
                )
                else -> Unit
            }
            // 类别行（Issue #651 A2）：搜索框下七项类别，点类别进
            // 该类二级页；有筛选时右侧固定「清除筛选」。搜索收起
            // 进度驱动整行高度回收，收满完全隐藏不占位；不进搜索
            // 胶囊飞行坐标树，只消费横向手势。
            if (uiState is WardrobeUiState.Content) {
                val progressState = viewModel.collapseProgressState
                Box(
                    Modifier.fillMaxWidth().clipToBounds()
                        .layout { measurable, constraints ->
                            val rowPx = (
                                WenwenTokens.Wardrobe.categoryRowHeight
                                    .toPx() * (1f - progressState.value)
                                ).roundToInt()
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minHeight = rowPx,
                                    maxHeight = rowPx,
                                ),
                            )
                            layout(placeable.width, rowPx) {
                                placeable.place(0, 0)
                            }
                        }
                        .graphicsLayer { alpha = 1f - progressState.value },
                ) {
                    WardrobeCategoryRow(
                        activeFilter = activeFilter,
                        showClear = hasAppliedChips,
                        onOpenCategory = onOpenCategory,
                        onClearFilters = { clearAppliedFilters() },
                        modifier = Modifier.padding(
                            start = WenwenTokens.Wardrobe.pageMargin,
                            end = WenwenTokens.Wardrobe.pageMargin,
                        ),
                    )
                }
            }
            // 网格顶部间距静态补偿（Issue #544）：contentPadding.top
            // 恒 0，展开态搜索行与网格间距 14 由 layout 阶段读进度
            // 的间隔节点给出，收起收到 0 不与标题下 Spacer 叠加；
            // 空/错误态无搜索层，标题下 14 已由 Spacer 给出。
            if (uiState is WardrobeUiState.Content ||
                uiState is WardrobeUiState.Loading
            ) {
                val progressState = viewModel.collapseProgressState
                Spacer(
                    Modifier.layout { measurable, constraints ->
                        val gapPx = (
                            WenwenTokens.Wardrobe.searchGridGap.toPx() *
                                (1f - progressState.value)
                            ).roundToInt()
                        val placeable = measurable.measure(
                            constraints.copy(
                                minHeight = gapPx,
                                maxHeight = gapPx,
                            ),
                        )
                        layout(placeable.width, gapPx) {
                            placeable.place(0, 0)
                        }
                    },
                )
            }
            // 双列错落瀑布流（Issue #522）：卡片图高按品类与衣长
            // 定高，搜索胶囊与筛选行常驻网格外不随滚动抖动。
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.weight(1f).nestedScroll(searchNestedScroll),
                contentPadding = PaddingValues(
                    start = WenwenTokens.Wardrobe.pageMargin,
                    end = WenwenTokens.Wardrobe.pageMargin,
                    top = 0.dp,
                    // 收起为底栏留白 92+导航栏；键盘打开改取 ime+16，不留底栏空洞
                    bottom = wenwenBottomContentPadding(
                        bottomOccupied = WenwenTokens.BottomBar.contentBottomPadding,
                        imeBottomSpacing = WenwenTokens.Spacing.contentGap,
                    ),
                ),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Wardrobe.gridColumnGap),
                verticalItemSpacing = WenwenTokens.Spacing.cardGap,
            ) {
            when (val state = uiState) {
                WardrobeUiState.Loading -> {
                    item(
                        key = "wardrobe:loading",
                        contentType = "wardrobe:loading-row",
                        span = StaggeredGridItemSpan.FullLine,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = colors.textSecondary,
                                modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                            )
                            Spacer(Modifier.size(WenwenTokens.Spacing.compactGap))
                            Text(
                                "正在整理衣橱",
                                style = WenwenTokens.Typography.caption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    items(
                        count = 6,
                        key = { index -> "wardrobe:skeleton:$index" },
                        contentType = { "wardrobe:skeleton-cell" },
                    ) { index -> WardrobeSkeletonCell(index) }
                }
                WardrobeUiState.Empty -> {
                    item(
                        key = "wardrobe:empty",
                        contentType = "wardrobe:empty-row",
                        span = StaggeredGridItemSpan.FullLine,
                    ) {
                        WardrobeGuideCard(
                            title = "衣橱还是空的",
                            message = "先录常穿的衣服，有上装和下装，或一件连衣裙，就能开始出搭配，不用一次录完。",
                            actionLabel = "开始录入",
                            onAction = { onNavigate(WenwenRoute.Import) },
                        )
                    }
                }
                is WardrobeUiState.Error -> {
                    item(
                        key = "wardrobe:error",
                        contentType = "wardrobe:error-row",
                        span = StaggeredGridItemSpan.FullLine,
                    ) {
                        WardrobeGuideCard(
                            title = "没能读出衣橱",
                            message = state.message,
                            actionLabel = "重新读取",
                            onAction = onRetry,
                        )
                    }
                }
                is WardrobeUiState.Content -> {
                    state.warning?.let { warning ->
                        item(
                            key = "wardrobe:warning",
                            contentType = "wardrobe:warning-row",
                            span = StaggeredGridItemSpan.FullLine,
                        ) {
                            WardrobeWarningBar(
                                warning = warning,
                                canRetry = state.canRetryWarning,
                                onRetry = onRetry,
                            )
                        }
                    }
                    // 已选胶囊行（Issue #361）：有已应用筛选或非默认排序才出现，
                    // 在网格内随内容滚动，收起态靠筛选角标持续提示。
                    if (hasAppliedChips) {
                        item(
                            key = "wardrobe:selected-capsules",
                            contentType = "wardrobe:selected-capsules-row",
                            span = StaggeredGridItemSpan.FullLine,
                        ) {
                            WardrobeAppliedChipsRow(
                                category = activeFilter,
                                paramFilter = controller.paramFilter,
                                sort = sort,
                                onRemoveCategory = {
                                    updateSavedState(
                                        wardrobeSavedStateOf(
                                            query, WardrobeFilter.ALL,
                                            controller.paramFilter,
                                        ),
                                        scrollToTop = false, expand = false,
                                    )
                                },
                                onRemoveParamField = { field ->
                                    updateSavedState(
                                        wardrobeSavedStateOf(
                                            query, activeFilter,
                                            clearFilterField(
                                                controller.paramFilter, field,
                                            ),
                                        ),
                                        scrollToTop = false, expand = false,
                                    )
                                },
                                onRemoveSort = {
                                    sortName = WardrobeSort.RECENT.name
                                },
                            )
                        }
                    }
                    if (visibleEntries.isEmpty()) {
                        item(
                            key = "wardrobe:no-results",
                            contentType = "wardrobe:no-results-row",
                            span = StaggeredGridItemSpan.FullLine,
                        ) {
                            WardrobeNoResult(
                                reason = emptyReason
                                    ?: WardrobeEmptyReason.CATEGORY_EMPTY,
                                query = query,
                                filterLabel = activeFilter.label,
                                onClear = {
                                    // 清空只清当前空因：搜索无结果只清搜索，
                                    // 筛选无结果清品类与参数，互不误清（Issue #361）。
                                    when (emptyReason) {
                                        WardrobeEmptyReason.SEARCH_NO_RESULT ->
                                            updateSavedState(
                                                savedState.copy(query = ""),
                                            )
                                        WardrobeEmptyReason.FILTER_NO_RESULT ->
                                            clearAppliedFilters()
                                        else -> updateSavedState(
                                            WardrobeSavedState(),
                                        )
                                    }
                                },
                                onOpenFilter = { openFilterDrawer() },
                                onImportClick = { onNavigate(WenwenRoute.Import) },
                            )
                        }
                    } else {
                        // 网格连续排单品（我的风格移设置页，Issue #236），
                        // 不再在首屏六件后插口行和留白。
                        items(
                            visibleEntries,
                            key = { "wardrobe:item:${it.id}" },
                            contentType = { WenwenLazyContentType.ITEM_CARD },
                        ) { entry ->
                            WardrobeItemCell(
                                sharedTransition = sharedTransition,
                                entry = entry,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                onClick = { onOpenItem(entry.id) },
                                onEdit = onEditItem?.let { edit -> { edit(entry.id) } },
                                onUseInOutfit = onUseInOutfit?.let { use ->
                                    { use(entry.id) }
                                },
                                onDelete = { onDeleteRequested(entry.id) },
                                onPreview = { previewEntry = entry },
                            )
                        }
                    }
                }
            }
            }
        }
        // 飞行胶囊壳（Issue #255/#544）：展开整行矩形与标题行图标
        // 格在共同宿主局部坐标插值一镜到底，状态栏 inset 只算一
        // 次；飞行途中只放图标与淡出提示/原词，不放活输入框。
        // 落稳标题行后点它原地展开聚焦原词。进度只驱动本浮层。
        if (uiState is WardrobeUiState.Content) {
            WardrobeSearchFlightShell(
                progressState = viewModel.collapseProgressState,
                hostCoordinates = flightHostCoordinates,
                capsuleCoordinates = capsuleCoordinates,
                headerActionsCoordinates = headerActionsCoordinates,
                query = query,
                appliedFilterCount = appliedFilterCount,
                onCollapsedClick = { viewModel.onCollapsedSearchClicked() },
            )
        }
        if (viewModel.filterDrawerOpen) {
            WardrobeFilterDrawer(
                category = activeFilter,
                paramFilter = controller.paramFilter,
                sort = sort,
                categoryCounts = remember(entries) {
                    wardrobeCategoryCounts(entries.map { it.category })
                },
                onCommit = { category, paramFilter, nextSort ->
                    commitFilter(category, paramFilter, nextSort)
                },
                onReset = { clearAppliedFilters() },
                onDismiss = { viewModel.dismissFilterDrawer() },
            )
        }
        previewEntry?.let { entry ->
            WardrobeLongPressPreview(
                entry = entry,
                photos = previewPhotoState
                    ?.takeIf { it.first == entry.id }?.second.orEmpty(),
                photosLoaded = previewPhotoState
                    ?.takeIf { it.first == entry.id }?.third == true,
                photosFailed = previewPhotoFailed,
                onRetryPhotos = { previewRetrySeq++ },
                isDemo = isDemo,
                reduceMotion = reduceMotion,
                photoFileFor = photoFileFor,
                onDismiss = {
                    previewEntry = null
                    previewPhotoState = null
                    previewPhotoFailed = false
                },
                onOpenDetail = {
                    previewEntry = null
                    previewPhotoState = null
                    previewPhotoFailed = false
                    onOpenItem(entry.id)
                },
                onEdit = onEditItem?.let { edit ->
                    {
                        previewEntry = null
                        previewPhotoState = null
                        previewPhotoFailed = false
                        edit(entry.id)
                    }
                },
                onUseInOutfit = onUseInOutfit?.let { use ->
                    {
                        previewEntry = null
                        previewPhotoState = null
                        previewPhotoFailed = false
                        use(entry.id)
                    }
                },
                onDelete = {
                    previewEntry = null
                    previewPhotoState = null
                    previewPhotoFailed = false
                    onDeleteRequested(entry.id)
                },
            )
        }
        if (actionMessage != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = WenwenTokens.Spacing.pageMargin,
                        end = WenwenTokens.Spacing.pageMargin,
                        bottom = wenwenBottomContentPadding(
                            bottomOccupied = WenwenTokens.BottomBar.contentBottomPadding,
                            imeBottomSpacing = WenwenTokens.Spacing.contentGap,
                        ),
                    )
                    .fillMaxWidth()
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.primaryButton)
                    .padding(
                        horizontal = WenwenTokens.Spacing.pageMargin,
                        vertical = WenwenTokens.Spacing.compactGap,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    WenwenTokens.Spacing.cardGap,
                ),
            ) {
                Text(
                    actionMessage,
                    style = WenwenTokens.Typography.caption,
                    color = colors.onPrimaryButton,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                DeleteBarAction(
                    label = "知道了",
                    description = "关闭提示",
                    onClick = onDismissActionMessage,
                )
            }
        }
        if (deleteState !is WardrobeDeleteState.Idle) {
            WardrobeDeleteBar(
                deleteState = deleteState,
                onUndo = onUndoDelete,
                onRetryAction = {
                    val failed = deleteState as? WardrobeDeleteState.Failed
                    if (failed?.operation == WardrobeDeleteOperation.DELETE) {
                        onDeleteRequested(failed.id)
                    } else {
                        onUndoDelete()
                    }
                },
                onDismiss = onDismissDeleteNotice,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = WenwenTokens.Spacing.pageMargin,
                        end = WenwenTokens.Spacing.pageMargin,
                        bottom = wenwenBottomContentPadding(
                            bottomOccupied = WenwenTokens.BottomBar.contentBottomPadding,
                            imeBottomSpacing = WenwenTokens.Spacing.contentGap,
                        ),
                    ),
            )
        }
    }
}

/**
 * 搜索飞行胶囊壳（Issue #255/#544）：进度只驱动本浮层。展开矩形
 * 与标题行图标格经共同宿主 localPositionOf 转到宿主局部坐标，
 * 测量与放置同系，状态栏 inset 只算一次，落点不再恒低。坐标
 * 对象由宿主 remember 持有，身份不变不写状态；飞行中两端位置
 * 恒定，矩形不逐帧回写。飞行途中只放图标与淡出提示/原词，
 * 落稳标题行后点它原地展开聚焦原词。
 */
@Composable
private fun WardrobeSearchFlightShell(
    progressState: State<Float>,
    hostCoordinates: LayoutCoordinates?,
    capsuleCoordinates: LayoutCoordinates?,
    headerActionsCoordinates: LayoutCoordinates?,
    query: String,
    appliedFilterCount: Int = 0,
    onCollapsedClick: () -> Unit,
) {
    val progress = progressState.value
    var lastRects by remember {
        mutableStateOf<Pair<WardrobeSearchRect, WardrobeSearchRect>?>(null)
    }
    if (progress <= 0f) return
    val colors = LocalWenwenColors.current
    val density = LocalDensity.current
    val slotPx = with(density) { WenwenTokens.Size.touchLarge.toPx() }
    val capsuleHeightPx = with(density) {
        WenwenTokens.Wardrobe.searchCapsuleHeight.toPx()
    }
    val collapsedWidthPx = with(density) {
        (WenwenTokens.Wardrobe.searchIconLeftPaddingCollapsed * 2 +
            WenwenTokens.Wardrobe.searchIconCollapsedSize).toPx()
    }
    // 坐标兜底（Issue #549）：坐标一帧未 attach 时用最近一次有效
    // 两端矩形继续画，不让外壳与真输入框同帧消失留空帧；从未
    // 量到坐标（首帧）才不画，此时标题行筛选钮已在。
    val host = hostCoordinates?.takeIf { it.isAttached }
    val capsule = capsuleCoordinates?.takeIf { it.isAttached }
    val actions = headerActionsCoordinates?.takeIf { it.isAttached }
    val measuredRects = if (host != null && capsule != null &&
        actions != null
    ) {
        val capsulePos = host.localPositionOf(capsule, Offset.Zero)
        val actionsPos = host.localPositionOf(actions, Offset.Zero)
        val actionsRight = actionsPos.x + actions.size.width
        val endLeft = actionsRight - slotPx * 2 +
            (slotPx - collapsedWidthPx) / 2f
        val endTop = actionsPos.y + (slotPx - capsuleHeightPx) / 2f
        WardrobeSearchRect(
            left = capsulePos.x,
            top = capsulePos.y,
            right = capsulePos.x + capsule.size.width,
            bottom = capsulePos.y + capsule.size.height,
        ) to WardrobeSearchRect(
            left = endLeft,
            top = endTop,
            right = endLeft + collapsedWidthPx,
            bottom = endTop + capsuleHeightPx,
        )
    } else {
        null
    }
    if (measuredRects != null && measuredRects != lastRects) {
        SideEffect { lastRects = measuredRects }
    }
    val (startRect, endRect) = measuredRects ?: lastRects ?: return
    val rect = wardrobeSearchRectLerp(startRect, endRect, progress)
    val iconSize = WenwenTokens.Wardrobe.searchIconExpandedSize +
        (WenwenTokens.Wardrobe.searchIconCollapsedSize -
            WenwenTokens.Wardrobe.searchIconExpandedSize) * progress
    val iconLeft = WenwenTokens.Wardrobe.searchIconLeftPaddingExpanded +
        (WenwenTokens.Wardrobe.searchIconLeftPaddingCollapsed -
            WenwenTokens.Wardrobe.searchIconLeftPaddingExpanded) * progress
    // 胶囊底色与描边共用一条尾段淡出曲线（Issue #626）。
    val capsuleAlpha = wardrobeSearchBackgroundAlpha(
        progress,
        WenwenTokens.Alpha.searchCapsuleBackground,
    )
    Box(
        modifier = Modifier
            .offset {
                IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
            }
            .size(
                width = with(density) { rect.width.toDp() },
                height = with(density) { rect.height.toDp() },
            )
            .clip(
                RoundedCornerShape(
                    WenwenTokens.Wardrobe.searchCapsuleRadius,
                ),
            )
            .background(
                colors.surface.copy(alpha = capsuleAlpha),
            )
            // 描边与底色共用同一 alpha（Issue #626）：飞行尾段
            // 同步淡出，中间帧描边不先于底色消失，落稳同归零
            // 只剩裸图标，与展开静态同形（surface 底加
            // outlineStrong 1dp 描边）。
            .border(
                1.dp,
                colors.outlineStrong.copy(alpha = capsuleAlpha),
                RoundedCornerShape(
                    WenwenTokens.Wardrobe.searchCapsuleRadius,
                ),
            )
            .then(
                if (progress >= 1f) {
                    Modifier.clickable { onCollapsedClick() }.semantics {
                        role = Role.Button
                        contentDescription = "搜索"
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Icon(
            painterResource(R.drawable.ic_search),
            contentDescription = null,
            // tint 与胶囊底尾段同区间连续插值（Issue #549），
            // 落点不再一帧由灰变黑，展开起始反向同样连续。
            tint = lerp(
                colors.textSecondary,
                colors.textPrimary,
                wardrobeSearchIconTintFraction(progress),
            ),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = iconLeft)
                .size(iconSize),
        )
        val hintAlpha = wardrobeSearchHintAlpha(progress)
        if (hintAlpha > 0f) {
            Text(
                query.ifEmpty { "搜索单品、颜色、标签" },
                style = if (query.isEmpty()) {
                    WenwenTokens.Typography.captionCompact
                } else {
                    WenwenTokens.Typography.body
                },
                color = (if (query.isEmpty()) {
                    colors.textSecondary
                } else {
                    colors.textPrimary
                }).copy(alpha = hintAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(
                        start = iconLeft + iconSize +
                            WenwenTokens.Spacing.compactGap,
                        // 有词预留清空钮位（Issue #549），文字可用
                        // 宽与真输入框一致，交接不跳宽。
                        end = if (query.isEmpty()) {
                            WenwenTokens.Spacing.cardGap
                        } else {
                            WenwenTokens.Spacing.microGap +
                                WenwenTokens.Spacing.minTouchTarget
                        },
                    ),
            )
        }
        // 清空钮视觉副本（Issue #549）：有词飞行中画，进度前
        // 25% 淡出；不可点、无语义，落稳真输入框自己的清空钮
        // 接管，交接不突然冒出。
        val clearAlpha = wardrobeSearchClearAlpha(progress)
        if (query.isNotEmpty() && clearAlpha > 0f) {
            Icon(
                painterResource(R.drawable.ic_skip),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        end = WenwenTokens.Spacing.microGap +
                            (WenwenTokens.Spacing.minTouchTarget -
                                WenwenTokens.Size.iconMedium) / 2,
                    )
                    .size(WenwenTokens.Size.iconMedium)
                    .graphicsLayer { alpha = clearAlpha },
            )
        }
    }
    // 筛选钮单图标飞行（Issue #549）：飞行中只画一个无语义、
    // 不可点的视觉副本，矩形从搜索行右格插值到标题行右格，
    // 角标随整钮移动；静态两处只在端点画，不再双影交叉淡化。
    if (progress < 1f) {
        val gapPx = with(density) { WenwenTokens.Spacing.tinyGap.toPx() }
        val startCenterY = (startRect.top + startRect.bottom) / 2f
        val endCenterY = (endRect.top + endRect.bottom) / 2f
        val filterRect = wardrobeSearchRectLerp(
            WardrobeSearchRect(
                left = startRect.right + gapPx,
                top = startCenterY - slotPx / 2f,
                right = startRect.right + gapPx + slotPx,
                bottom = startCenterY + slotPx / 2f,
            ),
            WardrobeSearchRect(
                left = endRect.right + (slotPx - collapsedWidthPx) / 2f,
                top = endCenterY - slotPx / 2f,
                right = endRect.right +
                    (slotPx - collapsedWidthPx) / 2f + slotPx,
                bottom = endCenterY + slotPx / 2f,
            ),
            progress,
        )
        Box(
            modifier = Modifier.offset {
                IntOffset(
                    filterRect.left.roundToInt(),
                    filterRect.top.roundToInt(),
                )
            },
        ) {
            WardrobeFilterIconButton(
                appliedCount = appliedFilterCount,
                enabled = false,
                interactive = false,
                visualAlignment = Alignment.Center,
            )
        }
    }
}

/**
 * 衣橱顶栏（Issue #401 方案 C）：一级共享 Header，边距 16、标题
 * 24sp；搜索行与网格内容边距保留 13 登记为有意差异。收起后
 * 搜索胶囊飞入标题行左图标格（壳在根层绘制，Issue #255），
 * 筛选图标进右格带已应用角标；动作槽宽随进度展开，右缘恒定
 * 供飞行落点实测。
 */
@Composable
private fun WardrobeHeader(
    subtitle: String,
    isDemo: Boolean,
    /** 收起进度 State：0 展开不占位，1 双图标进标题行，延迟读取。 */
    searchCollapseProgressState: State<Float>? = null,
    appliedFilterCount: Int = 0,
    onFilterClick: () -> Unit = {},
    onActionsCoordinates: (LayoutCoordinates) -> Unit = {},
) {
    WenwenPrimaryHeader(
        title = "我的衣橱",
        subtitle = subtitle,
        isDemo = isDemo,
        modifier = Modifier.padding(horizontal = WenwenTokens.Header.sideMargin),
    ) {
        // 双格各 48x48dp 热区并排，展开态整段不占宽；左格留给
        // 飞行胶囊落位，右格筛选图标飞行承接、落稳静态画。槽宽在 layout
        // 阶段读进度 State，只 relayout 本槽不重组标题行（#544）。
        Box(
            modifier = Modifier.layout { measurable, constraints ->
                val progress = searchCollapseProgressState?.value ?: 0f
                val widthPx = (
                    WenwenTokens.Size.touchLarge.toPx() * 2f * progress
                    ).roundToInt()
                val heightPx = WenwenTokens.Size.touchLarge.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = widthPx,
                        maxWidth = widthPx,
                        minHeight = heightPx,
                        maxHeight = heightPx,
                    ),
                )
                layout(widthPx, heightPx) { placeable.place(0, 0) }
            }.onGloballyPositioned { coordinates ->
                onActionsCoordinates(coordinates)
            },
        ) {
            val searchCollapseProgress =
                searchCollapseProgressState?.value ?: 0f
            // 静态筛选钮只在收起端点画（Issue #549），飞行中由
            // 飞行层单图标承接，不与搜索行筛选钮双影交叉淡化。
            if (searchCollapseProgress >= 1f) {
                Box(
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    // 筛选图标在 48 格内居中，与飞入胶囊图标同中心线
                    // （胶囊高 40 居中、双图标 24 中心同在格心）。
                    WardrobeFilterIconButton(
                        appliedCount = appliedFilterCount,
                        onClick = onFilterClick,
                        visualAlignment = Alignment.Center,
                    )
                }
            }
        }
    }
}

/**
 * 筛选图标钮（Issue #361/#626）：展开、收起与飞行副本三处同形。
 * 48x48dp 热区，24dp 描边漏斗矢量（ic_filter_funnel，线宽 1.8
 * 圆头）tint textPrimary，与收起态搜索图标同尺寸同色同线宽，
 * 不再带圆圈底；角标只数已应用筛选，0 项不显示，不单独获焦。
 */
@Composable
private fun WardrobeFilterIconButton(
    appliedCount: Int,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    visualAlignment: Alignment = Alignment.TopCenter,
    /** 飞行视觉副本（Issue #549）：不可点、不进语义树。 */
    interactive: Boolean = true,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier.size(WenwenTokens.Size.touchLarge)
            .then(
                if (interactive && onClick != null) {
                    Modifier.clickable(enabled = enabled) { onClick() }
                        .semantics {
                            role = Role.Button
                            contentDescription = if (appliedCount > 0) {
                                "筛选，已应用 $appliedCount 项"
                            } else {
                                "筛选"
                            }
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = visualAlignment,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                painterResource(R.drawable.ic_filter_funnel),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(
                    WenwenTokens.Wardrobe.searchIconCollapsedSize,
                ),
            )
            if (appliedCount > 0) {
                Box(
                    modifier = Modifier.offset(x = WenwenTokens.Wardrobe.filterBadgeOffsetX, y = WenwenTokens.Wardrobe.filterBadgeOffsetY)
                        .heightIn(min = WenwenTokens.Wardrobe.filterBadgeMinHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.primaryButton)
                        .padding(horizontal = WenwenTokens.Spacing.tinyGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$appliedCount",
                        style = WenwenTokens.Typography.badgeLabel,
                        color = colors.onPrimaryButton,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 顶部展开态一行（Issue #361/#255/#626）：搜索胶囊加筛选钮，
 * 条件全部进底部抽屉。行高 48dp 随收起进度收到 0，胶囊高 40
 * 全胶囊圆角 20、图标 20、surface 底加 outlineStrong 1dp
 * 描边与飞行壳同形；展开落稳才挂真输入
 * 框，飞行途中整行让位给根层飞行壳，筛选钮单图标飞行。筛选
 * 已选胶囊行在网格内常驻不联动。
 */
@Composable
private fun WardrobeSearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    appliedFilterCount: Int,
    onFilterClick: () -> Unit,
    enabled: Boolean,
    collapseProgressState: State<Float>? = null,
    onCapsuleCoordinates: (LayoutCoordinates) -> Unit = {},
    focusRequester: FocusRequester? = null,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    // 行高在 layout 阶段读进度 State（Issue #544），只 relayout
    // 本行；内层小子树读进度切真输入框与筛选钮端点。
    val collapseProgress = collapseProgressState?.value ?: 0f
    Box(
        modifier = modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                val progress = collapseProgressState?.value ?: 0f
                val heightPx = (
                    WenwenTokens.Wardrobe.searchHeaderHeight.toPx() *
                        (1f - progress)
                    ).roundToInt()
                // 子行恒按展开高测量，胶囊占位几何不随行高收缩
                // 漂移，飞行起点两端恒定（Issue #544）；外层只
                // 改变占位高并裁剪。
                val fullHeightPx = WenwenTokens.Wardrobe
                    .searchHeaderHeight.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(
                        minHeight = fullHeightPx,
                        maxHeight = fullHeightPx,
                    ),
                )
                layout(placeable.width, heightPx.coerceAtLeast(0)) {
                    placeable.place(0, 0)
                }
            }
            .clipToBounds(),
    ) {
        // 占位恒组合测飞行起点：收起态行高 0 裁剪，矩形仍可测。
        run {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(WenwenTokens.Wardrobe.searchHeaderHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
            ) {
                // 胶囊占位恒组合报告坐标作飞行起点（宿主局部转换
                // 在壳内做，Issue #544）；展开态画真胶囊，飞行中
                // 透明让位飞行壳，尺寸不随进度变。
                Box(
                    modifier = Modifier.weight(1f)
                        .height(WenwenTokens.Wardrobe.searchCapsuleHeight)
                        .onGloballyPositioned { coordinates ->
                            onCapsuleCoordinates(coordinates)
                        }
                        .then(
                            if (collapseProgress == 0f) {
                                Modifier.clip(
                                    RoundedCornerShape(
                                        WenwenTokens.Wardrobe.searchCapsuleRadius,
                                    ),
                                ).background(colors.surface)
                                    .border(
                                        1.dp,
                                        colors.outlineStrong,
                                        RoundedCornerShape(
                                            WenwenTokens.Wardrobe
                                                .searchCapsuleRadius,
                                        ),
                                    )
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (collapseProgress == 0f) {
                                Modifier.semantics {
                                    contentDescription = "搜索框"
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (collapseProgress == 0f) {
                        Row(
                            modifier = Modifier.fillMaxSize()
                                .padding(
                                    start = WenwenTokens.Wardrobe
                                        .searchIconLeftPaddingExpanded,
                                    end = WenwenTokens.Spacing.microGap,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(
                                WenwenTokens.Spacing.compactGap,
                            ),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(
                                    WenwenTokens.Wardrobe.searchIconExpandedSize,
                                ),
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        "搜索单品、颜色、标签",
                                        style = WenwenTokens.Typography.captionCompact,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = onQueryChange,
                                    enabled = enabled,
                                    singleLine = true,
                                    textStyle = WenwenTokens.Typography.body
                                        .copy(color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.textPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                        .then(
                                            if (focusRequester != null) {
                                                Modifier.focusRequester(focusRequester)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .onFocusChanged {
                                            onSearchFocusChanged(it.isFocused)
                                        }
                                        .semantics {
                                            contentDescription = "搜索单品、颜色、标签"
                                        },
                                )
                            }
                            if (query.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(WenwenTokens.Spacing.minTouchTarget)
                                        .clickable(enabled = enabled) {
                                            onQueryChange("")
                                        }
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "清空搜索"
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_skip),
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(
                                            WenwenTokens.Size.iconMedium,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                // 静态筛选钮只在展开端点画（Issue #549），飞行中
                // 由飞行层单图标承接；占位恒留，胶囊宽不跳。
                if (collapseProgress == 0f) {
                    WardrobeFilterIconButton(
                        appliedCount = appliedFilterCount,
                        onClick = onFilterClick,
                        enabled = enabled,
                        visualAlignment = Alignment.Center,
                    )
                } else {
                    Spacer(
                        Modifier.size(WenwenTokens.Size.touchLarge),
                    )
                }
            }
        }
    }
}

/**
 * 类别行（Issue #651 A2）：全部/外套/上衣/下装/鞋/包/配饰
 * 横滑单行，点类别进该类二级页（不是筛选）；当前筛选品类
 * 高亮。有筛选或非默认排序时右侧固定「清除筛选」按钮，
 * 点按即清品类、参数与排序，保留搜索词。
 */
@Composable
internal fun WardrobeCategoryRow(
    activeFilter: WardrobeFilter,
    showClear: Boolean,
    onOpenCategory: (WardrobeCategory) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .height(WenwenTokens.Wardrobe.categoryRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            WenwenTokens.Spacing.chipGap,
        ),
    ) {
        Row(
            modifier = Modifier.weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(
                WenwenTokens.Spacing.chipGap,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WardrobeCategory.entries.forEach { category ->
                WardrobeChip(
                    label = category.label,
                    selected = activeFilter == category.filter,
                    onClick = { onOpenCategory(category) },
                )
            }
        }
        if (showClear) {
            WardrobeChip(
                label = "清除筛选",
                selected = false,
                onClick = onClearFilters,
            )
        }
    }
}

/**
 * 已选胶囊行（Issue #361）：横滑单行逐项可删；整体清除走
 * 类别行右侧「清除筛选」（Issue #651），不在此重复入口。
 * 排序非默认单独以胶囊摘要，不混进角标数量。
 */
@Composable
private fun WardrobeAppliedChipsRow(
    category: WardrobeFilter,
    paramFilter: WardrobeParamFilter,
    sort: WardrobeSort,
    onRemoveCategory: () -> Unit,
    onRemoveParamField: (String) -> Unit,
    onRemoveSort: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
    ) {
        Row(
            modifier = Modifier.weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (category != WardrobeFilter.ALL) {
                WardrobeChip(
                    label = "品类·${category.label} ×",
                    selected = true,
                    onClick = onRemoveCategory,
                )
            }
            activeFilterChips(paramFilter).forEach { (field, label) ->
                WardrobeChip(
                    label = "$label ×",
                    selected = true,
                    onClick = { onRemoveParamField(field) },
                )
            }
            wardrobeSortSummary(sort)?.let { summary ->
                WardrobeChip(
                    label = "排序·$summary ×",
                    selected = true,
                    onClick = onRemoveSort,
                )
            }
        }
    }
}

private fun activeFilterChips(filter: WardrobeParamFilter): List<Pair<String, String>> =
    buildList {
        if (filter.seasons.isNotEmpty()) {
            add(
                TagParamField.SEASONS to "季节·" +
                    filter.seasons.sortedBy { it.ordinal }
                        .joinToString("") { seasonShortLabel(it) },
            )
        }
        filter.colorFamily?.let { add(TagParamField.COLOR_FAMILY to "色系·${it.label}") }
        filter.subcategory?.let { add(TagParamField.SUBCATEGORY to "子品类·${it.label}") }
        filter.pattern?.let { add(TagParamField.PATTERN to "图案·${it.label}") }
        filter.length?.let { add(TagParamField.LENGTH to "长度·${it.label}") }
        filter.silhouette?.let { add(TagParamField.SILHOUETTE to "廓形·${it.label}") }
        filter.warmth?.let { add(TagParamField.WARMTH to "保暖度·$it") }
        filter.styleTag?.let { add(TagParamField.STYLE_TAGS to "风格·${it.label}") }
        filter.occasion?.let { add(TagParamField.OCCASIONS to "场合·${it.label}") }
        filter.formality?.let { add(TagParamField.FORMALITY to "正式度·$it") }
    }

/**
 * 筛选底部抽屉即时生效（Issue #651）：品类、季节、色系、参数、
 * 排序点选即筛，抽屉保持打开；重置即清，底部只留重置，无
 * 应用/取消按钮；点外、下拉、系统返回只关抽屉不回滚。品类
 * 胶囊带全量真实件数。载体沿用 Material3 ModalBottomSheet。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WardrobeFilterDrawer(
    category: WardrobeFilter,
    paramFilter: WardrobeParamFilter,
    sort: WardrobeSort,
    categoryCounts: Map<WardrobeCategory, Int>,
    onCommit: (WardrobeFilter, WardrobeParamFilter, WardrobeSort) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.pageBackground,
    ) {
        WardrobeFilterDrawerContent(
            category = category,
            paramFilter = paramFilter,
            sort = sort,
            categoryCounts = categoryCounts,
            onCommit = onCommit,
            onReset = onReset,
        )
    }
}

/** 抽屉内容独立成件，截图基准直接截内容，不依赖弹层窗口时序。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WardrobeFilterDrawerContent(
    category: WardrobeFilter,
    paramFilter: WardrobeParamFilter,
    sort: WardrobeSort,
    categoryCounts: Map<WardrobeCategory, Int> = emptyMap(),
    onCommit: (WardrobeFilter, WardrobeParamFilter, WardrobeSort) -> Unit,
    onReset: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val param = paramFilter
    val filterCount = wardrobeAppliedFilterCount(category, paramFilter)
    fun setParam(next: WardrobeParamFilter) = onCommit(category, next, sort)
    Column(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = WenwenTokens.Wardrobe.pageMargin)
            .padding(bottom = WenwenTokens.Spacing.pageMargin),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "筛选",
                style = WenwenTokens.Typography.bodyStrong,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (filterCount > 0) {
                    "已选 $filterCount 项"
                } else {
                    "未选条件"
                },
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.inlineGap))
        Column(
            modifier = Modifier.heightIn(max = WenwenTokens.Wardrobe.filterDrawerMaxHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
        ) {
            DrawerSectionTitle("品类")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
            ) {
                WardrobeCategory.entries.forEach { item ->
                    WardrobeChip(
                        label = "${item.label} ${categoryCounts[item] ?: 0}",
                        selected = category == item.filter,
                        onClick = { onCommit(item.filter, param, sort) },
                    )
                }
            }
            DrawerSectionTitle("季节")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
            ) {
                listOf(
                    Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER,
                ).forEach { season ->
                    val selected = season in param.seasons
                    WardrobeChip(
                        label = seasonShortLabel(season),
                        selected = selected,
                        onClick = {
                            setParam(
                                param.copy(
                                    seasons = if (selected) {
                                        param.seasons - season
                                    } else {
                                        param.seasons + season
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            DrawerSectionTitle("色系")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
            ) {
                ColorFamily.entries.forEach { family ->
                    val selected = param.colorFamily == family
                    WardrobeChip(
                        label = family.label,
                        selected = selected,
                        onClick = {
                            setParam(
                                param.copy(
                                    colorFamily = if (selected) null else family,
                                ),
                            )
                        },
                    )
                }
            }
            // 参数维度：子品类、图案、长度、廓形、保暖度、风格、场合、正式度，
            // 单选再点一次取消，选项口径与参数规格 paramSpec 一致。
            listOf(
                TagParamField.SUBCATEGORY, TagParamField.PATTERN,
                TagParamField.LENGTH, TagParamField.SILHOUETTE,
                TagParamField.WARMTH, TagParamField.STYLE_TAGS,
                TagParamField.OCCASIONS, TagParamField.FORMALITY,
            ).forEach { field ->
                // 子品类不在参数规格表里（旧 sheet 同样特判），选项直取枚举。
                val title = if (field == TagParamField.SUBCATEGORY) {
                    "子品类"
                } else {
                    paramSpec(field).title
                }
                val options = if (field == TagParamField.SUBCATEGORY) {
                    Subcategory.entries.map {
                        com.wenwen.wardrobe.ui.tagparams.ParamOption(it.name, it.label)
                    }
                } else {
                    paramSpec(field).options
                }
                val selectedKey = paramSelectedKey(param, field)
                DrawerSectionTitle(title)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
                    verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
                ) {
                    options.forEach { option ->
                        val selected = option.key == selectedKey
                        WardrobeChip(
                            label = option.label,
                            selected = selected,
                            onClick = {
                                setParam(
                                    paramWithKey(
                                        param, field,
                                        if (selected) null else option.key,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
            DrawerSectionTitle("排序")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.chipGap),
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.microGap),
            ) {
                WardrobeSort.entries.forEach { item ->
                    WardrobeChip(
                        label = item.label,
                        selected = sort == item,
                        onClick = { onCommit(category, param, item) },
                    )
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Row(
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WardrobeChip(
                label = "重置",
                selected = false,
                onClick = onReset,
            )
        }
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    val colors = LocalWenwenColors.current
    Text(
        title,
        style = WenwenTokens.Typography.captionStrong,
        color = colors.accentStrong,
        modifier = Modifier.padding(top = WenwenTokens.Spacing.looseGap, bottom = WenwenTokens.Spacing.microGap),
    )
}

private fun paramSelectedKey(
    param: WardrobeParamFilter,
    field: String,
): String? = when (field) {
    TagParamField.SUBCATEGORY -> param.subcategory?.name
    TagParamField.PATTERN -> param.pattern?.name
    TagParamField.LENGTH -> param.length?.name
    TagParamField.SILHOUETTE -> param.silhouette?.name
    TagParamField.WARMTH -> param.warmth?.toString()
    TagParamField.STYLE_TAGS -> param.styleTag?.name
    TagParamField.OCCASIONS -> param.occasion?.name
    TagParamField.FORMALITY -> param.formality?.toString()
    else -> null
}

private fun paramWithKey(
    param: WardrobeParamFilter,
    field: String,
    key: String?,
): WardrobeParamFilter = when (field) {
    TagParamField.SUBCATEGORY -> param.copy(
        subcategory = Subcategory.entries.firstOrNull { it.name == key },
    )
    TagParamField.PATTERN -> param.copy(
        pattern = Pattern.entries.firstOrNull { it.name == key },
    )
    TagParamField.LENGTH -> param.copy(
        length = GarmentLength.entries.firstOrNull { it.name == key },
    )
    TagParamField.SILHOUETTE -> param.copy(
        silhouette = Silhouette.entries.firstOrNull { it.name == key },
    )
    TagParamField.WARMTH -> param.copy(warmth = key?.toIntOrNull())
    TagParamField.STYLE_TAGS -> param.copy(
        styleTag = StyleTag.entries.firstOrNull { it.name == key },
    )
    TagParamField.OCCASIONS -> param.copy(
        occasion = Occasion.entries.firstOrNull { it.name == key },
    )
    TagParamField.FORMALITY -> param.copy(formality = key?.toIntOrNull())
    else -> param
}


/**
 * 分类胶囊。设计图 361dp 量测视觉高 30，可点区补到 44，选中带底色加粗不只靠颜色。
 * 横向内边距比共享胶囊窄，361dp 下能露出五个分类，对基准图。
 */
@Composable
private fun WardrobeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    stateStyle: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val background = when {
        !selected -> colors.pageBackground
        stateStyle -> colors.stateSelected
        else -> colors.chipSelected
    }
    val foreground = when {
        !selected -> colors.textPrimary
        stateStyle -> colors.onStateSelected
        else -> colors.onChipSelected
    }
    Box(
        modifier = Modifier
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = if (selected) "$label，已选中" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(WenwenTokens.Wardrobe.chipHeight)
                .clip(WenwenTokens.Radius.capsule)
                .background(background)
                .border(1.dp, if (selected) background else colors.outlineStrong, WenwenTokens.Radius.capsule)
                .padding(horizontal = WenwenTokens.Spacing.cardGap),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = WenwenTokens.Typography.captionCompact.copy(fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal),
                color = foreground,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WardrobeItemCell(
    entry: WardrobeEntry,
    sharedTransition: WenwenSharedTransition? = null,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onUseInOutfit: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onPreview: () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .padding(bottom = 0.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPreview()
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = "${entry.name}，${entry.colorName}" +
                        if (entry.photoCount > 1) {
                            "，共 ${entry.photoCount} 张照片"
                        } else {
                            ""
                        }
                customActions = buildList {
                    add(CustomAccessibilityAction("预览照片") { onPreview(); true })
                    add(CustomAccessibilityAction("查看详情") { onClick(); true })
                    if (onEdit != null) {
                        add(CustomAccessibilityAction("编辑") { onEdit(); true })
                    }
                    if (onUseInOutfit != null) {
                        add(CustomAccessibilityAction("围绕它搭配") {
                            onUseInOutfit(); true
                        })
                    }
                    add(CustomAccessibilityAction("删除") {
                        confirmDelete = true; true
                    })
                }
            },
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Box(modifier = Modifier.padding(bottom = WenwenTokens.Spacing.badgeGap)) {
            // 共享转场两组（Issue #390）：内层容器 sharedBounds 加
            // 图片 sharedElement，角标留在共享子树外随本页淡出，
            // 不跟着飞。外层只定几何，静态尺寸圆角与改前一致。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(wardrobeWaterfallAspectRatio(entry)),
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        rememberSharedItemBoundsModifier(
                            sharedTransition, entry.id, WenwenTokens.Radius.cardSmall,
                        ),
                    )
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.productCardBackground),
            ) {
                val photoBitmap = rememberItemPhoto(entry.photoHash, photoFileFor)
                val sharedImageModifier = rememberSharedItemImageModifier(
                    sharedTransition, entry.id,
                )
                when {
                    photoBitmap != null -> Image(
                        bitmap = photoBitmap,
                        contentDescription = "${entry.name}的照片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(sharedImageModifier),
                    )
                    // 演示图只在显式演示态用，生产条目不拿演示衣服冒充照片。
                    isDemo && entry.imageRes != null -> Image(
                        painter = painterResource(entry.imageRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(sharedImageModifier),
                    )
                    else -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_dress),
                            contentDescription = "${entry.name}照片暂不可用",
                            tint = colors.accentStrong,
                            modifier = Modifier.size(WenwenTokens.Size.missingPhotoIconSize),
                        )
                    }
                }
            }
                // 多图张数角标（Issue #270）：右下小胶囊，单图不显。
                if (entry.photoCount > 1) {
                    Text(
                        "${entry.photoCount} 张",
                        style = WenwenTokens.Typography.labelLine,
                        color = colors.onImageBadge,
                        modifier = Modifier.align(Alignment.BottomEnd)
                            .padding(WenwenTokens.Spacing.inlineGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground)
                            .padding(horizontal = WenwenTokens.Spacing.compactGap, vertical = WenwenTokens.Spacing.miniGap)
                            .semantics {
                                contentDescription = "共 ${entry.photoCount} 张照片"
                            },
                    )
                }
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("删除这件？") },
                    text = {
                        Text("「${entry.name}」会从衣橱移除，删除后短时间内可以撤销。")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmDelete = false
                                onDelete()
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "确认删除"
                            },
                        ) {
                            Text(
                                "删除",
                                color = colors.danger,
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) {
                            Text("取消")
                        }
                    },
                )
            }
        }
        Text(
            entry.name,
            style = WenwenTokens.Typography.itemName
                .scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = WenwenTokens.Spacing.microGap),
        )
    }
}

@Composable
private fun WardrobeSkeletonCell(index: Int = 0) {
    val colors = LocalWenwenColors.current
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 骨架与瀑布流同错落口径，加载完成不整屏跳高。
                .aspectRatio(
                    listOf(0.72f, 0.88f, 0.78f, 0.68f, 1.05f, 0.95f)[index % 6],
                )
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.surface),
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
    }
}

@Composable
private fun WardrobeGuideCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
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
        Text(title, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Text(message, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        WenwenPrimaryButton(text = actionLabel, onClick = onAction)
    }
}

@Composable
private fun WardrobeNoResult(
    reason: WardrobeEmptyReason,
    query: String,
    filterLabel: String,
    onClear: () -> Unit,
    onOpenFilter: () -> Unit = {},
    onImportClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val (title, message, actionLabel, action) = when (reason) {
        WardrobeEmptyReason.SEARCH_NO_RESULT -> Quad(
            "没有找到「$query」",
            "换个词试试，或者清空搜索看全部衣服。",
            "清空搜索",
            onClear,
        )
        WardrobeEmptyReason.CATEGORY_EMPTY -> Quad(
            "${filterLabel}里还没有衣服",
            "录一件新的，或者先看其他分类。",
            "去录入",
            onImportClick,
        )
        WardrobeEmptyReason.FILTER_NO_RESULT -> Quad(
            "筛选太严，没有符合的衣服",
            "放宽一个条件，或者清空筛选看全部衣服。",
            "清空筛选",
            onClear,
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = WenwenTokens.Spacing.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            title,
            style = WenwenTokens.Typography.titleSmall,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            message,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Box(
            modifier = Modifier
                .height(WenwenTokens.Spacing.minTouchTarget)
                .clip(WenwenTokens.Radius.capsule)
                .background(colors.surface)
                .border(1.dp, colors.outlineStrong, WenwenTokens.Radius.capsule)
                .clickable { action() }
                .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                .semantics {
                    role = Role.Button
                    contentDescription = actionLabel
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(actionLabel, style = WenwenTokens.Typography.body, color = colors.textPrimary)
        }
        if (reason == WardrobeEmptyReason.FILTER_NO_RESULT) {
            // 应用后无结果可重开抽屉放宽条件（Issue #361），与清空并列。
            Box(
                modifier = Modifier
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.surface)
                    .border(1.dp, colors.outlineStrong, WenwenTokens.Radius.capsule)
                    .clickable { onOpenFilter() }
                    .padding(horizontal = WenwenTokens.Spacing.pageMargin)
                    .semantics {
                        role = Role.Button
                        contentDescription = "调整筛选"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("调整筛选", style = WenwenTokens.Typography.body, color = colors.textPrimary)
            }
        }
    }
}

private data class Quad(
    val title: String,
    val message: String,
    val actionLabel: String,
    val action: () -> Unit,
)

/** 待确认横幅（Issue #236）：队列有件才出现，点按进待确认页核对。 */
@Composable
private fun WardrobePendingBanner(pendingCount: Int, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.surface)
            .clickable { onClick() }
            .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.cardGap)
            .semantics {
                role = Role.Button
                contentDescription = "有 $pendingCount 件待确认，点按去核对"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
    ) {
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = colors.accentStrong,
            modifier = Modifier.size(WenwenTokens.Size.iconMedium),
        )
        Text(
            "有 $pendingCount 件待确认，去核对标签",
            style = WenwenTokens.Typography.caption,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.Wardrobe.pendingChevronSize),
        )
    }
}

@Composable
private fun WardrobeDeleteBar(
    deleteState: WardrobeDeleteState,
    onUndo: () -> Unit,
    onRetryAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val message = when (deleteState) {
        is WardrobeDeleteState.Deleting -> "正在删除「${deleteState.name}」…"
        is WardrobeDeleteState.UndoAvailable -> "已删除「${deleteState.name}」"
        is WardrobeDeleteState.Restoring -> "正在恢复「${deleteState.name}」…"
        is WardrobeDeleteState.Failed -> deleteState.message
        WardrobeDeleteState.Idle -> return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.capsule)
            .background(colors.primaryButton)
            .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = WenwenTokens.Spacing.compactGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.caption,
            color = colors.onPrimaryButton,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        when (deleteState) {
            is WardrobeDeleteState.UndoAvailable -> DeleteBarAction(
                label = "撤销",
                description = "撤销删除",
                onClick = onUndo,
            )
            is WardrobeDeleteState.Failed -> {
                DeleteBarAction(
                    label = "再试一次",
                    description = "重试删除操作",
                    onClick = onRetryAction,
                )
                DeleteBarAction(
                    label = "知道了",
                    description = "关闭删除提示",
                    onClick = onDismiss,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun DeleteBarAction(label: String, description: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clickable { onClick() }
            .padding(horizontal = WenwenTokens.Spacing.compactGap)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.bodyStrong,
            color = colors.onPrimaryButton,
            maxLines = 1,
        )
    }
}

/** 有旧数据但没读成功/正在重读的提示条，内容仍是上次读到的真实单品。 */
@Composable
private fun WardrobeWarningBar(warning: String, canRetry: Boolean, onRetry: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surfaceMuted)
            .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.compactGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Text(
            warning,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (canRetry) {
            Box(
                modifier = Modifier
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable { onRetry() }
                    .padding(horizontal = WenwenTokens.Spacing.compactGap)
                    .semantics {
                        role = Role.Button
                        contentDescription = "重新读取衣橱"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "重新读取",
                    style = WenwenTokens.Typography.captionStrong,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WardrobeLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        WardrobeScreen(
            onNavigate = {},
            state = WardrobeUiState.Content(demoWardrobeEntries),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WardrobeDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        WardrobeScreen(
            onNavigate = {},
            state = WardrobeUiState.Content(demoWardrobeEntries),
            isDemo = true,
        )
    }
}
