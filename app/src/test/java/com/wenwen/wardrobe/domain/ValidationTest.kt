package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.IdGenerator
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ValidationTest {
    private fun item(
        name: String = "白色上衣",
        photoHash: String = "a3f9c1-main.webp",
        tags: List<String> = listOf("通勤"),
    ) = WardrobeItem(
        name = name,
        category = Category.TOP,
        photoHash = photoHash,
        tags = tags,
    )

    @Test fun categoryHasEightAndStatusHasFour() {
        assertEquals(8, Category.entries.size)
        assertEquals(4, ItemStatus.entries.size)
    }

    @Test fun randomIdsDoNotCollide() {
        val ids = (1..1000).map { IdGenerator.newId() }
        assertEquals(1000, ids.distinct().size)
        assertNotEquals(IdGenerator.newId(), IdGenerator.newId())
    }

    @Test fun validItemPasses() {
        WardrobeValidation.validateItem(item(tags = listOf("通勤", "百搭", "新买")))
    }

    @Test fun moreThanThreeTagsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item(tags = listOf("一", "二", "三", "四")))
        }
    }

    @Test fun blankOrLongNameRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item(name = " "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item(name = "衣".repeat(31)))
        }
    }

    @Test fun missingPhotoRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item(photoHash = ""))
        }
    }

    @Test fun longStorageNoteAndBadColorRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(storageLocation = "层".repeat(21)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(note = "注".repeat(101)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateItem(item().copy(colorHex = "白色"))
        }
        WardrobeValidation.validateItem(item().copy(colorName = "白色", colorHex = "#FFFFFF"))
    }

    @Test fun outfitConstraints() {
        WardrobeValidation.validateOutfit(
            Outfit(name = "通勤一套", itemIds = listOf("a", "b"), lockedItemIds = listOf("a")),
        )
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(Outfit(name = "空", itemIds = emptyList()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(Outfit(name = "重复", itemIds = listOf("a", "a")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(
                Outfit(name = "锁定不在内", itemIds = listOf("a"), lockedItemIds = listOf("b")),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateOutfit(
                Outfit(name = "理由太长", itemIds = listOf("a"), aiReason = "好".repeat(31)),
            )
        }
    }

    @Test fun wearAndPlanConstraints() {
        WardrobeValidation.validateWearRecord(WearRecord(itemId = "a", wornDate = 20_000))
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWearRecord(WearRecord(itemId = "", wornDate = 20_000))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWearRecord(WearRecord(itemId = "a", wornDate = 0))
        }
        WardrobeValidation.validateWeekPlanEntry(WeekPlanEntry(planDate = 20_000, outfitId = "o"))
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWeekPlanEntry(WeekPlanEntry(planDate = 20_000, outfitId = ""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WardrobeValidation.validateWeekPlanEntry(WeekPlanEntry(planDate = 0, outfitId = "o"))
        }
    }
}
