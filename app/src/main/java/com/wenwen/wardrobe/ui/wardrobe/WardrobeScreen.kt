package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.wenwenBottomContentPadding
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.tagparams.ParamOption
import com.wenwen.wardrobe.ui.tagparams.ParamOptionSheet
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import kotlinx.coroutines.launch

/**
 * 02 衣橱页。对齐 visual-baseline/v0.1.0 衣橱页亮暗基准图：
 * 标题和件数、右上角录入和设置、搜索框、分类胶囊、三列单品网格、
 * 我的风格入口（穿着统计已随减法删除，Issue #132）。
 * 生产宿主传 Room 真实状态（Issue #164）：空/加载/错误诚实显示，
 * 删除软删除落库后才报已删除并给五秒撤销，失败保留条目可重试，
 * 重试只回调宿主真读，不塞演示数据。演示只在 Preview/截图显式注入。
 */
@Composable
fun WardrobeScreen(
    onNavigate: (WenwenRoute) -> Unit,
    /** 点单品进详情，带单品 id（Issue #126 线 A）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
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
    val controller = remember { WardrobeController(entries) }
    // Room 发射换数据不重建控制器；保存态是唯一真源，控制器每轮按它派生，
    // 恢复条件先定，结果集再重算，空结果不闪旧列表。
    controller.updateEntries(entries)
    controller.restoreSavedState(savedState)
    val query = savedState.query
    // 可见列表在组合作用域里算，保存态变化必重算；放进网格 DSL 里算会漏刷新
    val visibleEntries = controller.visibleEntries
    val emptyReason = controller.emptyReason
    val totalCount = controller.totalCount
    val activeFilter = controller.filter
    val hasWarning = (uiState as? WardrobeUiState.Content)?.warning != null
    // 网格状态只用本页锚点恢复，不叠 rememberLazyGridState 的内置恢复，
    // 两个恢复来源不互相覆盖（Issue #186）。
    val gridState = remember { LazyGridState() }
    val scope = rememberCoroutineScope()
    // 主动改搜索或筛选回顶并清锚点，新结果不从中间开始；数据增删不走这里，
    // 靠网格 key 和锚点保持位置不跳顶。
    fun updateSavedState(next: WardrobeSavedState) {
        savedState = next
        scrollAnchor = WardrobeScrollAnchor()
        scope.launch { gridState.scrollToItem(0) }
    }
    // 首次真实内容到达才恢复滚动：加载期不消费锚点，临时空列表不覆盖它。
    // 进详情返回或切 Tab 回来时组合重建，恢复重新执行一次；同一组合内
    // 数据发射不重复恢复，不和用户滚动打架。
    var restoreConsumed by remember { mutableStateOf(false) }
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
            )
            if (targetIndex > 0 || targetOffset > 0) {
                gridState.scrollToItem(targetIndex, targetOffset)
            }
            // 滚动落位后才开采样，采样不把恢复前的旧位置写回锚点。
            restoreConsumed = true
        }
    }
    // 恢复完成后才采样滚动位置。锚点状态没有组合读者，逐帧写入不触发
    // 重组，保存时拿到的就是最新偏移，同行内未停稳也不丢。非内容态
    // （加载骨架）不采样，不覆盖待恢复锚点。
    val latestVisibleIds by rememberUpdatedState(visibleEntries.map { it.id })
    val latestHasWarning by rememberUpdatedState(hasWarning)
    val latestIsContent by rememberUpdatedState(isContent)
    LaunchedEffect(gridState, restoreConsumed) {
        if (!restoreConsumed) return@LaunchedEffect
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (!latestIsContent) return@collect
            scrollAnchor = captureWardrobeScrollAnchor(
                index, offset, latestVisibleIds, latestHasWarning,
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 13.dp,
                end = 13.dp,
                top = 9.dp,
                // 收起为底栏留白 92+导航栏；键盘打开改取 ime+16，不留底栏空洞
                bottom = wenwenBottomContentPadding(
                    bottomOccupied = WenwenTokens.BottomBar.contentBottomPadding,
                    imeBottomSpacing = 16.dp,
                ),
            ),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                WardrobeHeader(
                    subtitle = when (uiState) {
                        WardrobeUiState.Loading -> "正在整理衣橱"
                        WardrobeUiState.Empty -> "还没有衣服，先录常穿的"
                        is WardrobeUiState.Error -> "衣橱没能读出来"
                        is WardrobeUiState.Content ->
                            "共 $totalCount 件"
                    },
                    isDemo = isDemo,
                    onImportClick = { onNavigate(WenwenRoute.Import) },
                    onSettingsClick = { onNavigate(WenwenRoute.Settings) },
                )
            }
            when (val state = uiState) {
                WardrobeUiState.Loading -> {
                    item(span = { GridItemSpan(maxLineSpan) }) { WardrobeSearchAndFilters(
                        query = query,
                        onQueryChange = {},
                        filter = activeFilter,
                        onFilterChange = {},
                        paramFilter = controller.paramFilter,
                        onParamFilterChange = {},
                        enabled = false,
                    ) }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                "正在整理衣橱",
                                style = WenwenTokens.Typography.caption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    items(6) { WardrobeSkeletonCell() }
                }
                WardrobeUiState.Empty -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        WardrobeGuideCard(
                            title = "衣橱还是空的",
                            message = "先录常穿的衣服，录满三十件就能开始出搭配，不用一次录完。",
                            actionLabel = "开始录入",
                            onAction = { onNavigate(WenwenRoute.Import) },
                        )
                    }
                }
                is WardrobeUiState.Error -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        WardrobeGuideCard(
                            title = "没能读出衣橱",
                            message = state.message,
                            actionLabel = "重新读取",
                            onAction = onRetry,
                        )
                    }
                }
                is WardrobeUiState.Content -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        WardrobeSearchAndFilters(
                            query = query,
                            onQueryChange = {
                                updateSavedState(savedState.copy(query = it))
                            },
                            filter = activeFilter,
                            onFilterChange = {
                                updateSavedState(
                                    wardrobeSavedStateOf(
                                        query, it, controller.paramFilter,
                                    ),
                                )
                            },
                            paramFilter = controller.paramFilter,
                            onParamFilterChange = {
                                updateSavedState(
                                    wardrobeSavedStateOf(query, activeFilter, it),
                                )
                            },
                            enabled = true,
                        )
                    }
                    state.warning?.let { warning ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeWarningBar(
                                warning = warning,
                                canRetry = state.canRetryWarning,
                                onRetry = onRetry,
                            )
                        }
                    }
                    if (visibleEntries.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeNoResult(
                                reason = emptyReason
                                    ?: WardrobeEmptyReason.CATEGORY_EMPTY,
                                query = query,
                                filterLabel = activeFilter.label,
                                onClear = {
                                    // 清空只清当前空因：搜索无结果只清搜索，
                                    // 筛选无结果只清参数筛选，互不误清。
                                    updateSavedState(
                                        when (emptyReason) {
                                            WardrobeEmptyReason.SEARCH_NO_RESULT ->
                                                savedState.copy(query = "")
                                            WardrobeEmptyReason.FILTER_NO_RESULT ->
                                                wardrobeSavedStateOf(
                                                    query, activeFilter,
                                                    WardrobeParamFilter(),
                                                )
                                            else -> WardrobeSavedState()
                                        },
                                    )
                                },
                                onImportClick = { onNavigate(WenwenRoute.Import) },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeEntryCards(
                                onStyleClick = { onNavigate(WenwenRoute.Style) },
                            )
                        }
                    } else {
                        // 入口行排在首屏六件（两行）之后，对设计包 02 首屏：
                        // 两行单品加两个入口行首屏全露，入口与底栏之间留白，
                        // 其余单品在入口行之后继续向下排，滚动可见（D2）。
                        items(visibleEntries.take(6), key = { it.id }) { entry ->
                            WardrobeItemCell(
                                entry = entry,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                onClick = { onOpenItem(entry.id) },
                                onDelete = { onDeleteRequested(entry.id) },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeEntryCards(
                                onStyleClick = { onNavigate(WenwenRoute.Style) },
                            )
                        }
                        items(visibleEntries.drop(6), key = { it.id }) { entry ->
                            WardrobeItemCell(
                                entry = entry,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                onClick = { onOpenItem(entry.id) },
                                onDelete = { onDeleteRequested(entry.id) },
                            )
                        }
                    }
                }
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
                            imeBottomSpacing = 16.dp,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun WardrobeHeader(
    subtitle: String,
    isDemo: Boolean,
    onImportClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.offset(y = (-3).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "我的衣橱",
                    style = WenwenTokens.Typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                if (isDemo) DemoBadge()
            }
            Text(
                subtitle,
                style = WenwenTokens.Typography.caption.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HeaderCircleButtons(onImportClick, onSettingsClick)
    }
}

/**
 * 顶栏圆钮组：视觉圆钮 27dp、间距 10dp，右边缘对齐页边距，顶边缘对齐标题行。
 * 触摸盒仍为 44x48dp 并向内重叠，视觉位置不再被触摸盒推离右上角。
 */
@Composable
private fun HeaderCircleButtons(onImportClick: () -> Unit, onSettingsClick: () -> Unit) {
    Box(modifier = Modifier.size(width = 80.dp, height = 48.dp)) {
        CircleIconButton(
            iconRes = R.drawable.ic_plus,
            description = "录入衣服",
            onClick = onImportClick,
            modifier = Modifier.align(Alignment.TopStart).offset(x = 4.dp),
            visualAlignment = Alignment.TopStart,
            visualOffsetX = 12.dp,
            iconSize = 17.dp,
        )
        CircleIconButton(
            iconRes = R.drawable.ic_settings,
            description = "打开设置",
            onClick = onSettingsClick,
            modifier = Modifier.align(Alignment.TopEnd),
            visualAlignment = Alignment.TopEnd,
            iconSize = 18.dp,
        )
    }
}

@Composable
private fun CircleIconButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualAlignment: Alignment = Alignment.Center,
    visualOffsetX: androidx.compose.ui.unit.Dp = 0.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier.size(width = 44.dp, height = 48.dp).clickable { onClick() }
            .semantics { role = Role.Button; contentDescription = description },
        contentAlignment = visualAlignment,
    ) {
        Box(
            modifier = Modifier.offset(x = visualOffsetX).size(27.dp).clip(WenwenTokens.Radius.capsule)
                .background(colors.pageBackground)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(iconRes), contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(iconSize))
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WardrobeSearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: WardrobeFilter,
    onFilterChange: (WardrobeFilter) -> Unit,
    paramFilter: WardrobeParamFilter,
    onParamFilterChange: (WardrobeParamFilter) -> Unit,
    enabled: Boolean,
) {
    val colors = LocalWenwenColors.current
    var showMore by remember { mutableStateOf(false) }
    var sheetField by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.padding(bottom = 3.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.Size.searchFieldHeight)
                .clip(WenwenTokens.Radius.searchField)
                .background(colors.surface)
                .semantics { contentDescription = "搜索框" }
                .padding(start = WenwenTokens.Spacing.cardGap, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        "搜索单品、颜色、标签",
                        style = WenwenTokens.Typography.caption.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle = WenwenTokens.Typography.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.textPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "搜索单品、颜色、标签" },
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable(enabled = enabled) { onQueryChange("") }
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
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // 常用筛选紧跟全部，首屏可见；分类胶囊随后横滚（Issue #144）。
            WardrobeChip(
                label = WardrobeFilter.ALL.label,
                selected = filter == WardrobeFilter.ALL,
                onClick = { if (enabled) onFilterChange(WardrobeFilter.ALL) },
            )
            // 季节、色系、更多筛选不增首屏高度。
            // 入口文案固定短词，已选值在下方已选胶囊展示，长文案不挤掉更多筛选。
            WardrobeChip(
                label = "季节",
                selected = paramFilter.seasons.isNotEmpty(),
                onClick = { if (enabled) sheetField = TagParamField.SEASONS },
            )
            WardrobeChip(
                label = "色系",
                selected = paramFilter.colorFamily != null,
                onClick = { if (enabled) sheetField = TagParamField.COLOR_FAMILY },
            )
            val moreCount = paramFilter.activeCount -
                (if (paramFilter.seasons.isNotEmpty()) 1 else 0) -
                (if (paramFilter.colorFamily != null) 1 else 0)
            WardrobeChip(
                label = if (moreCount > 0) "更多筛选·$moreCount" else "更多筛选",
                selected = showMore || moreCount > 0,
                onClick = { if (enabled) showMore = !showMore },
            )
            WardrobeFilter.entries
                .filter { it != WardrobeFilter.ALL }
                .forEach { item ->
                    WardrobeChip(
                        label = item.label,
                        selected = filter == item,
                        onClick = { if (enabled) onFilterChange(item) },
                    )
                }
        }
        if (showMore) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                moreFilterDimensions(paramFilter).forEach { (field, label, selected) ->
                    WardrobeChip(
                        label = label,
                        selected = selected,
                        onClick = { if (enabled) sheetField = field },
                    )
                }
            }
        }
        if (paramFilter.isActive) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                activeFilterChips(paramFilter).forEach { (field, label) ->
                    WardrobeChip(
                        label = "$label ×",
                        selected = true,
                        onClick = {
                            if (enabled) {
                                onParamFilterChange(clearFilterField(paramFilter, field))
                            }
                        },
                    )
                }
                WardrobeChip(
                    label = "清空筛选（已筛选 ${paramFilter.activeCount} 项）",
                    selected = false,
                    onClick = {
                        if (enabled) onParamFilterChange(WardrobeParamFilter())
                    },
                )
            }
        }
    }

    sheetField?.let { field ->
        WardrobeFilterSheet(
            field = field,
            paramFilter = paramFilter,
            onConfirm = { next ->
                onParamFilterChange(next)
                sheetField = null
            },
            onDismiss = { sheetField = null },
        )
    }
}

private fun seasonShortLabel(season: Season): String = when (season) {
    Season.SPRING -> "春"
    Season.SUMMER -> "夏"
    Season.AUTUMN -> "秋"
    Season.WINTER -> "冬"
    Season.ALL_SEASON -> "四季"
}

/** 更多筛选维度：字段键、胶囊文案、是否已选。 */
private fun moreFilterDimensions(
    filter: WardrobeParamFilter,
): List<Triple<String, String, Boolean>> = listOf(
    Triple(
        TagParamField.SUBCATEGORY,
        filter.subcategory?.let { "子品类·${it.label}" } ?: "子品类",
        filter.subcategory != null,
    ),
    Triple(
        TagParamField.PATTERN,
        filter.pattern?.let { "图案·${it.label}" } ?: "图案",
        filter.pattern != null,
    ),
    Triple(
        TagParamField.LENGTH,
        filter.length?.let { "长度·${it.label}" } ?: "长度",
        filter.length != null,
    ),
    Triple(
        TagParamField.SILHOUETTE,
        filter.silhouette?.let { "廓形·${it.label}" } ?: "廓形",
        filter.silhouette != null,
    ),
    Triple(
        TagParamField.WARMTH,
        filter.warmth?.let { "保暖度·$it" } ?: "保暖度",
        filter.warmth != null,
    ),
    Triple(
        TagParamField.STYLE_TAGS,
        filter.styleTag?.let { "风格·${it.label}" } ?: "风格",
        filter.styleTag != null,
    ),
    Triple(
        TagParamField.OCCASIONS,
        filter.occasion?.let { "场合·${it.label}" } ?: "场合",
        filter.occasion != null,
    ),
    Triple(
        TagParamField.FORMALITY,
        filter.formality?.let { "正式度·$it" } ?: "正式度",
        filter.formality != null,
    ),
)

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

private fun clearFilterField(
    filter: WardrobeParamFilter,
    field: String,
): WardrobeParamFilter = when (field) {
    TagParamField.SEASONS -> filter.copy(seasons = emptySet())
    TagParamField.COLOR_FAMILY -> filter.copy(colorFamily = null)
    TagParamField.SUBCATEGORY -> filter.copy(subcategory = null)
    TagParamField.PATTERN -> filter.copy(pattern = null)
    TagParamField.LENGTH -> filter.copy(length = null)
    TagParamField.SILHOUETTE -> filter.copy(silhouette = null)
    TagParamField.WARMTH -> filter.copy(warmth = null)
    TagParamField.STYLE_TAGS -> filter.copy(styleTag = null)
    TagParamField.OCCASIONS -> filter.copy(occasion = null)
    TagParamField.FORMALITY -> filter.copy(formality = null)
    else -> filter
}

@Composable
private fun WardrobeFilterSheet(
    field: String,
    paramFilter: WardrobeParamFilter,
    onConfirm: (WardrobeParamFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    when (field) {
        TagParamField.SEASONS -> ParamOptionSheet(
            title = "季节",
            options = listOf(
                Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER,
            ).map { ParamOption(it.name, seasonShortLabel(it)) },
            selectedKeys = paramFilter.seasons.map { it.name }.toSet(),
            multi = true,
            maxSelect = 4,
            onConfirm = { keys ->
                onConfirm(
                    paramFilter.copy(
                        seasons = Season.entries.filter { it.name in keys }.toSet(),
                    ),
                )
            },
            onDismiss = onDismiss,
        )
        TagParamField.SUBCATEGORY -> ParamOptionSheet(
            title = "子品类",
            options = Subcategory.entries.map { ParamOption(it.name, it.label) },
            selectedKeys = paramFilter.subcategory?.let { setOf(it.name) } ?: emptySet(),
            multi = false,
            maxSelect = 1,
            onConfirm = { keys ->
                onConfirm(
                    paramFilter.copy(
                        subcategory = Subcategory.entries.firstOrNull { it.name in keys },
                    ),
                )
            },
            onDismiss = onDismiss,
        )
        else -> {
            val spec = paramSpec(field)
            val selected = when (field) {
                TagParamField.COLOR_FAMILY -> paramFilter.colorFamily?.name
                TagParamField.PATTERN -> paramFilter.pattern?.name
                TagParamField.LENGTH -> paramFilter.length?.name
                TagParamField.SILHOUETTE -> paramFilter.silhouette?.name
                TagParamField.WARMTH -> paramFilter.warmth?.toString()
                TagParamField.STYLE_TAGS -> paramFilter.styleTag?.name
                TagParamField.OCCASIONS -> paramFilter.occasion?.name
                TagParamField.FORMALITY -> paramFilter.formality?.toString()
                else -> null
            }
            ParamOptionSheet(
                title = spec.title,
                options = spec.options,
                selectedKeys = selected?.let { setOf(it) } ?: emptySet(),
                multi = false,
                maxSelect = 1,
                onConfirm = { keys ->
                    val key = keys.firstOrNull()
                    onConfirm(
                        when (field) {
                            TagParamField.COLOR_FAMILY -> paramFilter.copy(
                                colorFamily = ColorFamily.entries
                                    .firstOrNull { it.name == key },
                            )
                            TagParamField.PATTERN -> paramFilter.copy(
                                pattern = Pattern.entries.firstOrNull { it.name == key },
                            )
                            TagParamField.LENGTH -> paramFilter.copy(
                                length = GarmentLength.entries
                                    .firstOrNull { it.name == key },
                            )
                            TagParamField.SILHOUETTE -> paramFilter.copy(
                                silhouette = Silhouette.entries
                                    .firstOrNull { it.name == key },
                            )
                            TagParamField.WARMTH -> paramFilter.copy(
                                warmth = key?.toIntOrNull(),
                            )
                            TagParamField.STYLE_TAGS -> paramFilter.copy(
                                styleTag = StyleTag.entries.firstOrNull { it.name == key },
                            )
                            TagParamField.OCCASIONS -> paramFilter.copy(
                                occasion = Occasion.entries.firstOrNull { it.name == key },
                            )
                            TagParamField.FORMALITY -> paramFilter.copy(
                                formality = key?.toIntOrNull(),
                            )
                            else -> paramFilter
                        },
                    )
                },
                onDismiss = onDismiss,
            )
        }
    }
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
                .height(30.dp)
                .clip(WenwenTokens.Radius.capsule)
                .background(background)
                .border(1.dp, if (selected) background else colors.iconBackground, WenwenTokens.Radius.capsule)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = WenwenTokens.Typography.caption.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal),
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
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    var menuOpen by remember(entry.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .padding(bottom = 0.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuOpen = true },
            )
            .semantics {
                role = Role.Button
                contentDescription = "${entry.name}，${entry.detail}"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Box(modifier = Modifier.padding(bottom = 5.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.81f)
                    .clip(WenwenTokens.Radius.cardSmall)
                    .background(colors.productCardBackground),
            ) {
                val photoBitmap = rememberItemPhoto(entry.photoHash, photoFileFor)
                when {
                    photoBitmap != null -> Image(
                        bitmap = photoBitmap,
                        contentDescription = "${entry.name}的照片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // 演示图只在显式演示态用，生产条目不拿演示衣服冒充照片。
                    isDemo && entry.imageRes != null -> Image(
                        painter = painterResource(entry.imageRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_dress),
                            contentDescription = "${entry.name}照片暂不可用",
                            tint = colors.accentCamel,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("删除这件") },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
        Text(
            entry.name,
            style = WenwenTokens.Typography.caption.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            entry.detail,
            modifier = Modifier.offset(y = (-1).dp),
            style = WenwenTokens.Typography.label.copy(fontSize = 11.sp, lineHeight = 13.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WardrobeSkeletonCell() {
    val colors = LocalWenwenColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.81f)
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.surface),
        )
        Spacer(Modifier.height(14.dp))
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
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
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
    }
}

private data class Quad(
    val title: String,
    val message: String,
    val actionLabel: String,
    val action: () -> Unit,
)

/** 我的风格入口，网格下方一组（穿着统计已随减法删除，Issue #132）。 */
@Composable
private fun WardrobeEntryCards(onStyleClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        WardrobeEntryRow(
            iconRes = R.drawable.ic_dress,
            title = "我的风格",
            subtitle = "柔和通勤 · 极简韩系",
            onClick = onStyleClick,
        )
        // 入口行后留白，对设计首屏入口与底栏之间的空白，
        // 后续单品滚动后才露出，不挤进首屏留白。
        Spacer(Modifier.height(52.dp))
    }
}

@Composable
private fun WardrobeEntryRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(67.dp)
            .clickable { onClick() }
            .padding(horizontal = 0.dp)
            .semantics {
                role = Role.Button
                contentDescription = title
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(25.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = WenwenTokens.Typography.body.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                subtitle,
                style = WenwenTokens.Typography.caption.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(17.dp),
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
            .padding(horizontal = WenwenTokens.Spacing.pageMargin, vertical = 8.dp),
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
            .padding(horizontal = 8.dp)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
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
            .background(colors.iconBackground)
            .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = 8.dp),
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
                    .padding(horizontal = 8.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "重新读取衣橱"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "重新读取",
                    style = WenwenTokens.Typography.caption.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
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
