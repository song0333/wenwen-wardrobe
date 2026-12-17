package com.wenwen.wardrobe.domain.rules

import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.domain.repository.WeekPlanRepository
import kotlinx.coroutines.flow.first

/**
 * 计划日自动记已穿。已定规则：排了计划的日期到了就自动记，
 * 没排计划不自动记。依据 docs/design-spec.md 和 docs/UI-SPECS.md：
 * 自动记失败时下次打开补记，不重复记。
 */
data class AutoWearDecision(
    val recordsToCreate: List<WearRecord>,
    val shouldMarkPlanWorn: Boolean,
) {
    companion object {
        val NONE = AutoWearDecision(emptyList(), false)
    }
}

object PlanAutoWearRules {
    /**
     * 纯判定，不写库。existingRecords 是这套搭配各单品已有的穿着记录，
     * 用来去重：同一天同一件已经记过（手动或上次自动记）就不再记。
     * 过去日期没记上也补记，穿着日期记计划日，不记补记那天。
     */
    fun decide(
        plan: WeekPlanEntry?,
        outfit: Outfit?,
        existingRecords: List<WearRecord>,
        todayEpochDay: Long,
    ): AutoWearDecision {
        if (plan == null || plan.deletedAt != null) return AutoWearDecision.NONE
        if (plan.planDate > todayEpochDay) return AutoWearDecision.NONE
        if (plan.status != PlanStatus.PLANNED) return AutoWearDecision.NONE
        if (outfit == null || outfit.deletedAt != null || outfit.id != plan.outfitId) {
            return AutoWearDecision.NONE
        }
        val alreadyRecorded = existingRecords
            .filter { it.deletedAt == null && it.wornDate == plan.planDate }
            .map { it.itemId }
            .toSet()
        val records = outfit.itemIds
            .filter { it !in alreadyRecorded }
            .map { itemId ->
                WearRecord(
                    itemId = itemId,
                    outfitId = outfit.id,
                    wornDate = plan.planDate,
                    source = WearSource.PLAN_AUTO,
                )
            }
        return AutoWearDecision(recordsToCreate = records, shouldMarkPlanWorn = true)
    }
}

/**
 * 把判定落到仓库。界面打开时调用一次即可：没排计划直接返回空，
 * 排了且到期就记穿着并把计划标成已穿。重复调用不重复记。
 */
class PlanAutoWearService(
    private val plans: WeekPlanRepository,
    private val outfits: OutfitRepository,
    private val wearRecords: WearRecordRepository,
) {
    suspend fun applyForDate(todayEpochDay: Long): AutoWearDecision {
        val plan = plans.getPlanForDate(todayEpochDay)
            ?: return AutoWearDecision.NONE
        return applyPlan(plan, todayEpochDay)
    }

    /** 补记入口：传入一条过去的计划，规则和当天一致。 */
    suspend fun applyPlan(plan: WeekPlanEntry, todayEpochDay: Long): AutoWearDecision {
        val outfit = outfits.getOutfit(plan.outfitId)
        val existing = outfit?.itemIds.orEmpty().flatMap { itemId ->
            wearRecords.observeWearRecords(itemId).first()
        }
        val decision = PlanAutoWearRules.decide(plan, outfit, existing, todayEpochDay)
        decision.recordsToCreate.forEach { wearRecords.addWearRecord(it) }
        if (decision.shouldMarkPlanWorn) {
            plans.upsertPlanEntry(plan.copy(status = PlanStatus.WORN))
        }
        return decision
    }
}
