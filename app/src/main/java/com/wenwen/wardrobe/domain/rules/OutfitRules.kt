package com.wenwen.wardrobe.domain.rules

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import kotlin.random.Random

/**
 * 领域规则唯一出处。界面只调用这里，不自己拼过滤和替换逻辑。
 * 依据：docs/design-spec.md 已定规则、docs/SPECS-DRAFT.md 状态与标签约束、
 * docs/IMPLEMENTATION-PLAN-DETAILED.md 批次 2 B2。
 */

/** 单品会被用到的三个入口。三处共用同一套四态过滤。 */
enum class OutfitSurface { RECOMMENDATION, WEEK_PLAN, SHUFFLE }

object EligibilityRules {
    /**
     * 只有可穿且未删除的单品能进推荐、周计划和洗牌。
     * 洗衣中和已收纳明确排除；待修补同样穿不了，一并排除。
     */
    fun isEligible(item: WardrobeItem): Boolean =
        item.deletedAt == null && item.status == ItemStatus.WEARABLE

    fun eligibleItems(items: List<WardrobeItem>, surface: OutfitSurface): List<WardrobeItem> =
        items.filter { isEligible(it) }

    /** 一套搭配是否还能用：每件都在衣橱里且可穿。缺件或有洗衣中、已收纳、待修补、已删除都不可用。 */
    fun isOutfitUsable(outfit: Outfit, itemsById: Map<String, WardrobeItem>): Boolean =
        outfit.deletedAt == null &&
            outfit.itemIds.isNotEmpty() &&
            outfit.itemIds.all { id -> itemsById[id]?.let { isEligible(it) } == true }
}

object LockRules {
    /** 锁定或取消锁定一件。单品不在搭配内时抛 IllegalArgumentException。 */
    fun toggleLock(outfit: Outfit, itemId: String): Outfit {
        require(itemId in outfit.itemIds) { "要锁定的单品不在这套搭配里" }
        val locked = if (itemId in outfit.lockedItemIds) {
            outfit.lockedItemIds - itemId
        } else {
            outfit.lockedItemIds + itemId
        }
        return outfit.copy(lockedItemIds = locked)
    }

    /**
     * 把一件未锁定单品换成另一件。锁定的不许换；新单品必须可穿、
     * 同分类、不在这套里。换完锁定集合不变。
     */
    fun replaceItem(outfit: Outfit, oldItemId: String, newItem: WardrobeItem, oldItem: WardrobeItem): Outfit {
        require(oldItemId in outfit.itemIds) { "要换的单品不在这套搭配里" }
        check(oldItemId !in outfit.lockedItemIds) { "锁定的单品不能替换，先取消锁定" }
        require(newItem.id.isNotBlank() && newItem.id !in outfit.itemIds) { "新单品已经在这套搭配里" }
        require(EligibilityRules.isEligible(newItem)) { "新单品现在不可穿，不能换进来" }
        require(newItem.category == oldItem.category) { "只能换同分类的单品" }
        return outfit.copy(
            itemIds = outfit.itemIds.map { if (it == oldItemId) newItem.id else it },
        )
    }

    /**
     * 洗牌或 AI 补全时重组一套：锁定单品原位不动，未锁定位置从候选池里
     * 换同分类可穿单品。候选不够时保留原单品，不凑不可穿的进来。
     * random 可注入种子，测试和复现都靠它。
     */
    fun reshuffle(
        outfit: Outfit,
        itemsById: Map<String, WardrobeItem>,
        candidatePool: List<WardrobeItem>,
        random: Random = Random.Default,
    ): Outfit {
        val pool = candidatePool.filter { EligibilityRules.isEligible(it) }
        val used = outfit.lockedItemIds.toMutableSet()
        val newIds = outfit.itemIds.map { id ->
            if (id in outfit.lockedItemIds) {
                id
            } else {
                val current = itemsById[id]
                val options = pool.filter {
                    it.id !in used && it.id != id &&
                        (current == null || it.category == current.category)
                }
                val picked = if (options.isEmpty()) null else options[random.nextInt(options.size)]
                if (picked == null) {
                    used += id
                    id
                } else {
                    used += picked.id
                    picked.id
                }
            }
        }
        return outfit.copy(itemIds = newIds)
    }
}

object TagRules {
    /** 必填标签上限，和入库校验共用同一个数，界面和仓库双重拦截。 */
    const val MAX_TAGS = WardrobeValidation.MAX_TAGS

    /** 录入时先整理：去首尾空格、丢空标签、去重，保持填写顺序。 */
    fun normalizeTags(raw: List<String>): List<String> =
        raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** 整理后超过上限直接拦下，不静默截断，免得朋友以为标签都存上了。 */
    fun validateTags(raw: List<String>): List<String> {
        val tags = normalizeTags(raw)
        require(tags.size <= MAX_TAGS) { "标签最多 $MAX_TAGS 个" }
        require(tags.none { it.contains(',') }) { "标签不能含逗号" }
        return tags
    }

    fun canAddTag(current: List<String>): Boolean = normalizeTags(current).size < MAX_TAGS
}

/** 收藏和喜欢分开：收藏是主动存下的整套，喜欢是洗牌右滑存下的，两个列表不合并。 */
enum class CollectionKind { FAVORITE, LIKE }

data class SavedOutfitRef(val outfitId: String, val kind: CollectionKind, val savedAt: Long)

object CollectionRules {
    /** 按来源拆成两个列表，各自按保存时间倒序。 */
    fun partition(refs: List<SavedOutfitRef>): Map<CollectionKind, List<SavedOutfitRef>> =
        CollectionKind.entries.associateWith { kind ->
            refs.filter { it.kind == kind }.sortedByDescending { it.savedAt }
        }
}

object WearStatsRules {
    /** 闲置门槛：这么多天没穿算闲置。只温和提示，不用愧疚话术。 */
    const val IDLE_THRESHOLD_DAYS = 90L
    private const val DAY_MS = 86_400_000L

    /**
     * 利用率口径只在这里定义：穿过次数除以拥有天数，上限 1。
     * 录入时间缺失或在未来时数据不足，返回 null，界面显示暂无，不编数字。
     */
    fun utilizationRate(item: WardrobeItem, todayEpochDay: Long): Double? {
        if (item.createdAt <= 0L) return null
        val ownedDays = todayEpochDay - item.createdAt / DAY_MS
        if (ownedDays < 0L) return null
        return (item.wearCount.toDouble() / maxOf(1L, ownedDays)).coerceIn(0.0, 1.0)
    }

    /** 闲置天数：从上次穿着算，没穿过从录入算。录入时间缺失返回 null。 */
    fun idleDays(item: WardrobeItem, todayEpochDay: Long): Long? {
        val baseMs = item.lastWornAt ?: item.createdAt
        if (baseMs <= 0L) return null
        return maxOf(0L, todayEpochDay - baseMs / DAY_MS)
    }

    /** 闲置列表：只看可穿单品，闲置最久排前面。 */
    fun idleItems(items: List<WardrobeItem>, todayEpochDay: Long): List<WardrobeItem> =
        items
            .filter { EligibilityRules.isEligible(it) }
            .mapNotNull { item -> idleDays(item, todayEpochDay)?.let { days -> item to days } }
            .filter { it.second >= IDLE_THRESHOLD_DAYS }
            .sortedWith(compareByDescending<Pair<WardrobeItem, Long>> { it.second }.thenBy { it.first.id })
            .map { it.first }

    /** 搭配部位顺序，本地规则和补全共用。 */
    val SLOT_ORDER: List<Category> = listOf(
        Category.TOP, Category.DRESS, Category.BOTTOM,
        Category.OUTERWEAR, Category.SHOES, Category.BAG, Category.ACCESSORY, Category.OTHER,
    )
}
