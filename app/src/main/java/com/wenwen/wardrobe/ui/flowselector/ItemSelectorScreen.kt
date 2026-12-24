package com.wenwen.wardrobe.ui.flowselector

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.notice.ForwardTopNotice
import com.wenwen.wardrobe.ui.notice.TopNoticeKind
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.layout.wenwenScrollableContent
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader

/**
 * 18 单品选择器（Issue #86/#166）。由搭配页部位行进入（导航 ItemSelector）：
 * 返回、去衣橱、去录入、提交结果都经回调交给调用方。
 * 生产候选只含 Room 未删除单品与真实照片，空衣橱诚实空状态引导录入；
 * 演示数据只由调用方显式注入并带演示标签，不重蹈生产默认演示数据。
 * initialState 是宿主当前状态，变化直接渲染，不在页面内另存副本；
 * 控制器只建一次，候选池、筛选和锁定变化经同步方法更新，
 * 搜索、筛选和仍在池中的选中不因 Room 发射被清。
 * 几何（361x800 设计图实测）：搜索 y92 高 33，筛选 y137 高 32，
 * 网格 y185 起 3 列卡宽约 101 图高 130，主按钮 y700 高 52。
 * 搜索与筛选可点区补足 44，视觉尺寸按设计图，网格起点因此对齐 y185。
 * 筛选胶囊按真实分类与季节动态生成，超出宽度横向滚动，同高同视觉。
 */
@Composable
fun ItemSelectorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialState: SelectorUiState = SelectorUiState.Content(emptyList()),
    targetSlotLabel: String = "上衣",
    lockedItemIds: Set<String> = emptySet(),
    initialSelectedId: String? = null,
    /** 目标部位已锁定：只防自动改，亲手换/留空/AI 挑放行（Issue #441）。 */
    targetLocked: Boolean = false,
    /**
     * 锁态开关（Issue #550）：参数是期望的新锁态，返回宿主
     * 是否接受；宿主 MatchController 是锁态唯一权威，本页
     * 只按 targetLocked 参数显示，不另存副本。缺省不显示
     * 开关行（非搭配上下文）。
     */
    onToggleTargetLock: ((Boolean) -> Boolean)? = null,
    /** 目标部位当前可否上锁（已选单品或亲手留空）；不可时开关行明说原因。 */
    targetLockAvailable: Boolean = true,
    filters: List<SelectorFilter> = listOf(SelectorFilter("全部")),
    isDemo: Boolean = false,
    /** 提交前复查用的最新单品表，默认用当前列表。 */
    freshItems: () -> List<SelectorItem> = {
        (initialState as? SelectorUiState.Content)?.items ?: emptyList()
    },
    /** 返回是否回写成功；失败留在本屏保留选择并提示，不静默。 */
    onSubmit: (SelectorSubmitResult) -> Boolean = { true },
    onGoWardrobe: () -> Unit = {},
    /** 空衣橱或该部位为空时引导录入。 */
    onGoImport: () -> Unit = {},
    /**
     * 重试只触发宿主真重订 Room，结果以宿主新状态为准，
     * 不把点击当加载成功；默认空实现不制造假成功。
     */
    onRetry: () -> Unit = {},
    /** 真实照片文件解析，宿主按 LIST 档给；缺省无照片走占位。 */
    photoFileFor: (String) -> java.io.File? = { null },
    /**
     * 本部位未提交草稿（Issue #187）：宿主按部位键控保存，取消保留、
     * 确认成功清。缺省无草稿，页面行为与旧版一致。
     */
    savedDraft: SelectorSavedState? = null,
    onDraftChange: (SelectorSavedState) -> Unit = {},
    /**
     * 亲手留空（Issue #441）：返回是否回写成功，成功宿主返回搭配页。
     * 缺省不显示特殊格（非搭配上下文）。
     */
    onLeaveEmpty: (() -> Boolean)? = null,
    /**
     * 让 AI 挑一件（Issue #441）：宿主按当前这套挑本部位，成功返回
     * 填入单品与一句话理由（选中态同步到挑中件），返回空表示没挑成。
     * 缺省不显示特殊格。
     */
    onAiPick: (() -> SelectorAiPickResult?)? = null,
) {
    val colors = LocalWenwenColors.current
    val state = initialState
    val contentItems = (state as? SelectorUiState.Content)?.items
    // 控制器按目标部位建一次：候选池变化走 updateItems 保留
    // 搜索/筛选/选中，不因 Room 发射增删单品就重建清输入。
    val controller = remember(targetSlotLabel) {
        ItemSelectorController(
            items = contentItems ?: emptyList(),
            targetSlotLabel = targetSlotLabel,
            lockedItemIds = lockedItemIds,
            filters = filters,
            initialSelectedId = initialSelectedId,
            targetLocked = targetLocked,
        )
    }
    // 同步在组合期幂等完成：新状态首帧就渲染新池，
    // 不等副作用跑完再靠额外重组补一帧旧池。
    var syncedItems by remember(targetSlotLabel) {
        mutableStateOf<List<SelectorItem>?>(null)
    }
    if (contentItems != null && contentItems != syncedItems) {
        controller.updateItems(contentItems)
        syncedItems = contentItems
    }
    // 草稿只在权威池到达后恢复一次（Issue #187）：加载或失败态
    // 不拿空池误判选中已删；筛选胶囊同步后再恢复，稳定键才匹配得上。
    var draftRestored by remember(targetSlotLabel) { mutableStateOf(false) }
    if (!draftRestored && contentItems != null) {
        if (filters != controller.filters) controller.updateFilters(filters)
        savedDraft?.let { controller.restoreSavedState(it) }
        draftRestored = true
        // 校验后状态立即回写草稿：已删选中清掉后不操作退出，
        // 再进不从旧 id 重复恢复提示
        if (savedDraft != null) onDraftChange(controller.savedState())
    }
    if (filters != controller.filters) controller.updateFilters(filters)
    if (lockedItemIds != controller.lockedItemIds) {
        controller.updateLockedIds(lockedItemIds)
    }
    if (targetLocked != controller.targetLocked) {
        controller.updateTargetLocked(targetLocked)
    }
    // 快照状态镜像选中/搜索/筛选/提示，变化下传强制子内容重组
    var snapshot by remember(targetSlotLabel) {
        mutableStateOf(
            listOf(controller.selectedId, controller.query, controller.filterIndex, controller.statusMessage),
        )
    }
    fun bump() {
        snapshot = listOf(
            controller.selectedId, controller.query, controller.filterIndex, controller.statusMessage,
        )
        // 草稿同步回宿主按部位保存，取消返回再进同部位原样恢复
        if (draftRestored) onDraftChange(controller.savedState())
    }
    @Suppress("UNUSED_EXPRESSION") snapshot
    var submitError by remember(targetSlotLabel) { mutableStateOf<String?>(null) }
    var lockNotice by remember(targetSlotLabel) { mutableStateOf<String?>(null) }
    var lockNoticeSeq by remember(targetSlotLabel) { mutableStateOf(0) }
    var aiPickReason by remember(targetSlotLabel) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            // 沉浸铺满后标题避开状态栏和挖孔，底色照常铺到顶（与今日/搭配页同口径，Issue #142）
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            // 键盘避让统一走共享 Modifier：收起为导航栏+48，与原底部 Spacer 一致
            .wenwenScrollableContent(bottomOccupied = WenwenTokens.Selector.bumpBottomOccupied),
    ) {
        WenwenSecondaryHeader(
            title = "换一件$targetSlotLabel",
            subtitle = if (targetLocked) "已锁定只防自动改，亲手换也行" else "亲手换、留空、AI 挑都行",
            onBack = onBack,
            isDemo = isDemo,
        )
        if (onToggleTargetLock != null) {
            SelectorLockRow(
                targetSlotLabel = targetSlotLabel,
                locked = targetLocked,
                available = targetLockAvailable,
                onToggle = {
                    val desired = !targetLocked
                    if (onToggleTargetLock(desired)) {
                        lockNotice = if (desired) {
                            "已锁定$targetSlotLabel，洗牌和 AI 补全不会动它，点锁角标可解锁。"
                        } else {
                            "已解锁$targetSlotLabel，洗牌和 AI 补全可以换它。"
                        }
                        lockNoticeSeq++
                        submitError = null
                    } else {
                        submitError = "锁定没改成，搭配没变，正在收藏时稍等一下再试"
                    }
                },
            )
        }
        SearchField(
            query = controller.query,
            onQueryChange = { controller.updateQuery(it); bump() },
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            modifier = Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            controller.filters.forEachIndexed { index, filter ->
                SelectorChip(
                    label = filter.label,
                    selected = controller.filterIndex == index,
                    onClick = { controller.selectFilter(index); bump() },
                    contentDescription = "筛选${filter.label}",
                )
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        when (val s = state) {
            SelectorUiState.Loading -> {
                SelectorMessageCard(
                    message = "正在找$targetSlotLabel…",
                    actionText = null,
                    onAction = {},
                )
                Spacer(Modifier.weight(1f))
            }
            is SelectorUiState.Error -> {
                SelectorMessageCard(
                    message = s.message,
                    actionText = "重试",
                    onAction = {
                        // 失败保留搜索和筛选，只触发宿主真重订，
                        // 结果以宿主新状态为准，不把点击当成功。
                        onRetry()
                    },
                )
                Spacer(Modifier.weight(1f))
            }
            is SelectorUiState.Content -> {
                if (onLeaveEmpty != null || onAiPick != null) {
                    // 第一行两个特殊格（Issue #441）：留空与 AI 挑，
                    // 搭配条不加叉号，入口只在这里。
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Selector.bumpSpacedBy),
                        modifier = Modifier.fillMaxWidth().padding(bottom = WenwenTokens.Spacing.cardGap),
                    ) {
                        if (onLeaveEmpty != null) {
                            SelectorSpecialCell(
                                title = "不穿这一件",
                                subtitle = "留空",
                                contentDescription = "不穿这一件，$targetSlotLabel 留空",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    submitError = if (onLeaveEmpty()) {
                                        null
                                    } else {
                                        "没留成，搭配没变，再试一次"
                                    }
                                },
                            )
                        }
                        if (onAiPick != null) {
                            SelectorSpecialCell(
                                title = "让 AI 挑一件",
                                subtitle = "按这套推荐",
                                contentDescription = "让 AI 挑一件$targetSlotLabel，按这套推荐",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val pick = onAiPick()
                                    if (pick != null) {
                                        // 同步失败（挑中件不在本页池）清旧选择，
                                        // 就换这件禁用，AI 结果不被旧选择覆盖。
                                        if (!controller.forceSelect(pick.itemId)) {
                                            controller.clearSelection()
                                        }
                                        bump()
                                        aiPickReason = pick.reason
                                        submitError = null
                                    } else {
                                        // 失败清掉上一轮成功理由（终审 P1），
                                        // 失败态不与旧成功态同屏。
                                        aiPickReason = null
                                        submitError = "这个部位暂时没有合适的，搭配没变，再试一次"
                                    }
                                },
                            )
                        }
                    }
                }
                if (aiPickReason != null) {
                    Text(
                        aiPickReason.orEmpty(),
                        style = WenwenTokens.Typography.labelLarge,
                        color = colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(bottom = WenwenTokens.Spacing.compactGap),
                        textAlign = TextAlign.Center,
                    )
                    SelectorSecondaryButton(text = "回搭配看看", onClick = onBack)
                    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                }
                if (s.warning != null) {
                    Text(
                        s.warning,
                        style = WenwenTokens.Typography.labelLarge,
                        color = colors.textSecondary,
                        modifier = Modifier.fillMaxWidth()
                            .padding(bottom = WenwenTokens.Spacing.compactGap),
                        textAlign = TextAlign.Center,
                    )
                }
                val visible = controller.visibleItems()
                if (visible.isEmpty()) {
                    // 空状态三档：衣橱全空、该部位为空、筛选无结果，
                    // 文案和入口各说各的，不拿演示池冒充。
                    val wardrobeEmpty = s.items.isEmpty()
                    val slotEmpty = !wardrobeEmpty &&
                        s.items.none { it.slotLabel == targetSlotLabel }
                    SelectorMessageCard(
                        message = when {
                            wardrobeEmpty ->
                                "衣橱里还没有衣服，先录入几件再来选"
                            slotEmpty ->
                                "还没有$targetSlotLabel，录入一件或去衣橱看看"
                            controller.hasActiveFilter ->
                                "没有符合的$targetSlotLabel，清掉筛选看看"
                            else -> "没有合适的$targetSlotLabel，去衣橱看看"
                        },
                        actionText = if (controller.hasActiveFilter &&
                            !wardrobeEmpty && !slotEmpty
                        ) {
                            "清除筛选"
                        } else {
                            null
                        },
                        onAction = { controller.clearFilters(); bump() },
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                    if (wardrobeEmpty || slotEmpty) {
                        SelectorSecondaryButton(text = "去录入衣服", onClick = onGoImport)
                        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                    }
                    SelectorSecondaryButton(text = "去衣橱看看", onClick = onGoWardrobe)
                    Spacer(Modifier.weight(1f))
                } else {
                    // 搜索或筛选变化重建网格状态回到顶部，首次进入恢复保存位置
                    val gridState = remember(targetSlotLabel, controller.query, controller.filterIndex) {
                        androidx.compose.foundation.lazy.grid.LazyGridState(
                            firstVisibleItemIndex = controller.scrollPosition.index,
                            firstVisibleItemScrollOffset = controller.scrollPosition.offset,
                        )
                    }
                    LaunchedEffect(gridState) {
                        snapshotFlow {
                            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
                        }.collect { (index, offset) ->
                            controller.saveScrollPosition(index, offset)
                            if (draftRestored) {
                                onDraftChange(controller.savedState())
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Selector.bumpSpacedBy),
                        verticalArrangement = Arrangement.spacedBy(WenwenTokens.Selector.bumpSpacedBy22),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(
                            visible,
                            key = { "item-selector:item:${it.id}" },
                            contentType = { WenwenLazyContentType.ITEM_CARD },
                        ) { item ->
                            SelectorCard(
                                item = item,
                                selected = controller.selectedId == item.id,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                onClick = { controller.select(item.id); bump() },
                            )
                        }
                        item(
                            key = "item-selector:footer",
                            contentType = "item-selector:footer-row",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(WenwenTokens.Spacing.minTouchTarget)
                                    .clickable(role = Role.Button, onClick = onGoWardrobe)
                                    .semantics { contentDescription = "没有合适的，去衣橱看看" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "没有合适的？去衣橱看看",
                                    style = WenwenTokens.Typography.labelLarge,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
        // 提交错误与锁态结果走顶部浮层（#547/#550），状态行只留引导句。
        ForwardTopNotice(text = submitError, kind = TopNoticeKind.ERROR)
        ForwardTopNotice(text = lockNotice, key = lockNoticeSeq)
        SelectorStatusText(controller.statusMessage)
        SelectorPrimaryButton(
            text = "就换这件",
            // 加载/失败状态不许提交旧选择，候选池须来自当前成功加载的数据
            enabled = state is SelectorUiState.Content && controller.selectedId != null,
            onClick = {
                val result = controller.submit(freshItems())
                bump()
                if (result != null) {
                    submitError = if (onSubmit(result)) null else "没换成，搭配没变，再试一次"
                }
            },
        )
    }
}

/**
 * 选择器锁态行（Issue #550）：标题行下独立一行，左状态右
 * 动作，整行 44dp 热区；已锁定可直接解锁，未锁定可上锁，
 * 不必退回搭配页长按扇形。部位还没选单品时明说选好后
 * 才能锁定，不给点了必失败的假开关。
 */
@Composable
private fun SelectorLockRow(
    targetSlotLabel: String,
    locked: Boolean,
    available: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val canToggle = locked || available
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.surface)
            .then(
                if (canToggle) {
                    Modifier.clickable(role = Role.Button, onClick = onToggle)
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = when {
                    locked -> "$targetSlotLabel 已锁定，只防自动改，点按解锁"
                    available -> "$targetSlotLabel 未锁定，点按锁定"
                    else -> "$targetSlotLabel 还没选单品，选好提交后才能锁定"
                }
            }
            .padding(horizontal = WenwenTokens.Spacing.contentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(
                if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open,
            ),
            contentDescription = null,
            tint = if (locked) colors.accentPink else colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.Size.iconSmall),
        )
        Spacer(Modifier.size(WenwenTokens.Spacing.compactGap))
        Text(
            when {
                locked -> "$targetSlotLabel 已锁定 · 只防自动改"
                available -> "$targetSlotLabel 未锁定"
                else -> "$targetSlotLabel 还没选，选好后才能锁定"
            },
            style = WenwenTokens.Typography.caption
                .scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (canToggle) {
            Text(
                if (locked) "解锁" else "锁定",
                style = WenwenTokens.Typography.caption.copy(
                    fontWeight = FontWeight.SemiBold,
                ).scaledContent(LocalContentFontScale.current),
                color = colors.accentPink,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
}

/**
 * 选择页特殊格（Issue #441）：留空 / AI 挑，与单品卡同宽同圆角，
 * 文字两行完整显示，140% 字体不截断，热区不小于最小触摸目标。
 */
@Composable
private fun SelectorSpecialCell(
    title: String,
    subtitle: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = modifier
            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title,
                style = WenwenTokens.Typography.body,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                subtitle,
                style = WenwenTokens.Typography.labelLarge,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 搜索框。视觉高 33 圆角 12，可点区 44，清空按钮在有输入时出现。 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget),
        contentAlignment = Alignment.TopStart,
    ) {
        // 视觉底高 33 按设计图，输入与清空的实际可点区高 44
        Box(
            Modifier.fillMaxWidth().height(WenwenTokens.Size.searchFieldHeight)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.surface),
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Spacing.minTouchTarget)
                .padding(horizontal = WenwenTokens.Spacing.contentGap),
            verticalAlignment = Alignment.Top,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = WenwenTokens.Typography.caption.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentCamel),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                modifier = Modifier.weight(1f)
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .padding(top = WenwenTokens.Spacing.chipGap)
                    .semantics { contentDescription = "搜索名称或颜色" },
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            "搜索名称或颜色",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                Box(
                    Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable(role = Role.Button, onClick = { onQueryChange("") })
                        .semantics { contentDescription = "清空搜索" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "清空",
                        style = WenwenTokens.Typography.labelLarge,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** 网格卡。图高 130，选中驼色描边加勾，卡内名称，卡下名称加季节。 */
@Composable
private fun SelectorCard(
    item: SelectorItem,
    selected: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> java.io.File?,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = if (selected) {
                    "${item.name}，${item.statusLine}，已选中"
                } else {
                    "${item.name}，${item.statusLine}"
                }
            },
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Selector.selectorCardHeight)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.productCardBackground)
                .then(
                    if (selected) {
                        Modifier.border(WenwenTokens.Selector.selectorCardBorder, colors.accentCamel, WenwenTokens.Radius.smallSurface)
                    } else {
                        Modifier
                    },
                ),
        ) {
            // 真实照片优先，演示图只在显式演示态用，缺图占位不顶替（Issue #165）。
            val photoBitmap = rememberItemPhoto(item.photoHash, photoFileFor, PhotoVariant.List600)
            when {
                photoBitmap != null -> Image(
                    bitmap = photoBitmap,
                    contentDescription = "${item.name}的照片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                isDemo && item.imageRes != null -> Image(
                    painter = painterResource(item.imageRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> GarmentPlaceholder(
                    Modifier.size(WenwenTokens.Selector.selectorCardSize).align(Alignment.Center),
                )
            }
            if (item.imageFailed) {
                Text(
                    "图片没加载出来",
                    style = WenwenTokens.Typography.nano,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = WenwenTokens.Spacing.inlineGap),
                )
            }
            Text(
                item.name,
                style = WenwenTokens.Typography.micro
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth().padding(horizontal = WenwenTokens.Spacing.tinyGap, vertical = WenwenTokens.Spacing.tinyGap),
            )
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.accentCamel,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .padding(WenwenTokens.Spacing.inlineGap).size(WenwenTokens.Selector.selectorCardSize16),
                )
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        Text(
            item.name,
            style = WenwenTokens.Typography.lockRowText.scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            item.statusLine,
            style = WenwenTokens.Typography.lockRowSubText
                .scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

/** Preview 显式演示：演示单品加演示徽标，生产不走这里。 */
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemSelectorLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        ItemSelectorScreen(
            onBack = {},
            initialState = SelectorUiState.Content(demoSelectorItems()),
            initialSelectedId = "top-knit-cream",
            filters = DemoSelectorFilters,
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemSelectorDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        ItemSelectorScreen(
            onBack = {},
            initialState = SelectorUiState.Content(demoSelectorItems()),
            initialSelectedId = "top-knit-cream",
            filters = DemoSelectorFilters,
            isDemo = true,
        )
    }
}
