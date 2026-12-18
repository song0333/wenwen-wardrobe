package com.wenwen.wardrobe.ui.detail

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R

/**
 * 08 单品详情状态与纯逻辑。只留照片、品类颜色等基本标签和编辑入口；
 * 上次穿、穿过几次、利用率、存放位置、状态已随减法删除（Issue #132），
 * 记录穿着只作后台信号，不展示数字。用它搭一套默认锁定本件，删除走更多菜单。
 */
data class ComboSuggestion(
    val label: String,
    @DrawableRes val imageResA: Int,
    @DrawableRes val imageResB: Int,
)

data class ItemDetailData(
    val id: String = "coat",
    val name: String = "羊绒大衣",
    val meta: String = "驼色 · 外套",
    /** 演示图资源。真实单品为 null：照片文件渲染未接线前显示占位文案，不拿演示图冒充。 */
    @DrawableRes val imageRes: Int? = R.drawable.demo_item_coat,
    val liked: Boolean = false,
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

    /** 记录穿着：只写后台信号，不展示次数。 */
    fun recordWear(): String = "已记录穿着"

    /** 用它搭一套：默认锁定本件。已删除时不给锁定 id。 */
    fun outfitLockId(): String? = if (deleted) null else data.id

    fun delete() {
        deleted = true
    }
}

sealed interface ItemDetailUiState {
    data object Loading : ItemDetailUiState
    data class Error(val message: String) : ItemDetailUiState
    data class Content(val data: ItemDetailData) : ItemDetailUiState
}
