package com.wenwen.wardrobe.ui.gesture

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

/**
 * 卡片滑动手感常量（Issue #386，codex 讨论定版）。
 * 今日与洗牌共用同一套提交手感：位移阈值 72dp（延续 #363 现行
 * 口径，历史 56dp 已被取代），轻扫 1000dp/s 加最小位移 24dp
 * 同向触发，强反向只否决回弹、绝不反向提交。抽屉关闭阈值
 * 数值相同但语义独立，常量在抽屉文件私有，不共用本表。
 * 不进 DesignTokens：这是手势行为参数，不是视觉令牌。
 */
const val CARD_COMMIT_DISTANCE_DP: Float = 72f
const val CARD_FLICK_VELOCITY_DP_PER_SEC: Float = 1000f
const val CARD_FLICK_MIN_DISTANCE_DP: Float = 24f
// 结算时长已迁入令牌层 Motion.cardSettleMs（Issue #389）。

/** 旋转线性系数：滑满一卡宽对应 8 度，实际钳制正负 5 度。 */
const val CARD_ROTATION_DEGREES_PER_WIDTH: Float = 8f
const val CARD_MAX_ROTATION_DEGREES: Float = 5f

/**
 * 卡片滑动方向判定，纯逻辑方便单元测试。返回 -1 左、0 不提交、
 * 1 右，方向只由位移符号决定，速度只加速触发或否决：
 * 1. 强反向否决：速度与位移异号且绝对值达到轻扫阈值，回弹；
 * 2. 位移达到提交阈值，沿位移方向提交（慢拖行为不变）；
 * 3. 位移达到轻扫最小距离且同向速度达到轻扫阈值，提交；
 * 4. 其余不提交。
 * 阈值非法（非有限或不大于零、最小距离大于提交阈值）或位移
 * 非有限都不提交；速度非有限按零处理，退化为纯位移判定。
 * 单位由调用方按密度换算成 px 与 px/s 后传入。
 */
fun cardSwipeDirection(
    offsetPx: Float,
    velocityPxPerSec: Float,
    commitThresholdPx: Float,
    flickVelocityThresholdPxPerSec: Float,
    flickMinDistancePx: Float,
): Int {
    if (!offsetPx.isFinite() || offsetPx == 0f) return 0
    if (!commitThresholdPx.isFinite() || commitThresholdPx <= 0f) return 0
    if (!flickVelocityThresholdPxPerSec.isFinite() ||
        flickVelocityThresholdPxPerSec <= 0f
    ) {
        return 0
    }
    if (!flickMinDistancePx.isFinite() || flickMinDistancePx <= 0f ||
        flickMinDistancePx > commitThresholdPx
    ) {
        return 0
    }
    val velocity = if (velocityPxPerSec.isFinite()) velocityPxPerSec else 0f
    val direction = if (offsetPx > 0f) 1 else -1
    val sameDirectionVelocity = velocity * direction
    if (sameDirectionVelocity <= -flickVelocityThresholdPxPerSec) return 0
    if (abs(offsetPx) >= commitThresholdPx) return direction
    if (abs(offsetPx) >= flickMinDistancePx &&
        sameDirectionVelocity >= flickVelocityThresholdPxPerSec
    ) {
        return direction
    }
    return 0
}

/**
 * 跟手旋转角度：按卡宽比例线性，滑满一卡宽对应 8 度，
 * 钳制正负 5 度，与提交阈值解耦（Issue #386 旋转微调）。
 * 卡宽非法时不转。支点保持中心，不下移。
 */
fun cardRotationDegrees(offsetPx: Float, widthPx: Float): Float {
    if (!offsetPx.isFinite() || !widthPx.isFinite() || widthPx <= 0f) return 0f
    return (offsetPx / widthPx * CARD_ROTATION_DEGREES_PER_WIDTH)
        .coerceIn(-CARD_MAX_ROTATION_DEGREES, CARD_MAX_ROTATION_DEGREES)
}

/**
 * 一次手势的速度采样状态。观察器在 Initial pass 只读记录
 * down/move/up，不消费事件、不参与横纵竞争；up 时算出速度
 * 快照供 Main pass 的拖拽结束判定读取，停顿后松手会因 up
 * 样本把残留速度压下去，不误触发轻扫。取消时快照不被读取，
 * 下一次 down 重置，不跨手势沿用。
 */
class PointerVelocityState {
    private val tracker = VelocityTracker()

    /** 最近一次手势结束时的速度快照，px/s。 */
    var velocity: Velocity = Velocity.Zero
        private set

    internal fun begin(timeMillis: Long, position: Offset) {
        tracker.resetTracking()
        velocity = Velocity.Zero
        tracker.addPosition(timeMillis, position)
    }

    internal fun add(timeMillis: Long, position: Offset) {
        tracker.addPosition(timeMillis, position)
    }

    internal fun finish(timeMillis: Long, position: Offset) {
        tracker.addPosition(timeMillis, position)
        velocity = tracker.calculateVelocity()
    }
}

/**
 * 只读速度观察器：挂在拖拽节点外层，Initial pass 先于
 * detectHorizontalDragGestures 的 Main pass 拿到 up 样本，
 * 结束判定读到的速度包含抬起时刻。onPointerDown 在每次
 * 新指针按下时回调，供调用方锁存本次手势资格。
 */
fun Modifier.observePointerVelocity(
    state: PointerVelocityState,
    onPointerDown: () -> Unit = {},
): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        var activeId: PointerId? = null
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            for (change in event.changes) {
                when {
                    activeId == null && change.pressed && !change.previousPressed -> {
                        activeId = change.id
                        state.begin(change.uptimeMillis, change.position)
                        onPointerDown()
                    }
                    change.id == activeId && change.pressed ->
                        state.add(change.uptimeMillis, change.position)
                    change.id == activeId && !change.pressed -> {
                        state.finish(change.uptimeMillis, change.position)
                        activeId = null
                    }
                }
            }
        }
    }
}
