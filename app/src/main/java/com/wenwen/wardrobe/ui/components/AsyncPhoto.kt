package com.wenwen.wardrobe.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.wenwen.wardrobe.data.photo.PhotoSizing
import com.wenwen.wardrobe.data.photo.PhotoTier
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 照片展示档位，与落盘三档对齐（Issue #189）。
 * 列表只用 [List600] 与 [Thumbnail200]，[Main1600] 只给详情和定版，
 * 不让列表滚动时把主图整张解进内存。
 */
enum class PhotoVariant(
    val tier: PhotoTier,
    val decodeWidth: Int,
    val decodeHeight: Int,
) {
    Thumbnail200(PhotoTier.THUMB, 200, 200),
    List600(PhotoTier.LIST, 600, 600),

    // 现有页面共用的 360x450 采样口径，兼容转发专用，保证迁移前视觉零变化。
    ListItem360x450(PhotoTier.LIST, 360, 450),
    Main1600(PhotoTier.MAIN, 1600, 1600),
}

/**
 * 缓存键只含内容哈希、档位和采样 bucket。
 * 不用绝对路径和列表下标，同一张图换位置仍命中，换图不串旧图。
 */
data class PhotoCacheKey(
    val contentHash: String,
    val variant: PhotoVariant,
    val decodeBucket: String = "${variant.decodeWidth}x${variant.decodeHeight}",
    val transformVersion: Int = 1,
)

/** 按哈希和档位找本地照片文件。真实现走 PhotoStore，单测用假实现。 */
interface PhotoResolver {
    suspend fun resolve(hash: String, variant: PhotoVariant): File?
}

/** 旧页面只有「哈希找文件」一个函数，先适配成 resolver，迁移时再换真实现。 */
class LambdaPhotoResolver(
    private val photoFileFor: (String) -> File?,
) : PhotoResolver {
    override suspend fun resolve(hash: String, variant: PhotoVariant): File? =
        runCatching { photoFileFor(hash) }.getOrNull()?.takeIf { it.isFile }
}

/**
 * 字节上限的 LRU 缓存。泛型是为了单测能用假位图验证命中、淘汰和上限，
 * 生产只存 ImageBitmap。超大单图不进缓存，避免一张图挤掉全部。
 */
class PhotoBitmapCache<T>(
    private val maxBytes: Long,
    private val sizeOf: (T) -> Long,
) {
    private val entries = LinkedHashMap<PhotoCacheKey, T>(16, 0.75f, true)
    private var totalBytes = 0L

    @Synchronized
    fun get(key: PhotoCacheKey): T? = entries[key]

    @Synchronized
    fun put(key: PhotoCacheKey, value: T) {
        val bytes = sizeOf(value).coerceAtLeast(0L)
        entries.remove(key)?.let { totalBytes -= sizeOf(it).coerceAtLeast(0L) }
        if (bytes > maxBytes) return
        entries[key] = value
        totalBytes += bytes
        val iterator = entries.entries.iterator()
        while (totalBytes > maxBytes && iterator.hasNext()) {
            val eldest = iterator.next()
            if (eldest.key == key) break
            totalBytes -= sizeOf(eldest.value).coerceAtLeast(0L)
            iterator.remove()
        }
    }

    /** 内存压力时缩到目标字节数，淘汰最久未用，不主动 recycle 仍可能被界面持有的位图。 */
    @Synchronized
    fun trimToBytes(targetBytes: Long) {
        val iterator = entries.entries.iterator()
        while (totalBytes > targetBytes && iterator.hasNext()) {
            val eldest = iterator.next()
            totalBytes -= sizeOf(eldest.value).coerceAtLeast(0L)
            iterator.remove()
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        totalBytes = 0L
    }

    @Synchronized
    fun sizeBytes(): Long = totalBytes

    @Synchronized
    fun entryCount(): Int = entries.size

    companion object {
        /** 上限取 64MiB 与可用堆 12% 的较小值，一加 Ace 2 Pro 上也不贪内存。 */
        fun defaultMaxBytes(maxMemoryBytes: Long = Runtime.getRuntime().maxMemory()): Long =
            minOf(64L * 1024 * 1024, maxMemoryBytes * 12 / 100)
    }
}

/**
 * 缓存优先的照片加载。命中直接返回不重解码；未命中才解码并回填；
 * 解码失败返回空且不缓存失败，文件后来补上还能再试。
 * 取消由调用方协程负责，取消后结果不回填缓存。
 */
class PhotoLoader<T>(
    private val cache: PhotoBitmapCache<T>,
    private val decode: suspend (File, PhotoVariant) -> T?,
) {
    // 同一缓存键同时只解码一次：列表重组并发请求时后到者等锁，
    // 醒来先查缓存命中，不重复解码。不同键互不阻塞。
    private val keyLocks = mutableMapOf<PhotoCacheKey, Mutex>()

    fun peek(key: PhotoCacheKey): T? = cache.get(key)

    suspend fun load(key: PhotoCacheKey, resolver: PhotoResolver): T? {
        cache.get(key)?.let { return it }
        val lock = synchronized(keyLocks) { keyLocks.getOrPut(key) { Mutex() } }
        try {
            return lock.withLock {
                cache.get(key)?.let { return@withLock it }
                val file = resolver.resolve(key.contentHash, key.variant)
                    ?: return@withLock null
                val decoded = decode(file, key.variant) ?: return@withLock null
                cache.put(key, decoded)
                decoded
            }
        } finally {
            synchronized(keyLocks) {
                if (keyLocks[key] === lock && !lock.isLocked) keyLocks.remove(key)
            }
        }
    }

    /** 预加载只留签名给后续迁移用，本项不做全量预解码。 */
    suspend fun preload(key: PhotoCacheKey, resolver: PhotoResolver): Boolean =
        load(key, resolver) != null
}

/** 全应用共用一份照片缓存，页面进出不重复解码同一张图。 */
object SharedPhotoLoader {
    val cache: PhotoBitmapCache<ImageBitmap> = PhotoBitmapCache(
        maxBytes = PhotoBitmapCache.defaultMaxBytes(),
        sizeOf = { bitmap -> bitmap.width.toLong() * bitmap.height * 4 },
    )

    val loader: PhotoLoader<ImageBitmap> = PhotoLoader(cache) { file, variant ->
        withContext(Dispatchers.IO) { decodeSampled(file, variant) }
    }

    private fun decodeSampled(file: File, variant: PhotoVariant): ImageBitmap? =
        runCatching {
            val bounds = android.graphics.BitmapFactory.Options()
                .apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                null
            } else {
                android.graphics.BitmapFactory.decodeFile(
                    file.absolutePath,
                    android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = PhotoSizing.sampleSize(
                            bounds.outWidth,
                            bounds.outHeight,
                            variant.decodeWidth,
                            variant.decodeHeight,
                        )
                    },
                )?.asImageBitmap()
            }
        }.getOrNull()
}

/** AsyncPhoto 状态：加载中、已显示、缺失或失败走占位。 */
enum class AsyncPhotoState { Loading, Loaded, Fallback }

/**
 * 统一异步照片组件：命中缓存同步显示不闪烁，未命中 IO 解码，
 * 加载中、文件缺失和解码失败都走 [fallback] 占位，不拿演示图顶替。
 * 哈希或档位变化时旧加载自动取消，旧图不回填新位置。
 * 照片不随暗色模式变暗，底色由调用方商品图卡负责。
 */
@Composable
fun AsyncPhoto(
    photoHash: String?,
    variant: PhotoVariant,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    resolver: PhotoResolver,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable (AsyncPhotoState) -> Unit,
) {
    val hash = photoHash?.takeIf { it.isNotBlank() }
    val key = hash?.let { PhotoCacheKey(it, variant) }
    val cached = key?.let { SharedPhotoLoader.loader.peek(it) }
    val result by produceState<Pair<ImageBitmap?, Boolean>>(
        initialValue = cached to (cached != null || key == null),
        key,
    ) {
        if (key == null) {
            value = null to true
            return@produceState
        }
        SharedPhotoLoader.loader.peek(key)?.let {
            value = it to true
            return@produceState
        }
        value = null to false
        val loaded = try {
            SharedPhotoLoader.loader.load(key, resolver)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        value = loaded to true
    }
    val loaded = result.first
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        fallback(
            if (result.second) AsyncPhotoState.Fallback else AsyncPhotoState.Loading,
        )
    }
}

/**
 * 旧页面兼容入口：哈希找文件加 360x450 采样口径不变，
 * 内部收口到共享缓存，同图二次出现不再重解码。
 */
@Composable
fun rememberAsyncItemPhoto(
    photoHash: String?,
    photoFileFor: (String) -> File?,
): ImageBitmap? {
    val hash = photoHash?.takeIf { it.isNotBlank() }
    val key = hash?.let { PhotoCacheKey(it, PhotoVariant.ListItem360x450) }
    // 每次重组都按哈希解析文件：照片仓库晚到时文件从空变有，
    // 以文件路径为 key 重新加载，不停留在旧占位图。
    val photoFile = hash
        ?.let { runCatching { photoFileFor(it) }.getOrNull() }
        ?.takeIf { it.isFile }
    val bitmap by produceState<ImageBitmap?>(
        initialValue = key?.let { SharedPhotoLoader.loader.peek(it) },
        key,
        photoFile?.absolutePath,
    ) {
        if (key == null || photoFile == null) {
            value = null
            return@produceState
        }
        SharedPhotoLoader.loader.peek(key)?.let {
            value = it
            return@produceState
        }
        value = null
        val resolver = LambdaPhotoResolver { photoFile }
        value = try {
            SharedPhotoLoader.loader.load(key, resolver)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return bitmap
}
