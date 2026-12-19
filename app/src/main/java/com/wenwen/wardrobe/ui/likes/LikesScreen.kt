package com.wenwen.wardrobe.ui.likes

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenEmptyState
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.lazy.WenwenLazyColumn
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File

/**
 * 15 喜欢。读 Room 里 isLiked 的真实搭配（Issue #168），今日右滑和
 * 洗牌右滑喜欢的整套都在这里，重启仍在；与收藏双列表不合并。
 * 引用已删单品的套卡上直接提示并允许移除喜欢，不进失效搭配页
 * （Issue #132）。移除走宿主落库，不做乐观删除：失败卡还在并明示，
 * 成功后五秒内可撤销（与收藏页同口径）。点卡进试穿看所选套，
 * 部分单品已删时只带未删单品，全部已删宿主明示不导航。
 * 演示条目只在显式演示会话、Preview 和截图传入并带演示徽标，
 * 生产路由传真实状态。回调必填，不用默认空实现掩盖未接线。
 */
@Composable
fun LikesScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    state: LikesUiState,
    onRemoveLike: (String) -> Unit,
    onRetry: () -> Unit,
    /** 点卡打开所选喜欢搭配的试穿，宿主按 id 解析真实搭配传入试穿页。 */
    onOpenLike: (String) -> Unit,
    /** 撤销移除喜欢，宿主把喜欢标记写回库。 */
    onUndoRemoveLike: () -> Unit,
    isDemo: Boolean = false,
    /** 移除失败提示，宿主落库失败时传入，卡片保留可再试。 */
    removeMessage: String? = null,
    /** 移除成功后的撤销提示文案，宿主计时五秒收起。 */
    undoNotice: String? = null,
    /** 移除请求进行中的搭配 id，禁用重复点击，落库结果回来才恢复。 */
    removingIds: Set<String> = emptySet(),
    photoFileFor: (String) -> File? = { null },
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    var tab by rememberSaveable { mutableStateOf("喜欢") }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val subtitle = when (state) {
        LikesUiState.Loading -> "正在读取喜欢的搭配"
        LikesUiState.Empty -> "共 0 套 · 右滑喜欢的"
        is LikesUiState.Error -> "喜欢的搭配没能读出来"
        is LikesUiState.Content -> "共 ${state.entries.size} 套 · 右滑喜欢的"
    }
    // Issue #192b：喜欢是无界集合，改懒列首屏只组合可见卡；header 固定 key 与业务 id 不冲突，
    // 每卡后保留原 14dp Spacer 与改前几何一致，底部留白统一底栏令牌加导航栏。
    WenwenLazyColumn(
        items = (state as? LikesUiState.Content)?.entries.orEmpty(),
        key = { "outfit:${it.outfitId}" },
        contentType = { WenwenLazyContentType.OUTFIT_CARD },
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(
            start = WenwenTokens.Spacing.pageMargin,
            end = WenwenTokens.Spacing.pageMargin,
            top = 8.dp,
            bottom = navigationBarBottom + WenwenTokens.BottomBar.contentBottomPadding,
        ),
        header = {
            item(key = "header:likes", contentType = WenwenLazyContentType.HEADER) {
                Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.size(44.dp).clickable { onBack() }.padding(10.dp))
            Column {
                Text("喜欢", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 28.sp), color = colors.textPrimary)
                Text(subtitle, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.clip(WenwenTokens.Radius.capsule).background(colors.surface).padding(4.dp)) {
            listOf("喜欢", "收藏").forEach { label ->
                Box(
                    Modifier.size(width = 76.dp, height = 40.dp).clip(WenwenTokens.Radius.capsule)
                        .background(if (tab == label) colors.primaryButton else colors.surface)
                        .clickable {
                            tab = label
                            if (label == "收藏") onNavigate(WenwenRoute.Favorites)
                        }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = WenwenTokens.Typography.body,
                        color = if (tab == label) colors.onPrimaryButton else colors.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        removeMessage?.let { message ->
            Text(
                message,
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
                        .clickable { onUndoRemoveLike() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "撤销移除喜欢"
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Text("撤销", style = WenwenTokens.Typography.label, color = colors.accentCamel)
                }
            }
        }
        when (state) {
            LikesUiState.Loading -> Row(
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
                    "正在读取喜欢的搭配",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            LikesUiState.Empty -> WenwenEmptyState(
                title = "还没有喜欢的搭配",
                message = "在今日或洗牌里右滑喜欢一套，这里就会留下来。",
                actionLabel = "去今日看看",
                onAction = { onNavigate(WenwenRoute.Today) },
            )
            is LikesUiState.Error -> WenwenEmptyState(
                title = "没能读出喜欢的搭配",
                message = state.message,
                actionLabel = "重新读取",
                onAction = onRetry,
            )
            is LikesUiState.Content -> {
                state.warning?.let { warning ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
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
                        if (state.canRetryWarning) {
                            Box(
                                modifier = Modifier
                                    .height(WenwenTokens.Spacing.minTouchTarget)
                                    .clickable { onRetry() }
                                    .padding(horizontal = 8.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "重新读取喜欢的搭配"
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
                    Spacer(Modifier.height(14.dp))
                }
                }
            }
                }
            }
        },
    ) { entry ->
        Column {
            LikeCard(
                entry = entry,
                isDemo = isDemo,
                onRemoveLike = onRemoveLike,
                onOpen = { onOpenLike(entry.outfitId) },
                removing = entry.outfitId in removingIds,
                photoFileFor = photoFileFor,
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun LikeCard(
    entry: LikeEntry,
    isDemo: Boolean,
    onRemoveLike: (String) -> Unit,
    onOpen: () -> Unit,
    removing: Boolean,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    val photoBitmap = rememberItemPhoto(entry.photoHash, photoFileFor, PhotoVariant.List600)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .border(1.dp, colors.iconBackground, RoundedCornerShape(20.dp))
            .background(colors.pageBackground)
            .clickable { onOpen() }
            .semantics {
                role = Role.Button
                contentDescription = if (entry.hasMissingItem) {
                    "${entry.name}，有单品已删除，可移除喜欢"
                } else {
                    entry.name
                }
            }
            .padding(10.dp),
    ) {
        Box(
            Modifier.size(width = 150.dp, height = 170.dp)
                .clip(RoundedCornerShape(16.dp)).background(colors.productCardBackground),
            contentAlignment = Alignment.Center,
        ) {
            when {
                photoBitmap != null -> Image(
                    bitmap = photoBitmap,
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                entry.imageRes != null -> Image(
                    painterResource(entry.imageRes),
                    entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Icon(
                    painterResource(R.drawable.ic_dress),
                    contentDescription = null,
                    tint = colors.accentCamel,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
        Column(Modifier.padding(start = 14.dp, top = 6.dp).weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                Text("已喜欢 ", style = WenwenTokens.Typography.caption, color = colors.accentCamel)
                Icon(painterResource(R.drawable.ic_like_filled), "已喜欢", tint = colors.accentPink,
                    modifier = Modifier.size(20.dp))
            }
            Text(entry.name, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = colors.textPrimary, modifier = Modifier.padding(top = 10.dp))
            if (entry.itemNames.isNotBlank()) {
                Text(entry.itemNames, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 6.dp))
            }
            if (entry.dateLabel.isNotBlank()) {
                Text(entry.dateLabel, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 18.dp))
            }
            if (entry.hasMissingItem) {
                Text(
                    "这套里有单品已删除",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Row(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isDemo) {
                    Box(Modifier.clip(WenwenTokens.Radius.capsule)
                        .background(colors.surface).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text("演示数据", style = WenwenTokens.Typography.label, color = colors.textSecondary)
                    }
                }
                Box(
                    Modifier.clip(WenwenTokens.Radius.capsule)
                        .background(colors.accentPink.copy(alpha = 0.35f))
                        .clickable(enabled = !removing) { onRemoveLike(entry.outfitId) }
                        .semantics {
                            role = Role.Button
                            contentDescription = "移除喜欢，${entry.name}"
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("移除喜欢", style = WenwenTokens.Typography.label, color = colors.textPrimary)
                }
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun LikesLightPreview() {
    WenwenWardrobeTheme(false) {
        LikesScreen({}, {}, LikesUiState.Content(demoLikeEntries), {}, {}, {}, {}, isDemo = true)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun LikesDarkPreview() {
    WenwenWardrobeTheme(true) {
        LikesScreen({}, {}, LikesUiState.Content(demoLikeEntries), {}, {}, {}, {}, isDemo = true)
    }
}
