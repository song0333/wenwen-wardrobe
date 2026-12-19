package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSaveCompletion
import com.wenwen.wardrobe.ui.match.MatchSaveState
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.MatchUiState
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.matchSlotFor
import com.wenwen.wardrobe.ui.match.matchUiState
import com.wenwen.wardrobe.ui.match.toMatchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搭配页规则：锁定不动、空部位补齐、补全失败保留已选、只列未删除单品。 */
class MatchControllerTest {

    /** 走完保存状态机：beginSave 拿请求，落库成功回执 completeSave。 */
    private fun MatchController.saveSuccessfully(): Boolean {
        val request = beginSave() ?: return false
        return completeSave(request) == MatchSaveCompletion.MATCHED
    }

    private val MatchController.isSaved: Boolean
        get() = saveState is MatchSaveState.Saved

    @Test
    fun demoMatchesDesignFiveItemsTopLocked() {
        val controller = demoMatchController()
        assertEquals(5, controller.selectedCount)
        assertEquals(100, controller.completionPercent)
        assertEquals("针织打底", controller.itemOf(MatchSlot.TOP)?.name)
        assertEquals("直筒西裤", controller.itemOf(MatchSlot.BOTTOM)?.name)
        assertEquals("羊绒大衣", controller.itemOf(MatchSlot.OUTERWEAR)?.name)
        assertEquals("乐福鞋", controller.itemOf(MatchSlot.SHOES)?.name)
        assertEquals("小号托特包", controller.itemOf(MatchSlot.ACCESSORY)?.name)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(1, controller.lockedCount)
    }

    @Test
    fun optionsListAllItemsForSlot() {
        val controller = demoMatchController()
        val topOptions = controller.optionsOf(MatchSlot.TOP)
        assertTrue(topOptions.any { it.name == "白衬衫" })
        assertEquals(demoMatchPool.count { it.slot == MatchSlot.TOP }, topOptions.size)
    }

    @Test
    fun aiCompleteKeepsLockedAndRotatesUnlocked() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        val beforeBottom = controller.itemOf(MatchSlot.BOTTOM)
        assertTrue(controller.aiComplete())
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertNotEquals(beforeBottom, controller.itemOf(MatchSlot.BOTTOM))
        assertEquals(100, controller.completionPercent)
    }

    @Test
    fun aiCompleteFillsEmptySlot() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertEquals(80, controller.completionPercent)
        assertTrue(controller.aiComplete())
        assertEquals("小号托特包", controller.itemOf(MatchSlot.ACCESSORY)?.name)
        assertEquals(100, controller.completionPercent)
    }

    @Test
    fun aiCompleteFailureKeepsSelections() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertFalse(controller.aiComplete(fail = true))
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    @Test
    fun lockedSlotCannotReplaceOrRotate() {
        val controller = demoMatchController()
        val alternative = controller.optionsOf(MatchSlot.TOP)[1]
        assertFalse(controller.replace(MatchSlot.TOP, alternative))
        assertFalse(controller.rotate(MatchSlot.TOP))
        assertEquals("针织打底", controller.itemOf(MatchSlot.TOP)?.name)
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertTrue(controller.replace(MatchSlot.TOP, alternative))
        assertEquals(alternative, controller.itemOf(MatchSlot.TOP))
    }

    @Test
    fun replaceRejectsWrongSlot() {
        val controller = demoMatchController()
        val shoes = controller.optionsOf(MatchSlot.SHOES).first()
        assertFalse(controller.replace(MatchSlot.BOTTOM, shoes))
        val whiteShirt = demoMatchPool.first { it.name == "白衬衫" }
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertTrue(controller.replace(MatchSlot.TOP, whiteShirt))
    }

    @Test
    fun randomReplaceOneSkipsLocked() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        assertTrue(controller.randomReplaceOne())
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        // 全部锁定后随机换一件无事可做
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertFalse(controller.randomReplaceOne())
    }

    @Test
    fun emptySlotCannotLockAndSaveNeedsComplete() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertFalse(controller.toggleLock(MatchSlot.ACCESSORY))
        assertFalse(controller.saveSuccessfully())
        assertFalse(controller.isSaved)
        assertTrue(controller.aiComplete())
        assertTrue(controller.saveSuccessfully())
        assertTrue(controller.isSaved)
    }

    @Test
    fun initialSelectionWithWrongSlotIsRejected() {
        val shoes = demoMatchPool.first { it.slot == MatchSlot.SHOES }
        val controller = MatchController(
            pool = demoMatchPool,
            initialSelections = mapOf(MatchSlot.TOP to shoes),
        )
        assertNull(controller.itemOf(MatchSlot.TOP))
        assertEquals(0, controller.selectedCount)
    }

    @Test
    fun aiCompleteAllLockedKeepsSavedAndReturnsFalse() {
        val controller = demoMatchController()
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertTrue(controller.saveSuccessfully())
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertFalse(controller.aiComplete())
        assertTrue(controller.isSaved)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    @Test
    fun aiCompleteNoAlternativeKeepsSavedAndReturnsFalse() {
        val only = MatchSlot.entries.map { slot ->
            demoMatchPool.first { it.slot == slot }
        }
        val controller = MatchController(
            pool = only,
            initialSelections = only.associateBy { it.slot },
        )
        assertTrue(controller.saveSuccessfully())
        assertFalse(controller.aiComplete())
        assertTrue(controller.isSaved)
    }

    @Test
    fun outerwearSlotOrderAndEmptyOuterwearBlocksSave() {
        assertEquals(
            listOf("上衣", "下装", "外套", "鞋", "配饰"),
            MatchSlot.entries.map { it.label },
        )
        val controller = demoMatchController(emptySlot = MatchSlot.OUTERWEAR)
        assertNull(controller.itemOf(MatchSlot.OUTERWEAR))
        assertEquals(80, controller.completionPercent)
        assertFalse(controller.saveSuccessfully())
        assertTrue(controller.aiComplete())
        assertEquals("羊绒大衣", controller.itemOf(MatchSlot.OUTERWEAR)?.name)
        assertEquals(100, controller.completionPercent)
        assertTrue(controller.saveSuccessfully())
    }

    /**
     * 穿了记录后台信号影响补全排序（Issue #132）：无信号时下装轮换到
     * 牛仔裤；牛仔裤穿得多、半裙没穿过时，补全改选半裙。空配饰部位
     * 同样选穿得最少的包。锁定上衣不受信号影响。
     */
    @Test
    fun aiCompleteRanksByWearSignal() {
        val plain = demoMatchController()
        assertTrue(plain.aiComplete())
        assertEquals("bottom-jeans", plain.itemOf(MatchSlot.BOTTOM)?.id)

        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        controller.wearSignals = mapOf(
            "bottom-jeans" to WearSignal(count = 9, lastWornEpochDay = 20_000L),
            "bottom-trousers" to WearSignal(count = 3, lastWornEpochDay = 19_990L),
            "bag-tote" to WearSignal(count = 5, lastWornEpochDay = 20_000L),
            "bag-canvas" to WearSignal(count = 1, lastWornEpochDay = 19_900L),
            "top-knit" to WearSignal(count = 99, lastWornEpochDay = 20_000L),
        )
        assertTrue(controller.aiComplete())
        assertEquals("bottom-skirt", controller.itemOf(MatchSlot.BOTTOM)?.id)
        assertEquals("bag-underarm", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertEquals("top-knit", controller.itemOf(MatchSlot.TOP)?.id)
    }

    @Test
    fun uiStatesAreDistinct() {
        val states: List<MatchUiState> = listOf(
            MatchUiState.Loading,
            MatchUiState.EmptyWardrobe,
            MatchUiState.Error("请再试一次，已选的单品不会丢。"),
            MatchUiState.Content(),
        )
        assertEquals(4, states.distinct().size)
    }

    private fun realItem(id: String, category: Category, name: String = id) =
        WardrobeItem(
            id = id,
            name = name,
            category = category,
            colorName = "驼色",
            photoHash = "hash-$id",
            createdAt = 1L,
            updatedAt = 1L,
        )

    private fun realPool() = listOf(
        realItem("r-top", Category.TOP, "我的上衣"),
        realItem("r-bottom", Category.BOTTOM, "我的下装"),
        realItem("r-outer", Category.OUTERWEAR, "我的外套"),
        realItem("r-shoes", Category.SHOES, "我的鞋"),
        realItem("r-bag", Category.BAG, "我的包"),
    ).map(WardrobeItem::toMatchItem)

    /** Issue #165：全分类映射不丢件，裙装归下装，其他归配饰，照片带哈希。 */
    @Test
    fun realItemMappingCoversAllCategories() {
        assertEquals(MatchSlot.TOP, matchSlotFor(Category.TOP))
        assertEquals(MatchSlot.BOTTOM, matchSlotFor(Category.BOTTOM))
        assertEquals(MatchSlot.BOTTOM, matchSlotFor(Category.DRESS))
        assertEquals(MatchSlot.OUTERWEAR, matchSlotFor(Category.OUTERWEAR))
        assertEquals(MatchSlot.SHOES, matchSlotFor(Category.SHOES))
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.BAG))
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.ACCESSORY))
        assertEquals(MatchSlot.ACCESSORY, matchSlotFor(Category.OTHER))

        val dress = realItem("r-dress", Category.DRESS, "我的长裙").toMatchItem()
        assertEquals(MatchSlot.BOTTOM, dress.slot)
        assertEquals(Category.DRESS, dress.category)
        assertEquals("hash-r-dress", dress.photoHash)
        assertEquals(null, dress.imageRes)
        assertEquals("驼色", dress.detail)
    }

    /** Issue #165：生产状态判定不塞演示，旧数据失败保留内容加警告。 */
    @Test
    fun matchUiStateMatrix() {
        assertEquals(MatchUiState.Loading, matchUiState(null, loadFailed = false))
        assertTrue(matchUiState(null, loadFailed = true) is MatchUiState.Error)
        assertEquals(
            MatchUiState.EmptyWardrobe,
            matchUiState(emptyList(), loadFailed = false),
        )
        assertTrue(
            matchUiState(emptyList(), loadFailed = true) is MatchUiState.Error,
        )
        assertEquals(
            MatchUiState.Loading,
            matchUiState(emptyList(), loadFailed = false, refreshing = true),
        )
        val item = realItem("r-top", Category.TOP)
        assertEquals(
            MatchUiState.Content(),
            matchUiState(listOf(item), loadFailed = false),
        )
        val warning = matchUiState(listOf(item), loadFailed = true)
        assertTrue(warning is MatchUiState.Content && warning.warning != null)
    }

    /**
     * Issue #165：真实池到达后走推荐管线自动补全起始搭配，
     * 已选全是真实单品且不锁定；池里凑不齐时留空部位不冒充。
     */
    @Test
    fun reconcileRealPoolAutoCompletesFromRecommendation() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        assertEquals(5, controller.selectedCount)
        assertEquals(0, controller.lockedCount)
        assertEquals(
            setOf("r-top", "r-bottom", "r-outer", "r-shoes", "r-bag"),
            controller.selectedItemIds().toSet(),
        )

        val partial = MatchController(emptyList())
        partial.reconcilePool(
            listOf(realItem("only-top", Category.TOP)).map(WardrobeItem::toMatchItem),
        )
        assertEquals(0, partial.selectedCount)
    }

    /** Issue #165：已选被删清空解锁，其余已选和锁定保留，不自动换件。 */
    @Test
    fun reconcileDeletedSelectionClearsAndKeepsOthers() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertTrue(controller.toggleLock(MatchSlot.BOTTOM))
        val topBefore = controller.itemOf(MatchSlot.TOP)

        controller.reconcilePool(realPool().filterNot { it.id == "r-bottom" })
        assertNull(controller.itemOf(MatchSlot.BOTTOM))
        assertFalse(controller.isLocked(MatchSlot.BOTTOM))
        assertEquals(topBefore, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(4, controller.selectedCount)
    }

    /** Issue #165：同 id 名称照片更新不丢已保存状态。 */
    @Test
    fun reconcileSameIdRefreshKeepsSaved() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        assertTrue(controller.saveSuccessfully())
        val renamed = realPool().map {
            if (it.id == "r-top") it.copy(name = "改名上衣") else it
        }
        controller.reconcilePool(renamed)
        assertEquals("改名上衣", controller.itemOf(MatchSlot.TOP)?.name)
        assertTrue(controller.isSaved)
    }

    /** Issue #165：保存中拒绝变更和重复保存，失败保留选择重试复用尝试 id。 */
    @Test
    fun saveStateMachineFailureRetryAndSavingGuards() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()
        assertTrue(request != null)
        assertEquals(MatchSaveState.Saving, controller.saveState)
        assertNull(controller.beginSave())
        assertFalse(controller.toggleLock(MatchSlot.TOP))
        assertFalse(controller.aiComplete())
        assertFalse(controller.randomReplaceOne())

        assertTrue(controller.failSave(request!!, "保存失败，当前选择还在，可以再试一次。"))
        assertTrue(controller.saveState is MatchSaveState.Failed)
        assertFalse(controller.isSaved)
        assertEquals(5, controller.selectedCount)

        val retry = controller.beginSave()
        assertEquals(request?.outfitId, retry?.outfitId)
        assertEquals(request?.itemIds, retry?.itemIds)
        assertEquals(MatchSaveCompletion.MATCHED, controller.completeSave(retry!!))
        assertTrue(controller.isSaved)
        assertNull(controller.beginSave())

        // 改了选择回未保存，下次保存是新收藏新 id
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertEquals(MatchSaveState.Idle, controller.saveState)
        val next = controller.beginSave()
        assertTrue(next != null && next.outfitId != request?.outfitId)
        assertEquals(listOf("r-top"), next?.lockedItemIds)
    }

    /** Issue #165：保存期间已选被删，成功回执不把新选择冒充已保存。 */
    @Test
    fun completeSaveMismatchReturnsToIdle() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()!!
        controller.reconcilePool(realPool().filterNot { it.id == "r-shoes" })
        assertEquals(MatchSaveCompletion.CHANGED, controller.completeSave(request))
        assertEquals(MatchSaveState.Idle, controller.saveState)
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    /** codex 终审 P1：失败后改选择再保存是新尝试，不复用旧尝试 id。 */
    @Test
    fun failThenMutateStartsNewAttemptId() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()!!
        assertTrue(controller.failSave(request, "保存失败"))
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        val next = controller.beginSave()!!
        assertTrue(next.outfitId != request.outfitId)
    }

    /** codex 终审 P2：过期或重复回执不改保存状态。 */
    @Test
    fun staleSaveReceiptsAreIgnored() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()!!
        val stale = request.copy(attemptId = "stale-attempt")
        assertEquals(MatchSaveCompletion.STALE, controller.completeSave(stale))
        assertEquals(MatchSaveState.Saving, controller.saveState)
        assertFalse(controller.failSave(stale, "保存失败"))
        assertEquals(MatchSaveState.Saving, controller.saveState)

        assertEquals(MatchSaveCompletion.MATCHED, controller.completeSave(request))
        // 已保存后再来重复回执不改状态
        assertEquals(MatchSaveCompletion.STALE, controller.completeSave(request))
        assertFalse(controller.failSave(request, "保存失败"))
        assertTrue(controller.isSaved)
    }

    /** codex 终审 P1：保存协程取消后不卡保存中，返回可重试且复用尝试 id。 */
    @Test
    fun cancelSaveReturnsToIdleAndRetryReusesAttemptId() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()!!
        assertEquals(MatchSaveState.Saving, controller.saveState)

        // 过期取消通知不改状态
        assertFalse(controller.cancelSave(request.copy(attemptId = "stale-attempt")))
        assertEquals(MatchSaveState.Saving, controller.saveState)

        assertTrue(controller.cancelSave(request))
        assertEquals(MatchSaveState.Idle, controller.saveState)
        assertEquals(5, controller.selectedCount)

        val retry = controller.beginSave()!!
        assertEquals(request.outfitId, retry.outfitId)
        assertEquals(MatchSaveCompletion.MATCHED, controller.completeSave(retry))
        assertTrue(controller.isSaved)
    }

    /** 取消后改选择再保存是新尝试，不复用旧尝试 id。 */
    @Test
    fun cancelThenMutateStartsNewAttemptId() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val request = controller.beginSave()!!
        assertTrue(controller.cancelSave(request))
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        val next = controller.beginSave()!!
        assertTrue(next.outfitId != request.outfitId)
    }

    /** 复审 P1：同 outfitId 不同尝试的旧取消/旧回执不误伤新尝试。 */
    @Test
    fun staleAttemptWithSameOutfitIdIsIgnored() {
        val controller = MatchController(emptyList())
        controller.reconcilePool(realPool())
        val first = controller.beginSave()!!
        assertTrue(controller.cancelSave(first))
        val retry = controller.beginSave()!!
        assertEquals(first.outfitId, retry.outfitId)

        assertFalse(controller.cancelSave(first))
        assertEquals(MatchSaveState.Saving, controller.saveState)
        assertEquals(MatchSaveCompletion.STALE, controller.completeSave(first))
        assertFalse(controller.failSave(first, "保存失败"))
        assertEquals(MatchSaveState.Saving, controller.saveState)

        assertEquals(MatchSaveCompletion.MATCHED, controller.completeSave(retry))
        assertTrue(controller.isSaved)
    }
}
