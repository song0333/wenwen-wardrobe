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
import kotlin.random.Random

/** 搭配页规则：补全只填空位、随机只换未锁定、不满五件可保存、只列未删除单品。 */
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

    /** Issue #235：五件选齐时补全无事可做，已选不论锁定与否都不换。 */
    @Test
    fun aiCompleteOnlyFillsEmptyAndKeepsSelected() {
        val controller = demoMatchController()
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val outcome = controller.aiComplete()
        assertFalse(outcome.changed)
        assertEquals(emptyList<MatchSlot>(), outcome.missingSlots)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
    }

    /** Issue #235：补全只填空位，其余已选原位不动。 */
    @Test
    fun aiCompleteFillsEmptySlot() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        val outcome = controller.aiComplete()
        assertTrue(outcome.changed)
        assertEquals(emptyList<MatchSlot>(), outcome.missingSlots)
        assertEquals("小号托特包", controller.itemOf(MatchSlot.ACCESSORY)?.name)
        MatchSlot.entries.filter { it != MatchSlot.ACCESSORY }.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
        assertEquals(5, controller.selectedCount)
    }

    /** Issue #235：池里补不上的空位留空报缺口，能补的照常补，不回滚。 */
    @Test
    fun aiCompletePartialFillReportsMissingSlots() {
        val pool = demoMatchPool.filter {
            it.id in setOf("top-knit", "bottom-trousers", "shoes-loafers")
        }
        val controller = MatchController(
            pool = pool,
            initialSelections = mapOf(
                MatchSlot.TOP to pool.first { it.id == "top-knit" },
            ),
        )
        val outcome = controller.aiComplete()
        assertTrue(outcome.changed)
        assertEquals("bottom-trousers", controller.itemOf(MatchSlot.BOTTOM)?.id)
        assertEquals("shoes-loafers", controller.itemOf(MatchSlot.SHOES)?.id)
        assertEquals(
            listOf(MatchSlot.OUTERWEAR, MatchSlot.ACCESSORY),
            outcome.missingSlots,
        )
        assertEquals("top-knit", controller.itemOf(MatchSlot.TOP)?.id)
    }

    /** Issue #235：已选上衣时下装不填连衣裙；已选连衣裙时上衣留空不算缺口。 */
    @Test
    fun aiCompleteDressGuards() {
        val dress = realItem("r-dress", Category.DRESS, "我的长裙").toMatchItem()
        val top = realItem("r-top", Category.TOP, "我的上衣").toMatchItem()
        val withTop = MatchController(
            pool = listOf(top, dress),
            initialSelections = mapOf(MatchSlot.TOP to top),
        )
        val outcome = withTop.aiComplete()
        assertNull(withTop.itemOf(MatchSlot.BOTTOM))
        assertTrue(MatchSlot.BOTTOM in outcome.missingSlots)

        val withDress = MatchController(
            pool = listOf(top, dress),
            initialSelections = mapOf(MatchSlot.BOTTOM to dress),
        )
        val dressOutcome = withDress.aiComplete()
        assertNull(withDress.itemOf(MatchSlot.TOP))
        assertFalse(MatchSlot.TOP in dressOutcome.missingSlots)

        // 终审 P2：上衣下装都空、推荐套选连衣裙时，上衣不兜底填入，
        // 不按遍历顺序拼出上衣加连衣裙。
        val bag = realItem("r-bag", Category.BAG, "我的包").toMatchItem()
        val emptyTopBottom = MatchController(
            pool = listOf(top, dress, bag),
            initialSelections = mapOf(MatchSlot.ACCESSORY to bag),
        )
        val mixedOutcome = emptyTopBottom.aiComplete()
        assertEquals("r-dress", emptyTopBottom.itemOf(MatchSlot.BOTTOM)?.id)
        assertNull(emptyTopBottom.itemOf(MatchSlot.TOP))
        assertFalse(MatchSlot.TOP in mixedOutcome.missingSlots)
    }

    @Test
    fun aiCompleteFailureKeepsSelections() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        val outcome = controller.aiComplete(fail = true)
        assertFalse(outcome.changed)
        assertEquals(listOf(MatchSlot.SHOES), outcome.missingSlots)
        MatchSlot.entries.forEach { slot ->
            assertEquals(before[slot], controller.itemOf(slot))
        }
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    @Test
    fun lockedSlotManualReplaceOrRotateAllowedLockKept() {
        // Issue #441：锁定只防随机/AI 自动改，亲手换件/轮换放行且保持锁态
        val controller = demoMatchController()
        val alternative = controller.optionsOf(MatchSlot.TOP)[1]
        assertTrue(controller.replace(MatchSlot.TOP, alternative))
        assertEquals(alternative, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.rotate(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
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

    /** 信任批 P0-3：详情用它搭一套换进本件并锁定，锁着另一件也换。 */
    @Test
    fun selectAndLockReplacesLockedOtherAndLocks() {
        val controller = demoMatchController()
        assertTrue(controller.isLocked(MatchSlot.TOP))
        val stripe = demoMatchPool.first { it.id == "top-stripe" }
        assertTrue(controller.selectAndLock(stripe))
        assertEquals("top-stripe", controller.itemOf(MatchSlot.TOP)?.id)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(listOf("top-stripe"), controller.lockedItemIds())
        // 锁定后随机换一件与补全都不动本件；随机必须真换动
        // 其他部位，不拿无候选的 false 假绿（codex 终审 P2）。
        assertTrue(controller.randomReplaceOne())
        assertEquals("top-stripe", controller.itemOf(MatchSlot.TOP)?.id)
        controller.aiComplete()
        assertEquals("top-stripe", controller.itemOf(MatchSlot.TOP)?.id)
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    /** 信任批 P0-3：本件已选且已锁定时重复点保持锁定，不解锁。 */
    @Test
    fun selectAndLockSameLockedItemKeepsLock() {
        val controller = demoMatchController()
        val knit = demoMatchPool.first { it.id == "top-knit" }
        assertTrue(controller.selectAndLock(knit))
        assertEquals("top-knit", controller.itemOf(MatchSlot.TOP)?.id)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(1, controller.lockedCount)
    }

    /** 信任批 P0-3：空部位也能换进本件并锁定。 */
    @Test
    fun selectAndLockFillsEmptySlotAndLocks() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        val canvas = demoMatchPool.first { it.id == "bag-canvas" }
        assertTrue(controller.selectAndLock(canvas))
        assertEquals("bag-canvas", controller.itemOf(MatchSlot.ACCESSORY)?.id)
        assertTrue(controller.isLocked(MatchSlot.ACCESSORY))
    }

    /** 信任批 P0-3：保存中拒绝换件锁定，原选择与原锁定原样不动。 */
    @Test
    fun selectAndLockWhileSavingLeavesSelectionAndLockUntouched() {
        val controller = demoMatchController()
        assertTrue(controller.beginSave() != null)
        val stripe = demoMatchPool.first { it.id == "top-stripe" }
        assertFalse(controller.selectAndLock(stripe))
        assertEquals("top-knit", controller.itemOf(MatchSlot.TOP)?.id)
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertEquals(MatchSaveState.Saving, controller.saveState)
    }

    /** 信任批 P0-3：已保存后换锁另一件回未保存，不冒充已保存。 */
    @Test
    fun selectAndLockAfterSavedReturnsToIdle() {
        val controller = demoMatchController()
        assertTrue(controller.saveSuccessfully())
        assertTrue(controller.isSaved)
        val stripe = demoMatchPool.first { it.id == "top-stripe" }
        assertTrue(controller.selectAndLock(stripe))
        assertEquals(MatchSaveState.Idle, controller.saveState)
        assertEquals("top-stripe", controller.itemOf(MatchSlot.TOP)?.id)
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    /** Issue #235：真随机只换一件未锁定部位，锁定件永不动，种子可复现。 */
    @Test
    fun randomReplaceOneIsRandomAndKeepsLocked() {
        val changedSlots = mutableSetOf<MatchSlot>()
        for (seed in 1..40) {
            val controller = demoMatchController()
            val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
            assertTrue(controller.randomReplaceOne(Random(seed)))
            assertEquals(before[MatchSlot.TOP], controller.itemOf(MatchSlot.TOP))
            val changed = MatchSlot.entries.filter {
                controller.itemOf(it) != before[it]
            }
            assertEquals(1, changed.size)
            changedSlots += changed.single()
        }
        // 真随机不是永远换第一个未锁定部位：40 个种子至少换到两个部位
        assertTrue(changedSlots.size >= 2)

        val controller = demoMatchController()
        // 全部锁定后随机换一件无事可做
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertFalse(controller.randomReplaceOne(Random(1)))
    }

    /** Issue #235：不满五件、配饰留空也能保存；一件没选不能保存。 */
    @Test
    fun emptySlotCannotLockAndPartialSaveAllowed() {
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        assertFalse(controller.toggleLock(MatchSlot.ACCESSORY))
        assertEquals(4, controller.selectedCount)
        assertTrue(controller.canSave)
        assertTrue(controller.saveSuccessfully())
        assertTrue(controller.isSaved)

        val empty = MatchController(pool = demoMatchPool)
        assertFalse(empty.canSave)
        assertNull(empty.beginSave())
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
        assertFalse(controller.aiComplete().changed)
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
        assertFalse(controller.aiComplete().changed)
        assertTrue(controller.isSaved)
    }

    /** Issue #235：外套留空不满五件也能保存，补全后五件齐。 */
    @Test
    fun outerwearSlotOrderAndEmptyOuterwearCanSave() {
        assertEquals(
            listOf("上衣", "下装", "外套", "鞋", "配饰"),
            MatchSlot.entries.map { it.label },
        )
        val controller = demoMatchController(emptySlot = MatchSlot.OUTERWEAR)
        assertNull(controller.itemOf(MatchSlot.OUTERWEAR))
        assertEquals(4, controller.selectedCount)
        assertTrue(controller.saveSuccessfully())
        assertTrue(controller.aiComplete().changed)
        assertEquals("羊绒大衣", controller.itemOf(MatchSlot.OUTERWEAR)?.name)
        assertEquals(5, controller.selectedCount)
    }

    /**
     * 穿了记录后台信号影响补全排序（Issue #132、#235）：下装与配饰
     * 两个空位，无信号时按池顺序填直筒西裤和小号托特包；西裤和托特包
     * 穿得多时改填没穿过的半裙和腋下包。已选上衣不被信号换掉。
     */
    @Test
    fun aiCompleteRanksByWearSignal() {
        fun controllerWithEmptyBottomAndAccessory(): MatchController {
            val bySlot = demoMatchPool.groupBy { it.slot }
            return MatchController(
                pool = demoMatchPool,
                initialSelections = mapOf(
                    MatchSlot.TOP to bySlot.getValue(MatchSlot.TOP).first(),
                    MatchSlot.OUTERWEAR to bySlot.getValue(MatchSlot.OUTERWEAR).first(),
                    MatchSlot.SHOES to bySlot.getValue(MatchSlot.SHOES).first(),
                ),
                initialLocked = setOf(MatchSlot.TOP),
            )
        }

        val plain = controllerWithEmptyBottomAndAccessory()
        assertTrue(plain.aiComplete().changed)
        assertEquals("bottom-trousers", plain.itemOf(MatchSlot.BOTTOM)?.id)
        assertEquals("bag-tote", plain.itemOf(MatchSlot.ACCESSORY)?.id)

        val controller = controllerWithEmptyBottomAndAccessory()
        controller.wearSignals = mapOf(
            "bottom-trousers" to WearSignal(count = 9, lastWornEpochDay = 20_000L),
            "bottom-jeans" to WearSignal(count = 3, lastWornEpochDay = 19_990L),
            "bag-tote" to WearSignal(count = 5, lastWornEpochDay = 20_000L),
            "bag-canvas" to WearSignal(count = 1, lastWornEpochDay = 19_900L),
            "top-knit" to WearSignal(count = 99, lastWornEpochDay = 20_000L),
        )
        assertTrue(controller.aiComplete().changed)
        // 上衣已选时连衣裙不进补全（Issue #520 互斥），穿着信号
        // 在非裙装下装里排序，牛仔裤胜出。
        assertEquals("bottom-jeans", controller.itemOf(MatchSlot.BOTTOM)?.id)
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
        assertFalse(controller.aiComplete().changed)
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

    /** Issue #364：选连衣裙后上衣不适用，补全不补上衣、不报上衣缺口。 */
    @Test
    fun dressSelectedTopNotApplicableAndCompleteSkipsTop() {
        val dress = WardrobeItem(
            id = "dress-1", name = "碎花连衣裙", category = Category.DRESS,
            colorName = "米白", photoHash = "hash-dress",
        ).toMatchItem()
        val top = WardrobeItem(
            id = "top-1", name = "白衬衫", category = Category.TOP,
            colorName = "白色", photoHash = "hash-top",
        ).toMatchItem()
        val controller = MatchController(
            pool = listOf(dress, top),
            initialSelections = mapOf(MatchSlot.BOTTOM to dress),
        )
        assertTrue(controller.dressSelected)
        val outcome = controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.TOP))
        assertFalse(outcome.missingSlots.contains(MatchSlot.TOP))
    }

    /** Issue #364：全锁定随机换一件不可用；取消收藏只认已保存那套。 */
    @Test
    fun canRandomReplaceAndUnfavorite() {
        val controller = demoMatchController()
        assertTrue(controller.canRandomReplace)
        MatchSlot.entries.forEach { slot ->
            if (!controller.isLocked(slot)) controller.toggleLock(slot)
        }
        assertFalse(controller.canRandomReplace)
        assertFalse(controller.randomReplaceOne(Random(1)))
        assertTrue(controller.saveSuccessfully())
        val savedId = (controller.saveState as MatchSaveState.Saved).outfitId
        assertFalse(controller.clearSavedAfterUnfavorite("other-id"))
        assertTrue(controller.isSaved)
        assertTrue(controller.clearSavedAfterUnfavorite(savedId))
        assertFalse(controller.isSaved)
    }

    /** Issue #364 终审 P1：重建后按已收藏搭配恢复书签填充态。 */
    @Test
    fun restoreFavoriteMatchesSelectionSet() {
        val controller = demoMatchController()
        assertFalse(controller.restoreFavorite("fav-1", listOf("top-knit")))
        assertTrue(
            controller.restoreFavorite(
                "fav-1",
                controller.selectedItemIds().reversed(),
            ),
        )
        assertTrue(controller.isSaved)
        assertFalse(controller.restoreFavorite("fav-2", controller.selectedItemIds()))
    }
}
