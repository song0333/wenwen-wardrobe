package com.wenwen.wardrobe.ui.today

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/** 图示配色只引用令牌。照片区不随暗色变暗，亮暗共用同一套衣服颜色。 */
internal fun garmentColor(tier: Int): Color {
    val photo = WenwenTokens.lightColors
    return when (tier) {
        1 -> photo.onPrimaryButton
        2 -> photo.textSecondary
        3 -> photo.textPrimary
        4 -> photo.accentPink
        else -> photo.accentCamel
    }
}

/**
 * 演示试穿图示。真人试穿图接线前用扁平图示占位，比例和角标按基准图，
 * 衣服颜色随当前套变化，换一套时大图和单品横条一起换。
 */
internal fun DrawScope.drawTryOnFigure(outfit: TodayOutfit) {
    val photo = WenwenTokens.lightColors
    val w = size.width
    val h = size.height
    drawRect(photo.iconBackground, topLeft = Offset(0f, h * 0.84f), size = Size(w, h * 0.16f))
    val coat = garmentColor(outfit.items[0].colorTier)
    val top = garmentColor(outfit.items[1].colorTier)
    val bottom = garmentColor(outfit.items[2].colorTier)
    val shoes = garmentColor(outfit.items[3].colorTier)
    val bag = garmentColor(outfit.items[4].colorTier)
    val cx = w * 0.5f
    // 长发：两侧垂到肩下，中间留出脸
    drawRoundRect(
        photo.textPrimary,
        topLeft = Offset(cx - w * 0.105f, h * 0.06f),
        size = Size(w * 0.21f, h * 0.30f),
        cornerRadius = CornerRadius(w * 0.105f, w * 0.105f),
    )
    // 脸和脖子
    drawCircle(photo.onPrimaryButton, radius = w * 0.062f, center = Offset(cx, h * 0.145f))
    drawCircle(
        photo.accentPink.copy(alpha = 0.38f),
        radius = w * 0.062f,
        center = Offset(cx, h * 0.145f),
    )
    drawRect(
        photo.accentPink.copy(alpha = 0.38f),
        topLeft = Offset(cx - w * 0.022f, h * 0.19f),
        size = Size(w * 0.044f, h * 0.05f),
    )
    // 内搭
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.085f, h * 0.235f)
            lineTo(cx + w * 0.085f, h * 0.235f)
            lineTo(cx + w * 0.075f, h * 0.46f)
            lineTo(cx - w * 0.075f, h * 0.46f)
            close()
        },
        top,
    )
    // 裤装两腿，裤脚略收
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.095f, h * 0.45f)
            lineTo(cx - w * 0.008f, h * 0.45f)
            lineTo(cx - w * 0.018f, h * 0.895f)
            lineTo(cx - w * 0.10f, h * 0.895f)
            close()
        },
        bottom,
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.008f, h * 0.45f)
            lineTo(cx + w * 0.095f, h * 0.45f)
            lineTo(cx + w * 0.11f, h * 0.895f)
            lineTo(cx + w * 0.028f, h * 0.895f)
            close()
        },
        bottom.copy(alpha = 0.88f),
    )
    // 大衣左右两片，衣摆到小腿
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.075f, h * 0.23f)
            lineTo(cx - w * 0.17f, h * 0.27f)
            lineTo(cx - w * 0.155f, h * 0.73f)
            lineTo(cx - w * 0.055f, h * 0.73f)
            lineTo(cx - w * 0.06f, h * 0.38f)
            close()
        },
        coat,
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.075f, h * 0.23f)
            lineTo(cx + w * 0.17f, h * 0.27f)
            lineTo(cx + w * 0.155f, h * 0.73f)
            lineTo(cx + w * 0.055f, h * 0.73f)
            lineTo(cx + w * 0.06f, h * 0.38f)
            close()
        },
        coat.copy(alpha = 0.92f),
    )
    // 翻领
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.075f, h * 0.23f)
            lineTo(cx - w * 0.02f, h * 0.30f)
            lineTo(cx - w * 0.065f, h * 0.38f)
            close()
        },
        coat.copy(alpha = 0.78f),
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.075f, h * 0.23f)
            lineTo(cx + w * 0.02f, h * 0.30f)
            lineTo(cx + w * 0.065f, h * 0.38f)
            close()
        },
        coat.copy(alpha = 0.7f),
    )
    // 袖子，略向内收
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.17f, h * 0.27f)
            lineTo(cx - w * 0.115f, h * 0.27f)
            lineTo(cx - w * 0.13f, h * 0.58f)
            lineTo(cx - w * 0.185f, h * 0.58f)
            close()
        },
        coat,
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.115f, h * 0.27f)
            lineTo(cx + w * 0.17f, h * 0.27f)
            lineTo(cx + w * 0.185f, h * 0.58f)
            lineTo(cx + w * 0.13f, h * 0.58f)
            close()
        },
        coat.copy(alpha = 0.92f),
    )
    // 手提包
    drawLine(
        bag,
        Offset(cx - w * 0.17f, h * 0.57f),
        Offset(cx - w * 0.17f, h * 0.65f),
        strokeWidth = w * 0.01f,
    )
    drawRoundRect(
        bag,
        topLeft = Offset(cx - w * 0.225f, h * 0.64f),
        size = Size(w * 0.11f, h * 0.10f),
        cornerRadius = CornerRadius(w * 0.018f, w * 0.018f),
    )
    // 鞋
    drawOval(
        shoes,
        topLeft = Offset(cx - w * 0.125f, h * 0.895f),
        size = Size(w * 0.115f, h * 0.03f),
    )
    drawOval(
        shoes,
        topLeft = Offset(cx + w * 0.015f, h * 0.895f),
        size = Size(w * 0.115f, h * 0.03f),
    )
}

/** 单品小图示。浅色衣服加描边，在浅底图卡上不消失。 */
internal fun DrawScope.drawGarment(kind: GarmentKind, color: Color) {
    val photo = WenwenTokens.lightColors
    val w = size.width
    val h = size.height
    val outline = photo.textSecondary.copy(alpha = 0.45f)
    fun fill(path: Path) {
        drawPath(path, color)
        drawPath(path, outline, style = Stroke(width = 1.5f))
    }
    when (kind) {
        GarmentKind.COAT, GarmentKind.TOP -> {
            fill(
                Path().apply {
                    moveTo(w * 0.40f, h * 0.12f)
                    lineTo(w * 0.60f, h * 0.12f)
                    lineTo(w * 0.78f, h * 0.24f)
                    lineTo(w * 0.70f, h * 0.52f)
                    lineTo(w * 0.68f, h * 0.90f)
                    lineTo(w * 0.32f, h * 0.90f)
                    lineTo(w * 0.30f, h * 0.52f)
                    lineTo(w * 0.22f, h * 0.24f)
                    close()
                },
            )
            // 领口和门襟线
            drawLine(
                outline,
                Offset(w * 0.50f, h * 0.20f),
                Offset(w * 0.50f, h * 0.88f),
                strokeWidth = 1.5f,
            )
            drawLine(
                outline,
                Offset(w * 0.42f, h * 0.13f),
                Offset(w * 0.50f, h * 0.22f),
                strokeWidth = 1.5f,
            )
            drawLine(
                outline,
                Offset(w * 0.58f, h * 0.13f),
                Offset(w * 0.50f, h * 0.22f),
                strokeWidth = 1.5f,
            )
        }
        GarmentKind.BOTTOM -> fill(
            Path().apply {
                moveTo(w * 0.30f, h * 0.12f)
                lineTo(w * 0.70f, h * 0.12f)
                lineTo(w * 0.74f, h * 0.90f)
                lineTo(w * 0.54f, h * 0.90f)
                lineTo(w * 0.50f, h * 0.42f)
                lineTo(w * 0.46f, h * 0.90f)
                lineTo(w * 0.26f, h * 0.90f)
                close()
            },
        )
        GarmentKind.DRESS -> fill(
            Path().apply {
                moveTo(w * 0.38f, h * 0.14f)
                lineTo(w * 0.62f, h * 0.14f)
                lineTo(w * 0.58f, h * 0.42f)
                lineTo(w * 0.78f, h * 0.88f)
                lineTo(w * 0.22f, h * 0.88f)
                lineTo(w * 0.42f, h * 0.42f)
                close()
            },
        )
        GarmentKind.SHOES -> {
            // 两只鞋的侧面轮廓，鞋头朝右
            listOf(0.30f to 0.85f, 0.52f to 1f).forEach { (topY, alpha) ->
                fill(
                    Path().apply {
                        moveTo(w * 0.18f, h * topY)
                        lineTo(w * 0.38f, h * topY)
                        quadraticBezierTo(w * 0.62f, h * (topY + 0.10f), w * 0.84f, h * (topY + 0.16f))
                        lineTo(w * 0.84f, h * (topY + 0.24f))
                        lineTo(w * 0.18f, h * (topY + 0.24f))
                        close()
                    },
                )
                drawRect(
                    color.copy(alpha = alpha),
                    topLeft = Offset(w * 0.18f, h * (topY + 0.24f)),
                    size = Size(w * 0.66f, h * 0.035f),
                )
            }
        }
        GarmentKind.BAG -> {
            drawArc(
                color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.32f, h * 0.12f),
                size = Size(w * 0.36f, h * 0.44f),
                style = Stroke(width = w * 0.05f),
            )
            fill(
                Path().apply {
                    moveTo(w * 0.24f, h * 0.42f)
                    lineTo(w * 0.76f, h * 0.42f)
                    lineTo(w * 0.70f, h * 0.88f)
                    lineTo(w * 0.30f, h * 0.88f)
                    close()
                },
            )
        }
    }
}

