package com.wenwen.wardrobe.ui.match

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.LocalRuleRecommender
import com.wenwen.wardrobe.domain.rules.RecommendationRequest
import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.ui.today.GarmentKind

/** 搭配页五个部位，顺序和设计图一致：上衣、下装、外套、鞋、配饰。 */
enum class MatchSlot(val label: String, val category: Category) {
    TOP("上衣", Category.TOP),
    BOTTOM("下装", Category.BOTTOM),
    OUTERWEAR("外套", Category.OUTERWEAR),
    SHOES("鞋", Category.SHOES),
    ACCESSORY("配饰", Category.ACCESSORY),
}

/** 搭配页单品展示模型。数据先模拟，接口形状按 B2 仓库预留。 */
data class MatchItem(
    val id: String,
    val slot: MatchSlot,
    val name: String,
    val detail: String,
    val kind: GarmentKind,
    /** 图示配色档位，0 驼色、1 浅色、2 灰色、3 深色、4 蜜桃粉，只引用令牌色。 */
    val colorTier: Int = 0,
    @DrawableRes val imageRes: Int? = null,
)

/**
 * 搭配池单品转推荐候选单品。演示池与真实池同一形状进推荐请求，
 * photoHash 用演示图资源或 id 占位，只作候选标识不入库。
 */
internal fun MatchItem.toCandidateItem(): WardrobeItem = WardrobeItem(
    id = id,
    name = name,
    category = slot.category,
    colorName = detail,
    photoHash = imageRes?.toString() ?: id,
)

/** 搭配页状态互斥：加载、衣橱为空、补全失败保留已选、有内容。 */
sealed interface MatchUiState {
    data object Loading : MatchUiState

    /** 衣橱没有单品时引导录入，不硬凑搭配。 */
    data object EmptyWardrobe : MatchUiState

    /** AI 补全失败保留已选单品，可以重试。 */
    data class Error(val message: String) : MatchUiState

    data object Content : MatchUiState
}

/**
 * 搭配页交互状态。纯逻辑不依赖界面，方便单元测试。
 * 规则：锁定的单品在 AI 补全和随机替换时不动，未锁定的才换；
 * 部位选择列出候选单品；完成度随已选部位同步；
 * 补全失败不改任何已选；保存要求五个部位都选齐。
 */
class MatchController(
    pool: List<MatchItem>,
    initialSelections: Map<MatchSlot, MatchItem?> = emptyMap(),
    initialLocked: Set<MatchSlot> = emptySet(),
) {
    private val pool: List<MatchItem> = pool.toList()

    private val selections = MatchSlot.entries.associateWith { slot ->
        // 初始选择和 replace 同一口径：部位对不上就不算已选
        initialSelections[slot]?.takeIf { it.slot == slot }
    }.toMutableMap()

    private val locked = initialLocked
        .filter { selections[it] != null }
        .toMutableSet()

    var saved: Boolean = false
        private set

    /**
     * 穿了记录的后台信号，宿主持续观察穿着仓储聚合后注入（Issue #132）。
     * AI 补全构造推荐请求时传入，只影响排序，不在界面展示次数。
     */
    var wearSignals: Map<String, WearSignal> = emptyMap()

    fun itemOf(slot: MatchSlot): MatchItem? = selections[slot]

    fun isLocked(slot: MatchSlot): Boolean = slot in locked

    val selectedCount: Int get() = selections.values.count { it != null }

    val lockedCount: Int get() = locked.size

    /** 搭配完成度百分比，已选部位除以五个部位。 */
    val completionPercent: Int get() = selectedCount * 100 / MatchSlot.entries.size

    val isComplete: Boolean get() = selectedCount == MatchSlot.entries.size

    /** 某部位的可选单品。 */
    fun optionsOf(slot: MatchSlot): List<MatchItem> =
        pool.filter { it.slot == slot }

    /** 锁定或取消锁定。空部位不能锁定，返回 false。 */
    fun toggleLock(slot: MatchSlot): Boolean {
        if (selections[slot] == null) return false
        if (slot in locked) locked.remove(slot) else locked.add(slot)
        saved = false
        return true
    }

    /**
     * 把某部位换成指定单品。锁定的部位不许换；新单品必须同部位。
     * 成功返回 true，失败不改当前选择。
     */
    fun replace(slot: MatchSlot, item: MatchItem): Boolean {
        if (slot in locked) return false
        if (item.slot != slot) return false
        selections[slot] = item
        saved = false
        return true
    }

    /** 同部位轮换到下一件单品。锁定、空部位或没有备选时返回 false。 */
    fun rotate(slot: MatchSlot): Boolean {
        if (slot in locked) return false
        val current = selections[slot] ?: return false
        val options = optionsOf(slot)
        if (options.size < 2) return false
        val index = options.indexOfFirst { it.id == current.id }
        val next = options[(index + 1).mod(options.size)]
        selections[slot] = next
        saved = false
        return true
    }

    /**
     * AI 补全走推荐请求管线（Issue #132）：候选池转单品、锁定件进
     * lockedItemIds、穿着后台信号进 wearSignals、当前已选集合进
     * excludedOutfitKeys，本地规则产出一套后映射回五部位。
     * 排除当前套保证已选最优时也轮换到下一套，不原地不动；
     * 空部位由推荐套补齐。锁定的原位不动。fail 为真模拟补全失败，
     * 已选全部保留，返回 false；全锁定、候选凑不齐一套或推荐套
     * 与已选相同也返回 false，不清除已保存状态。
     */
    fun aiComplete(fail: Boolean = false): Boolean {
        if (fail) return false
        if (MatchSlot.entries.all { it in locked }) return false
        val before = selections.toMap()
        val savedBefore = saved
        val currentIds = selections.values.filterNotNull().map { it.id }
        val request = RecommendationRequest(
            candidateItems = pool.map { it.toCandidateItem() },
            lockedItemIds = locked.mapNotNull { selections[it]?.id },
            excludedOutfitKeys = if (currentIds.isEmpty()) {
                emptySet()
            } else {
                setOf(currentIds.sorted().joinToString(","))
            },
            count = 1,
            wearSignals = wearSignals,
        )
        val outfit = LocalRuleRecommender.recommend(request).firstOrNull()
            ?: return false
        val poolById = pool.associateBy { it.id }
        val recommendedBySlot = outfit.itemIds
            .mapNotNull { poolById[it] }
            .associateBy { it.slot }
        MatchSlot.entries.forEach { slot ->
            if (slot in locked) return@forEach
            recommendedBySlot[slot]?.let { selections[slot] = it }
        }
        // 推荐套与已选相同（无可换选项）时搭配没变：
        // 不清除已保存，返回 false 让界面如实提示
        val changed = selections != before
        saved = if (changed) false else savedBefore
        return changed
    }

    /** 随机换一件模拟：换第一个未锁定的已选部位，全部锁定或全空时返回 false。 */
    fun randomReplaceOne(): Boolean {
        val slot = MatchSlot.entries.firstOrNull {
            it !in locked && selections[it] != null && optionsOf(it).size >= 2
        } ?: return false
        return rotate(slot)
    }

    /** 保存搭配。五个部位选齐才保存成功，没选齐返回 false。 */
    fun save(): Boolean {
        if (!isComplete) return false
        saved = true
        return true
    }
}

/** 演示候选池，带演示标签使用。 */
val demoMatchPool: List<MatchItem> = listOf(
    MatchItem("top-knit", MatchSlot.TOP, "针织打底", "奶白", GarmentKind.TOP, colorTier = 1, imageRes = R.drawable.demo_item_knit),
    MatchItem("top-stripe", MatchSlot.TOP, "条纹衬衫", "蓝白", GarmentKind.TOP, colorTier = 2, imageRes = R.drawable.demo_alt_stripe_shirt),
    MatchItem("top-peach", MatchSlot.TOP, "蜜桃针织", "蜜桃粉", GarmentKind.TOP, colorTier = 4, imageRes = R.drawable.demo_alt_peach_knit),
    MatchItem(
        "top-washing", MatchSlot.TOP, "白衬衫", "白色", GarmentKind.TOP,
        colorTier = 1, imageRes = R.drawable.demo_item_shirt),
    MatchItem("bottom-trousers", MatchSlot.BOTTOM, "直筒西裤", "浅灰", GarmentKind.BOTTOM, colorTier = 2, imageRes = R.drawable.demo_item_trousers),
    MatchItem("bottom-jeans", MatchSlot.BOTTOM, "直筒牛仔裤", "深蓝", GarmentKind.BOTTOM, colorTier = 3, imageRes = R.drawable.demo_alt_jeans),
    MatchItem("bottom-skirt", MatchSlot.BOTTOM, "针织半裙", "奶白", GarmentKind.DRESS, colorTier = 1, imageRes = R.drawable.demo_alt_cream_skirt),
    MatchItem("outer-coat", MatchSlot.OUTERWEAR, "羊绒大衣", "驼色", GarmentKind.COAT, colorTier = 0, imageRes = R.drawable.demo_item_coat),
    MatchItem("outer-blazer", MatchSlot.OUTERWEAR, "深灰西装", "深灰", GarmentKind.COAT, colorTier = 3, imageRes = R.drawable.demo_item_blazer),
    MatchItem("outer-cardigan", MatchSlot.OUTERWEAR, "针织开衫", "奶白", GarmentKind.COAT, colorTier = 1, imageRes = R.drawable.demo_item_cardigan),
    MatchItem("shoes-loafers", MatchSlot.SHOES, "乐福鞋", "黑色", GarmentKind.SHOES, colorTier = 3, imageRes = R.drawable.demo_item_loafers),
    MatchItem("shoes-white", MatchSlot.SHOES, "小白鞋", "白色", GarmentKind.SHOES, colorTier = 1, imageRes = R.drawable.demo_alt_sneakers),
    MatchItem("shoes-maryjane", MatchSlot.SHOES, "玛丽珍鞋", "驼色", GarmentKind.SHOES, colorTier = 0, imageRes = R.drawable.demo_alt_maryjanes),
    MatchItem("bag-tote", MatchSlot.ACCESSORY, "小号托特包", "燕麦棕", GarmentKind.BAG, colorTier = 0, imageRes = R.drawable.demo_item_tote),
    MatchItem("bag-canvas", MatchSlot.ACCESSORY, "帆布包", "米白", GarmentKind.BAG, colorTier = 1, imageRes = R.drawable.demo_alt_canvas_bag),
    MatchItem("bag-underarm", MatchSlot.ACCESSORY, "腋下包", "黑色", GarmentKind.BAG, colorTier = 3, imageRes = R.drawable.demo_alt_underarm_bag),
)

/**
 * 演示初始搭配，对齐设计图：五件选齐，上衣锁定。
 * emptySlot 指定一个空部位时，该部位未选择，用来展示空部位引导。
 */
fun demoMatchController(emptySlot: MatchSlot? = null): MatchController {
    fun firstOf(slot: MatchSlot): MatchItem? =
        if (slot == emptySlot) null else demoMatchPool.first { it.slot == slot }
    return MatchController(
        pool = demoMatchPool,
        initialSelections = MatchSlot.entries.associateWith { firstOf(it) },
        initialLocked = if (emptySlot == MatchSlot.TOP) emptySet() else setOf(MatchSlot.TOP),
    )
}
