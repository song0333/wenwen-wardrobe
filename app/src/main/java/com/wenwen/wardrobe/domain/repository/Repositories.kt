package com.wenwen.wardrobe.domain.repository

import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import kotlinx.coroutines.flow.Flow

/**
 * 仓库接口。界面和业务只认接口，本地库是唯一数据源。
 * 以后加远程同步只加同步层，不改这里的形状。
 * 约定：查询一律过滤已删除（deletedAt 非空）；删除只打标记不真删行；
 * id 为空时仓库生成随机 id；createdAt 和 updatedAt 由仓库维护。
 */
interface ItemRepository {
    fun observeItems(): Flow<List<WardrobeItem>>
    suspend fun getItem(id: String): WardrobeItem?
    /** 新增或更新。wearCount 和 lastWornAt 由穿着记录汇总，传入值会被忽略。 */
    suspend fun upsertItem(item: WardrobeItem): WardrobeItem
    suspend fun deleteItem(id: String)

    /** 撤销删除：只清删除标记。普通更新不许复活已删除单品，恢复走这里。 */
    suspend fun restoreItem(id: String)
}

interface OutfitRepository {
    fun observeOutfits(): Flow<List<Outfit>>
    suspend fun getOutfit(id: String): Outfit?
    suspend fun upsertOutfit(outfit: Outfit): Outfit
    suspend fun deleteOutfit(id: String)
}

interface WearRecordRepository {
    fun observeWearRecords(itemId: String): Flow<List<WearRecord>>
    /** 记一次穿着，同时汇总更新单品的 wearCount 和 lastWornAt。 */
    suspend fun addWearRecord(record: WearRecord): WearRecord
    /** 删除穿着记录（打标记），同时回退单品汇总。 */
    suspend fun deleteWearRecord(id: String)

    /**
     * 整批记入穿着记录（21 定版确认一整套）。Room 实现单事务原子提交：
     * 任一件失败整批不落库，不留半套记录。默认实现逐条写，仅供测试替身。
     */
    suspend fun addWearRecords(records: List<WearRecord>): List<WearRecord> =
        records.map { addWearRecord(it) }

    /** 整批撤销穿着记录（误确认纠正）。Room 实现单事务原子提交。 */
    suspend fun deleteWearRecords(ids: List<String>) {
        ids.forEach { deleteWearRecord(it) }
    }
}

interface WeekPlanRepository {
    fun observeWeekPlan(fromDate: Long, toDate: Long): Flow<List<WeekPlanEntry>>
    suspend fun getPlanForDate(planDate: Long): WeekPlanEntry?
    /** 同一天只许一条未删除计划，冲突抛 IllegalStateException。 */
    suspend fun upsertPlanEntry(entry: WeekPlanEntry): WeekPlanEntry
    suspend fun deletePlanEntry(id: String)
}
