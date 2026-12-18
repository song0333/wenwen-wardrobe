package com.wenwen.wardrobe.ui.stats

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/** 14 穿着统计。共24件，利用率75%穿18，闲置6，闲置最久三件，不用愧疚话术。 */
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    /** 点闲置单品进详情，带单品 id（Issue #126 线 A）。 */
    onOpenItem: (String) -> Unit = { onNavigate(WenwenRoute.ItemDetail) },
) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.Spacing.sectionGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.size(44.dp).clickable { onBack() }.padding(10.dp))
            Column {
                Text("穿着统计", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 30.sp), color = colors.textPrimary)
                Text("本月 · 共 24 件", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).height(150.dp).clip(RoundedCornerShape(20.dp))
                    .background(colors.surface).padding(18.dp)
                    .semantics { contentDescription = "利用率 75%，本月穿过 18 件" },
            ) {
                Text("利用率", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                    Text("75", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 52.sp, fontFamily = FontFamily.Serif), color = colors.textPrimary)
                    Text("%", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 22.sp), color = colors.textPrimary)
                }
                Text("本月穿过 18 件", style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(5.dp).clip(WenwenTokens.Radius.capsule).background(colors.iconBackground)) {
                    Box(Modifier.fillMaxWidth(0.75f).height(5.dp).clip(WenwenTokens.Radius.capsule).background(colors.accentPink))
                }
            }
            Column(
                Modifier.weight(1f).height(150.dp).clip(RoundedCornerShape(20.dp))
                    .background(colors.surface).padding(18.dp)
                    .semantics { contentDescription = "闲置 6 件，超过 30 天未穿" },
            ) {
                Text("闲置", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                    Text("6", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 52.sp, fontFamily = FontFamily.Serif), color = colors.textPrimary)
                    Text(" 件", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 20.sp), color = colors.textPrimary)
                }
                Text("超过 30 天未穿", style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(30.dp))
        Text("闲置最久", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 22.sp), color = colors.textPrimary)
        Spacer(Modifier.height(16.dp))
        listOf(
            Triple(R.drawable.demo_item_skirt, "碎花连衣裙", "62 天未穿") to "stats-floral-dress",
            Triple(R.drawable.demo_item_blazer, "牛仔外套", "48 天未穿") to "stats-denim-jacket",
            Triple(R.drawable.demo_item_cardigan, "针织开衫", "35 天未穿") to "stats-cardigan",
        ).forEach { (row, itemId) ->
            val (img, name, days) = row
            Row(
                Modifier.fillMaxWidth().clickable { onOpenItem(itemId) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(img), name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp))
                        .background(colors.productCardBackground))
                Text(name, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 18.sp),
                    color = colors.textPrimary, modifier = Modifier.padding(start = 16.dp).weight(1f))
                Text(days, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.iconBackground))
        }
        Spacer(Modifier.height(22.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(colors.accentPink.copy(alpha = 0.30f)).padding(18.dp),
        ) {
            Text("不用着急，下次出门时想起它们就好。",
                style = WenwenTokens.Typography.body, color = colors.textPrimary)
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun StatsLightPreview() { WenwenWardrobeTheme(false) { StatsScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun StatsDarkPreview() { WenwenWardrobeTheme(true) { StatsScreen({}, {}) } }
