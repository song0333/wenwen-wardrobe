package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.shuffle.ShuffleController
import com.wenwen.wardrobe.ui.shuffle.SwipeDecision
import com.wenwen.wardrobe.ui.shuffle.demoShuffleOutfits
import com.wenwen.wardrobe.ui.shuffle.swipeDecision
import com.wenwen.wardrobe.ui.shuffle.swipeRotationDegrees
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuffleControllerTest {

    @Test fun demoOutfitsMatchBaselineFirstSetAndOneLineReason() {
        assertEquals(6, demoShuffleOutfits.size)
        demoShuffleOutfits.forEach { outfit ->
            assertEquals(5, outfit.items.size)
            assertTrue(outfit.reason.length <= 30)
        }
        assertEquals(
            listOf("奶油开衫", "白衬衫", "百褶长裙", "乐福鞋", "托特包"),
            demoShuffleOutfits.first().items.map { it.name },
        )
    }

    @Test fun skipAdvancesAndFinishesAtLast() {
        val controller = ShuffleController(demoShuffleOutfits)
        assertEquals("1 / 6", controller.pageLabel)
        repeat(5) { assertTrue(controller.skip()) }
        assertEquals("6 / 6", controller.pageLabel)
        assertFalse(controller.finished)
        // 最后一套再跳过进入完成态，不循环
        assertFalse(controller.skip())
        assertTrue(controller.finished)
        assertEquals(6, controller.skippedCount)
        assertFalse(controller.skip())
    }

    @Test fun likeSavesOutfitAndAdvances() {
        val controller = ShuffleController(demoShuffleOutfits)
        assertTrue(controller.like())
        assertEquals(1, controller.likedOutfits.size)
        assertEquals("shuffle-demo-1", controller.likedOutfits.first().id)
        assertEquals("2 / 6", controller.pageLabel)
        assertEquals(0, controller.consecutiveSkips)
    }

    @Test fun toggleSaveCurrentDoesNotAdvance() {
        val controller = ShuffleController(demoShuffleOutfits)
        assertTrue(controller.toggleSaveCurrent())
        assertTrue(controller.currentLiked)
        assertEquals("1 / 6", controller.pageLabel)
        assertFalse(controller.toggleSaveCurrent())
        assertFalse(controller.currentLiked)
        assertTrue(controller.likedOutfits.isEmpty())
    }

    @Test fun lockedItemStaysWhileOthersChange() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.selectSlot(0)
        assertTrue(controller.toggleLockSelected())
        assertTrue(controller.isLocked(0))
        assertTrue(controller.skip())
        // 锁定部位保留奶油开衫，其余部位换成第二套（Issue #307 按部位锁）
        assertEquals("奶油开衫", controller.current.items[0].name)
        assertEquals("针织打底", controller.current.items[1].name)
        assertEquals("奶油开衫", controller.next?.items?.get(0)?.name)
        // 取消锁定后恢复本套单品
        assertFalse(controller.toggleLockSelected())
        assertEquals("羊绒大衣", controller.current.items[0].name)
    }

    @Test fun consecutiveSkipsShowLockHintAndLikeResets() {
        val controller = ShuffleController(demoShuffleOutfits)
        repeat(4) { controller.skip() }
        assertFalse(controller.showLockHint)
        controller.skip()
        assertTrue(controller.showLockHint)
        controller.like()
        assertFalse(controller.showLockHint)
        assertTrue(controller.finished)
    }

    @Test fun lockHintHiddenWhenItemAlreadyLocked() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.toggleLockSelected()
        repeat(5) { controller.skip() }
        assertEquals(5, controller.consecutiveSkips)
        assertFalse(controller.finished)
        // 已经锁定了单品，不再提示"可以锁定一件"
        assertFalse(controller.showLockHint)
    }

    @Test fun savingCurrentResetsConsecutiveSkips() {
        val deck = demoShuffleOutfits + demoShuffleOutfits.map { it.copy(id = it.id + "-b") }
        val controller = ShuffleController(deck)
        repeat(4) { controller.skip() }
        assertTrue(controller.toggleSaveCurrent())
        assertEquals(0, controller.consecutiveSkips)
        controller.skip()
        assertEquals(1, controller.consecutiveSkips)
        assertFalse(controller.showLockHint)
    }

    @Test fun unsavingCurrentDoesNotResetConsecutiveSkips() {
        val deck = demoShuffleOutfits + demoShuffleOutfits.map { it.copy(id = it.id + "-b") }
        val controller = ShuffleController(deck)
        // 先存下第一套，跳过四套后回到同组合的第二轮第一套取消存下
        assertTrue(controller.toggleSaveCurrent())
        repeat(6) { controller.skip() }
        assertTrue(controller.currentLiked)
        assertEquals(6, controller.consecutiveSkips)
        assertFalse(controller.toggleSaveCurrent())
        // 取消存下不是喜欢信号，连续跳过计数保留
        assertEquals(6, controller.consecutiveSkips)
    }

    @Test fun restartKeepsLikedAndClearsLocks() {
        val controller = ShuffleController(demoShuffleOutfits)
        controller.toggleLockSelected()
        controller.like()
        while (!controller.finished) controller.skip()
        controller.restart()
        assertFalse(controller.finished)
        assertEquals("1 / 6", controller.pageLabel)
        assertEquals(1, controller.likedOutfits.size)
        assertTrue(controller.lockedSlots.isEmpty())
        assertEquals(0, controller.skippedCount)
    }

    @Test fun swipeThresholdIsFixedDistanceWithFlick() {
        // Issue #386：与今日统一 72dp 位移阈值（不再卡宽三成），
        // 轻扫 1000dp/s 加 24dp 同向触发，强反向回弹。
        fun decide(offset: Float, velocity: Float) =
            swipeDecision(offset, velocity, 72f, 1000f, 24f)
        assertEquals(SwipeDecision.NONE, decide(0f, 0f))
        assertEquals(SwipeDecision.NONE, decide(71f, 0f))
        assertEquals(SwipeDecision.LIKE, decide(72f, 0f))
        assertEquals(SwipeDecision.NONE, decide(-71f, 0f))
        assertEquals(SwipeDecision.SKIP, decide(-72f, 0f))
        assertEquals(SwipeDecision.LIKE, decide(24f, 1000f))
        assertEquals(SwipeDecision.NONE, decide(80f, -1000f))
        assertEquals(
            SwipeDecision.NONE,
            swipeDecision(200f, 0f, 0f, 1000f, 24f),
        )
    }

    @Test fun swipeRotationCapsAtFiveDegrees() {
        assertEquals(0f, swipeRotationDegrees(0f, 300f), 0.001f)
        assertEquals(4f, swipeRotationDegrees(150f, 300f), 0.001f)
        assertEquals(5f, swipeRotationDegrees(600f, 300f), 0.001f)
        assertEquals(-5f, swipeRotationDegrees(-600f, 300f), 0.001f)
        assertEquals(0f, swipeRotationDegrees(100f, 0f), 0.001f)
    }

    @Test fun applyLockedSlotsAtomicAndContinues() {
        val c = ShuffleController(demoShuffleOutfits)
        assertTrue(c.canCombineWith(setOf(0, 2)))
        // 全锁当前五部位仍可组合：下一套下装部位未被锁（当前套是连衣裙），
        // 按部位锁不注入，组合确实会变（Issue #307）
        assertTrue(c.canCombineWith(setOf(0, 1, 2, 3, 4)))
        val firstCoat = c.current.items[0]
        assertTrue(c.applyLockedSlotsAndContinue(setOf(0)))
        assertEquals(1, c.currentIndex)
        assertEquals(setOf(0), c.lockedSlots)
        assertEquals(firstCoat, c.current.items[0])
        // 越界整组不写入：锁定集合保持原样
        assertFalse(c.applyLockedSlotsAndContinue(setOf(9)))
        assertEquals(setOf(0), c.lockedSlots)
    }

    @Test fun applyLockedSkipsIdenticalUnlockedOutfit() {
        // 下一套未锁定位置与当前完全相同、再下一套才不同：
        // 应用须跳到真正不同的那套，不能停在相同组合误报成功
        val base = demoShuffleOutfits[0]
        val sameUnlocked = base.copy(id = "same", items = base.items.toMutableList().also {
            it[0] = demoShuffleOutfits[1].items[0]
        })
        val different = demoShuffleOutfits[1]
        val c = ShuffleController(listOf(base, sameUnlocked, different))
        assertTrue(c.canCombineWith(setOf(0)))
        assertTrue(c.applyLockedSlotsAndContinue(setOf(0)))
        assertEquals(2, c.currentIndex)
        assertEquals(base.items[0], c.current.items[0])
        // 已到末套再应用失败，锁定集合不被改写
        assertFalse(c.applyLockedSlotsAndContinue(setOf(1)))
        assertEquals(setOf(0), c.lockedSlots)
    }

    private fun realOutfit(id: String, prefix: String) = TodayOutfit(
        id = id,
        weatherLine = "",
        reason = "真实搭配。",
        items = listOf(
            TodayItem("大衣$prefix", "驼色", GarmentKind.COAT, id = "$prefix-outer"),
            TodayItem("针织$prefix", "奶白", GarmentKind.TOP, id = "$prefix-top"),
            TodayItem("裤子$prefix", "浅灰", GarmentKind.BOTTOM, id = "$prefix-bottom"),
            TodayItem("鞋$prefix", "黑色", GarmentKind.SHOES, id = "$prefix-shoes"),
            TodayItem("包$prefix", "燕麦棕", GarmentKind.BAG, id = "$prefix-bag"),
        ),
    )

    @Test fun reconcileKeepsCurrentLockAndLiked() {
        val first = realOutfit("o1", "a")
        val second = realOutfit("o2", "b")
        val c = ShuffleController(listOf(first, second))
        c.selectSlot(0)
        assertTrue(c.toggleLockSelected())
        assertTrue(c.toggleSaveCurrent())
        assertTrue(c.skip())
        // 锁定大衣保留，当前是第二套其余部位
        assertEquals("a-outer", c.current.items[0].id)
        assertEquals("b-top", c.current.items[1].id)

        // Room 发射新牌组顺序变化：当前套按原套定位，锁定与喜欢保留
        val renamedSecond = second.copy(
            items = second.items.map {
                if (it.id == "b-top") it.copy(name = "改名针织") else it
            },
        )
        c.reconcileOutfits(
            listOf(renamedSecond, first),
            availableItemIds = (first.items + second.items).map { it.id }.toSet(),
        )
        assertEquals(0, c.currentIndex)
        assertEquals("a-outer", c.current.items[0].id)
        assertEquals("改名针织", c.current.items[1].name)
        assertEquals(setOf(0), c.lockedSlots)
        assertEquals(1, c.likedOutfits.size)
    }

    @Test fun reconcileClearsDeletedLockAndClampsIndex() {
        val first = realOutfit("o1", "a")
        val second = realOutfit("o2", "b")
        val c = ShuffleController(listOf(first, second))
        c.selectSlot(0)
        assertTrue(c.toggleLockSelected())
        assertTrue(c.skip())
        // 锁定大衣被删：锁定清空，下标钳制不越界
        c.reconcileOutfits(
            listOf(second),
            availableItemIds = second.items.map { it.id }.toSet(),
        )
        assertEquals(0, c.currentIndex)
        assertTrue(c.lockedSlots.isEmpty())
        assertEquals("b-outer", c.current.items[0].id)
    }

    @Test fun likeOutfitAfterSkipDoesNotLikeCurrent() {
        val first = realOutfit("o1", "a")
        val second = realOutfit("o2", "b")
        val c = ShuffleController(listOf(first, second))
        val captured = c.current
        assertTrue(c.skip())
        // 落库回调晚到：只记捕获套，不喜欢届时当前套、不推进
        c.likeOutfit(captured)
        assertEquals(1, c.currentIndex)
        assertEquals(listOf("o1"), c.likedOutfits.map { it.id })
        assertTrue(!c.currentLiked)
    }

    @Test fun setLikedTargetsCapturedOutfitOnly() {
        val first = realOutfit("o1", "a")
        val second = realOutfit("o2", "b")
        val c = ShuffleController(listOf(first, second))
        assertTrue(c.setLiked(first, true))
        assertTrue(c.skip())
        assertTrue(!c.currentLiked)
        assertTrue(!c.setLiked(first, false))
        assertTrue(c.likedOutfits.isEmpty())
        assertTrue(!c.currentLiked)
    }

    @Test fun setLikedOutfitsRestoresStoredLikes() {
        val first = realOutfit("o1", "a")
        val second = realOutfit("o2", "b")
        val c = ShuffleController(listOf(first, second))
        // Room 已存喜欢恢复：当前套爱心与计数以已存标记为准，去重
        c.setLikedOutfits(listOf(first, first, second))
        assertTrue(c.currentLiked)
        assertEquals(2, c.likedOutfits.size)
        c.setLikedOutfits(emptyList())
        assertTrue(!c.currentLiked)
        assertTrue(c.likedOutfits.isEmpty())
    }

    // 信任批 P0-1（Issue #307）：洗牌复用今日成套门槛，少于 5 件也能洗。
    private fun item(id: String, kind: GarmentKind) =
        TodayItem("单品$id", "米白", kind, id = id)

    private fun outfitOf(id: String, vararg items: TodayItem) = TodayOutfit(
        id = id, weatherLine = "", reason = "真实搭配。", items = items.toList(),
    )

    @Test fun acceptsFewerThanFiveItemOutfits() {
        val two = outfitOf(
            "o1", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val dress = outfitOf("o2", item("d1", GarmentKind.DRESS))
        val c = ShuffleController(listOf(two, dress))
        assertEquals(2, c.current.items.size)
        assertTrue(c.skip())
        assertEquals(1, c.current.items.size)
        assertEquals("d1", c.current.items.single().id)
    }

    @Test fun lockFollowsKindAcrossCompositionsWithoutInjecting() {
        val split = outfitOf(
            "o1", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val dress = outfitOf(
            "o2", item("d1", GarmentKind.DRESS), item("s1", GarmentKind.SHOES),
        )
        val split2 = outfitOf(
            "o3", item("t2", GarmentKind.TOP), item("b2", GarmentKind.BOTTOM),
            item("s2", GarmentKind.SHOES),
        )
        val c = ShuffleController(listOf(split, dress, split2))
        c.selectSlot(0)
        assertTrue(c.toggleLockSelected())
        assertTrue(c.skip())
        // 连衣裙套没有上装：锁定上装不注入，不破坏成套
        assertEquals(listOf("d1", "s1"), c.current.items.map { it.id })
        assertTrue(c.lockedSlots.isEmpty())
        assertTrue(c.skip())
        // 回到上下装套：休眠的上装锁恢复生效，其余部位换新
        assertEquals(listOf("t1", "b2", "s2"), c.current.items.map { it.id })
        assertEquals(setOf(0), c.lockedSlots)
    }

    @Test fun selectedSlotClampsWhenOutfitShrinks() {
        val five = realOutfit("o1", "a")
        val two = outfitOf(
            "o2", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val c = ShuffleController(listOf(five, two))
        c.selectSlot(4)
        assertTrue(c.skip())
        assertTrue(c.selectedSlot in c.current.items.indices)
        // 选中件可直接锁定，不越界
        assertTrue(c.toggleLockSelected())
    }

    @Test fun canCombineAcrossDifferentSizes() {
        val a = outfitOf(
            "o1", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val same = outfitOf(
            "o2", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val dress = outfitOf("o3", item("d1", GarmentKind.DRESS))
        val c = ShuffleController(listOf(a, same, dress))
        // 锁上装加下装：第二套应用后与当前完全相同，第三套连衣裙不同，可组合
        assertTrue(c.canCombineWith(setOf(0, 1)))
        assertTrue(c.applyLockedSlotsAndContinue(setOf(0, 1)))
        assertEquals("o3", c.current.id)
        assertEquals(listOf("d1"), c.current.items.map { it.id })
    }

    @Test fun snapshotRestoresDormantLocksByItemId() {
        val split = outfitOf(
            "o1", item("t1", GarmentKind.TOP), item("b1", GarmentKind.BOTTOM),
        )
        val dress = outfitOf("o2", item("d1", GarmentKind.DRESS))
        val c = ShuffleController(listOf(split, dress))
        c.selectSlot(0)
        assertTrue(c.toggleLockSelected())
        assertTrue(c.skip())
        // 当前是连衣裙套，上装锁休眠；快照仍保存它，恢复后回上下装套生效
        val saved = c.snapshot()
        val restored = ShuffleController(listOf(split, dress))
        restored.restoreSavedState(saved)
        assertEquals("o2", restored.current.id)
        val back = ShuffleController(listOf(dress, split))
        back.restoreSavedState(saved.copy(cursorOutfitId = "o1", cursorIndex = 0))
        assertEquals(listOf("t1", "b1"), back.current.items.map { it.id })
        assertEquals(setOf(0), back.lockedSlots)
    }
}
