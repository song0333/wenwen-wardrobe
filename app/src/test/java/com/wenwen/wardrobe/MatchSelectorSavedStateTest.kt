package com.wenwen.wardrobe

import androidx.compose.runtime.saveable.SaverScope
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowselector.ItemSelectorController
import com.wenwen.wardrobe.ui.flowselector.LockDrawerSavedState
import com.wenwen.wardrobe.ui.flowselector.LockDrawerSavedStateSaver
import com.wenwen.wardrobe.ui.flowselector.SelectorDraftsSaver
import com.wenwen.wardrobe.ui.flowselector.SelectorFilter
import com.wenwen.wardrobe.ui.flowselector.SelectorItem
import com.wenwen.wardrobe.ui.flowselector.SelectorSavedState
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchItem
import com.wenwen.wardrobe.ui.match.MatchSavedState
import com.wenwen.wardrobe.ui.match.MatchSavedStateSaver
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.today.GarmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #187 搭配与选择器状态恢复：保存态往返、pending 恢复不被
 * 自动补全覆盖、已删丢弃、部位隔离、取消不改、锁定保持。
 */
class MatchSelectorSavedStateTest {

    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun item(id: String, slot: MatchSlot) = MatchItem(
        id = id, slot = slot, name = id, detail = "", kind = GarmentKind.TOP,
    )

    private fun pool() = listOf(
        item("top-1", MatchSlot.TOP), item("top-2", MatchSlot.TOP),
        item("bottom-1", MatchSlot.BOTTOM),
        item("outer-1", MatchSlot.OUTERWEAR),
        item("shoes-1", MatchSlot.SHOES),
        item("bag-1", MatchSlot.ACCESSORY),
    )

    @Test
    fun matchSaverRoundTripAndCorruptFallback() {
        val state = MatchSavedState(
            selectedBySlot = mapOf("TOP" to "top-1", "OUTERWEAR" to "outer-1"),
            lockedSlots = setOf("OUTERWEAR"),
            menuExpanded = true,
            userTouched = true,
        )
        val saved = with(MatchSavedStateSaver) { scope.save(state) }
        assertEquals(state, MatchSavedStateSaver.restore(saved!!))
        assertEquals(
            MatchSavedState(),
            MatchSavedStateSaver.restore(listOf("x")),
        )
        assertNull(MatchSavedState(schemaVersion = 99).validated())
    }

    @Test
    fun pendingRestoreAppliesBeforeAutoComplete() {
        val controller = MatchController(emptyList())
        controller.restoreSavedState(
            MatchSavedState(
                selectedBySlot = mapOf(
                    "TOP" to "top-2", "OUTERWEAR" to "outer-1",
                ),
                lockedSlots = setOf("OUTERWEAR"),
                userTouched = true,
            ),
        )
        assertTrue(controller.hasPendingRestore)
        // 池到达前快照不冲掉待恢复内容
        assertEquals("top-2", controller.savedState(false).selectedBySlot["TOP"])
        controller.reconcilePool(pool())
        assertFalse(controller.hasPendingRestore)
        assertEquals("top-2", controller.itemOf(MatchSlot.TOP)?.id)
        assertEquals("outer-1", controller.itemOf(MatchSlot.OUTERWEAR)?.id)
        assertTrue(controller.isLocked(MatchSlot.OUTERWEAR))
        // 只恢复两件，自动补全不填满其余部位
        assertEquals(2, controller.selectedCount)
    }

    @Test
    fun intentionalEmptyRestoreNotAutoCompleted() {
        val controller = MatchController(emptyList())
        controller.restoreSavedState(MatchSavedState(userTouched = true))
        controller.reconcilePool(pool())
        assertEquals(0, controller.selectedCount)
    }

    @Test
    fun restoreDropsDeletedAndWrongSlot() {
        val controller = MatchController(emptyList())
        controller.restoreSavedState(
            MatchSavedState(
                selectedBySlot = mapOf(
                    "TOP" to "gone", "BOTTOM" to "top-1",
                    "OUTERWEAR" to "outer-1",
                ),
                lockedSlots = setOf("TOP", "OUTERWEAR"),
                userTouched = true,
            ),
        )
        controller.reconcilePool(pool())
        assertNull(controller.itemOf(MatchSlot.TOP))
        assertNull(controller.itemOf(MatchSlot.BOTTOM))
        assertEquals("outer-1", controller.itemOf(MatchSlot.OUTERWEAR)?.id)
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.OUTERWEAR))
    }

    @Test
    fun lockedOuterwearSurvivesTopReplace() {
        val controller = MatchController(pool())
        controller.restoreSavedState(
            MatchSavedState(
                selectedBySlot = mapOf(
                    "TOP" to "top-1", "OUTERWEAR" to "outer-1",
                ),
                lockedSlots = setOf("OUTERWEAR"),
                userTouched = true,
            ),
        )
        assertTrue(controller.replace(MatchSlot.TOP, item("top-2", MatchSlot.TOP)))
        assertEquals("outer-1", controller.itemOf(MatchSlot.OUTERWEAR)?.id)
        assertTrue(controller.isLocked(MatchSlot.OUTERWEAR))
    }

    private fun selectorItem(id: String, slotLabel: String) = SelectorItem(
        id = id, name = id, slotLabel = slotLabel,
        category = Category.TOP, categoryLabel = "上衣",
        season = Season.SPRING, seasonLabel = "春季",
    )

    @Test
    fun selectorDraftsIsolatedBySlot() {
        val drafts = mapOf(
            "TOP" to SelectorSavedState(
                targetSlot = "上衣", selectedItemId = "top-1",
                query = "针织", scrollIndex = 3,
            ),
            "BOTTOM" to SelectorSavedState(
                targetSlot = "下装", selectedItemId = "bottom-1",
                query = "牛仔", scrollIndex = 1,
            ),
        )
        val saved = with(SelectorDraftsSaver) { scope.save(drafts) }
        assertEquals(drafts, SelectorDraftsSaver.restore(saved!!))
    }

    @Test
    fun selectorRestoreQueryFilterSelectionScroll() {
        val items = listOf(
            selectorItem("top-1", "上衣"), selectorItem("top-2", "上衣"),
            selectorItem("bottom-1", "下装"),
        )
        val filters = listOf(
            SelectorFilter("全部"),
            SelectorFilter("春季", season = Season.SPRING),
        )
        val controller = ItemSelectorController(items, "上衣", filters = filters)
        controller.restoreSavedState(
            SelectorSavedState(
                targetSlot = "上衣", selectedItemId = "top-2",
                query = "top", filterKey = "season:SPRING",
                anchorItemId = "top-2", scrollIndex = 0, scrollOffset = 12,
            ),
        )
        assertEquals("top-2", controller.selectedId)
        assertEquals("top", controller.query)
        assertEquals(1, controller.filterIndex)
        assertEquals(1, controller.scrollPosition.index)
        assertEquals(12, controller.scrollPosition.offset)
    }

    @Test
    fun selectorRestoreDeletedSelectionClearsWithHint() {
        val controller = ItemSelectorController(
            listOf(selectorItem("top-1", "上衣")), "上衣",
        )
        controller.restoreSavedState(
            SelectorSavedState(targetSlot = "上衣", selectedItemId = "gone"),
        )
        assertNull(controller.selectedId)
        assertTrue(controller.statusMessage!!.contains("换一件"))
        // 部位不符整份丢弃，不串部位
        controller.restoreSavedState(
            SelectorSavedState(
                targetSlot = "下装", selectedItemId = "top-1", query = "x",
            ),
        )
        assertNull(controller.selectedId)
        assertEquals("", controller.query)
    }

    @Test
    fun cancelKeepsMatchAndDraft() {
        // 取消语义：不调用 submit/replace，搭配原样，草稿保留可再进恢复
        val match = MatchController(pool())
        match.restoreSavedState(
            MatchSavedState(
                selectedBySlot = mapOf("TOP" to "top-1"), userTouched = true,
            ),
        )
        val selector = ItemSelectorController(
            listOf(selectorItem("top-1", "上衣"), selectorItem("top-2", "上衣")),
            "上衣", initialSelectedId = "top-1",
        )
        assertTrue(selector.select("top-2"))
        val draft = selector.savedState()
        assertEquals("top-1", match.itemOf(MatchSlot.TOP)?.id)
        assertEquals("top-2", draft.selectedItemId)
    }

    @Test
    fun lockDrawerDraftSaverRoundTrip() {
        val state = LockDrawerSavedState(
            baselineIds = setOf("a", "b"), draftIds = setOf("a", "c"),
        )
        val saved = with(LockDrawerSavedStateSaver) { scope.save(state) }
        assertEquals(state, LockDrawerSavedStateSaver.restore(saved!!))
        assertEquals(
            LockDrawerSavedState(),
            LockDrawerSavedStateSaver.restore(listOf("1", "9", "a")),
        )
    }
}
