package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.ui.components.PhotoBitmapCache
import com.wenwen.wardrobe.ui.components.PhotoCacheKey
import com.wenwen.wardrobe.ui.components.LambdaPhotoResolver
import com.wenwen.wardrobe.ui.components.PhotoLoader
import com.wenwen.wardrobe.ui.components.PhotoResolver
import com.wenwen.wardrobe.ui.components.PhotoVariant
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Issue #189：缓存命中、哈希变化、取消、失败不缓存、字节上限。 */
class AsyncPhotoControllerTest {

    private fun key(hash: String, variant: PhotoVariant = PhotoVariant.List600) =
        PhotoCacheKey(hash, variant)

    private fun cache(maxBytes: Long = 100) =
        PhotoBitmapCache<String>(maxBytes) { it.length.toLong() }

    private val resolver = object : PhotoResolver {
        override suspend fun resolve(hash: String, variant: PhotoVariant): File? =
            File("/tmp/$hash-${variant.tier.suffix}.webp")
    }

    @Test
    fun `档位与落盘三档对齐`() {
        assertEquals(PhotoTier.THUMB, PhotoVariant.Thumbnail200.tier)
        assertEquals(PhotoTier.LIST, PhotoVariant.List600.tier)
        assertEquals(PhotoTier.MAIN, PhotoVariant.Main1600.tier)
        assertEquals(360, PhotoVariant.ListItem360x450.decodeWidth)
        assertEquals(450, PhotoVariant.ListItem360x450.decodeHeight)
    }

    @Test
    fun `同哈希同档位二次加载命中缓存不重解码`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache()) { file, _ ->
            decodes++
            "bitmap:${file.name}"
        }
        val first = loader.load(key("a".repeat(64)), resolver)
        val second = loader.load(key("a".repeat(64)), resolver)
        assertEquals(first, second)
        assertEquals(1, decodes)
        assertEquals(first, loader.peek(key("a".repeat(64))))
    }

    @Test
    fun `哈希变化不串旧图档位不同不共用缓存`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache()) { file, _ ->
            decodes++
            "bitmap:${file.name}"
        }
        val a = loader.load(key("a".repeat(64)), resolver)
        val b = loader.load(key("b".repeat(64)), resolver)
        val thumb = loader.load(key("a".repeat(64), PhotoVariant.Thumbnail200), resolver)
        assertTrue(a != b)
        assertTrue(a != thumb)
        assertEquals(3, decodes)
    }

    @Test
    fun `解码失败返回空且不缓存失败`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache()) { _, _ ->
            decodes++
            if (decodes == 1) null else "bitmap:ok"
        }
        assertNull(loader.load(key("c".repeat(64)), resolver))
        assertEquals("bitmap:ok", loader.load(key("c".repeat(64)), resolver))
        assertEquals(2, decodes)
    }

    @Test
    fun `文件缺失返回空走占位`() = runBlocking {
        val missing = object : PhotoResolver {
            override suspend fun resolve(hash: String, variant: PhotoVariant): File? = null
        }
        val loader = PhotoLoader(cache()) { _, _ -> "bitmap:never" }
        assertNull(loader.load(key("d".repeat(64)), missing))
    }

    @Test
    fun `取消后结果不回填缓存`() = runBlocking {
        val loader = PhotoLoader(cache()) { _, _ ->
            delay(10_000)
            "bitmap:late"
        }
        val deferred = async { loader.load(key("e".repeat(64)), resolver) }
        delay(50)
        deferred.cancel()
        try {
            deferred.await()
            fail("取消应抛 CancellationException")
        } catch (expected: CancellationException) {
            // 预期：旧图不回填新位置。
        }
        assertNull(loader.peek(key("e".repeat(64))))
    }

    @Test
    fun `缓存超上限淘汰最久未用`() {
        val cache = cache(maxBytes = 10)
        cache.put(key("a".repeat(64)), "12345")
        cache.put(key("b".repeat(64)), "12345")
        // 访问 a 使其变最新，再放 c 应淘汰 b。
        assertEquals("12345", cache.get(key("a".repeat(64))))
        cache.put(key("c".repeat(64)), "12345")
        assertEquals("12345", cache.get(key("a".repeat(64))))
        assertNull(cache.get(key("b".repeat(64))))
        assertEquals("12345", cache.get(key("c".repeat(64))))
        assertTrue(cache.sizeBytes() <= 10)
    }

    @Test
    fun `超大单图不进缓存`() {
        val cache = cache(maxBytes = 4)
        cache.put(key("a".repeat(64)), "12345")
        assertNull(cache.get(key("a".repeat(64))))
        assertEquals(0, cache.entryCount())
    }

    @Test
    fun `同键并发请求只解码一次`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache()) { _, _ ->
            decodes++
            delay(80)
            "bitmap:once"
        }
        val a = async { loader.load(key("f".repeat(64)), resolver) }
        val b = async { loader.load(key("f".repeat(64)), resolver) }
        assertEquals("bitmap:once", a.await())
        assertEquals("bitmap:once", b.await())
        assertEquals(1, decodes)
    }

    @Test
    fun `超大图同批并发也只解码一次`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache(maxBytes = 4)) { _, _ ->
            decodes++
            delay(80)
            "12345"
        }
        val a = async { loader.load(key("f".repeat(64)), resolver) }
        val b = async { loader.load(key("f".repeat(64)), resolver) }
        assertEquals("12345", a.await())
        assertEquals("12345", b.await())
        assertEquals(1, decodes)
        assertNull(loader.peek(key("f".repeat(64))))
    }

    @Test
    fun `解码器吞取消返回结果也不回填缓存`() = runBlocking {
        val loader = PhotoLoader(cache()) { _, _ ->
            withContext(NonCancellable) { delay(200) }
            "bitmap:late"
        }
        val deferred = async { loader.load(key("e".repeat(64)), resolver) }
        delay(50)
        deferred.cancel()
        try {
            deferred.await()
            fail("取消应抛 CancellationException")
        } catch (expected: CancellationException) {
            // 预期：结果不回填。
        }
        assertNull(loader.peek(key("e".repeat(64))))
    }

    @Test
    fun `首个请求解码期间取消等待者重试成功并回填`() = runBlocking {
        // 取消回填竞态边界（Issue #190 遗留评审项）：解码期间取消不回填，
        // 但同键等待者不被连带取消，应重试解码并回填缓存。
        var decodes = 0
        val decodeStarted = CompletableDeferred<Unit>()
        val loader = PhotoLoader(cache()) { _, _ ->
            decodes++
            decodeStarted.complete(Unit)
            delay(200)
            "bitmap:retry"
        }
        val owner = async { loader.load(key("e".repeat(64)), resolver) }
        decodeStarted.await()
        val waiter = async { loader.load(key("e".repeat(64)), resolver) }
        delay(50)
        owner.cancel()
        try {
            owner.await()
            fail("取消应抛 CancellationException")
        } catch (expected: CancellationException) {
            // 预期：首个请求解码期间取消，自身不回填。
        }
        assertEquals("bitmap:retry", waiter.await())
        assertEquals("bitmap:retry", loader.peek(key("e".repeat(64))))
        assertEquals(2, decodes)
    }

    @Test
    fun `等待者取消不影响首个请求回填`() = runBlocking {
        // 取消回填竞态边界：等待者取消只退自己，
        // 首个请求解码完成后照常回填缓存。
        val decodeStarted = CompletableDeferred<Unit>()
        val loader = PhotoLoader(cache()) { _, _ ->
            decodeStarted.complete(Unit)
            delay(200)
            "bitmap:owner"
        }
        val owner = async { loader.load(key("e".repeat(64)), resolver) }
        decodeStarted.await()
        val waiter = async { loader.load(key("e".repeat(64)), resolver) }
        delay(50)
        waiter.cancel()
        try {
            waiter.await()
            fail("取消应抛 CancellationException")
        } catch (expected: CancellationException) {
            // 预期：等待者退出，不连带首个请求。
        }
        assertEquals("bitmap:owner", owner.await())
        assertEquals("bitmap:owner", loader.peek(key("e".repeat(64))))
    }

    @Test
    fun `变换版本不同不共用缓存`() = runBlocking {
        var decodes = 0
        val loader = PhotoLoader(cache()) { _, _ -> "bitmap:${++decodes}" }
        val v1 = PhotoCacheKey("a".repeat(64), PhotoVariant.List600)
        val v2 = v1.copy(transformVersion = 2)
        assertEquals("bitmap:1", loader.load(v1, resolver))
        assertEquals("bitmap:2", loader.load(v2, resolver))
    }

    @Test
    fun `内存压力收缩缓存后可重新加载`() = runBlocking {
        val cache = cache(maxBytes = 10)
        cache.put(key("a".repeat(64)), "12345")
        cache.put(key("b".repeat(64)), "12345")
        cache.trimToBytes(5)
        assertTrue(cache.sizeBytes() <= 5)
        assertEquals(1, cache.entryCount())
        val loader = PhotoLoader(cache) { _, _ -> "bitmap:again" }
        assertEquals("bitmap:again", loader.load(key("a".repeat(64)), resolver))
    }

    @Test
    fun `缓存上限取64MiB与堆12%较小值`() {
        assertEquals(
            64L * 1024 * 1024,
            PhotoBitmapCache.defaultMaxBytes(2L * 1024 * 1024 * 1024),
        )
        assertEquals(
            100L * 1024 * 1024 * 12 / 100,
            PhotoBitmapCache.defaultMaxBytes(100L * 1024 * 1024),
        )
    }

    @Test
    fun `Lambda resolver 按档位选落盘文件缺档回退`() = runBlocking {
        val dir = createTempDir("wenwen-photo-tier")
        try {
            val hash = "b".repeat(64)
            listOf("main", "list", "thumb").forEach { File(dir, "$hash-$it.webp").writeText(it) }
            // 宿主统一给 LIST 文件（resolveListOrMain 口径）。
            val resolver = LambdaPhotoResolver { File(dir, "$hash-list.webp") }
            assertEquals("$hash-thumb.webp", resolver.resolve(hash, PhotoVariant.Thumbnail200)?.name)
            assertEquals("$hash-list.webp", resolver.resolve(hash, PhotoVariant.List600)?.name)
            assertEquals("$hash-main.webp", resolver.resolve(hash, PhotoVariant.Main1600)?.name)
            File(dir, "$hash-thumb.webp").delete()
            assertEquals("$hash-list.webp", resolver.resolve(hash, PhotoVariant.Thumbnail200)?.name)
        } finally {
            dir.deleteRecursively()
        }
    }
}
