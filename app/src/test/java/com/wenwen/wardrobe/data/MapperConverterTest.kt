package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.local.Converters
import com.wenwen.wardrobe.data.local.Migrations
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.local.toDomain
import com.wenwen.wardrobe.data.local.toEntity
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.PlanStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SyncState
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.model.WearSource
import com.wenwen.wardrobe.domain.model.WeekPlanEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM 测试，不走 Robolectric，覆盖率能如实统计。 */
class MapperConverterTest {
    @Test fun convertersRoundTrip() {
        val c = Converters()
        Category.entries.forEach { assertEquals(it, c.stringToCategory(c.categoryToString(it))) }
        ItemStatus.entries.forEach { assertEquals(it, c.stringToStatus(c.statusToString(it))) }
        SyncState.entries.forEach { assertEquals(it, c.stringToSyncState(c.syncStateToString(it))) }
        WearSource.entries.forEach { assertEquals(it, c.stringToWearSource(c.wearSourceToString(it))) }
        PlanStatus.entries.forEach { assertEquals(it, c.stringToPlanStatus(c.planStatusToString(it))) }
        assertEquals(
            listOf(Season.SPRING, Season.ALL_SEASON),
            c.stringToSeasons(c.seasonsToString(listOf(Season.SPRING, Season.ALL_SEASON))),
        )
        assertEquals(emptyList<Season>(), c.stringToSeasons(c.seasonsToString(emptyList())))
        assertEquals(listOf("通勤", "百搭"), c.stringToStringList(c.stringListToString(listOf("通勤", "百搭"))))
        assertEquals(emptyList<String>(), c.stringToStringList(c.stringListToString(emptyList())))
    }

    @Test fun mappersRoundTripAllFourTables() {
        val item = WardrobeItem(
            id = "item-1", name = "白色上衣", category = Category.TOP,
            colorName = "白色", colorHex = "#FFFFFF",
            seasons = listOf(Season.SPRING), status = ItemStatus.WASHING,
            photoHash = "a-main.webp", cutoutHash = "a-cut.webp",
            tags = listOf("通勤"), wearCount = 3, lastWornAt = 123L,
            storageLocation = "衣柜第二层", note = "备注",
            createdAt = 100L, updatedAt = 200L, deletedAt = null,
        )
        assertEquals(item, item.toEntity().toDomain())

        val outfit = Outfit(
            id = "outfit-1", name = "通勤一套", itemIds = listOf("item-1", "item-2"),
            lockedItemIds = listOf("item-1"), aiReason = "白色百搭",
            tryOnPhotoHash = "try.webp", createdAt = 100L, updatedAt = 200L,
        )
        assertEquals(outfit, outfit.toEntity().toDomain())

        val wear = WearRecord(
            id = "wear-1", itemId = "item-1", outfitId = "outfit-1",
            wornDate = 20_000L, source = WearSource.PLAN_AUTO,
            createdAt = 100L, updatedAt = 200L,
        )
        assertEquals(wear, wear.toEntity().toDomain())

        val plan = WeekPlanEntry(
            id = "plan-1", planDate = 20_010L, outfitId = "outfit-1",
            status = PlanStatus.WORN, createdAt = 100L, updatedAt = 200L,
        )
        assertEquals(plan, plan.toEntity().toDomain())
    }

    @Test fun databaseVersionAndMigrationSkeleton() {
        assertEquals(1, WardrobeDatabase.VERSION)
        assertEquals("wenwen-wardrobe.db", WardrobeDatabase.NAME)
        assertTrue(Migrations.ALL.isEmpty())
    }
}
