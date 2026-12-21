package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.LockRules
import com.wenwen.wardrobe.ui.detail.ItemDetailController
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.navigation.buildHostRecommendation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 暂不参与推荐开关（Issue #342）：开关持久化往返、宿主推荐不含
 * 禁推件、洗牌候选池排除、详情开关切换。不复活状态四态。
 */
class ExcludeRecommendation342Test {

    private fun item(
        id: String,
        category: Category,
        excluded: Boolean = false,
    ) = WardrobeItem(
        id = id,
        name = "单品$id",
        category = category,
        photoHash = "$id.webp",
        excludeFromRecommendation = excluded,
    )

    @Test fun entityRoundTripKeepsSwitch() {
        val banned = item("top", Category.TOP, excluded = true)
        assertEquals(banned, banned.toEntity().toDomain())
        val normal = item("bottom", Category.BOTTOM)
        assertFalse(normal.toEntity().toDomain().excludeFromRecommendation)
    }

    @Test fun hostRecommendationExcludesBannedItems() {
        val items = listOf(
            item("top-banned", Category.TOP, excluded = true),
            item("top-ok", Category.TOP),
            item("bottom", Category.BOTTOM),
            item("shoes", Category.SHOES),
        )
        val host = buildHostRecommendation(items, emptyList(), isDemo = false)
        assertEquals(setOf("top-banned"), host.request.excludedItemIds)
        assertTrue(host.outfits.isNotEmpty())
        assertTrue(host.outfits.all { "top-banned" !in it.itemIds })
        assertTrue(host.todayOutfits.all { outfit ->
            outfit.items.none { it.id == "top-banned" }
        })
        // 候选数按可参与口径：禁推件不算
        assertEquals(3, host.candidateCount)
    }

    @Test fun allTopsBannedReportsMissingTop() {
        val items = listOf(
            item("top-banned", Category.TOP, excluded = true),
            item("bottom", Category.BOTTOM),
        )
        val host = buildHostRecommendation(items, emptyList(), isDemo = false)
        assertTrue(host.todayOutfits.isEmpty())
        assertEquals(listOf("上装"), host.missingLabels)
    }

    @Test fun reshufflePoolExcludesBannedItems() {
        val outfit = Outfit(
            id = "o1",
            name = "一套",
            itemIds = listOf("top-a", "bottom"),
            lockedItemIds = listOf("bottom"),
        )
        val items = listOf(
            item("top-a", Category.TOP),
            item("top-banned", Category.TOP, excluded = true),
            item("bottom", Category.BOTTOM),
        )
        val result = LockRules.reshuffle(
            outfit = outfit,
            itemsById = items.associateBy { it.id },
            candidatePool = items,
            random = Random(42),
            excludedItemIds = setOf("top-banned"),
        )
        assertTrue("top-banned" !in result.itemIds)
        assertTrue("bottom" in result.itemIds)
    }

    /** 禁推件在洗牌里无替代时移出，不保留（Issue #342 终审 P1）。 */
    @Test fun reshuffleDropsBannedWithoutReplacement() {
        val outfit = Outfit(
            id = "o1",
            name = "一套",
            itemIds = listOf("top-banned", "bottom"),
            lockedItemIds = listOf("bottom"),
        )
        val items = listOf(
            item("top-banned", Category.TOP, excluded = true),
            item("bottom", Category.BOTTOM),
        )
        val result = LockRules.reshuffle(
            outfit = outfit,
            itemsById = items.associateBy { it.id },
            candidatePool = items,
            random = Random(42),
            excludedItemIds = setOf("top-banned"),
        )
        assertEquals(listOf("bottom"), result.itemIds)
    }

    @Test fun detailSwitchToggles() {
        val controller = ItemDetailController(ItemDetailData())
        assertFalse(controller.data.excludeFromRecommendation)
        assertTrue(controller.toggleExcludeFromRecommendation())
        assertTrue(controller.data.excludeFromRecommendation)
        assertFalse(controller.toggleExcludeFromRecommendation())
    }
}
