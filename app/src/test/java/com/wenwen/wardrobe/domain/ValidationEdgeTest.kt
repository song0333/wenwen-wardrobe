package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** 校验边界补全：每条 require 的拒绝分支都走一遍，覆盖率门禁分支 70。 */
class ValidationEdgeTest {

    private fun item() = WardrobeItem(name = "白色上衣", category = Category.TOP, photoHash = "abc")

    @Test fun itemTagBranches() {
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(tags = listOf("")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(tags = listOf("a,b")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(tags = listOf("通勤", "通勤")))
        }
        // 边界值本身合法
        WardrobeValidation.validateItem(
            item().copy(
                name = "衣".repeat(30),
                tags = listOf("通勤", "春秋", "常穿"),
                note = "注".repeat(100),
                colorHex = "#F6B8C6",
            ),
        )
        WardrobeValidation.validateItem(item().copy(colorHex = null, note = null))
    }

    @Test fun outfitBranches() {
        fun outfit() = Outfit(name = "通勤一套", itemIds = listOf("a", "b"), lockedItemIds = listOf("a"))
        WardrobeValidation.validateOutfit(outfit())
        WardrobeValidation.validateOutfit(outfit().copy(aiReason = "理".repeat(30)))
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(name = " "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(name = "名".repeat(31)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(itemIds = emptyList(), lockedItemIds = emptyList()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(itemIds = listOf("a", "")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(itemIds = listOf("a", "a")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(lockedItemIds = listOf("z")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(outfit().copy(aiReason = "理".repeat(31)))
        }
    }

    @Test fun wearBranches() {
        WardrobeValidation.validateWearRecord(WearRecord(itemId = "a", wornDate = 1))
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWearRecord(WearRecord(itemId = "", wornDate = 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWearRecord(WearRecord(itemId = "a", wornDate = 0))
        }
    }

    @Test fun modelDefaultsAndEquality() {
        val a = item()
        assertEquals(a, a.copy())
        assertEquals(a.hashCode(), a.copy().hashCode())
        assertNotEquals(a, a.copy(name = "黑色上衣"))
        val outfit = Outfit(name = "一套", itemIds = listOf("a"))
        assertEquals(outfit, outfit.copy())
        assertNotEquals(outfit, outfit.copy(name = "另一套"))
        val record = WearRecord(itemId = "a", wornDate = 10)
        assertEquals(record, record.copy())
        assertNotEquals(record, record.copy(wornDate = 11))
    }
}
