package com.wenwen.wardrobe.ui.flowselector

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.match.MatchItem
import com.wenwen.wardrobe.ui.match.matchSlotFor

/**
 * 18 单品选择器 + 19 锁定抽屉的状态与纯逻辑（Issue #86）。
 *
 * 规则来源 docs/FLOW-DESIGN-SPEC.md 18/19 节与通用规则：
 * 18 锁定部位不动、搜索加品类季节筛选、单选描边加勾、
 * 无结果去衣橱或清筛选、提交前复查可用性、图片失败仍显示名称、
 * 返回不改原搭配、长列表位置恢复。
 * 19 底部抽屉多件锁定、无可组合提示解锁、解除即时生效、
 * 应用失败保留勾选不部分保存、喜欢撤销回原卡、手势与纵向滚动不冲突。
 * 生产候选由宿主从 Room 未删除单品映射（Issue #165/#166），演示数据只由
 * 调用方显式注入并带演示徽标。本文件不接导航、不碰数据层。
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

/**
 * 筛选胶囊一项。category、categoryLabel 与 season 都为空表示全部。
 * 真实筛选按 category 判定，categoryLabel 只给演示数据的子品类词。
 */
data class SelectorFilter(
    val label: String,
    val categoryLabel: String? = null,
    val season: Season? = null,
    val category: Category? = null,
)

/** 设计图 18 的筛选胶囊：全部、针织、衬衫、春秋。只给演示数据与旧测试。 */
val DemoSelectorFilters: List<SelectorFilter> = listOf(
    SelectorFilter("全部"),
    SelectorFilter("针织", categoryLabel = "针织"),
    SelectorFilter("衬衫", categoryLabel = "衬衫"),
    SelectorFilter("春秋", season = Season.SPRING),
)

/** 真实分类中文名。部位名是搭配五部位，分类名保留裙装、包等真实分类。 */
fun Category.selectorCategoryLabel(): String = when (this) {
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.OUTERWEAR -> "外套"
    Category.SHOES -> "鞋"
    Category.BAG -> "包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER -> "其他"
}

/**
 * Room 单品到选择器候选的唯一映射（Issue #166）：部位走搭配页同一
 * matchSlotFor 口径，分类保留真实分类，季节保留集合，照片只带哈希，
 * 不补演示图。宿主生产路径直接映射未删除单品，与搭配池同源。
 */
fun WardrobeItem.toSelectorItem(): SelectorItem {
    val seasonSet = seasons.toSet()
    return SelectorItem(
        id = id,
        name = name,
        slotLabel = matchSlotFor(category).label,
        category = category,
        categoryLabel = category.selectorCategoryLabel(),
        season = seasonSet.firstOrNull() ?: Season.ALL_SEASON,
        seasonLabel = seasonSet.takeIf { it.isNotEmpty() }
            ?.sortedBy { it.ordinal }
            ?.joinToString("、") { it.selectorLabel() }
            ?: "四季",
        colorName = colorName.orEmpty(),
        photoHash = photoHash.takeIf { it.isNotBlank() },
        seasons = seasonSet,
    )
}

/** 演示搭配池到选择器候选的映射，只在显式演示会话用，带演示图。 */
fun MatchItem.toSelectorItem(): SelectorItem = SelectorItem(
    id = id,
    name = name,
    slotLabel = slot.label,
    category = category,
    categoryLabel = category.selectorCategoryLabel(),
    season = Season.ALL_SEASON,
    seasonLabel = "四季",
    colorName = detail.substringBefore(" ·"),
    photoHash = photoHash,
    imageRes = imageRes,
)

/**
 * 按目标部位候选动态生成筛选胶囊（Issue #166）：全部，加部位内真实
 * 子分类（多于一种才出现，如下装部位的下装与连衣裙、配饰部位的包
 * 与配饰），再加候选中实际出现的季节（春夏秋冬四季固定顺序）。
 * 不生成恒等冗余的部位名胶囊，也不生成选不到任何单品的季节胶囊。
 */
fun selectorFiltersFor(
    items: List<SelectorItem>,
    targetSlotLabel: String,
): List<SelectorFilter> {
    val slotItems = items.filter { it.slotLabel == targetSlotLabel }
    val categories = slotItems.map { it.category }.distinct()
        .sortedBy { it.ordinal }
    val seasonsPresent = Season.entries.filter { season ->
        slotItems.any { season in it.effectiveSeasons }
    }
    return buildList {
        add(SelectorFilter("全部"))
        if (categories.size > 1) {
            categories.forEach { category ->
                add(
                    SelectorFilter(
                        category.selectorCategoryLabel(),
                        category = category,
                    ),
                )
            }
        }
        seasonsPresent.forEach { season ->
            add(SelectorFilter(season.selectorLabel(), season = season))
        }
    }
}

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

    data class Content(
        val items: List<SelectorItem>,
        /** 有旧数据但这次没读成功时的提示，内容仍是上次读到的真实单品。 */
        val warning: String? = null,
    ) : SelectorUiState
}

/**
 * 生产选择器状态判定（Issue #166），与搭配页 matchUiState 同口径：
 * 首帧未到是加载，读失败且没有可用数据是错误，有旧数据保留内容
 * 并明示没更新，空衣橱是内容空列表由页面给录入引导。
 * 任何分支都不塞演示数据。演示会话由宿主显式开启，不走这里。
 */
fun selectorUiState(
    items: List<WardrobeItem>?,
    loadFailed: Boolean,
    refreshing: Boolean = false,
): SelectorUiState = when {
    items == null && loadFailed ->
        SelectorUiState.Error("衣橱没读出来，请再试一次。")
    items == null -> SelectorUiState.Loading
    items.isEmpty() && loadFailed ->
        SelectorUiState.Error("衣橱没读出来，请再试一次。")
    items.isEmpty() && refreshing -> SelectorUiState.Loading
    loadFailed -> SelectorUiState.Content(
        items = items.map(WardrobeItem::toSelectorItem),
        warning = "显示的是上次读到的单品",
    )
    else -> SelectorUiState.Content(items.map(WardrobeItem::toSelectorItem))
}

/**
 * 18 选择器纯逻辑。
 * 候选先限定目标部位，再叠搜索与筛选。
 * 返回不调用 submit 就不改原搭配。
 */
class ItemSelectorController(
    items: List<SelectorItem>,
    val targetSlotLabel: String,
    lockedItemIds: Set<String> = emptySet(),
    filters: List<SelectorFilter> = listOf(SelectorFilter("全部")),
    initialSelectedId: String? = null,
    /** 目标部位本身已锁定：选择和提交都拒绝，锁定部位不动（codex B 评审 P1）。 */
    targetLocked: Boolean = false,
) {
    private var pool: List<SelectorItem> = items

    /** 当前锁定集合，宿主会话变化时经 updateLockedIds 同步，提交原样带回。 */
    var lockedItemIds: Set<String> = lockedItemIds
        private set

    /** 当前筛选胶囊，候选池变化时经 updateFilters 同步。 */
    var filters: List<SelectorFilter> = filters
        private set

    /** 目标部位是否已锁定，宿主会话变化时经 updateTargetLocked 同步。 */
    var targetLocked: Boolean = targetLocked
        private set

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
                (filter.category == null || item.category == filter.category) &&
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

    /**
     * 候选池变化后同步筛选胶囊（Issue #166）：当前胶囊还在就保留选中，
     * 不在了回到全部；搜索和选中不动，用户已输入的不因 Room 发射被清。
     */
    fun updateFilters(newFilters: List<SelectorFilter>) {
        require(newFilters.isNotEmpty()) { "筛选胶囊不能为空" }
        val current = filters.getOrNull(filterIndex)
        filters = newFilters
        filterIndex = current?.let { newFilters.indexOf(it) }
            ?.takeIf { it >= 0 } ?: 0
    }

    /** 同步宿主最新锁定集合，提交时原样带回，不动搜索筛选选中。 */
    fun updateLockedIds(ids: Set<String>) {
        lockedItemIds = ids
    }

    /** 同步目标部位锁定状态。锁定后选择和提交都拒绝。 */
    fun updateTargetLocked(locked: Boolean) {
        targetLocked = locked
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

/**
 * 锁定抽屉里的一件单品，来自当前搭配。生产条目 id 是真实单品 id、
 * 照片走 photoHash；imageRes 只给演示数据（Issue #166）。
 */
data class LockItem(
    val id: String,
    val name: String,
    val slotLabel: String,
    val imageFailed: Boolean = false,
    /** 真实照片内容哈希，宿主按 LIST 档解析文件；演示条目为空。 */
    val photoHash: String? = null,
    @DrawableRes val imageRes: Int? = null,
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

    /**
     * 无可组合时分档提示，不发送洗牌：没锁任何件仍无可组合说明
     * 衣橱暂时凑不出另一套，引导录入；已锁才提示解锁一件。
     */
    val noCombinationHint: String?
        get() = when {
            combinable -> null
            _lockedIds.isEmpty() ->
                "衣橱里暂时凑不出另一套，录入更多衣服再洗牌"
            else -> "锁得太满了，没有可组合的搭配，解锁一件试试"
        }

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

    /**
     * 宿主外部状态变化时同步（洗牌 reconcile 或 Room 发射改了锁定与
     * 喜欢）：以宿主最新集合为准，不拿抽屉旧勾选覆盖新会话状态。
     */
    fun syncExternalState(lockedIds: Set<String>, liked: Boolean) {
        _lockedIds.clear()
        _lockedIds.addAll(lockedIds.filter { it in itemIds })
        appliedLockedIds = lockedIds.intersect(itemIds)
        this.liked = liked
    }

    /** 界面已在别处显示状态时清掉提示，避免同一句出现两次。 */
    fun clearStatus() {
        statusMessage = null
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
