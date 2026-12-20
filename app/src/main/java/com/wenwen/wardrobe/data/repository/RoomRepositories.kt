package com.wenwen.wardrobe.data.repository

import androidx.room.withTransaction
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.repository.ItemPhotoRepository
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.domain.repository.RestorePhotoResult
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
        db.withTransaction {
            dao.upsert(saved.toEntity())
            syncCoverRow(saved, now)
        }
        return saved
    }

    /**
     * 封面不变量（Issue #269）：photos 非空时以其为准整组落行；
     * 为空时保证封面行存在且哈希等于 photoHash，旧调用方不绕过。
     */
    private suspend fun syncCoverRow(item: WardrobeItem, now: Long) {
        val photoDao = db.itemPhotoDao()
        if (item.photos.isNotEmpty()) {
            require(item.photos.count { it.isCover } == 1) { "每件恰好一张封面" }
            require(item.photos.distinctBy { it.photoHash }.size == item.photos.size) {
                "同一件照片不能重复"
            }
            val keepIds = item.photos.map { it.id }.filter { it.isNotBlank() }.toSet()
            keepIds.forEach { photoId ->
                val owner = photoDao.getByIdIncludingDeleted(photoId)
                require(owner == null || owner.itemId == item.id) {
                    "照片属于其他单品，不能挪用"
                }
            }
            photoDao.getForItem(item.id).filter { it.id !in keepIds }.forEach {
                photoDao.upsert(it.copy(deletedAt = now, isCover = false, updatedAt = now))
            }
            photoDao.clearCover(item.id, now)
            item.photos.forEachIndexed { index, photo ->
                photoDao.upsert(
                    photo.copy(
                        id = photo.id.ifBlank { IdGenerator.newId() },
                        itemId = item.id,
                        sortOrder = (index + 1) * 1000,
                        createdAt = if (photo.createdAt == 0L) now else photo.createdAt,
                        updatedAt = now,
                        deletedAt = null,
                    ).toEntity(),
                )
            }
            val cover = item.photos.first { it.isCover }
            if (cover.photoHash != item.photoHash) {
                photoDao.updateItemCoverCache(item.id, cover.photoHash, now)
            }
            return
        }
        val existing = photoDao.getForItem(item.id)
        val cover = existing.firstOrNull { it.isCover }
        when {
            existing.isEmpty() -> photoDao.insert(
                ItemPhoto(
                    id = IdGenerator.newId(), itemId = item.id, photoHash = item.photoHash,
                    sortOrder = 1000, isCover = true, createdAt = now, updatedAt = now,
                ).toEntity(),
            )
            cover == null -> {
                val target = existing.firstOrNull { it.photoHash == item.photoHash }
                    ?: existing.first()
                photoDao.upsert(target.copy(isCover = true, updatedAt = now))
                if (target.photoHash != item.photoHash) {
                    photoDao.updateItemCoverCache(item.id, target.photoHash, now)
                }
            }
            cover.photoHash != item.photoHash -> {
                val dup = existing.firstOrNull { it.photoHash == item.photoHash }
                photoDao.clearCover(item.id, now)
                if (dup != null) {
                    photoDao.upsert(dup.copy(isCover = true, updatedAt = now))
                } else {
                    photoDao.upsert(
                        cover.copy(photoHash = item.photoHash, isCover = true, updatedAt = now),
                    )
                }
            }
        }
    }

    // 单品软删不打照片行标记：照片组随单品可见性进出回收站，
    // 避免与单独删图同毫秒时间戳碰撞误恢复（Issue #269 终审 P2）。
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

    override suspend fun updateTryOnPhotoHash(id: String, hash: String): Outfit? =
        db.withTransaction {
            if (dao.updateTryOnPhotoHash(id, hash, clock()) == 0) {
                null
            } else {
                getOutfit(id)
            }
        }

    override suspend fun getOutfitIncludingDeleted(id: String): Outfit? =
        dao.getByIdIncludingDeleted(id)?.toDomain()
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

/** 一件多图仓库实现（Issue #269），写操作全部单事务。 */
class RoomItemPhotoRepository(
    private val db: WardrobeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ItemPhotoRepository {
    private val dao = db.itemPhotoDao()
    private val itemDao = db.itemDao()

    override fun observePhotos(itemId: String): Flow<List<ItemPhoto>> =
        dao.observeForItem(itemId).map { list -> list.map { it.toDomain() } }

    override suspend fun getPhotos(itemId: String): List<ItemPhoto> =
        dao.getForItem(itemId).map { it.toDomain() }

    override suspend fun addPhotos(itemId: String, photos: List<ItemPhoto>): List<ItemPhoto> {
        require(photos.isNotEmpty()) { "没有要添加的照片" }
        require(photos.all { it.photoHash.isNotBlank() }) { "照片哈希不能为空" }
        require(photos.all { (it.caption?.length ?: 0) <= 30 }) { "角度说明最长 30 字" }
        return db.withTransaction {
            check(itemDao.getById(itemId) != null) { "单品不存在或已删除" }
            val existing = dao.getForItem(itemId)
            val hashes = existing.map { it.photoHash }.toSet()
            require(photos.none { it.photoHash in hashes }) { "同一件照片不能重复" }
            require(photos.distinctBy { it.photoHash }.size == photos.size) { "同一件照片不能重复" }
            val now = clock()
            var nextSort = (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1000
            photos.forEachIndexed { index, photo ->
                dao.insert(
                    photo.copy(
                        id = photo.id.ifBlank { IdGenerator.newId() },
                        itemId = itemId,
                        sortOrder = nextSort,
                        isCover = existing.isEmpty() && index == 0,
                        createdAt = now, updatedAt = now, deletedAt = null,
                    ).toEntity(),
                )
                nextSort += 1000
            }
            if (existing.isEmpty()) {
                dao.updateItemCoverCache(itemId, photos.first().photoHash, now)
            }
            getPhotos(itemId)
        }
    }

    override suspend fun removePhoto(photoId: String): List<ItemPhoto> =
        db.withTransaction {
            val target = dao.getById(photoId) ?: error("照片不存在或已删除")
            val existing = dao.getForItem(target.itemId)
            check(existing.size > 1) { "最后一张照片不能删，先加一张再删" }
            val now = clock()
            dao.upsert(target.copy(isCover = false, deletedAt = now, updatedAt = now))
            if (target.isCover) {
                val next = existing.first { it.id != photoId }
                dao.upsert(next.copy(isCover = true, updatedAt = now))
                dao.updateItemCoverCache(target.itemId, next.photoHash, now)
            }
            getPhotos(target.itemId)
        }

    override suspend fun restorePhoto(
        photo: ItemPhoto,
        promotedCoverId: String?,
    ): RestorePhotoResult = db.withTransaction {
        // 以库里软删行为准（信任批 P0-7）：界面快照只带 id 与删除时
        // 的封面身份，顺序、说明、哈希都读库，不把旧字段写回去。
        val target = dao.getByIdIncludingDeleted(photo.id)
            ?: error("照片不存在，撤销不了")
        check(target.itemId == photo.itemId) { "照片不属于这件单品，撤销不了" }
        check(itemDao.getById(target.itemId) != null) {
            "单品已删除，先撤销删除单品"
        }
        val existing = dao.getForItem(target.itemId)
        if (target.deletedAt == null) {
            // 已恢复过：幂等返回现状，不重复清封面。
            return@withTransaction RestorePhotoResult(
                photos = existing.map { it.toDomain() },
                coverRestored = target.isCover,
            )
        }
        check(existing.none { it.photoHash == target.photoHash }) {
            "同一张照片已经在照片组里，撤销不了"
        }
        val now = clock()
        val currentCover = existing.firstOrNull { it.isCover }
        // 只有当前封面仍是删除时递补的那张，才把封面还回去；
        // 用户后来改选的封面不覆盖，照片恢复为普通角度图。
        val reclaimCover = photo.isCover &&
            (currentCover == null || currentCover.id == promotedCoverId)
        if (reclaimCover) dao.clearCover(target.itemId, now)
        dao.upsert(
            target.copy(
                isCover = reclaimCover, deletedAt = null, updatedAt = now,
            ),
        )
        if (reclaimCover) {
            dao.updateItemCoverCache(target.itemId, target.photoHash, now)
        }
        RestorePhotoResult(
            photos = getPhotos(target.itemId),
            coverRestored = reclaimCover,
        )
    }

    override suspend fun setCover(photoId: String): List<ItemPhoto> =
        db.withTransaction {
            val target = dao.getById(photoId) ?: error("照片不存在或已删除")
            val now = clock()
            dao.clearCover(target.itemId, now)
            dao.upsert(target.copy(isCover = true, updatedAt = now))
            dao.updateItemCoverCache(target.itemId, target.photoHash, now)
            getPhotos(target.itemId)
        }

    override suspend fun reorderPhotos(
        itemId: String,
        orderedIds: List<String>,
    ): List<ItemPhoto> = db.withTransaction {
        val existing = dao.getForItem(itemId)
        require(orderedIds.size == existing.size && orderedIds.toSet() == existing.map { it.id }.toSet()) {
            "排序须包含全部照片"
        }
        val now = clock()
        val byId = existing.associateBy { it.id }
        orderedIds.forEachIndexed { index, id ->
            dao.upsert(byId.getValue(id).copy(sortOrder = (index + 1) * 1000, updatedAt = now))
        }
        getPhotos(itemId)
    }

    override suspend fun replaceCoverPhoto(itemId: String, hash: String): List<ItemPhoto> {
        require(hash.isNotBlank()) { "照片哈希不能为空" }
        return db.withTransaction {
            check(itemDao.getById(itemId) != null) { "单品不存在或已删除" }
            val existing = dao.getForItem(itemId)
            val now = clock()
            val dup = existing.firstOrNull { it.photoHash == hash }
            when {
                existing.isEmpty() -> dao.insert(
                    ItemPhoto(
                        id = IdGenerator.newId(), itemId = itemId, photoHash = hash,
                        sortOrder = 1000, isCover = true, createdAt = now, updatedAt = now,
                    ).toEntity(),
                )
                dup != null -> {
                    dao.clearCover(itemId, now)
                    dao.upsert(dup.copy(isCover = true, updatedAt = now))
                }
                else -> {
                    val cover = existing.firstOrNull { it.isCover } ?: existing.first()
                    dao.clearCover(itemId, now)
                    dao.upsert(cover.copy(photoHash = hash, isCover = true, updatedAt = now))
                }
            }
            dao.updateItemCoverCache(itemId, hash, now)
            getPhotos(itemId)
        }
    }
    override fun observePhotoCounts(): Flow<Map<String, Int>> =
        dao.observeCounts().map { rows -> rows.associate { it.itemId to it.photoCount } }

    override suspend fun updateCaption(
        photoId: String,
        caption: String?,
        kind: PhotoKind,
    ): List<ItemPhoto> {
        val trimmed = caption?.trim()?.takeIf { it.isNotEmpty() }
        require((trimmed?.length ?: 0) <= 30) { "角度说明最长 30 字" }
        return db.withTransaction {
            val target = dao.getById(photoId) ?: error("照片不存在或已删除")
            dao.upsert(
                target.copy(caption = trimmed, kind = kind, updatedAt = clock()),
            )
            getPhotos(target.itemId)
        }
    }
}
