package com.wenwen.wardrobe.ui.tryon

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.theme.LocalContentFontScale
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.scaledContent
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 全屏查看的源（Issue #439）：打开时冻结当前显示图对应的文件，
 * 后台状态刷新不换图；演示图无原文件，只预览不保存不分享。
 */
data class TryOnFullscreenSource(
    val file: File?,
    val isDemo: Boolean,
)

/** 缩放状态：相对 Fit 的倍率与相对视口中心的像素平移。 */
data class TryOnZoomState(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
)

const val TRYON_ZOOM_MIN = 1f
const val TRYON_ZOOM_MAX = 4f
const val TRYON_ZOOM_DOUBLE_TAP = 2.5f

/** Fit 后图片在视口内的显示尺寸（像素），头脚完整不裁切。 */
fun tryOnFitDisplaySize(
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): Pair<Float, Float> {
    if (viewportWidth <= 0f || viewportHeight <= 0f ||
        imageWidth <= 0f || imageHeight <= 0f
    ) {
        return 0f to 0f
    }
    val fit = min(viewportWidth / imageWidth, viewportHeight / imageHeight)
    return imageWidth * fit to imageHeight * fit
}

/** 钳制倍率与平移：小于视口的方向居中，不能把图拖出丢掉。 */
fun clampTryOnZoom(
    state: TryOnZoomState,
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): TryOnZoomState {
    val scale = state.scale.coerceIn(TRYON_ZOOM_MIN, TRYON_ZOOM_MAX)
    val (displayWidth, displayHeight) = tryOnFitDisplaySize(
        viewportWidth,
        viewportHeight,
        imageWidth,
        imageHeight,
    )
    val maxX = max(0f, (scale * displayWidth - viewportWidth) / 2f)
    val maxY = max(0f, (scale * displayHeight - viewportHeight) / 2f)
    return TryOnZoomState(
        scale = scale,
        offsetX = state.offsetX.coerceIn(-maxX, maxX),
        offsetY = state.offsetY.coerceIn(-maxY, maxY),
    )
}

/**
 * 双指缩放平移：以焦点为中心，焦点坐标相对视口中心。
 * t新 = r·t旧 + (1-r)·f + Δpan，r 为新旧倍率比。
 */
fun applyTryOnTransform(
    state: TryOnZoomState,
    centroidX: Float,
    centroidY: Float,
    panX: Float,
    panY: Float,
    zoomChange: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): TryOnZoomState {
    val newScale = (state.scale * zoomChange)
        .coerceIn(TRYON_ZOOM_MIN, TRYON_ZOOM_MAX)
    val ratio = if (state.scale > 0f) newScale / state.scale else 1f
    return clampTryOnZoom(
        TryOnZoomState(
            scale = newScale,
            offsetX = ratio * state.offsetX + (1f - ratio) * centroidX + panX,
            offsetY = ratio * state.offsetY + (1f - ratio) * centroidY + panY,
        ),
        viewportWidth,
        viewportHeight,
        imageWidth,
        imageHeight,
    )
}

/** 双击在 Fit 与放大档间切换，放大以点击位置为焦点。 */
fun toggleTryOnDoubleTapZoom(
    state: TryOnZoomState,
    tapX: Float,
    tapY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
): TryOnZoomState {
    if (state.scale > TRYON_ZOOM_MIN + 0.01f) return TryOnZoomState()
    val ratio = TRYON_ZOOM_DOUBLE_TAP
    return clampTryOnZoom(
        TryOnZoomState(
            scale = TRYON_ZOOM_DOUBLE_TAP,
            offsetX = (1f - ratio) * tapX,
            offsetY = (1f - ratio) * tapY,
        ),
        viewportWidth,
        viewportHeight,
        imageWidth,
        imageHeight,
    )
}

/**
 * 结果全屏查看（Issue #439）：同页顶层 overlay，黑底 Fit
 * 不裁头脚，双指缩放平移、双击切换、复位；底部保存到相册
 * 与分享，保存分享原字节；系统返回与返回按钮同一退出，
 * 底层试穿页不卸载，上身 tab 与滚动位置保持。
 */
@Composable
fun TryOnResultFullscreen(
    source: TryOnFullscreenSource,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WenwenTokens.darkColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember(source) { mutableStateOf(TryOnZoomState()) }
    var busy by remember(source) { mutableStateOf(false) }
    var feedback by remember(source) { mutableStateOf<String?>(null) }
    var showSettings by remember(source) { mutableStateOf(false) }

    BackHandler { onDismiss() }

    fun saveToAlbum() {
        if (busy || source.isDemo) return
        busy = true
        feedback = null
        showSettings = false
        scope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) {
                    saveTryOnResultToAlbum(
                        file = source.file,
                        gateway = AndroidTryOnMediaStoreGateway(context),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TryOnSaveOutcome.Failure("保存没成功，可以再试一次。")
            }
            when (outcome) {
                is TryOnSaveOutcome.Success ->
                    feedback = "已保存到相册，在「文文衣橱」相册里能找到。"
                is TryOnSaveOutcome.Failure -> {
                    feedback = outcome.message
                    showSettings = outcome.canOpenSettings
                }
            }
            busy = false
        }
    }

    fun shareResult() {
        if (busy || source.isDemo) return
        val file = source.file
        if (file == null || !file.isFile) {
            feedback = "这张结果图的文件找不到了，先关掉全屏重新打开再试。"
            return
        }
        val intent = try {
            buildTryOnShareIntent(context, file)
        } catch (e: Exception) {
            null
        }
        if (intent == null) {
            feedback = "这张结果图的格式认不出来，没分享。重新生成一张再试。"
            return
        }
        try {
            // 取消分享不报错、不改反馈；只有拉不起面板才提示。
            context.startActivity(Intent.createChooser(intent, "分享试穿效果"))
        } catch (e: ActivityNotFoundException) {
            feedback = "没有可用的分享应用，换个应用再试。"
        } catch (e: Exception) {
            feedback = "分享面板没打开，可以再试一次。"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            // 吞掉落到黑底的点按，底层试穿页不被误触。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { }
            .semantics { contentDescription = "试穿结果全屏查看" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WenwenTokens.Spacing.compactGap, vertical = WenwenTokens.Spacing.tinyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .clickable { onDismiss() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "返回试穿页"
                        }
                        .padding(horizontal = WenwenTokens.Spacing.looseGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(WenwenTokens.TryOn.fullscreenIconSize),
                        )
                        Spacer(modifier = Modifier.size(WenwenTokens.TryOn.fullscreenSpacerSize))
                        Text(
                            "返回",
                            style = WenwenTokens.Typography.body.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    "上身效果",
                    style = WenwenTokens.Typography.body.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // 复位常驻占位，缩放前后顶栏几何不跳；Fit 时禁用。
                Box(
                    modifier = Modifier
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .clip(WenwenTokens.Radius.capsule)
                        .alpha(if (zoom.scale > TRYON_ZOOM_MIN + 0.01f) 1f else 0.35f)
                        .clickable(
                            enabled = zoom.scale > TRYON_ZOOM_MIN + 0.01f,
                        ) { zoom = TryOnZoomState() }
                        .semantics {
                            role = Role.Button
                            contentDescription = "复位到完整显示"
                        }
                        .padding(horizontal = WenwenTokens.Spacing.looseGap),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "复位",
                        style = WenwenTokens.Typography.body,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val viewportWidth = with(density) { maxWidth.toPx() }
                val viewportHeight = with(density) { maxHeight.toPx() }
                val bitmap = source.file?.let { file ->
                    rememberAsyncPhotoByFile(
                        photoHash = null,
                        file = file,
                        variant = PhotoVariant.Main1600,
                    )
                }
                // 演示图无位图源，手势数学按演示图 3:4 比例算。
                val imageWidth = bitmap?.width?.toFloat()
                    ?: if (source.isDemo) 864f else 0f
                val imageHeight = bitmap?.height?.toFloat()
                    ?: if (source.isDemo) 1152f else 0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(source, viewportWidth, viewportHeight) {
                            detectTransformGestures { centroid, pan, zoomChange, _ ->
                                if (imageWidth > 0f && imageHeight > 0f) {
                                    zoom = applyTryOnTransform(
                                        state = zoom,
                                        centroidX = centroid.x - size.width / 2f,
                                        centroidY = centroid.y - size.height / 2f,
                                        panX = pan.x,
                                        panY = pan.y,
                                        zoomChange = zoomChange,
                                        viewportWidth = size.width.toFloat(),
                                        viewportHeight = size.height.toFloat(),
                                        imageWidth = imageWidth,
                                        imageHeight = imageHeight,
                                    )
                                }
                            }
                        }
                        .pointerInput(source, viewportWidth, viewportHeight) {
                            detectTapGestures(
                                onDoubleTap = { tap ->
                                    if (imageWidth > 0f && imageHeight > 0f) {
                                        zoom = toggleTryOnDoubleTapZoom(
                                            state = zoom,
                                            tapX = tap.x - size.width / 2f,
                                            tapY = tap.y - size.height / 2f,
                                            viewportWidth = size.width.toFloat(),
                                            viewportHeight = size.height.toFloat(),
                                            imageWidth = imageWidth,
                                            imageHeight = imageHeight,
                                        )
                                    }
                                },
                            )
                        }
                        .semantics {
                            contentDescription =
                                "试穿结果图，完整显示不裁切，双指可缩放"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val layer = Modifier.graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offsetX
                        translationY = zoom.offsetY
                    }
                    when {
                        source.isDemo -> Image(
                            painter = painterResource(R.drawable.demo_tryon_hero),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().then(layer),
                        )
                        bitmap != null -> Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().then(layer),
                        )
                        else -> Text(
                            "结果图加载中…",
                            style = WenwenTokens.Typography.body,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WenwenTokens.Spacing.contentGap)
                    .padding(top = WenwenTokens.Spacing.compactGap, bottom = WenwenTokens.Spacing.cardGap),
            ) {
                val note = when {
                    source.isDemo ->
                        "演示图片仅供预览，生成或导入结果后可保存和分享。"
                    feedback != null -> feedback
                    else -> null
                }
                if (note != null) {
                    Text(
                        note,
                        style = WenwenTokens.Typography.caption
                            .scaledContent(LocalContentFontScale.current),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                    )
                    Spacer(modifier = Modifier.height(WenwenTokens.Spacing.compactGap))
                }
                if (showSettings) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                            .clip(WenwenTokens.Radius.capsule)
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts(
                                                "package",
                                                context.packageName,
                                                null,
                                            ),
                                        ),
                                    )
                                }
                            }
                            .semantics {
                                role = Role.Button
                                contentDescription = "去应用设置检查"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "去应用设置检查",
                            style = WenwenTokens.Typography.body.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.accentPink,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.height(WenwenTokens.Spacing.tinyGap))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap),
                ) {
                    FullscreenActionButton(
                        iconRes = R.drawable.ic_album,
                        label = if (busy) "保存中…" else "保存到相册",
                        description = "保存结果原图到相册",
                        enabled = !busy && !source.isDemo,
                        filled = true,
                        onClick = { saveToAlbum() },
                        modifier = Modifier.weight(1f),
                    )
                    FullscreenActionButton(
                        iconRes = R.drawable.ic_share,
                        label = "分享",
                        description = "分享结果原图",
                        enabled = !busy && !source.isDemo,
                        filled = false,
                        onClick = { shareResult() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenActionButton(
    iconRes: Int,
    label: String,
    description: String,
    enabled: Boolean,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WenwenTokens.darkColors
    Box(
        modifier = modifier
            .heightIn(min = WenwenTokens.TryOn.fullscreenActionButtonMin)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(WenwenTokens.Radius.capsule)
            .then(
                if (filled) {
                    Modifier.background(colors.primaryButton)
                } else {
                    Modifier
                        .background(colors.surface)
                        .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                },
            )
            .clickable(enabled = enabled) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = WenwenTokens.Spacing.cardGap, vertical = WenwenTokens.Spacing.looseGap),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (filled) colors.onPrimaryButton else colors.textPrimary,
                modifier = Modifier.size(WenwenTokens.TryOn.fullscreenActionButtonSize),
            )
            Spacer(modifier = Modifier.size(WenwenTokens.TryOn.fullscreenActionSpacerSize))
            Text(
                label,
                style = WenwenTokens.Typography.body.copy(
                    fontWeight = FontWeight.SemiBold,
                ).scaledContent(LocalContentFontScale.current),
                color = if (filled) colors.onPrimaryButton else colors.textPrimary,
                maxLines = 2,
                textAlign = TextAlign.Center,
            )
        }
    }
}
