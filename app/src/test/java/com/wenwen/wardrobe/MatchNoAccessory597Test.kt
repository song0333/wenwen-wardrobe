package com.wenwen.wardrobe

import com.wenwen.wardrobe.coordination.LockGate
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchItem
import com.wenwen.wardrobe.ui.match.MatchSavedState
import com.wenwen.wardrobe.ui.match.MatchSavedStateSaver
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.matchDisplaySlots
import com.wenwen.wardrobe.ui.match.matchSlotFor
import com.wenwen.wardrobe.ui.match.matchVisibleSlots
import com.wenwen.wardrobe.ui.match.toMatchItem
import com.wenwen.wardrobe.ui.today.GarmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Issue #597 搭配片1：去配饰兼容与规则。
 * 可见槽四带、自动操作不选包/配饰/其他池、历史附加件恢复保存不丢、
 * 新试穿不带历史附加件、手动入口拦截、演示池三只包保留。
 * 片1 不改页面：matchDisplaySlots 仍五带，片2 #598 切四带。
 */
class MatchNoAccessory597Test {

    private fun realItem(id: String, category: Category, name: String) =
        WardrobeItem(
            id = id,
            name = name,
            category = category,
            colorName = "奶白",
            photoHash = "hash-$id",
            createdAt = 1L,
            updatedAt = 1L,
        ).toMatchItem()

    @Test fun visibleSlotsAreFourInDisplayOrder() {
        assertEquals(
            listOf(
                MatchSlot.OUTERWEAR, MatchSlot.TOP,
                MatchSlot.BOTTOM, MatchSlot.SHOES,
            ),
            matchVisibleSlots,
        )
        // 片1 页面仍五带渲染不改截图，片2 切 matchVisibleSlots。
        assertEquals(matchVisibleSlots + MatchSlot.ACCESSORY, matchDisplaySlots)
    }

    @Test fun historyCategoryMappingStable() {
        assertEquals(MatchSlot.TOP, matchSlotFor(Category.TOP))
        assertEquals(MatchSlot.BOTTOM, matchSlotFor(Category.BOTTOM))
        assertEquals(MatchSlot.BOTTOM, matchSlotFor(Category.DRESS))
        assertEquals(MatchSlot.OUTERWEAR, matchSlotFor(Category.OUTERWEAR))
        assertEquals(MatchSlot.SHOES, matchSlotFor(Category.SHOES))
        // 包、配饰、其他历史映射保留，不并入鞋槽。
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.BAG))
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.ACCESSORY))
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.OTHER))
    }

    @Test fun newOutfitAutoOpsNeverPickAccessoryPool() {
        val pool = listOf(
            realItem("t1", Category.TOP, "上衣一"),
            realItem("t2", Category.TOP, "上衣二"),
            realItem("b1", Category.BOTTOM, "下装一"),
            realItem("b2", Category.BOTTOM, "下装二"),
            realItem("o1", Category.OUTERWEAR, "外套一"),
            realItem("o2", Category.OUTERWEAR, "外套二"),
            realItem("s1", Category.SHOES, "鞋一"),
            realItem("s2", Category.SHOES, "鞋二"),
            realItem("bag1", Category.BAG, "包一"),
            realItem("acc1", Category.ACCESSORY, "配饰一"),
            realItem("oth1", Category.OTHER, "其他一"),
        )
        val controller = MatchController(pool = pool)
        val outcome = controller.aiComplete()
        assertTrue(outcome.changed)
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertFalse(MatchSlot.ACCESSORY in outcome.missingSlots)
        assertEquals(4, controller.selectedCount)
        assertTrue(controller.selectedItemIds().none { it in setOf("bag1", "acc1", "oth1") })

        repeat(20) { seed ->
            controller.shuffleUnlocked(Random(seed))
            controller.randomReplaceOne(Random(seed + 100))
            assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        }
        val around = controller.aroundSlot(MatchSlot.TOP)
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertFalse(MatchSlot.ACCESSORY in around.missingSlots)

        val pick = controller.aiPickForSlot(MatchSlot.ACCESSORY)
        assertFalse(pick.changed)
        assertNull(pick.item)
        assertTrue(pick.reason.contains("不进搭配页"))
    }

    @Test fun historyAccessoryRestoredSavedAndNotReplaced() {
        val controller = MatchController(pool = demoMatchPool)
        controller.restoreSavedState(
            MatchSavedState(
                selectedBySlot = mapOf(
                    "TOP" to "top-knit",
                    "ACCESSORY" to "bag-canvas",
                ),
                lockedSlots = setOf("ACCESSORY"),
                userTouched = true,
            ),
        )
        assertEquals("bag-canvas", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertTrue(controller.isLocked(MatchSlot.ACCESSORY))
        // 锁态可改但不参与自动操作。
        assertTrue(controller.toggleLock(MatchSlot.ACCESSORY))
        assertFalse(controller.isLocked(MatchSlot.ACCESSORY))

        controller.aiComplete()
        repeat(10) { controller.shuffleUnlocked(Random(it)) }
        assertEquals("bag-canvas", controller.itemOf(MatchSlot.ACCESSORY)?.id)

        val saved = controller.savedState(menuExpanded = false)
        assertEquals("bag-canvas", saved.selectedBySlot["ACCESSORY"])

        val request = controller.beginSave()
        assertNotNull(request)
        assertTrue("bag-canvas" in request!!.itemIds)
    }

    @Test fun legacyExplicitEmptyAccessoryReadableNotMissing() {
        val state = MatchSavedState(
            selectedBySlot = mapOf("TOP" to "top-knit"),
            lockedSlots = setOf("ACCESSORY"),
            explicitEmptySlots = setOf("ACCESSORY"),
            userTouched = true,
        )
        val scope = object : androidx.compose.runtime.saveable.SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(MatchSavedStateSaver) { scope.save(state) }
        val restoredState = MatchSavedStateSaver.restore(saved!!)
        assertNotNull(restoredState)
        assertTrue("ACCESSORY" in restoredState!!.explicitEmptySlots)
        assertTrue("ACCESSORY" in restoredState.lockedSlots)

        val controller = MatchController(pool = demoMatchPool)
        controller.restoreSavedState(restoredState)
        assertTrue(controller.isExplicitEmpty(MatchSlot.ACCESSORY))
        assertTrue(controller.isLocked(MatchSlot.ACCESSORY))
        val outcome = controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertFalse(MatchSlot.ACCESSORY in outcome.missingSlots)
        assertFalse(MatchSlot.ACCESSORY in controller.emptySlots)
    }

    @Test fun onlyHistoryAccessoryCanSaveButTryOnExcludesIt() {
        val bag = demoMatchPool.first { it.id == "bag-tote" }
        val controller = MatchController(
            pool = demoMatchPool,
            initialSelections = mapOf(MatchSlot.ACCESSORY to bag),
        )
        assertEquals(1, controller.selectedCount)
        assertTrue(controller.canSave)
        val request = controller.beginSave()
        assertEquals(listOf("bag-tote"), request?.itemIds)
        // 新试穿默认不带历史附加件：只有历史包时无可试穿套。
        assertNull(controller.currentTryOnOutfit())

        val demo = demoMatchController()
        val tryOn = demo.currentTryOnOutfit()
        assertNotNull(tryOn)
        assertEquals(4, tryOn!!.items.size)
        assertTrue(tryOn.items.none { it.id == "bag-tote" })
        // 保存仍含历史包，收藏判定按完整清单。
        assertTrue("bag-tote" in demo.selectedItemIds())
        assertTrue(demo.restoreFavorite("fav-1", demo.selectedItemIds()))
    }

    @Test fun manualOpsOnAccessoryRejected() {
        val controller = demoMatchController()
        val canvas = demoMatchPool.first { it.id == "bag-canvas" }
        assertFalse(controller.replace(MatchSlot.ACCESSORY, canvas))
        assertFalse(controller.rotate(MatchSlot.ACCESSORY))
        assertFalse(controller.selectAndLock(canvas))
        assertFalse(controller.clearSlot(MatchSlot.ACCESSORY))
        assertEquals("bag-tote", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertFalse(controller.isExplicitEmpty(MatchSlot.ACCESSORY))

        val around = controller.aroundSlot(MatchSlot.ACCESSORY)
        assertFalse(around.changed)
        assertEquals("bag-tote", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertFalse(controller.isLocked(MatchSlot.ACCESSORY))

        val empty = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertFalse(empty.replace(MatchSlot.ACCESSORY, canvas))
        assertFalse(empty.selectAndLock(canvas))
        assertNull(empty.itemOf(MatchSlot.ACCESSORY))
    }

    @Test fun reconcilePoolKeepsHistoryBagUntilItemDeleted() {
        val controller = demoMatchController()
        controller.reconcilePool(demoMatchPool)
        assertEquals("bag-tote", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        controller.reconcilePool(demoMatchPool.filter { it.id != "bag-tote" })
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
    }

    @Test fun demoPoolKeepsThreeBags() {
        assertEquals(
            listOf("bag-tote", "bag-canvas", "bag-underarm"),
            demoMatchPool.filter { it.slot == MatchSlot.ACCESSORY }.map { it.id },
        )
        assertTrue(
            demoMatchPool.filter { it.slot == MatchSlot.ACCESSORY }
                .all { it.category == Category.BAG && it.kind == GarmentKind.BAG },
        )
    }

    @Test fun lockGateRejectsAccessoryEntriesHonestly() {
        val attempt = LockGate.preLockAttempt(
            LockGate.EntrySource.DetailUse,
            itemResolved = true,
            inMatchSlots = false,
        )
        assertTrue(attempt is LockGate.PreLockDecision.NotInMatch)
        assertEquals(
            LockGate.NOT_IN_MATCH_MESSAGE,
            (attempt as LockGate.PreLockDecision.NotInMatch).message,
        )
        val submit = LockGate.selectorSubmit(
            submittedLockedItemIds = emptySet(),
            currentLockedItemIds = emptySet(),
            itemResolved = true,
            demoSession = false,
            stillInWardrobe = true,
            inMatchSlots = false,
        )
        assertEquals(
            LockGate.SelectorSubmitDecision.Reject(
                LockGate.SelectorSubmitDecision.Reason.NotInMatch,
            ),
            submit,
        )
    }

    @Test fun historyItemIdsListUnchangedForFavoritesAndRecords() {
        // 详情/心动/喜欢/试穿记录/穿了记录/备份均按 itemIds 原样传递，
        // 本片不清洗：含配饰清单进出控制器保存请求逐件一致。
        val ids = listOf("top-knit", "bottom-trousers", "bag-tote")
        val pool = demoMatchPool.filter { it.id in ids }
        val controller = MatchController(
            pool = pool,
            initialSelections = pool.associateBy { it.slot },
        )
        assertEquals(ids.toSet(), controller.selectedItemIds().toSet())
        assertEquals(ids.toSet(), controller.beginSave()?.itemIds?.toSet())
    }
}
