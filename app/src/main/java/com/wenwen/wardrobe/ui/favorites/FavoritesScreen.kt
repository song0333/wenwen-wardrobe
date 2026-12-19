package com.wenwen.wardrobe.ui.favorites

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

private data class FavOutfit(val outfitId: String, val img: Int, val name: String, val date: String, val reason: String, val scene: String)
private val outfits = listOf(
    FavOutfit("outfit-coat-commute", R.drawable.demo_item_coat, "驼色大衣通勤", "12月15日收藏", "AI：驼色配浅灰，干练显气色", "通勤"),
    FavOutfit("outfit-knit-daily", R.drawable.demo_item_top, "奶白针织日常", "12月12日收藏", "AI：奶白配牛仔蓝，清爽柔软", "日常"),
    FavOutfit("outfit-blazer-commute", R.drawable.demo_item_blazer, "藏青西装通勤", "12月8日收藏", "AI：藏青配黑裤，利落显精神", "通勤"),
)

/**
 * 10 收藏。共6套演示，收藏喜欢切换，全部日常通勤约会筛选，AI理由一句。
 * 引用已删单品的套（宿主会话真源判定）卡上直接提示并允许移除收藏，
 * 不再进失效搭配页（Issue #132）；正常套保持进试穿。
 * 回调必填，不用默认空实现掩盖未接线。
 */
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    missingItemOutfitIds: Set<String>,
    onRemoveFavorite: (String) -> Unit,
    removedOutfitIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    var scene by rememberSaveable { mutableStateOf("全部") }
    var removedIds by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    val shown = outfits.filter {
        (scene == "全部" || it.scene == scene) && it.outfitId !in removedIds && it.outfitId !in removedOutfitIds
    }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 10.dp, bottom = navigationBarBottom + WenwenTokens.Spacing.sectionGap),
    ) {
        Text("收藏", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 32.sp), color = colors.textPrimary)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("共 6 套", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            Box(Modifier.padding(start = 8.dp).clip(WenwenTokens.Radius.capsule)
                .background(colors.accentPink.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text("演示数据", style = WenwenTokens.Typography.label, color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.clip(WenwenTokens.Radius.capsule).background(colors.surface).padding(4.dp)) {
            listOf("收藏", "喜欢").forEach { label ->
                Box(
                    Modifier.size(width = 76.dp, height = 40.dp).clip(WenwenTokens.Radius.capsule)
                        .background(if (label == "收藏") colors.primaryButton else colors.surface)
                        .clickable { if (label == "喜欢") onNavigate(WenwenRoute.Likes) }
                        .semantics { contentDescription = label },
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
        if (shown.isEmpty()) {
            Text("这个场景还没有收藏，去搭配看看。", style = WenwenTokens.Typography.body, color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 32.dp))
        }
        shown.forEach { outfit ->
            val hasMissingItem = outfit.outfitId in missingItemOutfitIds
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(20.dp))
                    .background(colors.pageBackground)
                    .clickable(enabled = !hasMissingItem) {
                        onNavigate(WenwenRoute.TryOn)
                    }
                    .semantics {
                        contentDescription = if (hasMissingItem) {
                            "${outfit.name}，有单品已删除，可移除收藏"
                        } else {
                            outfit.name
                        }
                    }
                    .padding(10.dp),
            ) {
                Image(painterResource(outfit.img), outfit.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 104.dp, height = 168.dp)
                        .clip(RoundedCornerShape(14.dp)).background(colors.productCardBackground))
                Column(Modifier.padding(start = 14.dp, top = 4.dp).weight(1f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Icon(painterResource(R.drawable.ic_like_filled), "已收藏", tint = colors.accentPink,
                            modifier = Modifier.size(20.dp))
                    }
                    Text(outfit.name, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary)
                    Text(outfit.date, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 5.dp))
                    Text(outfit.reason, style = WenwenTokens.Typography.caption, color = colors.accentCamel,
                        modifier = Modifier.padding(top = 5.dp))
                    if (hasMissingItem) {
                        Text(
                            "这套里有单品已删除",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Box(
                            Modifier.padding(top = 8.dp)
                                .clip(WenwenTokens.Radius.capsule)
                                .background(colors.accentPink.copy(alpha = 0.35f))
                                .clickable {
                                    removedIds = removedIds + outfit.outfitId
                                    onRemoveFavorite(outfit.outfitId)
                                }
                                .semantics {
                                    contentDescription = "移除收藏，${outfit.name}"
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text("移除收藏", style = WenwenTokens.Typography.label, color = colors.textPrimary)
                        }
                    }
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(R.drawable.demo_item_coat, R.drawable.demo_item_top, R.drawable.demo_item_trousers, R.drawable.demo_item_loafers)
                            .forEach { res ->
                                Image(painterResource(res), null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 42.dp, height = 52.dp)
                                        .clip(RoundedCornerShape(8.dp)).background(colors.productCardBackground))
                            }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun FavLightPreview() { WenwenWardrobeTheme(false) { FavoritesScreen({}, {}, emptySet(), {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun FavDarkPreview() { WenwenWardrobeTheme(true) { FavoritesScreen({}, {}, emptySet(), {}) } }
