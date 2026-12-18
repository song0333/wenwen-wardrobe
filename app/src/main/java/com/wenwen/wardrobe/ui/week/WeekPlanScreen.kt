package com.wenwen.wardrobe.ui.week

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

private data class DayPlan(val day: String, val outfit: String, val state: String, val img: Int?)
private val plans = listOf(
    DayPlan("周一", "羊绒大衣 + 直筒西裤", "已穿", R.drawable.demo_item_coat),
    DayPlan("周二", "针织开衫 + 半身长裙", "已穿", R.drawable.demo_item_cardigan),
    DayPlan("周三 · 今天", "羊绒大衣 + 针织打底", "就穿这套", R.drawable.demo_item_coat),
    DayPlan("周四", "衬衫 + 直筒西裤", "已排", R.drawable.demo_item_shirt),
    DayPlan("周五", "未安排", "点这里排一套", null),
)

/** 07 周计划。12月15-21日，周三今天，计划日自动记已穿。 */
@Composable
fun WeekPlanScreen(onBack: () -> Unit, onNavigate: (WenwenRoute) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    var selectedDay by rememberSaveable { mutableStateOf(2) }
    var todayWorn by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 10.dp, bottom = WenwenTokens.BottomBar.contentBottomPadding),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top) {
            Column {
                Text("本周计划", style = WenwenTokens.Typography.titleLarge.copy(fontSize = 30.sp), color = colors.textPrimary)
                Text("12月15日 - 12月21日", style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp))
            }
            Box(Modifier.size(48.dp).clip(WenwenTokens.Radius.capsule)
                .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                .clickable { }.semantics { contentDescription = "日历" },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_today), null, tint = colors.textPrimary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("一" to "15", "二" to "16", "三" to "17", "四" to "18", "五" to "19", "六" to "20", "日" to "21")
                .forEachIndexed { i, (d, n) ->
                    val sel = i == selectedDay
                    Column(
                        Modifier.size(width = 42.dp, height = 58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) colors.primaryButton else colors.pageBackground)
                            .clickable { selectedDay = i }
                            .semantics { contentDescription = "周${d} ${n}日" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(d, style = WenwenTokens.Typography.body,
                            color = if (sel) colors.onPrimaryButton else colors.textPrimary)
                        Text(n, style = WenwenTokens.Typography.caption,
                            color = if (sel) colors.onPrimaryButton else colors.textSecondary)
                    }
                }
        }
        Spacer(Modifier.height(16.dp))
        plans.forEach { plan ->
            val isToday = plan.day.contains("今天")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
                    .clickable { if (plan.img == null) onNavigate(WenwenRoute.Match) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (plan.img != null) {
                    Image(painterResource(plan.img), plan.outfit, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 84.dp, height = 76.dp)
                            .clip(RoundedCornerShape(14.dp)).background(colors.productCardBackground))
                } else {
                    Box(Modifier.size(width = 84.dp, height = 76.dp).clip(RoundedCornerShape(14.dp))
                        .border(1.dp, colors.iconBackground, RoundedCornerShape(14.dp))
                        .semantics { contentDescription = "周五未安排，点这里排一套" },
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_plus), null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
                    }
                }
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(plan.day, style = WenwenTokens.Typography.titleSmall.copy(fontSize = 18.sp), color = colors.textPrimary)
                    Text(plan.outfit, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 5.dp))
                    if (plan.img == null) {
                        Text(plan.state, style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                            modifier = Modifier.padding(top = 10.dp))
                    }
                }
                if (plan.img != null) {
                    val label = if (isToday && todayWorn) "已穿" else plan.state
                    Box(
                        Modifier.clip(WenwenTokens.Radius.capsule)
                            .background(if (isToday && !todayWorn) colors.primaryButton else colors.iconBackground)
                            .clickable(enabled = isToday) { todayWorn = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .semantics { contentDescription = "${plan.day}$label" },
                    ) {
                        Text(label, style = WenwenTokens.Typography.caption,
                            color = if (isToday && !todayWorn) colors.onPrimaryButton else colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                .clickable { onNavigate(WenwenRoute.Match) }
                .semantics { contentDescription = "AI 排满本周" },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 排满本周", style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold), color = colors.onPrimaryButton)
                Icon(painterResource(R.drawable.ic_arrow_right), null, tint = colors.onPrimaryButton,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
        Text("计划日自动记为已穿", style = WenwenTokens.Typography.caption, color = colors.textSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun WeekLightPreview() { WenwenWardrobeTheme(false) { WeekPlanScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun WeekDarkPreview() { WenwenWardrobeTheme(true) { WeekPlanScreen({}, {}) } }
