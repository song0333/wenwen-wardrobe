package com.wenwen.wardrobe.ui.weekplan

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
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

/**
 * 07 周计划页。无底栏。标题、七天日期条、五天计划卡、未安排虚线卡、AI 排满本周。
 * 几何按设计包 v20261217 07 图实测（361x800），颜色只引用令牌。
 * 日历图标用共享集 today（日历形），设计图为素日历，形状差登记。
 */
@Composable
fun WeekPlanScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    /** 失效日卡带 outfitId 进 22。必填，不用默认空实现掩盖未接线。 */
    onOpenInvalidOutfit: (String) -> Unit,
    modifier: Modifier = Modifier,
    // 生产入口默认真实日期本周空计划；演示数据由 Preview、截图基准与测试显式注入。
    // 空计划不造失效卡；有计划数据且搭配失效时才出现需要调整入口。
    initialState: WeekPlanUiState = emptyWeekPlanState(),
    aiCandidates: List<DayPlan> = emptyList(),
    /** 宿主保留的选中日期，进 22 再返回仍停在原日期。 */
    selectedDate: java.time.LocalDate? = null,
    onSelectedDateChange: ((java.time.LocalDate) -> Unit)? = null,
) {
    val colors = LocalWenwenColors.current
    val navigationBarBottom =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var statusText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 7.dp)
            .padding(bottom = navigationBarBottom + 12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        when (val state = initialState) {
            WeekPlanUiState.Loading -> MessageCard("正在读取本周计划…")
            is WeekPlanUiState.Error -> MessageCard(state.message)
            is WeekPlanUiState.Content -> {
                val controller = remember(state) { WeekPlanController(state.days, state.today) }
                var version by remember { mutableIntStateOf(0) }
                @Suppress("UNUSED_EXPRESSION")
                version
                val days = controller.plans
                var selectedIndex by remember(state, selectedDate) {
                    mutableIntStateOf(
                        days.indexOfFirst { it.date == (selectedDate ?: state.today) }
                            .coerceAtLeast(0),
                    )
                }
                // 平日和周末共用同一点击规则：过去只读、今天先确认、
                // 未安排去搭配页排一套、未来已排去试穿。周末不绕过。
                val onDayClick: (DayPlan) -> Unit = { day ->
                    when (controller.actionFor(day)) {
                        WeekDayAction.CONFIRM_TODAY -> {
                            if (controller.confirmToday()) {
                                version++
                                statusText = "已记为已穿"
                            }
                        }
                        WeekDayAction.READ_ONLY_PAST ->
                            statusText = "过去的日期只看记录，不改计划"
                        WeekDayAction.GO_MATCH -> onNavigate(WenwenRoute.Match)
                        WeekDayAction.GO_TRY_ON -> onNavigate(WenwenRoute.TryOn)
                        WeekDayAction.GO_INVALID ->
                            day.outfitId?.let { onOpenInvalidOutfit(it) }
                    }
                }

                // 标题区
                Row(Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            "本周计划",
                            style = WenwenTokens.Typography.titleLarge.copy(lineHeight = 34.sp),
                            color = colors.textPrimary,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            "${days.first().date.monthValue}月${days.first().date.dayOfMonth}日 - " +
                                "${days.last().date.monthValue}月${days.last().date.dayOfMonth}日",
                            style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(WenwenTokens.Spacing.minTouchTarget)
                            .clickable(role = Role.Button, onClickLabel = "日历") {
                                statusText = "日历稍后补齐"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(WenwenTokens.Radius.capsule)
                                .background(colors.settingsCardSurface)
                                .border(1.dp, colors.bottomBarBorder, WenwenTokens.Radius.capsule),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_today),
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(29.dp))

                // 七天日期条
                Row(Modifier.fillMaxWidth().height(62.dp)) {
                    days.forEachIndexed { index, day ->
                        val isToday = day.date == state.today
                        val isSelected = index == selectedIndex
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .clickable(role = Role.Tab, onClickLabel = day.weekdayLabel) {
                                    selectedIndex = index
                                    onSelectedDateChange?.invoke(day.date)
                                }
                                .semantics {
                                    selected = isSelected
                                    contentDescription = "${day.weekdayLabel} ${day.date.dayOfMonth}日" +
                                        if (isToday) "，今天" else ""
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.width(45.dp).height(53.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) colors.chipSelected
                                        else colors.pageBackground,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        day.weekdayLabel.removePrefix("周"),
                                        style = WenwenTokens.Typography.body.copy(
                                            fontSize = 17.sp, lineHeight = 21.sp,
                                        ),
                                        color = if (isSelected) colors.onChipSelected
                                        else colors.textPrimary,
                                    )
                                    Text(
                                        "${day.date.dayOfMonth}",
                                        style = WenwenTokens.Typography.body.copy(lineHeight = 19.sp),
                                        color = if (isSelected) colors.onChipSelected
                                        else colors.textSecondary,
                                    )
                                }
                            }
                            if (isToday) {
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier.size(5.dp).clip(WenwenTokens.Radius.capsule)
                                        .background(colors.accentPink),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))

                if (controller.isWeekEmpty) {
                    Text(
                        "这一周还没安排，排好后每天早上直接确认。",
                        style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                }

                // 周一到周五计划卡（周末往下滚）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.take(5).forEach { day ->
                        if (day.state == DayPlanState.UNPLANNED) {
                            UnplannedRow(day) { onDayClick(day) }
                        } else {
                            PlanCard(day, isToday = day.date == state.today) { onDayClick(day) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().height(WenwenTokens.Size.primaryButtonHeight)
                        .clip(WenwenTokens.Radius.capsule)
                        .background(colors.primaryButton)
                        .clickable(role = Role.Button, onClickLabel = "AI 排满本周") {
                            val filled = controller.aiFillWeek(aiCandidates)
                            version++
                            val remaining = controller.fillableUnplannedCount
                            statusText = when {
                                filled > 0 && remaining == 0 ->
                                    "已排满 $filled 天，只用可穿单品"
                                filled > 0 ->
                                    "已排 $filled 天，还剩 $remaining 天没有可穿搭配"
                                remaining == 0 -> "本周已经排满"
                                else -> "没有可穿搭配可排"
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "AI 排满本周",
                        style = WenwenTokens.Typography.body.copy(
                            fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
                        ),
                        color = colors.onPrimaryButton,
                    )
                    Spacer(Modifier.width(10.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_right),
                        contentDescription = null,
                        tint = colors.onPrimaryButton,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    statusText ?: "计划日自动记为已穿",
                    style = WenwenTokens.Typography.caption.copy(lineHeight = 16.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().height(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                // 周六周日往下滚看，首屏对设计图周一到周五加主按钮
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.drop(5).forEach { day ->
                        if (day.state == DayPlanState.UNPLANNED) {
                            UnplannedRow(day) { onDayClick(day) }
                        } else {
                            PlanCard(day, isToday = day.date == state.today) { onDayClick(day) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanCard(day: DayPlan, isToday: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().height(98.dp).clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.bottomBarBorder, shape)
            .clickable(role = Role.Button, onClickLabel = day.weekdayLabel, onClick = onClick)
            .padding(horizontal = 10.dp)
            .semantics {
                contentDescription = "${day.weekdayLabel}${if (isToday) "，今天" else ""}，" +
                    "${day.outfitName ?: ""}，" +
                    if (day.outfitInvalid) "需要调整，点按处理" else day.state.label
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.width(76.dp).height(78.dp).clip(RoundedCornerShape(10.dp))
                .background(colors.productCardBackground),
        ) {
            listOfNotNull(day.imageResA, day.imageResB).forEach { res ->
                Image(
                    painter = painterResource(res),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                if (isToday) "${day.weekdayLabel} · 今天" else day.weekdayLabel,
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                day.outfitName ?: "",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        val isAction = day.state == DayPlanState.TODAY
        Box(
            Modifier.clip(WenwenTokens.Radius.capsule)
                .background(
                    when {
                        day.outfitInvalid -> colors.accentPink.copy(alpha = 0.35f)
                        isAction -> colors.chipSelected
                        else -> colors.iconBackground
                    },
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                if (day.outfitInvalid) "需要调整" else day.state.label,
                style = WenwenTokens.Typography.caption.copy(lineHeight = 17.sp),
                color = when {
                    day.outfitInvalid -> colors.textPrimary
                    isAction -> colors.onChipSelected
                    else -> colors.textSecondary
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UnplannedRow(day: DayPlan, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    val borderColor = colors.bottomBarBorder
    Row(
        Modifier.fillMaxWidth().height(92.dp)
            .clickable(role = Role.Button, onClickLabel = "${day.weekdayLabel}未安排", onClick = onClick)
            .padding(horizontal = 7.dp)
            .semantics {
                contentDescription = "${day.weekdayLabel}，未安排，点这里排一套"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(76.dp).height(80.dp)
                .drawBehind {
                    drawRoundRect(
                        color = borderColor,
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        ),
                    )
                }
                .background(colors.surface, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(17.dp))
        Column {
            Text(
                day.weekdayLabel,
                style = WenwenTokens.Typography.titleSmall.copy(
                    fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "未安排",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "点这里排一套",
                style = WenwenTokens.Typography.caption.copy(lineHeight = 18.sp),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun MessageCard(message: String) {
    val colors = LocalWenwenColors.current
    Box(
        Modifier.fillMaxWidth().clip(WenwenTokens.Radius.cardLarge)
            .background(colors.surface).padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message,
            style = WenwenTokens.Typography.body.copy(lineHeight = 22.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WeekPlanLightPreview() {
    WenwenWardrobeTheme(darkTheme = false) {
        WeekPlanScreen(onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {}, initialState = demoWeekPlanState, aiCandidates = demoAiCandidates)
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WeekPlanDarkPreview() {
    WenwenWardrobeTheme(darkTheme = true) {
        WeekPlanScreen(onBack = {}, onNavigate = {}, onOpenInvalidOutfit = {}, initialState = demoWeekPlanState, aiCandidates = demoAiCandidates)
    }
}
