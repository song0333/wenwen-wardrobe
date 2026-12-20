package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoImportException
import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.data.photo.PhotoTier
import com.wenwen.wardrobe.data.photo.TierEncoder
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 纯 JVM 测试，假编码器只记录档位并返回确定字节，真 WebP 压缩另有 Robolectric 测试。 */
class PhotoStoreTest {
    private lateinit var root: File
    private val encodedTiers = mutableListOf<PhotoTier>()
    private var available = Long.MAX_VALUE

    private val fakeEncoder = TierEncoder { source, tier ->
        encodedTiers += tier
        "webp-${tier.suffix}-${source.size}".toByteArray()
    }

    private fun store(encoder: TierEncoder = fakeEncoder) =
        PhotoStore(root, encoder) { available }

    @Before
    fun setUp() {
        root = Files.createTempDirectory("photo-store-test").toFile()
        encodedTiers.clear()
        available = Long.MAX_VALUE
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `列表解析优先 LIST 档缺失时回退 MAIN 档`() {
        val hash = "a".repeat(64)
        val main = File(root, "$hash-main.webp").apply { writeBytes(byteArrayOf(1)) }
        // 试穿图只存 MAIN 档：收藏封面回退 MAIN，不变占位图（Issue #167）。
        assertEquals(main, store().resolveListOrMain(hash))
        val list = File(root, "$hash-list.webp").apply { writeBytes(byteArrayOf(2)) }
        assertEquals(list, store().resolveListOrMain(hash))
    }

    @Test
    fun `试穿图只落 MAIN 档并可重复导入复用`() {
        val source = "fake-tryon-result".toByteArray()
        val hash = store().importMainOnlyPhoto(source)
        assertEquals(PhotoHash.of(source), hash)
        assertEquals(listOf(PhotoTier.MAIN), encodedTiers)
        assertTrue(File(root, "$hash-main.webp").isFile)
        assertFalse(File(root, "$hash-list.webp").exists())
        assertFalse(File(root, "$hash-thumb.webp").exists())
        // 重复导入同图直接复用，不再编码。
        assertEquals(hash, store().importMainOnlyPhoto(source))
        assertEquals(listOf(PhotoTier.MAIN), encodedTiers)
    }

    @Test
    fun `导入复制三档进应用目录并按哈希命名`() {
        val source = "fake-jpeg-bytes".toByteArray()
        val result = store().importPhoto(source)

        assertEquals(PhotoHash.of(source), result.photoHash)
        assertNull(result.cutoutHash)
        assertFalse(result.deduplicated)
        assertEquals(PhotoTier.REQUIRED, encodedTiers)
        PhotoTier.REQUIRED.forEach { tier ->
            val file = result.files.getValue(tier)
            assertEquals("${result.photoHash}-${tier.suffix}.webp", file.name)
            assertEquals(root, file.parentFile)
            assertTrue(file.isFile && file.length() > 0)
        }
        assertEquals(result.files.values.sumOf { it.length() }, result.totalBytes)
        assertTrue(store().isStored(result.photoHash))
        // 临时文件不残留
        assertTrue(root.listFiles()!!.none { it.name.startsWith(".tmp-") })
    }

    @Test
    fun `同一张图重复导入不存两份不重新处理`() {
        val source = "same-photo".toByteArray()
        val first = store().importPhoto(source)
        encodedTiers.clear()

        val second = store().importPhoto(source)

        assertTrue(second.deduplicated)
        assertEquals(first.photoHash, second.photoHash)
        assertTrue(encodedTiers.isEmpty())
        assertEquals(3, root.listFiles()!!.size)
    }

    @Test
    fun `缺一档时只补缺的那档`() {
        val source = "partial-photo".toByteArray()
        val first = store().importPhoto(source)
        assertTrue(first.files.getValue(PhotoTier.LIST).delete())
        encodedTiers.clear()

        val repaired = store().importPhoto(source)

        assertFalse(repaired.deduplicated)
        assertEquals(listOf(PhotoTier.LIST), encodedTiers)
        assertTrue(store().isStored(first.photoHash))
    }

    @Test
    fun `不同照片哈希不同各存三档`() {
        val a = store().importPhoto("photo-a".toByteArray())
        val b = store().importPhoto("photo-b".toByteArray())
        assertTrue(a.photoHash != b.photoHash)
        assertEquals(6, root.listFiles()!!.size)
    }

    @Test
    fun `抠图单独一档透明预留没有就不存`() {
        val source = "photo".toByteArray()
        val cutout = "cutout-with-alpha".toByteArray()
        val result = store().importPhoto(source, cutout)

        assertEquals(PhotoHash.of(cutout), result.cutoutHash)
        assertEquals(
            listOf(PhotoTier.MAIN, PhotoTier.LIST, PhotoTier.THUMB, PhotoTier.CUTOUT),
            encodedTiers,
        )
        val cutoutFile = result.files.getValue(PhotoTier.CUTOUT)
        assertEquals("${result.cutoutHash}-cutout.webp", cutoutFile.name)
        assertTrue(cutoutFile.isFile)

        encodedTiers.clear()
        val again = store().importPhoto(source, cutout)
        assertTrue(again.deduplicated)
        assertTrue(encodedTiers.isEmpty())
    }

    @Test
    fun `空照片和空抠图拦下且不落文件`() {
        assertThrows(PhotoImportException.EmptySource::class.java) {
            store().importPhoto(ByteArray(0))
        }
        assertThrows(PhotoImportException.EmptySource::class.java) {
            store().importPhoto("photo".toByteArray(), ByteArray(0))
        }
        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `编码失败不留半套文件`() {
        val failing = TierEncoder { _, tier ->
            if (tier == PhotoTier.LIST) throw IllegalStateException("boom")
            "webp-${tier.suffix}".toByteArray()
        }
        val error = assertThrows(PhotoImportException.EncodeFailed::class.java) {
            store(failing).importPhoto("photo".toByteArray())
        }
        assertEquals(PhotoTier.LIST, error.tier)
        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `编码返回空字节按失败处理`() {
        val empty = TierEncoder { _, _ -> ByteArray(0) }
        assertThrows(PhotoImportException.EncodeFailed::class.java) {
            store(empty).importPhoto("photo".toByteArray())
        }
        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `存储不够停导入且不落文件`() {
        available = 1
        val error = assertThrows(PhotoImportException.StorageFull::class.java) {
            store().importPhoto("photo".toByteArray())
        }
        assertTrue(error.neededBytes > error.availableBytes)
        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `按哈希找文件和删除三档加抠图`() {
        val result = store().importPhoto("photo".toByteArray(), "cutout".toByteArray())
        assertEquals(
            result.files.getValue(PhotoTier.MAIN),
            store().resolve(result.photoHash, PhotoTier.MAIN),
        )
        assertEquals(4, store().deletePhoto(result.photoHash, result.cutoutHash, emptySet()))
        assertFalse(store().isStored(result.photoHash))
        assertEquals(0, store().deletePhoto(result.photoHash, result.cutoutHash, emptySet()))
        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `非法哈希挡住路径穿越`() {
        assertThrows(IllegalArgumentException::class.java) {
            store().resolve("../../etc/passwd", PhotoTier.MAIN)
        }
        assertThrows(IllegalArgumentException::class.java) {
            store().deletePhoto("../outside", referencedHashes = emptySet())
        }
    }

    @Test
    fun `读入原图分块且超上限立刻停`() {
        val bytes = "hello-photo".toByteArray()
        assertEquals(bytes.toList(), PhotoStore.readSourceBytes(ByteArrayInputStream(bytes)).toList())

        val oversized = object : java.io.InputStream() {
            private var remaining = PhotoStore.MAX_SOURCE_BYTES + 1
            override fun read(): Int = if (remaining-- > 0) 1 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0) return -1
                val n = minOf(len.toLong(), remaining).toInt()
                remaining -= n
                return n
            }
        }
        assertThrows(PhotoImportException.SourceTooLarge::class.java) {
            PhotoStore.readSourceBytes(oversized)
        }
    }

    @Test
    fun `并发导入同一张图三档完整不被回滚误删`() {
        val source = "same-photo".toByteArray()
        val slowEncoder = TierEncoder { bytes, tier ->
            Thread.sleep(20)
            "webp-${tier.suffix}-${bytes.size}".toByteArray()
        }
        val threads = (1..4).map {
            Thread { store(slowEncoder).importPhoto(source) }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertTrue(store().isStored(PhotoHash.of(source)))
    }

    @Test
    fun `共享照片删除时仍被引用的文件不删`() {
        val source = "shared-photo".toByteArray()
        val result = store().importPhoto(source)
        assertEquals(0, store().deletePhoto(result.photoHash, null, setOf(result.photoHash)))
        assertTrue(store().isStored(result.photoHash))
        assertEquals(3, store().deletePhoto(result.photoHash, null, emptySet()))
        assertFalse(store().isStored(result.photoHash))
    }
}
