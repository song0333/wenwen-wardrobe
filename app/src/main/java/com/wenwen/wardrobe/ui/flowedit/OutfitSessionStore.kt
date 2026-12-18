package com.wenwen.wardrobe.ui.flowedit

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.match.demoMatchPool

/**
 * 已保存搭配的会话真源（Issue #126 线 B，codex high 方案定版）。
 *
 * 当前阶段收藏、喜欢、周计划与 22 共用这一份会话数据：同一 outfitId
 * 在三处是同一套，22 里换一件或 AI 补回写后，三处重新解析看到同一结果。
 * 数据由演示池 seed，带演示口径，只在内存会话内回写，不宣称已持久化；
 * 真实数据层接线后换仓储数据源，失效判定与回写接口不变。
 *
 * 失效判定：搭配内任一单品 status 不是可穿、deletedAt 非空或 id 查不到，
 * 这套即失效。搭配本身查不到或已删除走搭配缺失态，来源卡不静默消失。
 */
data class SessionItem(
    val id: String,
    val name: String,
    val category: Category,
    val status: ItemStatus = ItemStatus.WEARABLE,
    val deletedAt: Long? = null,
) {
    val isUsable: Boolean get() = deletedAt == null && status == ItemStatus.WEARABLE
}

data class SessionOutfit(
    val id: String,
    val name: String,
    val itemIds: List<String>,
    val lockedItemIds: List<String> = emptyList(),
    val deletedAt: Long? = null,
)

class OutfitSessionStore(
    items: List<SessionItem>,
    outfits: List<SessionOutfit>,
    /** 每套搭配的受影响明示，如收藏 1 套、喜欢 1 套、周三计划。 */
    private val affectedLabels: Map<String, List<String>> = emptyMap(),
) {
    private val itemsById: Map<String, SessionItem> = items.associateBy { it.id }
    private val outfitsById: MutableMap<String, SessionOutfit> =
        outfits.associateBy { it.id }.toMutableMap()
    private val repairsByOutfit: MutableMap<String, MutableList<InvalidRepair>> =
        mutableMapOf()
    private val keptWaitingOutfits: MutableSet<String> = mutableSetOf()

    fun item(id: String): SessionItem? = itemsById[id]

    fun outfit(id: String): SessionOutfit? = outfitsById[id]

    /** 单品失效：查不到、已删除或不是可穿。 */
    fun isItemInvalid(itemId: String): Boolean {
        val item = itemsById[itemId] ?: return true
        return !item.isUsable
    }

    /** 搭配失效：搭配在且未删除，但有单品失效。 */
    fun isOutfitInvalid(outfitId: String): Boolean {
        val outfit = outfitsById[outfitId] ?: return false
        if (outfit.deletedAt != null) return false
        return outfit.itemIds.any { isItemInvalid(it) }
    }

    /**
     * 来源卡是否显示需要调整：搭配失效，或搭配查不到/已删除。
     * 后者点进去走搭配缺失态返回来源，不把卡静默删掉。
     */
    fun needsAdjustment(outfitId: String): Boolean {
        val outfit = outfitsById[outfitId] ?: return true
        return outfit.deletedAt != null || isOutfitInvalid(outfitId)
    }

    fun needsAdjustmentIds(outfitIds: Collection<String>): Set<String> =
        outfitIds.filter { needsAdjustment(it) }.toSet()

    fun isKeptWaiting(outfitId: String): Boolean = outfitId in keptWaitingOutfits

    fun repairsOf(outfitId: String): List<InvalidRepair> =
        repairsByOutfit[outfitId]?.toList() ?: emptyList()

    /** 解析 22 页面状态。搭配查不到/已删除返回缺失态，不造内容。 */
    fun resolveState(outfitId: String, notice: String? = null): InvalidUiState {
        val outfit = outfitsById[outfitId]
        if (outfit == null || outfit.deletedAt != null) {
            return InvalidUiState.OutfitMissing
        }
        return InvalidUiState.Content(
            items = outfit.itemIds.map { itemId ->
                val item = itemsById[itemId]
                if (item == null) {
                    // 查不到的单品没有名称和品类，不虚构；换一件无目标部位，
                    // 宿主明确提示，AI 补同样不猜品类。
                    InvalidOutfitItem(
                        id = itemId,
                        name = "查不到的单品",
                        deleted = true,
                        category = null,
                    )
                } else {
                    InvalidOutfitItem(
                        id = item.id,
                        name = item.name,
                        status = item.status,
                        deleted = item.deletedAt != null,
                        category = item.category,
                    )
                }
            },
            affectedLabels = affectedLabels[outfitId] ?: emptyList(),
            repairs = repairsOf(outfitId),
            keptWaiting = isKeptWaiting(outfitId),
            notice = notice,
        )
    }

    /**
     * 换一件的候选：同品类、可穿、未删除、不在当前搭配内，顺序稳定。
     * 旧单品查不到就没有品类，候选为空，不任意推荐其他品类。
     */
    fun candidatesFor(outfitId: String, oldItemId: String): List<SessionItem> {
        val outfit = outfitsById[outfitId] ?: return emptyList()
        if (outfit.deletedAt != null || oldItemId !in outfit.itemIds) return emptyList()
        val old = itemsById[oldItemId] ?: return emptyList()
        return itemsById.values.filter { candidate ->
            candidate.category == old.category &&
                candidate.isUsable &&
                candidate.id !in outfit.itemIds
        }
    }

    /**
     * 换一件回写：全部校验在 store 一次完成，原子更新。
     * 新单品必须存在、可穿、未删除、同品类、不与搭配内其他单品重复；
     * 旧单品是锁定项时 lockedItemIds 同步换成新单品。
     * 任一不满足返回 false 且不改搭配。
     */
    fun replaceItem(outfitId: String, oldItemId: String, newItemId: String): Boolean {
        val outfit = outfitsById[outfitId] ?: return false
        if (outfit.deletedAt != null || oldItemId !in outfit.itemIds) return false
        if (!isItemInvalid(oldItemId)) return false
        val candidate = candidatesFor(outfitId, oldItemId)
            .firstOrNull { it.id == newItemId } ?: return false
        val oldName = itemsById[oldItemId]?.name ?: "查不到的单品"
        outfitsById[outfitId] = outfit.copy(
            itemIds = outfit.itemIds.map { if (it == oldItemId) newItemId else it },
            lockedItemIds = outfit.lockedItemIds.map {
                if (it == oldItemId) newItemId else it
            },
        )
        repairsByOutfit.getOrPut(outfitId) { mutableListOf() }
            .add(InvalidRepair(oldItemId, oldName, candidate.id, candidate.name))
        keptWaitingOutfits.remove(outfitId)
        return true
    }

    /**
     * AI 补相近一件：补第一件失效单品，取同品类可穿候选第一件。
     * 当前是演示会话行为，页面带演示标记，不包装成真实 AI 或已持久化。
     * 无候选返回 null 且不改搭配，调用方明确提示失败。
     */
    fun aiFill(outfitId: String): SessionItem? {
        val outfit = outfitsById[outfitId] ?: return null
        if (outfit.deletedAt != null) return null
        val targetId = outfit.itemIds.firstOrNull { isItemInvalid(it) } ?: return null
        val candidate = candidatesFor(outfitId, targetId).firstOrNull() ?: return null
        return if (replaceItem(outfitId, targetId, candidate.id)) candidate else null
    }

    /** 先保留等恢复：只记录保留态，不改搭配、不标记已修复。 */
    fun keepWaiting(outfitId: String): Boolean {
        if (!isOutfitInvalid(outfitId)) return false
        keptWaitingOutfits.add(outfitId)
        return true
    }
}

/** 收藏、喜欢、周计划共用的失效演示套：白衬衫洗衣中，其余可穿。 */
const val DEMO_INVALID_OUTFIT_ID: String = "outfit-coat-commute"

/**
 * 演示会话 seed：单品来自搭配演示池（含洗衣中白衬衫 fixture），
 * 收藏第一套与喜欢第一套是同一 outfitId，周计划受影响明示含周三计划。
 * 生产周计划仍为空计划，不因此造计划卡；有计划数据注入时同一 id 进 22。
 */
fun demoOutfitSessionStore(): OutfitSessionStore = OutfitSessionStore(
    items = demoMatchPool.map { item ->
        SessionItem(
            id = item.id,
            name = item.name,
            category = item.slot.category,
            status = item.status,
        )
    },
    outfits = listOf(
        SessionOutfit(
            id = DEMO_INVALID_OUTFIT_ID,
            name = "驼色大衣通勤",
            itemIds = listOf(
                "outer-coat", "top-washing", "bottom-trousers", "shoes-loafers",
            ),
            lockedItemIds = listOf("outer-coat"),
        ),
        SessionOutfit(
            id = "outfit-knit-daily",
            name = "奶白针织日常",
            itemIds = listOf("top-knit", "bottom-jeans", "shoes-white"),
        ),
        SessionOutfit(
            id = "outfit-blazer-commute",
            name = "藏青西装通勤",
            itemIds = listOf(
                "outer-blazer", "top-stripe", "bottom-trousers", "shoes-loafers",
            ),
        ),
        SessionOutfit(
            id = "outfit-weekend",
            name = "周末轻松",
            itemIds = listOf("outer-cardigan", "bottom-skirt", "shoes-white"),
        ),
        SessionOutfit(
            id = "outfit-date",
            name = "温柔约会",
            itemIds = listOf("bottom-skirt", "outer-cardigan", "bag-tote"),
        ),
    ),
    affectedLabels = mapOf(
        DEMO_INVALID_OUTFIT_ID to listOf("收藏 1 套", "喜欢 1 套", "周三计划"),
    ),
)

/** 收藏页演示卡的 outfitId，宿主据此算需要调整集合。 */
val DEMO_FAVORITE_OUTFIT_IDS: List<String> = listOf(
    DEMO_INVALID_OUTFIT_ID, "outfit-knit-daily", "outfit-blazer-commute",
)

/** 喜欢页演示卡的 outfitId，第一套与收藏共用同一套。 */
val DEMO_LIKE_OUTFIT_IDS: List<String> = listOf(
    DEMO_INVALID_OUTFIT_ID, "outfit-weekend", "outfit-date",
)

/** 品类中文名，22 换一件定选择器目标部位用。 */
fun Category.flowLabel(): String = when (this) {
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.OUTERWEAR -> "外套"
    Category.SHOES -> "鞋"
    Category.BAG -> "包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER -> "单品"
}
