package com.wenwen.wardrobe.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** DAO 查询一律过滤已删除；带 IncludingDeleted 的只给同步和备份用。 */

@Dao
interface ItemDao {
    @Query("SELECT * FROM items WHERE deleted_at IS NULL ORDER BY created_at DESC")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): ItemEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): ItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ItemEntity)

    @Query("UPDATE items SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("UPDATE items SET deleted_at = NULL, updated_at = :now WHERE id = :id AND deleted_at IS NOT NULL")
    suspend fun restore(id: String, now: Long): Int

    // 备份/恢复/回收站（Issue #88）：全量含删除标记、整表替换、彻底删除。
    @Query("SELECT * FROM items ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC")
    suspend fun getDeleted(): List<ItemEntity>

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteRow(id: String): Int

    @Query("DELETE FROM items")
    suspend fun deleteAll()
}

@Dao
interface OutfitDao {
    @Query("SELECT * FROM outfits WHERE deleted_at IS NULL ORDER BY created_at DESC")
    fun observeAll(): Flow<List<OutfitEntity>>

    /** 收藏列表（Issue #163）：只看收藏标记，与喜欢列表独立。 */
    @Query(
        "SELECT * FROM outfits WHERE deleted_at IS NULL AND is_favorite = 1 " +
            "ORDER BY updated_at DESC, id ASC",
    )
    fun observeFavorites(): Flow<List<OutfitEntity>>

    /** 喜欢列表（Issue #163）：只看喜欢标记，与收藏列表独立。 */
    @Query(
        "SELECT * FROM outfits WHERE deleted_at IS NULL AND is_liked = 1 " +
            "ORDER BY updated_at DESC, id ASC",
    )
    fun observeLikes(): Flow<List<OutfitEntity>>

    /** 只改收藏标记并推进修改时间；已删除行不更新，返回受影响行数。 */
    @Query(
        "UPDATE outfits SET is_favorite = :value, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateFavorite(id: String, value: Boolean, now: Long): Int

    /** 只改喜欢标记并推进修改时间；已删除行不更新，返回受影响行数。 */
    @Query(
        "UPDATE outfits SET is_liked = :value, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateLiked(id: String, value: Boolean, now: Long): Int

    /** 只改试穿图哈希并推进修改时间；已删除行不更新、不复活，返回受影响行数。 */
    @Query(
        "UPDATE outfits SET try_on_photo_hash = :hash, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateTryOnPhotoHash(id: String, hash: String, now: Long): Int

    @Query("SELECT * FROM outfits WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): OutfitEntity?

    @Query("SELECT * FROM outfits WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): OutfitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OutfitEntity)

    @Query("UPDATE outfits SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("SELECT * FROM outfits ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<OutfitEntity>

    @Query("DELETE FROM outfits")
    suspend fun deleteAll()
}

@Dao
interface WearRecordDao {
    @Query(
        "SELECT * FROM wear_records WHERE item_id = :itemId AND deleted_at IS NULL " +
            "ORDER BY worn_date DESC",
    )
    fun observeForItem(itemId: String): Flow<List<WearRecordEntity>>

    @Query(
        "SELECT * FROM wear_records WHERE deleted_at IS NULL " +
            "ORDER BY worn_date DESC",
    )
    fun observeAll(): Flow<List<WearRecordEntity>>

    @Query("SELECT * FROM wear_records WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): WearRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WearRecordEntity)

    @Query(
        "UPDATE wear_records SET deleted_at = :now, updated_at = :now " +
            "WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun softDelete(id: String, now: Long): Int

    @Query("SELECT COUNT(*) FROM wear_records WHERE item_id = :itemId AND deleted_at IS NULL")
    suspend fun countForItem(itemId: String): Int

    @Query("SELECT MAX(worn_date) FROM wear_records WHERE item_id = :itemId AND deleted_at IS NULL")
    suspend fun lastWornDateForItem(itemId: String): Long?

    @Query("SELECT * FROM wear_records ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<WearRecordEntity>

    @Query("DELETE FROM wear_records")
    suspend fun deleteAll()
}

@Dao
interface ItemPhotoDao {
    @Query(
        "SELECT * FROM item_photos WHERE item_id = :itemId AND deleted_at IS NULL " +
            "ORDER BY sort_order ASC, id ASC",
    )
    fun observeForItem(itemId: String): Flow<List<ItemPhotoEntity>>

    @Query(
        "SELECT * FROM item_photos WHERE item_id = :itemId AND deleted_at IS NULL " +
            "ORDER BY sort_order ASC, id ASC",
    )
    suspend fun getForItem(itemId: String): List<ItemPhotoEntity>

    /** 衣橱角标张数（Issue #270）：只数未删除行。 */
    @Query(
        "SELECT item_id AS itemId, COUNT(*) AS photoCount FROM item_photos " +
            "WHERE deleted_at IS NULL GROUP BY item_id",
    )
    fun observeCounts(): Flow<List<ItemPhotoCountRow>>

    @Query("SELECT * FROM item_photos WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): ItemPhotoEntity?

    @Query("SELECT * FROM item_photos ORDER BY item_id ASC, sort_order ASC, id ASC")
    suspend fun getAllIncludingDeleted(): List<ItemPhotoEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ItemPhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ItemPhotoEntity)

    @Query("UPDATE item_photos SET is_cover = 0, updated_at = :now WHERE item_id = :itemId AND deleted_at IS NULL AND is_cover = 1")
    suspend fun clearCover(itemId: String, now: Long): Int

    @Query("UPDATE items SET photo_hash = :hash, updated_at = :now WHERE id = :itemId AND deleted_at IS NULL")
    suspend fun updateItemCoverCache(itemId: String, hash: String, now: Long): Int

    @Query(
        "UPDATE item_photos SET deleted_at = :now, updated_at = :now " +
            "WHERE item_id = :itemId AND deleted_at IS NULL",
    )
    suspend fun softDeleteForItem(itemId: String, now: Long): Int

    @Query(
        "UPDATE item_photos SET deleted_at = NULL, updated_at = :now " +
            "WHERE item_id = :itemId AND deleted_at = :deletedAt",
    )
    suspend fun restoreForItem(itemId: String, deletedAt: Long, now: Long): Int

    @Query("SELECT * FROM item_photos WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): ItemPhotoEntity?

    @Query("DELETE FROM item_photos WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String): Int

    @Query("DELETE FROM item_photos WHERE id = :id")
    suspend fun deleteRow(id: String): Int

    @Query("DELETE FROM item_photos")
    suspend fun deleteAll()
}

/** [ItemPhotoDao.observeCounts] 的投影行。 */
data class ItemPhotoCountRow(val itemId: String, val photoCount: Int)
