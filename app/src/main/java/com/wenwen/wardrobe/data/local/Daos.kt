package com.wenwen.wardrobe.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
interface WeekPlanDao {
    @Query(
        "SELECT * FROM week_plan WHERE deleted_at IS NULL AND plan_date BETWEEN :fromDate AND :toDate " +
            "ORDER BY plan_date ASC",
    )
    fun observeRange(fromDate: Long, toDate: Long): Flow<List<WeekPlanEntity>>

    @Query("SELECT * FROM week_plan WHERE plan_date = :planDate AND deleted_at IS NULL LIMIT 1")
    suspend fun getForDate(planDate: Long): WeekPlanEntity?

    @Query("SELECT * FROM week_plan WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): WeekPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WeekPlanEntity)

    @Update
    suspend fun update(entity: WeekPlanEntity)

    @Query("UPDATE week_plan SET deleted_at = :now, updated_at = :now WHERE id = :id AND deleted_at IS NULL")
    suspend fun softDelete(id: String, now: Long): Int

    @Query("SELECT * FROM week_plan ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<WeekPlanEntity>

    @Query("DELETE FROM week_plan")
    suspend fun deleteAll()
}
