package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.match.FanAction
import com.wenwen.wardrobe.ui.match.FanDirection
import com.wenwen.wardrobe.ui.match.FanGeometry
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.matchDisplaySlots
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

    @Test fun displayOrderIsOuterTopBottomShoesAccessory() {
        assertEquals(
            listOf(
                MatchSlot.OUTERWEAR, MatchSlot.TOP, MatchSlot.BOTTOM,
                MatchSlot.SHOES, MatchSlot.ACCESSORY,
            ),
            matchDisplaySlots,
        )
        // 枚举序不变，保存与试穿序不受展示序影响。
        assertEquals(MatchSlot.TOP, MatchSlot.entries.first())
    }

    @Test fun fanSectorsUpwardFromLeftToRight() {
        // 四扇区中心角（自正右逆时针）：157.5/112.5/67.5/22.5。
        listOf(157.5, 112.5, 67.5, 22.5).forEachIndexed { index, degrees ->
            val (x, y) = offsetAt(degrees)
            assertEquals(
                index,
                FanGeometry.sectorIndex(x, y, FanDirection.UP, deadZonePx = 36f),
            )
        }
        assertEquals(
            listOf("换一件", "锁定", "围绕它", "不穿"),
            FanAction.entries.map { it.label },
        )
    }

    @Test fun fanSectorsDownwardMirrorUpward() {
        listOf(157.5, 112.5, 67.5, 22.5).forEachIndexed { index, degrees ->
            val (x, y) = offsetAt(degrees)
            assertEquals(
                index,
                FanGeometry.sectorIndex(x, -y, FanDirection.DOWN, deadZonePx = 36f),
            )
        }
    }

    @Test fun fanDeadZoneAndBackSideCancel() {
        // 死区内松手取消。
        assertNull(FanGeometry.sectorIndex(0f, -20f, FanDirection.UP, 36f))
        assertNull(FanGeometry.sectorIndex(10f, 10f, FanDirection.DOWN, 36f))
        // 滑到半圆背面取消，不误触发对面动作。
        assertNull(FanGeometry.sectorIndex(0f, 100f, FanDirection.UP, 36f))
        assertNull(FanGeometry.sectorIndex(0f, -100f, FanDirection.DOWN, 36f))
    }

    @Test fun fanActionOffsetsMatchSectorCenters() {
        FanAction.entries.forEachIndexed { index, _ ->
            val offset = FanGeometry.actionOffset(
                index, FanAction.entries.size, FanDirection.UP, radiusPx = 96f,
            )
            assertEquals(
                index,
                FanGeometry.sectorIndex(
                    offset.x, offset.y, FanDirection.UP, deadZonePx = 36f,
                ),
            )
            val down = FanGeometry.actionOffset(
                index, FanAction.entries.size, FanDirection.DOWN, radiusPx = 96f,
            )
            assertEquals(
                index,
                FanGeometry.sectorIndex(
                    down.x, down.y, FanDirection.DOWN, deadZonePx = 36f,
                ),
            )
            assertTrue("朝下扇形动作钮在锚点下方", down.y > 0f)
            assertTrue("朝上扇形动作钮在锚点上方", offset.y < 0f)
        }
    }

    @Test fun fanDirectionFlipsNearTop() {
        // 顶部带锚点上方放不下半径加钮半宽，朝下展开。
        assertEquals(
            FanDirection.DOWN,
            FanGeometry.directionFor(
                anchorY = 150f, radiusPx = 96f,
                buttonHalfPx = 28f, topSafePx = 72f,
            ),
        )
        assertEquals(
            FanDirection.UP,
            FanGeometry.directionFor(
                anchorY = 500f, radiusPx = 96f,
                buttonHalfPx = 28f, topSafePx = 72f,
            ),
        )
    }

    @Test fun fanAnchorClampedInsideViewport() {
        val clamped = FanGeometry.clampAnchorX(
            anchorX = 20f, radiusPx = 96f, buttonHalfPx = 28f,
            viewportWidthPx = 361f, edgeMarginPx = 8f,
        )
        assertEquals(132f, clamped, 0.01f)
        val centered = FanGeometry.clampAnchorX(
            anchorX = 180f, radiusPx = 96f, buttonHalfPx = 28f,
            viewportWidthPx = 200f, edgeMarginPx = 8f,
        )
        assertEquals(100f, centered, 0.01f)
    }

    @Test fun shuffleUnlockedKeepsLockedAndExplicitEmpty() {
        val controller = demoMatchController()
        val lockedTop = controller.itemOf(MatchSlot.TOP)
        controller.clearSlot(MatchSlot.ACCESSORY)
        val changed = controller.shuffleUnlocked(Random(520))
        assertTrue("未锁部位应有换件", changed > 0)
        assertEquals(lockedTop, controller.itemOf(MatchSlot.TOP))
        assertTrue(controller.isLocked(MatchSlot.TOP))
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertTrue(controller.isExplicitEmpty(MatchSlot.ACCESSORY))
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
        val controller = demoMatchController(emptySlot = MatchSlot.ACCESSORY)
        val topBefore = controller.itemOf(MatchSlot.TOP)
        val bottomBefore = controller.itemOf(MatchSlot.BOTTOM)
        val outcome = controller.aroundSlot(MatchSlot.BOTTOM)
        assertTrue(controller.isLocked(MatchSlot.BOTTOM))
        assertEquals(bottomBefore, controller.itemOf(MatchSlot.BOTTOM))
        assertEquals(topBefore, controller.itemOf(MatchSlot.TOP))
        assertTrue(outcome.changed)
        assertTrue(controller.itemOf(MatchSlot.ACCESSORY) != null)
    }

    @Test fun aroundSlotKeepsExplicitEmptyUnfilled() {
        val controller = demoMatchController()
        controller.clearSlot(MatchSlot.ACCESSORY)
        controller.aroundSlot(MatchSlot.TOP)
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
        assertTrue(controller.isExplicitEmpty(MatchSlot.ACCESSORY))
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

    @Test fun emptySlotFanLockRejectedAndSkipIsExplicitEmpty() {
        val controller = MatchController(demoMatchPool)
        assertFalse(controller.setLocked(MatchSlot.TOP, locked = true))
        assertTrue(controller.clearSlot(MatchSlot.ACCESSORY))
        assertTrue(controller.isExplicitEmpty(MatchSlot.ACCESSORY))
        // 亲手留空后 AI 补全不回填，空位虚线语义成立。
        controller.aiComplete()
        assertNull(controller.itemOf(MatchSlot.ACCESSORY))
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
        controller.clearSlot(MatchSlot.ACCESSORY)
        val saved = controller.savedState(menuExpanded = false)
        val restored = MatchController(demoMatchPool)
        restored.restoreSavedState(saved)
        assertTrue(restored.isLocked(MatchSlot.TOP))
        assertTrue(restored.isLocked(MatchSlot.BOTTOM))
        assertTrue(restored.isExplicitEmpty(MatchSlot.ACCESSORY))
        assertEquals(
            controller.itemOf(MatchSlot.BOTTOM)?.id,
            restored.itemOf(MatchSlot.BOTTOM)?.id,
        )
    }
}
