package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.scaledContent
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/** 界面层单品展示模型。数据层落地后由仓库数据映射过来，组件不直接读数据库。 */
data class OutfitItemUi(
    val name: String,
    val detail: String,
)

/** 演示数据，带演示标签使用。真数据接线后删除。 */
val sampleOutfitItems = listOf(
    OutfitItemUi("羊绒大衣", "驼色"),
    OutfitItemUi("白衬衫", "白色"),
    OutfitItemUi("直筒裤", "深蓝"),
    OutfitItemUi("乐福鞋", "黑色"),
    OutfitItemUi("托特包", "米色"),
)

/**
 * 单品横条。今日、试穿、洗牌共用同一组件：小卡宽约 60，图高约 72，
 * 下方单品名和颜色。点单品进单品详情，由调用方处理跳转。
 */
@Composable
fun ItemStrip(
    items: List<OutfitItemUi>,
    onItemClick: (OutfitItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.gridColumnGap),
    ) {
        items.forEach { item ->
            Column(
                modifier = Modifier
                    .width(WenwenTokens.ItemStrip.cardWidth)
                    .clickable { onItemClick(item) }
                    .semantics { contentDescription = "${item.name}，${item.detail}" },
                verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.tinyGap),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WenwenTokens.ItemStrip.imageHeight)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(colors.productCardBackground),
                )
                Text(
                    item.name,
                    style = WenwenTokens.Typography.caption
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.detail,
                    style = WenwenTokens.Typography.label
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 搭配卡。收藏、喜欢共用：标题、演示标签、一句 AI 理由、单品横条。
 * AI 理由只给一句话，超出省略，不展开成长文。
 */
@Composable
fun OutfitCard(
    title: String,
    reason: String,
    items: List<OutfitItemUi>,
    modifier: Modifier = Modifier,
    isDemo: Boolean = false,
    onClick: (() -> Unit)? = null,
    onItemClick: (OutfitItemUi) -> Unit = {},
) {
    val colors = LocalWenwenColors.current
    WenwenCard(modifier = modifier, onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            ) {
                Text(
                    title,
                    style = WenwenTokens.Typography.titleSmall
                        .scaledContent(LocalContentFontScale.current),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isDemo) DemoBadge()
            }
            Text(
                reason,
                style = WenwenTokens.Typography.caption
                    .scaledContent(LocalContentFontScale.current),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ItemStrip(items = items, onItemClick = onItemClick)
        }
    }
}
