package com.wenwen.wardrobe.data.repository

import androidx.room.withTransaction
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.domain.repository.WeekPlanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room 仓库实现。入库前再跑一遍字段校验，和界面拦截组成双重拦截。
 * clock 可注入，测试用固定时钟断言时间戳。
 */
class RoomItemRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ItemRepository {
    private val dao = db.itemDao()

    override fun observeItems(): Flow<List<WardrobeItem>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getItem(id: String): WardrobeItem? = dao.getById(id)?.toDomain()

    override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
        WardrobeValidation.validateItem(item)
        val now = clock()
        val existing = if (item.id.isBlank()) null else dao.getByIdIncludingDeleted(item.id)
        check(existing?.deletedAt == null) { "单品已删除，不能再更新" }
        val saved = item.copy(
            id = item.id.ifBlank { IdGenerator.newId() },
            // 穿着汇总只由穿着记录维护，不许手改
            wearCount = existing?.wearCount ?: 0,
            lastWornAt = existing?.lastWornAt,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null,
        )
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun deleteItem(id: String) {
        dao.softDelete(id, clock())
    }

    override suspend fun restoreItem(id: String) {
        dao.restore(id, clock())
    }
}

class RoomOutfitRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : OutfitRepository {
    private val dao = db.outfitDao()

    override fun observeOutfits(): Flow<List<Outfit>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getOutfit(id: String): Outfit? = dao.getById(id)?.toDomain()

    override suspend fun upsertOutfit(outfit: Outfit): Outfit {
        WardrobeValidation.validateOutfit(outfit)
        val now = clock()
        val existing = if (outfit.id.isBlank()) null else dao.getByIdIncludingDeleted(outfit.id)
        check(existing?.deletedAt == null) { "搭配已删除，不能再更新" }
        val saved = outfit.copy(
            id = outfit.id.ifBlank { IdGenerator.newId() },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null,
        )
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun deleteOutfit(id: String) {
        dao.softDelete(id, clock())
    }
}

class RoomWearRecordRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : WearRecordRepository {
    private val dao = db.wearRecordDao()
    private val itemDao = db.itemDao()

    override fun observeWearRecords(itemId: String): Flow<List<WearRecord>> =
        dao.observeForItem(itemId).map { list -> list.map { it.toDomain() } }

    override suspend fun addWearRecord(record: WearRecord): WearRecord {
        WardrobeValidation.validateWearRecord(record)
        val now = clock()
        val saved = record.copy(
            id = record.id.ifBlank { IdGenerator.newId() },
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
        )
        db.withTransaction {
            check(itemDao.getById(saved.itemId) != null) { "穿着记录关联的单品不存在或已删除" }
            dao.upsert(saved.toEntity())
            refreshItemWearSummary(saved.itemId, now)
        }
        return saved
    }

    override suspend fun addWearRecords(records: List<WearRecord>): List<WearRecord> {
        records.forEach { WardrobeValidation.validateWearRecord(it) }
        val now = clock()
        val saved = records.map {
            it.copy(
                id = it.id.ifBlank { IdGenerator.newId() },
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
            )
        }
        // 单事务：任一单品不存在整批回滚，不留半套记录与错误汇总。
        db.withTransaction {
            saved.forEach { record ->
                check(itemDao.getById(record.itemId) != null) {
                    "穿着记录关联的单品不存在或已删除"
                }
            }
            saved.forEach { dao.upsert(it.toEntity()) }
            saved.map { it.itemId }.distinct().forEach { refreshItemWearSummary(it, now) }
        }
        return saved
    }

    override suspend fun deleteWearRecords(ids: List<String>) {
        val now = clock()
        db.withTransaction {
            val itemIds = ids.mapNotNull { dao.getById(it)?.itemId }.distinct()
            ids.forEach { dao.softDelete(it, now) }
            itemIds.forEach { refreshItemWearSummary(it, now) }
        }
    }

    override suspend fun deleteWearRecord(id: String) {
        val now = clock()
        db.withTransaction {
            val record = dao.getById(id) ?: return@withTransaction
            dao.softDelete(id, now)
            refreshItemWearSummary(record.itemId, now)
        }
    }

    /** wearCount 和 lastWornAt 从未删除穿着记录重算，lastWornAt 存穿着日零点毫秒。 */
    private suspend fun refreshItemWearSummary(itemId: String, now: Long) {
        val item = itemDao.getById(itemId) ?: return
        val count = dao.countForItem(itemId)
        val lastWornAt = dao.lastWornDateForItem(itemId)?.times(86_400_000L)
        itemDao.upsert(
            item.copy(wearCount = count, lastWornAt = lastWornAt, updatedAt = now),
        )
    }
}

class RoomWeekPlanRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : WeekPlanRepository {
    private val dao = db.weekPlanDao()

    override fun observeWeekPlan(fromDate: Long, toDate: Long): Flow<List<WeekPlanEntry>> =
        dao.observeRange(fromDate, toDate).map { list -> list.map { it.toDomain() } }

    override suspend fun getPlanForDate(planDate: Long): WeekPlanEntry? =
        dao.getForDate(planDate)?.toDomain()

    override suspend fun upsertPlanEntry(entry: WeekPlanEntry): WeekPlanEntry {
        WardrobeValidation.validateWeekPlanEntry(entry)
        val now = clock()
        return db.withTransaction {
            val existing = if (entry.id.isBlank()) null else dao.getByIdIncludingDeleted(entry.id)
            check(existing?.deletedAt == null) { "周计划已删除，不能再更新" }
            val sameDay = dao.getForDate(entry.planDate)
            check(sameDay == null || sameDay.id == entry.id) { "这一天已经排了搭配" }
            val saved = entry.copy(
                id = entry.id.ifBlank { IdGenerator.newId() },
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                deletedAt = null,
            )
            dao.upsert(saved.toEntity())
            saved
        }
    }

    override suspend fun deletePlanEntry(id: String) {
        dao.softDelete(id, clock())
    }
}
