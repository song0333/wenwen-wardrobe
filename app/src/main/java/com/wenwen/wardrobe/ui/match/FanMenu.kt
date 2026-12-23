package com.wenwen.wardrobe.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 长按半圆扇形菜单（Issue #520）。只学 fluxdo 的扇形机制，
 * 不搬其 GPL 代码：长按单品弹出四动作，滑选高亮，松手执行，
 * 滑回中心死区松手取消。几何判定是纯函数可单测，展示层
 * [FanMenuOverlay] 是纯展示组件，截图可直接摆展开态录制，
 * 手势跟踪在 MatchScreen 的部位带里。
 */

/** 扇形四动作，顺序即弧上从左到右的排布。 */
enum class FanAction(val label: String) {
    REPLACE("换一件"),
    LOCK("锁定"),
    AROUND("围绕它"),
    SKIP("不穿"),
}

/** 扇形朝向：锚点上方展开或下方展开（顶部部位朝下防出屏）。 */
enum class FanDirection { UP, DOWN }

/**
 * 扇形展开状态。anchor 是锚点在页面根坐标系的像素位置，
 * highlighted 是当前滑选高亮的动作，null 表示手指在死区。
 */
data class FanMenuState(
    val slot: MatchSlot,
    val anchor: Offset,
    val direction: FanDirection,
    val highlighted: FanAction? = null,
)

/** 扇形几何纯判定（Issue #520）：扇区、死区、翻转、边缘钳制。 */
object FanGeometry {

    /**
     * 第 index 个动作在弧上的角度（弧度，屏幕坐标系 x 右 y 下）。
     * 朝上半圆从左（180°）扫到右（0°）经正上（-90°）；
     * 朝下半圆从左（180°）扫到右（360°）经正下（90°）。
     * 四动作均分半圆，扇区中心落在 157.5/112.5/67.5/22.5 度位。
     */
    fun actionAngleRadians(index: Int, count: Int, direction: FanDirection): Double {
        val sector = Math.PI / count
        val fromLeft = sector * (index + 0.5)
        return when (direction) {
            FanDirection.UP -> Math.PI - fromLeft
            FanDirection.DOWN -> Math.PI + fromLeft
        }
    }

    /** 动作钮圆心相对锚点的偏移（像素）。 */
    fun actionOffset(
        index: Int,
        count: Int,
        direction: FanDirection,
        radiusPx: Float,
    ): Offset {
        val angle = actionAngleRadians(index, count, direction)
        return Offset(
            (cos(angle) * radiusPx).toFloat(),
            // 屏幕 y 向下：朝上半圆角度的正弦取负才是向上。
            (-sin(angle) * radiusPx).toFloat(),
        )
    }

    /**
     * 手指相对锚点的偏移落入哪个扇区。死区内、或滑到半圆
     * 背面（朝上扇形滑到锚点下方）返回 null，松手即取消。
     */
    fun sectorIndex(
        offsetX: Float,
        offsetY: Float,
        direction: FanDirection,
        deadZonePx: Float,
        count: Int = FanAction.entries.size,
    ): Int? {
        if (hypot(offsetX, offsetY) < deadZonePx) return null
        // 归一到朝上半圆坐标：朝下时上下翻转后同一套判定。
        val y = if (direction == FanDirection.UP) offsetY else -offsetY
        if (y > 0f) return null
        // atan2(-y, x) 给出从正右逆时针的角度，左端为 PI。
        val angle = atan2(-y.toDouble(), offsetX.toDouble())
        val fromLeft = Math.PI - angle
        val index = (fromLeft / (Math.PI / count)).toInt()
        return index.coerceIn(0, count - 1)
    }

    /**
     * 锚点上方放不下扇形（半径加动作钮半宽越过顶部安全线）
     * 就朝下展开，顶部两带自动翻转，不写死部位。
     */
    fun directionFor(
        anchorY: Float,
        radiusPx: Float,
        buttonHalfPx: Float,
        topSafePx: Float,
    ): FanDirection =
        if (anchorY - radiusPx - buttonHalfPx < topSafePx) {
            FanDirection.DOWN
        } else {
            FanDirection.UP
        }

    /** 锚点横坐标钳制：扇形左右两端动作钮不出屏。 */
    fun clampAnchorX(
        anchorX: Float,
        radiusPx: Float,
        buttonHalfPx: Float,
        viewportWidthPx: Float,
        edgeMarginPx: Float,
    ): Float {
        val reach = radiusPx + buttonHalfPx + edgeMarginPx
        val low = reach
        val high = viewportWidthPx - reach
        // 视口比扇形还窄时居中，不产生反转区间。
        return if (high < low) viewportWidthPx / 2f
        else anchorX.coerceIn(low, high)
    }
}

private fun FanAction.iconRes(locked: Boolean): Int = when (this) {
    FanAction.REPLACE -> R.drawable.ic_replace
    FanAction.LOCK -> if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open
    FanAction.AROUND -> R.drawable.ic_ai_sparkle
    FanAction.SKIP -> R.drawable.ic_skip
}

/**
 * 扇形菜单展示层：全屏遮罩加弧上四动作钮加锚点中心点。
 * 纯展示不接手势，滑选判定由调用方跟踪手指后回填
 * [FanMenuState.highlighted]。locked 时「锁定」钮显示已锁定态。
 */
@Composable
fun FanMenuOverlay(
    state: FanMenuState,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val density = LocalDensity.current
    val radiusPx = with(density) { WenwenTokens.Match.fanRadius.toPx() }
    val buttonPx = with(density) { WenwenTokens.Match.fanButtonSize.toPx() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.drawerScrim)
            .clearAndSetSemantics {
                contentDescription = "扇形菜单，滑选动作，松手执行，滑回中心取消"
            },
    ) {
        // 锚点中心点：死区可视化，手指滑回这里松手取消。
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (state.anchor.x - buttonPx / 4f).roundToInt(),
                        (state.anchor.y - buttonPx / 4f).roundToInt(),
                    )
                }
                .size(WenwenTokens.Match.fanButtonSize / 2)
                .clip(CircleShape)
                .background(colors.surface)
                .border(
                    WenwenTokens.Match.lockBorderWidth,
                    colors.accentPink,
                    CircleShape,
                ),
        )
        FanAction.entries.forEachIndexed { index, action ->
            val center = state.anchor + FanGeometry.actionOffset(
                index = index,
                count = FanAction.entries.size,
                direction = state.direction,
                radiusPx = radiusPx,
            )
            val highlighted = state.highlighted == action
            val isLockedAction = action == FanAction.LOCK && locked
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (center.x - buttonPx / 2f).roundToInt(),
                            (center.y - buttonPx / 2f).roundToInt(),
                        )
                    }
                    .size(WenwenTokens.Match.fanButtonSize)
                    .clip(CircleShape)
                    .background(
                        if (highlighted) colors.accentPink else colors.surface,
                    )
                    .border(
                        WenwenTokens.Match.lockBorderWidth,
                        if (highlighted || isLockedAction) {
                            colors.accentPink
                        } else {
                            colors.iconBackground
                        },
                        CircleShape,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painterResource(action.iconRes(locked)),
                            contentDescription = null,
                            tint = if (highlighted) {
                                WenwenTokens.lightColors.textPrimary
                            } else {
                                colors.textPrimary
                            },
                            modifier = Modifier.size(WenwenTokens.Match.fanIconSize),
                        )
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.size(WenwenTokens.Match.fanLabelGap),
                        )
                        Text(
                            if (isLockedAction) "已锁定" else action.label,
                            style = WenwenTokens.Typography.caption.copy(
                                fontWeight = if (highlighted) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            ),
                            color = if (highlighted) {
                                WenwenTokens.lightColors.textPrimary
                            } else {
                                colors.textPrimary
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
