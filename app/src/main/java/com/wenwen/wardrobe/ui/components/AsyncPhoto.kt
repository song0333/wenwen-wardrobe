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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

/**
 * 旧页面只有「哈希找文件」一个函数，先适配成 resolver。
 * 宿主统一给 LIST/MAIN 文件，这里按档位在同目录选落盘档文件
 * （命名 `$hash-<suffix>.webp`，Issue #191）：Thumbnail200 真读 THUMB 档，
 * 不对 LIST 文件只做采样冒充。目标档缺失时回退宿主文件，不闪占位。
 */
class LambdaPhotoResolver(
    private val photoFileFor: (String) -> File?,
) : PhotoResolver {
    override suspend fun resolve(hash: String, variant: PhotoVariant): File? {
        val base = runCatching { photoFileFor(hash) }.getOrNull()?.takeIf { it.isFile }
            ?: return null
        val tierFile = base.parentFile?.let { File(it, "$hash-${variant.tier.suffix}.webp") }
        return tierFile?.takeIf { it.isFile } ?: base
    }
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
 * 取消由调用方协程负责：解码期间取消（回填前的 ensureActive 检查点
 * 之前）结果不回填缓存；检查点之后取消时回填是同步写入、仍可能完成，
 * 键为内容哈希或文件身份，结果正确无害，不承诺取消后绝不回填。
 */
class PhotoLoader<T>(
    private val cache: PhotoBitmapCache<T>,
    private val decode: suspend (File, PhotoVariant) -> T?,
) {
    // 同一缓存键同时只解码一次：后到者共享进行中的结果，
    // 超大图不进缓存时同批并发也不重复解码。不同键互不阻塞。
    private val inFlight = mutableMapOf<PhotoCacheKey, CompletableDeferred<T?>>()

    fun peek(key: PhotoCacheKey): T? = cache.get(key)

    suspend fun load(key: PhotoCacheKey, resolver: PhotoResolver): T? {
        while (true) {
            cache.get(key)?.let { return it }
            val (deferred, owner) = synchronized(inFlight) {
                val existing = inFlight[key]
                if (existing != null) {
                    existing to false
                } else {
                    val created = CompletableDeferred<T?>()
                    inFlight[key] = created
                    created to true
                }
            }
            if (!owner) {
                try {
                    return deferred.await()
                } catch (e: CancellationException) {
                    // 首个请求被取消时等待者重试，自己被取消则直接抛出。
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }
            try {
                val result = loadUncached(key, resolver)
                deferred.complete(result)
                return result
            } catch (e: Throwable) {
                deferred.completeExceptionally(e)
                throw e
            } finally {
                synchronized(inFlight) {
                    if (inFlight[key] === deferred) inFlight.remove(key)
                }
            }
        }
    }

    private suspend fun loadUncached(key: PhotoCacheKey, resolver: PhotoResolver): T? {
        cache.get(key)?.let { return it }
        val file = resolver.resolve(key.contentHash, key.variant) ?: return null
        val decoded = decode(file, key.variant) ?: return null
        // 解码期间取消不回填：解码器吞掉取消仍返回结果时，
        // 在此检查点抛 CancellationException，不进缓存。
        // 检查点之后取消则回填仍可能完成，见类注释口径。
        currentCoroutineContext().ensureActive()
        cache.put(key, decoded)
        return decoded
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
    // 状态绑定请求键：哈希切换时旧图立刻失效，不短暂显示上一张。
    val result by produceState<Triple<PhotoCacheKey?, ImageBitmap?, Boolean>>(
        initialValue = Triple(key, cached, cached != null || key == null),
        key,
    ) {
        if (key == null) {
            value = Triple(null, null, true)
            return@produceState
        }
        SharedPhotoLoader.loader.peek(key)?.let {
            value = Triple(key, it, true)
            return@produceState
        }
        value = Triple(key, null, false)
        val loaded = try {
            SharedPhotoLoader.loader.load(key, resolver)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        value = Triple(key, loaded, true)
    }
    val loaded = result.second.takeIf { result.first == key }
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        fallback(
            if (result.third && result.first == key) AsyncPhotoState.Fallback else AsyncPhotoState.Loading,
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
    variant: PhotoVariant = PhotoVariant.ListItem360x450,
): ImageBitmap? {
    val hash = photoHash?.takeIf { it.isNotBlank() }
    val key = hash?.let { PhotoCacheKey(it, variant) }
    // 每次重组都按哈希解析文件：照片仓库晚到时文件从空变有，
    // 以文件路径为 key 重新加载，不停留在旧占位图。
    val photoFile = hash
        ?.let { runCatching { photoFileFor(it) }.getOrNull() }
        ?.takeIf { it.isFile }
    val result by produceState<Pair<PhotoCacheKey?, ImageBitmap?>>(
        initialValue = key to key?.let { SharedPhotoLoader.loader.peek(it) },
        key,
        photoFile?.absolutePath,
    ) {
        if (key == null || photoFile == null) {
            value = key to null
            return@produceState
        }
        SharedPhotoLoader.loader.peek(key)?.let {
            value = key to it
            return@produceState
        }
        value = key to null
        val resolver = LambdaPhotoResolver { photoFile }
        val loaded = try {
            SharedPhotoLoader.loader.load(key, resolver)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        value = key to loaded
    }
    return result.second.takeIf { result.first == key }
}

/**
 * 本地文件身份：规范化路径加修改时间和大小。不是内容哈希，
 * 只给没有内容哈希的本地文件（试穿导入结果图）作缓存键；
 * 应用目录内照片写入后不原地修改，同路径替换且大小时间都不变时
 * 可能命中旧缓存，此约束由调用方文件不可变保证。
 */
internal fun localFileIdentity(file: File): String =
    "file:${file.absolutePath}:${file.lastModified()}:${file.length()}"

/**
 * 按本地文件异步加载照片（Issue #190）：有内容哈希时用哈希作缓存键，
 * 没有时退回本地文件身份；解码走共享缓存 IO 线程，组合期不解码。
 * 文件为空或解码失败返回空，调用方走原占位，几何不变。
 */
@Composable
fun rememberAsyncPhotoByFile(
    photoHash: String?,
    file: File?,
    variant: PhotoVariant,
): ImageBitmap? {
    val identity = photoHash?.takeIf { it.isNotBlank() }
        ?: file?.let { localFileIdentity(it) }
    val key = identity?.let { PhotoCacheKey(it, variant) }
    val result by produceState<Pair<PhotoCacheKey?, ImageBitmap?>>(
        initialValue = key to key?.let { SharedPhotoLoader.loader.peek(it) },
        key,
        file?.absolutePath,
    ) {
        if (key == null || file == null) {
            value = key to null
            return@produceState
        }
        SharedPhotoLoader.loader.peek(key)?.let {
            value = key to it
            return@produceState
        }
        value = key to null
        val resolver = LambdaPhotoResolver { file }
        val loaded = try {
            SharedPhotoLoader.loader.load(key, resolver)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        value = key to loaded
    }
    return result.second.takeIf { result.first == key }
}
