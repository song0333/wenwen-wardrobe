package com.wenwen.wardrobe.ui.flowimport

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.data.photo.PhotoEditSpec
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import kotlin.math.roundToInt

/**
 * 照片裁剪旋转编辑器（Issue #338）。只在待确认草稿上用：确认后宿主
 * 生成新照片更新草稿，入库仍走待确认确认；取消不改任何字段；处理
 * 失败留在编辑器里明示原因，保留当前旋转缩放选择可重试或取消，
 * 原图和表单已填选择不动。抠图延后（#471），这里不放抠图入口。
 *
 * 预览与导出共用 [PhotoEditSpec] 一套坐标约定：元素按原图宽高比
 * 摆放、graphicsLayer 顺时针旋转，中心偏移即 pan，cover 缩放乘 zoom。
 */
@Composable
fun PhotoCropRotateDialog(
    itemName: String,
    editorKey: String,
    bitmap: ImageBitmap?,
    processing: Boolean,
    errorText: String?,
    onCancel: () -> Unit,
    onConfirm: (PhotoEditSpec) -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!processing) onCancel() },
        properties = DialogProperties(
            dismissOnBackPress = !processing,
            dismissOnClickOutside = !processing,
        ),
    ) {
        PhotoCropRotateContent(
            itemName = itemName,
            editorKey = editorKey,
            bitmap = bitmap,
            processing = processing,
            errorText = errorText,
            onCancel = onCancel,
            onConfirm = onConfirm,
        )
    }
}

/** 编辑器内容，独立渲染供截图基线与单测使用，真实入口走 Dialog 包裹。 */
@Composable
fun PhotoCropRotateContent(
    itemName: String,
    editorKey: String,
    bitmap: ImageBitmap?,
    processing: Boolean,
    errorText: String?,
    onCancel: () -> Unit,
    onConfirm: (PhotoEditSpec) -> Unit,
) {
    val colors = LocalWenwenColors.current
    var spec by remember(editorKey) { mutableStateOf(PhotoEditSpec()) }
    var frameSize by remember { mutableStateOf(IntSize.Zero) }
    // 手势处理器不随 processing 重建，读最新状态防处理中还能拖动预览。
    val processingState = rememberUpdatedState(processing)
    val srcWidth = bitmap?.width ?: 0
    val srcHeight = bitmap?.height ?: 0
    val density = LocalDensity.current

    Column(
        Modifier
            .fillMaxWidth()
            .clip(WenwenTokens.Radius.cardMedium)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.cardMedium)
            .padding(WenwenTokens.Spacing.contentGap),
    ) {
        Text(
            "裁剪旋转",
            style = WenwenTokens.Typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
        Text(
            "拖动移动位置，双指缩放，框里看到的就是保存的样子",
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(spec.frameAspect)
                .clip(WenwenTokens.Radius.smallSurface)
                .background(colors.productCardBackground)
                .onSizeChanged { frameSize = it }
                .pointerInput(editorKey, srcWidth, srcHeight) {
                    if (srcWidth <= 0 || srcHeight <= 0) return@pointerInput
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        if (processingState.value || frameSize.width <= 0) {
                            return@detectTransformGestures
                        }
                        spec = spec.copy(
                            zoom = spec.zoom * zoomChange,
                            panX = spec.panX + pan.x / frameSize.width,
                            panY = spec.panY + pan.y / frameSize.height,
                        ).clamped(srcWidth, srcHeight)
                    }
                }
                .semantics {
                    contentDescription =
                        "${itemName}的照片裁剪取景框，拖动移动，双指缩放"
                },
            // 图片靠 offset 定位，Box 不能再居中对齐叠加偏移。
            contentAlignment = Alignment.TopStart,
        ) {
            if (bitmap != null && frameSize.width > 0) {
                val clamped = spec.clamped(srcWidth, srcHeight)
                val scalePx = clamped.coverScale(srcWidth, srcHeight) *
                    clamped.zoom * frameSize.width
                val elementWidthPx = srcWidth * scalePx
                val elementHeightPx = srcHeight * scalePx
                val centerXPx = frameSize.width / 2f + clamped.panX * frameSize.width
                val centerYPx = frameSize.height / 2f + clamped.panY * frameSize.height
                // 自定义 Layout 直接放置：cover 时图片比框大，
                // Box 对齐和 offset 约束钳制都会叠加偏移，
                // 预览就和导出区域对不上。靠框的 clip 裁溢出。
                Layout(
                    content = {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredSize(
                                    with(density) { elementWidthPx.toDp() },
                                    with(density) { elementHeightPx.toDp() },
                                )
                                .graphicsLayer {
                                    rotationZ = clamped.rotationQuarterTurns * 90f
                                },
                        )
                    },
                ) { measurables, constraints ->
                    val placeable = measurables.first()
                        .measure(androidx.compose.ui.unit.Constraints())
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(
                            (centerXPx - elementWidthPx / 2f).roundToInt(),
                            (centerYPx - elementHeightPx / 2f).roundToInt(),
                        )
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_dress),
                        contentDescription = null,
                        tint = colors.accentCamel,
                        modifier = Modifier.size(WenwenTokens.Capture.photoCropRotateContentSize),
                    )
                    Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                    Text(
                        "照片还在读取",
                        style = WenwenTokens.Typography.caption,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Row(
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.compactGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(3 to 4, 1 to 1, 4 to 3).forEach { (w, h) ->
                FlowChip(
                    label = "$w:$h",
                    selected = spec.aspectWidth == w && spec.aspectHeight == h,
                    onClick = {
                        if (!processing && srcWidth > 0) {
                            spec = spec.copy(aspectWidth = w, aspectHeight = h)
                                .clamped(srcWidth, srcHeight)
                        }
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            FlowChip(
                label = "旋转90°",
                selected = false,
                onClick = {
                    if (!processing && srcWidth > 0) {
                        spec = spec.copy(
                            rotationQuarterTurns =
                                (spec.rotationQuarterTurns + 1) % 4,
                        ).clamped(srcWidth, srcHeight)
                    }
                },
            )
        }
        if (errorText != null) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            Text(
                errorText,
                style = WenwenTokens.Typography.caption,
                color = colors.accentCamel,
                modifier = Modifier.semantics {
                    contentDescription = errorText
                },
            )
        }
        if (processing) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            Text(
                "正在处理照片…",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowSecondaryButton(
                text = "取消",
                onClick = { if (!processing) onCancel() },
                modifier = Modifier.weight(1f),
            )
            FlowPrimaryButton(
                text = if (errorText != null) "再试一次" else "用这张",
                onClick = {
                    if (!processing && srcWidth > 0) {
                        onConfirm(spec.clamped(srcWidth, srcHeight))
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !processing && bitmap != null,
            )
        }
    }
}
