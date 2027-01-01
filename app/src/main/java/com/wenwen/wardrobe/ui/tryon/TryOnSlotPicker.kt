package com.wenwen.wardrobe.ui.tryon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.drawGarment
import com.wenwen.wardrobe.ui.today.garmentColor
import java.io.File

/**
 * 试穿换衣页（Issue #684）：点槽卡或空槽进入，形态参考类别页
 * 三列网格（第一行占满再第二行），当前穿着粉框加「穿着」
 * 标记，点任意一件换上并返回。候选由宿主按现有数据通路给
 * （Room 未删单品或演示池），本页不新建数据层；网格几何与
 * 选择器同档（卡宽约 101、图高 130），不改类别页缩略图网格。
 * 底部不设「不穿」按钮，不穿走试穿页卡片小叉。
 */
@Composable
internal fun TryOnSlotPicker(
    slot: MatchSlot,
    /** 候选为空表是这一类没有，空值是衣橱还在读。 */
    candidates: List<TodayItem>?,
    currentItemId: String?,
    /** 连衣裙在场时上衣候选为空的原因说明，其余为空。 */
    emptyMessage: String? = null,
    photoFileFor: (String) -> File? = { null },
    onBack: () -> Unit,
    onPick: (TodayItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    BackHandler { onBack() }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                ),
            )
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(bottom = navigationBarBottom),
    ) {
        WenwenSecondaryHeader(
            title = slot.label,
            subtitle = when {
                candidates == null -> "正在整理衣橱"
                currentItemId != null ->
                    "共 ${candidates.size} 件 · 点一件换上"
                else -> "共 ${candidates.size} 件 · 点一件加上"
            },
            onBack = onBack,
        )
        when {
            candidates == null -> PickerMessage("正在整理衣橱…")
            candidates.isEmpty() -> PickerMessage(
                emptyMessage
                    ?: "还没有${slot.label}，先录入一件再来选。",
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(
                    WenwenTokens.Selector.bumpSpacedBy,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    WenwenTokens.Selector.bumpSpacedBy22,
                ),
                contentPadding = PaddingValues(
                    top = WenwenTokens.Spacing.compactGap,
                    bottom = WenwenTokens.Spacing.contentGap,
                ),
                modifier = Modifier.weight(1f),
            ) {
                items(
                    candidates,
                    key = { "tryon-picker:${it.id.ifBlank { it.name }}" },
                    contentType = { WenwenLazyContentType.ITEM_CARD },
                ) { item ->
                    TryOnPickerCard(
                        item = item,
                        wearing = item.id == currentItemId &&
                            item.id.isNotBlank(),
                        photoFileFor = photoFileFor,
                        onClick = { onPick(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerMessage(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(
            top = WenwenTokens.Spacing.sectionGap,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.body
                .scaledContent(LocalContentFontScale.current),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** 换衣网格卡：图加名称一行，穿着粉框加「穿着」标记。 */
@Composable
private fun TryOnPickerCard(
    item: TodayItem,
    wearing: Boolean,
    photoFileFor: (String) -> File?,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                selected = wearing
                contentDescription = if (wearing) {
                    "${item.name}，穿着"
                } else {
                    item.name
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WenwenTokens.Selector.selectorCardHeight)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.productCardBackground)
                .then(
                    if (wearing) {
                        Modifier.border(
                            WenwenTokens.Selector.selectorCardBorder,
                            colors.accent,
                            WenwenTokens.Radius.smallSurface,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            val photoBitmap = rememberItemPhoto(
                item.photoHash, photoFileFor, PhotoVariant.List600,
            )
            if (photoBitmap != null) {
                Image(
                    bitmap = photoBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(
                    modifier = Modifier.fillMaxSize()
                        .padding(WenwenTokens.Spacing.compactGap),
                ) {
                    drawGarment(item.kind, garmentColor(item.colorTier))
                }
            }
            if (wearing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(WenwenTokens.Spacing.inlineGap)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.accent)
                        .padding(
                            horizontal = WenwenTokens.Spacing.compactGap,
                            vertical = WenwenTokens.Spacing.miniGap,
                        ),
                ) {
                    Text(
                        "穿着",
                        style = WenwenTokens.Typography.labelLine
                            .scaledContent(LocalContentFontScale.current),
                        color = WenwenTokens.lightColors.onPrimaryButton,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
        Text(
            item.name,
            style = WenwenTokens.Typography.bodyStrong
                .scaledContent(LocalContentFontScale.current),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
