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
    // 影棚地面
    drawRect(photo.iconBackground, topLeft = Offset(0f, h * 0.84f), size = Size(w, h * 0.16f))
    val coat = garmentColor(outfit.items[0].colorTier)
    val top = garmentColor(outfit.items[1].colorTier)
    val bottom = garmentColor(outfit.items[2].colorTier)
    val shoes = garmentColor(outfit.items[3].colorTier)
    val bag = garmentColor(outfit.items[4].colorTier)
    val cx = w * 0.5f
    // 长发
    drawRoundRect(
        photo.textPrimary,
        topLeft = Offset(cx - w * 0.13f, h * 0.07f),
        size = Size(w * 0.26f, h * 0.34f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
    )
    // 脸
    drawCircle(photo.accentPink.copy(alpha = 0.55f), radius = w * 0.075f, center = Offset(cx, h * 0.16f))
    // 内搭
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.10f, h * 0.26f)
            lineTo(cx + w * 0.10f, h * 0.26f)
            lineTo(cx + w * 0.09f, h * 0.47f)
            lineTo(cx - w * 0.09f, h * 0.47f)
            close()
        },
        top,
    )
    // 裤装两腿
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.11f, h * 0.46f)
            lineTo(cx - w * 0.01f, h * 0.46f)
            lineTo(cx - w * 0.02f, h * 0.90f)
            lineTo(cx - w * 0.12f, h * 0.90f)
            close()
        },
        bottom,
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.01f, h * 0.46f)
            lineTo(cx + w * 0.11f, h * 0.46f)
            lineTo(cx + w * 0.13f, h * 0.90f)
            lineTo(cx + w * 0.03f, h * 0.90f)
            close()
        },
        bottom.copy(alpha = 0.88f),
    )
    // 大衣左右两片和袖子
    drawPath(
        Path().apply {
            moveTo(cx - w * 0.09f, h * 0.25f)
            lineTo(cx - w * 0.20f, h * 0.30f)
            lineTo(cx - w * 0.17f, h * 0.74f)
            lineTo(cx - w * 0.06f, h * 0.74f)
            lineTo(cx - w * 0.07f, h * 0.40f)
            close()
        },
        coat,
    )
    drawPath(
        Path().apply {
            moveTo(cx + w * 0.09f, h * 0.25f)
            lineTo(cx + w * 0.20f, h * 0.30f)
            lineTo(cx + w * 0.17f, h * 0.74f)
            lineTo(cx + w * 0.06f, h * 0.74f)
            lineTo(cx + w * 0.07f, h * 0.40f)
            close()
        },
        coat.copy(alpha = 0.92f),
    )
    drawRoundRect(
        coat,
        topLeft = Offset(cx - w * 0.24f, h * 0.30f),
        size = Size(w * 0.07f, h * 0.30f),
        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
    )
    drawRoundRect(
        coat.copy(alpha = 0.92f),
        topLeft = Offset(cx + w * 0.17f, h * 0.30f),
        size = Size(w * 0.07f, h * 0.30f),
        cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
    )
    // 手提包
    drawLine(
        bag,
        Offset(cx - w * 0.205f, h * 0.58f),
        Offset(cx - w * 0.205f, h * 0.66f),
        strokeWidth = w * 0.012f,
    )
    drawRoundRect(
        bag,
        topLeft = Offset(cx - w * 0.27f, h * 0.65f),
        size = Size(w * 0.13f, h * 0.11f),
        cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
    )
    // 鞋
    drawOval(
        shoes,
        topLeft = Offset(cx - w * 0.14f, h * 0.90f),
        size = Size(w * 0.13f, h * 0.035f),
    )
    drawOval(
        shoes,
        topLeft = Offset(cx + w * 0.02f, h * 0.90f),
        size = Size(w * 0.13f, h * 0.035f),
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
        GarmentKind.COAT, GarmentKind.TOP -> fill(
            Path().apply {
                moveTo(w * 0.38f, h * 0.14f)
                lineTo(w * 0.62f, h * 0.14f)
                lineTo(w * 0.82f, h * 0.30f)
                lineTo(w * 0.72f, h * 0.42f)
                lineTo(w * 0.70f, h * 0.88f)
                lineTo(w * 0.30f, h * 0.88f)
                lineTo(w * 0.28f, h * 0.42f)
                lineTo(w * 0.18f, h * 0.30f)
                close()
            },
        )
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
            drawOval(color, topLeft = Offset(w * 0.14f, h * 0.52f), size = Size(w * 0.42f, h * 0.24f))
            drawOval(
                color.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.44f, h * 0.38f),
                size = Size(w * 0.42f, h * 0.24f),
            )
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

