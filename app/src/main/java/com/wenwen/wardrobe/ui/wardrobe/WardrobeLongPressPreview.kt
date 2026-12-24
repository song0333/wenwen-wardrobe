package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import java.io.File
import kotlinx.coroutines.launch

/**
 * 衣橱长按预览（Issue #292/#522）：居中大卡浮层，松手保留，
 * 左右滑多图；围绕它搭配为主按钮（进搭配页预锁定本件并补空位），
 * 查看详情/编辑/删除收进更多，删除红色最后、二次确认，
 * 确认后走既有删除撤销条。点卡片本身进详情。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WardrobeLongPressPreview(
    entry: WardrobeEntry,
    photos: List<ItemPhoto>,
    photosLoaded: Boolean,
    photosFailed: Boolean = false,
    onRetryPhotos: () -> Unit = {},
    isDemo: Boolean,
    reduceMotion: Boolean,
    photoFileFor: (String) -> File?,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit,
    onEdit: (() -> Unit)?,
    onUseInOutfit: (() -> Unit)?,
    onDelete: () -> Unit,
    embeddedForScreenshot: Boolean = false,
) {
    val colors = LocalWenwenColors.current
    val scope = rememberCoroutineScope()
    var moreOpen by remember(entry.id) { mutableStateOf(false) }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }
    val displayPhotos = photos.ifEmpty {
        listOf(
            ItemPhoto(
                itemId = entry.id,
                photoHash = entry.photoHash.orEmpty(),
                isCover = true,
            ),
        )
    }
    val pagerState = rememberPagerState(
        initialPage = displayPhotos.indexOfFirst { it.isCover }.coerceAtLeast(0),
        pageCount = { displayPhotos.size },
    )
    // 照片组异步到达后回到封面页（封面可能不是排序第一张）。
    androidx.compose.runtime.LaunchedEffect(
        entry.id, photosLoaded, displayPhotos.map { it.id },
    ) {
        if (photosLoaded && displayPhotos.size > 1) {
            val cover = displayPhotos.indexOfFirst { it.isCover }
            if (cover > 0) pagerState.scrollToPage(cover)
        }
    }
    val currentIndex = pagerState.currentPage.coerceIn(0, displayPhotos.lastIndex)
    val current = displayPhotos[currentIndex]
    fun goTo(index: Int) {
        val target = index.coerceIn(0, displayPhotos.lastIndex)
        scope.launch {
            if (reduceMotion) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target)
        }
    }
    val previewContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(WenwenTokens.Radius.cardLarge)
                .background(colors.pageBackground)
                .padding(WenwenTokens.Spacing.contentGap)
                .semantics {
                    contentDescription = "${entry.name}预览，第 ${currentIndex + 1} 张，" +
                        "共 ${displayPhotos.size} 张"
                    customActions = buildList {
                        if (currentIndex > 0) {
                            add(CustomAccessibilityAction("上一张") {
                                goTo(currentIndex - 1); true
                            })
                        }
                        if (currentIndex < displayPhotos.lastIndex) {
                            add(CustomAccessibilityAction("下一张") {
                                goTo(currentIndex + 1); true
                            })
                        }
                        add(CustomAccessibilityAction("关闭预览") { onDismiss(); true })
                    }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        style = WenwenTokens.Typography.titleSmall
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        entry.detail,
                        style = WenwenTokens.Typography.caption
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(WenwenTokens.Spacing.minTouchTarget)
                            .clip(WenwenTokens.Radius.capsule)
                            .clickable { moreOpen = true }
                            .semantics {
                                role = Role.Button
                                contentDescription = "更多操作"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more),
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(WenwenTokens.WardrobePreview.actionIconSize),
                        )
                    }
                    DropdownMenu(
                        expanded = moreOpen,
                        onDismissRequest = { moreOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("查看详情") },
                            onClick = {
                                moreOpen = false
                                onOpenDetail()
                            },
                        )
                        if (onEdit != null) {
                            DropdownMenuItem(
                                text = { Text("编辑") },
                                onClick = {
                                    moreOpen = false
                                    onEdit()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "删除",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                moreOpen = false
                                confirmDelete = true
                            },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable { onDismiss() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "关闭预览"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "×",
                        style = WenwenTokens.Typography.titleSmall,
                        color = colors.textPrimary,
                    )
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WenwenTokens.WardrobePreview.photoHeight)
                    .clip(WenwenTokens.Radius.cardMedium)
                    .background(colors.productCardBackground),
            ) {
                HorizontalPager(
                    state = pagerState,
                    // 只预载相邻页，54 件网格不建全量缓存。
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val photo = displayPhotos[page]
                    val bitmap = rememberItemPhoto(photo.photoHash, photoFileFor)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when {
                            bitmap != null -> Image(
                                bitmap = bitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            isDemo && entry.imageRes != null -> Image(
                                painter = painterResource(entry.imageRes),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_dress),
                                    contentDescription = null,
                                    tint = colors.accentCamel,
                                    modifier = Modifier.size(WenwenTokens.Size.missingPhotoIconSize),
                                )
                                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                                Text(
                                    if (photosLoaded) {
                                        "这张照片暂不可用"
                                    } else {
                                        "正在读取照片…"
                                    },
                                    style = WenwenTokens.Typography.caption,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
                if (displayPhotos.size > 1) {
                    Text(
                        "${currentIndex + 1} / ${displayPhotos.size}",
                        style = WenwenTokens.Typography.imageBadgeLine,
                        color = colors.onImageBadge,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(WenwenTokens.Spacing.cardGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground)
                            .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
                    )
                }
                current.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        caption,
                        style = WenwenTokens.Typography.imageBadgeLine,
                        color = colors.onImageBadge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(WenwenTokens.Spacing.cardGap)
                            .clip(WenwenTokens.Radius.capsule)
                            .background(colors.imageBadgeBackground)
                            .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap),
                    )
                }
            }
            if (photosFailed) {
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "多图没读出来，先看封面",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetryPhotos) {
                        Text("重新读取", color = colors.accentCamel)
                    }
                }
            }
            val previewTags = entry.tags.filter { it.isNotBlank() }.take(3)
            if (previewTags.isNotEmpty()) {
                Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
                Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap)) {
                    previewTags.forEach { tag ->
                        Text(
                            tag,
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .heightIn(min = WenwenTokens.WardrobePreview.tagMinHeight)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.iconBackground)
                                .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.chipGap),
                        )
                    }
                }
            }
            Spacer(Modifier.height(WenwenTokens.Spacing.contentGap))
            if (onUseInOutfit != null) {
                WenwenPrimaryButton(
                    text = "围绕它搭配",
                    onClick = onUseInOutfit,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                WenwenPrimaryButton(
                    text = "查看详情",
                    onClick = onOpenDetail,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (embeddedForScreenshot) {
        Box(
            modifier = Modifier.fillMaxSize()
                .background(colors.pageBackground)
                .padding(horizontal = WenwenTokens.Spacing.sectionGap),
            contentAlignment = Alignment.Center,
        ) { previewContent() }
    } else {
        Dialog(onDismissRequest = onDismiss) { previewContent() }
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
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消", color = colors.textPrimary)
                }
            },
        )
    }
}
