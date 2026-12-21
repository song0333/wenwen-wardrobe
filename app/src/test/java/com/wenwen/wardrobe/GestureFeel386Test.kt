package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.flowselector.lockDrawerDismissDecision
import com.wenwen.wardrobe.ui.gesture.cardRotationDegrees
import com.wenwen.wardrobe.ui.gesture.cardSwipeDirection
import com.wenwen.wardrobe.ui.shuffle.SwipeDecision
import com.wenwen.wardrobe.ui.shuffle.swipeDecision
import com.wenwen.wardrobe.ui.today.TodaySwipe
import com.wenwen.wardrobe.ui.today.todaySwipeDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #386 手感判定：今日与洗牌共用 72dp 位移阈值、
 * 1000dp/s 加 24dp 轻扫、强反向否决；抽屉 72dp 或
 * 800dp/s 加 12dp 关闭。以下数值按 dp 口径直接喂纯函数
 * （密度换算在界面层，比例关系一致）。
 */
class GestureFeel386Test {

    private fun card(offset: Float, velocity: Float): Int =
        cardSwipeDirection(offset, velocity, 72f, 1000f, 24f)

    @Test fun slowDragPastThresholdCommitsBothDirections() {
        assertEquals(1, card(72f, 0f))
        assertEquals(-1, card(-72f, 0f))
        assertEquals(1, card(200f, 100f))
        assertEquals(0, card(71f, 0f))
        assertEquals(0, card(-71f, 0f))
        assertEquals(0, card(0f, 5000f))
    }

    @Test fun flickCommitsBelowDisplacementThreshold() {
        // 轻扫：位移达到 24dp 且同向速度达到 1000dp/s
        assertEquals(1, card(24f, 1000f))
        assertEquals(-1, card(-24f, -1000f))
        assertEquals(1, card(40f, 1500f))
        // 任一条件略低于阈值都不提交
        assertEquals(0, card(23f, 2000f))
        assertEquals(0, card(40f, 999f))
        assertEquals(0, card(-40f, -999f))
    }

    @Test fun strongReverseVelocityVetoesNeverReverses() {
        // 已过位移阈值但强反向松手：回弹，不提交也不反向提交
        assertEquals(0, card(80f, -1000f))
        assertEquals(0, card(-80f, 1500f))
        assertEquals(0, card(30f, -1100f))
        // 弱反向不否决慢拖结果
        assertEquals(1, card(80f, -500f))
        assertEquals(-1, card(-80f, 500f))
    }

    @Test fun invalidInputsDegradeToNoCommit() {
        assertEquals(0, card(Float.NaN, 1000f))
        assertEquals(0, cardSwipeDirection(100f, 0f, 0f, 1000f, 24f))
        assertEquals(0, cardSwipeDirection(100f, 0f, 72f, 0f, 24f))
        assertEquals(0, cardSwipeDirection(100f, 0f, 72f, 1000f, 100f))
        // 速度非有限按零处理，退化为纯位移判定
        assertEquals(1, card(80f, Float.NaN))
        assertEquals(0, card(40f, Float.POSITIVE_INFINITY))
    }

    @Test fun todayAndShuffleShareSameDecision() {
        assertEquals(
            TodaySwipe.LIKE,
            todaySwipeDecision(30f, 72f, 1200f, 1000f, 24f),
        )
        assertEquals(
            TodaySwipe.NONE,
            todaySwipeDecision(80f, 72f, -1200f, 1000f, 24f),
        )
        assertEquals(
            SwipeDecision.SKIP,
            swipeDecision(-30f, -1200f, 72f, 1000f, 24f),
        )
        assertEquals(
            SwipeDecision.NONE,
            swipeDecision(-80f, 1200f, 72f, 1000f, 24f),
        )
    }

    @Test fun rotationByCardWidthCappedAtFiveDegrees() {
        assertEquals(0f, cardRotationDegrees(0f, 329f), 0.001f)
        // 拖到 72dp 阈值约 1.75 度，不在阈值处饱和
        assertEquals(1.75f, cardRotationDegrees(72f, 329f), 0.01f)
        assertEquals(5f, cardRotationDegrees(329f, 329f), 0.001f)
        assertEquals(-5f, cardRotationDegrees(-600f, 329f), 0.001f)
        assertEquals(0f, cardRotationDegrees(100f, 0f), 0.001f)
    }

    @Test fun drawerDismissByDisplacementOrFling() {
        fun drawer(offset: Float, velocity: Float): Boolean =
            lockDrawerDismissDecision(offset, velocity, 72f, 800f, 12f)
        assertTrue(drawer(72f, 0f))
        assertTrue(drawer(200f, 0f))
        // 位移达标后强向上也不否决（与卡片语义不同）
        assertTrue(drawer(80f, -1000f))
        assertFalse(drawer(71f, 0f))
        // 轻扫双等号
        assertTrue(drawer(12f, 800f))
        assertFalse(drawer(11f, 2000f))
        assertFalse(drawer(40f, 799f))
        // 向上速度不触发轻扫分支
        assertFalse(drawer(60f, -1000f))
        assertFalse(drawer(0f, 5000f))
        assertFalse(lockDrawerDismissDecision(100f, 0f, 0f, 800f, 12f))
    }
}
