package com.wenwen.wardrobe.ui.style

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

/** 13 我的风格。偏好蜜桃选中、常穿颜色、品类条长等于百分比、AI总结。 */
@Composable
fun StyleScreen(onBack: () -> Unit, onNavigate: (WenwenRoute) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    var selected by rememberSaveable { mutableStateOf(setOf("温柔", "通勤")) }
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.Spacing.sectionGap),
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp)) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterStart).size(44.dp).clickable { onBack() }.padding(10.dp))
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("我的风格", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 26.sp), color = colors.textPrimary)
                Text("根据你的衣橱和穿着记录", style = WenwenTokens.Typography.label, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("风格偏好", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 21.sp), color = colors.textPrimary)
        Spacer(Modifier.height(14.dp))
        listOf(listOf("温柔", "通勤", "休闲"), listOf("简约", "法式", "甜酷")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { label ->
                    val sel = label in selected
                    Box(
                        Modifier.height(44.dp).clip(WenwenTokens.Radius.capsule)
                            .background(if (sel) colors.accentPink.copy(alpha = 0.75f) else colors.pageBackground)
                            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                            .clickable { selected = if (sel) selected - label else selected + label }
                            .padding(horizontal = 18.dp)
                            .semantics { contentDescription = if (sel) "$label，已选中" else label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (sel) "✓ $label" else label, style = WenwenTokens.Typography.body,
                            color = if (sel) colors.textPrimary else colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("常穿颜色", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 21.sp), color = colors.textPrimary)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(
                "奶白" to Color(0xFFF3EDE4), "驼色" to Color(0xFFC49A6C), "浅灰" to Color(0xFFC9CDD2),
                "蜜桃粉" to Color(0xFFF6B8C6), "黑色" to Color(0xFF111111),
            ).forEach { (name, color) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp).clip(WenwenTokens.Radius.capsule)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                        .background(color).semantics { contentDescription = name })
                    Text(name, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("常穿品类", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 21.sp), color = colors.textPrimary)
        Spacer(Modifier.height(18.dp))
        listOf("针织" to 86, "大衣" to 72, "西裤" to 64, "连衣裙" to 48).forEach { (name, pct) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = WenwenTokens.Typography.body, color = colors.textPrimary,
                    modifier = Modifier.size(width = 52.dp, height = 24.dp))
                Box(Modifier.weight(1f).height(5.dp).clip(WenwenTokens.Radius.capsule).background(colors.iconBackground)) {
                    Box(Modifier.fillMaxWidth(pct / 100f).height(5.dp)
                        .clip(WenwenTokens.Radius.capsule).background(colors.accentPink))
                }
                Text("$pct%", style = WenwenTokens.Typography.body, color = colors.textPrimary,
                    textAlign = TextAlign.End, modifier = Modifier.size(width = 48.dp, height = 24.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface).padding(20.dp),
        ) {
            Icon(painterResource(R.drawable.ic_ai_sparkle), null, tint = colors.accentPink,
                modifier = Modifier.align(Alignment.TopEnd).size(22.dp))
            Column {
                Text("AI 风格总结", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 19.sp), color = colors.textPrimary)
                Text("你偏爱低饱和的温柔通勤风，\n驼色和奶白最衬你。",
                    style = WenwenTokens.Typography.body, color = colors.textPrimary,
                    modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun StyleLightPreview() { WenwenWardrobeTheme(false) { StyleScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun StyleDarkPreview() { WenwenWardrobeTheme(true) { StyleScreen({}, {}) } }
