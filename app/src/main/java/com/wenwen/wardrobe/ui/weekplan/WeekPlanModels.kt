package com.wenwen.wardrobe.ui.weekplan

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 07 周计划状态与纯逻辑。计划日自动记已穿、没计划不自动记、过去只看不改、
 * AI 排满只用可穿单品、同一件一周重复次数受控。日期用 LocalDate 不带时区，
 * 与 domain WeekPlanEntry.planDate 的 epochDay 口径一致。
 */
enum class DayPlanState(val label: String) {
    WORN("已穿"),
    TODAY("就穿这套"),
    PLANNED("已排"),
    UNPLANNED("未安排"),
}

data class DayPlan(
    val date: LocalDate,
    val outfitName: String?,
    val state: DayPlanState,
    @DrawableRes val imageResA: Int? = null,
    @DrawableRes val imageResB: Int? = null,
    /** 本套用到的单品 id，AI 排满重复次数控制用。 */
    val itemIds: List<String> = emptyList(),
) {
    val weekdayLabel: String
        get() = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "周一"
            DayOfWeek.TUESDAY -> "周二"
            DayOfWeek.WEDNESDAY -> "周三"
            DayOfWeek.THURSDAY -> "周四"
            DayOfWeek.FRIDAY -> "周五"
            DayOfWeek.SATURDAY -> "周六"
            DayOfWeek.SUNDAY -> "周日"
        }
}

sealed interface WeekPlanUiState {
    data object Loading : WeekPlanUiState
    data class Error(val message: String) : WeekPlanUiState
    data class Content(val days: List<DayPlan>, val today: LocalDate) : WeekPlanUiState
}

class WeekPlanController(
    days: List<DayPlan>,
    val today: LocalDate,
) {
    private var days: List<DayPlan> = days.toList()
    val plans: List<DayPlan> get() = days
    val isWeekEmpty: Boolean get() = days.all { it.state == DayPlanState.UNPLANNED }

    /** 过去的日期只看记录，不改计划。 */
    fun isPast(day: DayPlan): Boolean = day.date.isBefore(today)

    /** 点今天就穿这套：确认后记已穿。过去和未安排不可确认。 */
    fun confirmToday(): Boolean {
        val index = days.indexOfFirst { it.date == today }
        if (index < 0) return false
        val day = days[index]
        if (day.state != DayPlanState.TODAY) return false
        days = days.toMutableList().also { it[index] = day.copy(state = DayPlanState.WORN) }
        return true
    }

    /**
     * AI 排满本周：只填今天及以后的未安排日，只用可穿单品组成的候选搭配，
     * 同一件单品一周出现不超过 maxRepeat 次。返回新排上的天数。
     */
    fun aiFillWeek(candidates: List<DayPlan>, maxRepeat: Int = 2): Int {
        val usage = mutableMapOf<String, Int>()
        days.forEach { day -> day.itemIds.forEach { usage[it] = (usage[it] ?: 0) + 1 } }
        var filled = 0
        days = days.map { day ->
            if (day.state != DayPlanState.UNPLANNED || day.date.isBefore(today)) return@map day
            val pick = candidates.firstOrNull { candidate ->
                candidate.itemIds.all { (usage[it] ?: 0) < maxRepeat }
            } ?: return@map day
            pick.itemIds.forEach { usage[it] = (usage[it] ?: 0) + 1 }
            filled++
            day.copy(
                outfitName = pick.outfitName,
                state = if (day.date == today) DayPlanState.TODAY else DayPlanState.PLANNED,
                imageResA = pick.imageResA,
                imageResB = pick.imageResB,
                itemIds = pick.itemIds,
            )
        }
        return filled
    }

    companion object {
        /** 给定任意一天，返回所在周周一到周日的日期。 */
        fun weekDates(anchor: LocalDate): List<LocalDate> {
            val monday = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
            return (0L..6L).map { monday.plusDays(it) }
        }
    }
}

/** 设计图 07 演示数据：12月15日到21日，周三17日今天，周五未安排。 */
val demoWeekPlanState: WeekPlanUiState.Content = run {
    val monday = LocalDate.of(2025, 12, 15)
    WeekPlanUiState.Content(
        today = LocalDate.of(2025, 12, 17),
        days = listOf(
            DayPlan(monday, "羊绒大衣 + 直筒西裤", DayPlanState.WORN,
                R.drawable.demo_item_coat, R.drawable.demo_item_trousers, listOf("coat", "trousers")),
            DayPlan(monday.plusDays(1), "针织开衫 + 半身长裙", DayPlanState.WORN,
                R.drawable.demo_item_cardigan, R.drawable.demo_item_skirt, listOf("cardigan", "skirt")),
            DayPlan(monday.plusDays(2), "羊绒大衣 + 针织打底", DayPlanState.TODAY,
                R.drawable.demo_item_coat, R.drawable.demo_item_knit, listOf("coat", "knit")),
            DayPlan(monday.plusDays(3), "衬衫 + 直筒西裤", DayPlanState.PLANNED,
                R.drawable.demo_item_shirt, R.drawable.demo_item_trousers, listOf("shirt", "trousers")),
            DayPlan(monday.plusDays(4), null, DayPlanState.UNPLANNED),
            DayPlan(monday.plusDays(5), null, DayPlanState.UNPLANNED),
            DayPlan(monday.plusDays(6), null, DayPlanState.UNPLANNED),
        ),
    )
}

/** AI 排满候选：只含可穿单品的演示搭配。 */
val demoAiCandidates: List<DayPlan> = listOf(
    DayPlan(LocalDate.of(2025, 12, 19), "针织打底 + 半身长裙", DayPlanState.PLANNED,
        R.drawable.demo_item_knit, R.drawable.demo_item_skirt, listOf("knit", "skirt")),
    DayPlan(LocalDate.of(2025, 12, 20), "针织开衫 + 乐福鞋", DayPlanState.PLANNED,
        R.drawable.demo_item_cardigan, R.drawable.demo_item_loafers, listOf("cardigan", "loafers")),
    DayPlan(LocalDate.of(2025, 12, 21), "衬衫 + 小白鞋", DayPlanState.PLANNED,
        R.drawable.demo_item_shirt, R.drawable.demo_item_sneakers, listOf("shirt", "sneakers")),
)
