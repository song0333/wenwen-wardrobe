package com.wenwen.wardrobe.ui.detail

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.ItemPhoto

/**
 * 08 单品详情状态与纯逻辑。只留照片、品类颜色等基本标签和编辑入口；
 * 上次穿、穿过几次、利用率、存放位置、状态已随减法删除（Issue #132），
 * 记录穿着只作后台信号，不展示数字。用它搭一套默认锁定本件，删除走更多菜单。
 */
/**
 * 常搭组合一张卡。演示卡带演示图；真实卡来自已保存搭配（Issue #239），
 * 带搭配 id、收藏/喜欢标记和同套其他单品的真实照片哈希，
 * 点击按标记进收藏或喜欢页，不编造组合。
 */
data class ComboSuggestion(
    val label: String,
    @DrawableRes val imageResA: Int? = null,
    @DrawableRes val imageResB: Int? = null,
    val outfitId: String? = null,
    val photoHashA: String? = null,
    val photoHashB: String? = null,
    val isFavorite: Boolean = false,
    val isLiked: Boolean = false,
)

/** 详情表格一行：只放已保存字段，没填的不生成行（方案 A，Issue #239）。 */
data class DetailField(val label: String, val value: String)

data class ItemDetailData(
    val id: String = "coat",
    val name: String = "羊绒大衣",
    val meta: String = "驼色 · 外套",
    /** 核心表格：品类/子品类/颜色/季节/版型/图案，已保存才有行。 */
    val coreFields: List<DetailField> = listOf(
        DetailField("品类", "外套"),
        DetailField("颜色", "驼色"),
    ),
    /** 更多参数（折叠）：长度/腰线/材质外观/保暖/风格/场合等已保存字段。 */
    val moreFields: List<DetailField> = emptyList(),
    /** 演示图资源。真实单品为 null，不拿演示图冒充。 */
    @DrawableRes val imageRes: Int? = R.drawable.demo_item_coat,
    /** 真实照片哈希（Issue #239）：大图按哈希解码真照片，缺图诚实占位。 */
    val photoHash: String? = null,
    /**
     * 全部角度图按 sortOrder 排序（Issue #270）。为空或一张时详情走
     * 单图版式不显轮播控件；多图才显轮播、页码与缩略图条。
     */
    val photos: List<ItemPhoto> = emptyList(),
    val liked: Boolean = false,
    /** 备注原文（Issue #651）：类别页介绍页作介绍正文，无备注不占位。 */
    val note: String? = null,
    /** 标签原文（Issue #651）：类别页介绍页显标签，点按进编辑。 */
    val tags: List<String> = emptyList(),
    /** 暂不参与推荐（Issue #342）：详情开关，切换即回写持久化。 */
    val excludeFromRecommendation: Boolean = false,
    val combos: List<ComboSuggestion> = listOf(
        ComboSuggestion("配直筒西裤", R.drawable.demo_item_coat, R.drawable.demo_item_trousers),
        ComboSuggestion("配半身长裙", R.drawable.demo_item_coat, R.drawable.demo_item_skirt),
    ),
)

class ItemDetailController(initial: ItemDetailData = ItemDetailData()) {
    var data: ItemDetailData = initial
        private set
    var deleted: Boolean = false
        private set

    fun toggleLiked(): Boolean {
        data = data.copy(liked = !data.liked)
        return data.liked
    }

    /** 暂不参与推荐开关（Issue #342）。 */
    fun toggleExcludeFromRecommendation(): Boolean {
        data = data.copy(
            excludeFromRecommendation = !data.excludeFromRecommendation,
        )
        return data.excludeFromRecommendation
    }

    /** 记录穿着：只写后台信号，不展示次数。 */
    fun recordWear(): String = "已记录穿着"

    /** 用它搭一套：默认锁定本件。已删除时不给锁定 id。 */
    fun outfitLockId(): String? = if (deleted) null else data.id

    fun delete() {
        deleted = true
    }

    /** 撤销删除（信任批 P0-7）：与编辑页撤销删除同义，恢复后可再锁定搭配。 */
    fun undoDelete() {
        deleted = false
    }
}

/**
 * 详情删照片的宿主结果（信任批 P0-7）：删成功才有值，失败为 null。
 * promotedCoverId 是删封面后自动递补的新封面 id，非封面删除为 null；
 * 撤销时只有当前封面仍是这张递补封面，才把封面身份还给恢复的照片，
 * 不覆盖用户删除后自己改选的封面。
 */
data class DetailPhotoRemoval(val promotedCoverId: String?)

/**
 * 详情加载中先显的大图信息（Issue #390）：宿主已知单品时传入，
 * 加载态先按大图几何显同哈希列表档缓存图接住衣橱网格飞来的
 * 共享转场，内容到达后同几何换高清图。只在衣橱来源传入，
 * 其他来源加载态维持原样只有提示卡。
 */
data class LoadingSharedHero(
    val itemId: String,
    val name: String,
    val photoHash: String?,
)

sealed interface ItemDetailUiState {
    data object Loading : ItemDetailUiState
    data class Error(val message: String) : ItemDetailUiState
    data class Content(val data: ItemDetailData) : ItemDetailUiState
}
