package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.match.FanAction
import com.wenwen.wardrobe.ui.match.FanDirection
import com.wenwen.wardrobe.ui.match.CriticalSpring
import com.wenwen.wardrobe.ui.match.FanGeometry
import com.wenwen.wardrobe.ui.match.FanPhase
import com.wenwen.wardrobe.ui.match.fanPhaseAt
import com.wenwen.wardrobe.ui.match.fanSessionAccepts
import com.wenwen.wardrobe.ui.match.displayLabel
import com.wenwen.wardrobe.ui.match.fanShouldExecute
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.matchLogicalPageOf
import com.wenwen.wardrobe.ui.match.matchVisibleSlots
import com.wenwen.wardrobe.ui.match.shuffleUnlockedNotice
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #520：部位横滑带加长按半圆扇形菜单。
 * 扇区判定、死区、顶部翻转、边缘钳制、骰子洗牌未锁、
 * 围绕预锁定、扇形锁定幂等，逐项对 Issue 测试清单。
 */
class MatchFan520Test {

    private fun offsetAt(degreesFromRight: Double, radius: Float = 100f) =
        Pair(
            (cos(Math.toRadians(degreesFromRight)) * radius).toFloat(),
            (-sin(Math.toRadians(degreesFromRight)) * radius).toFloat(),
        )

    @Test fun displayOrderIsOuterTopBottomShoes() {
        assertEquals(
            listOf(
                MatchSlot.OUTERWEAR, MatchSlot.TOP, MatchSlot.BOTTOM,
                MatchSlot.SHOES,
            ),
            matchVisibleSlots,
        )
        // Issue #634 权重行高令牌：外套 148、上衣下装 156、
        // 鞋 100，合计 560，实际卡高按可用高弹性收缩。
        assertEquals(
            148f,
            WenwenTokens.Match.containerCardHeightOuter.value, 0.01f,
        )
        assertEquals(
            156f,
            WenwenTokens.Match.containerCardHeightTopBottom.value,
            0.01f,
        )
        assertEquals(
            100f,
            WenwenTokens.Match.containerCardHeightShoes.value, 0.01f,
        )
        // 枚举序不变，保存与试穿序不受展示序影响。
        assertEquals(MatchSlot.TOP, MatchSlot.entries.first())
    }

    @Test fun sentinelLoopMapsToRealPages() {
        // Issue #634：pages=4（3 件加空位页），pager 共 6 页，
        // 左哨兵 0 映末件 2（空位页 3 不作左哨兵），
        // 右哨兵 5 映首件 0，真实页 1..4 映 0..3。
        assertEquals(2, matchLogicalPageOf(0, pageCount = 4))
        assertEquals(0, matchLogicalPageOf(1, pageCount = 4))
        assertEquals(1, matchLogicalPageOf(2, pageCount = 4))
        assertEquals(2, matchLogicalPageOf(3, pageCount = 4))
        assertEquals(3, matchLogicalPageOf(4, pageCount = 4))
        assertEquals(0, matchLogicalPageOf(5, pageCount = 4))
        // 单件加空位 pages=2：左哨兵映唯一件 0，右哨兵映 0。
        assertEquals(0, matchLogicalPageOf(0, pageCount = 2))
        assertEquals(0, matchLogicalPageOf(1, pageCount = 2))
        assertEquals(1, matchLogicalPageOf(2, pageCount = 2))
        assertEquals(0, matchLogicalPageOf(3, pageCount = 2))
        // 单页不循环，原样映射。
        assertEquals(0, matchLogicalPageOf(0, pageCount = 1))
    }

    @Test fun fanSectorsUpwardThreeCenters150_90_30() {
        // 三扇区中心 150/90/30 度（Issue #599：换一件移出
        // 扇形归横滑），扇区边界 120/60 度。
        listOf(150.0, 90.0, 30.0).forEachIndexed { index, degrees ->
            val (x, y) = offsetAt(degrees)
            assertEquals(
                index,
                FanGeometry.sectorIndex(x, y, FanDirection.UP, deadZonePx = 18f),
            )
        }
        assertEquals(
            listOf("锁定", "围绕它", "不穿"),
            FanAction.entries.map { it.label },
        )
        // 扇区边界：121 度归锁定、119 度归围绕它，
        // 61 度归围绕它、59 度归不穿。
        listOf(121.0 to 0, 119.0 to 1, 61.0 to 1, 59.0 to 2)
            .forEach { (degrees, index) ->
                val (x, y) = offsetAt(degrees)
                assertEquals(
                    index,
                    FanGeometry.sectorIndex(
                        x, y, FanDirection.UP, deadZonePx = 18f,
                    ),
                )
            }
        // 令牌定版：半径 92、钮 48、死区 18、长按 420（#534）。
        assertEquals(92f, WenwenTokens.Match.fanRadius.value, 0.01f)
        assertEquals(48f, WenwenTokens.Match.fanButtonSize.value, 0.01f)
        assertEquals(18f, WenwenTokens.Match.fanDeadZone.value, 0.01f)
        assertEquals(420, WenwenTokens.Motion.fanLongPressMs)
        assertEquals(220, WenwenTokens.Motion.fanEnterMs)
        assertEquals(180, WenwenTokens.Motion.fanExitMs)
    }

    @Test fun fanSectorsDownwardMirrorUpward() {
        listOf(150.0, 90.0, 30.0).forEachIndexed { index, degrees ->
            val (x, y) = offsetAt(degrees)
            assertEquals(
                index,
                FanGeometry.sectorIndex(x, -y, FanDirection.DOWN, deadZonePx = 18f),
            )
        }
    }

    @Test fun fanDeadZoneParameterizedAndBackSideCancel() {
        // 死区 18 参数化：17 内取消、越过死区可命中端项。
        assertNull(FanGeometry.sectorIndex(0f, -17f, FanDirection.UP, 18f))
        assertEquals(2, FanGeometry.sectorIndex(19f, 0f, FanDirection.UP, 18f))
        assertNull(FanGeometry.sectorIndex(10f, 10f, FanDirection.DOWN, 18f))
        // 手指还停在按压卡上不误高亮端项。
        assertNull(
            FanGeometry.sectorIndex(
                100f, 0f, FanDirection.UP, 18f, onPressArea = true,
            ),
        )
        // 滑到半圆背面取消，不误触发对面动作。
        assertNull(FanGeometry.sectorIndex(0f, 100f, FanDirection.UP, 18f))
        assertNull(FanGeometry.sectorIndex(0f, -100f, FanDirection.DOWN, 18f))
        // 超窗钳制到端项，不越界。
        val (x, y) = offsetAt(175.0)
        assertEquals(0, FanGeometry.sectorIndex(x, y, FanDirection.UP, 18f))
    }

    @Test fun fanActionOffsetsMatchSectorCenters() {
        FanAction.entries.forEachIndexed { index, _ ->
            val offset = FanGeometry.actionOffset(
                index, FanAction.entries.size, FanDirection.UP, radiusPx = 92f,
            )
            assertEquals(
                index,
                FanGeometry.sectorIndex(
                    offset.x, offset.y, FanDirection.UP, deadZonePx = 18f,
                ),
            )
            val down = FanGeometry.actionOffset(
                index, FanAction.entries.size, FanDirection.DOWN, radiusPx = 92f,
            )
            assertEquals(
                index,
                FanGeometry.sectorIndex(
                    down.x, down.y, FanDirection.DOWN, deadZonePx = 18f,
                ),
            )
            // 三扇区中心都在锚点上方（朝上）/下方（朝下），
            // 端项 150/30 度纵偏移为半径一半。
            if (index == 0 || index == FanAction.entries.lastIndex) {
                assertEquals(-46f, offset.y, 0.01f)
                assertEquals(46f, down.y, 0.01f)
            } else {
                assertTrue("朝下扇形动作钮在锚点下方", down.y > 0f)
                assertTrue("朝上扇形动作钮在锚点上方", offset.y < 0f)
            }
        }
    }

    @Test fun fanDirectionFlipsNearTop() {
        assertEquals(
            FanDirection.DOWN,
            FanGeometry.directionFor(
                anchorY = 150f, radiusPx = 92f,
                buttonHalfPx = 29f, topSafePx = 72f,
            ),
        )
        assertEquals(
            FanDirection.UP,
            FanGeometry.directionFor(
                anchorY = 500f, radiusPx = 92f,
                buttonHalfPx = 29f, topSafePx = 72f,
            ),
        )
    }

    @Test fun fanWindowRotatesNearEdgeWithoutMovingAnchor() {
        // 361dp 宽、锚点贴左边缘：窗口旋转/收窄，锚点不动，
        // 三项完整落在安全区内（项半宽 29 加边距 8）。
        val window = FanGeometry.solveWindow(
            itemCount = 3,
            anchorX = 40f, anchorY = 412f,
            screenWidthPx = 361f, screenHeightPx = 800f,
            direction = FanDirection.UP,
            baseRadiusPx = 92f, itemHalfPx = 29f, edgeMarginPx = 8f,
            minArcPerItemPx = 56f, maxRadiusPx = 260f, maxTilt = 2.0,
            safeTopPx = 72f, safeBottomPx = 76f,
        )
        FanAction.entries.forEachIndexed { index, _ ->
            val offset = FanGeometry.actionOffset(
                index, 3, FanDirection.UP, window.radiusPx,
                window.sweepStart, window.sweepEnd,
            )
            val x = 40f + offset.x
            val y = 412f + offset.y
            assertTrue("项 $index 左不出屏 x=$x", x - 29f >= 8f - 0.01f)
            assertTrue("项 $index 右不出屏 x=$x", x + 29f <= 361f - 8f + 0.01f)
            assertTrue("项 $index 上不出屏 y=$y", y - 29f >= 72f + 8f - 0.01f)
            assertTrue("项 $index 下不出屏 y=$y", y + 29f <= 800f - 76f - 8f + 0.01f)
        }
        // 屏幕中部三扇区窗口正负 60 度（Issue #599）。
        val centered = FanGeometry.solveWindow(
            itemCount = 3,
            anchorX = 180f, anchorY = 412f,
            screenWidthPx = 361f, screenHeightPx = 800f,
            direction = FanDirection.UP,
            baseRadiusPx = 92f, itemHalfPx = 29f, edgeMarginPx = 8f,
            minArcPerItemPx = 56f, maxRadiusPx = 260f, maxTilt = 2.0,
            safeTopPx = 72f, safeBottomPx = 76f,
        )
        assertEquals(92f, centered.radiusPx, 0.01f)
        assertEquals(-Math.PI / 3, centered.sweepStart, 1e-9)
        assertEquals(Math.PI / 3, centered.sweepEnd, 1e-9)
        // 顶带朝下、底栏占用下恒有解。
        val downward = FanGeometry.solveWindow(
            itemCount = 3,
            anchorX = 180f, anchorY = 220f,
            screenWidthPx = 361f, screenHeightPx = 800f,
            direction = FanDirection.DOWN,
            baseRadiusPx = 92f, itemHalfPx = 29f, edgeMarginPx = 8f,
            minArcPerItemPx = 56f, maxRadiusPx = 260f, maxTilt = 2.0,
            safeTopPx = 72f, safeBottomPx = 76f,
        )
        assertTrue(downward.sweepEnd > downward.sweepStart)
    }

    @Test fun fanWindowClampedWithinHalfCircleAtEdges() {
        // 左、右边缘与顶部朝下：窗口钳制正负 90 度内，
        // 三项完整落在安全区（Issue #599）。
        listOf(
            Triple(30f, 412f, FanDirection.UP),
            Triple(331f, 412f, FanDirection.UP),
            Triple(180f, 220f, FanDirection.DOWN),
        ).forEach { (anchorX, anchorY, direction) ->
            val window = FanGeometry.solveWindow(
                itemCount = 3,
                anchorX = anchorX, anchorY = anchorY,
                screenWidthPx = 361f, screenHeightPx = 800f,
                direction = direction,
                baseRadiusPx = 92f, itemHalfPx = 29f, edgeMarginPx = 8f,
                minArcPerItemPx = 56f, maxRadiusPx = 260f, maxTilt = 2.0,
                safeTopPx = 72f, safeBottomPx = 76f,
            )
            assertTrue(window.sweepStart >= -Math.PI / 2 - 1e-9)
            assertTrue(window.sweepEnd <= Math.PI / 2 + 1e-9)
            assertTrue(window.sweepEnd > window.sweepStart)
        }
    }

    @Test fun criticalSpringPortSettlesWithoutOvershoot() {
        // fluxdo _CriticalSpring 移植：领先 0.13s 比尾随 0.30s
        // 先到位，临界阻尼不过冲，settled 判定与原文件一致。
        val lead = CriticalSpring(0.13)
        val trail = CriticalSpring(0.30)
        lead.snapTo(-1.0); trail.snapTo(-1.0)
        var leadSettledAt = -1
        var trailSettledAt = -1
        for (frame in 1..240) {
            lead.step(1.0, 1.0 / 60.0)
            trail.step(1.0, 1.0 / 60.0)
            assertTrue("临界阻尼不过冲", lead.value <= 1.0 + 1e-9)
            assertTrue("临界阻尼不过冲", trail.value <= 1.0 + 1e-9)
            if (leadSettledAt < 0 && lead.settledAt(1.0)) leadSettledAt = frame
            if (trailSettledAt < 0 && trail.settledAt(1.0)) trailSettledAt = frame
        }
        assertTrue("领先端先到位", leadSettledAt in 1 until trailSettledAt)
        // 大步长细分不发散。
        val coarse = CriticalSpring(0.13)
        coarse.step(1.0, 0.5)
        assertTrue(coarse.value.isFinite() && coarse.value <= 1.0 + 1e-9)
        // 目标改向保留速度。
        val redirect = CriticalSpring(0.22)
        repeat(10) { redirect.step(1.0, 1.0 / 60.0) }
        val velocityBefore = redirect.velocity
        redirect.step(-1.0, 0.0)
        assertEquals(velocityBefore, redirect.velocity, 1e-12)
    }

    @Test fun fanLabelCenterClampsInsideViewport() {
        val center = FanGeometry.labelCenter(
            itemCenter = androidx.compose.ui.geometry.Offset(40f, 320f),
            labelPhi = -Math.PI / 2,
            direction = FanDirection.UP,
            clearancePx = 35f,
            labelSize = androidx.compose.ui.unit.IntSize(64, 32),
            viewportSize = androidx.compose.ui.unit.IntSize(361, 800),
            pressRect = null,
            marginPx = 12f,
            safeTopPx = 0f,
            safeBottomPx = 0f,
        )
        assertTrue(center.x - 32f >= 12f - 0.01f)
        assertTrue(center.y - 16f >= 12f - 0.01f)
        // 朝下改放按压卡正上方。
        val above = FanGeometry.labelCenter(
            itemCenter = androidx.compose.ui.geometry.Offset(180f, 312f),
            labelPhi = 0.0,
            direction = FanDirection.DOWN,
            clearancePx = 35f,
            labelSize = androidx.compose.ui.unit.IntSize(64, 32),
            viewportSize = androidx.compose.ui.unit.IntSize(361, 800),
            pressRect = androidx.compose.ui.geometry.Rect(88f, 140f, 272f, 220f),
            marginPx = 12f,
            safeTopPx = 0f,
            safeBottomPx = 0f,
        )
        assertEquals(180f, above.x, 0.01f)
        assertEquals(140f - 12f - 16f, above.y, 0.01f)
    }

    @Test fun fanDirectionCountsEdgeMargin() {
        // 终审 P1 例：anchorY=193、半径 92、项半宽 29、顶安全
        // 72、边距 8，端项中心 101 越过安全下限 109，必须翻转。
        assertEquals(
            FanDirection.DOWN,
            FanGeometry.directionFor(
                anchorY = 193f, radiusPx = 92f, buttonHalfPx = 29f,
                topSafePx = 72f, edgeMarginPx = 8f,
            ),
        )
        assertEquals(
            FanDirection.UP,
            FanGeometry.directionFor(
                anchorY = 201f, radiusPx = 92f, buttonHalfPx = 29f,
                topSafePx = 72f, edgeMarginPx = 8f,
            ),
        )
    }

    @Test fun fanGestureRaceDecisions() {
        // 展开中抬手取消、收回中禁止执行、Open 有高亮才执行。
        assertFalse(fanShouldExecute(FanPhase.Opening, FanAction.LOCK))
        assertFalse(fanShouldExecute(FanPhase.Closing, FanAction.LOCK))
        assertFalse(fanShouldExecute(FanPhase.Executing, FanAction.LOCK))
        assertFalse(fanShouldExecute(FanPhase.Open, null))
        assertTrue(fanShouldExecute(FanPhase.Open, FanAction.LOCK))
        // 展开时长边界与 reduce-motion 直切。
        assertEquals(FanPhase.Opening, fanPhaseAt(219, 220, false))
        assertEquals(FanPhase.Open, fanPhaseAt(220, 220, false))
        assertEquals(FanPhase.Open, fanPhaseAt(0, 220, true))
        // 新按压覆盖旧收回动画，旧 session 迟到更新拒绝。
        assertTrue(fanSessionAccepts(null, 100L))
        assertTrue(fanSessionAccepts(100L, 200L))
        assertTrue(fanSessionAccepts(200L, 200L))
        assertFalse(fanSessionAccepts(200L, 100L))
    }

    @Test fun shuffleUnlockedKeepsLockedAndExplicitEmpty() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        val historyBag = controller.itemOf(MatchSlot.ACCESSORY)
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        val changed = controller.shuffleUnlocked(Random(520))
        assertTrue("未锁部位应有换件", changed > 0)
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertNull(controller.itemOf(MatchSlot.SHOES))
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        // Issue #597：历史包不被洗牌替换。
        assertEquals(historyBag, controller.itemOf(MatchSlot.ACCESSORY))
    }

    @Test fun shuffleUnlockedAllLockedChangesNothing() {
        val controller = demoMatchController()
        MatchSlot.entries.forEach { controller.setLocked(it, locked = true) }
        val before = MatchSlot.entries.associateWith { controller.itemOf(it) }
        assertEquals(0, controller.shuffleUnlocked(Random(1)))
        assertEquals(before, MatchSlot.entries.associateWith {
            controller.itemOf(it)
        })
        assertFalse(controller.canShuffleUnlocked)
        assertEquals(
            "都锁定了，先取消一件的锁定再洗牌。",
            shuffleUnlockedNotice(controller, saving = false),
        )
    }

    @Test fun shuffleUnlockedNeverPutsDressUnderTop() {
        // 下装备选含裙装（演示池针织半裙归下装），上衣已选时
        // 洗牌下装不许洗出连衣裙类与上衣叠穿。
        repeat(40) { seed ->
            val controller = demoMatchController()
            controller.shuffleUnlocked(Random(seed))
            val bottom = controller.itemOf(MatchSlot.BOTTOM)
            if (controller.itemOf(MatchSlot.TOP) != null) {
                assertFalse(bottom?.category == Category.DRESS)
            }
        }
    }

    @Test fun aroundSlotLocksAnchorAndFillsOnlyEmpty() {
        val controller = demoMatchController(emptySlot = MatchSlot.SHOES)
        val topBefore = controller.itemOf(MatchSlot.TOP)
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        val outcome = controller.aroundSlot(MatchSlot.BOTTOM)
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
        assertEquals(bottomBefore, controller.itemOf(MatchSlot.BOTTOM))
        assertEquals(topBefore, controller.itemOf(MatchSlot.TOP))
        assertTrue(outcome.changed)
        assertTrue(controller.itemOf(MatchSlot.SHOES) != null)
    }

    @Test fun aroundSlotKeepsExplicitEmptyUnfilled() {
        val controller = demoMatchController()
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        controller.aroundSlot(MatchSlot.TOP)
        assertNull(controller.itemOf(MatchSlot.SHOES))
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    @Test fun fanLockIsIdempotentNotToggle() {
        val controller = demoMatchController()
        // 演示上衣初始已锁定，扇形再执行锁定保持锁定不解锁。
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.setLocked(MatchSlot.TOP, locked = true))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.setLocked(MatchSlot.BOTTOM, locked = true))
        assertTrue(controller.setLocked(MatchSlot.BOTTOM, locked = true))
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
    }

    @Test fun fanLockLabelFlipsToUnlockWhenLocked() {
        // Issue #539：已锁定时扇形锁定项改「解锁」，未锁定保持「锁定」。
        assertEquals("锁定", FanAction.LOCK.displayLabel(locked = false))
        assertEquals("解锁", FanAction.LOCK.displayLabel(locked = true))
        assertEquals("不穿", FanAction.SKIP.displayLabel(locked = true))
        val controller = demoMatchController()
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.setLocked(MatchSlot.TOP, locked = false))
        assertFalse(controller.isLocked(MatchSlot.TOP))
        assertTrue(controller.setLocked(MatchSlot.TOP, locked = true))
        assertTrue(controller.isLocked(MatchSlot.TOP))
    }

    @Test fun emptySlotFanLockRejectedAndSkipIsExplicitEmpty() {
        val controller = MatchController(demoMatchPool)
        assertFalse(controller.setLocked(MatchSlot.TOP, locked = true))
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        assertTrue(controller.isExplicitEmpty(MatchSlot.SHOES))
        // 亲手留空后 AI 补全不回填，空位虚线语义成立。
        controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.SHOES))
    }

    @Test fun manualReplaceAndRotateNeverPutDressUnderTop() {
        val controller = demoMatchController()
        val dress = controller.optionsOf(MatchSlot.BOTTOM)
            .first { it.category == Category.DRESS }
        // 上衣已选时横滑/选择器换连衣裙被守卫拒绝，选择不变。
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        assertFalse(controller.replace(MatchSlot.BOTTOM, dress))
        assertEquals(bottomBefore, controller.itemOf(MatchSlot.BOTTOM))
        // 扇形换一件轮换多次也永不落到连衣裙。
        repeat(6) {
            controller.rotate(MatchSlot.BOTTOM)
            assertFalse(
                controller.itemOf(MatchSlot.BOTTOM)?.category == Category.DRESS,
            )
        }
        // 清空上衣后连衣裙可换入，随后上衣换入被拒绝。
        controller.clearSlot(MatchSlot.TOP)
        assertTrue(controller.replace(MatchSlot.BOTTOM, dress))
        val top = controller.optionsOf(MatchSlot.TOP).first()
        assertFalse(controller.replace(MatchSlot.TOP, top))
        assertFalse(controller.rotate(MatchSlot.TOP))
    }

    @Test fun selectAndLockDressClearsConflictingTop() {
        val controller = demoMatchController()
        val dress = controller.optionsOf(MatchSlot.BOTTOM)
            .first { it.category == Category.DRESS }
        assertTrue(controller.selectAndLock(dress))
        assertEquals(dress, controller.itemOf(MatchSlot.BOTTOM))
        assertNull(controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
    }

    @Test fun lockedStateSurvivesSavedStateRestore() {
        val controller = demoMatchController()
        controller.setLocked(MatchSlot.BOTTOM, locked = true)
        assertTrue(controller.clearSlot(MatchSlot.SHOES))
        val saved = controller.savedState(menuExpanded = false)
        val restored = MatchController(demoMatchPool)
        restored.restoreSavedState(saved)
        assertTrue(restored.isLocked(MatchSlot.TOP))
        assertTrue(restored.isLocked(MatchSlot.BOTTOM))
        assertTrue(restored.isExplicitEmpty(MatchSlot.SHOES))
        // Issue #597：历史包随保存态恢复不丢。
        assertEquals("bag-tote", restored.itemOf(MatchSlot.ACCESSORY)?.id)
        assertEquals(
            controller.itemOf(MatchSlot.BOTTOM)?.id,
            restored.itemOf(MatchSlot.BOTTOM)?.id,
        )
    }
}
