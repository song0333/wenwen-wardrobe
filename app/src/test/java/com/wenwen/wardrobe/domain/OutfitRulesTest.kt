package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.CollectionKind
import com.wenwen.wardrobe.domain.rules.CollectionRules
import com.wenwen.wardrobe.domain.rules.EligibilityRules
import com.wenwen.wardrobe.domain.rules.LockRules
import com.wenwen.wardrobe.domain.rules.OutfitSurface
import com.wenwen.wardrobe.domain.rules.SavedOutfitRef
import com.wenwen.wardrobe.domain.rules.TagRules
import com.wenwen.wardrobe.domain.rules.WearStatsRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OutfitRulesTest {
    private fun item(
        id: String,
        category: Category = Category.TOP,
        status: ItemStatus = ItemStatus.WEARABLE,
        deletedAt: Long? = null,
        wearCount: Int = 0,
        lastWornAt: Long? = null,
        createdAt: Long = 0L,
    ) = WardrobeItem(
        id = id,
        name = "单品$id",
        category = category,
        status = status,
        photoHash = "$id.webp",
        wearCount = wearCount,
        lastWornAt = lastWornAt,
        createdAt = createdAt,
        deletedAt = deletedAt,
    )

    @Test fun washingAndStoredNeverEnterAnySurface() {
        val items = listOf(
            item("wearable"),
            item("washing", status = ItemStatus.WASHING),
            item("stored", status = ItemStatus.STORED),
            item("repair", status = ItemStatus.NEEDS_REPAIR),
            item("deleted", deletedAt = 123L),
        )
        OutfitSurface.entries.forEach { surface ->
            assertEquals(
                "surface=$surface",
                listOf("wearable"),
                EligibilityRules.eligibleItems(items, surface).map { it.id },
            )
        }
        assertTrue(EligibilityRules.isEligible(item("a")))
        assertFalse(EligibilityRules.isEligible(item("b", status = ItemStatus.WASHING)))
        assertFalse(EligibilityRules.isEligible(item("c", status = ItemStatus.STORED)))
    }

    @Test fun outfitUsableOnlyWhenEveryItemWearable() {
        val byId = mapOf(
            "top" to item("top"),
            "bottom" to item("bottom", Category.BOTTOM),
            "washing" to item("washing", Category.SHOES, ItemStatus.WASHING),
        )
        assertTrue(EligibilityRules.isOutfitUsable(Outfit(name = "一套", itemIds = listOf("top", "bottom")), byId))
        assertFalse(EligibilityRules.isOutfitUsable(Outfit(name = "一套", itemIds = listOf("top", "washing")), byId))
        assertFalse(EligibilityRules.isOutfitUsable(Outfit(name = "一套", itemIds = listOf("top", "missing")), byId))
        assertFalse(EligibilityRules.isOutfitUsable(Outfit(name = "空", itemIds = emptyList()), byId))
        assertFalse(
            EligibilityRules.isOutfitUsable(
                Outfit(name = "已删", itemIds = listOf("top"), deletedAt = 1L),
                byId,
            ),
        )
    }

    @Test fun toggleLockAddsAndRemoves() {
        val outfit = Outfit(name = "一套", itemIds = listOf("a", "b"), lockedItemIds = listOf("a"))
        assertEquals(emptyList<String>(), LockRules.toggleLock(outfit, "a").lockedItemIds)
        assertEquals(listOf("a", "b"), LockRules.toggleLock(outfit, "b").lockedItemIds)
        assertThrows(IllegalArgumentException::class.java) { LockRules.toggleLock(outfit, "z") }
    }

    @Test fun replaceUnlockedItemSameCategoryOnly() {
        val old = item("top1")
        val outfit = Outfit(name = "一套", itemIds = listOf("top1", "bottom1"), lockedItemIds = listOf("bottom1"))
        val replaced = LockRules.replaceItem(outfit, "top1", item("top2"), old)
        assertEquals(listOf("top2", "bottom1"), replaced.itemIds)
        assertEquals(listOf("bottom1"), replaced.lockedItemIds)

        // 锁定的不能换
        assertThrows(IllegalStateException::class.java) {
            LockRules.replaceItem(outfit, "bottom1", item("bottom2", Category.BOTTOM), item("bottom1", Category.BOTTOM))
        }
        // 不在搭配里、已在搭配里、不可穿、不同分类都拦下
        assertThrows(IllegalArgumentException::class.java) {
            LockRules.replaceItem(outfit, "missing", item("top2"), old)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LockRules.replaceItem(outfit, "top1", item("bottom1"), old)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LockRules.replaceItem(outfit, "top1", item("top2", status = ItemStatus.WASHING), old)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LockRules.replaceItem(outfit, "top1", item("shoes1", Category.SHOES), old)
        }
    }

    @Test fun reshuffleKeepsLockedAndOnlyUsesWearable() {
        val outfit = Outfit(
            name = "一套",
            itemIds = listOf("top1", "bottom1", "shoes1"),
            lockedItemIds = listOf("top1"),
        )
        val byId = mapOf(
            "top1" to item("top1"),
            "bottom1" to item("bottom1", Category.BOTTOM),
            "shoes1" to item("shoes1", Category.SHOES),
        )
        val pool = listOf(
            item("top2"),
            item("bottom2", Category.BOTTOM),
            item("bottomWashing", Category.BOTTOM, ItemStatus.WASHING),
            item("shoes2", Category.SHOES),
            item("shoesStored", Category.SHOES, ItemStatus.STORED),
        )
        repeat(20) { seed ->
            val result = LockRules.reshuffle(outfit, byId, pool, Random(seed))
            assertEquals("top1", result.itemIds[0])
            assertEquals(listOf("top1"), result.lockedItemIds)
            assertEquals("bottom2", result.itemIds[1])
            assertEquals("shoes2", result.itemIds[2])
        }
    }

    @Test fun reshuffleKeepsOriginalWhenNoCandidate() {
        val outfit = Outfit(name = "一套", itemIds = listOf("top1", "bottom1"))
        val byId = mapOf("top1" to item("top1"), "bottom1" to item("bottom1", Category.BOTTOM))
        // 池里只有洗衣中的，不许凑进来，保留原单品
        val pool = listOf(item("topW", status = ItemStatus.WASHING), item("bottomS", Category.BOTTOM, ItemStatus.STORED))
        val result = LockRules.reshuffle(outfit, byId, pool, Random(1))
        assertEquals(listOf("top1", "bottom1"), result.itemIds)
        // 原单品已不在衣橱记录里时，同分类约束放开但仍只用可穿
        val orphan = LockRules.reshuffle(
            Outfit(name = "一套", itemIds = listOf("gone")),
            emptyMap(),
            listOf(item("top2")),
            Random(1),
        )
        assertEquals(listOf("top2"), orphan.itemIds)
    }

    @Test fun tagsNormalizeAndCapAtThree() {
        assertEquals(listOf("通勤", "百搭"), TagRules.normalizeTags(listOf(" 通勤 ", "", "通勤", "百搭")))
        assertEquals(listOf("一", "二", "三"), TagRules.validateTags(listOf("一", "二", "三")))
        assertThrows(IllegalArgumentException::class.java) {
            TagRules.validateTags(listOf("一", "二", "三", "四"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TagRules.validateTags(listOf("a,b"))
        }
        assertTrue(TagRules.canAddTag(listOf("一", "二")))
        assertFalse(TagRules.canAddTag(listOf("一", "二", "三")))
        assertEquals(3, TagRules.MAX_TAGS)
    }

    @Test fun favoritesAndLikesStaySeparate() {
        val refs = listOf(
            SavedOutfitRef("fav-old", CollectionKind.FAVORITE, savedAt = 100L),
            SavedOutfitRef("like-new", CollectionKind.LIKE, savedAt = 300L),
            SavedOutfitRef("fav-new", CollectionKind.FAVORITE, savedAt = 200L),
            SavedOutfitRef("like-old", CollectionKind.LIKE, savedAt = 50L),
        )
        val partitioned = CollectionRules.partition(refs)
        assertEquals(listOf("fav-new", "fav-old"), partitioned[CollectionKind.FAVORITE]!!.map { it.outfitId })
        assertEquals(listOf("like-new", "like-old"), partitioned[CollectionKind.LIKE]!!.map { it.outfitId })
        val empty = CollectionRules.partition(emptyList())
        assertTrue(empty[CollectionKind.FAVORITE]!!.isEmpty())
        assertTrue(empty[CollectionKind.LIKE]!!.isEmpty())
    }

    @Test fun utilizationAndIdleDefinitions() {
        val dayMs = 86_400_000L
        val createdDay = 20_000L
        val item = item(
            "a",
            wearCount = 10,
            lastWornAt = (createdDay + 90) * dayMs,
            createdAt = createdDay * dayMs,
        )
        // 拥有 100 天穿 10 次，利用率 0.1；上次穿在第 90 天，闲置 10 天
        assertEquals(0.1, WearStatsRules.utilizationRate(item, createdDay + 100)!!, 1e-9)
        assertEquals(10L, WearStatsRules.idleDays(item, createdDay + 100))
        // 数据不足显示暂无：没录入时间、录入时间在未来
        assertNull(WearStatsRules.utilizationRate(item.copy(createdAt = 0L), createdDay))
        assertNull(WearStatsRules.utilizationRate(item, createdDay - 1))
        assertNull(WearStatsRules.idleDays(item.copy(createdAt = 0L, lastWornAt = null), createdDay))
        // 没穿过从录入算闲置；利用率封顶 1
        val neverWorn = item.copy(wearCount = 0, lastWornAt = null)
        assertEquals(100L, WearStatsRules.idleDays(neverWorn, createdDay + 100))
        assertEquals(1.0, WearStatsRules.utilizationRate(item.copy(wearCount = 500), createdDay + 100)!!, 1e-9)
        assertEquals(0L, WearStatsRules.idleDays(item, createdDay))
    }

    @Test fun idleItemsOnlyWearableLongestFirst() {
        val dayMs = 86_400_000L
        val today = 20_000L
        fun aged(id: String, idle: Long, status: ItemStatus = ItemStatus.WEARABLE) = item(
            id,
            status = status,
            lastWornAt = (today - idle) * dayMs,
            createdAt = (today - 365) * dayMs,
        )
        val items = listOf(
            aged("idle-100", 100),
            aged("fresh", 10),
            aged("idle-200", 200),
            aged("washing-idle", 300, ItemStatus.WASHING),
            aged("edge-90", WearStatsRules.IDLE_THRESHOLD_DAYS),
        )
        assertEquals(
            listOf("idle-200", "idle-100", "edge-90"),
            WearStatsRules.idleItems(items, today).map { it.id },
        )
    }
}
