package com.wenwen.wardrobe.ui.wardrobe

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.today.GarmentKind

/**
 * 衣橱页分类胶囊。顺序和文案对基准图：全部、上衣、下装、外套、鞋包、配饰。
 * 鞋包合并鞋和包两类，裙装归下装，其余归配饰，映射只在这里定一次。
 */
enum class WardrobeFilter(val label: String, val categories: Set<Category>?) {
    ALL("全部", null),
    TOP("上衣", setOf(Category.TOP)),
    BOTTOM("下装", setOf(Category.BOTTOM, Category.DRESS)),
    OUTERWEAR("外套", setOf(Category.OUTERWEAR)),
    SHOES_BAG("鞋包", setOf(Category.SHOES, Category.BAG)),
    ACCESSORY("配饰", setOf(Category.ACCESSORY, Category.OTHER)),
}

/** 四态中文名。角标、长按菜单、筛选共用，不只靠颜色区分。 */
fun ItemStatus.label(): String = when (this) {
    ItemStatus.WEARABLE -> "可穿"
    ItemStatus.WASHING -> "洗衣中"
    ItemStatus.STORED -> "已收纳"
    ItemStatus.NEEDS_REPAIR -> "待修补"
}

/** 衣橱页单品展示模型。数据先模拟，接口形状按 B2 仓库预留，真照片接线后换图。 */
data class WardrobeEntry(
    val id: String,
    val name: String,
    val colorName: String,
    val sizeLabel: String? = null,
    val category: Category,
    val status: ItemStatus = ItemStatus.WEARABLE,
    val tags: List<String> = emptyList(),
    val kind: GarmentKind,
    /** 图示配色档位，和今日页一致：0 驼色、1 浅色、2 灰色、3 深色、4 蜜桃粉。 */
    val colorTier: Int = 0,
    @DrawableRes val imageRes: Int? = null,
) {
    /** 图下第二行，例如「驼色 · M」；没尺码只显示颜色。 */
    val detail: String get() = listOfNotNull(colorName, sizeLabel).joinToString(" · ")
}

/** 衣橱页四种状态互斥，判定在数据层，界面只负责显示。 */
sealed interface WardrobeUiState {
    data object Loading : WardrobeUiState

    /** 衣橱里一件衣服都没有，引导去录入。 */
    data object Empty : WardrobeUiState

    /** 读取失败。文案说日常话，界面给重试入口，不静默删数据。 */
    data class Error(val message: String) : WardrobeUiState

    data class Content(val entries: List<WardrobeEntry>) : WardrobeUiState
}

/** 网格为空的原因分开：搜索无结果、分类为空、状态筛选无结果，文案和出路各不同。 */
enum class WardrobeEmptyReason { SEARCH_NO_RESULT, CATEGORY_EMPTY, STATUS_FILTER_EMPTY }

/**
 * 衣橱页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：搜索按名称、颜色、标签匹配；分类、状态、搜索三条件叠加；
 * 长按改状态立刻生效；删除先移出列表并留撤销，撤销恢复原位置。
 */
class WardrobeController(entries: List<WardrobeEntry>) {
    private var entries: List<WardrobeEntry> = entries.toList()
    private var deleted: Pair<Int, WardrobeEntry>? = null

    var query: String = ""
        private set
    var filter: WardrobeFilter = WardrobeFilter.ALL
        private set

    /** 状态筛选，null 表示全部状态。 */
    var statusFilter: ItemStatus? = null
        private set

    val totalCount: Int get() = entries.size
    val hasDeletedToUndo: Boolean get() = deleted != null
    val deletedName: String? get() = deleted?.second?.name

    /** 当前三条件叠加后的可见单品，顺序保持录入顺序。 */
    val visibleEntries: List<WardrobeEntry>
        get() {
            val categories = filter.categories
            return entries.filter { entry ->
                (categories == null || entry.category in categories) &&
                    (statusFilter == null || entry.status == statusFilter) &&
                    matchesQuery(entry)
            }
        }

    private fun matchesQuery(entry: WardrobeEntry): Boolean {
        val keyword = query.trim()
        if (keyword.isEmpty()) return true
        return entry.name.contains(keyword, ignoreCase = true) ||
            entry.colorName.contains(keyword, ignoreCase = true) ||
            entry.tags.any { it.contains(keyword, ignoreCase = true) }
    }

    /** 可见为空时是哪种空。衣橱本身为空由 UiState.Empty 管，这里只管筛选结果。 */
    val emptyReason: WardrobeEmptyReason?
        get() {
            if (visibleEntries.isNotEmpty() || entries.isEmpty()) return null
            return when {
                query.isNotBlank() -> WardrobeEmptyReason.SEARCH_NO_RESULT
                statusFilter != null -> WardrobeEmptyReason.STATUS_FILTER_EMPTY
                else -> WardrobeEmptyReason.CATEGORY_EMPTY
            }
        }

    fun setQuery(value: String) {
        query = value
    }

    fun setFilter(value: WardrobeFilter) {
        filter = value
    }

    fun setStatusFilter(value: ItemStatus?) {
        statusFilter = value
    }

    /** 一键清除搜索和全部筛选，回到全部单品。 */
    fun clearAll() {
        query = ""
        filter = WardrobeFilter.ALL
        statusFilter = null
    }

    /** 长按改状态。找不到单品返回 false，界面恢复原样并提示。 */
    fun changeStatus(id: String, status: ItemStatus): Boolean {
        if (entries.none { it.id == id }) return false
        entries = entries.map { if (it.id == id) it.copy(status = status) else it }
        return true
    }

    /** 删除先移出列表，撤销时限内可恢复，恢复回原位置。 */
    fun delete(id: String): Boolean {
        val index = entries.indexOfFirst { it.id == id }
        if (index < 0) return false
        deleted = index to entries[index]
        entries = entries.filterNot { it.id == id }
        return true
    }

    fun undoDelete(): Boolean {
        val (index, entry) = deleted ?: return false
        entries = entries.toMutableList().apply { add(index.coerceAtMost(size), entry) }
        deleted = null
        return true
    }

    /** 撤销时限过了就真删，不再留恢复入口。 */
    fun confirmDelete() {
        deleted = null
    }
}

/** 演示数据共 24 件，带演示标签使用。首屏六件名称颜色尺码对设计包 02，其余复用演示图补齐件数，真数据接线后删除。 */
val demoWardrobeEntries: List<WardrobeEntry> = listOf(
    WardrobeEntry(
        id = "demo-coat", imageRes = R.drawable.demo_item_coat, name = "羊绒大衣", colorName = "驼色", sizeLabel = "M",
        category = Category.OUTERWEAR, tags = listOf("通勤", "保暖"),
        kind = GarmentKind.COAT, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-knit", imageRes = R.drawable.demo_item_knit, name = "针织打底", colorName = "奶白", sizeLabel = "M",
        category = Category.TOP, tags = listOf("打底", "柔软"),
        kind = GarmentKind.TOP, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-trousers", imageRes = R.drawable.demo_item_trousers, name = "直筒西裤", colorName = "浅灰", sizeLabel = "M",
        category = Category.BOTTOM, tags = listOf("通勤"),
        kind = GarmentKind.BOTTOM, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-shirt", imageRes = R.drawable.demo_item_shirt, name = "衬衫", colorName = "白色", sizeLabel = "M",
        category = Category.TOP, status = ItemStatus.WASHING, tags = listOf("通勤"),
        kind = GarmentKind.TOP, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-skirt", imageRes = R.drawable.demo_item_skirt, name = "半身长裙", colorName = "黑色", sizeLabel = "M",
        category = Category.DRESS, tags = listOf("约会"),
        kind = GarmentKind.DRESS, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-loafers", imageRes = R.drawable.demo_item_loafers, name = "乐福鞋", colorName = "黑色", sizeLabel = "37",
        category = Category.SHOES, tags = listOf("通勤"),
        kind = GarmentKind.SHOES, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-tote", imageRes = R.drawable.demo_item_tote, name = "小号托特包", colorName = "燕麦棕",
        category = Category.BAG, tags = listOf("通勤"),
        kind = GarmentKind.BAG, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-cardigan", imageRes = R.drawable.demo_item_cardigan, name = "针织开衫", colorName = "燕麦色", sizeLabel = "M",
        category = Category.TOP, status = ItemStatus.STORED, tags = listOf("春秋"),
        kind = GarmentKind.TOP, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-sneakers", imageRes = R.drawable.demo_item_sneakers, name = "小白鞋", colorName = "白色", sizeLabel = "37",
        category = Category.SHOES, tags = listOf("休闲"),
        kind = GarmentKind.SHOES, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-scarf", imageRes = R.drawable.demo_item_scarf, name = "羊毛围巾", colorName = "蜜桃粉",
        category = Category.ACCESSORY, tags = listOf("保暖"),
        kind = GarmentKind.BAG, colorTier = 4,
    ),
    WardrobeEntry(
        id = "demo-blazer", imageRes = R.drawable.demo_item_blazer, name = "西装外套", colorName = "深灰", sizeLabel = "M",
        category = Category.OUTERWEAR, status = ItemStatus.NEEDS_REPAIR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-jeans", imageRes = R.drawable.demo_item_jeans, name = "直筒牛仔裤", colorName = "深蓝", sizeLabel = "27",
        category = Category.BOTTOM, tags = listOf("休闲"),
        kind = GarmentKind.BOTTOM, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-cream-coat", imageRes = R.drawable.demo_item_coat, name = "米色长外套", colorName = "米色", sizeLabel = "M",
        category = Category.OUTERWEAR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-rib-knit", imageRes = R.drawable.demo_item_knit, name = "罗纹针织衫", colorName = "燕麦色", sizeLabel = "M",
        category = Category.TOP, tags = listOf("打底"),
        kind = GarmentKind.TOP, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-wool-trousers", imageRes = R.drawable.demo_item_trousers, name = "羊毛西裤", colorName = "深灰", sizeLabel = "M",
        category = Category.BOTTOM, tags = listOf("通勤"),
        kind = GarmentKind.BOTTOM, colorTier = 3,
    ),
    WardrobeEntry(
        id = "demo-blue-shirt", imageRes = R.drawable.demo_item_shirt, name = "蓝条纹衬衫", colorName = "浅蓝", sizeLabel = "M",
        category = Category.TOP, tags = listOf("通勤"),
        kind = GarmentKind.TOP, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-pleat-skirt", imageRes = R.drawable.demo_item_skirt, name = "百褶长裙", colorName = "驼色", sizeLabel = "M",
        category = Category.DRESS, tags = listOf("约会"),
        kind = GarmentKind.DRESS, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-brown-loafers", imageRes = R.drawable.demo_item_loafers, name = "棕色乐福鞋", colorName = "棕色", sizeLabel = "37",
        category = Category.SHOES, tags = listOf("通勤"),
        kind = GarmentKind.SHOES, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-canvas-tote", imageRes = R.drawable.demo_item_tote, name = "帆布托特包", colorName = "奶白色",
        category = Category.BAG, tags = listOf("休闲"),
        kind = GarmentKind.BAG, colorTier = 1,
    ),
    WardrobeEntry(
        id = "demo-pink-cardigan", imageRes = R.drawable.demo_item_cardigan, name = "粉色开衫", colorName = "蜜桃粉", sizeLabel = "M",
        category = Category.TOP, status = ItemStatus.STORED, tags = listOf("春秋"),
        kind = GarmentKind.TOP, colorTier = 4,
    ),
    WardrobeEntry(
        id = "demo-running-sneakers", imageRes = R.drawable.demo_item_sneakers, name = "运动鞋", colorName = "浅灰", sizeLabel = "37",
        category = Category.SHOES, tags = listOf("休闲"),
        kind = GarmentKind.SHOES, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-plaid-scarf", imageRes = R.drawable.demo_item_scarf, name = "格纹围巾", colorName = "驼色",
        category = Category.ACCESSORY, tags = listOf("保暖"),
        kind = GarmentKind.BAG, colorTier = 0,
    ),
    WardrobeEntry(
        id = "demo-gray-blazer", imageRes = R.drawable.demo_item_blazer, name = "灰色西装", colorName = "浅灰", sizeLabel = "M",
        category = Category.OUTERWEAR, tags = listOf("通勤"),
        kind = GarmentKind.COAT, colorTier = 2,
    ),
    WardrobeEntry(
        id = "demo-white-jeans", imageRes = R.drawable.demo_item_jeans, name = "白色牛仔裤", colorName = "白色", sizeLabel = "27",
        category = Category.BOTTOM, tags = listOf("休闲"),
        kind = GarmentKind.BOTTOM, colorTier = 1,
    ),
)
