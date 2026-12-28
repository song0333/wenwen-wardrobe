/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * 搜索胶囊位置驱动收起、矩形插值飞行、松手吸附机制移植自
 * fluxdo（Lingyan000/fluxdo，GPL-3.0）源文件
 * lib/pages/topics_page.dart、lib/widgets/common/search_capsule.dart、
 * lib/utils/motion_springs.dart，参数与判定口径与原文件一致；
 * 真输入框规则与 Compose 绘制层为本项目自写。来源登记见仓库根
 * THIRD-PARTY-NOTICES。
 */
package com.wenwen.wardrobe.ui.wardrobe

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.tagparams.categoryLabel
import com.wenwen.wardrobe.ui.today.GarmentKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 衣橱页分类筛选。顺序和文案对 A2 定版（Issue #651）：全部、
 * 外套、上衣、下装、鞋、包、配饰，鞋与包分开，裙装归下装，
 * 其余归配饰；与类别二级页 WardrobeCategory 同一份映射。
 * 旧保存态里的 SHOES_BAG 已无对应枚举，恢复时丢该项回全部。
 */
enum class WardrobeFilter(val label: String, val categories: Set<Category>?) {
    ALL("全部", null),
    OUTERWEAR("外套", setOf(Category.OUTERWEAR)),
    TOP("上衣", setOf(Category.TOP)),
    BOTTOM("下装", setOf(Category.BOTTOM, Category.DRESS)),
    SHOES("鞋", setOf(Category.SHOES)),
    BAG("包", setOf(Category.BAG)),
    ACCESSORY("配饰", setOf(Category.ACCESSORY, Category.OTHER)),
}

/** 季节短标签，网格小字和搜索口径共用。 */
fun seasonShortLabel(season: Season): String = when (season) {
    Season.SPRING -> "春"
    Season.SUMMER -> "夏"
    Season.AUTUMN -> "秋"
    Season.WINTER -> "冬"
    Season.ALL_SEASON -> "四季"
}

/**
 * 衣橱网格排序（Issue #236）。会话内选择，不进保存态：
 * 默认保持录入顺序，其余按名称、品类稳定排序。
 */
enum class WardrobeSort(val label: String) {
    RECENT("最近录入"),
    NAME("按名称"),
    CATEGORY("按品类"),
}

/** 衣橱页单品展示模型。生产条目由 Room 单品映射，照片走 photoHash；imageRes 只给演示数据。 */
data class WardrobeEntry(
    val id: String,
    val name: String,
    val colorName: String,
    val category: Category,
    val tags: List<String> = emptyList(),
    val kind: GarmentKind,
    /** 图示配色档位，和今日页一致：0 驼色、1 浅色、2 灰色、3 深色、4 蜜桃粉。 */
    val colorTier: Int = 0,
    @DrawableRes val imageRes: Int? = null,
    /** 真实照片内容哈希，宿主按 LIST 档解析文件；演示条目为空。 */
    val photoHash: String? = null,
    val seasons: Set<Season> = emptySet(),
    /** 结构化参数（Issue #144），筛选按参数匹配；旧单品为空。 */
    val tagParams: ItemTagParams? = null,
    /** 照片张数（Issue #270）：大于 1 时卡片右下显张数角标，单图不显。 */
    val photoCount: Int = 1,
) {
    /**
     * 品类·季节·颜色摘要。瀑布流卡片只留图加短名（Issue #522），
     * 本摘要只在长按预览里显示；季节或颜色为空就不写该段。
     */
    val detail: String
        get() = listOf(
            categoryLabel(category),
            seasons.sortedBy { it.ordinal }
                .joinToString("/") { seasonShortLabel(it) }
                .takeIf { it.isNotEmpty() },
            colorName.takeIf { it.isNotBlank() },
        ).filterNotNull().joinToString(" · ")
}

/**
 * 瀑布流卡片图宽高比（Issue #522）：按品类定高错落，长款更长、
 * 鞋包接近方图；只由品类与衣长决定，不随照片加载或筛选变化，
 * 滚动时卡片高度不跳。照片居中裁切，详情看全图。
 */
fun wardrobeWaterfallAspectRatio(entry: WardrobeEntry): Float {
    val base = when (entry.category) {
        Category.DRESS -> 0.68f
        Category.OUTERWEAR -> 0.72f
        Category.BOTTOM -> 0.78f
        Category.TOP -> 0.88f
        Category.SHOES -> 1.05f
        Category.BAG -> 0.95f
        Category.ACCESSORY -> 1.00f
        Category.OTHER -> 0.85f
    }
    val lengthAdjust = when (entry.tagParams?.length) {
        GarmentLength.LONG, GarmentLength.ANKLE -> -0.08f
        GarmentLength.MIDI, GarmentLength.KNEE -> -0.04f
        GarmentLength.SHORT, GarmentLength.MINI -> 0.10f
        else -> 0f
    }
    return (base + lengthAdjust).coerceIn(0.60f, 1.15f)
}

/** 衣橱页四种状态互斥，判定在数据层，界面只负责显示。 */
sealed interface WardrobeUiState {
    data object Loading : WardrobeUiState

    /** 衣橱里一件衣服都没有，引导去录入。 */
    data object Empty : WardrobeUiState

    /** 读取失败。文案说日常话，界面给重试入口，不静默删数据。 */
    data class Error(val message: String) : WardrobeUiState

    data class Content(
        val entries: List<WardrobeEntry>,
        /** 有旧数据但这次没读成功/正在重读时的提示，内容仍是上次读到的真实单品。 */
        val warning: String? = null,
        /** warning 是否给「重新读取」入口，正在重读时不给，避免重复点。 */
        val canRetryWarning: Boolean = false,
    ) : WardrobeUiState
}

/** 分类到图示种类的唯一映射，只作占位图示种类，真实照片不依赖它。 */
fun Category.toGarmentKind(): GarmentKind = when (this) {
    Category.TOP -> GarmentKind.TOP
    Category.BOTTOM -> GarmentKind.BOTTOM
    Category.DRESS -> GarmentKind.DRESS
    Category.OUTERWEAR -> GarmentKind.COAT
    Category.SHOES -> GarmentKind.SHOES
    Category.BAG, Category.ACCESSORY, Category.OTHER -> GarmentKind.BAG
}

/** Room 单品到衣橱页条目的唯一映射（Issue #164）。不补演示图，照片只带哈希。 */
fun WardrobeItem.toWardrobeEntry(photoCount: Int = 1): WardrobeEntry = WardrobeEntry(
    id = id,
    name = name,
    colorName = colorName.orEmpty(),
    category = category,
    tags = tags,
    kind = category.toGarmentKind(),
    photoHash = photoHash.takeIf { it.isNotBlank() },
    seasons = seasons.toSet(),
    tagParams = tagParams,
    photoCount = photoCount.coerceAtLeast(1),
)

/**
 * 生产衣橱状态判定（Issue #164）：首帧未到是加载，读失败且没有可用数据是错误，
 * 有旧数据时保留内容并明示没更新，空库是空态。任何分支都不塞演示数据。
 */
fun wardrobeUiState(
    items: List<WardrobeItem>?,
    loadFailed: Boolean,
    refreshing: Boolean = false,
    /** 每件照片张数（Issue #270 角标）；缺失按单图不显角标。 */
    photoCounts: Map<String, Int> = emptyMap(),
): WardrobeUiState = when {
    items == null && loadFailed ->
        WardrobeUiState.Error("衣橱没读出来，请再试一次")
    items == null -> WardrobeUiState.Loading
    items.isEmpty() && loadFailed ->
        WardrobeUiState.Error("衣橱没读出来，请再试一次")
    items.isEmpty() && refreshing -> WardrobeUiState.Loading
    items.isEmpty() -> WardrobeUiState.Empty
    loadFailed -> WardrobeUiState.Content(
        entries = items.map { it.toWardrobeEntry(photoCounts[it.id] ?: 1) },
        warning = "衣橱没能更新，显示的是上次读到的",
        canRetryWarning = true,
    )
    refreshing -> WardrobeUiState.Content(
        entries = items.map { it.toWardrobeEntry(photoCounts[it.id] ?: 1) },
        warning = "正在重新读取衣橱…",
    )
    else -> WardrobeUiState.Content(
        items.map { it.toWardrobeEntry(photoCounts[it.id] ?: 1) },
    )
}

enum class WardrobeDeleteOperation { DELETE, UNDO }

/**
 * 删除/撤销状态（Issue #164）。落库成功前不报已删除，失败保留条目并可重试，
 * 撤销窗口只控制入口显隐，不做第二次删除。
 */
sealed interface WardrobeDeleteState {
    data object Idle : WardrobeDeleteState
    data class Deleting(val id: String, val name: String) : WardrobeDeleteState
    data class UndoAvailable(val id: String, val name: String) : WardrobeDeleteState
    data class Restoring(val id: String, val name: String) : WardrobeDeleteState
    data class Failed(
        val id: String,
        val name: String,
        val operation: WardrobeDeleteOperation,
        val message: String,
    ) : WardrobeDeleteState
}

/**
 * 删除/撤销串行状态机。宿主传入真落库操作，成功才进撤销态，
 * 删除与撤销共用一把锁，重复点击不交错。
 */
class WardrobeDeleteController {
    var state: WardrobeDeleteState by mutableStateOf(WardrobeDeleteState.Idle)
        private set

    private val mutex = Mutex()

    /** 撤销/重试撤销要恢复的单品 id，没有可恢复目标时为空。 */
    val undoTargetId: String?
        get() = when (val current = state) {
            is WardrobeDeleteState.UndoAvailable -> current.id
            is WardrobeDeleteState.Failed ->
                current.id.takeIf { current.operation == WardrobeDeleteOperation.UNDO }
            else -> null
        }

    suspend fun delete(id: String, name: String, operation: suspend () -> Unit) {
        // 撤销窗口未到期（或撤销失败待重试）时不启动新删除，
        // 前一件的撤销入口不被静默顶掉；窗口到期或撤销后再删下一件。
        if (state is WardrobeDeleteState.Deleting ||
            state is WardrobeDeleteState.Restoring ||
            undoTargetId != null
        ) {
            return
        }
        mutex.withLock {
            if (state is WardrobeDeleteState.Deleting ||
                state is WardrobeDeleteState.Restoring ||
                undoTargetId != null
            ) {
                return
            }
            state = WardrobeDeleteState.Deleting(id, name)
            try {
                operation()
                state = WardrobeDeleteState.UndoAvailable(id, name)
            } catch (error: CancellationException) {
                state = WardrobeDeleteState.Failed(
                    id, name, WardrobeDeleteOperation.DELETE,
                    "没能删除「$name」，衣服还在衣橱里",
                )
                throw error
            } catch (error: Exception) {
                state = WardrobeDeleteState.Failed(
                    id, name, WardrobeDeleteOperation.DELETE,
                    "没能删除「$name」，衣服还在衣橱里",
                )
            }
        }
    }

    suspend fun undo(operation: suspend (String) -> Unit) {
        val target = when (val current = state) {
            is WardrobeDeleteState.UndoAvailable -> current.id to current.name
            is WardrobeDeleteState.Failed ->
                if (current.operation == WardrobeDeleteOperation.UNDO) {
                    current.id to current.name
                } else {
                    return
                }
            else -> return
        }
        mutex.withLock {
            // 等锁期间状态可能已被新删除顶掉，只恢复仍指向同一件的撤销。
            if (undoTargetId != target.first) return
            state = WardrobeDeleteState.Restoring(target.first, target.second)
            try {
                operation(target.first)
                state = WardrobeDeleteState.Idle
            } catch (error: CancellationException) {
                state = WardrobeDeleteState.Failed(
                    target.first, target.second, WardrobeDeleteOperation.UNDO,
                    "没能恢复「${target.second}」，可以再试一次",
                )
                throw error
            } catch (error: Exception) {
                state = WardrobeDeleteState.Failed(
                    target.first, target.second, WardrobeDeleteOperation.UNDO,
                    "没能恢复「${target.second}」，可以再试一次",
                )
            }
        }
    }

    /** 撤销窗口到期只收起入口，单品保持已软删除。 */
    fun expireUndo() {
        if (state is WardrobeDeleteState.UndoAvailable) {
            state = WardrobeDeleteState.Idle
        }
    }

    /** 关掉失败提示，条目状态以库里为准，不假装已处理。 */
    fun dismissFailure() {
        if (state is WardrobeDeleteState.Failed) {
            state = WardrobeDeleteState.Idle
        }
    }
}

/** 网格为空的原因分开：搜索无结果、分类为空、筛选无结果，文案和出路各不同。 */
enum class WardrobeEmptyReason { SEARCH_NO_RESULT, CATEGORY_EMPTY, FILTER_NO_RESULT }

/**
 * 衣橱参数筛选（Issue #144）。常用：季节、色系；更多：子品类、图案、长度、
 * 廓形、保暖度、风格、场合、正式度。跨字段 AND；季节多选任一命中，其余维度单选；
 * 没填该参数的旧单品在该筛选下不命中，界面明示已筛选数量并可一键清空。
 */
data class WardrobeParamFilter(
    val seasons: Set<Season> = emptySet(),
    val colorFamily: ColorFamily? = null,
    val subcategory: Subcategory? = null,
    val pattern: Pattern? = null,
    val length: GarmentLength? = null,
    val silhouette: Silhouette? = null,
    val warmth: Int? = null,
    val styleTag: StyleTag? = null,
    val occasion: Occasion? = null,
    val formality: Int? = null,
) {
    val activeCount: Int
        get() = listOf(
            seasons.isNotEmpty(), colorFamily != null, subcategory != null,
            pattern != null, length != null, silhouette != null, warmth != null,
            styleTag != null, occasion != null, formality != null,
        ).count { it }

    val isActive: Boolean get() = activeCount > 0

    fun matches(entry: WardrobeEntry): Boolean {
        if (seasons.isNotEmpty() &&
            entry.seasons.intersect(seasons).isEmpty() &&
            Season.ALL_SEASON !in entry.seasons
        ) {
            return false
        }
        val params = entry.tagParams
        if (colorFamily != null && params?.colorFamily != colorFamily) return false
        if (subcategory != null && params?.subcategory != subcategory) return false
        if (pattern != null && params?.pattern != pattern) return false
        if (length != null && params?.length != length) return false
        if (silhouette != null && params?.silhouette != silhouette) return false
        if (warmth != null && params?.warmth != warmth) return false
        if (styleTag != null && params?.styleTags?.contains(styleTag) != true) return false
        if (occasion != null && params?.occasions?.contains(occasion) != true) return false
        if (formality != null && params?.formality != formality) return false
        return true
    }
}

/**
 * 衣橱页可保存状态（Issue #186）。搜索、分类、季节与更多筛选加网格滚动锚点，
 * 切 Tab、进详情返回、进程被杀后原样恢复。宿主 SaveableStateHolder 由
 * Issue #183 接入，本页只用 rememberSaveable 保存，不自创导航接口。
 *
 * 字段口径：category 是 WardrobeFilter 的枚举名，全部为 null；seasons 是
 * Season 枚举名集合；moreFilters 键是 TagParamField 稳定键，值是枚举名集合
 * （保暖度、正式度是 1 到 5 的数字字符串），单选维度只存一个值。
 * firstVisibleIndex 是网格元素序号（标题、搜索、筛选已常驻网格外，
 * Issue #255；网格内结构项只剩旧数据警告行），不是单品序号；
 * anchorItemId 是首个可见网格元素为单品时的该单品 id，首个可见元素是
 * 结构项时为 null，此时只按序号加偏移恢复。恢复先按筛选重算结果集，
 * 再以 anchorItemId 定位滚动，锚点已删或不在结果集时落最近合法位置。
 */
data class WardrobeSavedState(
    val schemaVersion: Int = 1,
    val query: String = "",
    val category: String? = null,
    val seasons: Set<String> = emptySet(),
    val moreFilters: Map<String, Set<String>> = emptyMap(),
    val anchorItemId: String? = null,
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
    /** 网格结构版本：1 是标题搜索在网格内，2 是常驻网格外（Issue #255）。 */
    val gridVersion: Int = WARDROBE_GRID_VERSION,
) {
    /** 滚动锚点投影。页面把筛选态与滚动态分开保存，滚动写入不触发全屏重组。 */
    fun scrollAnchor(): WardrobeScrollAnchor = WardrobeScrollAnchor(
        anchorItemId = anchorItemId,
        firstVisibleIndex = firstVisibleIndex,
        firstVisibleOffset = firstVisibleOffset,
        gridVersion = gridVersion,
    )

    fun withScrollAnchor(anchor: WardrobeScrollAnchor): WardrobeSavedState = copy(
        anchorItemId = anchor.anchorItemId,
        firstVisibleIndex = anchor.firstVisibleIndex,
        firstVisibleOffset = anchor.firstVisibleOffset,
        gridVersion = anchor.gridVersion,
    )
}

/** 当前网格结构版本（Issue #255 常驻头部后为 2）。 */
const val WARDROBE_GRID_VERSION: Int = 2

/** 网格滚动锚点，语义与 WardrobeSavedState 的滚动字段一致。 */
data class WardrobeScrollAnchor(
    val anchorItemId: String? = null,
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
    val gridVersion: Int = WARDROBE_GRID_VERSION,
)

/** 当前筛选加锚点编成可保存状态，枚举一律存稳定名不存序号。 */
fun wardrobeSavedStateOf(
    query: String,
    filter: WardrobeFilter,
    paramFilter: WardrobeParamFilter,
    anchor: WardrobeScrollAnchor = WardrobeScrollAnchor(),
): WardrobeSavedState {
    val more = linkedMapOf<String, Set<String>>()
    paramFilter.colorFamily?.let { more[TagParamField.COLOR_FAMILY] = setOf(it.name) }
    paramFilter.subcategory?.let { more[TagParamField.SUBCATEGORY] = setOf(it.name) }
    paramFilter.pattern?.let { more[TagParamField.PATTERN] = setOf(it.name) }
    paramFilter.length?.let { more[TagParamField.LENGTH] = setOf(it.name) }
    paramFilter.silhouette?.let { more[TagParamField.SILHOUETTE] = setOf(it.name) }
    paramFilter.warmth?.let { more[TagParamField.WARMTH] = setOf(it.toString()) }
    paramFilter.styleTag?.let { more[TagParamField.STYLE_TAGS] = setOf(it.name) }
    paramFilter.occasion?.let { more[TagParamField.OCCASIONS] = setOf(it.name) }
    paramFilter.formality?.let { more[TagParamField.FORMALITY] = setOf(it.toString()) }
    return WardrobeSavedState(
        query = query,
        category = filter.takeIf { it != WardrobeFilter.ALL }?.name,
        seasons = paramFilter.seasons.map { it.name }.toSet(),
        moreFilters = more,
        anchorItemId = anchor.anchorItemId,
        firstVisibleIndex = anchor.firstVisibleIndex,
        firstVisibleOffset = anchor.firstVisibleOffset,
        gridVersion = anchor.gridVersion,
    )
}

/**
 * 恢复校验：未知 schema 整份回退默认（返回 null）；未知分类、季节、筛选字段
 * 与枚举值只丢该项，筛选词表演进不让旧状态崩页面。单选维度混入多值时
 * 按枚举顺序取第一个合法值，数字维度只认 1 到 5。
 */
fun WardrobeSavedState.validated(): WardrobeSavedState? {
    if (schemaVersion != 1) return null
    fun <T : Enum<T>> pick(values: Array<T>, raw: Set<String>?): T? =
        values.firstOrNull { it.name in raw.orEmpty() }
    // 数字单选维度混入多值时取最小合法值，结果不依赖集合迭代顺序。
    fun score(raw: Set<String>?): Int? =
        raw.orEmpty().mapNotNull { it.toIntOrNull() }.filter { it in 1..5 }.minOrNull()
    val more = linkedMapOf<String, Set<String>>()
    pick(ColorFamily.entries.toTypedArray(), moreFilters[TagParamField.COLOR_FAMILY])
        ?.let { more[TagParamField.COLOR_FAMILY] = setOf(it.name) }
    pick(Subcategory.entries.toTypedArray(), moreFilters[TagParamField.SUBCATEGORY])
        ?.let { more[TagParamField.SUBCATEGORY] = setOf(it.name) }
    pick(Pattern.entries.toTypedArray(), moreFilters[TagParamField.PATTERN])
        ?.let { more[TagParamField.PATTERN] = setOf(it.name) }
    pick(GarmentLength.entries.toTypedArray(), moreFilters[TagParamField.LENGTH])
        ?.let { more[TagParamField.LENGTH] = setOf(it.name) }
    pick(Silhouette.entries.toTypedArray(), moreFilters[TagParamField.SILHOUETTE])
        ?.let { more[TagParamField.SILHOUETTE] = setOf(it.name) }
    score(moreFilters[TagParamField.WARMTH])
        ?.let { more[TagParamField.WARMTH] = setOf(it.toString()) }
    pick(StyleTag.entries.toTypedArray(), moreFilters[TagParamField.STYLE_TAGS])
        ?.let { more[TagParamField.STYLE_TAGS] = setOf(it.name) }
    pick(Occasion.entries.toTypedArray(), moreFilters[TagParamField.OCCASIONS])
        ?.let { more[TagParamField.OCCASIONS] = setOf(it.name) }
    score(moreFilters[TagParamField.FORMALITY])
        ?.let { more[TagParamField.FORMALITY] = setOf(it.toString()) }
    return copy(
        category = WardrobeFilter.entries
            .firstOrNull { it.name == category && it != WardrobeFilter.ALL }?.name,
        seasons = Season.entries.filter { it.name in seasons }.map { it.name }.toSet(),
        moreFilters = more,
        anchorItemId = anchorItemId?.takeIf { it.isNotEmpty() },
        firstVisibleIndex = firstVisibleIndex.coerceAtLeast(0),
        firstVisibleOffset = firstVisibleOffset.coerceAtLeast(0),
    )
}

/** 保存态解回分类胶囊，未知值回全部。 */
fun WardrobeSavedState.toWardrobeFilter(): WardrobeFilter =
    WardrobeFilter.entries.firstOrNull { it.name == category } ?: WardrobeFilter.ALL

/** 保存态解回参数筛选，先校验再解，未知值已在校验时丢弃。 */
fun WardrobeSavedState.toParamFilter(): WardrobeParamFilter {
    val valid = validated() ?: return WardrobeParamFilter()
    fun <T : Enum<T>> pick(values: Array<T>, field: String): T? =
        values.firstOrNull { it.name in valid.moreFilters[field].orEmpty() }
    fun score(field: String): Int? =
        valid.moreFilters[field].orEmpty().firstNotNullOfOrNull { it.toIntOrNull() }
    return WardrobeParamFilter(
        seasons = Season.entries.filter { it.name in valid.seasons }.toSet(),
        colorFamily = pick(ColorFamily.entries.toTypedArray(), TagParamField.COLOR_FAMILY),
        subcategory = pick(Subcategory.entries.toTypedArray(), TagParamField.SUBCATEGORY),
        pattern = pick(Pattern.entries.toTypedArray(), TagParamField.PATTERN),
        length = pick(GarmentLength.entries.toTypedArray(), TagParamField.LENGTH),
        silhouette = pick(Silhouette.entries.toTypedArray(), TagParamField.SILHOUETTE),
        warmth = score(TagParamField.WARMTH),
        styleTag = pick(StyleTag.entries.toTypedArray(), TagParamField.STYLE_TAGS),
        occasion = pick(Occasion.entries.toTypedArray(), TagParamField.OCCASIONS),
        formality = score(TagParamField.FORMALITY),
    )
}

/**
 * 保存态 Saver。全部转成 Bundle 可存的字符串列表：筛选字段与值都是稳定键，
 * 用等号拼接不碰撞；搜索词和锚点 id 原样存，不拼分隔符。恢复数据损坏
 * 或未知 schema 回默认状态，不猜测恢复。
 */
val WardrobeSavedStateSaver: Saver<WardrobeSavedState, Any> = listSaver(
    save = { state ->
        listOf(
            state.schemaVersion.toString(),
            state.query,
            state.category.orEmpty(),
            state.seasons.sorted().joinToString(","),
            state.moreFilters.entries.sortedBy { it.key }
                .joinToString(";") { (field, values) ->
                    "$field=${values.sorted().joinToString(",")}"
                },
            state.anchorItemId.orEmpty(),
            state.firstVisibleIndex.toString(),
            state.firstVisibleOffset.toString(),
            state.gridVersion.toString(),
        )
    },
    restore = { saved ->
        runCatching {
            WardrobeSavedState(
                schemaVersion = saved[0].toInt(),
                query = saved[1],
                category = saved[2].takeIf { it.isNotEmpty() },
                seasons = saved[3].split(",").filter { it.isNotEmpty() }.toSet(),
                moreFilters = saved[4].split(";").filter { it.isNotEmpty() }
                    .associate { entry ->
                        val field = entry.substringBefore("=")
                        val values = entry.substringAfter("=", "")
                            .split(",").filter { it.isNotEmpty() }.toSet()
                        field to values
                    },
                anchorItemId = saved[5].takeIf { it.isNotEmpty() },
                firstVisibleIndex = saved[6].toInt(),
                firstVisibleOffset = saved[7].toInt(),
                // 旧保存态没有网格版本字段，按标题搜索在网格内的版本 1 读。
                gridVersion = saved.getOrNull(8)?.toInt() ?: 1,
            ).validated()
        }.getOrNull() ?: WardrobeSavedState()
    },
)

/** 滚动锚点 Saver，与筛选态分开保存，滚动采样写入不连带筛选态重组。 */
val WardrobeScrollAnchorSaver: Saver<WardrobeScrollAnchor, Any> = listSaver(
    save = { anchor ->
        listOf(
            anchor.anchorItemId.orEmpty(),
            anchor.firstVisibleIndex.toString(),
            anchor.firstVisibleOffset.toString(),
            anchor.gridVersion.toString(),
        )
    },
    restore = { saved ->
        runCatching {
            WardrobeScrollAnchor(
                anchorItemId = saved[0].takeIf { it.isNotEmpty() },
                firstVisibleIndex = saved[1].toInt().coerceAtLeast(0),
                firstVisibleOffset = saved[2].toInt().coerceAtLeast(0),
                gridVersion = saved.getOrNull(3)?.toInt() ?: 1,
            )
        }.getOrNull() ?: WardrobeScrollAnchor()
    },
)

/** 网格结构项数量：标题、搜索常驻网格外，网格内只剩警告行与已选胶囊行（Issue #361，胶囊随内容滚）。 */
fun wardrobeGridPrefixCount(hasWarning: Boolean, hasChips: Boolean = false): Int =
    (if (hasWarning) 1 else 0) + (if (hasChips) 1 else 0)

/**
 * 网格元素总数。空结果只有无结果一行；有结果就是单品连续排
 * （我的风格入口已移设置页，Issue #236，网格不再插口行）。
 */
fun wardrobeGridItemCount(
    visibleCount: Int,
    hasWarning: Boolean,
    hasChips: Boolean = false,
): Int = wardrobeGridPrefixCount(hasWarning, hasChips) +
    if (visibleCount == 0) 1 else visibleCount

/** 可见单品序号换网格元素序号，映射只在这里定一次，恢复和采样共用。 */
fun wardrobeGridIndexOfVisible(
    visibleIndex: Int,
    hasWarning: Boolean,
    hasChips: Boolean = false,
): Int = wardrobeGridPrefixCount(hasWarning, hasChips) + visibleIndex

/** 网格元素序号换可见单品序号，结构项和越界返回 null。 */
fun wardrobeVisibleIndexOfGrid(
    gridIndex: Int,
    visibleCount: Int,
    hasWarning: Boolean,
    hasChips: Boolean = false,
): Int? {
    val visibleIndex = gridIndex - wardrobeGridPrefixCount(hasWarning, hasChips)
    return visibleIndex.takeIf { it in 0 until visibleCount }
}

/**
 * 采样当前滚动位置成锚点。首个可见元素是单品时锚定该单品，数据增删后
 * 按 id 找回；是结构项时只记序号加偏移，恢复不跳过标题和搜索。
 */
fun captureWardrobeScrollAnchor(
    firstVisibleGridIndex: Int,
    firstVisibleOffset: Int,
    visibleIds: List<String>,
    hasWarning: Boolean,
    hasChips: Boolean = false,
): WardrobeScrollAnchor {
    val visibleIndex = wardrobeVisibleIndexOfGrid(
        firstVisibleGridIndex, visibleIds.size, hasWarning, hasChips,
    )
    return WardrobeScrollAnchor(
        anchorItemId = visibleIndex?.let { visibleIds[it] },
        firstVisibleIndex = firstVisibleGridIndex.coerceAtLeast(0),
        firstVisibleOffset = firstVisibleOffset.coerceAtLeast(0),
    )
}

/**
 * 解析恢复目标（网格序号，偏移）。锚点单品还在结果集里就按当前结构重新
 * 定位，导入排在锚点前、警告行出现消失都不错位；锚点已删或被筛选掉时
 * 把原序号夹到合法范围，落最近合法位置不跳顶也不越界。
 */
fun resolveWardrobeScrollTarget(
    anchor: WardrobeScrollAnchor,
    visibleIds: List<String>,
    hasWarning: Boolean,
    hasChips: Boolean = false,
): Pair<Int, Int> {
    val anchorVisibleIndex = anchor.anchorItemId
        ?.let { visibleIds.indexOf(it) }
        ?.takeIf { it >= 0 }
    if (anchorVisibleIndex != null) {
        return wardrobeGridIndexOfVisible(anchorVisibleIndex, hasWarning, hasChips) to
            anchor.firstVisibleOffset.coerceAtLeast(0)
    }
    // 旧结构（版本 1）序号含标题、搜索，警告出现时再加一行；旧保存态
    // 没记当时有没有警告，序号 2 分不清是警告行还是第一件，一律回网格
    // 顶清偏移；更深序号按旧前缀上限 3 换算，宁可落前一件不落错件
    // （Issue #255，codex 终审）。
    if (anchor.gridVersion < WARDROBE_GRID_VERSION) {
        if (anchor.firstVisibleIndex <= 2) return 0 to 0
        val migrated = (anchor.firstVisibleIndex - 3 +
            wardrobeGridPrefixCount(hasWarning, hasChips)).coerceAtLeast(0)
        return migrated.coerceIn(
            0,
            (wardrobeGridItemCount(visibleIds.size, hasWarning, hasChips) - 1)
                .coerceAtLeast(0),
        ) to anchor.firstVisibleOffset.coerceAtLeast(0)
    }
    val targetIndex = anchor.firstVisibleIndex.coerceIn(
        0,
        (wardrobeGridItemCount(visibleIds.size, hasWarning, hasChips) - 1)
            .coerceAtLeast(0),
    )
    return targetIndex to anchor.firstVisibleOffset.coerceAtLeast(0)
}

/**
 * 搜索胶囊头部擦洗区间（dp），页面换算成像素（Issue #255）。
 * 进度以瀑布流真实位置为真相：只在网格头 48dp 内跟手擦洗，
 * 深处上滑不冒出、回顶才展开，累计增量不作真相。
 */
const val WARDROBE_SEARCH_COLLAPSE_THRESHOLD_DP: Float = 48f

/** 松手吸附快甩阈值（dp/秒）：超过按方向定落点，否则过半定。 */
const val WARDROBE_SEARCH_FLING_THRESHOLD_DP: Float = 400f

/** 网格真实滚动位置换算收起进度：0/24/48dp 对应 0/0.5/1。 */
fun wardrobeSearchProgressForPosition(scrollPx: Float, headerPx: Float): Float =
    if (headerPx <= 0f) 0f else (scrollPx / headerPx).coerceIn(0f, 1f)

/** 一次跟手擦洗的结果：新目标进度与实际消费的滚动量（像素，带符号）。 */
data class WardrobeSearchScrub(val targetProgress: Float, val consumedYPx: Float)

/**
 * 头部跟手擦洗（Issue #255）：下滑（deltaY 为负）在网格头区间内
 * 消费滚动量收起胶囊，消费量与头部收缩等额对冲，网格不跳；
 * 上滑只在网格真实回顶后消费展开，深处上滑不冒出。点图标在
 * 深处原地展开（manualExpanded）后下滑仍可擦洗收回。聚焦或
 * 待聚焦期间不收，有搜索词可收（词不参与判定，Issue #361）。
 */
fun wardrobeSearchScrub(
    currentTarget: Float,
    deltaYPx: Float,
    headerPx: Float,
    gridAtTop: Boolean,
    gridInHead: Boolean,
    manualExpanded: Boolean,
    isFocused: Boolean,
    enabled: Boolean,
): WardrobeSearchScrub {
    if (!enabled || isFocused || headerPx <= 0f || deltaYPx == 0f) {
        return WardrobeSearchScrub(currentTarget, 0f)
    }
    return if (deltaYPx < 0f) {
        if (currentTarget >= 1f || (!gridInHead && !manualExpanded)) {
            WardrobeSearchScrub(currentTarget, 0f)
        } else {
            val consume = minOf(-deltaYPx, (1f - currentTarget) * headerPx)
            WardrobeSearchScrub(
                (currentTarget + consume / headerPx).coerceIn(0f, 1f),
                -consume,
            )
        }
    } else {
        if (currentTarget <= 0f || !gridAtTop) {
            WardrobeSearchScrub(currentTarget, 0f)
        } else {
            val consume = minOf(deltaYPx, currentTarget * headerPx)
            WardrobeSearchScrub(
                (currentTarget - consume / headerPx).coerceIn(0f, 1f),
                consume,
            )
        }
    }
}

/**
 * 松手吸附落点（Issue #255）：快甩按方向定落点，慢放按过半定，
 * 吸附弹簧继承松手速度（速度换算在页面层）。
 */
fun wardrobeSearchSnapTarget(
    progress: Float,
    velocityYPxPerSec: Float,
    flingThresholdPxPerSec: Float,
): Float = when {
    velocityYPxPerSec <= -flingThresholdPxPerSec -> 1f
    velocityYPxPerSec >= flingThresholdPxPerSec -> 0f
    progress >= 0.5f -> 1f
    else -> 0f
}

/**
 * 搜索收展意图（Issue #544）：快甩到顶展开不能只靠布尔标记，
 * 手动展开、手动收起、待到顶展开与无意图分开，位置校正不覆盖
 * 用户意图。聚焦与程序滚动不产生意图。
 */
enum class WardrobeSearchIntent {
    NONE,
    USER_EXPANDED,
    USER_COLLAPSED,
    FLING_EXPAND_WHEN_TOP,
}

/** 搜索手势状态：目标进度、深处手动展开标记与当前意图。 */
data class WardrobeSearchGestureState(
    val targetProgress: Float,
    val manualExpanded: Boolean,
    val intent: WardrobeSearchIntent,
)

/**
 * 搜索手势保存态持有者（Issue #656）：普通对象不进快照状态，
 * 页面 snapshotFlow 采样写入不触发重组，保存时 Saver 才读最新值，
 * 与滚动锚点单独保存同一口径。gesture 为空表示从未保存过，
 * 页面回退 Preview/截图注入初值；有恢复值时恢复值优先。
 */
class WardrobeSearchGestureHolder(
    var gesture: WardrobeSearchGestureState? = null,
)

/**
 * 搜索手势 Saver（Issue #656）：目标进度、手动展开、意图转字符串
 * 列表进 Bundle。恢复数据损坏回空持有者（页面用注入初值），
 * 未知意图只丢意图保留进度与手动展开，不猜测恢复。
 */
val WardrobeSearchGestureSaver: Saver<WardrobeSearchGestureHolder, Any> =
    listSaver(
        save = { holder ->
            holder.gesture?.let { gesture ->
                listOf(
                    gesture.targetProgress.toString(),
                    gesture.manualExpanded.toString(),
                    gesture.intent.name,
                )
            } ?: emptyList()
        },
        restore = { saved ->
            val gesture = if (saved.size == 3) {
                val progress = saved[0].toFloatOrNull()
                    ?.takeIf { it.isFinite() }
                val manual = saved[1].toBooleanStrictOrNull()
                if (progress != null && manual != null) {
                    WardrobeSearchGestureState(
                        targetProgress = progress.coerceIn(0f, 1f),
                        manualExpanded = manual,
                        intent = WardrobeSearchIntent.entries
                            .firstOrNull { it.name == saved[2] }
                            ?: WardrobeSearchIntent.NONE,
                    )
                } else {
                    null
                }
            } else {
                null
            }
            WardrobeSearchGestureHolder(gesture)
        },
    )

/**
 * 擦洗结果落到手势状态（Issue #544）：实际消费收起方向是手动
 * 收起，取消待到顶展开，保留手动收起；消费展开方向是手动展开
 * 进行中，清意图；未消费不改意图。
 */
fun wardrobeSearchOnScrub(
    state: WardrobeSearchGestureState,
    scrub: WardrobeSearchScrub,
): WardrobeSearchGestureState = when {
    scrub.consumedYPx < 0f -> state.copy(
        targetProgress = scrub.targetProgress,
        manualExpanded = if (scrub.targetProgress >= 1f) {
            false
        } else {
            state.manualExpanded
        },
        intent = WardrobeSearchIntent.USER_COLLAPSED,
    )
    scrub.consumedYPx > 0f -> state.copy(
        targetProgress = scrub.targetProgress,
        manualExpanded = false,
        intent = WardrobeSearchIntent.NONE,
    )
    else -> state
}

/**
 * 用户反向拖动（Issue #544）：待到顶展开惯性途中用户抓住网格
 * 朝深处拖，即使擦洗未消费（已收满）也取消待展开，保留手动
 * 收起，不让位置校正随后自动展开。
 */
fun wardrobeSearchOnUserCollapseDrag(
    state: WardrobeSearchGestureState,
): WardrobeSearchGestureState =
    if (state.intent == WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP) {
        state.copy(intent = WardrobeSearchIntent.USER_COLLAPSED)
    } else {
        state
    }

/**
 * 松手甩动落到手势状态（Issue #544）：朝顶快甩记待到顶展开，
 * 收起态也记方向，半程先吸附展开且深处校正不打回；朝深处快甩
 * 是手动收起；慢甩半程按过半吸附。聚焦或禁用不记意图。
 */
fun wardrobeSearchOnFling(
    state: WardrobeSearchGestureState,
    velocityYPxPerSec: Float,
    flingThresholdPxPerSec: Float,
    isFocused: Boolean,
    enabled: Boolean,
): WardrobeSearchGestureState {
    if (!enabled || isFocused) return state
    val half = state.targetProgress > 0f && state.targetProgress < 1f
    return when {
        velocityYPxPerSec >= flingThresholdPxPerSec -> state.copy(
            targetProgress = if (half) 0f else state.targetProgress,
            intent = WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP,
        )
        velocityYPxPerSec <= -flingThresholdPxPerSec -> state.copy(
            targetProgress = if (half) 1f else state.targetProgress,
            manualExpanded = if (half) false else state.manualExpanded,
            intent = WardrobeSearchIntent.USER_COLLAPSED,
        )
        half -> {
            val snap = wardrobeSearchSnapTarget(
                state.targetProgress, velocityYPxPerSec, flingThresholdPxPerSec,
            )
            state.copy(
                targetProgress = snap,
                manualExpanded = if (snap >= 1f) false else state.manualExpanded,
                intent = if (snap >= 1f) {
                    WardrobeSearchIntent.USER_COLLAPSED
                } else {
                    WardrobeSearchIntent.NONE
                },
            )
        }
        else -> state
    }
}

/**
 * 网格真实位置校正（Issue #544）：回顶清深处手动展开标记，待到
 * 顶展开在此兑现展开；深处非手动展开、非待到顶展开时目标收起，
 * 手动收起与手动展开意图不被位置校正覆盖。
 */
fun wardrobeSearchOnPosition(
    state: WardrobeSearchGestureState,
    atTop: Boolean,
    deep: Boolean,
): WardrobeSearchGestureState = when {
    atTop -> state.copy(
        targetProgress = if (
            state.intent == WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP
        ) {
            0f
        } else {
            state.targetProgress
        },
        manualExpanded = false,
        intent = WardrobeSearchIntent.NONE,
    )
    deep && !state.manualExpanded &&
        state.intent != WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP &&
        state.intent != WardrobeSearchIntent.USER_EXPANDED &&
        state.targetProgress < 1f ->
        state.copy(targetProgress = 1f)
    else -> state
}

/**
 * 用户滚动停止吸附（Issue #544）：半拖停住松手无甩动也按过半
 * 收齐，与甩动吸附幂等；待到顶展开惯性未到顶时恢复收起不欠
 * 展开，深处手动展开则按过半吸附。程序滚动与锚点恢复没有用户
 * session，不触发吸附；聚焦期间不吸附收起。
 */
fun wardrobeSearchOnScrollSettled(
    state: WardrobeSearchGestureState,
    atTop: Boolean,
    userSession: Boolean,
    isFocused: Boolean,
    enabled: Boolean,
): WardrobeSearchGestureState {
    if (!enabled || isFocused || !userSession) return state
    if (state.intent == WardrobeSearchIntent.FLING_EXPAND_WHEN_TOP) {
        return if (atTop) {
            state.copy(
                targetProgress = 0f,
                manualExpanded = false,
                intent = WardrobeSearchIntent.NONE,
            )
        } else if (state.manualExpanded) {
            val snap = wardrobeSearchSnapTarget(state.targetProgress, 0f, 1f)
            state.copy(
                targetProgress = snap,
                manualExpanded = snap < 1f,
                intent = WardrobeSearchIntent.USER_EXPANDED,
            )
        } else {
            state.copy(
                targetProgress = 1f,
                intent = WardrobeSearchIntent.NONE,
            )
        }
    }
    if (state.targetProgress <= 0f || state.targetProgress >= 1f) return state
    val snap = wardrobeSearchSnapTarget(state.targetProgress, 0f, 1f)
    return state.copy(
        targetProgress = snap,
        manualExpanded = if (snap >= 1f) false else state.manualExpanded,
        intent = if (snap >= 1f) {
            WardrobeSearchIntent.USER_COLLAPSED
        } else {
            state.intent
        },
    )
}

/** 胶囊矩形（宿主局部坐标像素），矩形插值纯函数用，不依赖界面类型。 */
data class WardrobeSearchRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** 胶囊从整行矩形飞入标题行图标格的矩形插值，一镜到底。 */
fun wardrobeSearchRectLerp(
    start: WardrobeSearchRect,
    end: WardrobeSearchRect,
    progress: Float,
): WardrobeSearchRect {
    val p = progress.coerceIn(0f, 1f)
    fun lerp(a: Float, b: Float) = a + (b - a) * p
    return WardrobeSearchRect(
        left = lerp(start.left, end.left),
        top = lerp(start.top, end.top),
        right = lerp(start.right, end.right),
        bottom = lerp(start.bottom, end.bottom),
    )
}

/** 交接曲线平滑步进（Issue #549）：端点斜率归零，无硬切断。 */
private fun wardrobeSearchSmoothStep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 提示文字先淡（Issue #549）：斜坡放宽到进度前 55% 并平滑步进，
 * 旧 35% 线性斜坡被弹簧一帧跨过，提示像突然出现/消失；胶囊底后隐。
 */
fun wardrobeSearchHintAlpha(progress: Float): Float =
    1f - wardrobeSearchSmoothStep(progress.coerceIn(0f, 1f) / 0.55f)

/** 胶囊底与描边同步后隐（Issue #626）：进度后 35% 才从登记 alpha 渐隐到 0，两者共用本函数同一返回值，描边不先于底色消失。 */
fun wardrobeSearchBackgroundAlpha(progress: Float, baseAlpha: Float): Float {
    val tail = ((progress.coerceIn(0f, 1f) - 0.65f) / 0.35f).coerceIn(0f, 1f)
    return baseAlpha * (1f - tail)
}

/**
 * 飞行图标 tint 插值比例（Issue #549）：与胶囊底尾段同区间
 * 0.65..1 平滑步进，0 为展开灰、1 为收起黑，落点不再一帧变色。
 */
fun wardrobeSearchIconTintFraction(progress: Float): Float =
    wardrobeSearchSmoothStep(
        (progress.coerceIn(0f, 1f) - 0.65f) / 0.35f,
    )

/**
 * 飞行清空钮视觉 alpha（Issue #549）：有词时外壳画清空钮副本，
 * 进度前 25% 平滑淡出，展开交接真输入框时清空钮不突然出现。
 */
fun wardrobeSearchClearAlpha(progress: Float): Float =
    1f - wardrobeSearchSmoothStep(progress.coerceIn(0f, 1f) / 0.25f)

/** 已应用筛选数量（Issue #361 角标口径）：含品类与参数，不含搜索词与排序。 */
fun wardrobeAppliedFilterCount(
    category: WardrobeFilter,
    paramFilter: WardrobeParamFilter,
): Int = (if (category != WardrobeFilter.ALL) 1 else 0) + paramFilter.activeCount

/** 非默认排序的单独摘要（Issue #361）：默认排序不显示，不混进角标数量。 */
fun wardrobeSortSummary(sort: WardrobeSort): String? =
    if (sort == WardrobeSort.RECENT) null else sort.label

/**
 * 衣橱页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：搜索按名称、颜色、标签、品类、季节、子品类、风格、色系、
 * 图案、场合匹配；分类、搜索、参数筛选叠加，排序会话内生效。
 * 删除落库与撤销走 WardrobeDeleteController，这里只管筛选。
 */
class WardrobeController(entries: List<WardrobeEntry>) {
    private var entries: List<WardrobeEntry> = entries.toList()

    var query: String = ""
        private set
    var filter: WardrobeFilter = WardrobeFilter.ALL
        private set
    var paramFilter: WardrobeParamFilter = WardrobeParamFilter()
        private set
    var sort: WardrobeSort = WardrobeSort.RECENT
        private set

    val totalCount: Int get() = entries.size

    /** Room 发射新列表时换数据，搜索和筛选不重置（Issue #164）。 */
    fun updateEntries(newEntries: List<WardrobeEntry>) {
        entries = newEntries.toList()
    }

    /** 当前条件叠加后的可见单品，再按所选排序稳定排列。 */
    val visibleEntries: List<WardrobeEntry>
        get() {
            val categories = filter.categories
            val filtered = entries.filter { entry ->
                (categories == null || entry.category in categories) &&
                    paramFilter.matches(entry) &&
                    matchesQuery(entry)
            }
            return when (sort) {
                WardrobeSort.RECENT -> filtered
                WardrobeSort.NAME -> filtered.sortedBy { it.name }
                WardrobeSort.CATEGORY ->
                    filtered.sortedBy { it.category.ordinal }
            }
        }

    /** 是否正在搜索或筛选，界面据此显示筛出件数。 */
    val isFiltering: Boolean
        get() = query.isNotBlank() || filter != WardrobeFilter.ALL ||
            paramFilter.isActive

    private fun matchesQuery(entry: WardrobeEntry): Boolean {
        val keyword = query.trim()
        if (keyword.isEmpty()) return true
        val params = entry.tagParams
        return entry.name.contains(keyword, ignoreCase = true) ||
            entry.colorName.contains(keyword, ignoreCase = true) ||
            entry.tags.any { it.contains(keyword, ignoreCase = true) } ||
            categoryLabel(entry.category).contains(keyword) ||
            entry.seasons.any { seasonShortLabel(it).contains(keyword) } ||
            params?.subcategory?.label?.contains(keyword) == true ||
            params?.styleTags?.any { it.label.contains(keyword) } == true ||
            params?.colorFamily?.label?.contains(keyword) == true ||
            params?.pattern?.label?.contains(keyword) == true ||
            params?.occasions?.any { it.label.contains(keyword) } == true
    }

    /** 可见为空时是哪种空。衣橱本身为空由 UiState.Empty 管，这里只管筛选结果。 */
    val emptyReason: WardrobeEmptyReason?
        get() {
            if (visibleEntries.isNotEmpty() || entries.isEmpty()) return null
            return when {
                query.isNotBlank() -> WardrobeEmptyReason.SEARCH_NO_RESULT
                paramFilter.isActive -> WardrobeEmptyReason.FILTER_NO_RESULT
                else -> WardrobeEmptyReason.CATEGORY_EMPTY
            }
        }

    fun setQuery(value: String) {
        query = value
    }

    fun setFilter(value: WardrobeFilter) {
        filter = value
    }

    fun setParamFilter(value: WardrobeParamFilter) {
        paramFilter = value
    }

    fun setSort(value: WardrobeSort) {
        sort = value
    }

    /**
     * 按保存态恢复搜索和筛选（Issue #186）。保存态是唯一真源，控制器只是
     * 派生计算；恢复先校验词表，未知值丢弃，结果集按恢复条件重算。
     */
    fun restoreSavedState(saved: WardrobeSavedState) {
        val valid = saved.validated() ?: WardrobeSavedState()
        query = valid.query
        filter = valid.toWardrobeFilter()
        paramFilter = valid.toParamFilter()
    }

    /** 一键清除搜索和全部筛选，回到全部单品。 */
    fun clearAll() {
        query = ""
        filter = WardrobeFilter.ALL
        paramFilter = WardrobeParamFilter()
    }

}

/** 演示数据共 24 件，只供 Preview 和截图显式注入并带演示标签，生产宿主不传。首屏六件名称颜色对设计包 02。 */
val demoWardrobeEntries: List<WardrobeEntry> by lazy {
    demoWardrobeEntriesRaw.map { entry ->
        entry.copy(
            seasons = demoSeasonsOf(entry),
            tagParams = demoParamsOf(entry),
        )
    }
}

private fun demoSeasonsOf(entry: WardrobeEntry): Set<Season> = when (entry.category) {
    Category.OUTERWEAR -> setOf(Season.AUTUMN, Season.WINTER)
    Category.DRESS -> setOf(Season.SPRING, Season.SUMMER)
    Category.SHOES, Category.BAG, Category.ACCESSORY -> setOf(Season.ALL_SEASON)
    else -> setOf(Season.SPRING, Season.AUTUMN)
}

private fun demoParamsOf(entry: WardrobeEntry): ItemTagParams = when (entry.id) {
    "demo-coat", "demo-cream-coat" -> ItemTagParams(
        subcategory = Subcategory.COAT, colorFamily = ColorFamily.BEIGE_BROWN,
        pattern = Pattern.SOLID, length = GarmentLength.LONG,
        silhouette = Silhouette.STRAIGHT, warmth = 4,
        styleTags = listOf(StyleTag.COMMUTE), occasions = listOf(Occasion.WORK),
        formality = 4,
    )
    "demo-knit", "demo-cardigan", "demo-pink-cardigan", "demo-rib-knit" -> ItemTagParams(
        subcategory = Subcategory.CARDIGAN,
        colorFamily = if (entry.id == "demo-pink-cardigan") {
            ColorFamily.PINK
        } else {
            ColorFamily.BEIGE_BROWN
        },
        pattern = Pattern.SOLID, length = GarmentLength.REGULAR,
        silhouette = Silhouette.FITTED, warmth = 2,
        styleTags = listOf(StyleTag.GENTLE), occasions = listOf(Occasion.DAILY),
        formality = 2,
    )
    "demo-skirt", "demo-pleat-skirt" -> ItemTagParams(
        subcategory = Subcategory.PLEATED_SKIRT, colorFamily = ColorFamily.NEUTRAL,
        pattern = Pattern.SOLID, length = GarmentLength.LONG,
        silhouette = Silhouette.A_LINE, warmth = 1,
        styleTags = listOf(StyleTag.SWEET), occasions = listOf(Occasion.DATE),
        formality = 2,
    )
    "demo-loafers", "demo-brown-loafers" -> ItemTagParams(
        subcategory = Subcategory.LOAFERS, colorFamily = ColorFamily.NEUTRAL,
        pattern = Pattern.SOLID, warmth = 2,
        styleTags = listOf(StyleTag.COMMUTE), occasions = listOf(Occasion.WORK),
        formality = 3,
    )
    "demo-sneakers", "demo-running-sneakers" -> ItemTagParams(
        subcategory = Subcategory.SNEAKERS, colorFamily = ColorFamily.NEUTRAL,
        pattern = Pattern.SOLID, warmth = 1,
        styleTags = listOf(StyleTag.CASUAL, StyleTag.SPORTY),
        occasions = listOf(Occasion.DAILY, Occasion.SPORT), formality = 1,
    )
    "demo-jeans", "demo-white-jeans" -> ItemTagParams(
        subcategory = Subcategory.JEANS, colorFamily = ColorFamily.BLUE,
        pattern = Pattern.SOLID, length = GarmentLength.LONG,
        silhouette = Silhouette.STRAIGHT, warmth = 2,
        styleTags = listOf(StyleTag.CASUAL), occasions = listOf(Occasion.DAILY),
        formality = 2,
    )
    "demo-shirt", "demo-blue-shirt" -> ItemTagParams(
        subcategory = Subcategory.SHIRT,
        colorFamily = if (entry.id == "demo-blue-shirt") {
            ColorFamily.BLUE
        } else {
            ColorFamily.NEUTRAL
        },
        pattern = if (entry.id == "demo-blue-shirt") Pattern.STRIPES else Pattern.SOLID,
        length = GarmentLength.REGULAR, silhouette = Silhouette.FITTED, warmth = 1,
        styleTags = listOf(StyleTag.COMMUTE), occasions = listOf(Occasion.WORK),
        formality = 3,
    )
    else -> ItemTagParams(
        colorFamily = ColorFamily.NEUTRAL, pattern = Pattern.SOLID, warmth = 2,
        styleTags = listOf(StyleTag.CASUAL), occasions = listOf(Occasion.DAILY),
        formality = 2,
    )
}

private val demoWardrobeEntriesRaw: List<WardrobeEntry> = listOf(
    WardrobeEntry(
        id = "demo-coat", imageRes = R.drawable.demo_item_coat, name = "羊绒大衣", colorName = "驼色",
        category = Category.OUTERWEAR, tags = listOf("通勤", "保暖"),
        kind = GarmentKind.COAT, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-knit", imageRes = R.drawable.demo_item_knit, name = "针织打底", colorName = "奶白",
        category = Category.TOP, tags = listOf("打底", "柔软"),
        kind = GarmentKind.TOP, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-trousers", imageRes = R.drawable.demo_item_trousers, name = "直筒西裤", colorName = "浅灰",
        category = Category.BOTTOM, tags = listOf("通勤"),
        kind = GarmentKind.BOTTOM, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-shirt", imageRes = R.drawable.demo_item_shirt, name = "衬衫", colorName = "白色",
        category = Category.TOP, tags = listOf("通勤"),
        kind = GarmentKind.TOP, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-skirt", imageRes = R.drawable.demo_item_skirt, name = "半身长裙", colorName = "黑色",
        category = Category.DRESS, tags = listOf("约会"),
        kind = GarmentKind.DRESS, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-loafers", imageRes = R.drawable.demo_item_loafers, name = "乐福鞋", colorName = "黑色",
        category = Category.SHOES, tags = listOf("通勤"),
        kind = GarmentKind.SHOES, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-tote", imageRes = R.drawable.demo_item_tote, name = "小号托特包", colorName = "燕麦棕",
        category = Category.BAG, tags = listOf("通勤"),
        kind = GarmentKind.BAG, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-cardigan", imageRes = R.drawable.demo_item_cardigan, name = "针织开衫", colorName = "燕麦色",
        category = Category.TOP, tags = listOf("春秋"),
        kind = GarmentKind.TOP, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-sneakers", imageRes = R.drawable.demo_item_sneakers, name = "小白鞋", colorName = "白色",
        category = Category.SHOES, tags = listOf("休闲"),
        kind = GarmentKind.SHOES, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-scarf", imageRes = R.drawable.demo_item_scarf, name = "羊毛围巾", colorName = "蜜桃粉",
        category = Category.ACCESSORY, tags = listOf("保暖"),
        kind = GarmentKind.BAG, colorTier = 4,
    ),
    WardrobeEntry(
        id = "demo-blazer", imageRes = R.drawable.demo_item_blazer, name = "西装外套", colorName = "深灰",
        category = Category.OUTERWEAR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-jeans", imageRes = R.drawable.demo_item_jeans, name = "直筒牛仔裤", colorName = "深蓝",
        category = Category.BOTTOM, tags = listOf("休闲"),
        kind = GarmentKind.BOTTOM, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-cream-coat", imageRes = R.drawable.demo_item_coat, name = "米色长外套", colorName = "米色",
        category = Category.OUTERWEAR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-rib-knit", imageRes = R.drawable.demo_item_knit, name = "罗纹针织衫", colorName = "燕麦色",
        category = Category.TOP, tags = listOf("打底"),
        kind = GarmentKind.TOP, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-wool-trousers", imageRes = R.drawable.demo_item_trousers, name = "羊毛西裤", colorName = "深灰",
        category = Category.BOTTOM, tags = listOf("通勤"),
        kind = GarmentKind.BOTTOM, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-blue-shirt", imageRes = R.drawable.demo_item_shirt, name = "蓝条纹衬衫", colorName = "浅蓝",
        category = Category.TOP, tags = listOf("通勤"),
        kind = GarmentKind.TOP, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-pleat-skirt", imageRes = R.drawable.demo_item_skirt, name = "百褶长裙", colorName = "驼色",
        category = Category.DRESS, tags = listOf("约会"),
        kind = GarmentKind.DRESS, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-brown-loafers", imageRes = R.drawable.demo_item_loafers, name = "棕色乐福鞋", colorName = "棕色",
        category = Category.SHOES, tags = listOf("通勤"),
        kind = GarmentKind.SHOES, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-canvas-tote", imageRes = R.drawable.demo_item_tote, name = "帆布托特包", colorName = "奶白色",
        category = Category.BAG, tags = listOf("休闲"),
        kind = GarmentKind.BAG, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-pink-cardigan", imageRes = R.drawable.demo_item_cardigan, name = "粉色开衫", colorName = "蜜桃粉",
        category = Category.TOP, tags = listOf("春秋"),
        kind = GarmentKind.TOP, colorTier = 4,
    ),
    WardrobeEntry(
        id = "demo-running-sneakers", imageRes = R.drawable.demo_item_sneakers, name = "运动鞋", colorName = "浅灰",
        category = Category.SHOES, tags = listOf("休闲"),
        kind = GarmentKind.SHOES, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-plaid-scarf", imageRes = R.drawable.demo_item_scarf, name = "格纹围巾", colorName = "驼色",
        category = Category.ACCESSORY, tags = listOf("保暖"),
        kind = GarmentKind.BAG, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-gray-blazer", imageRes = R.drawable.demo_item_blazer, name = "灰色西装", colorName = "浅灰",
        category = Category.OUTERWEAR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-white-jeans", imageRes = R.drawable.demo_item_jeans, name = "白色牛仔裤", colorName = "白色",
        category = Category.BOTTOM, tags = listOf("休闲"),
        kind = GarmentKind.BOTTOM, colorTier = 1,
    ),
)
