package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.domain.repository.WeekPlanRepository
import com.wenwen.wardrobe.domain.rules.AutoWearDecision
import com.wenwen.wardrobe.domain.rules.PlanAutoWearRules
import com.wenwen.wardrobe.domain.rules.PlanAutoWearService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanAutoWearRulesTest {
    private val today = 20_010L
    private val outfit = Outfit(id = "outfit-1", name = "通勤一套", itemIds = listOf("top", "bottom", "shoes"))
    private val plan = WeekPlanEntry(id = "plan-1", planDate = today, outfitId = "outfit-1")

    @Test fun plannedDayAutoRecordsEveryItem() {
        val decision = PlanAutoWearRules.decide(plan, outfit, emptyList(), today)
        assertTrue(decision.shouldMarkPlanWorn)
        assertEquals(listOf("top", "bottom", "shoes"), decision.recordsToCreate.map { it.itemId })
        decision.recordsToCreate.forEach { record ->
            assertEquals("outfit-1", record.outfitId)
            assertEquals(today, record.wornDate)
            assertEquals(WearSource.PLAN_AUTO, record.source)
        }
    }

    @Test fun noPlanNoAutoRecord() {
        assertEquals(AutoWearDecision.NONE, PlanAutoWearRules.decide(null, outfit, emptyList(), today))
        assertEquals(AutoWearDecision.NONE, PlanAutoWearRules.decide(null, null, emptyList(), today))
    }

    @Test fun futureSkippedWornAndDeletedPlansDoNotRecord() {
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan.copy(planDate = today + 1), outfit, emptyList(), today),
        )
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan.copy(status = PlanStatus.SKIPPED), outfit, emptyList(), today),
        )
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan.copy(status = PlanStatus.WORN), outfit, emptyList(), today),
        )
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan.copy(deletedAt = 1L), outfit, emptyList(), today),
        )
    }

    @Test fun missingOrMismatchedOutfitDoesNotRecord() {
        assertEquals(AutoWearDecision.NONE, PlanAutoWearRules.decide(plan, null, emptyList(), today))
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan, outfit.copy(id = "other"), emptyList(), today),
        )
        assertEquals(
            AutoWearDecision.NONE,
            PlanAutoWearRules.decide(plan, outfit.copy(deletedAt = 1L), emptyList(), today),
        )
    }

    @Test fun pastPlanBackfillsOnPlanDateWithoutDuplicates() {
        val pastPlan = plan.copy(planDate = today - 3)
        val existing = listOf(
            // 当天手动记过上装，不重复记
            WearRecord(itemId = "top", outfitId = "outfit-1", wornDate = today - 3, source = WearSource.MANUAL),
            // 别的日期的记录不影响补记
            WearRecord(itemId = "bottom", outfitId = "outfit-1", wornDate = today - 4),
            // 已删除的记录不算记过
            WearRecord(itemId = "shoes", outfitId = "outfit-1", wornDate = today - 3, deletedAt = 9L),
        )
        val decision = PlanAutoWearRules.decide(pastPlan, outfit, existing, today)
        assertTrue(decision.shouldMarkPlanWorn)
        assertEquals(listOf("bottom", "shoes"), decision.recordsToCreate.map { it.itemId })
        assertTrue(decision.recordsToCreate.all { it.wornDate == today - 3 })
    }

    @Test fun allAlreadyRecordedStillMarksPlanWorn() {
        val existing = outfit.itemIds.map { WearRecord(itemId = it, outfitId = "outfit-1", wornDate = today) }
        val decision = PlanAutoWearRules.decide(plan, outfit, existing, today)
        assertTrue(decision.recordsToCreate.isEmpty())
        assertTrue(decision.shouldMarkPlanWorn)
    }

    // ---- 服务层：假仓库验证落库和幂等 ----

    private class FakePlans(var entry: WeekPlanEntry?) : WeekPlanRepository {
        override fun observeWeekPlan(fromDate: Long, toDate: Long): Flow<List<WeekPlanEntry>> =
            MutableStateFlow(listOfNotNull(entry))
        override suspend fun getPlanForDate(planDate: Long): WeekPlanEntry? =
            entry?.takeIf { it.planDate == planDate }
        override suspend fun upsertPlanEntry(entry: WeekPlanEntry): WeekPlanEntry {
            this.entry = entry
            return entry
        }
        override suspend fun deletePlanEntry(id: String) {
            entry = null
        }
    }

    private class FakeOutfits(private val outfit: Outfit?) : OutfitRepository {
        override fun observeOutfits(): Flow<List<Outfit>> = MutableStateFlow(listOfNotNull(outfit))
        override suspend fun getOutfit(id: String): Outfit? = outfit?.takeIf { it.id == id }
        override suspend fun upsertOutfit(outfit: Outfit): Outfit = outfit
        override suspend fun deleteOutfit(id: String) = Unit
    }

    private class FakeWears : WearRecordRepository {
        val records = mutableListOf<WearRecord>()
        override fun observeWearRecords(itemId: String): Flow<List<WearRecord>> =
            MutableStateFlow(records.filter { it.itemId == itemId })
        override suspend fun addWearRecord(record: WearRecord): WearRecord {
            val saved = record.copy(id = "wear-${records.size}")
            records += saved
            return saved
        }
        override suspend fun deleteWearRecord(id: String) {
            records.removeAll { it.id == id }
        }
    }

    @Test fun serviceRecordsOnceAndMarksWorn() = runBlocking {
        val plans = FakePlans(plan)
        val wears = FakeWears()
        val service = PlanAutoWearService(plans, FakeOutfits(outfit), wears)

        val first = service.applyForDate(today)
        assertEquals(3, first.recordsToCreate.size)
        assertEquals(3, wears.records.size)
        assertEquals(PlanStatus.WORN, plans.entry!!.status)

        // 再打开一次不重复记
        val second = service.applyForDate(today)
        assertEquals(AutoWearDecision.NONE, second)
        assertEquals(3, wears.records.size)
    }

    @Test fun serviceWithoutPlanRecordsNothing() = runBlocking {
        val wears = FakeWears()
        val service = PlanAutoWearService(FakePlans(null), FakeOutfits(outfit), wears)
        assertEquals(AutoWearDecision.NONE, service.applyForDate(today))
        assertTrue(wears.records.isEmpty())

        // 计划在、搭配没了：不记也不标已穿
        val plans = FakePlans(plan)
        val orphan = PlanAutoWearService(plans, FakeOutfits(null), wears)
        assertFalse(orphan.applyForDate(today).shouldMarkPlanWorn)
        assertEquals(PlanStatus.PLANNED, plans.entry!!.status)
        assertTrue(wears.records.isEmpty())
    }

    @Test fun serviceBackfillsPastPlan() = runBlocking {
        val pastPlan = plan.copy(planDate = today - 2)
        val plans = FakePlans(pastPlan)
        val wears = FakeWears()
        val service = PlanAutoWearService(plans, FakeOutfits(outfit), wears)
        val decision = service.applyPlan(pastPlan, today)
        assertEquals(3, decision.recordsToCreate.size)
        assertTrue(wears.records.all { it.wornDate == today - 2 })
        assertEquals(PlanStatus.WORN, plans.entry!!.status)
    }
}
