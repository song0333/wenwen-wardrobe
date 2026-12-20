package com.wenwen.wardrobe.ui.style

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.StyleTag as DomainStyleTag
import kotlin.math.roundToInt

/** 常见风格标签。只读展示真实衣橱里出现最多的风格，不可点选、不影响推荐。 */
data class StyleTag(val id: String, val label: String)

/**
 * 常见颜色。名称文字是真值；colorTier 只决定令牌色映射做色块近似，
 * 不直接画单品任意色值（仓库硬约束：颜色只引用方案色值表）。
 */
data class StyleColor(val name: String, val colorTier: Int)

/** 主要品类占比。percent 为该品类件数占全部未删除单品的百分比，0 到 100。 */
data class StyleCategory(val name: String, val percent: Int) {
    init {
        require(percent in 0..100) { "品类占比必须在 0 到 100 之间" }
    }

    /** 展示文案。真实存在但四舍五入为 0 的品类写小于 1%，不写 0%。 */
    val percentLabel: String get() = if (percent == 0) "<1%" else "$percent%"
}

/**
 * 我的风格页数据，全部由真实衣橱确定性统计得出，不编风格结论。
 * tags 或 colors 为空表示对应维度没有数据，界面整段不显示。
 */
data class StyleProfile(
    val tags: List<StyleTag>,
    val colors: List<StyleColor>,
    val categories: List<StyleCategory>,
    val summary: String,
)

/** 我的风格页状态互斥，判定在数据层，界面只负责显示。 */
sealed interface StyleUiState {
    data object Loading : StyleUiState

    /** 衣橱还没有未删除单品时显示还在了解你，不编造风格结论。 */
    data object Insufficient : StyleUiState

    data class Error(val message: String) : StyleUiState

    data class Content(val profile: StyleProfile) : StyleUiState
}

/**
 * 由真实单品列表推导风格页状态（Issue #308）。
 * items 为空引用表示本地库还没读完；读取失败但已有列表时用已有数据显示，
 * 只有没有列表且读取失败才进错误态。已删除单品一律不计。
 * 有一件未删除单品就展示真实统计，不设件数门槛，缺失维度整段隐藏。
 */
fun styleUiState(items: List<WardrobeItem>?, loadFailed: Boolean): StyleUiState {
    if (items == null) {
        return if (loadFailed) {
            StyleUiState.Error("本地衣橱没读出来，重新读取试试。")
        } else {
            StyleUiState.Loading
        }
    }
    val usable = items.filter { it.deletedAt == null }
    if (usable.isEmpty()) return StyleUiState.Insufficient
    return StyleUiState.Content(styleProfileOf(usable))
}

private fun styleProfileOf(items: List<WardrobeItem>): StyleProfile {
    val total = items.size

    // 品类：先按件数降序，并列按枚举固定序；百分比以全部未删除单品为分母
    // 四舍五入，只列前四，不为凑满 100 篡改数值。
    val categoryCounts = items.groupingBy { it.category }.eachCount()
    val rankedCategories = categoryCounts.entries.sortedWith(
        compareByDescending<Map.Entry<Category, Int>> { it.value }
            .thenBy { it.key.ordinal },
    )
    val categories = rankedCategories.take(4).map { (category, count) ->
        StyleCategory(category.styleLabel(), (count * 100.0 / total).roundToInt())
    }

    // 颜色：名称去空白后计数，空名不计；件数降序，并列按名称固定序。
    val colors = items
        .mapNotNull { it.colorName?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { it.key },
        )
        .take(5)
        .map { (name, _) -> StyleColor(name, colorTierOf(name)) }

    // 风格：只统计结构化风格标签，同一件重复只计一次；
    // 件数降序，并列按枚举固定序。
    val tags = items
        .flatMap { it.tagParams?.styleTags.orEmpty().distinct() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<DomainStyleTag, Int>> { it.value }
                .thenBy { it.key.ordinal },
        )
        .take(6)
        .map { (tag, _) -> StyleTag(tag.name, tag.label) }

    return StyleProfile(
        tags = tags,
        colors = colors,
        categories = categories,
        summary = styleSummary(total, rankedCategories, colors, tags),
    )
}

/** 确定性小结，只报可核对的数：总件数、占比最高品类、常见颜色与风格。 */
private fun styleSummary(
    total: Int,
    rankedCategories: List<Map.Entry<Category, Int>>,
    colors: List<StyleColor>,
    tags: List<StyleTag>,
): String {
    val topCount = rankedCategories.first().value
    val topNames = rankedCategories
        .takeWhile { it.value == topCount }
        .joinToString("、") { it.key.styleLabel() }
    val topPercent = (topCount * 100.0 / total).roundToInt()
    val text = StringBuilder("衣橱里共 $total 件，占比最高的是$topNames（$topPercent%）")
    if (colors.isNotEmpty()) {
        text.append("，颜色最多的是")
        text.append(colors.take(2).joinToString("、") { it.name })
    }
    if (tags.isNotEmpty()) {
        text.append("，风格最多的是")
        text.append(tags.take(2).joinToString("、") { it.label })
    }
    text.append("。")
    if (total < 6) text.append("件数还不多，录得越多越准。")
    return text.toString()
}

/** 颜色名到令牌档位的近似映射，名称文字才是真值。 */
private fun colorTierOf(name: String): Int = when {
    "黑" in name -> 3
    "粉" in name -> 4
    "灰" in name -> 2
    "白" in name -> 1
    else -> 0
}

private fun Category.styleLabel(): String = when (this) {
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.OUTERWEAR -> "外套"
    Category.SHOES -> "鞋"
    Category.BAG -> "包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER -> "其他"
}

/** 演示数据，只在 Preview 与截图测试显式注入，生产路径禁止使用。 */
val demoStyleProfile = StyleProfile(
    tags = listOf(
        StyleTag("gentle", "温柔"),
        StyleTag("commute", "通勤"),
        StyleTag("casual", "休闲"),
        StyleTag("minimal", "简约"),
        StyleTag("french", "法式"),
        StyleTag("sweet-cool", "甜酷"),
    ),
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
