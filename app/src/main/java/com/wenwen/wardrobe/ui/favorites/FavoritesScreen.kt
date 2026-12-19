package com.wenwen.wardrobe.ui.favorites

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.lazy.WenwenLazyColumn
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File

/**
 * 10 收藏（Issue #167）。生产读 Room 收藏搭配与真实单品照片，
 * 与喜欢双列表不合并；引用已删单品的套卡上提示并可移除，不进失效页。
 * 演示条目只在显式 isDemo 时注入并带演示徽标，生产默认空态不冒充。
 * 点卡进试穿，长按或点爱心移除收藏，宿主落库成功后卡片才消失。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
    state: FavoritesUiState = FavoritesUiState.Empty,
    isDemo: Boolean = false,
    onRetry: () -> Unit = {},
    /** 移除失败提示，宿主落库失败时传入，卡片保留可再试。 */
    removeNotice: String? = null,
    /** 移除成功后的撤销提示文案，宿主计时五秒收起。 */
    undoNotice: String? = null,
    onUndoRemoveFavorite: () -> Unit = {},
    photoFileFor: (String) -> File? = { null },
    /** 移除请求进行中的搭配 id，禁用重复点击，落库结果回来才恢复。 */
    removingIds: Set<String> = emptySet(),
    /** 点卡打开所选收藏搭配的试穿，宿主按 id 解析真实搭配传入试穿页。 */
    onOpenFavorite: (String) -> Unit = { onNavigate(WenwenRoute.TryOn) },
) {
    val colors = LocalWenwenColors.current
    var scene by rememberSaveable { mutableStateOf("全部") }
    val entries = (state as? FavoritesUiState.Content)?.entries.orEmpty()
    val shown = entries.filter { scene == "全部" || it.scene == scene }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Issue #192b：收藏是无界集合，改懒列首屏只组合可见卡；header 固定 key 与业务 id 不冲突，
    // 每卡后保留原 14dp Spacer 与改前几何一致，底部留白统一底栏令牌加导航栏。
    WenwenLazyColumn(
        items = if (state is FavoritesUiState.Content) shown else emptyList(),
        key = { "outfit:${it.id}" },
        contentType = { WenwenLazyContentType.OUTFIT_CARD },
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(
            start = WenwenTokens.Spacing.pageMargin,
            end = WenwenTokens.Spacing.pageMargin,
            top = 10.dp,
            bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
        ),
        header = {
            item(key = "header:favorites", contentType = WenwenLazyContentType.HEADER) {
                Column {
        Text("收藏", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 32.sp), color = colors.textPrimary)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("共 ${entries.size} 套", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            if (isDemo) {
                Box(Modifier.padding(start = 8.dp).clip(WenwenTokens.Radius.capsule)
                    .background(colors.accentPink.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text("演示数据", style = WenwenTokens.Typography.label, color = colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.clip(WenwenTokens.Radius.capsule).background(colors.surface).padding(4.dp)) {
            listOf("收藏", "喜欢").forEach { label ->
                Box(
                    Modifier.size(width = 76.dp, height = 40.dp).clip(WenwenTokens.Radius.capsule)
                        .background(if (label == "收藏") colors.primaryButton else colors.surface)
                        .clickable { if (label == "喜欢") onNavigate(WenwenRoute.Likes) }
                        .semantics {
                            role = Role.Button
                            contentDescription = label
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = WenwenTokens.Typography.body,
                        color = if (label == "收藏") colors.onPrimaryButton else colors.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("全部", "日常", "通勤", "约会").forEach { label ->
                WenwenChip(label, selected = scene == label, onClick = { scene = label })
            }
        }
        Spacer(Modifier.height(16.dp))
        removeNotice?.let { notice ->
            Text(
                notice,
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        undoNotice?.let { notice ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(14.dp)).background(colors.surface)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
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
                        .clickable { onUndoRemoveFavorite() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "撤销移除收藏"
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Text("撤销", style = WenwenTokens.Typography.label, color = colors.accentCamel)
                }
            }
        }
        when (state) {
            FavoritesUiState.Loading -> Row(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "正在读取收藏",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            FavoritesUiState.Empty -> Column(Modifier.padding(vertical = 32.dp)) {
                Text(
                    "还没有收藏，去洗牌看看，喜欢的整套存下来就会出现在这里。",
                    style = WenwenTokens.Typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                WenwenPrimaryButton(
                    text = "去洗牌看看",
                    onClick = { onNavigate(WenwenRoute.Shuffle) },
                )
            }
            is FavoritesUiState.Error -> Column(Modifier.padding(vertical = 32.dp)) {
                Text(
                    state.message,
                    style = WenwenTokens.Typography.body,
                    color = colors.textSecondary,
                )
                if (state.canRetry) {
                    Spacer(Modifier.height(16.dp))
                    WenwenPrimaryButton(text = "重新读取", onClick = onRetry)
                }
            }
            is FavoritesUiState.Content -> {
                state.warning?.let { warning ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            warning,
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.canRetryWarning) {
                            Box(
                                Modifier.heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                                    .clip(WenwenTokens.Radius.capsule)
                                    .clickable { onRetry() }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "重新读取收藏"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    "重新读取",
                                    style = WenwenTokens.Typography.label,
                                    color = colors.accentCamel,
                                )
                            }
                        }
                    }
                }
                if (shown.isEmpty()) {
                    Text("这个场景还没有收藏，去搭配看看。", style = WenwenTokens.Typography.body, color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 32.dp))
                }
                }
            }
                }
            }
        },
    ) { entry ->
        Column {
            FavoriteCard(
                entry = entry,
                isDemo = isDemo,
                photoFileFor = photoFileFor,
                onOpen = { onOpenFavorite(entry.id) },
                removing = entry.id in removingIds,
                onRemove = { onRemoveFavorite(entry.id) },
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteCard(
    entry: FavoriteOutfitEntry,
    isDemo: Boolean,
    photoFileFor: (String) -> File?,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    removing: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .border(1.dp, colors.iconBackground, RoundedCornerShape(20.dp))
            .background(colors.pageBackground)
            .combinedClickable(
                enabled = true,
                onClick = { if (!entry.hasMissingItem) onOpen() },
                onLongClick = { if (!removing) onRemove() },
            )
            .semantics {
                role = Role.Button
                contentDescription = if (entry.hasMissingItem) {
                    "${entry.name}，有单品已删除，可移除收藏"
                } else {
                    entry.name
                }
            }
            .padding(10.dp),
    ) {
        FavoritePhoto(
            variant = PhotoVariant.List600,
            photoHash = entry.coverPhotoHash,
            imageRes = entry.coverImageRes,
            isDemo = isDemo,
            photoFileFor = photoFileFor,
            contentDescription = entry.name,
            modifier = Modifier.size(width = 104.dp, height = 168.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Column(Modifier.padding(start = 14.dp, top = 4.dp).weight(1f)) {
            Row(Modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.End) {
                // 图标本体 20dp，热区扩到 44dp 且不撑高卡片。
                Box(
                    Modifier.size(44.dp).offset(y = (-12).dp)
                        .clickable(enabled = !removing) { onRemove() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "移除收藏，${entry.name}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_like_filled), null, tint = colors.accentPink,
                        modifier = Modifier.size(20.dp))
                }
            }
            Text(entry.name, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            entry.dateLabel?.let { date ->
                Text(date, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 5.dp))
            }
            entry.detailLine?.let { detail ->
                Text(detail, style = WenwenTokens.Typography.caption, color = colors.accentCamel,
                    modifier = Modifier.padding(top = 5.dp), maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            if (entry.hasMissingItem) {
                Text(
                    "这套里有单品已删除",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Box(
                    Modifier.padding(top = 8.dp)
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink.copy(alpha = 0.35f))
                        .clickable(enabled = !removing) { onRemove() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "移除这套收藏，${entry.name}"
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Text("移除收藏", style = WenwenTokens.Typography.label, color = colors.textPrimary)
                }
            }
            if (entry.items.isNotEmpty()) {
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    entry.items.forEach { item ->
                      key(item.id) {
                        FavoritePhoto(
                            variant = PhotoVariant.Thumbnail200,
                            photoHash = item.photoHash,
                            imageRes = item.imageRes,
                            isDemo = isDemo,
                            photoFileFor = photoFileFor,
                            contentDescription = null,
                            modifier = Modifier.size(width = 42.dp, height = 52.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                      }
                    }
                }
            }
        }
    }
}

/**
 * 收藏照片：真实照片按哈希解码，演示图只在显式演示态用；
 * 缺图走浅米占位加共享 dress 图标，不拿演示衣服顶替。
 */
@Composable
private fun FavoritePhoto(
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
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun FavLightPreview() {
    WenwenWardrobeTheme(false) {
        FavoritesScreen(
            {}, {}, {},
            state = FavoritesUiState.Content(demoFavoriteEntries),
            isDemo = true,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun FavDarkPreview() {
    WenwenWardrobeTheme(true) {
        FavoritesScreen(
            {}, {}, {},
            state = FavoritesUiState.Content(demoFavoriteEntries),
            isDemo = true,
        )
    }
}
