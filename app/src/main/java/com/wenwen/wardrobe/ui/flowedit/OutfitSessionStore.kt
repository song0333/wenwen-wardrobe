package com.wenwen.wardrobe.ui.flowedit

import com.wenwen.wardrobe.ui.match.demoMatchPool

/**
 * 已保存搭配的会话真源（Issue #126 线 B，Issue #132 减法后收拢）。
 *
 * 收藏与喜欢共用这一份会话数据：同一 outfitId 在两处是同一套，
 * 但收藏与喜欢是两个列表，移除一处不影响另一处（移除只记在对应列表）。
 * 数据由演示池 seed，带演示口径，只在内存会话内回写，不宣称已持久化；
 * 真实数据层接线后换仓储数据源，判定接口不变。
 *
 * 失效判定只剩一种：搭配引用的单品已删除或查不到（状态四态已删除）。
 * 不再进失效搭配页，收藏/喜欢卡上直接提示并允许移除该套。
 */
data class SessionItem(
    val id: String,
    val name: String,
    val deletedAt: Long? = null,
)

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
) {
    private val itemsById: Map<String, SessionItem> = items.associateBy { it.id }
    private val outfitsById: Map<String, SessionOutfit> = outfits.associateBy { it.id }

    fun item(id: String): SessionItem? = itemsById[id]

    fun outfit(id: String): SessionOutfit? = outfitsById[id]

    /** 单品已删除或查不到。 */
    fun isItemMissing(itemId: String): Boolean {
        val item = itemsById[itemId] ?: return true
        return item.deletedAt != null
    }

    /**
     * 这套收藏/喜欢是否引用了已删单品：搭配查不到、已删除，
     * 或任一单品已删除/查不到，都算引用失效，卡上提示并允许移除。
     */
    fun hasMissingItem(outfitId: String): Boolean {
        val outfit = outfitsById[outfitId] ?: return true
        if (outfit.deletedAt != null) return true
        return outfit.itemIds.any { isItemMissing(it) }
    }

    fun missingItemOutfitIds(outfitIds: Collection<String>): Set<String> =
        outfitIds.filter { hasMissingItem(it) }.toSet()
}

/** 收藏、喜欢共用的演示套：其中一件单品已删除，卡上提示移除。 */
const val DEMO_MISSING_ITEM_OUTFIT_ID: String = "outfit-coat-commute"

/**
 * 演示会话 seed：单品来自搭配演示池，白衬衫标为已删除，
 * 收藏第一套与喜欢第一套是同一 outfitId，两处都提示有单品已删除。
 */
fun demoOutfitSessionStore(): OutfitSessionStore = OutfitSessionStore(
    items = demoMatchPool.map { item ->
        SessionItem(
            id = item.id,
            name = item.name,
            deletedAt = if (item.id == "top-washing") 1L else null,
        )
    },
    outfits = listOf(
        SessionOutfit(
            id = DEMO_MISSING_ITEM_OUTFIT_ID,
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
)

/** 收藏页演示卡的 outfitId，宿主据此算引用已删单品集合。 */
val DEMO_FAVORITE_OUTFIT_IDS: List<String> = listOf(
    DEMO_MISSING_ITEM_OUTFIT_ID, "outfit-knit-daily", "outfit-blazer-commute",
)

/** 喜欢页演示卡的 outfitId，第一套与收藏共用同一套。 */
val DEMO_LIKE_OUTFIT_IDS: List<String> = listOf(
    DEMO_MISSING_ITEM_OUTFIT_ID, "outfit-weekend", "outfit-date",
)
