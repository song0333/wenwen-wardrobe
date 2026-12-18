package com.wenwen.wardrobe.ui.size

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

private data class SizeItem(val img: Int, val name: String, val meta: String, val tag: String, val note: String)
private val items = listOf(
    SizeItem(R.drawable.demo_item_coat, "羊绒大衣", "驼色 · M", "偏大", "版型宽松，内搭厚毛衣也够"),
    SizeItem(R.drawable.demo_item_top, "针织打底", "奶白 · M", "合身", "贴身不紧，袖长刚好"),
    SizeItem(R.drawable.demo_item_trousers, "直筒西裤", "浅灰 · M", "偏大", "腰头略松，建议系腰带"),
    SizeItem(R.drawable.demo_item_loafers, "乐福鞋", "黑色 · 37", "偏小", "鞋头略紧，厚袜子会挤脚"),
    SizeItem(R.drawable.demo_item_tote, "小号托特包", "燕麦棕", "合身", "肩带到腰侧，拿取方便"),
)

/** 11 尺码建议。身高165体重48，本套5件，只参考已有衣服。 */
@Composable
fun SizeAdviceScreen(onBack: () -> Unit, onNavigate: (WenwenRoute) -> Unit, modifier: Modifier = Modifier) {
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
            Text("尺码建议", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 28.sp), color = colors.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(20.dp))
                .background(colors.surface).clickable { }
                .semantics { contentDescription = "身高 165cm 体重 48kg，点按编辑" },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_dress), null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            Text(" 身高 ", style = WenwenTokens.Typography.body, color = colors.textSecondary)
            Text("165cm", style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
            Text(" · 体重 ", style = WenwenTokens.Typography.body, color = colors.textSecondary)
            Text("48kg", style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("本套搭配", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = colors.textPrimary)
            Text(" · 共 5 件", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        }
        Spacer(Modifier.height(12.dp))
        items.forEach { item ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(18.dp))
                    .background(colors.pageBackground).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(item.img), item.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 72.dp, height = 84.dp)
                        .clip(RoundedCornerShape(12.dp)).background(colors.productCardBackground))
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(item.name, style = WenwenTokens.Typography.titleSmall, color = colors.textPrimary)
                    Text(item.meta, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp))
                    Text(item.note, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 6.dp))
                }
                val fit = item.tag == "合身"
                Box(
                    Modifier.clip(WenwenTokens.Radius.capsule)
                        .background(if (fit) colors.accentPink.copy(alpha = 0.55f) else colors.pageBackground)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics { contentDescription = "${item.name}${item.tag}" },
                ) {
                    Text(item.tag, style = WenwenTokens.Typography.caption, color = colors.textPrimary)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(WenwenTokens.Radius.capsule).background(colors.accentPink))
            Text(" 只参考你已有的衣服，不卖货", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun SizeLightPreview() { WenwenWardrobeTheme(false) { SizeAdviceScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun SizeDarkPreview() { WenwenWardrobeTheme(true) { SizeAdviceScreen({}, {}) } }
