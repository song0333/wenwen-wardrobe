package com.wenwen.wardrobe.data.photo

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 照片展示档位，和录入三档一一对应（Issue #189）。
 * 列表只用 [Thumbnail200] 和 [List600]，[Main1600] 只给详情和定版大图。
 */
enum class PhotoVariant(val maxLongEdge: Int, val tier: PhotoTier) {
    Thumbnail200(maxLongEdge = 200, tier = PhotoTier.THUMB),
    List600(maxLongEdge = 600, tier = PhotoTier.LIST),
    Main1600(maxLongEdge = 1600, tier = PhotoTier.MAIN),
}

/**
 * 内存缓存键：内容哈希加档位加解码尺寸档。
 * 不含绝对路径和列表下标，同一张图换位置出现仍命中，换图不串旧图。
 * [transformVersion] 给以后的裁剪和圆角等变换留版本位，变换规则变了就加一。
 */
data class PhotoCacheKey(
    val contentHash: String,
    val variant: PhotoVariant,
    val decodeBucket: String,
    val transformVersion: Int = 1,
)

/** 按哈希和档位找本地照片文件。文件不存在或还没写完时返回空，不抛错给界面。 */
fun interface PhotoResolver {
    suspend fun resolve(hash: String, variant: PhotoVariant): File?
}

/**
 * [PhotoStore] 的解析适配：档位映射和现有页面口径对齐。
 * 列表档缺失回退主图档（试穿图只存主图档），缩略档缺失回退列表口径，
 * 两档都没有返回空走占位，不拿演示图顶替。
 */
class StorePhotoResolver(private val store: PhotoStore) : PhotoResolver {
    override suspend fun resolve(hash: String, variant: PhotoVariant): File? {
        if (!PhotoHash.isValid(hash)) return null
        val file = when (variant) {
            PhotoVariant.Main1600 -> store.resolve(hash, PhotoTier.MAIN)
            PhotoVariant.List600 -> store.resolveListOrMain(hash)
            PhotoVariant.Thumbnail200 -> {
                val thumb = store.resolve(hash, PhotoTier.THUMB)
                if (thumb.isCompletePhoto()) thumb else store.resolveListOrMain(hash)
            }
        }
        return file.takeIf { it.isCompletePhoto() }
    }

    private fun File.isCompletePhoto(): Boolean = isFile && length() > 0
}

/**
 * 显示尺寸对应的解码长边档：向上取到固定档位，不超过档位上限。
 * 档位间距保证解码长边小于显示长边的两倍，小图不整张解进内存，
 * 同一尺寸区间共用一份缓存，滚动时不反复解码。
 */
fun photoDecodeBucket(displayLongEdgePx: Int, variant: PhotoVariant): Int {
    if (displayLongEdgePx <= 0) return variant.maxLongEdge
    val bucket = DECODE_BUCKETS.firstOrNull { it >= displayLongEdgePx }
        ?: DECODE_BUCKETS.last()
    return minOf(bucket, variant.maxLongEdge)
}

private val DECODE_BUCKETS = listOf(64, 100, 200, 360, 600, 900, 1200, 1600)

/** 内存缓存上限：64MiB 和可用堆的 12% 取小，低内存机器自动收紧。 */
fun photoCacheCapBytes(maxMemoryBytes: Long): Long {
    if (maxMemoryBytes <= 0) return 0
    return minOf(64L * 1024 * 1024, maxMemoryBytes / 100 * 12)
}

/**
 * 按字节计上限的 LRU 缓存。单张超过上限不入缓存，只显示不驻留。
 * 只缓存成功解码结果，失败和缺失不入缓存，文件晚到后下次加载能重新读。
 */
class PhotoMemoryCache<T>(
    private val maxBytes: Long,
    private val sizeOf: (T) -> Long,
) {
    private val entries = LinkedHashMap<PhotoCacheKey, T>(16, 0.75f, true)

    var currentBytes: Long = 0
        private set

    val size: Int get() = synchronized(entries) { entries.size }

    fun get(key: PhotoCacheKey): T? = synchronized(entries) { entries[key] }

    fun put(key: PhotoCacheKey, value: T) {
        val bytes = sizeOf(value).coerceAtLeast(0)
        synchronized(entries) {
            entries.remove(key)?.let { currentBytes -= sizeOf(it).coerceAtLeast(0) }
            if (bytes > maxBytes) return
            entries[key] = value
            currentBytes += bytes
            val iterator = entries.entries.iterator()
            while (currentBytes > maxBytes && iterator.hasNext()) {
                val eldest = iterator.next()
                iterator.remove()
                currentBytes -= sizeOf(eldest.value).coerceAtLeast(0)
            }
        }
    }

    /** 某张图文件被替换或补写后清掉它的全部档位缓存，下次加载读新文件。 */
    fun invalidate(contentHash: String) {
        synchronized(entries) {
            val iterator = entries.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key.contentHash == contentHash) {
                    iterator.remove()
                    currentBytes -= sizeOf(entry.value).coerceAtLeast(0)
                }
            }
        }
    }

    fun clear() {
        synchronized(entries) {
            entries.clear()
            currentBytes = 0
        }
    }
}

/**
 * 照片加载协调器：缓存命中直接返回，同键并发合并成一次解码，
 * 订阅者全部离开才取消底层解码，单个离开不误伤还在等的其他位置。
 * 取消和失败都不写缓存，旧请求的结果不会回填到换图后的新位置
 * （调用方按当前哈希取结果，键不同天然隔离）。
 */
class PhotoLoadCoordinator<T>(
    maxBytes: Long,
    sizeOf: (T) -> Long,
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val cache = PhotoMemoryCache(maxBytes, sizeOf)
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<PhotoCacheKey, Entry<T>>()

    private class Entry<T>(val deferred: Deferred<T?>, var subscribers: Int)

    /** 同步看缓存，二次出现直接拿到图不闪占位。 */
    fun peek(key: PhotoCacheKey): T? = cache.get(key)

    val cachedBytes: Long get() = cache.currentBytes

    fun invalidate(contentHash: String) = cache.invalidate(contentHash)

    suspend fun load(key: PhotoCacheKey, loader: suspend () -> T?): T? {
        cache.get(key)?.let { return it }
        val entry = mutex.withLock {
            cache.get(key)?.let { return it }
            val existing = inFlight[key]
            if (existing != null && !existing.deferred.isCompleted) {
                existing.subscribers++
                existing
            } else {
                Entry(scope.async { loader() }, subscribers = 1)
                    .also { inFlight[key] = it }
            }
        }
        try {
            val result = entry.deferred.await()
            if (result != null) cache.put(key, result)
            return result
        } catch (error: CancellationException) {
            // 调用方已取消，清理必须在 NonCancellable 里做，
            // 不然 withLock 立刻再抛取消，订阅计数减不掉、解码停不下来。
            withContext(NonCancellable) { mutex.withLock {
                entry.subscribers--
                if (entry.subscribers <= 0) {
                    if (inFlight[key] === entry) inFlight.remove(key)
                    entry.deferred.cancel()
                }
            } }
            throw error
        } finally {
            withContext(NonCancellable) { mutex.withLock {
                if (entry.deferred.isCompleted && inFlight[key] === entry) {
                    inFlight.remove(key)
                }
            } }
        }
    }

    /** 预加载只留接口：显式调用才解码入缓存，本批不做全量预解码。 */
    suspend fun preload(key: PhotoCacheKey, loader: suspend () -> T?) {
        load(key, loader)
    }
}
