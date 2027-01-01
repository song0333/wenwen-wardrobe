package com.wenwen.wardrobe.data.tryon

import com.wenwen.wardrobe.ui.tryon.TryOnManualQueue
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import java.io.File

/**
 * 试穿请求记录持久化（Issue #134）。
 *
 * 记录存在 App 私有目录 tryon-queue/requests.jsonl，一行一条 JSON，
 * 重启不丢。结果图复制进私有目录 tryon-results/，记录只存相对路径。
 *
 * 损坏策略：逐行解析，坏行跳过，其余记录照常读出，不崩溃；
 * 主文件整份读不出一条记录而备份 requests.jsonl.bak 还能读时，读备份。
 * 写入先写临时文件再改名替换，替换前把旧主文件复制成备份，
 * 写一半被杀不会把已有记录写坏。
 */
class TryOnQueueStore(private val filesDir: File) {

    private val queueDir: File get() = File(filesDir, QUEUE_DIR)
    private val queueFile: File get() = File(queueDir, QUEUE_FILE)
    private val backupFile: File get() = File(queueDir, "$QUEUE_FILE.bak")

    /** 结果图目录，导入时复制到这里。 */
    val resultsDir: File get() = File(filesDir, RESULTS_DIR)

    @Synchronized
    fun load(): List<TryOnRequest> {
        val main = parseFile(queueFile)
        if (main.isNotEmpty() || !backupFile.exists()) return main
        // 主文件一条都读不出（整份损坏或被截断）时退回备份，不丢已有记录。
        // 主文件合法为空（从没发过请求）时备份也不存在，上面已经返回。
        val backup = parseFile(backupFile)
        return if (backup.isNotEmpty()) backup else main
    }

    @Synchronized
    fun save(requests: List<TryOnRequest>) {
        queueDir.mkdirs()
        if (queueFile.exists() && parseFile(queueFile).isNotEmpty()) {
            queueFile.copyTo(backupFile, overwrite = true)
        }
        val tmp = File(queueDir, "$QUEUE_FILE.tmp")
        tmp.writeText(
            requests.joinToString("\n") { TryOnRequestJson.encode(it) } +
                if (requests.isEmpty()) "" else "\n",
            Charsets.UTF_8,
        )
        if (!tmp.renameTo(queueFile)) {
            // 个别文件系统改名不覆盖，先删旧文件再改名。
            queueFile.delete()
            check(tmp.renameTo(queueFile)) { "试穿请求记录保存失败" }
        }
    }

    /** 新增或更新一条记录，按 id 替换，其余记录原样保留。 */
    @Synchronized
    fun upsert(request: TryOnRequest): List<TryOnRequest> {
        val current = load().toMutableList()
        val index = current.indexOfFirst { it.id == request.id }
        if (index >= 0) current[index] = request else current.add(request)
        save(current)
        return current
    }

    private fun parseFile(file: File): List<TryOnRequest> {
        if (!file.exists()) return emptyList()
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            return emptyList()
        }
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { TryOnRequestJson.decodeOrNull(it) }
            .toList()
    }

    companion object {
        const val QUEUE_DIR: String = "tryon-queue"
        const val QUEUE_FILE: String = "requests.jsonl"
        const val RESULTS_DIR: String = "tryon-results"
    }
}

/**
 * 请求记录的一行 JSON 编解码。只处理本记录的扁平字段：
 * 字符串、整数、字符串数组和 null。解码失败返回 null，调用方跳过坏行。
 */
internal object TryOnRequestJson {

    fun encode(request: TryOnRequest): String = buildString {
        append('{')
        append("\"id\":").append(quote(request.id)).append(',')
        append("\"createdAtMillis\":").append(request.createdAtMillis).append(',')
        append("\"outfitId\":").append(quote(request.outfitId)).append(',')
        append("\"itemNames\":[")
        append(request.itemNames.joinToString(",") { quote(it) })
        append("],")
        append("\"itemIds\":[")
        append(request.itemIds.joinToString(",") { quote(it) })
        append("],")
        append("\"omittedSlotLabels\":[")
        append(request.omittedSlotLabels.joinToString(",") { quote(it) })
        append("],")
        append("\"status\":").append(quote(request.status.wireName)).append(',')
        append("\"resultPath\":").append(request.resultPath?.let { quote(it) } ?: "null").append(',')
        append("\"failureReason\":").append(request.failureReason?.let { quote(it) } ?: "null")
        append('}')
    }

    fun decodeOrNull(line: String): TryOnRequest? {
        return try {
            val fields = FlatJsonParser(line).parseObject()
            val id = fields["id"] as? String ?: return null
            if (!TryOnManualQueue.isValidRequestId(id)) return null
            val createdAt = (fields["createdAtMillis"] as? Number)?.toLong() ?: return null
            val outfitId = fields["outfitId"] as? String ?: return null
            val itemNames = (fields["itemNames"] as? List<*>)
                ?.map { it as? String ?: return null }
                ?: return null
            // 旧记录没有 itemIds（Issue #309 前），解码为空表不丢记录。
            val itemIds = (fields["itemIds"] as? List<*>)
                ?.map { it as? String ?: return null }
                ?: emptyList()
            // 旧记录没有 omittedSlotLabels（Issue #684 前），
            // 解码为空表不丢记录。
            val omittedSlotLabels =
                (fields["omittedSlotLabels"] as? List<*>)
                    ?.map { it as? String ?: return null }
                    ?: emptyList()
            val status = TryOnRequestStatus.fromWireName(
                fields["status"] as? String ?: return null,
            ) ?: return null
            TryOnRequest(
                id = id,
                createdAtMillis = createdAt,
                outfitId = outfitId,
                itemNames = itemNames,
                itemIds = itemIds,
                omittedSlotLabels = omittedSlotLabels,
                status = status,
                resultPath = fields["resultPath"] as? String,
                failureReason = fields["failureReason"] as? String,
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun quote(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}

/** 扁平 JSON 对象解析：值只认字符串、整数、字符串数组、null 和布尔。 */
private class FlatJsonParser(private val text: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        expect('{')
        val result = mutableMapOf<String, Any?>()
        skipWhitespace()
        if (consume('}')) return result
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            result[key] = parseValue()
            skipWhitespace()
            if (consume('}')) return result
            expect(',')
        }
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        return when (peek()) {
            '"' -> parseString()
            '[' -> parseStringArray()
            'n' -> {
                expectLiteral("null")
                null
            }
            't' -> {
                expectLiteral("true")
                true
            }
            'f' -> {
                expectLiteral("false")
                false
            }
            else -> parseNumber()
        }
    }

    private fun parseStringArray(): List<String> {
        expect('[')
        val result = mutableListOf<String>()
        skipWhitespace()
        if (consume(']')) return result
        while (true) {
            skipWhitespace()
            result.add(parseString())
            skipWhitespace()
            if (consume(']')) return result
            expect(',')
        }
    }

    private fun parseString(): String {
        expect('"')
        val builder = StringBuilder()
        while (pos < text.length) {
            val ch = text[pos++]
            when (ch) {
                '"' -> return builder.toString()
                '\\' -> {
                    if (pos >= text.length) fail()
                    when (val esc = text[pos++]) {
                        '"' -> builder.append('"')
                        '\\' -> builder.append('\\')
                        '/' -> builder.append('/')
                        'n' -> builder.append('\n')
                        'r' -> builder.append('\r')
                        't' -> builder.append('\t')
                        'b' -> builder.append('\b')
                        'f' -> builder.append('')
                        'u' -> {
                            if (pos + 4 > text.length) fail()
                            val hex = text.substring(pos, pos + 4)
                            pos += 4
                            builder.append(hex.toIntOrNull(16)?.toChar() ?: fail())
                        }
                        else -> fail()
                    }
                }
                else -> builder.append(ch)
            }
        }
        fail()
    }

    private fun parseNumber(): Long {
        val start = pos
        if (peek() == '-') pos++
        while (pos < text.length && text[pos].isDigit()) pos++
        if (start == pos) fail()
        return text.substring(start, pos).toLongOrNull() ?: fail()
    }

    private fun peek(): Char = if (pos < text.length) text[pos] else fail()

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    private fun consume(ch: Char): Boolean {
        if (pos < text.length && text[pos] == ch) {
            pos++
            return true
        }
        return false
    }

    private fun expect(ch: Char) {
        if (!consume(ch)) fail()
    }

    private fun expectLiteral(literal: String) {
        if (!text.startsWith(literal, pos)) fail()
        pos += literal.length
    }

    private fun fail(): Nothing = throw IllegalArgumentException("JSON 解析失败，位置 $pos")
}
