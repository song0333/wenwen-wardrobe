package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.ui.tagparams.categoryLabel

/**
 * B 手动添加备选入口（Issue #299，父 #296）：拍或选一张照片，
 * 不走识别，直接进 A 一屏确认的空表单自己填。
 *
 * 手动件与识别件同库同推荐：它就是待确认队列里的一件
 * [PendingItem]，只是必填三项（品类含子品类、名称、季节）
 * 全空、没有任何预填，确认入库走同一条 confirmPending 写
 * Room，之后推荐、收藏、试穿与识别件完全同路。不做无照片
 * 手动件：没有照片哈希不许建件。不新增尺码、价格、品牌等
 * 收集字段，表单字段与 A 一屏完全一致。
 */

/**
 * 建一件手动空表单。照片必须先落盘拿到内容哈希，[photoHash]
 * 为空直接拒绝，不建无照片件。[extraPhotoHashes] 是识别失败
 * 件已有的角度图，封面复用多图口径：封面恰好一张且与
 * photoHash 一致，其余角度图去重后按序保留，朋友在待确认
 * 里点选角度图设封面走既有 setCoverPhoto。
 */
fun manualPendingItem(
    id: String,
    photoHash: String,
    photoPath: String? = null,
    extraPhotoHashes: List<String> = emptyList(),
): PendingItem {
    require(photoHash.isNotBlank()) { "手动添加必须先有一张照片" }
    val hashes = (listOf(photoHash) + extraPhotoHashes)
        .filter { it.isNotBlank() }
        .distinct()
    return PendingItem(
        id = id,
        name = "",
        aiLine = "手动添加，自己填三项",
        confidencePercent = 0,
        categoryLabel = "请选择品类",
        category = null,
        seasons = emptySet(),
        uncertainFields = emptySet(),
        photoHash = photoHash,
        photoPath = photoPath,
        lowConfidenceReason = null,
        isDemoRecognition = false,
        tagParams = ItemTagParams(),
        photos = hashes.mapIndexed { index, hash ->
            PendingPhoto(hash = hash, sortOrder = index, isCover = index == 0)
        },
    )
}

/** 手动添加去重结果：同一张照片不重复建件。 */
sealed interface ManualEnqueueResult {
    /** 新件已进待确认队列，[queue] 是落盘后的最新队列。 */
    data class Enqueued(
        val queue: List<PendingItem>,
        val item: PendingItem,
    ) : ManualEnqueueResult

    /** 同一张照片已在待确认队列（识别件或先前的手动件），打开那件继续填。 */
    data class AlreadyPending(
        val queue: List<PendingItem>,
        val existing: PendingItem,
    ) : ManualEnqueueResult

    /** 同一张照片已经在衣橱里，不再建第二件。 */
    data object AlreadyInWardrobe : ManualEnqueueResult
}

/**
 * 这张照片在队列里对应的件：封面或任一角度图哈希相同都算
 * 同一张照片，与待确认冲突派生（pendingConflictIds）同口径。
 */
fun pendingItemWithPhoto(
    queue: List<PendingItem>,
    photoHash: String,
): PendingItem? = queue.firstOrNull { item ->
    item.photoHash == photoHash || item.photos.any { it.hash == photoHash }
}

/**
 * 手动导入失败时能不能删相机缓存原图：新拍手动件失败删缓存
 * 换一张再试；识别失败件的来源是草稿唯一恢复源，导入再
 * 失败也必须保留，清出空间后还能重试，成功入队后才清理。
 */
fun shouldDeleteManualSourceOnFailure(failedShot: CapturedShot?): Boolean =
    failedShot == null

/**
 * 单品克隆进草稿（Issue #339）：详情更多菜单「复制一件」把原品
 * 预填成待确认草稿，朋友换照片、改名改色后确认入库成新单品，
 * 不直接在衣橱生成一模一样的一件。复制名称（加「（副本）」）、
 * 品类、季节、颜色、标签、结构化参数、备注、抠图与全部角度图
 * 哈希；不复制删除状态、穿着记录、喜欢与暂不参与推荐开关，
 * 那些是原品自己的状态，新件从干净状态开始。
 *
 * 草稿 [PendingItem.itemId] 必须为空：确认入库按新件派生独立 id，
 * 写原品 id 会变成纠正件更新原行。照片只带哈希与顺序，不带原
 * 照片行 id，入库生成新照片行，同哈希共享内容文件互不影响。
 * 原品已确认入库，参数的不确定标记与识别质量层清空，不让
 * 批量确认把克隆误判成请核对；朋友改过的 USER 来源保留。
 */
fun clonePendingItem(
    source: WardrobeItem,
    pendingId: String,
    photoPath: String? = null,
    coverEditedAt: Long = 0L,
): PendingItem {
    require(source.photoHash.isNotBlank()) { "这件还没有照片，不能复制" }
    require(source.deletedAt == null) { "这件已删除，不能复制" }
    val suffix = "（副本）"
    val name = source.name.trim()
        .take(WardrobeValidation.MAX_NAME_LENGTH - suffix.length) + suffix
    val subcategory = source.tagParams?.subcategory
        ?.takeIf { it.category == source.category }
    val label = if (subcategory != null) {
        "${categoryLabel(source.category)} · ${subcategory.label}"
    } else {
        categoryLabel(source.category)
    }
    // 角度图按原顺序带入，封面以原品 photoHash 为准归一；
    // 原品没有照片行时封面哈希兜底成单图。
    val alivePhotos = source.photos
        .filter { it.deletedAt == null && it.photoHash.isNotBlank() }
        .sortedBy { it.sortOrder }
        .distinctBy { it.photoHash }
    val photos = buildList {
        if (alivePhotos.none { it.photoHash == source.photoHash }) {
            add(PendingPhoto(hash = source.photoHash, sortOrder = 0, isCover = true))
        }
        alivePhotos.forEach { photo ->
            add(
                PendingPhoto(
                    hash = photo.photoHash,
                    sortOrder = size,
                    isCover = photo.photoHash == source.photoHash,
                    caption = photo.caption,
                    kind = photo.kind,
                ),
            )
        }
    }
    return PendingItem(
        id = pendingId,
        name = name,
        aiLine = "复制自「${source.name.trim()}」，换张照片或改一改就能入库",
        confidencePercent = 100,
        categoryLabel = label,
        category = source.category,
        seasons = source.seasons.toSet(),
        uncertainFields = emptySet(),
        photoHash = source.photoHash,
        photoPath = photoPath,
        lowConfidenceReason = null,
        isDemoRecognition = false,
        itemId = null,
        colorName = source.colorName,
        colorHex = source.colorHex,
        tags = source.tags
            .filter { it.isNotBlank() && !it.contains(',') }
            .distinct()
            .take(WardrobeValidation.MAX_TAGS),
        tagParams = source.tagParams?.copy(
            subcategory = subcategory,
            confidence = emptyMap(),
            uncertainFields = emptySet(),
            modelVersion = null,
            promptVersion = null,
            photoHash = source.photoHash,
            lastRecognizedAt = null,
        ),
        photos = photos,
        coverSource = ParamSource.USER,
        coverEditedAt = coverEditedAt,
        cloneOfItemId = source.id,
        note = source.note,
        cutoutHash = source.cutoutHash,
    )
}

/** 克隆草稿入队结果（Issue #339）：[queue] 是落盘后的最新队列。 */
data class CloneEnqueueResult(
    val queue: List<PendingItem>,
    val item: PendingItem,
)
