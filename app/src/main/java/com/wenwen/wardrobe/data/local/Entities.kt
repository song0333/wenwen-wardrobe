package com.wenwen.wardrobe.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry

/**
 * Room 四表：单品、搭配、穿着记录、周计划。
 * 每条记录带随机 id、创建和修改时间、删除标记、同步状态，同步预留。
 * 枚举存枚举名文本，列表存逗号分隔文本，和 docs/SPECS-DRAFT.md 一致。
 */

@Entity(
    tableName = "items",
    indices = [Index("category"), Index("status"), Index("deleted_at")],
)
data class ItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: Category,
    @ColumnInfo(name = "color_name") val colorName: String?,
    @ColumnInfo(name = "color_hex") val colorHex: String?,
    val seasons: List<Season>,
    val status: ItemStatus,
    @ColumnInfo(name = "photo_hash") val photoHash: String,
    @ColumnInfo(name = "cutout_hash") val cutoutHash: String?,
    val tags: List<String>,
    @ColumnInfo(name = "wear_count") val wearCount: Int,
    @ColumnInfo(name = "last_worn_at") val lastWornAt: Long?,
    @ColumnInfo(name = "storage_location") val storageLocation: String?,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "sync_state") val syncState: SyncState,
)

@Entity(tableName = "outfits", indices = [Index("deleted_at")])
data class OutfitEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "item_ids") val itemIds: List<String>,
    @ColumnInfo(name = "locked_item_ids") val lockedItemIds: List<String>,
    @ColumnInfo(name = "ai_reason") val aiReason: String?,
    @ColumnInfo(name = "try_on_photo_hash") val tryOnPhotoHash: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "sync_state") val syncState: SyncState,
)

@Entity(
    tableName = "wear_records",
    indices = [Index("item_id"), Index("outfit_id"), Index("worn_date"), Index("deleted_at")],
)
data class WearRecordEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "outfit_id") val outfitId: String?,
    @ColumnInfo(name = "worn_date") val wornDate: Long,
    val source: WearSource,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "sync_state") val syncState: SyncState,
)

@Entity(
    tableName = "week_plan",
    indices = [Index("plan_date"), Index("outfit_id"), Index("deleted_at")],
)
data class WeekPlanEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "plan_date") val planDate: Long,
    @ColumnInfo(name = "outfit_id") val outfitId: String,
    val status: PlanStatus,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "sync_state") val syncState: SyncState,
)

class Converters {
    @TypeConverter fun categoryToString(v: Category): String = v.name
    @TypeConverter fun stringToCategory(v: String): Category = Category.valueOf(v)
    @TypeConverter fun statusToString(v: ItemStatus): String = v.name
    @TypeConverter fun stringToStatus(v: String): ItemStatus = ItemStatus.valueOf(v)
    @TypeConverter fun syncStateToString(v: SyncState): String = v.name
    @TypeConverter fun stringToSyncState(v: String): SyncState = SyncState.valueOf(v)
    @TypeConverter fun wearSourceToString(v: WearSource): String = v.name
    @TypeConverter fun stringToWearSource(v: String): WearSource = WearSource.valueOf(v)
    @TypeConverter fun planStatusToString(v: PlanStatus): String = v.name
    @TypeConverter fun stringToPlanStatus(v: String): PlanStatus = PlanStatus.valueOf(v)

    @TypeConverter
    @JvmName("seasonsToString")
    fun seasonsToString(v: List<Season>): String = v.joinToString(",") { it.name }

    @TypeConverter
    @JvmName("stringToSeasons")
    fun stringToSeasons(v: String): List<Season> =
        if (v.isEmpty()) emptyList() else v.split(",").map { Season.valueOf(it) }

    @TypeConverter
    @JvmName("stringListToString")
    fun stringListToString(v: List<String>): String = v.joinToString(",")

    @TypeConverter
    @JvmName("stringToStringList")
    fun stringToStringList(v: String): List<String> =
        if (v.isEmpty()) emptyList() else v.split(",")
}

fun WardrobeItem.toEntity() = ItemEntity(
    id, name, category, colorName, colorHex, seasons, status, photoHash, cutoutHash,
    tags, wearCount, lastWornAt, storageLocation, note, createdAt, updatedAt, deletedAt, syncState,
)

fun ItemEntity.toDomain() = WardrobeItem(
    id, name, category, colorName, colorHex, seasons, status, photoHash, cutoutHash,
    tags, wearCount, lastWornAt, storageLocation, note, createdAt, updatedAt, deletedAt, syncState,
)

fun Outfit.toEntity() = OutfitEntity(
    id, name, itemIds, lockedItemIds, aiReason, tryOnPhotoHash,
    createdAt, updatedAt, deletedAt, syncState,
)

fun OutfitEntity.toDomain() = Outfit(
    id, name, itemIds, lockedItemIds, aiReason, tryOnPhotoHash,
    createdAt, updatedAt, deletedAt, syncState,
)

fun WearRecord.toEntity() = WearRecordEntity(
    id, itemId, outfitId, wornDate, source, createdAt, updatedAt, deletedAt, syncState,
)

fun WearRecordEntity.toDomain() = WearRecord(
    id, itemId, outfitId, wornDate, source, createdAt, updatedAt, deletedAt, syncState,
)

fun WeekPlanEntry.toEntity() = WeekPlanEntity(
    id, planDate, outfitId, status, createdAt, updatedAt, deletedAt, syncState,
)

fun WeekPlanEntity.toDomain() = WeekPlanEntry(
    id, planDate, outfitId, status, createdAt, updatedAt, deletedAt, syncState,
)
