package com.wenwen.wardrobe.data.tryon

import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind

/**
 * 试穿用图选图口径（Issue #272，父 #268）：封面图必带，有细节图或
 * 上身图时一并带上并标注角度，帮助生成认清材质与穿着效果。
 * 每件至多补一张角度图，避免一件多图挤掉其他单品的封面；
 * 全局超限时全部封面优先，角度图按单品顺序补位，截断如实返回
 * 供界面明示。队列热点串行：本文件只定 App 侧选图，不改
 * workers/ 契约字段，与 PR #276 的 DO+KV 存储互不重叠。
 */
object TryOnPhotoSelection {

    /** 一张入选试穿图：哈希、所属单品名、角度标注、是否封面。 */
    data class Pick(
        val itemId: String,
        val itemName: String,
        val photoHash: String,
        val isCover: Boolean,
        /** 角度标注：caption 优先，其次种类中文名，封面标「封面」。 */
        val label: String,
    )

    data class Result(
        val picks: List<Pick>,
        /** 因全局上限没带上的角度图张数，大于 0 时界面须明示。 */
        val droppedDetailCount: Int,
        /** 封面本身超上限没带上的张数，大于 0 时界面须明示。 */
        val droppedCoverCount: Int = 0,
    )

    /**
     * 按单品顺序选图。items 为 (单品 id, 单品名, 封面哈希, 照片组)；
     * 照片组为空或读不到时只带封面哈希，不编造角度图。
     * maxItemPhotos 为单品图总上限（半自动队列含人物照共 6 张，
     * 单品图至多 5 张；手动分享传 Int.MAX_VALUE 不截断）。
     */
    fun select(
        items: List<ItemInput>,
        maxItemPhotos: Int,
    ): Result {
        val covers = mutableListOf<Pick>()
        val details = mutableListOf<Pick>()
        items.forEach { item ->
            val alive = item.photos.filter { it.deletedAt == null }
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            val coverHash = alive.firstOrNull { it.isCover }?.photoHash
                ?: item.coverHash?.takeIf { it.isNotBlank() }
            if (coverHash != null) {
                val coverRow = alive.firstOrNull { it.photoHash == coverHash }
                covers += Pick(
                    itemId = item.itemId,
                    itemName = item.itemName,
                    photoHash = coverHash,
                    isCover = true,
                    label = coverRow?.caption?.takeIf { it.isNotBlank() }
                        ?.let { "封面·$it" } ?: "封面",
                )
            }
            val detail = alive
                .filter { it.photoHash != coverHash && !it.isCover }
                .minWithOrNull(
                    compareBy(
                        { kindRank(it.kind) },
                        { it.sortOrder },
                        { it.id },
                    ),
                )
                ?.takeIf { it.kind == PhotoKind.DETAIL || it.kind == PhotoKind.WORN }
            if (detail != null) {
                details += Pick(
                    itemId = item.itemId,
                    itemName = item.itemName,
                    photoHash = detail.photoHash,
                    isCover = false,
                    label = detail.caption?.takeIf { it.isNotBlank() }
                        ?: kindLabel(detail.kind),
                )
            }
        }
        val keptCovers = covers.take(maxItemPhotos.coerceAtLeast(0))
        val room = (maxItemPhotos - keptCovers.size).coerceAtLeast(0)
        val keptDetails = details.take(room)
        return Result(
            picks = keptCovers + keptDetails,
            droppedDetailCount = details.size - keptDetails.size,
            droppedCoverCount = covers.size - keptCovers.size,
        )
    }

    data class ItemInput(
        val itemId: String,
        val itemName: String,
        val coverHash: String?,
        val photos: List<ItemPhoto> = emptyList(),
    )

    private fun kindRank(kind: PhotoKind): Int = when (kind) {
        PhotoKind.DETAIL -> 0
        PhotoKind.WORN -> 1
        PhotoKind.FLAT -> 2
        PhotoKind.UNKNOWN -> 3
    }

    private fun kindLabel(kind: PhotoKind): String = when (kind) {
        PhotoKind.DETAIL -> "细节图"
        PhotoKind.WORN -> "上身图"
        PhotoKind.FLAT -> "平面图"
        PhotoKind.UNKNOWN -> "角度图"
    }
}
