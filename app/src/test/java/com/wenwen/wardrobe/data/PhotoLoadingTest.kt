package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.photo.PhotoCacheKey
import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoLoadCoordinator
import com.wenwen.wardrobe.data.photo.PhotoMemoryCache
import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.data.photo.PhotoVariant
import com.wenwen.wardrobe.data.photo.StorePhotoResolver
import com.wenwen.wardrobe.data.photo.TierEncoder
import com.wenwen.wardrobe.data.photo.photoCacheCapBytes
import com.wenwen.wardrobe.data.photo.photoDecodeBucket
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Issue #189 照片加载基础：缓存键、档位、字节上限、合并与取消的纯逻辑测试。 */
class PhotoLoadingTest {

    private val hashA = "a".repeat(64)
    private val hashB = "b".repeat(64)

    private fun key(
        hash: String = hashA,
        variant: PhotoVariant = PhotoVariant.List600,
        bucket: String = "px360",
    ) = PhotoCacheKey(hash, variant, bucket)

    private fun coordinator(maxBytes: Long = 1024) =
        PhotoLoadCoordinator<ByteArray>(maxBytes, sizeOf = { it.size.toLong() })

    @Test
    fun `缓存键含哈希档位和解码档 不同维度不串`() {
        assertEquals(key(), key())
        assertTrue(key() != key(hash = hashB))
        assertTrue(key() != key(variant = PhotoVariant.Main1600))
        assertTrue(key() != key(bucket = "px600"))
        assertTrue(key() != key().copy(transformVersion = 2))
    }

    @Test
    fun `解码档向上取档且不超过显示两倍和档位上限`() {
        assertEquals(600, photoDecodeBucket(0, PhotoVariant.List600))
        assertEquals(64, photoDecodeBucket(50, PhotoVariant.List600))
        assertEquals(64, photoDecodeBucket(64, PhotoVariant.List600))
        assertEquals(100, photoDecodeBucket(65, PhotoVariant.List600))
        assertEquals(360, photoDecodeBucket(361 - 1, PhotoVariant.List600))
        assertEquals(600, photoDecodeBucket(361, PhotoVariant.List600))
        // 列表档封顶 600，显示再大也不解主图档。
        assertEquals(600, photoDecodeBucket(2000, PhotoVariant.List600))
        assertEquals(200, photoDecodeBucket(2000, PhotoVariant.Thumbnail200))
        assertEquals(1600, photoDecodeBucket(2000, PhotoVariant.Main1600))
        for (display in 32..1600 step 7) {
            val bucket = photoDecodeBucket(display, PhotoVariant.Main1600)
            assertTrue("display=$display bucket=$bucket", bucket <= display * 2)
            assertTrue(bucket >= minOf(display, 1600))
        }
    }

    @Test
    fun `缓存上限取 64MiB 与可用堆 12% 的小者`() {
        assertEquals(64L * 1024 * 1024, photoCacheCapBytes(2L * 1024 * 1024 * 1024))
        assertEquals(12L * 1024 * 1024, photoCacheCapBytes(100L * 1024 * 1024))
        assertEquals(0, photoCacheCapBytes(0))
        assertEquals(0, photoCacheCapBytes(-1))
    }

    @Test
    fun `LRU 按字节淘汰最久未用 超上限单张不入缓存`() {
        val cache = PhotoMemoryCache<ByteArray>(maxBytes = 100, sizeOf = { it.size.toLong() })
        cache.put(key(hashA), ByteArray(60))
        cache.put(key(hashB), ByteArray(60))
        // 60+60 超 100，最久未用的 A 被淘汰。
        assertNull(cache.get(key(hashA)))
        assertEquals(60, cache.get(key(hashB))?.size)
        assertEquals(60, cache.currentBytes)
        // 访问 B 后再放 C，淘汰顺序按最近使用算。
        cache.put(key("c".repeat(64)), ByteArray(30))
        assertEquals(90, cache.currentBytes)
        cache.put(key("d".repeat(64)), ByteArray(30))
        assertNull(cache.get(key(hashB)))
        // 单张超上限只显示不驻留，也不挤掉已有缓存。
        cache.put(key("e".repeat(64)), ByteArray(101))
        assertNull(cache.get(key("e".repeat(64))))
        assertEquals(60, cache.currentBytes)
        // 同键替换按新字节数计。
        cache.put(key("c".repeat(64)), ByteArray(10))
        assertEquals(40, cache.currentBytes)
        cache.invalidate("c".repeat(64))
        assertEquals(30, cache.currentBytes)
        cache.clear()
        assertEquals(0, cache.currentBytes)
        assertEquals(0, cache.size)
    }

    @Test
    fun `同图二次加载命中缓存不重解码 哈希变化不串旧图`() = runBlocking {
        val coordinator = coordinator()
        val loads = AtomicInteger(0)
        val loader: suspend () -> ByteArray = {
            loads.incrementAndGet()
            ByteArray(10)
        }
        val first = coordinator.load(key(), loader)
        val second = coordinator.load(key(), loader)
        assertEquals(1, loads.get())
        assertTrue(first === second)
        assertTrue(coordinator.peek(key()) === first)
        val other = coordinator.load(key(hash = hashB), loader)
        assertEquals(2, loads.get())
        assertTrue(other !== first)
    }

    @Test
    fun `失败不入缓存 文件晚到后重试能读到`() = runBlocking {
        val coordinator = coordinator()
        var available = false
        val loader: suspend () -> ByteArray? = { if (available) ByteArray(8) else null }
        assertNull(coordinator.load(key(), loader))
        assertNull(coordinator.peek(key()))
        available = true
        assertEquals(8, coordinator.load(key(), loader)?.size)
        assertEquals(8, coordinator.peek(key())?.size)
    }

    @Test
    fun `同键并发合并成一次解码`() = runBlocking {
        val coordinator = coordinator()
        val loads = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val loader: suspend () -> ByteArray = {
            loads.incrementAndGet()
            gate.await()
            ByteArray(10)
        }
        val first = async { coordinator.load(key(), loader) }
        val second = async { coordinator.load(key(), loader) }
        delay(100)
        gate.complete(Unit)
        assertEquals(10, withTimeout(5_000) { first.await() }?.size)
        assertEquals(10, withTimeout(5_000) { second.await() }?.size)
        assertEquals(1, loads.get())
    }

    @Test
    fun `一个订阅者离开不取消共享解码`() = runBlocking {
        val coordinator = coordinator()
        val gate = CompletableDeferred<Unit>()
        val loader: suspend () -> ByteArray = {
            gate.await()
            ByteArray(10)
        }
        val leaving = async { coordinator.load(key(), loader) }
        val staying = async { coordinator.load(key(), loader) }
        delay(100)
        leaving.cancel()
        gate.complete(Unit)
        assertEquals(10, withTimeout(5_000) { staying.await() }?.size)
        assertEquals(10, coordinator.peek(key())?.size)
    }

    @Test
    fun `独占订阅者离开取消解码且不写缓存`() = runBlocking {
        val coordinator = coordinator()
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val loader: suspend () -> ByteArray = {
            started.complete(Unit)
            try {
                delay(60_000)
            } finally {
                cancelled.complete(Unit)
            }
            ByteArray(10)
        }
        val job = async { coordinator.load(key(), loader) }
        withTimeout(5_000) { started.await() }
        job.cancel()
        withTimeout(5_000) { cancelled.await() }
        assertNull(coordinator.peek(key()))
        // 取消后同键可重新加载，不被旧请求堵住。
        assertEquals(4, coordinator.load(key()) { ByteArray(4) }?.size)
    }

    @Test
    fun `解码抛错不入缓存且可重试 预加载入缓存 失效清全部档位`() = runBlocking {
        val coordinator = coordinator()
        var failFirst = true
        try {
            coordinator.load(key()) {
                if (failFirst) error("decode failed") else ByteArray(6)
            }
            fail("应抛解码错误")
        } catch (expected: IllegalStateException) {
            assertEquals("decode failed", expected.message)
        }
        assertNull(coordinator.peek(key()))
        failFirst = false
        coordinator.preload(key()) { ByteArray(6) }
        assertEquals(6, coordinator.peek(key())?.size)
        coordinator.preload(key(variant = PhotoVariant.Main1600)) { ByteArray(6) }
        coordinator.invalidate(hashA)
        assertNull(coordinator.peek(key()))
        assertNull(coordinator.peek(key(variant = PhotoVariant.Main1600)))
        assertEquals(0, coordinator.cachedBytes)
    }

    @Test
    fun `解析器档位映射与回退口径对齐`() = runBlocking {
        val root = Files.createTempDirectory("photo-resolver-test").toFile()
        try {
            val encoder = TierEncoder { source, tier ->
                "webp-${tier.suffix}-${source.size}".toByteArray()
            }
            val store = PhotoStore(root, encoder)
            val imported = store.importPhoto("photo-bytes".toByteArray())
            val resolver = StorePhotoResolver(store)
            assertEquals(
                imported.files.getValue(PhotoTier.THUMB).name,
                resolver.resolve(imported.photoHash, PhotoVariant.Thumbnail200)?.name,
            )
            assertEquals(
                imported.files.getValue(PhotoTier.LIST).name,
                resolver.resolve(imported.photoHash, PhotoVariant.List600)?.name,
            )
            assertEquals(
                imported.files.getValue(PhotoTier.MAIN).name,
                resolver.resolve(imported.photoHash, PhotoVariant.Main1600)?.name,
            )
            // 列表档缺失回退主图档，缩略档缺失回退列表口径。
            imported.files.getValue(PhotoTier.LIST).delete()
            assertEquals(
                imported.files.getValue(PhotoTier.MAIN).name,
                resolver.resolve(imported.photoHash, PhotoVariant.List600)?.name,
            )
            imported.files.getValue(PhotoTier.THUMB).delete()
            assertEquals(
                imported.files.getValue(PhotoTier.MAIN).name,
                resolver.resolve(imported.photoHash, PhotoVariant.Thumbnail200)?.name,
            )
            // 全部缺失、哈希不存在、哈希格式不对都返回空走占位。
            imported.files.getValue(PhotoTier.MAIN).delete()
            assertNull(resolver.resolve(imported.photoHash, PhotoVariant.Main1600))
            assertNull(resolver.resolve(PhotoHash.of("nope".toByteArray()), PhotoVariant.List600))
            assertNull(resolver.resolve("../etc/passwd", PhotoVariant.List600))
            assertNull(resolver.resolve("", PhotoVariant.List600))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `档位与录入三档一一对应`() {
        assertEquals(PhotoTier.THUMB, PhotoVariant.Thumbnail200.tier)
        assertEquals(PhotoTier.LIST, PhotoVariant.List600.tier)
        assertEquals(PhotoTier.MAIN, PhotoVariant.Main1600.tier)
        assertEquals(200, PhotoVariant.Thumbnail200.maxLongEdge)
        assertEquals(600, PhotoVariant.List600.maxLongEdge)
        assertEquals(1600, PhotoVariant.Main1600.maxLongEdge)
        assertTrue(File("x").name.isNotEmpty())
    }
}
