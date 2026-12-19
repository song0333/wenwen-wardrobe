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
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

private data class LikeOutfit(val outfitId: String, val img: Int, val name: String, val items: String, val date: String)
private val outfits = listOf(
    LikeOutfit("outfit-coat-commute", R.drawable.demo_item_coat, "柔和通勤", "羊绒大衣 · 直筒西裤 · 乐福鞋", "12月15日"),
    LikeOutfit("outfit-weekend", R.drawable.demo_item_cardigan, "周末轻松", "针织开衫 · 牛仔裤 · 小白鞋", "12月12日"),
    LikeOutfit("outfit-date", R.drawable.demo_item_skirt, "温柔约会", "碎花连衣裙 · 针织开衫 · 托特包", "12月8日"),
)

/**
 * 15 喜欢。共12套洗牌喜欢的，与收藏双列表不合并，演示标签。
 * 正常卡保持不可点；引用已删单品的套卡上直接提示并允许移除喜欢，
 * 不再进失效搭配页（Issue #132）。回调必填，不用默认空实现掩盖未接线。
 */
@Composable
fun LikesScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    missingItemOutfitIds: Set<String>,
    onRemoveLike: (String) -> Unit,
    removedOutfitIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    var tab by rememberSaveable { mutableStateOf("喜欢") }
    var removedIds by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
                Text("共 12 套 · 洗牌时喜欢的", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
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
        outfits.filter { it.outfitId !in removedIds && it.outfitId !in removedOutfitIds }.forEach { outfit ->
            val hasMissingItem = outfit.outfitId in missingItemOutfitIds
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.iconBackground, RoundedCornerShape(20.dp))
                    .background(colors.pageBackground)
                    .semantics {
                        contentDescription = if (hasMissingItem) {
                            "${outfit.name}，有单品已删除，可移除喜欢"
                        } else {
                            outfit.name
                        }
                    }
                    .padding(10.dp),
            ) {
                Image(painterResource(outfit.img), outfit.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 150.dp, height = 170.dp)
                        .clip(RoundedCornerShape(16.dp)).background(colors.productCardBackground))
                Column(Modifier.padding(start = 14.dp, top = 6.dp).weight(1f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("已喜欢 ", style = WenwenTokens.Typography.caption, color = colors.accentCamel)
                        Icon(painterResource(R.drawable.ic_like_filled), "已喜欢", tint = colors.accentPink,
                            modifier = Modifier.size(20.dp))
                    }
                    Text(outfit.name, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary, modifier = Modifier.padding(top = 10.dp))
                    Text(outfit.items, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 6.dp))
                    Text(outfit.date, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 18.dp))
                    if (hasMissingItem) {
                        Text(
                            "这套里有单品已删除",
                            style = WenwenTokens.Typography.caption,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.clip(WenwenTokens.Radius.capsule)
                            .background(colors.surface).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("演示数据", style = WenwenTokens.Typography.label, color = colors.textSecondary)
                        }
                        if (hasMissingItem) {
                            Box(
                                Modifier.clip(WenwenTokens.Radius.capsule)
                                    .background(colors.accentPink.copy(alpha = 0.35f))
                                    .clickable {
                                        removedIds = removedIds + outfit.outfitId
                                        onRemoveLike(outfit.outfitId)
                                    }
                                    .semantics {
                                        contentDescription = "移除喜欢，${outfit.name}"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text("移除喜欢", style = WenwenTokens.Typography.label, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun LikesLightPreview() { WenwenWardrobeTheme(false) { LikesScreen({}, {}, emptySet(), {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun LikesDarkPreview() { WenwenWardrobeTheme(true) { LikesScreen({}, {}, emptySet(), {}) } }
