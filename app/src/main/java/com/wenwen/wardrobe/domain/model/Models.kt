package com.wenwen.wardrobe.domain.model

import java.util.UUID

/** 单品分类，固定八类，不许自由填写。 */
enum class Category { TOP, BOTTOM, DRESS, OUTERWEAR, SHOES, BAG, ACCESSORY, OTHER }

enum class Season { SPRING, SUMMER, AUTUMN, WINTER, ALL_SEASON }

/** 同步状态。第一版全本地，恒为 SYNCED，字段先留好。 */
enum class SyncState { SYNCED, PENDING_UPLOAD, CONFLICT }

/** 穿了记录来源。只留手动确认，周计划自动记录已随减法删除（Issue #132）。 */
enum class WearSource { MANUAL }

/**
 * 单品。字段按 docs/SPECS-DRAFT.md 单品表。
 * color 按规范「存颜色名加色值」拆成 colorName 和 colorHex 两列。
 * 时间都是毫秒时间戳，deletedAt 非空表示已删除，界面查询一律过滤。
 */
data class WardrobeItem(
    val id: String = "",
    val name: String,
    val category: Category,
    val colorName: String? = null,
    val colorHex: String? = null,
    val seasons: List<Season> = emptyList(),
    val photoHash: String,
    val cutoutHash: String? = null,
    val tags: List<String> = emptyList(),
    val note: String? = null,
    /** 结构化标签参数（Issue #144）。旧单品为空，照常打开；不计入 tags 上限。 */
    val tagParams: ItemTagParams? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
    /** 全部角度图按 sortOrder 排序（Issue #269）。日常页只读 photoHash 封面缓存。 */
    val photos: List<ItemPhoto> = emptyList(),
    /**
     * 暂不参与推荐（Issue #342）：朋友主动打开后，今日推荐与洗牌
     * 都不选它，衣橱里仍保留。不是单品状态，不复活状态四态。
     */
    val excludeFromRecommendation: Boolean = false,
) {
    val coverPhoto: ItemPhoto? get() = photos.firstOrNull { it.isCover }
}

/** 照片种类，只作展示与试穿选图参考，不作推荐硬条件（Issue #269）。 */
enum class PhotoKind { FLAT, WORN, DETAIL, UNKNOWN }

/** 单品的一张角度图。恰好一张 isCover，其 photoHash 与单品 photoHash 一致。 */
data class ItemPhoto(
    val id: String = "",
    val itemId: String,
    val photoHash: String,
    val sortOrder: Int = 1000,
    val isCover: Boolean = false,
    val caption: String? = null,
    val kind: PhotoKind = PhotoKind.UNKNOWN,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
)

/** 搭配。lockedItemIds 是 itemIds 的子集，锁定单品在补全和洗牌时不动。 */
data class Outfit(
    val id: String = "",
    val name: String,
    val itemIds: List<String>,
    val lockedItemIds: List<String> = emptyList(),
    val aiReason: String? = null,
    val tryOnPhotoHash: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
    /** 收藏与喜欢是两个独立标记，双列表不合并（Issue #163）。追加在末尾，
     * 不打乱既有位置参数，迁移增列也在表尾，两边列序一致。 */
    val isFavorite: Boolean = false,
    val isLiked: Boolean = false,
)

/** 穿着记录。wornDate 是 LocalDate.toEpochDay()，不带时区。 */
data class WearRecord(
    val id: String = "",
    val itemId: String,
    val outfitId: String? = null,
    val wornDate: Long,
    val source: WearSource = WearSource.MANUAL,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.SYNCED,
)

/** 随机唯一 id，不用自增数字，以后多设备同步不会撞号。 */
object IdGenerator {
    fun newId(): String = UUID.randomUUID().toString()
}

/**
 * 字段约束。界面先拦一道，仓库入库前再拦一道，双重拦截。
 * 不合规抛 IllegalArgumentException，调用方转成用户能看懂的提示。
 */
object WardrobeValidation {
    const val MAX_NAME_LENGTH = 30
    const val MAX_TAGS = 3
    const val MAX_NOTE_LENGTH = 100
    const val MAX_AI_REASON_LENGTH = 30

    fun validateItem(item: WardrobeItem) {
        require(item.name.isNotBlank()) { "单品名称不能为空" }
        require(item.name.length <= MAX_NAME_LENGTH) { "单品名称最长 $MAX_NAME_LENGTH 字" }
        require(item.photoHash.isNotBlank()) { "单品必须有主图" }
        require(item.tags.size <= MAX_TAGS) { "标签最多 $MAX_TAGS 个" }
        require(item.tags.all { it.isNotBlank() && !it.contains(',') }) { "标签不能为空或含逗号" }
        require(item.tags.distinct().size == item.tags.size) { "标签不能重复" }
        require((item.note?.length ?: 0) <= MAX_NOTE_LENGTH) { "备注最长 $MAX_NOTE_LENGTH 字" }
        item.colorHex?.let {
            require(it.matches(Regex("#[0-9A-Fa-f]{6}"))) { "颜色色值格式应为 #RRGGBB" }
        }
        item.tagParams?.validate()
    }

    fun validateOutfit(outfit: Outfit) {
        require(outfit.name.isNotBlank()) { "搭配名称不能为空" }
        require(outfit.name.length <= MAX_NAME_LENGTH) { "搭配名称最长 $MAX_NAME_LENGTH 字" }
        require(outfit.itemIds.isNotEmpty()) { "搭配至少要有一件单品" }
        require(outfit.itemIds.all { it.isNotBlank() }) { "搭配单品 id 不能为空" }
        require(outfit.itemIds.distinct().size == outfit.itemIds.size) { "搭配单品不能重复" }
        require(outfit.lockedItemIds.all { it in outfit.itemIds }) { "锁定单品必须在搭配内" }
        require((outfit.aiReason?.length ?: 0) <= MAX_AI_REASON_LENGTH) {
            "AI 理由只给一句话，最长 $MAX_AI_REASON_LENGTH 字"
        }
    }

    fun validateWearRecord(record: WearRecord) {
        require(record.itemId.isNotBlank()) { "穿着记录必须关联单品" }
        require(record.wornDate > 0) { "穿着日期不合法" }
    }
}
