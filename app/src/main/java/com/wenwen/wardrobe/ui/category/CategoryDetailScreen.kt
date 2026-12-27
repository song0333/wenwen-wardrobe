/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.wenwen.wardrobe.ui.category

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.ui.components.DemoBadge
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.detail.ComboSuggestion
import com.wenwen.wardrobe.ui.detail.DetailField
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.notice.ForwardTopNotice
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 衣橱类别二级页 A2（Issue #651，用户 2026-12-27 定版）：顶栏
 * 类别名加件数序号，大图 424dp 占屏高 53% 左右滑翻本件照片、
 * 最后一页介绍页，名称加爱心，两排 60dp 小图可见 10 件、选中
 * 粉框、超 10 件横向滚动露边，底部用它搭一套加编辑。常搭、
 * 暂不推荐、记录穿着、复制、删除收右上菜单；标签详情点按进
 * 编辑页。落库动作全走宿主回调，与单品详情同一套，不复制。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    category: WardrobeCategory,
    items: List<ItemDetailData>,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    focusItemId: String? = null,
    loading: Boolean = false,
    errorMessage: String? = null,
    isDemo: Boolean = false,
    reduceMotion: Boolean = false,
    externalMessage: String? = null,
    photoFileFor: (String) -> File? = { null },
    /** 编辑返回停介绍页：宿主每次从编辑返回递增令牌，页面滑到介绍页。 */
    returnIntroToken: Long = 0L,
    /** 当前件变化通知宿主观察照片组。 */
    onCurrentItemChanged: (String?) -> Unit = {},
    onEdit: (ItemDetailData) -> Unit = {},
    onDataChanged: (ItemDetailData) -> Unit = {},
    onRecordWear: (ItemDetailData) -> Unit = {},
    onDeleted: suspend (ItemDetailData) -> Boolean = { true },
    onUndoDelete: suspend (ItemDetailData) -> Boolean = { true },
    onClone: (suspend (ItemDetailData) -> Boolean)? = null,
    onUseInOutfit: (String) -> Unit = {},
    onOpenCombo: (ComboSuggestion) -> Unit = {},
    onImportClick: () -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf<String?>(null) }
    ForwardTopNotice(text = externalMessage ?: statusText)
    var selectedId by rememberSaveable(category.name, focusItemId) {
        mutableStateOf(focusItemId)
    }
    var savedPage by rememberSaveable(category.name, focusItemId) {
        mutableIntStateOf(0)
    }
    var showMore by remember { mutableStateOf(false) }
    var showCombos by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingUndo by remember { mutableStateOf<ItemDetailData?>(null) }
    var actionBusy by remember { mutableStateOf(false) }
    // 喜欢与暂不推荐的即时回显：宿主落库后数据回流覆盖同值，
    // 落库失败由宿主提示，页面不假报已保存之外的状态。
    val likedOverride = remember { mutableStateMapOf<String, Boolean>() }
    val excludeOverride = remember { mutableStateMapOf<String, Boolean>() }

    val ids = items.map { it.id }
    val currentId = categorySelectedId(ids, selectedId, focusItemId)
    val currentIndex = ids.indexOf(currentId)
    val current = items.getOrNull(currentIndex)
    LaunchedEffect(currentId) { onCurrentItemChanged(currentId) }
    // 选中件被删或改类别离开本类时，落位到解析出的当前件并回封面。
    LaunchedEffect(currentId, selectedId) {
        if (currentId != null && selectedId != null && selectedId !in ids) {
            selectedId = currentId
            savedPage = 0
        }
    }
    LaunchedEffect(pendingUndo?.id) {
        if (pendingUndo != null) {
            delay(5000)
            if (!actionBusy) pendingUndo = null
        }
    }

    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            ),
    ) {
        Column(
            Modifier.fillMaxSize()
                .padding(horizontal = WenwenTokens.WardrobeCategory.pageMargin)
                .padding(
                    bottom = navigationBarBottom +
                        WenwenTokens.Spacing.contentGap,
                ),
        ) {
            WenwenSecondaryHeader(
                title = category.label,
                subtitle = when {
                    loading -> "正在整理衣橱"
                    items.isEmpty() -> "共 0 件"
                    else -> "共 ${items.size} 件 · ${currentIndex + 1} / ${items.size}"
                },
                onBack = onBack,
                parentMargin = WenwenTokens.WardrobeCategory.pageMargin,
            ) {
                Box(
                    Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                        .clickable(role = Role.Button) { showMore = !showMore }
                        .semantics { contentDescription = "更多" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more),
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(
                            WenwenTokens.ItemDetail.moreIconSize,
                        ),
                    )
                }
            }
            when {
                loading -> CategoryMessageCard("正在整理衣橱…")
                errorMessage != null -> CategoryMessageCard(errorMessage)
                current == null -> {
                    CategoryMessageCard(
                        "这一类还没有衣服，先录常穿的就能在这里翻看。",
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                    WenwenPrimaryButton(
                        text = "开始录入",
                        onClick = onImportClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    val data = current.copy(
                        liked = likedOverride[current.id] ?: current.liked,
                        excludeFromRecommendation =
                            excludeOverride[current.id]
                                ?: current.excludeFromRecommendation,
                    )
                    // 照片页封面在前，其余按原顺序；无照片组按封面一页。
                    val photos = remember(data.id, data.photos) {
                        val cover = data.photos.firstOrNull { it.isCover }
                        if (cover == null) {
                            data.photos
                        } else {
                            listOf(cover) + data.photos.filterNot { it == cover }
                        }
                    }
                    val pageCount = categoryPagerPageCount(photos.size)
                    val introIndex = categoryIntroPageIndex(photos.size)
                    val pagerState = rememberPagerState(
                        initialPage = savedPage.coerceIn(0, pageCount - 1),
                        pageCount = { pageCount },
                    )
                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.currentPage }.collect {
                            savedPage = it
                        }
                    }
                    // 照片组到达后页数变多，停在介绍页的意图不丢：
                    // savedPage 是旧介绍下标时跟到新介绍下标。
                    LaunchedEffect(pageCount, data.id) {
                        if (savedPage >= pageCount) {
                            pagerState.scrollToPage(introIndex)
                        }
                    }
                    var consumedIntroToken by rememberSaveable(
                        category.name, focusItemId,
                    ) { mutableStateOf(0L) }
                    LaunchedEffect(returnIntroToken, data.id, introIndex) {
                        if (returnIntroToken > consumedIntroToken) {
                            consumedIntroToken = returnIntroToken
                            if (reduceMotion) {
                                pagerState.scrollToPage(introIndex)
                            } else {
                                pagerState.animateScrollToPage(introIndex)
                            }
                        }
                    }
                    fun selectItem(item: ItemDetailData) {
                        if (item.id == data.id) return
                        selectedId = item.id
                        savedPage = 0
                        scope.launch {
                            if (reduceMotion) {
                                pagerState.scrollToPage(0)
                            } else {
                                pagerState.animateScrollToPage(0)
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f)) {
                        // 大图 424dp 占 800 屏高 53%；可用高不足时
                        // 弹性收缩保名称、小图与按钮一屏不滚动。
                        val reserved = WenwenTokens.WardrobeCategory.nameRowHeight +
                            WenwenTokens.WardrobeCategory.thumbSize * 2 +
                            WenwenTokens.WardrobeCategory.thumbGap +
                            WenwenTokens.Size.primaryButtonHeight +
                            WenwenTokens.Spacing.compactGap * 2 +
                            WenwenTokens.Spacing.cardGap
                        val heroHeight = minOf(
                            WenwenTokens.WardrobeCategory.heroHeight,
                            maxHeight - reserved,
                        ).coerceAtLeast(
                            WenwenTokens.WardrobeCategory.heroMinHeight,
                        )
                        Column(Modifier.fillMaxSize()) {
                            Box(
                                Modifier.fillMaxWidth().height(heroHeight)
                                    .semantics {
                                        val page = pagerState.currentPage
                                        contentDescription = if (page == introIndex) {
                                            "${data.name}介绍页"
                                        } else {
                                            "${data.name}照片，第 ${page + 1} 张，" +
                                                "共 ${photos.size.coerceAtLeast(1)} 张"
                                        }
                                        customActions = buildList {
                                            if (page > 0) {
                                                add(
                                                    androidx.compose.ui.semantics
                                                        .CustomAccessibilityAction(
                                                            "上一页",
                                                        ) {
                                                            scope.launch {
                                                                pagerState
                                                                    .animateScrollToPage(
                                                                        page - 1,
                                                                    )
                                                            }
                                                            true
                                                        },
                                                )
                                            }
                                            if (page < introIndex) {
                                                add(
                                                    androidx.compose.ui.semantics
                                                        .CustomAccessibilityAction(
                                                            "下一页",
                                                        ) {
                                                            scope.launch {
                                                                pagerState
                                                                    .animateScrollToPage(
                                                                        page + 1,
                                                                    )
                                                            }
                                                            true
                                                        },
                                                )
                                            }
                                        }
                                    },
                            ) {
                                HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 1,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    if (page == introIndex) {
                                        CategoryIntroPage(
                                            data = data,
                                            onEdit = { onEdit(data) },
                                        )
                                    } else {
                                        CategoryPhotoPage(
                                            data = data,
                                            photo = photos.getOrNull(page),
                                            isDemo = isDemo,
                                            photoFileFor = photoFileFor,
                                        )
                                    }
                                }
                                // caption 胶囊左下：封面显「封面」，
                                // 有 caption 显 caption，介绍页不显。
                                val page = pagerState.currentPage
                                val caption = when {
                                    page == introIndex -> null
                                    page == 0 -> "封面"
                                    else -> photos.getOrNull(page)?.caption
                                        ?.takeIf { it.isNotBlank() }
                                }
                                if (caption != null) {
                                    Text(
                                        caption,
                                        style = WenwenTokens.Typography.imageBadgeLine.scaledContent(LocalContentFontScale.current),
                                        color = colors.onImageBadge,
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.BottomStart)
                                            .padding(
                                                start = WenwenTokens.Spacing.cardGap,
                                                bottom = WenwenTokens.Spacing.cardGap,
                                            )
                                            .clip(WenwenTokens.Radius.capsule)
                                            .background(colors.imageBadgeBackground)
                                            .padding(
                                                horizontal = WenwenTokens.Spacing.looseGap,
                                                vertical = WenwenTokens.Spacing.tinyGap,
                                            ),
                                    )
                                }
                                // 小圆点指示：照片页加介绍页，当前粉点。
                                Row(
                                    Modifier.align(Alignment.BottomCenter)
                                        .padding(bottom = WenwenTokens.Spacing.cardGap),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        WenwenTokens.Spacing.inlineGap,
                                    ),
                                ) {
                                    repeat(pageCount) { index ->
                                        Box(
                                            Modifier.size(
                                                if (index == page) {
                                                    WenwenTokens.ItemDetail
                                                        .pagerDotActiveSize
                                                } else {
                                                    WenwenTokens.ItemDetail
                                                        .pagerDotInactiveSize
                                                },
                                            ).clip(WenwenTokens.Radius.capsule)
                                                .background(
                                                    if (index == page) {
                                                        colors.accent
                                                    } else if (page == introIndex) {
                                                        // 介绍页白卡上白点看不见，换次级字色。
                                                        colors.textSecondary.copy(
                                                            alpha = WenwenTokens.Alpha
                                                                .pagerDotInactive,
                                                        )
                                                    } else {
                                                        colors.onImageBadge.copy(
                                                            alpha = WenwenTokens.Alpha
                                                                .pagerDotInactive,
                                                        )
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                            // 名称加爱心行：爱心只切换喜欢状态。
                            Row(
                                Modifier.fillMaxWidth()
                                    .heightIn(
                                        min = WenwenTokens.WardrobeCategory
                                            .nameRowHeight,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    data.name,
                                    style = WenwenTokens.Typography.sectionTitle.scaledContent(LocalContentFontScale.current),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                        .semantics { heading() },
                                )
                                Box(
                                    Modifier.size(
                                        WenwenTokens.Spacing.minTouchTarget,
                                    ).toggleable(
                                        value = data.liked,
                                        role = Role.Switch,
                                    ) {
                                        val next = !data.liked
                                        likedOverride[data.id] = next
                                        onDataChanged(data.copy(liked = next))
                                        statusText = if (next) "已喜欢" else "已取消喜欢"
                                    }.semantics {
                                        contentDescription =
                                            if (data.liked) "已喜欢" else "喜欢"
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (data.liked) {
                                                R.drawable.ic_like_filled
                                            } else {
                                                R.drawable.ic_like
                                            },
                                        ),
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(
                                            WenwenTokens.Size.iconLarge,
                                        ),
                                    )
                                }
                            }
                            CategoryThumbRows(
                                items = items,
                                currentId = data.id,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                onSelect = ::selectItem,
                            )
                            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(
                                    WenwenTokens.Spacing.cardGap,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WenwenPrimaryButton(
                                    text = "用它搭一套",
                                    onClick = { onUseInOutfit(data.id) },
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier.height(
                                        WenwenTokens.Size.primaryButtonHeight,
                                    ).clip(WenwenTokens.Radius.capsule)
                                        .background(colors.surface)
                                        .border(
                                            1.dp, colors.outlineSubtle,
                                            WenwenTokens.Radius.capsule,
                                        )
                                        .clickable(role = Role.Button) {
                                            onEdit(data)
                                        }
                                        .padding(
                                            horizontal = WenwenTokens.Spacing
                                                .sectionGap,
                                        )
                                        .semantics {
                                            contentDescription = "编辑"
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "编辑",
                                        style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                    if (showMore) {
                        CategoryMoreMenu(
                            data = data,
                            canClone = onClone != null,
                            onDismiss = { showMore = false },
                            onCombos = {
                                showMore = false
                                if (data.combos.isEmpty()) {
                                    statusText = "还没有常搭组合，保存搭配后会出现在这里"
                                } else {
                                    showCombos = true
                                }
                            },
                            onToggleExclude = {
                                showMore = false
                                val next = !data.excludeFromRecommendation
                                excludeOverride[data.id] = next
                                onDataChanged(
                                    data.copy(excludeFromRecommendation = next),
                                )
                                statusText = if (next) {
                                    "已设为暂不参与推荐"
                                } else {
                                    "已恢复参与推荐"
                                }
                            },
                            onRecordWear = {
                                showMore = false
                                onRecordWear(data)
                                statusText = "已记录穿着"
                            },
                            onClone = {
                                showMore = false
                                val clone = onClone
                                if (!actionBusy && clone != null) {
                                    actionBusy = true
                                    scope.launch {
                                        clone(data)
                                        actionBusy = false
                                    }
                                }
                            },
                            onDelete = {
                                showMore = false
                                confirmDelete = true
                            },
                        )
                    }
                    if (showCombos) {
                        ModalBottomSheet(
                            onDismissRequest = { showCombos = false },
                            containerColor = colors.pageBackground,
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(
                                    horizontal = WenwenTokens.Spacing.pageMargin,
                                    vertical = WenwenTokens.Spacing.contentGap,
                                ),
                            ) {
                                Text(
                                    "常搭组合",
                                    style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
                                    color = colors.textPrimary,
                                )
                                Spacer(
                                    Modifier.height(WenwenTokens.Spacing.cardGap),
                                )
                                data.combos.forEach { combo ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(WenwenTokens.Radius.cardSmall)
                                            .background(colors.surface)
                                            .clickable(role = Role.Button) {
                                                showCombos = false
                                                onOpenCombo(combo)
                                            }
                                            .padding(WenwenTokens.Spacing.cardGap)
                                            .semantics {
                                                contentDescription = combo.label
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CategoryComboPhoto(
                                            combo.photoHashA, combo.imageResA,
                                            photoFileFor,
                                        )
                                        Spacer(
                                            Modifier.width(
                                                WenwenTokens.Spacing.compactGap,
                                            ),
                                        )
                                        CategoryComboPhoto(
                                            combo.photoHashB, combo.imageResB,
                                            photoFileFor,
                                        )
                                        Spacer(
                                            Modifier.width(
                                                WenwenTokens.Spacing.cardGap,
                                            ),
                                        )
                                        Text(
                                            combo.label,
                                            style = WenwenTokens.Typography.bodyLine.scaledContent(LocalContentFontScale.current),
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(
                                        Modifier.height(
                                            WenwenTokens.Spacing.compactGap,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (confirmDelete) {
                        AlertDialog(
                            onDismissRequest = {
                                if (!actionBusy) confirmDelete = false
                            },
                            title = {
                                Text(
                                    "删除「${data.name}」？",
                                    style = WenwenTokens.Typography.bodyStrong
                                        .scaledContent(
                                            LocalContentFontScale.current,
                                        ),
                                )
                            },
                            text = {
                                Text(
                                    "删除后可撤销。已保存的搭配不会被删，收藏里会提示移除。" +
                                        "试穿缓存标记会一并撤销，撤销删除不会恢复它。",
                                    style = WenwenTokens.Typography.bodyLine
                                        .scaledContent(
                                            LocalContentFontScale.current,
                                        ),
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = !actionBusy,
                                    onClick = {
                                        actionBusy = true
                                        scope.launch {
                                            if (onDeleted(data)) {
                                                pendingUndo = data
                                                selectedId =
                                                    categoryDeleteLandingId(
                                                        ids, data.id,
                                                    )
                                                savedPage = 0
                                                statusText = "已删除「${data.name}」"
                                            }
                                            confirmDelete = false
                                            actionBusy = false
                                        }
                                    },
                                ) {
                                    Text(
                                        "删除",
                                        style = WenwenTokens.Typography.bodyStrong
                                            .scaledContent(
                                                LocalContentFontScale.current,
                                            ),
                                    )
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    enabled = !actionBusy,
                                    onClick = { confirmDelete = false },
                                ) {
                                    Text(
                                        "取消",
                                        style = WenwenTokens.Typography.bodyLine
                                            .scaledContent(
                                                LocalContentFontScale.current,
                                            ),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        // 删除撤销条：落库成功才出现，五秒窗口，撤销成功定位回该件。
        pendingUndo?.let { deleted ->
            Row(
                Modifier.align(Alignment.BottomCenter)
                    .padding(
                        bottom = navigationBarBottom +
                            WenwenTokens.ItemDetail.undoBarBottomOffset,
                    )
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.chipSelected)
                    .padding(
                        start = WenwenTokens.Spacing.cardGap,
                        end = WenwenTokens.Spacing.inlineGap,
                        top = WenwenTokens.Spacing.inlineGap,
                        bottom = WenwenTokens.Spacing.inlineGap,
                    )
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已删除「${deleted.name}」",
                    style = WenwenTokens.Typography.captionDense.scaledContent(LocalContentFontScale.current),
                    color = colors.onChipSelected,
                    maxLines = 1,
                )
                Spacer(Modifier.width(WenwenTokens.Spacing.inlineGap))
                Text(
                    "撤销",
                    style = WenwenTokens.Typography.captionDenseStrong.scaledContent(LocalContentFontScale.current),
                    color = colors.onChipSelected,
                    modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                        .clickable(role = Role.Button) {
                            if (!actionBusy) {
                                actionBusy = true
                                scope.launch {
                                    if (onUndoDelete(deleted)) {
                                        pendingUndo = null
                                        selectedId = deleted.id
                                        savedPage = 0
                                        statusText = "已恢复「${deleted.name}」"
                                    }
                                    actionBusy = false
                                }
                            }
                        }
                        .padding(
                            horizontal = WenwenTokens.Spacing.looseGap,
                            vertical = WenwenTokens.Spacing.inlineGap,
                        )
                        .semantics { contentDescription = "撤销删除" },
                )
                Text(
                    "关闭",
                    style = WenwenTokens.Typography.captionDense.scaledContent(LocalContentFontScale.current),
                    color = colors.onChipSelected,
                    modifier = Modifier.clip(WenwenTokens.Radius.capsule)
                        .clickable(role = Role.Button) {
                            if (!actionBusy) pendingUndo = null
                        }
                        .padding(
                            horizontal = WenwenTokens.Spacing.looseGap,
                            vertical = WenwenTokens.Spacing.inlineGap,
                        )
                        .semantics { contentDescription = "关闭撤销提示" },
                )
            }
        }
    }
}

/** 大图照片页：裁切填满，缺图诚实占位不拿演示图顶替真实单品。 */
@Composable
private fun CategoryPhotoPage(
    data: ItemDetailData,
    photo: ItemPhoto?,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxSize().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.productCardBackground),
    ) {
        val mainBitmap = rememberItemPhoto(
            photo?.photoHash ?: data.photoHash, photoFileFor,
            PhotoVariant.Main1600,
        )
        val listBitmap = rememberItemPhoto(
            photo?.photoHash ?: data.photoHash, photoFileFor,
        )
        val bitmap = mainBitmap ?: listBitmap
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = data.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            isDemo && data.imageRes != null -> Image(
                painter = painterResource(data.imageRes),
                contentDescription = data.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_dress),
                    contentDescription = "${data.name}照片暂不可用",
                    tint = colors.accentStrong,
                    modifier = Modifier.size(
                        WenwenTokens.Size.missingPhotoIconSize,
                    ),
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    if (data.photoHash == null) {
                        "还没有照片，去编辑里换一张"
                    } else {
                        "照片暂不可用"
                    },
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                )
            }
        }
        if (isDemo) {
            DemoBadge(
                Modifier.align(Alignment.TopStart).padding(
                    start = WenwenTokens.Spacing.cardGap,
                    top = WenwenTokens.Spacing.cardGap,
                ),
            )
        }
    }
}

/**
 * 介绍页：名称、颜色类别、备注、标签与字段表。无备注不占位，
 * 缺字段不生成行；字段表区域点按进编辑页（标签详情进编辑）。
 */
@Composable
private fun CategoryIntroPage(data: ItemDetailData, onEdit: () -> Unit) {
    val colors = LocalWenwenColors.current
    val fields = (data.coreFields + data.moreFields)
        .filterNot { it.label == "备注" || it.label == "标签" }
    Box(
        Modifier.fillMaxSize().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(WenwenTokens.WardrobeCategory.introPadding)
                .padding(bottom = WenwenTokens.Spacing.sectionGap),
        ) {
            Text(
                data.name,
                style = WenwenTokens.Typography.titleLarge.scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            if (data.meta.isNotBlank()) {
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                Text(
                    data.meta,
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                )
            }
            data.note?.takeIf { it.isNotBlank() }?.let { note ->
                Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                Text(
                    "介绍",
                    style = WenwenTokens.Typography.bodyStrong.scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    note,
                    style = WenwenTokens.Typography.bodyLine.scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                )
            }
            if (data.tags.isNotEmpty() || fields.isNotEmpty()) {
                Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
                Column(
                    Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
                        .clickable(role = Role.Button) { onEdit() }
                        .semantics {
                            contentDescription = "标签详情，点按编辑"
                        },
                ) {
                    if (data.tags.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(
                                WenwenTokens.Spacing.chipGap,
                            ),
                        ) {
                            data.tags.forEach { tag ->
                                Text(
                                    tag,
                                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                                    color = colors.accentStrong,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(WenwenTokens.Radius.capsule)
                                        .background(colors.accentSoft)
                                        .padding(
                                            horizontal = WenwenTokens.Spacing
                                                .looseGap,
                                            vertical = WenwenTokens.Spacing
                                                .tinyGap,
                                        ),
                                )
                            }
                        }
                        if (fields.isNotEmpty()) {
                            Spacer(
                                Modifier.height(WenwenTokens.Spacing.cardGap),
                            )
                        }
                    }
                    fields.forEach { field ->
                        CategoryFieldRow(field)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFieldRow(field: DetailField) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .padding(vertical = WenwenTokens.ItemDetail.fieldValueVerticalPadding),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            field.label,
            style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            modifier = Modifier.width(WenwenTokens.ItemDetail.fieldLabelWidth),
        )
        Text(
            field.value,
            style = WenwenTokens.Typography.bodyLine.scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 两排小图：两件一列横向滚动，可见 10 件，选中粉框，露边提示。 */
@Composable
private fun CategoryThumbRows(
    items: List<ItemDetailData>,
    currentId: String,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onSelect: (ItemDetailData) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val columns = remember(items) { items.chunked(2) }
    val listState = rememberLazyListState()
    val currentColumn = items.indexOfFirst { it.id == currentId } / 2
    var lastAutoScrollId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentId, currentColumn) {
        if (currentColumn < 0 || lastAutoScrollId == currentId) return@LaunchedEffect
        lastAutoScrollId = currentId
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        if (currentColumn !in visible) {
            listState.animateScrollToItem(currentColumn)
        }
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(
            WenwenTokens.WardrobeCategory.thumbGap,
        ),
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "本类单品，共 ${items.size} 件"
        },
    ) {
        itemsIndexed(
            columns,
            key = { _, column -> column.first().id },
            contentType = { _, _ -> "category-thumb-column" },
        ) { _, column ->
            Column(
                verticalArrangement = Arrangement.spacedBy(
                    WenwenTokens.WardrobeCategory.thumbGap,
                ),
            ) {
                column.forEach { item ->
                    val selected = item.id == currentId
                    Box(
                        Modifier.size(WenwenTokens.WardrobeCategory.thumbSize)
                            .clip(WenwenTokens.Radius.smallSurface)
                            .background(colors.productCardBackground)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        WenwenTokens.WardrobeCategory
                                            .thumbBorderWidth,
                                        colors.accent,
                                        WenwenTokens.Radius.smallSurface,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(role = Role.Button) { onSelect(item) }
                            .semantics {
                                contentDescription = item.name
                                this.selected = selected
                            },
                    ) {
                        val bitmap = rememberItemPhoto(
                            item.photoHash, photoFileFor,
                            PhotoVariant.Thumbnail200,
                        )
                        when {
                            bitmap != null -> Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            isDemo && item.imageRes != null -> Image(
                                painter = painterResource(item.imageRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> Icon(
                                painter = painterResource(R.drawable.ic_dress),
                                contentDescription = null,
                                tint = colors.accentStrong,
                                modifier = Modifier.align(Alignment.Center)
                                    .size(WenwenTokens.Size.iconLarge),
                            )
                        }
                    }
                }
                if (column.size == 1) {
                    Spacer(
                        Modifier.size(WenwenTokens.WardrobeCategory.thumbSize),
                    )
                }
            }
        }
    }
}

/** 右上菜单：常搭、暂不推荐、记录穿着、复制、删除。 */
@Composable
private fun CategoryMoreMenu(
    data: ItemDetailData,
    canClone: Boolean,
    onDismiss: () -> Unit,
    onCombos: () -> Unit,
    onToggleExclude: () -> Unit,
    onRecordWear: () -> Unit,
    onClone: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(Modifier.fillMaxSize().clickable { onDismiss() }) {
        Column(
            Modifier.align(Alignment.TopEnd)
                .padding(
                    top = WenwenTokens.WardrobeCategory.menuTopOffset,
                    end = WenwenTokens.WardrobeCategory.pageMargin,
                )
                .clip(WenwenTokens.Radius.cardSmall)
                .background(colors.settingsCardSurface)
                .border(1.dp, colors.outlineSubtle, WenwenTokens.Radius.cardSmall)
                .padding(vertical = WenwenTokens.Spacing.inlineGap),
        ) {
            CategoryMenuItem("常搭组合", onCombos)
            CategoryMenuItem(
                if (data.excludeFromRecommendation) {
                    "暂不推荐 · 已开启"
                } else {
                    "暂不推荐"
                },
                onToggleExclude,
            )
            CategoryMenuItem("记录穿着", onRecordWear)
            if (canClone) CategoryMenuItem("复制一件", onClone)
            CategoryMenuItem("删除单品", onDelete)
        }
    }
}

@Composable
private fun CategoryMenuItem(label: String, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Text(
        label,
        style = WenwenTokens.Typography.bodyLine.scaledContent(LocalContentFontScale.current),
        color = colors.textPrimary,
        modifier = Modifier.clickable(role = Role.Button) { onClick() }
            .padding(
                horizontal = WenwenTokens.Spacing.pageMargin,
                vertical = WenwenTokens.Spacing.cardGap,
            )
            .semantics { contentDescription = label },
    )
}

@Composable
private fun CategoryComboPhoto(
    photoHash: String?,
    imageRes: Int?,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.size(WenwenTokens.WardrobeCategory.thumbSize)
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.productCardBackground),
    ) {
        val bitmap = rememberItemPhoto(photoHash, photoFileFor)
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            imageRes != null -> Image(
                painter = painterResource(imageRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Icon(
                painter = painterResource(R.drawable.ic_dress),
                contentDescription = null,
                tint = colors.accentStrong,
                modifier = Modifier.align(Alignment.Center)
                    .size(WenwenTokens.Size.iconLarge),
            )
        }
    }
}

@Composable
private fun CategoryMessageCard(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .padding(
                horizontal = WenwenTokens.Spacing.pageMargin,
                vertical = WenwenTokens.ItemDetail.messageCardVerticalPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.bodyLine.scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
        )
    }
}

internal fun demoCategoryItems(): List<ItemDetailData> = listOf(
    ItemDetailData(
        id = "demo-knit", name = "针织打底", meta = "米白 · 上衣",
        note = "领口不勒，单穿不透。配大衣和西裤都顺。",
        tags = listOf("春秋", "简约"),
        coreFields = listOf(
            DetailField("品类", "上衣"),
            DetailField("颜色", "米白"),
            DetailField("季节", "春秋 / 冬"),
        ),
        moreFields = listOf(
            DetailField("厚度", "薄款"),
            DetailField("风格", "简约"),
        ),
    ),
    ItemDetailData(id = "demo-shirt", name = "白衬衫", meta = "白色 · 上衣"),
    ItemDetailData(id = "demo-coat", name = "驼色大衣", meta = "驼色 · 外套"),
)

@Preview(showBackground = true, widthDp = 361, heightDp = 800)
@Composable
private fun CategoryDetailLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        CategoryDetailScreen(
            category = WardrobeCategory.TOP,
            items = demoCategoryItems(),
            focusItemId = "demo-knit",
            isDemo = true,
        )
    }
}

@Preview(showBackground = true, widthDp = 361, heightDp = 800)
@Composable
private fun CategoryDetailDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        CategoryDetailScreen(
            category = WardrobeCategory.TOP,
            items = demoCategoryItems(),
            focusItemId = "demo-knit",
            isDemo = true,
        )
    }
}
