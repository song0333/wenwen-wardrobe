package com.wenwen.wardrobe.data.photo

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** 把原图字节按档位缩放并压成 WebP。真实现走 Android 解码，单测用假实现。 */
fun interface TierEncoder {
    fun encode(source: ByteArray, tier: PhotoTier): ByteArray
}

/** 导入失败分类，界面按分类显示日常话，不把技术报错直接给朋友看。 */
sealed class PhotoImportException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class EmptySource : PhotoImportException("这张照片是空的，换一张试试")

    class SourceTooLarge(val sizeBytes: Long) :
        PhotoImportException("这张照片太大了，先在相册里裁小一点再录入")

    class Undecodable(cause: Throwable? = null) :
        PhotoImportException("这张照片打不开，换一张试试", cause)

    class EncodeFailed(val tier: PhotoTier, cause: Throwable? = null) :
        PhotoImportException("照片处理失败，再试一次", cause)

    class StorageFull(val neededBytes: Long, val availableBytes: Long) :
        PhotoImportException("手机存储不够了，清出一点空间再继续录入")

    class IoFailed(cause: Throwable? = null) :
        PhotoImportException("照片没存上，再试一次", cause)

    /** 质检硬拦截（Issue #336）：解码失败或太小，识别前挡下，只能换图，重试同一张没用。 */
    class QualityRejected(
        message: String,
        val kind: PhotoQualityIssueKind? = null,
    ) : PhotoImportException(message)
}

/** 一次导入的结果。数据库存 photoHash 和 cutoutHash，文件按档位从哈希派生。 */
data class ImportedPhoto(
    val photoHash: String,
    val cutoutHash: String?,
    val files: Map<PhotoTier, File>,
    /** 三档已经都在，这次没有重新处理，直接复用已有文件。 */
    val deduplicated: Boolean,
    val totalBytes: Long,
)

/**
 * 照片文件仓库。录入时把原图复制压缩进应用目录，不只存相册路径。
 * 相册原图删掉或权限收回，已录入的衣服不受影响。
 *
 * 落盘顺序：先在内存里把缺的档位全部压好，再查存储够不够，最后逐档写临时文件改名。
 * 中途失败回滚这次新建的文件，不留半套三档。逐张调用，不整批驻留内存。
 */
class PhotoStore(
    private val rootDir: File,
    private val encoder: TierEncoder,
    private val availableBytes: () -> Long = { rootDir.usableSpace },
) {
    fun importPhoto(source: ByteArray, cutoutSource: ByteArray? = null): ImportedPhoto =
        synchronized(importLock) { importPhotoLocked(source, cutoutSource) }

    private fun importPhotoLocked(source: ByteArray, cutoutSource: ByteArray? = null): ImportedPhoto {
        val photoHash = hashOf(source)
        val cutoutHash = cutoutSource?.let { hashOf(it) }
        val wanted = PhotoTier.REQUIRED.map { it to photoHash } +
            listOfNotNull(cutoutHash?.let { PhotoTier.CUTOUT to it })
        val files = wanted.associate { (tier, hash) -> tier to File(rootDir, tier.fileName(hash)) }
        val missing = wanted.filter { (tier, _) -> !isComplete(files.getValue(tier)) }
        if (missing.isEmpty()) {
            return ImportedPhoto(photoHash, cutoutHash, files, deduplicated = true, totalOf(files))
        }

        ensureRoot()
        val encoded = missing.map { (tier, _) ->
            val bytes = if (tier == PhotoTier.CUTOUT) cutoutSource!! else source
            tier to encodeChecked(bytes, tier)
        }
        val needed = encoded.sumOf { it.second.size.toLong() }
        val available = availableBytes()
        if (available < needed) throw PhotoImportException.StorageFull(needed, available)

        val created = mutableListOf<File>()
        try {
            encoded.forEach { (tier, bytes) ->
                writeAtomically(files.getValue(tier), bytes)?.let { created += it }
            }
        } catch (e: PhotoImportException) {
            created.forEach { it.delete() }
            throw e
        }
        return ImportedPhoto(photoHash, cutoutHash, files, deduplicated = false, totalOf(files))
    }

    /**
     * 试穿结果图只落 MAIN 档并返回哈希（Issue #309）：试穿图解析、
     * 收藏封面回退与备份都只认 `<hash>-main.webp`，LIST/THUMB
     * 没有消费方，不多存。同一张图重复导入直接复用已有 MAIN。
     * 与三档导入共用串行锁和原子写，失败不留半成品。
     */
    fun importMainOnlyPhoto(source: ByteArray): String = synchronized(importLock) {
        val photoHash = hashOf(source)
        val target = File(rootDir, PhotoTier.MAIN.fileName(photoHash))
        if (isComplete(target)) return@synchronized photoHash
        ensureRoot()
        val encoded = encodeChecked(source, PhotoTier.MAIN)
        val available = availableBytes()
        if (available < encoded.size.toLong()) {
            throw PhotoImportException.StorageFull(encoded.size.toLong(), available)
        }
        writeAtomically(target, encoded)
        photoHash
    }

    /** 按哈希和档位找文件。哈希先校验，挡住路径穿越。 */
    fun resolve(hash: String, tier: PhotoTier): File = File(rootDir, tier.fileName(hash))

    /**
     * 列表展示找文件：优先 LIST 档；试穿图只存 MAIN 档（备份口径
     * `*-main.webp`），LIST 缺失时回退 MAIN，不让收藏封面变占位图
     * （Issue #167 终审）。两档都没有时返回 LIST 路径，解码失败走占位。
     */
    fun resolveListOrMain(hash: String): File {
        val list = resolve(hash, PhotoTier.LIST)
        return if (isComplete(list)) list else resolve(hash, PhotoTier.MAIN)
    }

    /** 三档都在且非空才算这张图存完整了。 */
    fun isStored(hash: String): Boolean =
        PhotoTier.REQUIRED.all { isComplete(resolve(hash, it)) }

    /**
     * 删掉这张图的三档和抠图，返回实际删掉的文件数。单品彻底删除时调用。
     * referencedHashes 是删除后仍被其他单品引用的全部哈希，共享文件不删。
     * 调用方须串行化引用更新与删除，避免集合过期。
     */
    fun deletePhoto(
        hash: String,
        cutoutHash: String? = null,
        referencedHashes: Set<String>,
    ): Int = synchronized(importLock) {
        val targets = PhotoTier.REQUIRED.map { resolve(hash, it) } +
            listOfNotNull(cutoutHash?.let { resolve(it, PhotoTier.CUTOUT) })
        targets.count {
            it.name.substringBefore('-') !in referencedHashes && it.isFile && it.delete()
        }
    }

    private fun hashOf(bytes: ByteArray): String {
        if (bytes.isEmpty()) throw PhotoImportException.EmptySource()
        if (bytes.size > MAX_SOURCE_BYTES) {
            throw PhotoImportException.SourceTooLarge(bytes.size.toLong())
        }
        return PhotoHash.of(bytes)
    }

    private fun encodeChecked(source: ByteArray, tier: PhotoTier): ByteArray {
        val bytes = try {
            encoder.encode(source, tier)
        } catch (e: PhotoImportException) {
            throw e
        } catch (e: Exception) {
            throw PhotoImportException.EncodeFailed(tier, e)
        }
        if (bytes.isEmpty()) throw PhotoImportException.EncodeFailed(tier)
        return bytes
    }

    private fun ensureRoot() {
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            throw PhotoImportException.IoFailed(IOException("建不了照片目录"))
        }
    }

    /** 先写临时文件再改名，进程中途被杀也不会留下写一半的档位文件。 */
    private fun writeAtomically(target: File, bytes: ByteArray): File? {
        val temp = File(rootDir, ".tmp-${target.name}-${System.nanoTime()}")
        try {
            temp.writeBytes(bytes)
            if (target.isFile && target.length() > 0) {
                temp.delete()
                return null
            }
            if (!temp.renameTo(target)) {
                throw PhotoImportException.IoFailed(IOException("照片文件改名失败"))
            }
            return target
        } catch (e: IOException) {
            throw PhotoImportException.IoFailed(e)
        } finally {
            if (temp.isFile) temp.delete()
        }
    }

    private fun isComplete(file: File): Boolean = file.isFile && file.length() > 0

    private fun totalOf(files: Map<PhotoTier, File>): Long =
        files.values.sumOf { if (it.isFile) it.length() else 0L }

    companion object {
        /** 导入事务串行锁：查缺档、写入、回滚必须整体串行，防并发同图回滚误删。 */
        private val importLock = Any()

        /** URI 读取也走同一把锁，防并发大图读取同时驻留内存。 */
        internal fun <T> withImportLock(block: () -> T): T = synchronized(importLock, block)

        /** 单张原图上限。手机原图几 MB，64MB 足够，挡住误选的超大文件撑爆内存。 */
        const val MAX_SOURCE_BYTES: Long = 64L * 1024 * 1024

        /** 分块读入原图，超上限立刻停，不先把整张读完。 */
        fun readSourceBytes(input: InputStream): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_SOURCE_BYTES) throw PhotoImportException.SourceTooLarge(total)
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }
}
