package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.weekplan.DayPlan
import com.wenwen.wardrobe.ui.weekplan.DayPlanState
import com.wenwen.wardrobe.ui.weekplan.WeekDayAction
import com.wenwen.wardrobe.ui.weekplan.WeekPlanController
import com.wenwen.wardrobe.ui.weekplan.demoAiCandidates
import com.wenwen.wardrobe.ui.weekplan.demoWeekPlanState
import com.wenwen.wardrobe.ui.weekplan.emptyWeekPlanState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekPlanControllerTest {

    @Test fun weekDatesFromAnyDay() {
        val wed = LocalDate.of(2025, 12, 17)
        val week = WeekPlanController.weekDates(wed)
        assertEquals(LocalDate.of(2025, 12, 15), week.first())
        assertEquals(LocalDate.of(2025, 12, 21), week.last())
        // 跨年周：2026-01-01 周四，周一是 2025-12-29
        val newYearWeek = WeekPlanController.weekDates(LocalDate.of(2026, 1, 1))
        assertEquals(LocalDate.of(2025, 12, 29), newYearWeek.first())
        assertEquals(LocalDate.of(2026, 1, 4), newYearWeek.last())
        // 周日归本周，不跳下周
        assertEquals(
            LocalDate.of(2025, 12, 15),
            WeekPlanController.weekDates(LocalDate.of(2025, 12, 21)).first(),
        )
    }

    @Test fun confirmTodayMarksWornOnce() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        assertTrue(c.confirmToday())
        assertEquals(
            DayPlanState.WORN,
            c.plans.first { it.date == demoWeekPlanState.today }.state,
        )
        assertFalse(c.confirmToday())
    }

    @Test fun aiFillOnlyFutureUnplannedAndCapsRepeat() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        val filled = c.aiFillWeek(demoAiCandidates, maxRepeat = 2)
        assertEquals(3, filled)
        assertTrue(c.plans.none { it.state == DayPlanState.UNPLANNED })
        val usage = c.plans.flatMap { it.itemIds }.groupingBy { it }.eachCount()
        assertTrue(usage.values.all { it <= 2 })
        // 已排满再排不重复填
        assertEquals(0, c.aiFillWeek(demoAiCandidates))
    }

    @Test fun productionEntryIsRealWeekEmptyPlan() {
        // 2026-12-18 周五，所在周周一 14 日到周日 20 日，七天全未安排
        val state = emptyWeekPlanState(LocalDate.of(2026, 12, 18))
        assertEquals(LocalDate.of(2026, 12, 18), state.today)
        assertEquals(LocalDate.of(2026, 12, 14), state.days.first().date)
        assertEquals(LocalDate.of(2026, 12, 20), state.days.last().date)
        assertTrue(state.days.all { it.state == DayPlanState.UNPLANNED })
        assertTrue(state.days.all { it.outfitName == null })
    }

    @Test fun dayActionWeekdayAndWeekendSameRules() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        // 过去已穿只读，今天先确认，未来已排试穿，未来未安排去搭配页
        assertEquals(WeekDayAction.READ_ONLY_PAST, c.actionFor(c.plans[0]))
        assertEquals(WeekDayAction.CONFIRM_TODAY, c.actionFor(c.plans[2]))
        assertEquals(WeekDayAction.GO_TRY_ON, c.actionFor(c.plans[3]))
        assertEquals(WeekDayAction.GO_MATCH, c.actionFor(c.plans[4]))
        assertEquals(WeekDayAction.GO_MATCH, c.actionFor(c.plans[5]))
        // 周六是今天且就穿这套：先确认，不直达试穿
        val saturday = LocalDate.of(2025, 12, 20)
        val weekend = WeekPlanController(
            WeekPlanController.weekDates(saturday).map { date ->
                if (date == saturday) {
                    DayPlan(date, "针织开衫 + 乐福鞋", DayPlanState.TODAY)
                } else {
                    DayPlan(date, null, DayPlanState.UNPLANNED)
                }
            },
            saturday,
        )
        assertEquals(
            WeekDayAction.CONFIRM_TODAY,
            weekend.actionFor(weekend.plans.first { it.date == saturday }),
        )
        // 过去的周六未安排也只读，不去搭配页改计划
        val sunday = LocalDate.of(2025, 12, 21)
        val pastWeekend = WeekPlanController(
            WeekPlanController.weekDates(sunday).map {
                DayPlan(it, null, DayPlanState.UNPLANNED)
            },
            sunday,
        )
        assertEquals(
            WeekDayAction.READ_ONLY_PAST,
            pastWeekend.actionFor(pastWeekend.plans.first { it.date == saturday }),
        )
        assertEquals(
            WeekDayAction.GO_MATCH,
            pastWeekend.actionFor(pastWeekend.plans.first { it.date == sunday }),
        )
    }

    @Test fun aiFillRejectsNonWearableCandidates() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        val washing = DayPlan(
            LocalDate.of(2025, 12, 19), "洗衣中套装", DayPlanState.PLANNED,
            itemIds = listOf("coat", "skirt"),
            itemStatuses = listOf(ItemStatus.WASHING, ItemStatus.WEARABLE),
        )
        val unknownStatus = DayPlan(
            LocalDate.of(2025, 12, 19), "状态不明套装", DayPlanState.PLANNED,
            itemIds = listOf("knit", "skirt"),
        )
        // 含非可穿、状态不全的候选都不排，未安排天数不变
        assertEquals(0, c.aiFillWeek(listOf(washing, unknownStatus)))
        assertEquals(3, c.fillableUnplannedCount)
        // 可穿候选照常排
        assertEquals(3, c.aiFillWeek(demoAiCandidates))
        assertEquals(0, c.fillableUnplannedCount)
    }

    @Test fun pastDaysAreReadOnly() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        assertTrue(c.isPast(c.plans[0]))
        assertFalse(c.isPast(c.plans[2]))
    }
}
