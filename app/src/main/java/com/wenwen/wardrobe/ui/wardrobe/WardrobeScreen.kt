package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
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
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import kotlinx.coroutines.delay

/**
 * 02 衣橱页。对齐 visual-baseline/v0.1.0 衣橱页亮暗基准图：
 * 标题和件数、右上角录入和设置、搜索框、分类胶囊、三列单品网格、
 * 我的风格和穿着统计两个入口。数据先演示并带演示标签。
 * 四种状态互斥：加载、空、失败、有内容；搜索无结果、分类为空、状态筛选无结果分开。
 * 非可穿单品带文字状态角标，图片不压灰。长按单品改状态和删除，删除可撤销。
 */
@Composable
fun WardrobeScreen(
    onNavigate: (WenwenRoute) -> Unit,
    /** 点单品进详情，带单品 id（Issue #126 线 A）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
    modifier: Modifier = Modifier,
    initialState: WardrobeUiState = WardrobeUiState.Content(demoWardrobeEntries),
    initialQuery: String = "",
    initialFilter: WardrobeFilter = WardrobeFilter.ALL,
    initialStatusFilter: ItemStatus? = null,
    isDemo: Boolean = true,
) {
    val colors = LocalWenwenColors.current
    var uiState by remember(initialState) { mutableStateOf(initialState) }
    val entries = (uiState as? WardrobeUiState.Content)?.entries ?: emptyList()
    val controller = remember(entries) {
        WardrobeController(entries).apply {
            setQuery(initialQuery)
            setFilter(initialFilter)
            setStatusFilter(initialStatusFilter)
        }
    }
    var version by remember(entries) { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION")
    version
    var query by remember(entries) { mutableStateOf(initialQuery) }
    var filterPanelOpen by remember(entries) { mutableStateOf(initialStatusFilter != null) }
    // 可见列表在组合作用域里算，version 变化必重算；放进网格 DSL 里算会漏刷新
    val visibleEntries = controller.visibleEntries
    val emptyReason = controller.emptyReason
    val totalCount = controller.totalCount
    val activeFilter = controller.filter
    val activeStatusFilter = controller.statusFilter

    // 删除撤销时限五秒，过了就真删，撤销入口收起
    LaunchedEffect(controller.hasDeletedToUndo, version) {
        if (controller.hasDeletedToUndo) {
            delay(5000)
            controller.confirmDelete()
            version++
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
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 13.dp,
                end = 13.dp,
                top = 9.dp,
                bottom = WenwenTokens.BottomBar.contentBottomPadding +
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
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
                            "共 $totalCount 件 · 按季节智能整理"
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
                        statusFilter = activeStatusFilter,
                        onStatusFilterChange = {},
                        filterPanelOpen = false,
                        onToggleFilterPanel = {},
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
                            onAction = { uiState = WardrobeUiState.Content(demoWardrobeEntries) },
                        )
                    }
                }
                is WardrobeUiState.Content -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        WardrobeSearchAndFilters(
                            query = query,
                            onQueryChange = {
                                query = it
                                controller.setQuery(it)
                                version++
                            },
                            filter = activeFilter,
                            onFilterChange = {
                                controller.setFilter(it)
                                version++
                            },
                            statusFilter = activeStatusFilter,
                            onStatusFilterChange = {
                                controller.setStatusFilter(it)
                                version++
                            },
                            filterPanelOpen = filterPanelOpen,
                            onToggleFilterPanel = { filterPanelOpen = !filterPanelOpen },
                            enabled = true,
                        )
                    }
                    if (visibleEntries.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeNoResult(
                                reason = emptyReason
                                    ?: WardrobeEmptyReason.CATEGORY_EMPTY,
                                query = query,
                                filterLabel = activeFilter.label,
                                statusLabel = activeStatusFilter?.label(),
                                onClear = {
                                    controller.clearAll()
                                    query = ""
                                    filterPanelOpen = false
                                    version++
                                },
                                onImportClick = { onNavigate(WenwenRoute.Import) },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeEntryCards(
                                onStyleClick = { onNavigate(WenwenRoute.Style) },
                                onStatsClick = { onNavigate(WenwenRoute.Stats) },
                            )
                        }
                    } else {
                        // 入口行排在首屏六件（两行）之后，对设计包 02 首屏：
                        // 两行单品加两个入口行首屏全露，入口与底栏之间留白，
                        // 其余单品在入口行之后继续向下排，滚动可见（D2）。
                        items(visibleEntries.take(6), key = { it.id }) { entry ->
                            WardrobeItemCell(
                                entry = entry,
                                onClick = { onOpenItem(entry.id) },
                                onChangeStatus = { status ->
                                    controller.changeStatus(entry.id, status)
                                    version++
                                },
                                onDelete = {
                                    controller.delete(entry.id)
                                    version++
                                },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            WardrobeEntryCards(
                                onStyleClick = { onNavigate(WenwenRoute.Style) },
                                onStatsClick = { onNavigate(WenwenRoute.Stats) },
                            )
                        }
                        items(visibleEntries.drop(6), key = { it.id }) { entry ->
                            WardrobeItemCell(
                                entry = entry,
                                onClick = { onOpenItem(entry.id) },
                                onChangeStatus = { status ->
                                    controller.changeStatus(entry.id, status)
                                    version++
                                },
                                onDelete = {
                                    controller.delete(entry.id)
                                    version++
                                },
                            )
                        }
                    }
                }
            }
        }
        if (controller.hasDeletedToUndo) {
            WardrobeUndoBar(
                itemName = controller.deletedName ?: "",
                onUndo = {
                    controller.undoDelete()
                    version++
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = WenwenTokens.Spacing.pageMargin,
                        end = WenwenTokens.Spacing.pageMargin,
                        bottom = WenwenTokens.BottomBar.contentBottomPadding +
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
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


@Composable
private fun WardrobeSearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: WardrobeFilter,
    onFilterChange: (WardrobeFilter) -> Unit,
    statusFilter: ItemStatus?,
    onStatusFilterChange: (ItemStatus?) -> Unit,
    filterPanelOpen: Boolean,
    onToggleFilterPanel: () -> Unit,
    enabled: Boolean,
) {
    val colors = LocalWenwenColors.current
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
            Box(
                modifier = Modifier
                    .size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(enabled = enabled) { onToggleFilterPanel() }
                    .semantics {
                        role = Role.Button
                        selected = filterPanelOpen || statusFilter != null
                        contentDescription = if (filterPanelOpen) "收起状态筛选" else "按状态筛选"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_filter),
                    contentDescription = null,
                    tint = if (statusFilter != null) colors.textPrimary else colors.textSecondary,
                    // 基准图筛选图标中心 x 约 331，触摸盒中心 324，视觉右移 7 对齐
                    modifier = Modifier.offset(x = 7.dp).size(20.dp),
                )
                if (statusFilter != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 8.dp)
                            .size(6.dp)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.accentPink),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            WardrobeFilter.entries.forEach { item ->
                WardrobeChip(
                    label = item.label,
                    selected = filter == item,
                    onClick = { if (enabled) onFilterChange(item) },
                )
            }
        }
        if (filterPanelOpen) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WardrobeChip(
                    label = "全部状态",
                    selected = statusFilter == null,
                    onClick = { if (enabled) onStatusFilterChange(null) },
                    stateStyle = true,
                )
                ItemStatus.entries.forEach { status ->
                    WardrobeChip(
                        label = status.label(),
                        selected = statusFilter == status,
                        onClick = { if (enabled) onStatusFilterChange(status) },
                        stateStyle = true,
                    )
                }
            }
        }
    }
}


/**
 * 分类和状态胶囊。设计图 361dp 量测视觉高 30，可点区补到 44，选中带底色加粗不只靠颜色。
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
    onClick: () -> Unit,
    onChangeStatus: (ItemStatus) -> Unit,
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
                contentDescription = "${entry.name}，${entry.detail}，${entry.status.label()}"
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
                if (entry.imageRes != null) {
                    Image(
                        painter = painterResource(entry.imageRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        if (entry.category == Category.ACCESSORY) {
                            drawScarf(garmentColor(entry.colorTier))
                        } else {
                            drawGarment(entry.kind, garmentColor(entry.colorTier))
                        }
                    }
                }
                if (entry.status == ItemStatus.WASHING || entry.status == ItemStatus.NEEDS_REPAIR) { // 已收纳不加角标，对设计图只标洗衣中
                    // 角标底用表面色加细边框：次级文字对比度亮暗都过 4.5
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.surface)
                            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            entry.status.label(),
                            style = WenwenTokens.Typography.label,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                ItemStatus.entries.forEach { status ->
                    DropdownMenuItem(
                        text = { Text("改为${status.label()}") },
                        leadingIcon = if (status == entry.status) {
                            {
                                Icon(
                                    painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            menuOpen = false
                            onChangeStatus(status)
                        },
                    )
                }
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

/** 配饰演示图示：围巾两垂片加流苏。真照片接线后和单品图一起换。 */
private fun DrawScope.drawScarf(color: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.30f, h * 0.14f),
        size = Size(w * 0.40f, h * 0.16f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
    )
    drawRoundRect(
        color.copy(alpha = 0.92f),
        topLeft = Offset(w * 0.34f, h * 0.26f),
        size = Size(w * 0.14f, h * 0.52f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
    )
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.54f, h * 0.26f),
        size = Size(w * 0.14f, h * 0.44f),
        cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
    )
    listOf(0.36f, 0.41f, 0.46f, 0.56f, 0.61f, 0.66f).forEach { x ->
        drawLine(
            color,
            Offset(w * x, h * 0.78f),
            Offset(w * x, h * 0.86f),
            strokeWidth = w * 0.02f,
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
    statusLabel: String?,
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
        WardrobeEmptyReason.STATUS_FILTER_EMPTY -> Quad(
            "没有${statusLabel ?: ""}的衣服",
            "已选的筛选条件保留着，清除后看全部衣服。",
            "清除筛选",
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

/** 我的风格和穿着统计两个入口，网格下方一组，统计只留利用率和闲置。 */
@Composable
private fun WardrobeEntryCards(onStyleClick: () -> Unit, onStatsClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        WardrobeEntryRow(
            iconRes = R.drawable.ic_dress,
            title = "我的风格",
            subtitle = "柔和通勤 · 极简韩系",
            onClick = onStyleClick,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 54.dp)
                .height(1.dp)
                .background(colors.iconBackground),
        )
        WardrobeEntryRow(
            iconRes = R.drawable.ic_stats,
            title = "穿着统计",
            subtitle = "只看利用率和闲置",
            onClick = onStatsClick,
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
private fun WardrobeUndoBar(itemName: String, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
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
            "已删除「$itemName」",
            style = WenwenTokens.Typography.caption,
            color = colors.onPrimaryButton,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .height(WenwenTokens.Spacing.minTouchTarget)
                .clickable { onUndo() }
                .padding(horizontal = 8.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = "撤销删除"
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "撤销",
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onPrimaryButton,
            )
        }
    }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun WardrobeLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { WardrobeScreen(onNavigate = {}) }
}

@Preview(widthDp = 361, heightDp = 1080, showBackground = true)
@Composable
private fun WardrobeDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { WardrobeScreen(onNavigate = {}) }
}
