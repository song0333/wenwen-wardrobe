/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * 临界阻尼弹簧积分（CriticalSpring）、扇形窗口旋转/收窄求解
 * （FanGeometry.solveWindow）、极轴偏角坐标与高亮胶囊/标签跟随
 * 机制移植自 fluxdo（Lingyan000/fluxdo，GPL-3.0）源文件
 * lib/widgets/common/radial_long_press_menu.dart，Dart 逐行翻
 * Kotlin，参数与判定口径与原文件一致；Compose 绘制层为本项目
 * 自写。来源登记见仓库根 THIRD-PARTY-NOTICES。
 */
package com.wenwen.wardrobe.ui.match

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.LocalWenwenDarkTheme
import com.wenwen.wardrobe.ui.theme.WenwenMotion
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 长按半圆扇形菜单（Issue #520 建、#534 fluxdo 对齐）。
 * 长按 420ms 旁观不消费、环形进度反馈，超 slop 放行横竖滑；
 * 锚点贴当前卡上沿/下沿根坐标不挪锚点，贴边靠窗口旋转/收窄
 * 求解防出屏；展开 220ms easeOutCubic（半径 0.55 倍长大、缩放
 * 0.4 到 1、聚光压暗），收回 180ms；高亮是临界阻尼双弹簧胶囊
 * （领先 0.13s、尾随 0.30s）加图标放大 6%，标签外置药丸
 * 0.22s 弹簧跟随不挡手指；端项均匀排布到水平线；执行震动、
 * 死区松手取消不震；reduce-motion 直切。几何判定纯函数可单测，
 * 展示层只消费结果，手势跟踪在 MatchScreen 部位带。
 */

/**
 * 扇形三动作（Issue #599：换一件移出扇形，横滑已承担换件），
 * 顺序即弧上从左到右的排布，三扇区中心 150/90/30 度。
 */
enum class FanAction(val label: String) {
    LOCK("锁定"),
    AROUND("围绕它"),
    SKIP("不穿"),
}

/** 扇形动作展示文案（Issue #539）：已锁定时锁定项改「解锁」。 */
fun FanAction.displayLabel(locked: Boolean): String =
    if (this == FanAction.LOCK && locked) "解锁" else label

/** 扇形朝向：锚点上方展开或下方展开（顶部部位朝下防出屏）。 */
enum class FanDirection { UP, DOWN }

/**
 * 扇形五态状态机（Issue #534）：Idle 到 Opening 到 Open 到
 * Closing 到 Executing。展开中抬手取消不执行，收回中禁止执行，
 * 执行先清高亮再触发动作，新按压以新 session 覆盖旧动画。
 */
enum class FanPhase { Idle, Opening, Open, Closing, Executing }

/** 窗口求解结果：半径与极轴偏角窗口（弧度，左负右正）。 */
data class FanWindow(
    val radiusPx: Float,
    val sweepStart: Double,
    val sweepEnd: Double,
)

/**
 * 扇形展开状态。anchor 是锚点在页面根坐标系的像素位置（贴卡
 * 上沿或下沿，不挪锚点），pressRect 是当前卡根坐标矩形，
 * window 是防出屏求解结果，highlighted 为当前滑选动作，
 * null 表示手指在死区。sessionId 区分新旧按压，旧收回动画
 * 结束不许清掉新会话。
 */
data class FanMenuState(
    val slot: MatchSlot,
    val anchor: Offset,
    val direction: FanDirection,
    val highlighted: FanAction? = null,
    val phase: FanPhase = FanPhase.Open,
    val window: FanWindow? = null,
    val pressRect: Rect? = null,
    val sessionId: Long = 0L,
)

/**
 * 临界阻尼弹簧：目标变化时保留当前速度直接改向，不过冲。
 * 移植自 fluxdo radial_long_press_menu.dart 的 _CriticalSpring，
 * 积分细分与 settled 判定与原文件逐行一致（用户 2026-12-24
 * 裁决直接移植算法，不用 Compose 自带弹簧近似）。
 */
class CriticalSpring(val responseSec: Double) {
    var value: Double = 0.0
        private set
    var velocity: Double = 0.0
        private set

    fun snapTo(target: Double) {
        value = target
        velocity = 0.0
    }

    /** 松手吸附继承甩动速度（Issue #255 搜索胶囊吸附）。 */
    fun inheritVelocity(newVelocity: Double) {
        velocity = newVelocity
    }

    fun step(target: Double, dtSec: Double) {
        val omega = 2.0 * PI / responseSec
        // 显式积分在大步长下会发散，按 4ms 细分（与原文件一致）。
        val steps = max(1, ceil(dtSec / 0.004).toInt())
        val h = dtSec / steps
        repeat(steps) {
            val accel = -omega * omega * (value - target) - 2.0 * omega * velocity
            velocity += accel * h
            value += velocity * h
        }
    }

    fun settledAt(target: Double): Boolean =
        abs(value - target) < 1e-4 && abs(velocity) < 1e-3
}

/** 角度归一到 (-π, π]，移植自 fluxdo _wrapAngle。 */
fun wrapFanAngle(angle: Double): Double {
    var r = angle % (2.0 * PI)
    if (r > PI) r -= 2.0 * PI
    if (r <= -PI) r += 2.0 * PI
    return r
}

/** 扇形几何纯判定（Issue #534）：偏角、扇区、死区、窗口求解。 */
object FanGeometry {

    /**
     * 第 index 项的极轴偏角 φ：0 指向展开方向正前方，左负右正，
     * 沿窗口均匀分布，默认窗口 [-π/2, π/2] 时端项落在水平线。
     */
    fun itemPhi(
        index: Int,
        count: Int,
        sweepStart: Double = -PI / 3,
        sweepEnd: Double = PI / 3,
    ): Double {
        if (count <= 1) return (sweepStart + sweepEnd) / 2.0
        val step = (sweepEnd - sweepStart) / (count - 1)
        return sweepStart + index * step
    }

    /** 偏角 φ、半径到相对锚点的屏幕偏移（与 sectorIndex 互逆）。 */
    fun arcOffset(phi: Double, radiusPx: Float, direction: FanDirection): Offset {
        val angle = if (direction == FanDirection.UP) phi - PI / 2 else PI / 2 - phi
        return Offset(
            (cos(angle) * radiusPx).toFloat(),
            (sin(angle) * radiusPx).toFloat(),
        )
    }

    /** 动作钮圆心相对锚点的偏移（像素），三扇区中心 150/90/30 度。 */
    fun actionOffset(
        index: Int,
        count: Int,
        direction: FanDirection,
        radiusPx: Float,
        sweepStart: Double = -PI / 3,
        sweepEnd: Double = PI / 3,
    ): Offset = arcOffset(itemPhi(index, count, sweepStart, sweepEnd), radiusPx, direction)

    /**
     * 手指相对锚点的偏移落入哪个扇区。死区三条（与 fluxdo
     * updatePointer 一致）：紧贴圆心（死区半径参数化，默认令牌
     * 18dp）、手指还停在按压卡上、落在窗口背面（偏离窗口中线
     * 超过 π/2 或窗口半宽加余量）；窗口内及边缘附近可命中，
     * 超窗钳制到端项。返回 null 时松手即取消。
     */
    fun sectorIndex(
        offsetX: Float,
        offsetY: Float,
        direction: FanDirection,
        deadZonePx: Float,
        count: Int = FanAction.entries.size,
        sweepStart: Double = -PI / 3,
        sweepEnd: Double = PI / 3,
        onPressArea: Boolean = false,
    ): Int? {
        if (hypot(offsetX, offsetY) < deadZonePx || onPressArea) return null
        val angle = atan2(offsetY.toDouble(), offsetX.toDouble())
        val phi = if (direction == FanDirection.UP) {
            wrapFanAngle(angle + PI / 2)
        } else {
            wrapFanAngle(PI / 2 - angle)
        }
        val mid = (sweepStart + sweepEnd) / 2.0
        val halfSweep = (sweepEnd - sweepStart) / 2.0
        val deadBeyond = max(halfSweep + 0.35, PI / 2)
        if (abs(phi - mid) > deadBeyond) return null
        if (count <= 1) return 0
        val step = (sweepEnd - sweepStart) / (count - 1)
        if (step <= 1e-6) return 0
        val normalized = (phi - sweepStart) / step
        return normalized.roundToInt().coerceIn(0, count - 1)
    }

    /**
     * 锚点上方放不下扇形（半径加动作项半宽越过顶部安全线）
     * 就朝下展开，顶部两带自动翻转，不写死部位。
     */
    fun directionFor(
        anchorY: Float,
        radiusPx: Float,
        buttonHalfPx: Float,
        topSafePx: Float,
        edgeMarginPx: Float = 0f,
    ): FanDirection =
        // 顶部安全线须含窗口求解边距，否则端项中心会越过
        // solveWindow 的安全区下限（终审 P1，anchorY=193 例）。
        if (anchorY - radiusPx - buttonHalfPx < topSafePx + edgeMarginPx) {
            FanDirection.DOWN
        } else {
            FanDirection.UP
        }

    /**
     * 圆心钉在锚点上求扇形窗口，保证所有项完整落在屏幕安全区
     * 内，移植自 fluxdo solveRadialFanWindow：先由左右边界反解
     * φ 允许区间并由背侧边界收紧倾角，优先只用水平线以内，
     * 不够排下时向水平线外旋转加收窄，仍不够才加大半径重算。
     * 锚点不动，防出屏不靠挪锚点。
     */
    fun solveWindow(
        itemCount: Int,
        anchorX: Float,
        anchorY: Float,
        screenWidthPx: Float,
        screenHeightPx: Float,
        direction: FanDirection,
        baseRadiusPx: Float,
        itemHalfPx: Float,
        edgeMarginPx: Float,
        minArcPerItemPx: Float,
        maxRadiusPx: Float,
        maxTilt: Double,
        safeLeftPx: Float = 0f,
        safeTopPx: Float = 0f,
        safeRightPx: Float = 0f,
        safeBottomPx: Float = 0f,
    ): FanWindow {
        val cx = anchorX.toDouble()
        val xMin = safeLeftPx + edgeMarginPx + itemHalfPx
        val xMax = screenWidthPx - safeRightPx - edgeMarginPx - itemHalfPx
        val up = direction == FanDirection.UP
        val yMin = safeTopPx + edgeMarginPx + itemHalfPx
        val yMax = screenHeightPx - safeBottomPx - edgeMarginPx - itemHalfPx
        val frontRoom = if (up) anchorY - yMin else yMax - anchorY
        val backRoom = if (up) yMax - anchorY else anchorY - yMin
        val radiusCap = max(
            baseRadiusPx.toDouble(),
            min(maxRadiusPx.toDouble(), frontRoom.toDouble()),
        )
        var radius = baseRadiusPx.toDouble()
        // 三项偏好窗口正负 60 度，扇区中心 150/90/30 度
        // （Issue #599）；贴边求解可旋转收窄，不再默认半圆。
        val preferredHalfSweep = if (itemCount == 3) PI / 3 else PI / 2
        var sweepStart = -preferredHalfSweep
        var sweepEnd = preferredHalfSweep
        for (i in 0 until 6) {
            val backCos = -backRoom / radius
            // 三项窗口硬钳制正负 90 度内（Issue #599），
            // 贴边只旋转收窄不越水平线扩展。
            val tiltCap = min(maxTilt, PI / 2)
            val tilt = if (backCos <= -1.0) {
                tiltCap
            } else {
                min(tiltCap, acos(backCos.coerceIn(-1.0, 1.0)))
            }
            val sMin = (xMin - cx) / radius
            val sMax = (xMax - cx) / radius
            val lo = max(
                -tilt,
                if (sMin <= -1.0) -tiltCap else asin(sMin.coerceIn(-1.0, 1.0)),
            )
            val hi = min(
                tilt,
                if (sMax >= 1.0) tiltCap else asin(sMax.coerceIn(-1.0, 1.0)),
            )
            val loPref = max(lo, -preferredHalfSweep)
            val hiPref = min(hi, preferredHalfSweep)
            val needed = if (itemCount > 1) {
                minArcPerItemPx * (itemCount - 1) / radius
            } else {
                0.0
            }
            if (hiPref - loPref >= needed) {
                sweepStart = loPref
                sweepEnd = hiPref
                break
            }
            if (hi - lo >= needed) {
                sweepStart = (-needed / 2.0).coerceIn(lo, hi - needed)
                sweepEnd = sweepStart + needed
                break
            }
            sweepStart = lo
            sweepEnd = hi
            if (radius >= radiusCap) break
            radius = min(
                minArcPerItemPx * (itemCount - 1) / max(hi - lo, 0.3),
                radiusCap,
            )
        }
        return FanWindow(radius.toFloat(), sweepStart, sweepEnd)
    }

    /**
     * 标签药丸中心求解（移植 fluxdo _LabelLayoutDelegate 口径）：
     * 朝上沿半径方向贴高亮项外侧并钳制在安全区内，钳制后仍压
     * 着高亮项就继续外推；朝下改放按压卡正上方。纯函数可单测。
     */
    fun labelCenter(
        itemCenter: Offset,
        labelPhi: Double,
        direction: FanDirection,
        clearancePx: Float,
        labelSize: IntSize,
        viewportSize: IntSize,
        pressRect: Rect?,
        marginPx: Float,
        safeTopPx: Float,
        safeBottomPx: Float,
    ): Offset {
        fun clamped(center: Offset): Offset {
            val halfW = labelSize.width / 2f
            val halfH = labelSize.height / 2f
            val x = center.x.coerceIn(
                marginPx + halfW,
                max(marginPx + halfW, viewportSize.width - marginPx - halfW),
            )
            val minY = safeTopPx + marginPx + halfH
            val y = center.y.coerceIn(
                minY,
                max(minY, viewportSize.height - safeBottomPx - marginPx - halfH),
            )
            return Offset(x, y)
        }
        if (direction == FanDirection.DOWN && pressRect != null) {
            return clamped(
                Offset(
                    pressRect.center.x,
                    pressRect.top - marginPx - labelSize.height / 2f,
                ),
            )
        }
        val tilt = labelPhi.coerceIn(
            -WenwenTokens.Match.fanLabelMaxTilt.toDouble(),
            WenwenTokens.Match.fanLabelMaxTilt.toDouble(),
        )
        val dir = Offset(sin(tilt).toFloat(), -cos(tilt).toFloat())
        val extent = labelSize.width / 2f * abs(dir.x) +
            labelSize.height / 2f * abs(dir.y)
        var center = itemCenter
        var push = 0f
        while (push <= 160f) {
            center = clamped(itemCenter + dir * (clearancePx + push + extent))
            val nearest = Offset(
                itemCenter.x.coerceIn(
                    center.x - labelSize.width / 2f,
                    center.x + labelSize.width / 2f,
                ),
                itemCenter.y.coerceIn(
                    center.y - labelSize.height / 2f,
                    center.y + labelSize.height / 2f,
                ),
            )
            if ((nearest - itemCenter).getDistance() >= clearancePx) break
            push += 2f
        }
        return center
    }
}

/**
 * 手势竞态纯判定（Issue #534 终审 P1 补测）：展开中抬手取消、
 * 收回中禁止执行、只有 Open 态有高亮才执行；新按压 session
 * 覆盖旧收回动画，旧 session 迟到更新与清理一律拒绝。
 */
fun fanShouldExecute(phase: FanPhase, highlighted: FanAction?): Boolean =
    phase == FanPhase.Open && highlighted != null

/** 展开进度到阶段：reduce-motion 直切 Open，未满展开时长 Opening。 */
fun fanPhaseAt(elapsedMs: Long, enterMs: Int, reduceMotion: Boolean): FanPhase =
    if (reduceMotion || elapsedMs >= enterMs) FanPhase.Open else FanPhase.Opening

/** session 接受判定：无当前会话或新 session 不旧于当前才接受。 */
fun fanSessionAccepts(currentSessionId: Long?, nextSessionId: Long): Boolean =
    currentSessionId == null || nextSessionId >= currentSessionId

private fun FanAction.iconRes(locked: Boolean): Int = when (this) {
    FanAction.LOCK -> if (locked) R.drawable.ic_lock_open else R.drawable.ic_lock
    FanAction.AROUND -> R.drawable.ic_ai_sparkle
    FanAction.SKIP -> R.drawable.ic_skip
}

/**
 * 长按等待环形进度（Issue #534）：420ms 旁观期在手指处画环，
 * 不显示百分比、不消费手势；超 slop 或抬手由手势层立即撤下。
 */
@Composable
fun FanPressRing(progress: Float, modifier: Modifier = Modifier) {
    val colors = LocalWenwenColors.current
    val strokePx = with(LocalDensity.current) {
        WenwenTokens.Match.fanPressRingStroke.toPx()
    }
    Canvas(modifier = modifier.size(WenwenTokens.Match.fanPressRingSize)) {
        val inset = strokePx / 2f
        drawArc(
            color = colors.iconBackground,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawArc(
            color = colors.accentPink,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

/**
 * 扇形菜单展示层：聚光压暗加弧形底盘加双弹簧高亮胶囊加三
 * 动作图标加外置标签药丸。动画只更新本层 Animatable 与弹簧
 * 状态，Canvas 与 graphicsLayer 隔离重组，不触发搭配页整页
 * 重组。phase 由手势层驱动：Opening 展开、Closing 收回，
 * 静态截图摆 Open 终态。reduce-motion 直切落位。
 */
@Composable
fun FanMenuOverlay(
    state: FanMenuState,
    locked: Boolean,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    onPhaseSettled: (FanPhase) -> Unit = {},
) {
    key(state.sessionId) {
        FanMenuOverlayContent(state, locked, modifier, reduceMotion, onPhaseSettled)
    }
}

@Composable
private fun FanMenuOverlayContent(
    state: FanMenuState,
    locked: Boolean,
    modifier: Modifier,
    reduceMotion: Boolean,
    onPhaseSettled: (FanPhase) -> Unit,
) {
    val colors = LocalWenwenColors.current
    val density = LocalDensity.current
    val window = state.window ?: FanWindow(
        radiusPx = with(density) { WenwenTokens.Match.fanRadius.toPx() },
        // 无窗口求解时默认三扇区 150/90/30 度（Issue #599）。
        sweepStart = -PI / 3,
        sweepEnd = PI / 3,
    )
    val buttonPx = with(density) { WenwenTokens.Match.fanButtonSize.toPx() }
    val indicatorPx = with(density) { WenwenTokens.Match.fanIndicatorSize.toPx() }
    val dialPaddingPx = with(density) { WenwenTokens.Match.fanDialPadding.toPx() }
    val labelGapPx = with(density) { WenwenTokens.Match.fanLabelGap.toPx() }
    val spotlightReachPx = with(density) {
        WenwenTokens.Match.fanSpotlightReach.toPx()
    }
    val darkTheme = LocalWenwenDarkTheme.current

    val progress = remember {
        Animatable(if (state.phase == FanPhase.Opening) 0f else 1f)
    }
    LaunchedEffect(state.phase, reduceMotion) {
        when (state.phase) {
            FanPhase.Opening -> {
                if (reduceMotion) progress.snapTo(1f)
                else progress.animateTo(1f, WenwenMotion.fanEnterSpec(false))
                onPhaseSettled(FanPhase.Open)
            }
            FanPhase.Closing -> {
                if (reduceMotion) progress.snapTo(0f)
                else progress.animateTo(0f, WenwenMotion.fanExitSpec(false))
                onPhaseSettled(FanPhase.Idle)
            }
            FanPhase.Open, FanPhase.Executing -> progress.snapTo(1f)
            FanPhase.Idle -> progress.snapTo(0f)
        }
    }

    // 双弹簧胶囊与标签跟随：领先端快、尾随端慢，换项拉开成
    // 胶囊、到位收拢成圆；从无高亮进入直接出现在目标项上。
    val lead = remember { CriticalSpring(WenwenTokens.Motion.fanLeadResponseSec) }
    val trail = remember { CriticalSpring(WenwenTokens.Motion.fanTrailResponseSec) }
    val labelSpring = remember {
        CriticalSpring(WenwenTokens.Motion.fanLabelResponseSec)
    }
    var leadPhi by remember { mutableFloatStateOf(0f) }
    var trailPhi by remember { mutableFloatStateOf(0f) }
    var labelPhi by remember { mutableFloatStateOf(0f) }
    var indicatorOpacity by remember { mutableFloatStateOf(0f) }
    var labelOpacity by remember { mutableFloatStateOf(0f) }
    var labelIndex by remember { mutableStateOf<Int?>(null) }
    val highlightedIndex = state.highlighted?.ordinal
    val showsHighlight = highlightedIndex != null &&
        state.phase != FanPhase.Closing && state.phase != FanPhase.Executing
    LaunchedEffect(highlightedIndex, state.phase, reduceMotion) {
        if (highlightedIndex != null) {
            val phi = FanGeometry.itemPhi(
                highlightedIndex,
                FanAction.entries.size,
                window.sweepStart,
                window.sweepEnd,
            )
            if (reduceMotion || indicatorOpacity < 0.05f) {
                lead.snapTo(phi); trail.snapTo(phi)
            }
            if (reduceMotion || labelOpacity < 0.05f) labelSpring.snapTo(phi)
            labelIndex = highlightedIndex
            if (reduceMotion) {
                leadPhi = phi.toFloat(); trailPhi = phi.toFloat()
                labelPhi = phi.toFloat()
                indicatorOpacity = if (showsHighlight) 1f else 0f
                labelOpacity = indicatorOpacity
                return@LaunchedEffect
            }
        } else if (reduceMotion) {
            indicatorOpacity = 0f
            labelOpacity = 0f
            return@LaunchedEffect
        }
        var lastNanos: Long? = null
        while (true) {
            val frameNanos = withFrameNanos { it }
            val last = lastNanos
            lastNanos = frameNanos
            val dt = if (last == null) {
                1.0 / 60.0
            } else {
                min(0.05, (frameNanos - last) / 1e9)
            }
            if (dt <= 0.0) continue
            var settled = true
            if (highlightedIndex != null) {
                val target = FanGeometry.itemPhi(
                    highlightedIndex,
                    FanAction.entries.size,
                    window.sweepStart,
                    window.sweepEnd,
                )
                lead.step(target, dt)
                trail.step(target, dt)
                labelSpring.step(target, dt)
                settled = lead.settledAt(target) &&
                    trail.settledAt(target) &&
                    labelSpring.settledAt(target)
            }
            val targetOpacity = if (showsHighlight) 1.0 else 0.0
            indicatorOpacity = approach(
                indicatorOpacity.toDouble(),
                targetOpacity,
                dt / WenwenTokens.Motion.fanIndicatorFadeSec,
            ).toFloat()
            labelOpacity = approach(
                labelOpacity.toDouble(),
                targetOpacity,
                dt / WenwenTokens.Motion.fanLabelFadeSec,
            ).toFloat()
            leadPhi = lead.value.toFloat()
            trailPhi = trail.value.toFloat()
            labelPhi = labelSpring.value.toFloat()
            settled = settled &&
                indicatorOpacity.toDouble() == targetOpacity &&
                labelOpacity.toDouble() == targetOpacity
            if (settled) break
        }
    }

    val p = progress.value
    val revealRadius = window.radiusPx * (
        WenwenTokens.Match.fanCollapsedRadiusFactor +
            (1f - WenwenTokens.Match.fanCollapsedRadiusFactor) * p
        )
    val revealScale = WenwenTokens.Match.fanRevealScaleStart +
        (1f - WenwenTokens.Match.fanRevealScaleStart) * p
    val midPhi = (window.sweepStart + window.sweepEnd) / 2.0
    val up = state.direction == FanDirection.UP

    fun shownPhi(phi: Double): Double = midPhi + (phi - midPhi) * p
    fun coverage(index: Int): Float {
        if (indicatorOpacity <= 0f) return 0f
        val count = FanAction.entries.size
        val step = max((window.sweepEnd - window.sweepStart) / (count - 1), 0.1)
        val phi = FanGeometry.itemPhi(index, count, window.sweepStart, window.sweepEnd)
        val lo = min(leadPhi.toDouble(), trailPhi.toDouble())
        val hi = max(leadPhi.toDouble(), trailPhi.toDouble())
        val distance = when {
            phi < lo -> lo - phi
            phi > hi -> phi - hi
            else -> 0.0
        }
        return ((1.0 - distance / (step * 0.7)).coerceIn(0.0, 1.0) *
            indicatorOpacity).toFloat()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics {
                contentDescription = buildString {
                    append("扇形菜单，滑选动作，松手执行，滑回中心取消")
                    state.highlighted?.let { append("，当前高亮${it.displayLabel(locked)}") }
                }
            },
    ) {
        val viewportPx = IntSize(
            with(density) { maxWidth.toPx() }.roundToInt(),
            with(density) { maxHeight.toPx() }.roundToInt(),
        )
        // 聚光压暗加弧形底盘加高亮胶囊：Canvas 一层画完，
        // 每帧只重绘本层，不重测布局。
        Canvas(Modifier.fillMaxSize()) {
            if (p > 0f) {
                val strength = p * if (darkTheme) {
                    WenwenTokens.Match.fanDarkScrimBoost
                } else {
                    1f
                }
                val spotCenter = state.anchor + FanGeometry.arcOffset(
                    midPhi,
                    window.radiusPx * 0.45f,
                    state.direction,
                )
                fun tone(alpha: Float): Color = colors.overlayBase.copy(
                    alpha = (alpha * strength).coerceIn(0f, 1f),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tone(WenwenTokens.Alpha.fanSpotlightInner),
                            tone(WenwenTokens.Alpha.fanSpotlightMid),
                            tone(WenwenTokens.Alpha.fanSpotlightOuter),
                        ),
                        center = spotCenter,
                        radius = window.radiusPx + spotlightReachPx,
                    ),
                )
                // 弧形底盘：圆头宽带随进度从角中线向两侧展开。
                val half = (window.sweepEnd - window.sweepStart) / 2.0 * p
                val dialStart = if (up) {
                    midPhi - half - PI / 2
                } else {
                    PI / 2 - midPhi - half
                }
                val bandWidth = (buttonPx + dialPaddingPx * 2f) * revealScale
                val arcRect = Rect(
                    state.anchor - Offset(revealRadius, revealRadius),
                    Size(revealRadius * 2f, revealRadius * 2f),
                )
                drawArc(
                    color = colors.overlayBase.copy(
                        alpha = WenwenTokens.Alpha.fanDialShadow * p,
                    ),
                    startAngle = Math.toDegrees(dialStart).toFloat(),
                    sweepAngle = Math.toDegrees(half * 2.0).toFloat(),
                    useCenter = false,
                    topLeft = arcRect.topLeft + Offset(0f, 2f),
                    size = arcRect.size,
                    style = Stroke(width = bandWidth, cap = StrokeCap.Round),
                )
                drawArc(
                    color = colors.surface.copy(alpha = p),
                    startAngle = Math.toDegrees(dialStart).toFloat(),
                    sweepAngle = Math.toDegrees(half * 2.0).toFloat(),
                    useCenter = false,
                    topLeft = arcRect.topLeft,
                    size = arcRect.size,
                    style = Stroke(width = bandWidth, cap = StrokeCap.Round),
                )
                // 高亮胶囊：连接领先端与尾随端，两端重合时为圆。
                val capsuleOpacity = indicatorOpacity * p
                if (capsuleOpacity > 0f) {
                    fun toAngle(phi: Double): Double {
                        val shown = shownPhi(phi)
                        return if (up) shown - PI / 2 else PI / 2 - shown
                    }
                    val a = toAngle(leadPhi.toDouble())
                    val b = toAngle(trailPhi.toDouble())
                    val start = min(a, b)
                    val sweep = abs(a - b)
                    val width = indicatorPx * revealScale
                    if (sweep < 1e-3) {
                        val point = state.anchor + Offset(
                            (cos(start) * revealRadius).toFloat(),
                            (sin(start) * revealRadius).toFloat(),
                        )
                        drawCircle(
                            color = colors.accentPink.copy(
                                alpha = WenwenTokens.Alpha.fanIndicatorShadow *
                                    capsuleOpacity,
                            ),
                            radius = width / 2f,
                            center = point + Offset(0f, 2f),
                        )
                        drawCircle(
                            color = colors.accentPink.copy(alpha = capsuleOpacity),
                            radius = width / 2f,
                            center = point,
                        )
                    } else {
                        drawArc(
                            color = colors.accentPink.copy(
                                alpha = WenwenTokens.Alpha.fanIndicatorShadow *
                                    capsuleOpacity,
                            ),
                            startAngle = Math.toDegrees(start).toFloat(),
                            sweepAngle = Math.toDegrees(sweep).toFloat(),
                            useCenter = false,
                            topLeft = arcRect.topLeft + Offset(0f, 2f),
                            size = arcRect.size,
                            style = Stroke(width = width, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = colors.accentPink.copy(alpha = capsuleOpacity),
                            startAngle = Math.toDegrees(start).toFloat(),
                            sweepAngle = Math.toDegrees(sweep).toFloat(),
                            useCenter = false,
                            topLeft = arcRect.topLeft,
                            size = arcRect.size,
                            style = Stroke(width = width, cap = StrokeCap.Round),
                        )
                    }
                }
            }
        }
        // 三动作图标：固定尺寸盒加 graphicsLayer 位移缩放，
        // 高亮覆盖程度驱动图标放大 6% 与颜色过渡。
        FanAction.entries.forEachIndexed { index, action ->
            val phi = shownPhi(
                FanGeometry.itemPhi(
                    index,
                    FanAction.entries.size,
                    window.sweepStart,
                    window.sweepEnd,
                ),
            )
            val center = state.anchor +
                FanGeometry.arcOffset(phi, revealRadius, state.direction)
            val cover = coverage(index)
            val isLockedAction = action == FanAction.LOCK && locked
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (state.anchor.x - buttonPx / 2f).roundToInt(),
                            (state.anchor.y - buttonPx / 2f).roundToInt(),
                        )
                    }
                    .size(WenwenTokens.Match.fanButtonSize)
                    .graphicsLayer {
                        translationX = center.x - state.anchor.x
                        translationY = center.y - state.anchor.y
                        scaleX = revealScale
                        scaleY = revealScale
                        alpha = p.coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(action.iconRes(locked)),
                    contentDescription = null,
                    tint = lerp(
                        if (isLockedAction) colors.accentPink else colors.textPrimary,
                        WenwenTokens.IllustrationColors.ink,
                        cover,
                    ),
                    modifier = Modifier
                        .size(WenwenTokens.Match.fanIconSize)
                        .graphicsLayer {
                            val iconScale = 1f +
                                (WenwenTokens.Match.fanIconHighlightScale - 1f) *
                                cover
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        }
        // 外置标签药丸：弹簧跟随高亮项，钳制在屏内不挡手指。
        val currentLabel = labelIndex
        if (currentLabel != null && labelOpacity * p > 0f) {
            val action = FanAction.entries[currentLabel]
            var labelSize by remember { mutableStateOf(IntSize.Zero) }
            val itemCenter = state.anchor + FanGeometry.arcOffset(
                shownPhi(labelPhi.toDouble()),
                revealRadius,
                state.direction,
            )
            val center = if (labelSize == IntSize.Zero) {
                itemCenter
            } else {
                FanGeometry.labelCenter(
                    itemCenter = itemCenter,
                    labelPhi = labelPhi.toDouble(),
                    direction = state.direction,
                    clearancePx = indicatorPx / 2f + labelGapPx,
                    labelSize = labelSize,
                    viewportSize = viewportPx,
                    pressRect = state.pressRect,
                    marginPx = with(density) {
                        WenwenTokens.Spacing.compactGap.toPx()
                    } + labelGapPx / 2f,
                    safeTopPx = 0f,
                    safeBottomPx = 0f,
                )
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (center.x - labelSize.width / 2f).roundToInt(),
                            (center.y - labelSize.height / 2f).roundToInt(),
                        )
                    }
                    .onSizeChanged { labelSize = it }
                    .graphicsLayer { alpha = (labelOpacity * p).coerceIn(0f, 1f) }
                    .shadow(
                        WenwenTokens.Match.fanLabelGap / 2,
                        RoundedCornerShape(50),
                    )
                    .clip(RoundedCornerShape(50))
                    .background(colors.textPrimary)
                    .padding(
                        horizontal = WenwenTokens.Match.fanLabelPaddingH,
                        vertical = WenwenTokens.Match.fanLabelPaddingV,
                    ),
            ) {
                Text(
                    action.displayLabel(locked),
                    style = WenwenTokens.Typography.captionStrong,
                    color = colors.pageBackground,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun approach(value: Double, target: Double, delta: Double): Double =
    if (value < target) min(target, value + delta) else max(target, value - delta)
