package com.wenwen.wardrobe.ui.style

/** 风格标签。选中带勾选图标和文字状态，不只靠颜色区分。 */
data class StyleTag(val id: String, val label: String)

/** 常穿颜色。色块带名称文字，colorTier 只决定令牌色映射，不写死色值。 */
data class StyleColor(val name: String, val colorTier: Int)

/** 常穿品类占比。percent 为 0 到 100，条长与百分比一致。 */
data class StyleCategory(val name: String, val percent: Int) {
    init {
        require(percent in 0..100) { "品类占比必须在 0 到 100 之间" }
    }
}

/** 我的风格页数据。标签多选立刻影响后续推荐，总结只给一句话。 */
data class StyleProfile(
    val tags: List<StyleTag>,
    val selectedTagIds: Set<String>,
    val colors: List<StyleColor>,
    val categories: List<StyleCategory>,
    val summary: String,
)

/** 我的风格页状态互斥，判定在数据层，界面只负责显示。 */
sealed interface StyleUiState {
    data object Loading : StyleUiState

    /** 数据不足显示还在了解你，不编造风格结论。 */
    data object Insufficient : StyleUiState

    data class Error(val message: String) : StyleUiState

    data class Content(val profile: StyleProfile) : StyleUiState
}

/**
 * 风格标签多选状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：标签可多选，再点一次取消；未知标签不改变状态；
 * 选中集合立刻对外可见，后续推荐直接读它，不等保存按钮。
 */
class StyleController(initialSelected: Set<String>, private val knownTagIds: Set<String>) {
    var selectedTagIds: Set<String> = initialSelected intersect knownTagIds
        private set

    fun isSelected(tagId: String): Boolean = tagId in selectedTagIds

    /** 切换一个标签。成功返回 true，未知标签返回 false 且不改变状态。 */
    fun toggle(tagId: String): Boolean {
        if (tagId !in knownTagIds) return false
        selectedTagIds = if (tagId in selectedTagIds) {
            selectedTagIds - tagId
        } else {
            selectedTagIds + tagId
        }
        return true
    }
}

/** 演示数据，页面带演示口径使用。真数据接线后删除，界面零改动。 */
val demoStyleProfile = StyleProfile(
    tags = listOf(
        StyleTag("gentle", "温柔"),
        StyleTag("commute", "通勤"),
        StyleTag("casual", "休闲"),
        StyleTag("minimal", "简约"),
        StyleTag("french", "法式"),
        StyleTag("sweet-cool", "甜酷"),
    ),
    selectedTagIds = setOf("gentle", "commute"),
    colors = listOf(
        StyleColor("奶白", colorTier = 1),
        StyleColor("驼色", colorTier = 0),
        StyleColor("浅灰", colorTier = 2),
        StyleColor("蜜桃粉", colorTier = 4),
        StyleColor("黑色", colorTier = 3),
    ),
    categories = listOf(
        StyleCategory("针织", 86),
        StyleCategory("大衣", 72),
        StyleCategory("西裤", 64),
        StyleCategory("连衣裙", 48),
    ),
    summary = "你偏爱低饱和的温柔通勤风，驼色和奶白最衬你。",
)
