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
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.OutfitRepository
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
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

    override fun observeFavoriteOutfits(): Flow<List<Outfit>> =
        dao.observeFavorites().map { list -> list.map { it.toDomain() } }

    override fun observeLikedOutfits(): Flow<List<Outfit>> =
        dao.observeLikes().map { list -> list.map { it.toDomain() } }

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
            // 已有搭配保留库中收藏/喜欢标记，旧快照整体保存不清掉后来改的标记；
            // 新建保留调用方传入值（Issue #163）。改标记只走 updateFavorite/updateLiked。
            isFavorite = existing?.isFavorite ?: outfit.isFavorite,
            isLiked = existing?.isLiked ?: outfit.isLiked,
        )
        dao.upsert(saved.toEntity())
        return saved
    }

    override suspend fun deleteOutfit(id: String) {
        dao.softDelete(id, clock())
    }

    override suspend fun updateFavorite(id: String, value: Boolean): Outfit? =
        db.withTransaction {
            if (dao.updateFavorite(id, value, clock()) == 0) null else getOutfit(id)
        }

    override suspend fun updateLiked(id: String, value: Boolean): Outfit? =
        db.withTransaction {
            if (dao.updateLiked(id, value, clock()) == 0) null else getOutfit(id)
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

    override fun observeAllWearRecords(): Flow<List<WearRecord>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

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
        // 单事务：任一单品不存在整批回滚，不留半套记录。
        db.withTransaction {
            saved.forEach { record ->
                check(itemDao.getById(record.itemId) != null) {
                    "穿着记录关联的单品不存在或已删除"
                }
            }
            saved.forEach { dao.upsert(it.toEntity()) }
        }
        return saved
    }

    override suspend fun deleteWearRecords(ids: List<String>) {
        val now = clock()
        db.withTransaction {
            ids.forEach { dao.softDelete(it, now) }
        }
    }

    override suspend fun deleteWearRecord(id: String) {
        dao.softDelete(id, clock())
    }
}
