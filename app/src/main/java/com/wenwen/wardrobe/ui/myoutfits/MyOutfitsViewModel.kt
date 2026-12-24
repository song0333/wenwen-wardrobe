package com.wenwen.wardrobe.ui.myoutfits

import androidx.annotation.DrawableRes
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import com.wenwen.wardrobe.ui.favorites.FavoritesUiState
import com.wenwen.wardrobe.ui.likes.LikesUiState
import com.wenwen.wardrobe.ui.navigation.SavedOutfitSegment

/** 统一卡数据：收藏与喜欢映射到同一形态，数据双列表不合并（Issue #294）。 */
data class SavedOutfitCardData(
    val id: String,
    val name: String,
    val dateLabel: String?,
    val coverPhotoHash: String?,
    @DrawableRes val coverImageRes: Int?,
    val items: List<FavoriteItemThumb>,
    val hasMissingItem: Boolean,
)

/**
 * 心动搭配页双分段状态持有类（Issue #347）。
 *
 * 口径与已落地 #343/#345 一致：普通状态持有类加 mutableStateOf，
 * 不继承 AndroidX ViewModel、不引入 StateFlow/viewModelScope/
 * SavedStateHandle，仍由 MyOutfitsScreen 无 key remember 持有，
 * 离页销毁、配置变更重建，与拆分前逐一等价。
 *
 * segment 留导航条目（可保存恢复、入口直达、切段不压栈），不建
 * 第二真源；Room 数据、撤销数据与计时、移除/撤销/试穿落库留
 * 宿主 WenwenApp，本类不复制快照。派生方法每轮用宿主最新参数
 * 现算，不缓存。双网格状态原为 Screen 内无 key remember 的
 * LazyStaggeredGridState（无 saveable 恢复），迁入本类构造时
 * 创建，收藏与喜欢各自滚动、切段不重置，与拆分前一致。
 * remove/tryOn/onUndo 回调分发留 Screen 即时选当前回调，
 * 不存 lambda 防捕获过期。
 */
class MyOutfitsViewModel {

    /** 双分段各自保留滚动位置，切分段不串（Issue #294）。 */
    val favoritesGridState = LazyStaggeredGridState()
    val likesGridState = LazyStaggeredGridState()

    fun gridStateFor(segment: SavedOutfitSegment): LazyStaggeredGridState =
        when (segment) {
            SavedOutfitSegment.Favorites -> favoritesGridState
            SavedOutfitSegment.Likes -> likesGridState
        }

    /** 收藏套数：内容取条数、空为 0、加载与错误未知为 null。 */
    fun favoriteCount(favoritesState: FavoritesUiState): Int? =
        when (favoritesState) {
            is FavoritesUiState.Content -> favoritesState.entries.size
            FavoritesUiState.Empty -> 0
            else -> null
        }

    /** 喜欢套数：口径与收藏一致，两侧独立判定。 */
    fun likeCount(likesState: LikesUiState): Int? =
        when (likesState) {
            is LikesUiState.Content -> likesState.entries.size
            LikesUiState.Empty -> 0
            else -> null
        }

    /** 副标题：双套数都已知才报数，任一未知回退固定文案。 */
    fun subtitle(favoriteCount: Int?, likeCount: Int?): String =
        if (favoriteCount != null && likeCount != null) {
            "收藏 $favoriteCount 套 · 喜欢 $likeCount 套"
        } else {
            "收藏存好以后穿 · 喜欢是口味信号"
        }

    /**
     * 当前分段卡片：双列表分别映射不合并，非内容态为空列表。
     * 喜欢日期空白转 null，收藏日期原样保留。
     */
    fun cards(
        segment: SavedOutfitSegment,
        favoritesState: FavoritesUiState,
        likesState: LikesUiState,
    ): List<SavedOutfitCardData> = when (segment) {
        SavedOutfitSegment.Favorites ->
            (favoritesState as? FavoritesUiState.Content)?.entries.orEmpty()
                .map { entry ->
                    SavedOutfitCardData(
                        id = entry.id,
                        name = entry.name,
                        dateLabel = entry.dateLabel,
                        coverPhotoHash = entry.coverPhotoHash,
                        coverImageRes = entry.coverImageRes,
                        items = entry.items,
                        hasMissingItem = entry.hasMissingItem,
                    )
                }
        SavedOutfitSegment.Likes ->
            (likesState as? LikesUiState.Content)?.entries.orEmpty()
                .map { entry ->
                    SavedOutfitCardData(
                        id = entry.outfitId,
                        name = entry.name,
                        dateLabel = entry.dateLabel.takeIf { it.isNotBlank() },
                        coverPhotoHash = entry.photoHash,
                        coverImageRes = entry.imageRes,
                        items = entry.items,
                        hasMissingItem = entry.hasMissingItem,
                    )
                }
    }

    /** 当前分段移除提示，宿主两份提示不串段。 */
    fun removeNoticeFor(
        segment: SavedOutfitSegment,
        favoriteRemoveNotice: String?,
        likeRemoveNotice: String?,
    ): String? = when (segment) {
        SavedOutfitSegment.Favorites -> favoriteRemoveNotice
        SavedOutfitSegment.Likes -> likeRemoveNotice
    }

    /** 当前分段撤销提示，撤销数据与计时仍归宿主。 */
    fun undoNoticeFor(
        segment: SavedOutfitSegment,
        favoriteUndoNotice: String?,
        likeUndoNotice: String?,
    ): String? = when (segment) {
        SavedOutfitSegment.Favorites -> favoriteUndoNotice
        SavedOutfitSegment.Likes -> likeUndoNotice
    }

    /** 当前分段移除中集合，只禁用本段对应卡。 */
    fun removingIdsFor(
        segment: SavedOutfitSegment,
        removingFavoriteIds: Set<String>,
        removingLikeIds: Set<String>,
    ): Set<String> = when (segment) {
        SavedOutfitSegment.Favorites -> removingFavoriteIds
        SavedOutfitSegment.Likes -> removingLikeIds
    }
}

/**
 * 详情/预览浮层状态持有类（Issue #347）。
 *
 * 按拆分前的 remember key 独立持有（仿 #346）：Screen 以
 * remember(segment) 持有本类，切段新建、切回不复活、离页销毁，
 * 与拆分前 remember(segment) 的 overlayId/overlayShowsItems
 * 重置语义逐字一致，不用 effect 延迟清理。
 */
class MyOutfitsOverlayViewModel {

    var overlayId by mutableStateOf<String?>(null)
        private set

    var overlayShowsItems by mutableStateOf(false)
        private set

    /** 点卡详情：先置带单品条，再置 id，写入顺序与拆分前一致。 */
    fun openDetail(cardId: String) {
        overlayShowsItems = true
        overlayId = cardId
    }

    /** 长按预览：先置无单品条，再置 id，写入顺序与拆分前一致。 */
    fun openPreview(cardId: String) {
        overlayShowsItems = false
        overlayId = cardId
    }

    /** 关浮层只清 id 不清 showsItems，与拆分前置 overlayId=null 一致。 */
    fun dismiss() {
        overlayId = null
    }

    /** 当前浮层卡：按 id 取首个匹配，卡已消失或未打开为 null。 */
    fun overlayCard(cards: List<SavedOutfitCardData>): SavedOutfitCardData? =
        cards.firstOrNull { it.id == overlayId }
}
