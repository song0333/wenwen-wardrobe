package com.wenwen.wardrobe.coordination

import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic

/**
 * B3 试穿入口协调（Issue #563，契约四）。
 *
 * 只做入口选套合并与通知深链落点判定：输入是宿主传入的不可变
 * 快照，输出是打开哪套、重组哪套、等待数据还是回搭配页。Room
 * 查询、手动队列读取、TodayOutfit 组装、埋点与导航执行仍在宿主，
 * 协调器不持有状态，避免与宿主选定套形成双真源。
 */
object TryOnEntryCoordinator {

    /** 已保存搭配快照：只带判定需要的字段。 */
    data class SavedOutfitSnapshot(
        val id: String,
        val itemIds: List<String>,
        val deleted: Boolean,
        val tryOnPhotoHash: String?,
        val isFavorite: Boolean,
        val isLiked: Boolean,
    )

    /** 入口选套合并结果：宿主据此组装选定套。 */
    sealed interface EntryMerge {
        /** 没有匹配的已保存搭配，原样使用选定套。 */
        data object KeepSelected : EntryMerge

        /**
         * 匹配到已保存搭配：试穿图哈希只补空缺，收藏与喜欢
         * 标记以保存行为准，其余字段保留选定套自身值。
         */
        data class MergeSaved(
            val tryOnPhotoHash: String?,
            val isFavorite: Boolean,
            val isLiked: Boolean,
        ) : EntryMerge
    }

    /**
     * openTryOn 选套合并：按 id 或单品集合相同找未删除的已保存
     * 搭配；已保存列表未到达（null）时不合并，原样使用选定套。
     */
    fun mergeEntrySelection(
        selectedOutfitId: String,
        selectedItemIds: List<String>,
        selectedTryOnPhotoHash: String?,
        savedOutfits: List<SavedOutfitSnapshot>?,
    ): EntryMerge {
        val saved = savedOutfits?.firstOrNull {
            !it.deleted && (
                it.id == selectedOutfitId ||
                    it.itemIds.toSet() == selectedItemIds.toSet()
                )
        } ?: return EntryMerge.KeepSelected
        return EntryMerge.MergeSaved(
            tryOnPhotoHash = selectedTryOnPhotoHash
                ?: saved.tryOnPhotoHash?.takeIf { it.isNotBlank() },
            isFavorite = saved.isFavorite,
            isLiked = saved.isLiked,
        )
    }

    /** 通知深链落点判定结果。 */
    sealed interface DeepLinkDecision {
        /** Room 数据未齐，继续等待，不清待解析请求。 */
        data object WaitForData : DeepLinkDecision

        /** 打开已保存搭配组装的上身页。 */
        data class OpenSaved(val outfitId: String) : DeepLinkDecision

        /** 按手动请求单品重组一套打开。 */
        data class Reconstruct(
            val outfitId: String,
            val itemIds: List<String>,
        ) : DeepLinkDecision

        /** 得不到对应套，回搭配页，不造演示套。 */
        data object FallbackToMatch : DeepLinkDecision
    }

    /**
     * 通知深链解析判定。数据未齐先等待；目标搭配 id 取请求自带
     * 值，缺失用手动请求的；已保存搭配按 id 或手动请求单品集合
     * 匹配，只认未删除行；匹配不到时仅当无已保存行且无已删除行
     * 占位、且手动请求单品至少一件仍在衣橱，才重组；其余回搭配。
     */
    fun resolveDeepLink(
        outfitsReady: Boolean,
        itemsReady: Boolean,
        pendingOutfitId: String?,
        manualOutfitId: String?,
        manualItemIds: List<String>?,
        savedOutfits: List<SavedOutfitSnapshot>,
        availableItemIds: Set<String>,
    ): DeepLinkDecision {
        if (!outfitsReady || !itemsReady) {
            return DeepLinkDecision.WaitForData
        }
        val outfitId = pendingOutfitId ?: manualOutfitId
        val saved = savedOutfits.firstOrNull {
            !it.deleted && (
                it.id == outfitId ||
                    (manualItemIds != null &&
                        it.itemIds.toSet() == manualItemIds.toSet())
                )
        }
        if (saved != null) return DeepLinkDecision.OpenSaved(saved.id)
        val deletedOutfitExists = savedOutfits.any {
            it.id == outfitId && it.deleted
        }
        val canReconstruct = manualOutfitId != null &&
            manualItemIds != null &&
            TryOnCompletionLogic.shouldReconstructOutfit(
                savedOutfitExists = false,
                deletedOutfitExists = deletedOutfitExists,
            ) &&
            manualItemIds.any { it in availableItemIds }
        return if (canReconstruct) {
            DeepLinkDecision.Reconstruct(
                outfitId = manualOutfitId,
                itemIds = manualItemIds,
            )
        } else {
            DeepLinkDecision.FallbackToMatch
        }
    }

    /**
     * 回页清理判定：离开试穿相关四页清掉选定套，与 reducer 的
     * RouteChanged 事件同一口径，宿主二选一接线不重复判定。
     */
    fun shouldClearSelection(routeName: String): Boolean =
        AppReducer.reduce(
            AppState(),
            AppEvent.RouteChanged(routeName),
        ).effects.contains(AppEffect.ClearTryOnSelection)
}
