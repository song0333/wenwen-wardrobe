package com.wenwen.wardrobe.domain.repository

import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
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
    /** 新增或更新。 */
    suspend fun upsertItem(item: WardrobeItem): WardrobeItem
    suspend fun deleteItem(id: String)

    /** 撤销删除：只清删除标记。普通更新不许复活已删除单品，恢复走这里。 */
    suspend fun restoreItem(id: String)
}

interface OutfitRepository {
    fun observeOutfits(): Flow<List<Outfit>>

    /** 收藏列表：只含收藏标记的未删除搭配，与喜欢列表独立（Issue #163）。 */
    fun observeFavoriteOutfits(): Flow<List<Outfit>>

    /** 喜欢列表：只含喜欢标记的未删除搭配，与收藏列表独立（Issue #163）。 */
    fun observeLikedOutfits(): Flow<List<Outfit>>

    suspend fun getOutfit(id: String): Outfit?
    suspend fun upsertOutfit(outfit: Outfit): Outfit
    suspend fun deleteOutfit(id: String)

    /**
     * 只改收藏标记，返回更新后的搭配；搭配不存在或已删除返回 null，
     * 调用方据此如实提示，不假装成功。
     */
    suspend fun updateFavorite(id: String, value: Boolean): Outfit?

    /** 只改喜欢标记；不存在或已删除返回 null，同 [updateFavorite]。 */
    suspend fun updateLiked(id: String, value: Boolean): Outfit?

    /**
     * 只改试穿图哈希（Issue #309 导入回写），不整体覆盖搭配行；
     * 不存在或已删除返回 null，调用方据此如实提示，不复活已删行。
     * 默认实现供测试替身，Room 实现走 DAO 局部更新。
     */
    suspend fun updateTryOnPhotoHash(id: String, hash: String): Outfit? {
        val existing = getOutfit(id) ?: return null
        return upsertOutfit(existing.copy(tryOnPhotoHash = hash))
    }

    /** 含已删除行查询，区分「不存在可建行」与「已删除不复活」。 */
    suspend fun getOutfitIncludingDeleted(id: String): Outfit? = getOutfit(id)
}

interface WearRecordRepository {
    fun observeWearRecords(itemId: String): Flow<List<WearRecord>>

    /** 全部未删除穿着记录，供后台信号聚合喂推荐排序，不展示数字。 */
    fun observeAllWearRecords(): Flow<List<WearRecord>>
    /** 记一次穿着。记录只作后台推荐信号，不在界面展示次数。 */
    suspend fun addWearRecord(record: WearRecord): WearRecord
    /** 删除穿着记录（打标记）。 */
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

/**
 * 一件多角度多图（Issue #269）。每个写接口单事务维护照片行、封面标记与
 * 单品 photoHash 封面缓存；恰好一张封面、最后一张不许删、同件哈希不重复。
 */
/** 撤销删照片结果：恢复后的照片组，及封面身份是否一并恢复。 */
data class RestorePhotoResult(
    val photos: List<ItemPhoto>,
    val coverRestored: Boolean,
)

interface ItemPhotoRepository {
    fun observePhotos(itemId: String): Flow<List<ItemPhoto>>
    suspend fun getPhotos(itemId: String): List<ItemPhoto>
    /** 追加角度图，默认不抢封面；单品无图时第一张自动封面。重复哈希整批拒绝。 */
    suspend fun addPhotos(itemId: String, photos: List<ItemPhoto>): List<ItemPhoto>
    /** 删一张；删封面按顺序递补，最后一张被拦。返回剩余照片。 */
    suspend fun removePhoto(photoId: String): List<ItemPhoto>
    /**
     * 撤销删照片（信任批 P0-7）：按 id 恢复数据库里那一行软删记录，
     * 原顺序、角度说明、种类以库里为准，不用界面快照整行写回。
     * 被删的是封面且当前封面仍是删除时递补的那张（promotedCoverId），
     * 才恢复封面身份与单品封面缓存；用户后来改选过封面则保持现封面。
     * 默认实现明确不支持，测试替身不会假报恢复成功。
     */
    suspend fun restorePhoto(
        photo: ItemPhoto,
        promotedCoverId: String?,
    ): RestorePhotoResult =
        throw UnsupportedOperationException("这张照片暂时不能撤销删除")
    suspend fun setCover(photoId: String): List<ItemPhoto>
    /** 按给定 id 顺序整组重排，须与现有照片集合一致。 */
    suspend fun reorderPhotos(itemId: String, orderedIds: List<String>): List<ItemPhoto>
    /** 兼容现编辑换照片：封面行换新哈希并同步缓存；新哈希已是角度图则改设它为封面。 */
    suspend fun replaceCoverPhoto(itemId: String, hash: String): List<ItemPhoto>
    /** 全部单品未删除照片张数（Issue #270 衣橱角标），无照片行不出现。 */
    fun observePhotoCounts(): Flow<Map<String, Int>>
    /** 改角度说明与种类（Issue #270）；caption 去空白后为空存 null，最长 30 字。 */
    suspend fun updateCaption(
        photoId: String,
        caption: String?,
        kind: PhotoKind,
    ): List<ItemPhoto>
}
