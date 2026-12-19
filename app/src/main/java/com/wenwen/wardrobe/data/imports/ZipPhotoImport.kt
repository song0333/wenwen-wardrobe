package com.wenwen.wardrobe.data.imports

import com.wenwen.wardrobe.data.photo.PhotoHash
import com.wenwen.wardrobe.data.photo.PhotoImportException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.ZipInputStream

/**
 * 压缩包批量导入上限。按实际解压字节计数，不信任 zip 目录声明大小；
 * 单图、累计、条目数、导入件数四道上限防压缩炸弹与内存打爆。
 */
data class ZipImportLimits(
    val maxEntries: Int = 300,
    val maxEntryBytes: Long = 25L * 1024 * 1024,
    val maxTotalBytes: Long = 300L * 1024 * 1024,
    val maxImported: Int = 100,
)

/**
 * 一次压缩包导入汇总。成功口径是照片已落本地草稿（importPhoto 返回），
 * 后台识别另行进行；重复按原始字节 SHA-256 判定，同图不同元数据
 * 字节不同不判重，汇总文案如实说明。
 */
data class ZipImportSummary(
    val importedHashes: List<String> = emptyList(),
    val duplicates: Int = 0,
    val badImages: Int = 0,
    val skippedNonImage: Int = 0,
    val tooLarge: Int = 0,
    val truncated: Boolean = false,
    val fatalMessage: String? = null,
) {
    val importedCount: Int get() = importedHashes.size

    /** 给朋友看的一句汇总，数字口径与字段一致。 */
    fun message(): String {
        val counts = mutableListOf<String>()
        if (duplicates > 0) counts += "重复跳过 $duplicates 张"
        if (badImages > 0) counts += "坏图跳过 $badImages 张"
        if (tooLarge > 0) counts += "太大跳过 $tooLarge 张"
        if (skippedNonImage > 0) counts += "非图片跳过 $skippedNonImage 个"
        if (truncated) counts += "后面的没处理"
        return when {
            fatalMessage != null -> if (counts.isEmpty()) {
                fatalMessage
            } else {
                "$fatalMessage（${counts.joinToString("，")}）"
            }
            importedCount > 0 -> {
                val head = (listOf("导入 $importedCount 张") + counts)
                    .joinToString("，")
                "$head。照片已存本地草稿，后台演示识别中"
            }
            else -> (listOf("导入 0 张") + counts).joinToString("，")
        }
    }
}

/** 宿主侧致命失败（草稿落盘失败等）：中止整包，已确认草稿保留。 */
class ZipImportFatal(message: String) : Exception(message)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")

/**
 * 逐条目解压导入。条目名只用来判扩展名，永不生成落盘路径，
 * 穿越与绝对路径天然无效。坏图跳过不整包失败；存储不足、读写
 * 失败中止并保留已导入部分，汇总明示。
 *
 * @param knownHashes 已有单品与待确认草稿的照片哈希，去重口径同上。
 * @param importPhoto 落盘一张照片并返回哈希，抛 PhotoImportException 分类。
 */
suspend fun importZipPhotos(
    input: InputStream,
    knownHashes: Set<String>,
    limits: ZipImportLimits = ZipImportLimits(),
    importPhoto: suspend (ByteArray) -> String,
): ZipImportSummary {
    val pushback = PushbackInputStream(input, 4)
    val magic = ByteArray(4)
    val magicRead = readFully(pushback, magic)
    if (magicRead > 0) pushback.unread(magic, 0, magicRead)
    val isZip = magicRead >= 2 && magic[0] == 'P'.code.toByte() &&
        magic[1] == 'K'.code.toByte()
    if (!isZip) {
        return ZipImportSummary(
            fatalMessage = "这个文件不是压缩包，选 zip 文件再试",
        )
    }

    val imported = mutableListOf<String>()
    val seen = knownHashes.toMutableSet()
    var duplicates = 0
    var badImages = 0
    var skippedNonImage = 0
    var tooLarge = 0
    var truncated = false
    var fatalMessage: String? = null
    var entries = 0
    var totalBytes = 0L

    try {
        ZipInputStream(pushback).use { zip ->
            while (true) {
                val entry = try {
                    zip.nextEntry
                } catch (e: IOException) {
                    fatalMessage = "压缩包损坏，已导入 ${imported.size} 张，后面的没处理"
                    break
                } ?: break
                entries++
                if (entries > limits.maxEntries || imported.size >= limits.maxImported) {
                    truncated = true
                    break
                }
                val name = entry.name
                val baseName = name.substringAfterLast('/')
                if (entry.isDirectory || name.startsWith("__MACOSX/") ||
                    baseName.startsWith(".")
                ) {
                    if (!entry.isDirectory) skippedNonImage++
                    // 跳过条目也按实际解压字节计数排空，超累计预算整包截断，
                    // 不让 nextEntry 暗中排空绕过限额。
                    val drained = drainCapped(zip, limits.maxTotalBytes - totalBytes)
                    if (drained < 0) {
                        truncated = true
                        break
                    }
                    totalBytes += drained
                    continue
                }
                val extension = baseName.substringAfterLast('.', "")
                    .lowercase()
                if (extension !in IMAGE_EXTENSIONS) {
                    skippedNonImage++
                    val drained = drainCapped(zip, limits.maxTotalBytes - totalBytes)
                    if (drained < 0) {
                        truncated = true
                        break
                    }
                    totalBytes += drained
                    continue
                }
                // 按实际解压流限字节，超限只跳这一张，继续下一条目。
                val (bytes, entryRead) = readEntryCapped(zip, limits.maxEntryBytes)
                if (bytes == null) {
                    tooLarge++
                    // 超限条目已读与剩余字节都计数，超累计预算整包截断。
                    totalBytes += entryRead
                    val drained = drainCapped(zip, limits.maxTotalBytes - totalBytes)
                    if (drained < 0) {
                        truncated = true
                        break
                    }
                    totalBytes += drained
                    continue
                }
                totalBytes += bytes.size
                if (totalBytes > limits.maxTotalBytes) {
                    truncated = true
                    break
                }
                if (bytes.isEmpty()) {
                    badImages++
                    continue
                }
                val hash = PhotoHash.of(bytes)
                if (hash in seen) {
                    duplicates++
                    continue
                }
                try {
                    val savedHash = importPhoto(bytes)
                    seen += savedHash
                    imported += savedHash
                } catch (e: PhotoImportException.Undecodable) {
                    badImages++
                } catch (e: PhotoImportException.EmptySource) {
                    badImages++
                } catch (e: PhotoImportException.EncodeFailed) {
                    // 单张编码失败按坏图跳过，不中止整包。
                    badImages++
                } catch (e: PhotoImportException.SourceTooLarge) {
                    tooLarge++
                } catch (e: ZipImportFatal) {
                    fatalMessage = "${e.message}。已导入 ${imported.size} 张，后面的没处理"
                    break
                } catch (e: PhotoImportException) {
                    // 存储不足、读写失败：中止整包，已导入保留，不误记坏图。
                    fatalMessage = "${e.message}。已导入 ${imported.size} 张，后面的没处理"
                    break
                }
            }
        }
    } catch (e: IOException) {
        fatalMessage = "压缩包读取失败，已导入 ${imported.size} 张，后面的没处理"
    }

    if (imported.isEmpty() && fatalMessage == null && duplicates == 0 &&
        badImages == 0 && tooLarge == 0 && !truncated
    ) {
        fatalMessage = "压缩包里没有可导入的照片"
    }
    return ZipImportSummary(
        importedHashes = imported,
        duplicates = duplicates,
        badImages = badImages,
        skippedNonImage = skippedNonImage,
        tooLarge = tooLarge,
        truncated = truncated,
        fatalMessage = fatalMessage,
    )
}

private fun readFully(input: InputStream, buffer: ByteArray): Int {
    var offset = 0
    while (offset < buffer.size) {
        val read = input.read(buffer, offset, buffer.size - offset)
        if (read < 0) break
        offset += read
    }
    return offset
}

/**
 * 读一条目，实际字节超上限返回 null 与已读字节数，
 * 不整包驻留超限数据，累计口径不漏计超限块。
 */
private fun readEntryCapped(
    zip: ZipInputStream,
    maxBytes: Long,
): Pair<ByteArray?, Long> {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = zip.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null to total
        out.write(buffer, 0, read)
    }
    return out.toByteArray() to total
}

/** 排空当前条目并计数，实际字节超预算返回 -1，调用方整包截断不再读。 */
private fun drainCapped(zip: ZipInputStream, budget: Long): Long {
    if (budget < 0) return -1
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = zip.read(buffer)
        if (read < 0) break
        total += read
        if (total > budget) return -1
    }
    return total
}
