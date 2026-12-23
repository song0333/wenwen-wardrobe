package com.wenwen.wardrobe.ui.myoutfits

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.favorites.demoFavoriteEntries
import com.wenwen.wardrobe.ui.lazy.WenwenLazyColumn
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.likes.demoLikeEntries
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File

/** 统一卡数据：收藏与喜欢映射到同一形态，数据双列表不合并（Issue #294）。 */
private data class SavedOutfitCardData(
    val id: String,
    val name: String,
    val dateLabel: String?,
    val detailLine: String?,
    val coverPhotoHash: String?,
    @DrawableRes val coverImageRes: Int?,
    val items: List<FavoriteItemThumb>,
    val hasMissingItem: Boolean,
)

/**
 * 我的搭配（Issue #294）：收藏与喜欢合并为单页双分段，统一标题
 * 「搭配收藏」、分段顺序固定 [收藏搭配 | 喜欢的搭配]、同一返回、
 * 同一卡片形态。收藏用书签、喜欢用爱心区分；移除按钮分开带撤销；
 * 删一个列表不影响另一个。场景假筛选已删除（无真字段）。
 * 切分段只换页内状态不进返回栈，返回回来源页。
 */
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
                    detailLine = entry.detailLine,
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
                    detailLine = entry.itemNames.takeIf { it.isNotBlank() },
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
    val favoritesListState = rememberLazyListState()
    val likesListState = rememberLazyListState()
    WenwenLazyColumn(
        state = when (segment) {
            SavedOutfitSegment.Favorites -> favoritesListState
            SavedOutfitSegment.Likes -> likesListState
        },
        items = cards,
        key = { "outfit:${segment.name}:${it.id}" },
        contentType = { WenwenLazyContentType.OUTFIT_CARD },
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            ),
        contentPadding = PaddingValues(
            start = WenwenTokens.Spacing.pageMargin,
            end = WenwenTokens.Spacing.pageMargin,
            top = WenwenTokens.Spacing.compactGap,
            bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
        ),
        header = {
            item(key = "header:my-outfits", contentType = WenwenLazyContentType.HEADER) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_left), "返回",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(WenwenTokens.Spacing.minTouchTarget).clickable { onBack() }.padding(WenwenTokens.Spacing.looseGap),
                        )
                        Column {
                            Text(
                                "搭配收藏",
                                style = WenwenTokens.Typography.titleLarge,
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
                    Row(
                        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.capsule)
                            .background(colors.surface).padding(WenwenTokens.Spacing.tinyGap),
                    ) {
                        SegmentTab(
                            label = "收藏搭配",
                            count = favoriteCount,
                            selected = segment == SavedOutfitSegment.Favorites,
                            modifier = Modifier.weight(1f),
                        ) { onSegmentChange(SavedOutfitSegment.Favorites) }
                        SegmentTab(
                            label = "喜欢的搭配",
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
                }
            }
        },
    ) { card ->
        Column {
            SavedOutfitCard(
                card = card,
                segment = segment,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                removing = card.id in when (segment) {
                    SavedOutfitSegment.Favorites -> removingFavoriteIds
                    SavedOutfitSegment.Likes -> removingLikeIds
                },
                onOpen = {
                    when (segment) {
                        SavedOutfitSegment.Favorites -> onOpenFavorite(card.id)
                        SavedOutfitSegment.Likes -> onOpenLike(card.id)
                    }
                },
                onRemove = {
                    when (segment) {
                        SavedOutfitSegment.Favorites -> onRemoveFavorite(card.id)
                        SavedOutfitSegment.Likes -> onRemoveLike(card.id)
                    }
                },
            )
            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
        }
    }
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

@Composable
private fun SavedOutfitCard(
    card: SavedOutfitCardData,
    segment: SavedOutfitSegment,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    removing: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val removeLabel = when (segment) {
        SavedOutfitSegment.Favorites -> "移除收藏"
        SavedOutfitSegment.Likes -> "移除喜欢"
    }
    Row(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardMedium)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardMedium)
            .background(colors.pageBackground)
            .clickable { onOpen() }
            .semantics {
                role = Role.Button
                contentDescription = if (card.hasMissingItem) {
                    "${card.name}，有单品已删除，可$removeLabel"
                } else {
                    card.name
                }
            }
            .padding(WenwenTokens.Spacing.looseGap),
    ) {
        SavedPhoto(
            variant = PhotoVariant.List600,
            photoHash = card.coverPhotoHash,
            imageRes = card.coverImageRes,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            contentDescription = card.name,
            modifier = Modifier.size(width = WenwenTokens.MyOutfits.coverWidth, height = WenwenTokens.MyOutfits.coverHeight)
                .clip(WenwenTokens.Radius.smallSurface),
        )
        Column(Modifier.padding(start = WenwenTokens.Spacing.cardGap, top = WenwenTokens.Spacing.tinyGap).weight(1f)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when (segment) {
                        SavedOutfitSegment.Favorites -> "已收藏"
                        SavedOutfitSegment.Likes -> "已喜欢"
                    },
                    style = WenwenTokens.Typography.caption,
                    color = colors.accentCamel,
                )
                Icon(
                    painterResource(
                        when (segment) {
                            SavedOutfitSegment.Favorites -> R.drawable.ic_bookmark_filled
                            SavedOutfitSegment.Likes -> R.drawable.ic_like_filled
                        },
                    ),
                    contentDescription = when (segment) {
                        SavedOutfitSegment.Favorites -> "已收藏"
                        SavedOutfitSegment.Likes -> "已喜欢"
                    },
                    tint = colors.accentPink,
                    modifier = Modifier.padding(start = WenwenTokens.Spacing.tinyGap).size(WenwenTokens.Size.iconLarge),
                )
            }
            Text(
                card.name,
                style = WenwenTokens.Typography.outfitCardTitle.scaledContent(LocalContentFontScale.current),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = WenwenTokens.Spacing.inlineGap),
            )
            card.dateLabel?.let { date ->
                Text(
                    date,
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = WenwenTokens.Spacing.badgeGap),
                )
            }
            card.detailLine?.let { detail ->
                Text(
                    detail,
                    style = WenwenTokens.Typography.caption.scaledContent(LocalContentFontScale.current),
                    color = colors.accentCamel,
                    modifier = Modifier.padding(top = WenwenTokens.Spacing.badgeGap),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
            if (card.items.isNotEmpty()) {
                Row(
                    Modifier.padding(top = WenwenTokens.Spacing.cardGap),
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.inlineGap),
                ) {
                    card.items.forEach { item ->
                        key(item.id) {
                            SavedPhoto(
                                variant = PhotoVariant.Thumbnail200,
                                photoHash = item.photoHash,
                                imageRes = item.imageRes,
                                isDemo = isDemo,
                                photoFileFor = photoFileFor,
                                contentDescription = null,
                                modifier = Modifier.size(width = WenwenTokens.MyOutfits.itemThumbWidth, height = WenwenTokens.MyOutfits.itemThumbHeight)
                                    .clip(WenwenTokens.MyOutfits.itemThumbRadius),
                            )
                        }
                    }
                }
            }
            // 移除是明确 44dp 文字按钮，图标只作状态不承担点击。
            Box(
                Modifier.padding(top = WenwenTokens.Spacing.cardGap)
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentPink.copy(alpha = WenwenTokens.Alpha.removeButtonBackground))
                    .clickable(enabled = !removing) { onRemove() }
                    .semantics {
                        role = Role.Button
                        contentDescription = "$removeLabel，${card.name}"
                    }
                    .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.cardGap),
            ) {
                Text(removeLabel, style = WenwenTokens.Typography.label, color = colors.textPrimary)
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
