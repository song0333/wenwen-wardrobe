package com.wenwen.wardrobe.ui.flowselector

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season

/**
 * 18 单品选择器 + 19 锁定抽屉的状态与纯逻辑（Issue #86）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md 18/19 节与通用规则：
 * 18 锁定部位不动、搜索加品类季节筛选、单选描边加勾、
 * 无结果去衣橱或清筛选、提交前复查可用性、图片失败仍显示名称、
 * 返回不改原搭配、长列表位置恢复。
 * 19 底部抽屉多件锁定、无可组合提示解锁、解除即时生效、
 * 应用失败保留勾选不部分保存、喜欢撤销回原卡、手势与纵向滚动不冲突。
 * 生产候选由宿主从 Room 未删除单品映射（Issue #165），演示数据只由
 * 调用方显式注入。本文件不接导航、不碰数据层。
 */

/** 季节中文名，选择器卡下状态行和筛选共用同一口径。 */
fun Season.selectorLabel(): String = when (this) {
    Season.SPRING -> "春季"
    Season.SUMMER -> "夏季"
    Season.AUTUMN -> "秋季"
    Season.WINTER -> "冬季"
    Season.ALL_SEASON -> "四季"
}

/**
 * 选择器里的一件单品。生产条目照片走 photoHash，imageRes 只给演示数据；
 * imageFailed 时图区占位，名称照常显示。seasons 是真实季节集合，
 * 为空时按 season 单值算，筛选不把多季节信息压成首个季节。
 */
data class SelectorItem(
    val id: String,
    val name: String,
    val slotLabel: String,
    val category: Category,
    val categoryLabel: String,
    val season: Season,
    val seasonLabel: String,
    val colorName: String = "",
    val imageFailed: Boolean = false,
    /** 真实照片内容哈希，宿主按 LIST 档解析文件；演示条目为空。 */
    val photoHash: String? = null,
    @DrawableRes val imageRes: Int? = null,
    /** 真实季节集合。为空表示只用 season 单值（演示和旧调用）。 */
    val seasons: Set<Season> = emptySet(),
) {
    val statusLine: String get() = seasonLabel

    /** 筛选用的季节集合：真实集合优先，空集合回退单值。 */
    val effectiveSeasons: Set<Season> get() = seasons.ifEmpty { setOf(season) }

    /** 季节筛选匹配：命中任一季节，或本身四季可穿。 */
    fun matchesSeason(filterSeason: Season): Boolean =
        filterSeason in effectiveSeasons || Season.ALL_SEASON in effectiveSeasons
}

/** 筛选胶囊一项。categoryLabel 与 season 都为空表示全部。 */
data class SelectorFilter(
    val label: String,
    val categoryLabel: String? = null,
    val season: Season? = null,
)

/** 设计图 18 的筛选胶囊：全部、针织、衬衫、春秋。 */
val DefaultSelectorFilters: List<SelectorFilter> = listOf(
    SelectorFilter("全部"),
    SelectorFilter("针织", categoryLabel = "针织"),
    SelectorFilter("衬衫", categoryLabel = "衬衫"),
    SelectorFilter("春秋", season = Season.SPRING),
)

/** 提交结果：选中的单品加原样带回的锁定集合，锁定部位不动。 */
data class SelectorSubmitResult(
    val selectedId: String,
    val lockedItemIds: Set<String>,
)

/** 长列表滚动位置，离开再回来按原位置恢复。 */
data class SelectorScrollPosition(val index: Int = 0, val offset: Int = 0)

sealed interface SelectorUiState {
    data object Loading : SelectorUiState

    /** 加载失败保留已输入的搜索和筛选，只重试加载。 */
    data class Error(val message: String) : SelectorUiState

    data class Content(val items: List<SelectorItem>) : SelectorUiState
}

/**
 * 18 选择器纯逻辑。
 * 候选先限定目标部位，再叠搜索与筛选。
 * 返回不调用 submit 就不改原搭配。
 */
class ItemSelectorController(
    items: List<SelectorItem>,
    val targetSlotLabel: String,
    val lockedItemIds: Set<String> = emptySet(),
    val filters: List<SelectorFilter> = DefaultSelectorFilters,
    initialSelectedId: String? = null,
    /** 目标部位本身已锁定：选择和提交都拒绝，锁定部位不动（codex B 评审 P1）。 */
    val targetLocked: Boolean = false,
) {
    private var pool: List<SelectorItem> = items

    var query: String = ""
        private set
    var filterIndex: Int = 0
        private set
    var selectedId: String? = null
        private set
    var scrollPosition: SelectorScrollPosition = SelectorScrollPosition()
        private set
    var statusMessage: String? = null
        private set

    init {
        require(filters.isNotEmpty()) { "筛选胶囊不能为空" }
        // 初始选中和手动选择同一口径：目标部位才算选中
        selectedId = initialSelectedId?.takeIf { id ->
            pool.any { it.id == id && it.slotLabel == targetSlotLabel }
        }
    }

    /** 只显示目标部位单品，再按搜索和筛选收窄。 */
    fun visibleItems(): List<SelectorItem> {
        val filter = filters[filterIndex]
        val q = query.trim()
        return pool.filter { item ->
            item.slotLabel == targetSlotLabel &&
                (filter.categoryLabel == null || item.categoryLabel == filter.categoryLabel) &&
                (filter.season == null || item.matchesSeason(filter.season)) &&
                (q.isEmpty() || item.name.contains(q) || item.colorName.contains(q))
        }
    }

    val hasActiveFilter: Boolean get() = query.isNotBlank() || filterIndex != 0

    /** 加载或重试拿到新列表时换池，搜索、筛选和仍在池中的选中都保留。 */
    fun updateItems(items: List<SelectorItem>) {
        pool = items
        if (selectedId != null && items.none {
                it.id == selectedId && it.slotLabel == targetSlotLabel
            }
        ) {
            selectedId = null
        }
    }

    fun updateQuery(value: String) {
        query = value
        statusMessage = null
        // 搜索或筛选变化后列表回到顶部，离开再回来才恢复旧位置
        scrollPosition = SelectorScrollPosition()
    }

    fun selectFilter(index: Int) {
        require(index in filters.indices) { "筛选下标越界" }
        filterIndex = index
        statusMessage = null
        scrollPosition = SelectorScrollPosition()
    }

    /** 无结果时清筛选，搜索和胶囊一起回到全部。 */
    fun clearFilters() {
        query = ""
        filterIndex = 0
        statusMessage = null
        scrollPosition = SelectorScrollPosition()
    }

    /** 单选。只能选当前可见的单品，选不中返回 false 且不改原选择。 */
    fun select(id: String): Boolean {
        if (targetLocked) {
            statusMessage = "${targetSlotLabel}已锁定，先取消锁定再换"
            return false
        }
        if (visibleItems().none { it.id == id }) return false
        selectedId = id
        statusMessage = null
        return true
    }

    fun saveScrollPosition(index: Int, offset: Int) {
        scrollPosition = SelectorScrollPosition(index.coerceAtLeast(0), offset.coerceAtLeast(0))
    }

    /**
     * 提交前复查可用性：拿最新单品表核对选中件是否仍在、仍属目标部位。
     * 复查不过不提交，保留搜索筛选，选中清空并给出提示，列表换成最新数据。
     * 复查通过才返回结果，锁定集合原样带回，一个都不动。
     */
    fun submit(freshItems: List<SelectorItem>): SelectorSubmitResult? {
        if (targetLocked) {
            statusMessage = "${targetSlotLabel}已锁定，先取消锁定再换"
            return null
        }
        val id = selectedId ?: run {
            statusMessage = "先选一件再换"
            return null
        }
        pool = freshItems
        val fresh = freshItems.firstOrNull { it.id == id }
        if (fresh == null || fresh.slotLabel != targetSlotLabel) {
            selectedId = null
            statusMessage = "这件刚刚不在衣橱里了，换一件吧"
            return null
        }
        statusMessage = null
        return SelectorSubmitResult(selectedId = id, lockedItemIds = lockedItemIds)
    }
}

/** 锁定抽屉里的一件单品，来自当前搭配。 */
data class LockItem(
    val id: String,
    val name: String,
    val slotLabel: String,
    val imageFailed: Boolean = false,
)

sealed interface LockUiState {
    data object Loading : LockUiState
    data class Error(val message: String) : LockUiState

    /** 搭配为空时没有可锁定的单品，抽屉给空状态不硬凑。 */
    data class Content(val items: List<LockItem>) : LockUiState
}

/**
 * 19 锁定抽屉纯逻辑。
 * 多件可锁定，解除即时生效并立刻重算可组合；
 * 应用按整组一次提交，失败保留全部勾选、不部分保存；
 * 喜欢撤销回到原卡，锁定集合不丢。
 * canCombine 由调用方按真实候选池判定，本类不复制搭配规则。
 */
class LockDrawerController(
    items: List<LockItem>,
    initialLockedIds: Set<String> = emptySet(),
    private val canCombine: (lockedIds: Set<String>) -> Boolean = { true },
    initialLiked: Boolean = false,
) {
    var items: List<LockItem> = items
        private set
    private var itemIds: Set<String> = items.map { it.id }.toSet()

    /** 重试或刷新拿到新列表时同步，仍在列表里的勾选保留。 */
    fun updateItems(newItems: List<LockItem>) {
        items = newItems
        itemIds = newItems.map { it.id }.toSet()
        _lockedIds.retainAll(itemIds)
        appliedLockedIds = appliedLockedIds.intersect(itemIds)
    }

    private val _lockedIds: MutableSet<String> =
        initialLockedIds.filter { it in itemIds }.toMutableSet()
    val lockedIds: Set<String> get() = _lockedIds.toSet()

    /** 已成功应用到搭配的锁定集合，应用失败时保持不变。 */
    var appliedLockedIds: Set<String> = lockedIds
        private set

    /** 喜欢状态单一来源，与洗牌会话初始值一致，界面不再另持一份。 */
    var liked: Boolean = initialLiked
        private set
    var statusMessage: String? = null
        private set

    fun isLocked(id: String): Boolean = id in _lockedIds

    /** 当前锁定下还能不能组合出新搭配。 */
    val combinable: Boolean get() = canCombine(lockedIds)

    /** 无可组合时提示解锁一件，不发送洗牌。 */
    val noCombinationHint: String?
        get() = if (combinable) null else "锁得太满了，没有可组合的搭配，解锁一件试试"

    /** 锁定或解除。解除即时生效，不等应用。未知 id 返回 false。 */
    fun toggle(id: String): Boolean {
        if (id !in itemIds) return false
        if (id in _lockedIds) _lockedIds.remove(id) else _lockedIds.add(id)
        statusMessage = null
        return true
    }

    /**
     * 按锁定继续洗牌：整组一次应用。
     * 无可组合时不调用 apply；apply 返回 false 或抛错都算失败，
     * 勾选全部保留、已应用集合不变，不出现部分保存。
     */
    fun apply(applyAll: (lockedIds: Set<String>) -> Boolean): Boolean {
        if (!combinable) {
            statusMessage = noCombinationHint
            return false
        }
        val ok = runCatching { applyAll(lockedIds) }.getOrDefault(false)
        return if (ok) {
            appliedLockedIds = lockedIds
            statusMessage = null
            true
        } else {
            statusMessage = "应用失败，勾选都保留着，再试一次"
            false
        }
    }

    fun like() {
        liked = true
        statusMessage = "已喜欢这套"
    }

    /** 撤销喜欢回到原卡，锁定勾选原样保留。 */
    fun undoLike() {
        liked = false
        statusMessage = "已撤销，回到原卡"
    }
}

/** 设计图 18 的六件上衣，截图和测试共用同一套数据。 */
fun demoSelectorItems(): List<SelectorItem> = listOf(
    SelectorItem("top-knit-cream", "米白针织", "上衣", Category.TOP, "针织", Season.SPRING, "春秋", "米白"),
    SelectorItem("top-shirt-stripe", "条纹衬衫", "上衣", Category.TOP, "衬衫", Season.SPRING, "春秋", "蓝白"),
    SelectorItem("top-sweater-camel", "驼色毛衣", "上衣", Category.TOP, "针织", Season.SPRING, "春秋", "驼色"),
    SelectorItem("top-tee-white", "白T恤", "上衣", Category.TOP, "T恤", Season.SPRING, "春秋", "白色"),
    SelectorItem("top-denim-jacket", "牛仔外套", "上衣", Category.OUTERWEAR, "外套", Season.SPRING, "春秋", "牛仔蓝"),
    SelectorItem("top-turtle-black", "黑高领", "上衣", Category.TOP, "针织", Season.SPRING, "春秋", "黑色"),
)

/** 设计图 19 的三件：驼色大衣已锁定、米白针织未锁定、直筒牛仔裤已锁定。 */
fun demoLockItems(): List<LockItem> = listOf(
    LockItem("coat-camel", "驼色大衣", "外套"),
    LockItem("knit-cream", "米白针织", "上衣"),
    LockItem("jeans-straight", "直筒牛仔裤", "下装"),
)

val DemoLockedIds: Set<String> = setOf("coat-camel", "jeans-straight")
