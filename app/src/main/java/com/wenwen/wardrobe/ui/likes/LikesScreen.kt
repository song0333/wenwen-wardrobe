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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.wenwen.wardrobe.ui.components.WenwenEmptyState
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File

/**
 * 15 喜欢。读 Room 里 isLiked 的真实搭配（Issue #168），今日右滑和
 * 洗牌右滑喜欢的整套都在这里，重启仍在；与收藏双列表不合并。
 * 引用已删单品的套卡上直接提示并允许移除喜欢，不进失效搭配页
 * （Issue #132）。移除走宿主落库，不做乐观删除：失败卡还在并明示。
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
    isDemo: Boolean = false,
    /** 移除失败提示，宿主落库失败时传入，卡片保留可再试。 */
    removeMessage: String? = null,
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
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = navigationBarBottom + WenwenTokens.Spacing.sectionGap),
    ) {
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
                state.entries.forEach { entry ->
                    LikeCard(
                        entry = entry,
                        isDemo = isDemo,
                        onRemoveLike = onRemoveLike,
                        photoFileFor = photoFileFor,
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun LikeCard(
    entry: LikeEntry,
    isDemo: Boolean,
    onRemoveLike: (String) -> Unit,
    photoFileFor: (String) -> File?,
) {
    val colors = LocalWenwenColors.current
    val photoBitmap = rememberItemPhoto(entry.photoHash, photoFileFor)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .border(1.dp, colors.iconBackground, RoundedCornerShape(20.dp))
            .background(colors.pageBackground)
            .semantics {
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
                        .clickable { onRemoveLike(entry.outfitId) }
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
        LikesScreen({}, {}, LikesUiState.Content(demoLikeEntries), {}, {}, isDemo = true)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun LikesDarkPreview() {
    WenwenWardrobeTheme(true) {
        LikesScreen({}, {}, LikesUiState.Content(demoLikeEntries), {}, {}, isDemo = true)
    }
}
