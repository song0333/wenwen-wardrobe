package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.weekplan.DayPlanState
import com.wenwen.wardrobe.ui.weekplan.WeekPlanController
import com.wenwen.wardrobe.ui.weekplan.demoAiCandidates
import com.wenwen.wardrobe.ui.weekplan.demoWeekPlanState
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

    @Test fun pastDaysAreReadOnly() {
        val c = WeekPlanController(demoWeekPlanState.days, demoWeekPlanState.today)
        assertTrue(c.isPast(c.plans[0]))
        assertFalse(c.isPast(c.plans[2]))
    }
}
