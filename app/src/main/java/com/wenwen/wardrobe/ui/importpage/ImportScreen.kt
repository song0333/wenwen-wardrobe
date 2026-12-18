package com.wenwen.wardrobe.ui.importpage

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/** 06 录入。常穿 24/30、80%、四入口、待确认（非历史订单导入）。 */
@Composable
fun ImportScreen(onBack: () -> Unit, onNavigate: (WenwenRoute) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    var selected by rememberSaveable { mutableStateOf("连拍") }
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.BottomBar.contentBottomPadding),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterStart).size(44.dp).clickable { onBack() }.padding(10.dp))
            Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("录入衣服", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 24.sp), color = colors.textPrimary)
                Text("添加更多单品 · 建立你的衣橱", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            }
            Icon(painterResource(R.drawable.ic_more), "更多", tint = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterEnd).size(44.dp).clickable { }.padding(11.dp))
        }
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
                .background(colors.surface).padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(WenwenTokens.Radius.capsule).background(colors.iconBackground),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_wardrobe), null, tint = colors.textPrimary, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("常穿24/30件", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 20.sp), color = colors.textPrimary)
                    Text("已录入 24 件常用单品", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("80%", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 20.sp), color = colors.textPrimary)
                    Text("继续完善", style = WenwenTokens.Typography.label, color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(WenwenTokens.Radius.capsule).background(colors.iconBackground)) {
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(WenwenTokens.Radius.capsule).background(colors.accentCamel))
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("建议至少录入30件，搭配更准确", style = WenwenTokens.Typography.label, color = colors.textSecondary)
                Text("共 24 件", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EntryCard(R.drawable.ic_ai_sparkle, "连拍", "连续拍摄多件衣服\n快速批量录入", selected == "连拍", Modifier.weight(1f)) { selected = "连拍" }
            EntryCard(R.drawable.ic_plus, "相册批量", "从相册选择多张图片\n一次导入多件", selected == "相册批量", Modifier.weight(1f)) { selected = "相册批量" }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EntryCard(R.drawable.ic_dress, "拍今日穿搭", "拍下上身效果\nAI 自动拆解单品", selected == "拍今日穿搭", Modifier.weight(1f)) { selected = "拍今日穿搭" }
            EntryCard(R.drawable.ic_check, "待确认", "AI 识别待核对\n确认后加入衣橱", selected == "待确认", Modifier.weight(1f)) { selected = "待确认" }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                .clickable { onNavigate(WenwenRoute.Wardrobe) }
                .semantics { contentDescription = "开始$selected" },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("开始$selected", style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold), color = colors.onPrimaryButton)
                Icon(painterResource(R.drawable.ic_arrow_right), null, tint = colors.onPrimaryButton,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_ai_sparkle), null, tint = colors.accentPink, modifier = Modifier.size(14.dp))
            Text(" 智能抠图 · 自动识别颜色与品类", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
        }
    }
}

@Composable
private fun EntryCard(icon: Int, title: String, desc: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Column(
        modifier = modifier.height(190.dp).clip(RoundedCornerShape(20.dp))
            .background(colors.pageBackground)
            .border(1.dp, if (selected) colors.accentCamel else colors.iconBackground, RoundedCornerShape(20.dp))
            .clickable { onClick() }.padding(16.dp)
            .semantics { contentDescription = title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(WenwenTokens.Radius.capsule).background(colors.surface),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = colors.textPrimary, modifier = Modifier.size(30.dp))
        }
        Text(title, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 19.sp),
            color = colors.textPrimary, modifier = Modifier.padding(top = 14.dp))
        Text(desc, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_arrow_right), null, tint = colors.accentCamel,
            modifier = Modifier.align(Alignment.End).size(18.dp))
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun ImportLightPreview() { WenwenWardrobeTheme(false) { ImportScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun ImportDarkPreview() { WenwenWardrobeTheme(true) { ImportScreen({}, {}) } }
