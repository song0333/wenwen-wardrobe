package com.wenwen.wardrobe.ui.myoutfits

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.likes.demoLikeEntries
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.theme.scaledContent
import java.io.File
import kotlin.math.abs

/** 统一卡数据：收藏与喜欢映射到同一形态，数据双列表不合并（Issue #294）。 */
private data class SavedOutfitCardData(
    val id: String,
    val name: String,
    val dateLabel: String?,
    val coverPhotoHash: String?,
    @DrawableRes val coverImageRes: Int?,
    val items: List<FavoriteItemThumb>,
    val hasMissingItem: Boolean,
)

/**
 * 心动搭配（Issue #523，原搭配收藏改名）：二级标题降档与返回对齐，
 * 收藏的/喜欢的分段吸顶（标题与分段在网格外固定，网格在下方滚动），
 * 双列错落瀑布流卡只留封面、短标题、日期与爱心；删单品名堆叠与
 * 重复大图，移除降权重为卡上爱心。点卡进详情浮层（封面加单品条），
 * 长按大图预览；试穿只从详情/预览进，不再点卡直跳（父项 #519）。
 * 收藏与喜欢数据双列表不合并，切分段只换页内状态不进返回栈。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MyOutfitsScreen(
    segment: SavedOutfitSegment,
    onSegmentChange: (SavedOutfitSegment) -> Unit,
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    favoritesState: FavoritesUiState,
    likesState: LikesUiState,
    onRemoveFavorite: (String) -> Unit,
    onRemoveLike: (String) -> Unit,
    onOpenFavorite: (String) -> Unit,
    onOpenLike: (String) -> Unit,
    onRetryFavorites: () -> Unit,
    onRetryLikes: () -> Unit,
    onUndoRemoveFavorite: () -> Unit,
    onUndoRemoveLike: () -> Unit,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
    favoriteRemoveNotice: String? = null,
    likeRemoveNotice: String? = null,
    favoriteUndoNotice: String? = null,
    likeUndoNotice: String? = null,
    removingFavoriteIds: Set<String> = emptySet(),
    removingLikeIds: Set<String> = emptySet(),
    photoFileFor: (String) -> File? = { null },
) {
    val colors = LocalWenwenColors.current
    val favoriteCount = when (favoritesState) {
        is FavoritesUiState.Content -> favoritesState.entries.size
        FavoritesUiState.Empty -> 0
        else -> null
    }
    val likeCount = when (likesState) {
        is LikesUiState.Content -> likesState.entries.size
        LikesUiState.Empty -> 0
        else -> null
    }
    val subtitle = if (favoriteCount != null && likeCount != null) {
        "收藏 $favoriteCount 套 · 喜欢 $likeCount 套"
    } else {
        "收藏存好以后穿 · 喜欢是口味信号"
    }
    val cards: List<SavedOutfitCardData> = when (segment) {
        SavedOutfitSegment.Favorites ->
            (favoritesState as? FavoritesUiState.Content)?.entries.orEmpty().map { entry ->
                SavedOutfitCardData(
                    id = entry.id,
                    name = entry.name,
                    dateLabel = entry.dateLabel,
                    coverPhotoHash = entry.coverPhotoHash,
                    coverImageRes = entry.coverImageRes,
                    items = entry.items,
                    hasMissingItem = entry.hasMissingItem,
                )
            }
        SavedOutfitSegment.Likes ->
            (likesState as? LikesUiState.Content)?.entries.orEmpty().map { entry ->
                SavedOutfitCardData(
                    id = entry.outfitId,
                    name = entry.name,
                    dateLabel = entry.dateLabel.takeIf { it.isNotBlank() },
                    coverPhotoHash = entry.photoHash,
                    coverImageRes = entry.imageRes,
                    items = entry.items,
                    hasMissingItem = entry.hasMissingItem,
                )
            }
    }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 双分段各自保留滚动位置，切分段不串（Issue #294 codex 讨论）。
    val favoritesGridState = remember { LazyStaggeredGridState() }
    val likesGridState = remember { LazyStaggeredGridState() }
    // 详情/预览浮层：点卡详情带单品条，长按预览只有大图与动作。
    var overlayId by remember(segment) { mutableStateOf<String?>(null) }
    var overlayShowsItems by remember(segment) { mutableStateOf(false) }
    val overlayCard = cards.firstOrNull { it.id == overlayId }
    fun remove(card: SavedOutfitCardData) {
        when (segment) {
            SavedOutfitSegment.Favorites -> onRemoveFavorite(card.id)
            SavedOutfitSegment.Likes -> onRemoveLike(card.id)
        }
    }
    fun tryOn(card: SavedOutfitCardData) {
        overlayId = null
        when (segment) {
            SavedOutfitSegment.Favorites -> onOpenFavorite(card.id)
            SavedOutfitSegment.Likes -> onOpenLike(card.id)
        }
    }
    Column(
        modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin),
    ) {
        // 标题降档与返回对齐（Issue #523）：二级标题档，不再 28sp 大标题。
        Row(
            Modifier.padding(top = WenwenTokens.Spacing.compactGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_chevron_left), "返回",
                tint = colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                    .clickable { onBack() }.padding(WenwenTokens.Spacing.looseGap),
            )
            Column {
                Text(
                    "心动搭配",
                    style = WenwenTokens.Typography.headerSecondaryTitle,
                    color = colors.textPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        subtitle,
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                    if (isDemo) {
                        Box(
                            Modifier.padding(start = WenwenTokens.Spacing.compactGap)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentPink.copy(alpha = WenwenTokens.Alpha.demoBadgeBackground))
                                .padding(horizontal = WenwenTokens.Spacing.compactGap, vertical = WenwenTokens.Spacing.miniGap),
                        ) {
                            Text(
                                "演示数据",
                                style = WenwenTokens.Typography.label,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        // 分段吸顶：固定在网格外，滚动卡片时不随内容走（Issue #523）。
        Row(
            Modifier.fillMaxWidth().clip(WenwenTokens.Radius.capsule)
                .background(colors.surface).padding(WenwenTokens.Spacing.tinyGap),
        ) {
            SegmentTab(
                label = "收藏的",
                count = favoriteCount,
                selected = segment == SavedOutfitSegment.Favorites,
                modifier = Modifier.weight(1f),
            ) { onSegmentChange(SavedOutfitSegment.Favorites) }
            SegmentTab(
                label = "喜欢的",
                count = likeCount,
                selected = segment == SavedOutfitSegment.Likes,
                modifier = Modifier.weight(1f),
            ) { onSegmentChange(SavedOutfitSegment.Likes) }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        SegmentHeader(
            segment = segment,
            favoritesState = favoritesState,
            likesState = likesState,
            onNavigate = onNavigate,
            onRetryFavorites = onRetryFavorites,
            onRetryLikes = onRetryLikes,
            removeNotice = when (segment) {
                SavedOutfitSegment.Favorites -> favoriteRemoveNotice
                SavedOutfitSegment.Likes -> likeRemoveNotice
            },
            undoNotice = when (segment) {
                SavedOutfitSegment.Favorites -> favoriteUndoNotice
                SavedOutfitSegment.Likes -> likeUndoNotice
            },
            onUndo = when (segment) {
                SavedOutfitSegment.Favorites -> onUndoRemoveFavorite
                SavedOutfitSegment.Likes -> onUndoRemoveLike
            },
        )
        // 双列错落瀑布流（Issue #523）：封面宽高比按搭配 id 确定性
        // 定高，不随照片加载跳高，截图基准可复现。
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = when (segment) {
                SavedOutfitSegment.Favorites -> favoritesGridState
                SavedOutfitSegment.Likes -> likesGridState
            },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            verticalItemSpacing = WenwenTokens.Spacing.cardGap,
        ) {
            items(
                items = cards,
                key = { "outfit:${segment.name}:${it.id}" },
                contentType = { "my-outfits:card" },
            ) { card ->
                SavedOutfitCard(
                    card = card,
                    segment = segment,
                    isDemo = isDemo,
                    photoFileFor = photoFileFor,
                    removing = card.id in when (segment) {
                        SavedOutfitSegment.Favorites -> removingFavoriteIds
                        SavedOutfitSegment.Likes -> removingLikeIds
                    },
                    onOpenDetail = {
                        overlayShowsItems = true
                        overlayId = card.id
                    },
                    onLongPressPreview = {
                        overlayShowsItems = false
                        overlayId = card.id
                    },
                    onRemove = { remove(card) },
                )
            }
        }
    }
    if (overlayCard != null) {
        SavedOutfitOverlay(
            card = overlayCard,
            segment = segment,
            showItems = overlayShowsItems,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            removing = overlayCard.id in when (segment) {
                SavedOutfitSegment.Favorites -> removingFavoriteIds
                SavedOutfitSegment.Likes -> removingLikeIds
            },
            onDismiss = { overlayId = null },
            onTryOn = { tryOn(overlayCard) },
            onRemove = {
                overlayId = null
                remove(overlayCard)
            },
        )
    }
}

/** 封面宽高比三档错落，按 id 哈希确定，同一套永远同高。 */
internal fun savedOutfitCoverAspect(id: String): Float =
    when (abs(id.hashCode()) % 3) {
        0 -> WenwenTokens.MyOutfits.coverAspectTall
        1 -> WenwenTokens.MyOutfits.coverAspectMedium
        else -> WenwenTokens.MyOutfits.coverAspectShort
    }

@Composable
private fun SegmentTab(
    label: String,
    count: Int?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Box(
        modifier.height(WenwenTokens.Spacing.minTouchTarget).clip(WenwenTokens.Radius.capsule)
            .background(if (selected) colors.primaryButton else colors.surface)
            .clickable { onClick() }
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = if (count != null) "$label，共 $count 套" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.body,
            color = if (selected) colors.onPrimaryButton else colors.textSecondary,
        )
    }
}

@Composable
private fun SegmentHeader(
    segment: SavedOutfitSegment,
    favoritesState: FavoritesUiState,
    likesState: LikesUiState,
    onNavigate: (WenwenRoute) -> Unit,
    onRetryFavorites: () -> Unit,
    onRetryLikes: () -> Unit,
    removeNotice: String?,
    undoNotice: String?,
    onUndo: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    removeNotice?.let { notice ->
        Text(
            notice,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = WenwenTokens.Spacing.cardGap),
        )
    }
    undoNotice?.let { notice ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = WenwenTokens.Spacing.cardGap)
                .clip(WenwenTokens.Radius.smallSurface).background(colors.surface)
                .padding(horizontal = WenwenTokens.Spacing.contentGap, vertical = WenwenTokens.Spacing.inlineGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                notice,
                style = WenwenTokens.Typography.caption,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable { onUndo() }
                    .semantics {
                        role = Role.Button
                        contentDescription = when (segment) {
                            SavedOutfitSegment.Favorites -> "撤销移除收藏"
                            SavedOutfitSegment.Likes -> "撤销移除喜欢"
                        }
                    }
                    .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.cardGap),
            ) {
                Text("撤销", style = WenwenTokens.Typography.label, color = colors.accentCamel)
            }
        }
    }
    when (segment) {
        SavedOutfitSegment.Favorites -> when (favoritesState) {
            FavoritesUiState.Loading -> LoadingRow("正在读取收藏")
            FavoritesUiState.Empty -> EmptyBlock(
                text = "还没有收藏搭配。在搭配页保存的整套会出现在这里，存好以后穿。",
                actionLabel = "去搭配看看",
                onAction = { onNavigate(WenwenRoute.Match) },
            )
            is FavoritesUiState.Error -> EmptyBlock(
                text = favoritesState.message,
                actionLabel = if (favoritesState.canRetry) "重新读取" else null,
                onAction = onRetryFavorites,
            )
            is FavoritesUiState.Content -> WarningRow(
                warning = favoritesState.warning,
                canRetry = favoritesState.canRetryWarning,
                retryDescription = "重新读取收藏",
                onRetry = onRetryFavorites,
            )
        }
        SavedOutfitSegment.Likes -> when (likesState) {
            LikesUiState.Loading -> LoadingRow("正在读取喜欢的搭配")
            LikesUiState.Empty -> EmptyBlock(
                text = "还没有喜欢的搭配。在今日或洗牌里右滑喜欢一套，这里就会留下来。",
                actionLabel = "去今日看看",
                onAction = { onNavigate(WenwenRoute.Today) },
            )
            is LikesUiState.Error -> EmptyBlock(
                text = likesState.message,
                actionLabel = "重新读取",
                onAction = onRetryLikes,
            )
            is LikesUiState.Content -> WarningRow(
                warning = likesState.warning,
                canRetry = likesState.canRetryWarning,
                retryDescription = "重新读取喜欢的搭配",
                onRetry = onRetryLikes,
            )
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = WenwenTokens.MyOutfits.stateVerticalPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(color = colors.textSecondary, modifier = Modifier.size(WenwenTokens.Size.iconMedium))
        Spacer(Modifier.size(WenwenTokens.Spacing.compactGap))
        Text(text, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
    }
}

@Composable
private fun EmptyBlock(text: String, actionLabel: String?, onAction: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(Modifier.padding(vertical = WenwenTokens.MyOutfits.stateVerticalPadding)) {
        Text(text, style = WenwenTokens.Typography.body, color = colors.textSecondary)
        if (actionLabel != null) {
            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
            WenwenPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
private fun WarningRow(
    warning: String?,
    canRetry: Boolean,
    retryDescription: String,
    onRetry: () -> Unit,
) {
    if (warning == null) return
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = WenwenTokens.Spacing.cardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            warning,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (canRetry) {
            Box(
                Modifier.heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .clickable { onRetry() }
                    .semantics {
                        role = Role.Button
                        contentDescription = retryDescription
                    }
                    .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.cardGap),
            ) {
                Text("重新读取", style = WenwenTokens.Typography.label, color = colors.accentCamel)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedOutfitCard(
    card: SavedOutfitCardData,
    segment: SavedOutfitSegment,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    removing: Boolean,
    onOpenDetail: () -> Unit,
    onLongPressPreview: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val haptic = LocalHapticFeedback.current
    val removeLabel = when (segment) {
        SavedOutfitSegment.Favorites -> "移除收藏"
        SavedOutfitSegment.Likes -> "移除喜欢"
    }
    Column(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface)
            .combinedClickable(
                onClick = onOpenDetail,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressPreview()
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = if (card.hasMissingItem) {
                    "${card.name}，有单品已删除，可$removeLabel"
                } else {
                    card.name
                }
                customActions = listOf(
                    CustomAccessibilityAction("长按预览") {
                        onLongPressPreview(); true
                    },
                )
            },
    ) {
        SavedPhoto(
            variant = PhotoVariant.List600,
            photoHash = card.coverPhotoHash,
            imageRes = card.coverImageRes,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth()
                .aspectRatio(savedOutfitCoverAspect(card.id))
                .clip(WenwenTokens.Radius.cardSmall),
        )
        Column(
            Modifier.padding(
                start = WenwenTokens.Spacing.looseGap,
                end = WenwenTokens.Spacing.tinyGap,
                top = WenwenTokens.Spacing.compactGap,
                bottom = WenwenTokens.Spacing.tinyGap,
            ),
        ) {
            Text(
                card.name,
                style = WenwenTokens.Typography.itemName.scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.hasMissingItem) {
                Text(
                    "这套里有单品已删除",
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = WenwenTokens.Spacing.miniGap),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.dateLabel.orEmpty(),
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                // 爱心移除降权重（Issue #523）：小粉心加 44dp 热区，
                // 移除后撤销条兜底，不再整行粉色按钮。
                Box(
                    Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable(enabled = !removing) { onRemove() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "$removeLabel，${card.name}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_like_filled),
                        contentDescription = null,
                        tint = colors.accentPink,
                        modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                    )
                }
            }
        }
    }
}

/**
 * 详情/长按预览浮层（Issue #523）：同一定稿大图卡，详情多一条
 * 单品横条；试穿主按钮、移除次按钮，移除后关闭浮层走撤销条。
 */
@Composable
private fun SavedOutfitOverlay(
    card: SavedOutfitCardData,
    segment: SavedOutfitSegment,
    showItems: Boolean,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    removing: Boolean,
    onDismiss: () -> Unit,
    onTryOn: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val removeLabel = when (segment) {
        SavedOutfitSegment.Favorites -> "移除收藏"
        SavedOutfitSegment.Likes -> "移除喜欢"
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
                .background(colors.pageBackground)
                .padding(WenwenTokens.Spacing.contentGap)
                .semantics {
                    contentDescription = if (showItems) {
                        "${card.name}详情"
                    } else {
                        "${card.name}预览"
                    }
                },
        ) {
            SavedPhoto(
                variant = PhotoVariant.List600,
                photoHash = card.coverPhotoHash,
                imageRes = card.coverImageRes,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                contentDescription = card.name,
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(
                        if (showItems) {
                            WenwenTokens.MyOutfits.detailCoverAspect
                        } else {
                            WenwenTokens.MyOutfits.previewCoverAspect
                        },
                    )
                    .clip(WenwenTokens.Radius.cardMedium),
            )
            Text(
                card.name,
                style = WenwenTokens.Typography.titleSmall.scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = WenwenTokens.Spacing.cardGap),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.dateLabel.orEmpty(),
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painterResource(R.drawable.ic_like_filled),
                    contentDescription = when (segment) {
                        SavedOutfitSegment.Favorites -> "已收藏"
                        SavedOutfitSegment.Likes -> "已喜欢"
                    },
                    tint = colors.accentPink,
                    modifier = Modifier.size(WenwenTokens.Size.iconMedium),
                )
            }
            if (card.hasMissingItem) {
                Text(
                    "这套里有单品已删除",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = WenwenTokens.Spacing.compactGap),
                )
            }
            if (showItems && card.items.isNotEmpty()) {
                Row(
                    Modifier.padding(top = WenwenTokens.Spacing.cardGap)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    card.items.forEach { item ->
                        key(item.id) {
                            Column(
                                Modifier.width(WenwenTokens.MyOutfits.detailItemWidth),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                SavedPhoto(
                                    variant = PhotoVariant.Thumbnail200,
                                    photoHash = item.photoHash,
                                    imageRes = item.imageRes,
                                    isDemo = isDemo,
                                    photoFileFor = photoFileFor,
                                    contentDescription = item.name,
                                    modifier = Modifier.size(
                                        width = WenwenTokens.MyOutfits.itemThumbWidth,
                                        height = WenwenTokens.MyOutfits.itemThumbHeight,
                                    ).clip(WenwenTokens.MyOutfits.itemThumbRadius),
                                )
                                Text(
                                    item.name,
                                    style = WenwenTokens.Typography.label,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = WenwenTokens.Spacing.tinyGap),
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = WenwenTokens.Spacing.contentGap),
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            ) {
                Box(
                    Modifier.weight(1f).height(WenwenTokens.Size.secondaryButtonHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink)
                        .clickable { onTryOn() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "试穿，${card.name}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "试穿",
                        style = WenwenTokens.Typography.body,
                        color = colors.textPrimary,
                    )
                }
                Box(
                    Modifier.weight(1f).height(WenwenTokens.Size.secondaryButtonHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                        .background(colors.surface)
                        .clickable(enabled = !removing) { onRemove() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "$removeLabel，${card.name}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        removeLabel,
                        style = WenwenTokens.Typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedPhoto(
    variant: PhotoVariant,
    photoHash: String?,
    imageRes: Int?,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val photoBitmap = rememberItemPhoto(photoHash, photoFileFor, variant)
    Box(modifier.background(colors.productCardBackground)) {
        when {
            photoBitmap != null -> Image(
                bitmap = photoBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            isDemo && imageRes != null -> Image(
                painterResource(imageRes),
                contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_dress),
                    contentDescription = contentDescription?.let { "$it，照片暂不可用" },
                    tint = colors.accentCamel,
                    modifier = Modifier.size(WenwenTokens.MyOutfits.placeholderIconSize),
                )
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MyOutfitsFavoritesPreview() {
    WenwenWardrobeTheme(false) {
        MyOutfitsScreen(
            segment = SavedOutfitSegment.Favorites,
            onSegmentChange = {},
            onBack = {},
            onNavigate = {},
            favoritesState = FavoritesUiState.Content(demoFavoriteEntries),
            likesState = LikesUiState.Content(demoLikeEntries),
            onRemoveFavorite = {},
            onRemoveLike = {},
            onOpenFavorite = {},
            onOpenLike = {},
            onRetryFavorites = {},
            onRetryLikes = {},
            onUndoRemoveFavorite = {},
            onUndoRemoveLike = {},
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun MyOutfitsLikesDarkPreview() {
    WenwenWardrobeTheme(true) {
        MyOutfitsScreen(
            segment = SavedOutfitSegment.Likes,
            onSegmentChange = {},
            onBack = {},
            onNavigate = {},
            favoritesState = FavoritesUiState.Content(demoFavoriteEntries),
            likesState = LikesUiState.Content(demoLikeEntries),
            onRemoveFavorite = {},
            onRemoveLike = {},
            onOpenFavorite = {},
            onOpenLike = {},
            onRetryFavorites = {},
            onRetryLikes = {},
            onUndoRemoveFavorite = {},
            onUndoRemoveLike = {},
            isDemo = true,
        )
    }
}
