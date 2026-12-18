package com.wenwen.wardrobe.ui.weekplan

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.ItemStatus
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
    /** 与 itemIds 一一对应的单品状态，AI 排满可穿过滤用。缺状态视为未证可穿。 */
    val itemStatuses: List<ItemStatus> = emptyList(),
    /** 本日计划引用的搭配 id。失效卡带它进 22，不靠名称或单品反推。 */
    val outfitId: String? = null,
    /** 本日搭配已失效（宿主会话真源判定）。失效优先于过去只读与试穿。 */
    val outfitInvalid: Boolean = false,
) {
    /** 全套单品都有状态记录且全部可穿，才算可穿搭配。 */
    val isAllWearable: Boolean
        get() = itemIds.isNotEmpty() && itemStatuses.size == itemIds.size &&
            itemStatuses.all { it == ItemStatus.WEARABLE }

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

/** 点周计划某一天的去向，平日周末共用。 */
enum class WeekDayAction { CONFIRM_TODAY, READ_ONLY_PAST, GO_MATCH, GO_TRY_ON, GO_INVALID }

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

    /** 今天及以后还没安排的天数，AI 排满能填的就是这些天。 */
    val fillableUnplannedCount: Int
        get() = days.count {
            it.state == DayPlanState.UNPLANNED && !it.date.isBefore(today)
        }

    /**
     * 点某一天去哪，平日和周末同一套规则，不许周末绕过：
     * 过去只看记录；今天就穿这套先确认记已穿；今天及以后未安排去搭配页排一套；
     * 未来已排去试穿看上身。
     */
    fun actionFor(day: DayPlan): WeekDayAction = when {
        // 失效优先：过去日期也进 22 修复全局搭配，计划本身仍只读，
        // 不静默隐藏失效提示（codex high 方案定版）。
        day.outfitInvalid && day.outfitId != null -> WeekDayAction.GO_INVALID
        isPast(day) -> WeekDayAction.READ_ONLY_PAST
        day.date == today && day.state == DayPlanState.TODAY ->
            WeekDayAction.CONFIRM_TODAY
        day.state == DayPlanState.UNPLANNED -> WeekDayAction.GO_MATCH
        else -> WeekDayAction.GO_TRY_ON
    }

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
                // 只用可穿单品是运行时约束：含洗衣中、已收纳、待修，
                // 或状态记录不全的候选，一律不排。
                candidate.isAllWearable &&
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
                itemStatuses = pick.itemStatuses,
                outfitId = pick.outfitId,
                outfitInvalid = pick.outfitInvalid,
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

/**
 * 生产入口状态：真实日期所在周，七天全未安排。
 * 真数据接线前不预置演示计划，演示数据只用于 Preview、截图基准与测试。
 */
fun emptyWeekPlanState(today: LocalDate = LocalDate.now()): WeekPlanUiState.Content =
    WeekPlanUiState.Content(
        today = today,
        days = WeekPlanController.weekDates(today).map { date ->
            DayPlan(date, null, DayPlanState.UNPLANNED)
        },
    )

/** 设计图 07 演示数据：12月15日到21日，周三17日今天，周五未安排。只用于 Preview、截图基准与测试。 */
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

/** AI 排满演示候选：只含可穿单品。只用于 Preview、截图基准与测试，生产候选由数据层给。 */
val demoAiCandidates: List<DayPlan> = listOf(
    DayPlan(LocalDate.of(2025, 12, 19), "针织打底 + 半身长裙", DayPlanState.PLANNED,
        R.drawable.demo_item_knit, R.drawable.demo_item_skirt, listOf("knit", "skirt"),
        listOf(ItemStatus.WEARABLE, ItemStatus.WEARABLE)),
    DayPlan(LocalDate.of(2025, 12, 20), "针织开衫 + 乐福鞋", DayPlanState.PLANNED,
        R.drawable.demo_item_cardigan, R.drawable.demo_item_loafers, listOf("cardigan", "loafers"),
        listOf(ItemStatus.WEARABLE, ItemStatus.WEARABLE)),
    DayPlan(LocalDate.of(2025, 12, 21), "衬衫 + 小白鞋", DayPlanState.PLANNED,
        R.drawable.demo_item_shirt, R.drawable.demo_item_sneakers, listOf("shirt", "sneakers"),
        listOf(ItemStatus.WEARABLE, ItemStatus.WEARABLE)),
)
