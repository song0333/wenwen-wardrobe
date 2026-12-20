package com.wenwen.wardrobe.ui.flowimport

import com.wenwen.wardrobe.domain.model.ItemTagParams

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
