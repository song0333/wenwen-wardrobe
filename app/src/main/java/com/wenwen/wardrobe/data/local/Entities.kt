package com.wenwen.wardrobe.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.wenwen.wardrobe.data.params.TagParamsCodec
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.intake.IntakeFailureCode
import com.wenwen.wardrobe.domain.intake.IntakeItemStatus
import com.wenwen.wardrobe.ui.flowimport.CaptureSource

/**
 * Room 三表：单品、搭配、穿着记录。周计划表已随减法删除（Issue #132）。
 * 每条记录带随机 id、创建和修改时间、删除标记、同步状态，同步预留。
 * 枚举存枚举名文本，列表存逗号分隔文本，和 docs/SPECS-DRAFT.md 一致。
 */

@Entity(
    tableName = "items",
    indices = [Index("category"), Index("deleted_at")],
)
data class ItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: Category,
    @ColumnInfo(name = "color_name") val colorName: String?,
    @ColumnInfo(name = "color_hex") val colorHex: String?,
    val seasons: List<Season>,
    @ColumnInfo(name = "photo_hash") val photoHash: String,
    @ColumnInfo(name = "cutout_hash") val cutoutHash: String?,
    val tags: List<String>,
    val note: String?,
    /** 结构化参数 JSON（Issue #144）。旧行迁移后为空，参数留空照常打开。 */
    @ColumnInfo(name = "tag_params") val tagParams: ItemTagParams?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "sync_state") val syncState: SyncState,
    /** 暂不参与推荐（Issue #342）。旧行迁移后为 0，照常参与推荐。 */
    @ColumnInfo(name = "exclude_from_recommendation", defaultValue = "0")
    val excludeFromRecommendation: Boolean = false,
)

/**
 * 一件多角度多图（Issue #269）。恰好一张未删除封面、同件未删哈希不重复，
 * 由部分唯一索引保证（Room 2.6.1 @Index 无 where 参数，索引在迁移与建库回调里建）。
 */
@Entity(
    tableName = "item_photos",
    indices = [Index("item_id"), Index("deleted_at")],
)
data class ItemPhotoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "photo_hash") val photoHash: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "is_cover", defaultValue = "0") val isCover: Boolean = false,
    val caption: String?,
    @ColumnInfo(name = "kind", defaultValue = "'UNKNOWN'") val kind: PhotoKind = PhotoKind.UNKNOWN,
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
    /** 收藏/喜欢独立标记（Issue #163），旧行迁移默认 0。追加在表尾与迁移增列列序一致。 */
    @ColumnInfo(name = "is_favorite", defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(name = "is_liked", defaultValue = "0") val isLiked: Boolean = false,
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

class Converters {
    @TypeConverter fun tagParamsToString(v: ItemTagParams?): String? = TagParamsCodec.encode(v)
    @TypeConverter fun stringToTagParams(v: String?): ItemTagParams? = TagParamsCodec.decode(v)

    @TypeConverter fun categoryToString(v: Category): String = v.name
    @TypeConverter fun stringToCategory(v: String): Category = Category.valueOf(v)
    @TypeConverter fun syncStateToString(v: SyncState): String = v.name
    @TypeConverter fun stringToSyncState(v: String): SyncState = SyncState.valueOf(v)
    @TypeConverter fun photoKindToString(v: PhotoKind): String = v.name
    @TypeConverter fun stringToPhotoKind(v: String): PhotoKind =
        runCatching { PhotoKind.valueOf(v) }.getOrDefault(PhotoKind.UNKNOWN)

    @TypeConverter fun captureSourceToString(v: CaptureSource): String = v.name
    @TypeConverter fun stringToCaptureSource(v: String): CaptureSource =
        runCatching { CaptureSource.valueOf(v) }.getOrDefault(CaptureSource.BURST)
    @TypeConverter fun intakeStatusToString(v: IntakeItemStatus): String = v.name
    @TypeConverter fun stringToIntakeStatus(v: String): IntakeItemStatus =
        runCatching { IntakeItemStatus.valueOf(v) }.getOrDefault(IntakeItemStatus.QUEUED)
    @TypeConverter fun intakeFailureToString(v: IntakeFailureCode?): String? = v?.name
    @TypeConverter fun stringToIntakeFailure(v: String?): IntakeFailureCode? =
        v?.let { runCatching { IntakeFailureCode.valueOf(it) }.getOrNull() }

    @TypeConverter fun wearSourceToString(v: WearSource): String = v.name
    @TypeConverter fun stringToWearSource(v: String): WearSource = WearSource.valueOf(v)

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
    id, name, category, colorName, colorHex, seasons, photoHash, cutoutHash,
    tags, note, tagParams, createdAt, updatedAt, deletedAt, syncState,
    excludeFromRecommendation,
)

fun ItemEntity.toDomain() = WardrobeItem(
    id = id, name = name, category = category, colorName = colorName,
    colorHex = colorHex, seasons = seasons, photoHash = photoHash,
    cutoutHash = cutoutHash, tags = tags, note = note, tagParams = tagParams,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    syncState = syncState,
    excludeFromRecommendation = excludeFromRecommendation,
)

fun ItemPhoto.toEntity() = ItemPhotoEntity(
    id, itemId, photoHash, sortOrder, isCover, caption, kind,
    createdAt, updatedAt, deletedAt, syncState,
)

fun ItemPhotoEntity.toDomain() = ItemPhoto(
    id = id, itemId = itemId, photoHash = photoHash, sortOrder = sortOrder,
    isCover = isCover, caption = caption, kind = kind,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    syncState = syncState,
)

fun Outfit.toEntity() = OutfitEntity(
    id = id, name = name, itemIds = itemIds, lockedItemIds = lockedItemIds,
    aiReason = aiReason, tryOnPhotoHash = tryOnPhotoHash,
    isFavorite = isFavorite, isLiked = isLiked,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    syncState = syncState,
)

fun OutfitEntity.toDomain() = Outfit(
    id = id, name = name, itemIds = itemIds, lockedItemIds = lockedItemIds,
    aiReason = aiReason, tryOnPhotoHash = tryOnPhotoHash,
    isFavorite = isFavorite, isLiked = isLiked,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    syncState = syncState,
)

fun WearRecord.toEntity() = WearRecordEntity(
    id, itemId, outfitId, wornDate, source, createdAt, updatedAt, deletedAt, syncState,
)

fun WearRecordEntity.toDomain() = WearRecord(
    id, itemId, outfitId, wornDate, source, createdAt, updatedAt, deletedAt, syncState,
)
