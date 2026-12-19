package com.wenwen.wardrobe.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.wenwen.wardrobe.data.photo.PhotoCacheKey
import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoLoadCoordinator
import com.wenwen.wardrobe.data.photo.PhotoResolver
import com.wenwen.wardrobe.data.photo.PhotoSizing
import com.wenwen.wardrobe.data.photo.PhotoVariant
import com.wenwen.wardrobe.data.photo.photoCacheCapBytes
import com.wenwen.wardrobe.data.photo.photoDecodeBucket
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 全应用共用一份照片内存缓存和加载协调器（Issue #189）。
 * 上限 min(64MiB, 可用堆 12%)，同图二次出现命中缓存不闪占位，
 * 离开页面取消独占解码，失败不入缓存。
 */
object SharedPhotoLoader {
    val coordinator: PhotoLoadCoordinator<ImageBitmap> = PhotoLoadCoordinator(
        maxBytes = photoCacheCapBytes(Runtime.getRuntime().maxMemory()),
        sizeOf = { bitmap ->
            runCatching { bitmap.asAndroidBitmap().allocationByteCount.toLong() }
                .getOrElse { bitmap.width.toLong() * bitmap.height * 4 }
        },
    )

    /** 照片文件补写或替换后清缓存，下次出现读新文件。 */
    fun invalidate(contentHash: String) = coordinator.invalidate(contentHash)
}

/** 页面迁移时由应用根提供真实解析器；没提供时 AsyncPhoto 稳定走占位。 */
val LocalPhotoResolver = staticCompositionLocalOf<PhotoResolver?> { null }

/** 测试可注入独立协调器隔离缓存，生产默认共用 [SharedPhotoLoader]。 */
val LocalPhotoLoadCoordinator =
    staticCompositionLocalOf { SharedPhotoLoader.coordinator }

/**
 * 统一异步照片组件（Issue #189）：按内容哈希和档位异步解码本地文件。
 * 加载中、文件缺失、解码失败、哈希为空都稳定显示 [fallback]，
 * 不闪旧图、不拿演示图顶替；暗色模式不压暗照片本身，
 * 商品底色由调用方在 [fallback] 和外层容器决定。
 * 解码长边按显示尺寸分档且不超过显示尺寸两倍，列表传
 * [PhotoVariant.List600] 或 [PhotoVariant.Thumbnail200]，
 * [PhotoVariant.Main1600] 只给详情和定版大图。
 */
@Composable
fun AsyncPhoto(
    photoHash: String?,
    variant: PhotoVariant,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit,
) {
    val resolver = LocalPhotoResolver.current
    val coordinator = LocalPhotoLoadCoordinator.current
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        // 滚动容器里某一边约束可能无界，无界边不参与分档，
        // 两边都无界时按档位上限解码，不崩也不整张驻留。
        val displayLongEdgePx = with(density) {
            val widthPx = if (maxWidth != Dp.Infinity) maxWidth.roundToPx() else 0
            val heightPx = if (maxHeight != Dp.Infinity) maxHeight.roundToPx() else 0
            max(widthPx, heightPx)
        }
        val bucket = photoDecodeBucket(displayLongEdgePx, variant)
        val hash = photoHash?.takeIf { PhotoHash.isValid(it) }
        val key = hash?.let {
            PhotoCacheKey(contentHash = it, variant = variant, decodeBucket = "px$bucket")
        }
        // 二次出现同步命中缓存，第一帧就是图，不闪占位。
        val cached = remember(key) { key?.let { coordinator.peek(it) } }
        var loaded by remember(hash, variant) { mutableStateOf<ImageBitmap?>(null) }
        var loadedKey by remember(hash, variant) { mutableStateOf<PhotoCacheKey?>(null) }
        LaunchedEffect(key, resolver, coordinator) {
            if (key == null || resolver == null || loadedKey == key) return@LaunchedEffect
            if (cached != null) {
                loaded = cached
                loadedKey = key
                return@LaunchedEffect
            }
            // 文件可能还在写：有限次退避重试，仍失败稳定占位且不入负缓存，
            // 之后文件补齐靠重组、换页回来或 SharedPhotoLoader.invalidate 重新读。
            for (attempt in 0..2) {
                if (attempt > 0) delay(if (attempt == 1) 300 else 700)
                val bitmap = coordinator.load(key) {
                    resolver.resolve(key.contentHash, key.variant)
                        ?.let { decodePhotoFile(it, bucket) }
                }
                if (bitmap != null) {
                    loaded = bitmap
                    loadedKey = key
                    break
                }
            }
        }
        val shown = loaded ?: cached
        if (shown != null && hash != null) {
            Image(
                bitmap = shown,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else {
            fallback()
        }
    }
}

/**
 * 预加载接口只留签名（Issue #189）：显式调用才把一张图提前解码入缓存，
 * 本批不做全量预解码，页面迁移时按需接。
 */
suspend fun preloadPhoto(
    photoHash: String,
    variant: PhotoVariant,
    displayLongEdgePx: Int,
    resolver: PhotoResolver,
    coordinator: PhotoLoadCoordinator<ImageBitmap> = SharedPhotoLoader.coordinator,
) {
    if (!PhotoHash.isValid(photoHash)) return
    val bucket = photoDecodeBucket(displayLongEdgePx, variant)
    val key = PhotoCacheKey(photoHash, variant, "px$bucket")
    coordinator.preload(key) {
        resolver.resolve(photoHash, variant)?.let { decodePhotoFile(it, bucket) }
    }
}

/**
 * 采样解码到长边不超过 [targetLongEdge]：先按 2 的幂降采样，
 * 解出来仍偏大再精确缩一次，内存峰值有上限。失败返回空走占位。
 */
internal fun decodePhotoFile(file: File, targetLongEdge: Int): ImageBitmap? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = PhotoSizing.sampleSize(
                    bounds.outWidth, bounds.outHeight, targetLongEdge, targetLongEdge,
                )
            },
        ) ?: return null
        val longEdge = max(decoded.width, decoded.height)
        if (longEdge <= targetLongEdge) {
            decoded.asImageBitmap()
        } else {
            val scale = targetLongEdge.toDouble() / longEdge
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                max(1, (decoded.width * scale).roundToInt()),
                max(1, (decoded.height * scale).roundToInt()),
                true,
            )
            if (scaled !== decoded) decoded.recycle()
            scaled.asImageBitmap()
        }
    }.getOrNull()

/** 旧口径采样解码：目标框 360x450 只降采样不精确缩放，兼容转发保持视觉不变。 */
internal fun decodePhotoFileLegacy(file: File): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        null
    } else {
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = PhotoSizing.sampleSize(
                    bounds.outWidth, bounds.outHeight, 360, 450,
                )
            },
        )?.asImageBitmap()
    }
}.getOrNull()
