package com.wenwen.wardrobe.ui.detail

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R

/**
 * 08 单品详情状态与纯逻辑。改状态立刻影响推荐范围（只有可穿进推荐），
 * 记录穿着同步次数与利用率，用它搭一套默认锁定本件，删除走更多菜单。
 * 利用率口径与 14 统计共用 domain 一处，演示数据先按次数分档，口径待定登记。
 */
enum class ItemStatus(val label: String) {
    WEARABLE("可穿"),
    WASHING("洗衣中"),
    STORED("已收纳"),
    REPAIR("待修补"),
}

data class ComboSuggestion(
    val label: String,
    @DrawableRes val imageResA: Int,
    @DrawableRes val imageResB: Int,
)

data class ItemDetailData(
    val id: String = "coat",
    val name: String = "羊绒大衣",
    val meta: String = "驼色 · M码 · 外套",
    /** 演示图资源。真实单品为 null：照片文件渲染未接线前显示占位文案，不拿演示图冒充。 */
    @DrawableRes val imageRes: Int? = R.drawable.demo_item_coat,
    val wearCount: Int = 12,
    val lastWornDaysAgo: Int? = 3,
    val storageLocation: String = "主卧衣柜",
    val status: ItemStatus = ItemStatus.WEARABLE,
    val liked: Boolean = false,
    val combos: List<ComboSuggestion> = listOf(
        ComboSuggestion("配直筒西裤", R.drawable.demo_item_coat, R.drawable.demo_item_trousers),
        ComboSuggestion("配半身长裙", R.drawable.demo_item_coat, R.drawable.demo_item_skirt),
    ),
) {
    /** 数据不足不显示假数字：没穿过显示暂无。 */
    val utilizationLabel: String
        get() = when {
            wearCount <= 0 -> "暂无"
            wearCount >= 10 -> "高"
            wearCount >= 4 -> "中"
            else -> "低"
        }
    val lastWornLabel: String
        get() = lastWornDaysAgo?.let { "$it 天前" } ?: "暂无"
}

class ItemDetailController(initial: ItemDetailData = ItemDetailData()) {
    var data: ItemDetailData = initial
        private set
    var deleted: Boolean = false
        private set

    /** 只有可穿进推荐范围，改状态立刻生效。 */
    val inRecommendRange: Boolean get() = !deleted && data.status == ItemStatus.WEARABLE

    fun setStatus(status: ItemStatus): String {
        data = data.copy(status = status)
        return if (status == ItemStatus.WEARABLE) {
            "已改为可穿，会进推荐"
        } else {
            "已改为${status.label}，不进推荐"
        }
    }

    fun toggleLiked(): Boolean {
        data = data.copy(liked = !data.liked)
        return data.liked
    }

    /** 记录穿着：次数加一、上次归零，利用率随次数同步。 */
    fun recordWear(): String {
        data = data.copy(wearCount = data.wearCount + 1, lastWornDaysAgo = 0)
        return "已记录穿着，共 ${data.wearCount} 次"
    }

    /** 用它搭一套：默认锁定本件。不可穿时先提示改状态。 */
    fun outfitLockId(): String? = if (inRecommendRange) data.id else null

    fun delete() {
        deleted = true
    }
}

sealed interface ItemDetailUiState {
    data object Loading : ItemDetailUiState
    data class Error(val message: String) : ItemDetailUiState
    data class Content(val data: ItemDetailData) : ItemDetailUiState
}
