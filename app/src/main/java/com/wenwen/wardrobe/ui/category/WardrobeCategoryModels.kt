/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.wenwen.wardrobe.ui.category

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.wardrobe.WardrobeFilter

/**
 * 衣橱类别二级页 A2 类别（Issue #651，用户 2026-12-27 定版）：
 * 全部、外套、上衣、下装、鞋、包、配饰固定顺序；连衣裙归下装，
 * 其他归配饰，鞋与包分开。类别行、筛选抽屉品类胶囊与二级页
 * 共用这一份映射，不再维护第二套类别口径。
 */
enum class WardrobeCategory(
    val label: String,
    val categories: Set<Category>?,
    /** 与筛选枚举的对应：点类别行进二级页，筛选抽屉点品类即时筛。 */
    val filter: WardrobeFilter,
) {
    ALL("全部", null, WardrobeFilter.ALL),
    OUTERWEAR("外套", setOf(Category.OUTERWEAR), WardrobeFilter.OUTERWEAR),
    TOP("上衣", setOf(Category.TOP), WardrobeFilter.TOP),
    BOTTOM("下装", setOf(Category.BOTTOM, Category.DRESS), WardrobeFilter.BOTTOM),
    SHOES("鞋", setOf(Category.SHOES), WardrobeFilter.SHOES),
    BAG("包", setOf(Category.BAG), WardrobeFilter.BAG),
    ACCESSORY(
        "配饰",
        setOf(Category.ACCESSORY, Category.OTHER),
        WardrobeFilter.ACCESSORY,
    ),
    ;

    fun contains(category: Category): Boolean =
        categories == null || category in categories

    companion object {
        /** 单品所属 A2 类别：瀑布流点单品进所属类别页定位。 */
        fun of(category: Category): WardrobeCategory =
            entries.first { it != ALL && it.contains(category) }

        /** 导航参数恢复：未知 key 回全部，不猜不崩。 */
        fun fromKey(key: String?): WardrobeCategory =
            entries.firstOrNull { it.name == key } ?: ALL
    }
}

/** 按 A2 类别统计件数：一次分组，全量口径，不随搜索与筛选变化。 */
fun wardrobeCategoryCounts(
    categories: List<Category>,
): Map<WardrobeCategory, Int> {
    val counts = WardrobeCategory.entries.associateWith { 0 }.toMutableMap()
    categories.forEach { category ->
        counts[WardrobeCategory.ALL] = counts.getValue(WardrobeCategory.ALL) + 1
        val owner = WardrobeCategory.of(category)
        counts[owner] = counts.getValue(owner) + 1
    }
    return counts
}

/**
 * 大图翻页页数：本件照片页加最后一页介绍页。单图或无照片组时
 * 封面一页加介绍页共 2 页；照片组为空按封面一页算，不显假照片。
 */
fun categoryPagerPageCount(photoCount: Int): Int =
    photoCount.coerceAtLeast(1) + 1

/** 介绍页下标：恒为最后一页。 */
fun categoryIntroPageIndex(photoCount: Int): Int =
    categoryPagerPageCount(photoCount) - 1

/**
 * 删当前件后的落位：优先原索引的后一件（删除后顶上来的那件），
 * 删的是末件则落前一件，删空返回 null 进空态。
 */
fun categoryDeleteLandingId(
    idsBeforeDelete: List<String>,
    deletedId: String,
): String? {
    val index = idsBeforeDelete.indexOf(deletedId)
    if (index < 0) return idsBeforeDelete.firstOrNull()
    val remaining = idsBeforeDelete.filterNot { it == deletedId }
    if (remaining.isEmpty()) return null
    return remaining.getOrNull(index) ?: remaining.last()
}

/**
 * 当前选中件解析：选中 id 还在列表里就停它；不在（被删、改类别）
 * 落定位 id；再不在落第一件；空列表返回 null。
 */
fun categorySelectedId(
    ids: List<String>,
    selectedId: String?,
    focusId: String?,
): String? = when {
    selectedId != null && selectedId in ids -> selectedId
    focusId != null && focusId in ids -> focusId
    else -> ids.firstOrNull()
}
