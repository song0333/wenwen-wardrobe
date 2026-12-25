package com.wenwen.wardrobe.data.packages

import java.io.File
import java.util.zip.Inflater
import java.util.zip.ZipFile
import org.json.JSONObject

/**
 * 统一包嗅探（Issue #566）：在任一入口的条目上限与形态校验之前，
 * 只看条目名与 manifest.json 字段认出包的种类，选错入口时给精确指引，
 * 不再让备份包在 Muse 标签包入口先报「文件太多」。
 *
 * 判定口径（强标记，任一侧命中且另一侧零命中才定性；两侧都命中是
 * 人造混合包，返回 UNKNOWN 交各入口原校验整包拒绝）：
 * - 备份包：manifest 含 backupFormatVersion，或有 data/items.json。
 * - Muse 标签包：manifest format 为 wenwen-muse-import，
 *   或 labels.json 与 signature.json 同时存在。
 * 嗅探只读中央目录与 manifest 一条，有界不解压照片；认不出返回
 * UNKNOWN，不抛错、不产生副作用，损坏包仍走原入口的精确报错。
 */
enum class WardrobePackageKind {
    MUSE_LABEL_PACKAGE,
    BACKUP_PACKAGE,
    UNKNOWN,
}

object PackageSniffer {
    /** manifest 读取上限：两个格式的 manifest 都远小于此，超限按认不出处理。 */
    private const val MAX_MANIFEST_BYTES = 1024 * 1024

    /** 中央目录最多扫这么多条目名，防人造超大目录拖慢嗅探。 */
    private const val MAX_NAMES_SCANNED = 20_000

    fun sniff(bytes: ByteArray): WardrobePackageKind = try {
        val central = readCentralDirectory(bytes) ?: return WardrobePackageKind.UNKNOWN
        val manifest = central.manifestEntry?.let { readManifestEntry(bytes, it) }
        classify(central.names, manifest)
    } catch (e: Exception) {
        WardrobePackageKind.UNKNOWN
    }

    fun sniff(file: File): WardrobePackageKind = try {
        ZipFile(file).use { zip ->
            val names = mutableSetOf<String>()
            val entries = zip.entries()
            var scanned = 0
            while (entries.hasMoreElements() && scanned < MAX_NAMES_SCANNED) {
                names += entries.nextElement().name
                scanned++
            }
            val manifestEntry = zip.getEntry("manifest.json")
            val manifest = manifestEntry?.let { entry ->
                if (entry.size < 0 || entry.size > MAX_MANIFEST_BYTES) {
                    null
                } else {
                    zip.getInputStream(entry).use { input ->
                        // 有界读：声明大小可造假，实际读超上限即弃。
                        val buffer = ByteArray(MAX_MANIFEST_BYTES + 1)
                        var read = 0
                        while (read < buffer.size) {
                            val n = input.read(buffer, read, buffer.size - read)
                            if (n < 0) break
                            read += n
                        }
                        if (read > MAX_MANIFEST_BYTES) {
                            null
                        } else {
                            parseManifest(buffer.copyOf(read))
                        }
                    }
                }
            }
            classify(names, manifest)
        }
    } catch (e: Exception) {
        WardrobePackageKind.UNKNOWN
    }

    /** 纯判定：条目名集合加 manifest 对象（可空），方便单测锁口径。 */
    fun classify(names: Set<String>, manifest: JSONObject?): WardrobePackageKind {
        val backupHit = manifest?.has("backupFormatVersion") == true ||
            "data/items.json" in names
        val museHit = manifest?.optString("format") == "wenwen-muse-import" ||
            ("labels.json" in names && "signature.json" in names)
        return when {
            backupHit && !museHit -> WardrobePackageKind.BACKUP_PACKAGE
            museHit && !backupHit -> WardrobePackageKind.MUSE_LABEL_PACKAGE
            else -> WardrobePackageKind.UNKNOWN
        }
    }

    private fun parseManifest(data: ByteArray): JSONObject? = try {
        JSONObject(String(data, Charsets.UTF_8))
    } catch (e: Exception) {
        null
    }

    private class CentralEntry(val name: String, val method: Int, val compressedSize: Long, val localOffset: Long)

    private class CentralDirectory(val names: Set<String>, val manifestEntry: CentralEntry?)

    /**
     * 手工解析中央目录（与 Muse 解析器同口径）：只取条目名与
     * manifest 的定位信息，不看条目总数上限，备份包三百多条目也认得出。
     */
    private fun readCentralDirectory(bytes: ByteArray): CentralDirectory? {
        if (bytes.size < 22) return null
        var eocd = -1
        val minPos = maxOf(0, bytes.size - 22 - 0xFFFF)
        for (pos in bytes.size - 22 downTo minPos) {
            if (u32(bytes, pos) == 0x06054b50L) {
                eocd = pos
                break
            }
        }
        if (eocd < 0) return null
        val count = u16(bytes, eocd + 10)
        var pos = u32(bytes, eocd + 16).toInt()
        if (pos < 0) return null
        val names = mutableSetOf<String>()
        var manifestEntry: CentralEntry? = null
        repeat(minOf(count, MAX_NAMES_SCANNED)) {
            if (pos + 46 > bytes.size || u32(bytes, pos) != 0x02014b50L) return null
            val method = u16(bytes, pos + 10)
            val compressedSize = u32(bytes, pos + 20)
            val nameLen = u16(bytes, pos + 28)
            val extraLen = u16(bytes, pos + 30)
            val commentLen = u16(bytes, pos + 32)
            val localOffset = u32(bytes, pos + 42)
            if (pos + 46 + nameLen > bytes.size) return null
            val name = String(bytes, pos + 46, nameLen, Charsets.UTF_8)
            names += name
            if (name == "manifest.json" && manifestEntry == null) {
                manifestEntry = CentralEntry(name, method, compressedSize, localOffset)
            }
            pos += 46 + nameLen + extraLen + commentLen
        }
        return CentralDirectory(names, manifestEntry)
    }

    /** 按中央目录定位读 manifest 一条：STORED 直读，DEFLATED 有界解压。 */
    private fun readManifestEntry(bytes: ByteArray, entry: CentralEntry): JSONObject? {
        val local = entry.localOffset.toInt()
        if (local < 0 || local + 30 > bytes.size || u32(bytes, local) != 0x04034b50L) return null
        val nameLen = u16(bytes, local + 26)
        val extraLen = u16(bytes, local + 28)
        val dataStart = local + 30 + nameLen + extraLen
        val compressed = entry.compressedSize
        if (dataStart < 0 || compressed < 0 || dataStart + compressed > bytes.size) return null
        val raw = bytes.copyOfRange(dataStart, (dataStart + compressed).toInt())
        val data = when (entry.method) {
            0 -> raw
            8 -> inflateCapped(raw) ?: return null
            else -> return null
        }
        if (data.size > MAX_MANIFEST_BYTES) return null
        return parseManifest(data)
    }

    private fun inflateCapped(raw: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(raw)
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = inflater.inflate(buffer)
                if (read == 0) break
                out.write(buffer, 0, read)
                if (out.size() > MAX_MANIFEST_BYTES) return null
            }
            out.toByteArray()
        } catch (e: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun u16(bytes: ByteArray, pos: Int): Int =
        (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)

    private fun u32(bytes: ByteArray, pos: Int): Long =
        (bytes[pos].toLong() and 0xFF) or
            ((bytes[pos + 1].toLong() and 0xFF) shl 8) or
            ((bytes[pos + 2].toLong() and 0xFF) shl 16) or
            ((bytes[pos + 3].toLong() and 0xFF) shl 24)
}
