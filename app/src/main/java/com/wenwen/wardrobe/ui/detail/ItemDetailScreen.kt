package com.wenwen.wardrobe.ui.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.WenwenChip
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/** 08 单品详情。演示数据与设计图一致：羊绒大衣，穿过 12 次。 */
@Composable
fun ItemDetailScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    var status by rememberSaveable { mutableStateOf("可穿") }
    var liked by rememberSaveable { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.Spacing.sectionGap),
    ) {
        // 顶栏：返回、居中标题、分享、更多
        Box(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Icon(
                painterResource(R.drawable.ic_chevron_left), contentDescription = "返回",
                tint = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterStart).size(44.dp)
                    .clickable { onBack() }.padding(10.dp),
            )
            Text(
                "单品详情",
                style = WenwenTokens.Typography.titleSmall.copy(fontSize = 17.sp),
                color = colors.textPrimary,
                modifier = Modifier.align(Alignment.Center),
            )
            Row(modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(
                    painterResource(R.drawable.ic_share), contentDescription = "分享",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(44.dp).clickable { onNavigate(WenwenRoute.Share) }.padding(11.dp),
                )
                Icon(
                    painterResource(R.drawable.ic_more), contentDescription = "更多",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(44.dp).clickable { showMore = !showMore }.padding(11.dp),
                )
            }
        }
        if (showMore) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("编辑信息", style = WenwenTokens.Typography.caption, color = colors.textPrimary,
                    modifier = Modifier.clickable { showMore = false }.padding(12.dp))
                Text("记录穿着", style = WenwenTokens.Typography.caption, color = colors.textPrimary,
                    modifier = Modifier.clickable { showMore = false }.padding(12.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        // 大图卡
        Box(
            modifier = Modifier.fillMaxWidth().height(282.dp)
                .clip(WenwenTokens.Radius.cardLarge)
                .background(colors.productCardBackground),
        ) {
            Image(
                painterResource(R.drawable.demo_item_coat), contentDescription = "羊绒大衣",
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.pageBackground.copy(alpha = 0.9f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_ai_sparkle), contentDescription = null,
                    tint = colors.accentPink, modifier = Modifier.size(13.dp),
                )
                Text(" 可穿", style = WenwenTokens.Typography.caption, color = colors.textPrimary)
            }
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(44.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .background(colors.pageBackground.copy(alpha = 0.95f))
                    .clickable { liked = !liked }
                    .semantics { contentDescription = if (liked) "已喜欢" else "喜欢" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (liked) R.drawable.ic_like_filled else R.drawable.ic_like),
                    contentDescription = null, tint = colors.accentPink,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "羊绒大衣",
            style = WenwenTokens.Typography.titleLarge.copy(fontSize = 26.sp),
            color = colors.textPrimary,
        )
        Text(
            "驼色 · M码 · 外套",
            style = WenwenTokens.Typography.caption, color = colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(14.dp))
        // 四格数据
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell("穿过", "12 次", Modifier.weight(1f))
            StatCell("上次", "3 天前", Modifier.weight(1f))
            StatCell("利用率", "高", Modifier.weight(1f))
            StatCell("存放位置", "主卧衣柜", Modifier.weight(1.25f))
        }
        Spacer(Modifier.height(20.dp))
        Text("状态", style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            listOf("可穿", "洗衣中", "已收纳", "待修补").forEach { label ->
                WenwenChip(label, selected = status == label, onClick = { status = label }, stateStyle = true)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("常搭组合", style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            ComboCard(R.drawable.demo_item_trousers, "配直筒西裤", Modifier.weight(1f)) {
                onNavigate(WenwenRoute.Match)
            }
            ComboCard(R.drawable.demo_item_skirt, "配半身长裙", Modifier.weight(1f)) {
                onNavigate(WenwenRoute.Match)
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                .clickable { onNavigate(WenwenRoute.Match) }
                .semantics { contentDescription = "用它搭一套" },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "用它搭一套",
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton,
                )
                Icon(
                    painterResource(R.drawable.ic_arrow_right), contentDescription = null,
                    tint = colors.onPrimaryButton,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                "编辑信息", style = WenwenTokens.Typography.caption, color = colors.textPrimary,
                modifier = Modifier.clickable { }.padding(12.dp),
            )
            Text(
                "记录穿着", style = WenwenTokens.Typography.caption, color = colors.textPrimary,
                modifier = Modifier.clickable { }.padding(12.dp),
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier.height(64.dp).clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = WenwenTokens.Typography.label, color = colors.textSecondary)
        Text(
            value,
            style = WenwenTokens.Typography.titleSmall.copy(fontSize = 16.sp),
            color = colors.textPrimary, modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun ComboCard(imageRes: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(modifier = modifier.clickable { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(imageRes), contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(104.dp)
                .clip(WenwenTokens.Radius.cardSmall).background(colors.productCardBackground),
        )
        Text(
            label, style = WenwenTokens.Typography.caption, color = colors.textPrimary,
            modifier = Modifier.padding(top = 7.dp),
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemDetailLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) { ItemDetailScreen(onBack = {}, onNavigate = {}) }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun ItemDetailDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) { ItemDetailScreen(onBack = {}, onNavigate = {}) }
}
