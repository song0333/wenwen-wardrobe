package com.wenwen.wardrobe.data.imports.muse

import com.wenwen.wardrobe.data.packages.PackageSniffer
import com.wenwen.wardrobe.data.packages.WardrobePackageKind
import com.wenwen.wardrobe.domain.model.BagShape
import com.wenwen.wardrobe.domain.model.BagSize
import com.wenwen.wardrobe.domain.model.BottomShape
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Closure
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentDetail
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.GarmentTrait
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.LayerRole
import com.wenwen.wardrobe.domain.model.Lightness
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.Neckline
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.PatternIntensity
import com.wenwen.wardrobe.domain.model.Prominence
import com.wenwen.wardrobe.domain.model.Saturation
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.SecondaryColor
import com.wenwen.wardrobe.domain.model.Sheerness
import com.wenwen.wardrobe.domain.model.ShoeShape
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.SleeveShape
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.TempRange
import com.wenwen.wardrobe.domain.model.TemperatureTone
import com.wenwen.wardrobe.domain.model.Texture
import com.wenwen.wardrobe.domain.model.Thickness
import com.wenwen.wardrobe.domain.model.Waistline
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.UUID
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Muse 结果包解析与安全校验（Issue #219，契约 docs/MUSE-IMPORT-SPEC.md）。
 *
 * 只读解析：不写库、不落照片。包级校验任一项不过整包拒绝且零副作用，
 * 不做部分成功。签名只验完整性与来源标记，不证标签正确、不证签发方身份。
 * 限额按实际解压字节算，不信任 ZIP 目录声明大小。
 */

enum class MusePackageFailure {
    NOT_A_PACKAGE,
    /** 选错入口：这是备份包（Issue #566），文案指引去备份恢复入口。 */
    WRONG_PACKAGE,
    UNSAFE_ENTRY,
    LIMIT_EXCEEDED,
    MISSING_ENTRY,
    INVALID_MANIFEST,
    VERSION_TOO_NEW,
    INVALID_LABELS,
    UNKNOWN_ENUM,
    CONFIDENCE_OUT_OF_RANGE,
    CHECKSUM_MISMATCH,
    SIGNATURE_MISMATCH,
    PHOTO_MISMATCH,
}

/** 包内一件的一张角度图（Issue #271）。封面恰好一张，排序同件不重复。 */
data class MusePackagePhoto(
    val entry: String,
    val bytes: ByteArray,
    val sha256: String,
    val sortOrder: Int,
    val isCover: Boolean,
    val caption: String? = null,
    val kind: PhotoKind = PhotoKind.UNKNOWN,
) {
    override fun equals(other: Any?): Boolean =
        other is MusePackagePhoto && entry == other.entry && sha256 == other.sha256

    override fun hashCode(): Int = 31 * entry.hashCode() + sha256.hashCode()
}

data class MusePackageItem(
    val id: String,
    /** 封面图条目。v1 单图与 v2 多图都指向封面，旧调用方口径不变。 */
    val photoEntry: String,
    val photoBytes: ByteArray,
    val photoSha256: String,
    /** 全部角度图按 sortOrder 排序，含封面（Issue #271）。 */
    val photos: List<MusePackagePhoto>,
    val name: String,
    val category: Category,
    val seasons: Set<Season>,
    val params: ItemTagParams,
    /** 含身份层三键与已填参数字段；缺省置信度已按契约补 0.5。 */
    val confidence: Map<String, Double>,
    val ignoredUnknownParamFields: Int,
) {
    override fun equals(other: Any?): Boolean =
        other is MusePackageItem && id == other.id && photoSha256 == other.photoSha256

    override fun hashCode(): Int = 31 * id.hashCode() + photoSha256.hashCode()
}

data class MusePackage(
    /** 来源标记，固定 muse；只标来源，不代表可信签发方。 */
    val source: String,
    val packageId: String,
    /** 包内容身份：signature.json 的 checksumsSha256，已校验与 checksums.json 原始字节一致。 */
    val checksumsSha256: String,
    val createdAt: String,
    val producerVersion: String,
    val modelVersion: String?,
    val promptVersion: String?,
    val items: List<MusePackageItem>,
    val ignoredUnknownParamFields: Int,
    /** 包格式版本 1 或 2（Issue #271）。 */
    val formatVersion: Int = 1,
) {
    val photoCount: Int get() = items.sumOf { it.photos.size }
}

sealed interface MusePackageResult {
    data class Success(val pkg: MusePackage) : MusePackageResult
    data class Failure(val reason: MusePackageFailure, val message: String) : MusePackageResult
}

object MusePackageLimits {
    const val MAX_ITEMS = 100
    /** 每件最多角度图数（Issue #271）。 */
    const val MAX_PHOTOS_PER_ITEM = 9
    /** 全包照片总数上限（Issue #271）。 */
    const val MAX_TOTAL_PHOTOS = 300
    /** 条目上限：300 张照片加 4 个 JSON（Issue #271，v1 实际仍受件数约束）。 */
    const val MAX_ENTRIES = 304
    const val MAX_PHOTO_BYTES = 25L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 300L * 1024 * 1024
    const val MAX_JSON_BYTES = 2L * 1024 * 1024
}

private class Reject(val reason: MusePackageFailure, message: String) : Exception(message)

private fun reject(reason: MusePackageFailure, message: String): Nothing =
    throw Reject(reason, message)

private val JSON_ENTRIES = listOf("manifest.json", "labels.json", "checksums.json", "signature.json")
private val PHOTO_ENTRY_REGEX = Regex("""photos/([A-Za-z0-9_-]{1,80})\.(jpg|jpeg|png|webp|heic|heif)""")
private val ID_REGEX = Regex("""[A-Za-z0-9_-]{1,64}""")
private val SHA256_REGEX = Regex("""[0-9a-f]{64}""")
private val PACKAGE_SEASONS = setOf(Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER)

/** 质量层与退役字段：出现在 params 里按未知字段忽略，不入库。 */
private val IGNORED_PARAM_FIELDS = setOf(
    "confidence", "uncertainFields", "source", "modelVersion", "promptVersion",
    "photoHash", "lastRecognizedAt", "lastUserEditedAt",
)

object MusePackageParser {
    fun parse(bytes: ByteArray): MusePackageResult = try {
        MusePackageResult.Success(Parser(bytes).parse())
    } catch (e: Reject) {
        MusePackageResult.Failure(e.reason, e.message ?: "结果包校验失败")
    } catch (e: Exception) {
        MusePackageResult.Failure(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
    }
}

fun parseMusePackage(bytes: ByteArray): MusePackageResult = MusePackageParser.parse(bytes)

private class Parser(private val bytes: ByteArray) {

    fun parse(): MusePackage {
        // 统一包嗅探在条目上限之前（Issue #566）：备份包三百多条目
        // 先认出来指引去恢复入口，不再先报「文件太多」。
        if (PackageSniffer.sniff(bytes) == WardrobePackageKind.BACKUP_PACKAGE) {
            reject(
                MusePackageFailure.WRONG_PACKAGE,
                "这是备份包，不是 Muse 标签包。去「设置 → 备份与恢复 → 从备份恢复」选它，就能恢复。",
            )
        }
        val central = readCentralDirectory()
        val entries = readEntries(central)
        val manifest = parseManifest(jsonObject(entries, "manifest.json"))
        val labels = jsonObject(entries, "labels.json")
        val items = parseItems(labels, entries, manifest)
        verifyChecksums(jsonObject(entries, "checksums.json"), entries)
        verifySignature(jsonObject(entries, "signature.json"), entries, manifest)
        return MusePackage(
            source = "muse",
            packageId = manifest.packageId,
            checksumsSha256 = sha256Hex(entries.getValue("checksums.json")),
            createdAt = manifest.createdAt,
            producerVersion = manifest.producerVersion,
            modelVersion = manifest.modelVersion,
            promptVersion = manifest.promptVersion,
            items = items,
            ignoredUnknownParamFields = items.sumOf { it.ignoredUnknownParamFields },
            formatVersion = manifest.formatVersion,
        )
    }

    private data class Manifest(
        val formatVersion: Int,
        val packageId: String,
        val createdAt: String,
        val producerVersion: String,
        val itemCount: Int,
        val modelVersion: String?,
        val promptVersion: String?,
    )

    // ---- ZIP 形态 ----

    /**
     * 手工解析中央目录：条目数、重名、符号链接（unix mode 高位）。
     * ZipInputStream 拿不到 external attributes，符号链接只能在这里查。
     */
    private fun readCentralDirectory(): List<String> {
        if (bytes.size < 22) reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
        var eocd = -1
        val minPos = maxOf(0, bytes.size - 22 - 0xFFFF)
        for (pos in bytes.size - 22 downTo minPos) {
            if (u32(pos) == 0x06054b50L) {
                eocd = pos
                break
            }
        }
        if (eocd < 0) reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
        val count = u16(eocd + 10)
        if (count > MusePackageLimits.MAX_ENTRIES) {
            reject(MusePackageFailure.LIMIT_EXCEEDED, "包内文件太多，最多 ${MusePackageLimits.MAX_ENTRIES} 个")
        }
        var pos = u32(eocd + 16).toInt()
        val names = mutableListOf<String>()
        repeat(count) {
            if (pos + 46 > bytes.size || u32(pos) != 0x02014b50L) {
                reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
            }
            val nameLen = u16(pos + 28)
            val extraLen = u16(pos + 30)
            val commentLen = u16(pos + 32)
            val externalAttrs = u32(pos + 38)
            val unixMode = (externalAttrs ushr 16) and 0xFFFF
            if (unixMode and 0xF000 == 0xA000L) {
                reject(MusePackageFailure.UNSAFE_ENTRY, "包里有不安全的文件条目")
            }
            if (pos + 46 + nameLen > bytes.size) {
                reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
            }
            names += String(bytes, pos + 46, nameLen, Charsets.UTF_8)
            pos += 46 + nameLen + extraLen + commentLen
        }
        if (names.distinct().size != names.size) {
            reject(MusePackageFailure.UNSAFE_ENTRY, "包里有重名文件")
        }
        return names
    }

    private fun u16(pos: Int): Int =
        (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)

    private fun u32(pos: Int): Long =
        (bytes[pos].toLong() and 0xFF) or
            ((bytes[pos + 1].toLong() and 0xFF) shl 8) or
            ((bytes[pos + 2].toLong() and 0xFF) shl 16) or
            ((bytes[pos + 3].toLong() and 0xFF) shl 24)

    private fun readEntries(centralNames: List<String>): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    validateEntryName(name)
                    if (entries.containsKey(name)) {
                        reject(MusePackageFailure.UNSAFE_ENTRY, "包里有重名文件")
                    }
                    val cap = if (name in JSON_ENTRIES) {
                        MusePackageLimits.MAX_JSON_BYTES
                    } else {
                        MusePackageLimits.MAX_PHOTO_BYTES
                    }
                    val data = readCapped(zip, cap)
                    total += data.size
                    if (total > MusePackageLimits.MAX_TOTAL_BYTES) {
                        reject(MusePackageFailure.LIMIT_EXCEEDED, "包解压后太大")
                    }
                    entries[name] = data
                    zip.closeEntry()
                }
            }
        } catch (e: Reject) {
            throw e
        } catch (e: Exception) {
            reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
        }
        if (entries.keys != centralNames.toSet()) {
            reject(MusePackageFailure.NOT_A_PACKAGE, "文件不是完整的结果包")
        }
        JSON_ENTRIES.forEach { required ->
            if (required !in entries) {
                reject(MusePackageFailure.MISSING_ENTRY, "包里缺少 $required")
            }
        }
        return entries
    }

    private fun validateEntryName(name: String) {
        if (name in JSON_ENTRIES) return
        if (PHOTO_ENTRY_REGEX.matches(name)) return
        reject(MusePackageFailure.UNSAFE_ENTRY, "包里有不认识的文件：$name")
    }

    private fun readCapped(zip: ZipInputStream, cap: Long): ByteArray {
        val buffer = ByteArray(64 * 1024)
        val out = java.io.ByteArrayOutputStream()
        var readTotal = 0L
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            readTotal += read
            if (readTotal > cap) {
                reject(MusePackageFailure.LIMIT_EXCEEDED, "包里有文件超过大小上限")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    // ---- JSON 严格读取 ----


    /** JSONObject 会静默覆盖重复键，词法层先扫一遍拒绝同对象重复键。 */
    private fun rejectDuplicateJsonKeys(text: String, name: String) {
        val stack = mutableListOf<MutableSet<String>?>()
        var i = 0
        fun readString(): String {
            val sb = StringBuilder()
            i++ // opening quote
            while (i < text.length) {
                val c = text[i]
                when {
                    c == '\\' && i + 1 < text.length -> {
                        val esc = text[i + 1]
                        if (esc == 'u' && i + 5 < text.length) {
                            sb.append(text.substring(i + 2, i + 6).toIntOrNull(16)?.toChar() ?: '?')
                            i += 6
                        } else {
                            sb.append(
                                when (esc) {
                                    'b' -> '\b'
                                    'f' -> '\u000C'
                                    'n' -> '\n'
                                    'r' -> '\r'
                                    't' -> '\t'
                                    else -> esc
                                },
                            )
                            i += 2
                        }
                    }
                    c == '"' -> {
                        i++
                        return sb.toString()
                    }
                    else -> {
                        sb.append(c)
                        i++
                    }
                }
            }
            return sb.toString()
        }
        while (i < text.length) {
            when (text[i]) {
                '{' -> { stack.add(mutableSetOf()); i++ }
                '[' -> { stack.add(null); i++ }
                '}', ']' -> { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex); i++ }
                '"' -> {
                    val value = readString()
                    var j = i
                    while (j < text.length && text[j].isWhitespace()) j++
                    val top = stack.lastOrNull()
                    if (top != null && j < text.length && text[j] == ':') {
                        if (!top.add(value)) {
                            reject(MusePackageFailure.NOT_A_PACKAGE, "$name 有重复字段：$value")
                        }
                    }
                }
                else -> i++
            }
        }
    }

    private fun jsonObject(entries: Map<String, ByteArray>, name: String): JSONObject = try {
        val text = String(entries.getValue(name), Charsets.UTF_8)
        rejectDuplicateJsonKeys(text, name)
        JSONObject(text)
    } catch (e: JSONException) {
        reject(MusePackageFailure.NOT_A_PACKAGE, "$name 不是合法 JSON")
    }

    private fun JSONObject.reqString(key: String, reason: MusePackageFailure): String {
        val value = opt(key)
        if (value !is String || value.isBlank()) reject(reason, "字段 $key 不合法")
        return value
    }

    private fun JSONObject.optStringOrNull(key: String, reason: MusePackageFailure): String? {
        if (!has(key)) return null
        if (isNull(key)) reject(reason, "字段 $key 不能为 null")
        val value = opt(key)
        if (value !is String) reject(reason, "字段 $key 不合法")
        return value
    }

    private fun JSONObject.reqInt(key: String, reason: MusePackageFailure): Int {
        val value = opt(key)
        val number = when (value) {
            is Int -> value.toLong()
            is Long -> value
            else -> reject(reason, "字段 $key 不合法")
        }
        if (number < Int.MIN_VALUE || number > Int.MAX_VALUE) reject(reason, "字段 $key 不合法")
        return number.toInt()
    }

    private fun parseIsoTime(value: String, reason: MusePackageFailure) {
        try {
            OffsetDateTime.parse(value)
        } catch (e: DateTimeParseException) {
            reject(reason, "时间格式不合法")
        }
    }

    // ---- manifest ----

    private fun parseManifest(json: JSONObject): Manifest {
        val reason = MusePackageFailure.INVALID_MANIFEST
        if (json.reqString("format", reason) != "wenwen-muse-import") {
            reject(reason, "这不是 Muse 结果包")
        }
        val formatVersion = json.reqInt("formatVersion", reason)
        if (formatVersion > 2) {
            reject(MusePackageFailure.VERSION_TOO_NEW, "结果包版本太新，请先升级 App")
        }
        if (formatVersion < 1) reject(reason, "结果包版本不合法")
        val tagSchemaVersion = json.reqInt("tagSchemaVersion", reason)
        if (tagSchemaVersion > 1) {
            reject(MusePackageFailure.VERSION_TOO_NEW, "标签版本太新，请先升级 App")
        }
        if (tagSchemaVersion < 1) reject(reason, "标签版本不合法")
        val packageId = json.reqString("packageId", reason)
        try {
            UUID.fromString(packageId)
        } catch (e: IllegalArgumentException) {
            reject(reason, "包编号不合法")
        }
        val createdAt = json.reqString("createdAt", reason)
        parseIsoTime(createdAt, reason)
        val producer = json.optJSONObject("producer") ?: reject(reason, "缺少产包信息")
        if (producer.reqString("name", reason) != "muse") reject(reason, "产包来源不合法")
        val producerVersion = producer.reqString("version", reason)
        val itemCount = json.reqInt("itemCount", reason)
        if (itemCount !in 1..MusePackageLimits.MAX_ITEMS) {
            reject(MusePackageFailure.LIMIT_EXCEEDED, "单品数量应在 1 到 ${MusePackageLimits.MAX_ITEMS} 件")
        }
        return Manifest(
            formatVersion = formatVersion,
            packageId = packageId,
            createdAt = createdAt,
            producerVersion = producerVersion,
            itemCount = itemCount,
            modelVersion = json.optStringOrNull("modelVersion", reason),
            promptVersion = json.optStringOrNull("promptVersion", reason),
        )
    }

    // ---- labels ----

    private fun parseItems(
        labels: JSONObject,
        entries: Map<String, ByteArray>,
        manifest: Manifest,
    ): List<MusePackageItem> {
        val reason = MusePackageFailure.INVALID_LABELS
        val array = labels.optJSONArray("items") ?: reject(reason, "缺少标签列表")
        if (array.length() != manifest.itemCount) {
            reject(reason, "标签数量和包说明对不上")
        }
        val photoEntries = entries.keys.filter { it.startsWith("photos/") }.toSet()
        if (photoEntries.size > MusePackageLimits.MAX_TOTAL_PHOTOS) {
            reject(
                MusePackageFailure.LIMIT_EXCEEDED,
                "照片太多，最多 ${MusePackageLimits.MAX_TOTAL_PHOTOS} 张",
            )
        }
        if (manifest.formatVersion == 1 && photoEntries.size != manifest.itemCount) {
            reject(MusePackageFailure.PHOTO_MISMATCH, "照片数量和包说明对不上")
        }
        val seenIds = mutableSetOf<String>()
        val seenPhotos = mutableSetOf<String>()
        val items = mutableListOf<MusePackageItem>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: reject(reason, "第 ${index + 1} 件标签不合法")
            items += parseItem(item, entries, photoEntries, seenIds, seenPhotos, manifest)
        }
        if (seenPhotos != photoEntries) {
            reject(MusePackageFailure.PHOTO_MISMATCH, "有照片没有对应的标签")
        }
        return items
    }

    /**
     * 一件的照片组（Issue #271）：v1 单 photo 转一张封面；v2 photos 数组
     * 1 到 9 张、恰好一张封面、排序不重复、同件哈希不重复。
     * 任一项不过整包拒绝，不猜封面、不截断。
     */
    private fun parseItemPhotos(
        json: JSONObject,
        id: String,
        entries: Map<String, ByteArray>,
        photoEntries: Set<String>,
        seenPhotos: MutableSet<String>,
        manifest: Manifest,
    ): List<MusePackagePhoto> {
        val reason = MusePackageFailure.INVALID_LABELS
        if (manifest.formatVersion == 1) {
            if (json.has("photos")) reject(reason, "旧版结果包不能带多图字段")
            val photo = json.reqString("photo", reason)
            val match = PHOTO_ENTRY_REGEX.matchEntire(photo)
                ?: reject(MusePackageFailure.PHOTO_MISMATCH, "照片路径不合法")
            if (match.groupValues[1] != id || photo !in photoEntries) {
                reject(MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上")
            }
            if (!seenPhotos.add(photo)) {
                reject(MusePackageFailure.PHOTO_MISMATCH, "照片被重复引用")
            }
            val bytes = entries.getValue(photo)
            verifyPhotoMagic(photo, match.groupValues[2], bytes)
            return listOf(
                MusePackagePhoto(
                    entry = photo, bytes = bytes, sha256 = sha256Hex(bytes),
                    sortOrder = 0, isCover = true,
                ),
            )
        }
        if (json.has("photo")) reject(reason, "新版结果包请用多图字段，不要再写单图字段")
        val array = json.optJSONArray("photos")
            ?: reject(reason, "缺少照片列表")
        if (array.length() !in 1..MusePackageLimits.MAX_PHOTOS_PER_ITEM) {
            reject(
                MusePackageFailure.LIMIT_EXCEEDED,
                "每件照片应在 1 到 ${MusePackageLimits.MAX_PHOTOS_PER_ITEM} 张",
            )
        }
        val allowedKeys = setOf("file", "sortOrder", "isCover", "caption", "kind")
        val photos = mutableListOf<MusePackagePhoto>()
        val seenSortOrders = mutableSetOf<Int>()
        val seenHashes = mutableSetOf<String>()
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index)
                ?: reject(reason, "第 ${index + 1} 张照片不合法")
            if (obj.keys().asSequence().toSet() - allowedKeys != emptySet<String>()) {
                reject(reason, "照片字段不认识")
            }
            val file = obj.reqString("file", reason)
            val match = PHOTO_ENTRY_REGEX.matchEntire(file)
                ?: reject(MusePackageFailure.PHOTO_MISMATCH, "照片路径不合法")
            // v2 文件名固定 photos/<id>-NN.<ext>，NN 两位数字，件与图一一对应。
            val stem = match.groupValues[1]
            val suffix = stem.removePrefix("$id-")
            if (!stem.startsWith("$id-") || suffix.length != 2 ||
                suffix.any { !it.isDigit() } || file !in photoEntries
            ) {
                reject(MusePackageFailure.PHOTO_MISMATCH, "照片和标签对不上")
            }
            if (!seenPhotos.add(file)) {
                reject(MusePackageFailure.PHOTO_MISMATCH, "照片被重复引用")
            }
            if (!obj.has("sortOrder") || obj.isNull("sortOrder")) {
                reject(reason, "照片缺少排序")
            }
            val sortOrder = obj.reqInt("sortOrder", reason)
            if (sortOrder !in 0..9999) reject(reason, "照片排序不合法")
            if (!seenSortOrders.add(sortOrder)) reject(reason, "照片排序不能重复")
            val isCover = obj.opt("isCover")
            if (isCover !is Boolean) reject(reason, "照片缺少封面标记")
            val caption = if (!obj.has("caption")) {
                null
            } else {
                if (obj.isNull("caption")) reject(reason, "角度说明不能为 null")
                val value = obj.opt("caption")
                if (value !is String || value.isBlank() || value.length > 30) {
                    reject(reason, "角度说明最长 30 字")
                }
                value
            }
            val kind = if (!obj.has("kind")) {
                PhotoKind.UNKNOWN
            } else {
                if (obj.isNull("kind")) reject(reason, "照片种类不能为 null")
                val value = obj.opt("kind")
                if (value !is String) reject(reason, "照片种类不合法")
                enumValue<PhotoKind>(value)
            }
            val bytes = entries.getValue(file)
            verifyPhotoMagic(file, match.groupValues[2], bytes)
            val sha = sha256Hex(bytes)
            if (!seenHashes.add(sha)) {
                reject(MusePackageFailure.PHOTO_MISMATCH, "同一件有重复照片")
            }
            photos += MusePackagePhoto(
                entry = file, bytes = bytes, sha256 = sha,
                sortOrder = sortOrder, isCover = isCover,
                caption = caption, kind = kind,
            )
        }
        if (photos.count { it.isCover } != 1) {
            reject(reason, "每件要恰好有一张封面图")
        }
        return photos.sortedBy { it.sortOrder }
    }

    private fun parseItem(
        json: JSONObject,
        entries: Map<String, ByteArray>,
        photoEntries: Set<String>,
        seenIds: MutableSet<String>,
        seenPhotos: MutableSet<String>,
        manifest: Manifest,
    ): MusePackageItem {
        val reason = MusePackageFailure.INVALID_LABELS
        val id = json.reqString("id", reason)
        if (!ID_REGEX.matches(id)) reject(reason, "单品编号不合法")
        if (!seenIds.add(id)) reject(reason, "单品编号重复：$id")
        val photos = parseItemPhotos(json, id, entries, photoEntries, seenPhotos, manifest)
        val cover = photos.first { it.isCover }

        val name = json.reqString("name", reason)
        if (name.length > 30) reject(reason, "名称最长 30 字")
        val category = enumValue<Category>(json.reqString("category", reason))
        val seasons = parseSeasons(json)

        val paramsJson = when {
            !json.has("params") -> JSONObject()
            json.isNull("params") -> reject(reason, "参数不能为 null")
            else -> json.optJSONObject("params") ?: reject(reason, "参数不合法")
        }
        val (params, ignored) = parseParams(paramsJson, category)
        val confidence = parseConfidence(json, paramsJson)
        val filledParams = params.copy(
            confidence = confidence,
            source = confidence.keys.associateWith { ParamSource.MODEL },
        )
        try {
            filledParams.validate()
        } catch (e: IllegalArgumentException) {
            reject(reason, e.message ?: "参数不合法")
        }
        return MusePackageItem(
            id = id,
            photoEntry = cover.entry,
            photoBytes = cover.bytes,
            photoSha256 = cover.sha256,
            photos = photos,
            name = name,
            category = category,
            seasons = seasons,
            params = filledParams,
            confidence = confidence,
            ignoredUnknownParamFields = ignored,
        )
    }

    private fun parseSeasons(json: JSONObject): Set<Season> {
        val reason = MusePackageFailure.INVALID_LABELS
        val array = json.optJSONArray("seasons") ?: reject(reason, "缺少季节")
        if (array.length() !in 1..4) reject(reason, "季节应在 1 到 4 个")
        val seasons = linkedSetOf<Season>()
        for (index in 0 until array.length()) {
            val value = array.opt(index)
            if (value !is String) reject(reason, "季节不合法")
            val season = enumValue<Season>(value)
            if (season !in PACKAGE_SEASONS) {
                reject(MusePackageFailure.UNKNOWN_ENUM, "季节只收春夏秋冬四类")
            }
            if (!seasons.add(season)) reject(reason, "季节不能重复")
        }
        return seasons
    }

    private inline fun <reified T : Enum<T>> enumValue(value: String): T =
        enumValues<T>().firstOrNull { it.name == value }
            ?: reject(MusePackageFailure.UNKNOWN_ENUM, "不认识的标签值：$value")

    private fun verifyPhotoMagic(entry: String, ext: String, bytes: ByteArray) {
        fun startsWith(vararg prefix: Int): Boolean =
            bytes.size >= prefix.size && prefix.indices.all { (bytes[it].toInt() and 0xFF) == prefix[it] }
        val ok = when (ext) {
            "jpg", "jpeg" -> startsWith(0xFF, 0xD8, 0xFF)
            "png" -> startsWith(0x89, 0x50, 0x4E, 0x47)
            "webp" -> bytes.size >= 12 &&
                String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
            "heic", "heif" -> bytes.size >= 12 &&
                String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" &&
                String(bytes, 8, 4, Charsets.US_ASCII) in
                setOf("heic", "heix", "hevc", "hevx", "mif1", "mif2", "heim", "heis")
            else -> false
        }
        if (!ok) reject(MusePackageFailure.PHOTO_MISMATCH, "照片文件损坏或格式对不上：$entry")
    }

    // ---- params ----

    private fun parseParams(json: JSONObject, category: Category): Pair<ItemTagParams, Int> {
        var ignored = 0
        val keys = json.keys().asSequence().toList()
        keys.forEach { key ->
            if (key !in TagParamField.PARAM_FIELDS || key in IGNORED_PARAM_FIELDS) ignored++
            if (key in TagParamField.PARAM_FIELDS && json.isNull(key)) {
                reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不能为 null")
            }
        }

        fun <T : Enum<T>> single(key: String, values: Array<T>): T? {
            if (!json.has(key)) return null
            val value = json.opt(key)
            if (value !is String) reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不合法")
            return values.firstOrNull { it.name == value }
                ?: reject(MusePackageFailure.UNKNOWN_ENUM, "不认识的标签值：$value")
        }

        fun <T : Enum<T>> list(key: String, values: Array<T>, max: Int = Int.MAX_VALUE): List<T> {
            if (!json.has(key)) return emptyList()
            val array = json.optJSONArray(key)
                ?: reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不合法")
            if (array.length() > max) {
                reject(MusePackageFailure.INVALID_LABELS, "参数 $key 超过上限")
            }
            val result = mutableListOf<T>()
            for (index in 0 until array.length()) {
                val value = array.opt(index)
                if (value !is String) reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不合法")
                val parsed = values.firstOrNull { it.name == value }
                    ?: reject(MusePackageFailure.UNKNOWN_ENUM, "不认识的标签值：$value")
                if (parsed in result) reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不能重复")
                result += parsed
            }
            return result
        }

        fun intInRange(key: String, range: IntRange): Int? {
            if (!json.has(key)) return null
            val value = json.reqInt(key, MusePackageFailure.INVALID_LABELS)
            if (value !in range) reject(MusePackageFailure.INVALID_LABELS, "参数 $key 超出范围")
            return value
        }

        fun triState(key: String): Boolean? {
            if (!json.has(key)) return null
            val value = json.opt(key)
            if (value !is Boolean) reject(MusePackageFailure.INVALID_LABELS, "参数 $key 不合法")
            return value
        }

        val subcategory = single(TagParamField.SUBCATEGORY, Subcategory.entries.toTypedArray())
        if (subcategory != null && subcategory.category != category) {
            reject(MusePackageFailure.INVALID_LABELS, "子品类和品类对不上")
        }

        // 字段适用品类（TAG-PARAMS-SPEC 字段表）：不适用的参数整包拒绝。
        val clothing = setOf(Category.TOP, Category.BOTTOM, Category.DRESS, Category.OUTERWEAR)
        val upper = setOf(Category.TOP, Category.DRESS, Category.OUTERWEAR)
        val applicability = mapOf(
            TagParamField.SLEEVE_LENGTH to upper,
            TagParamField.SLEEVE_SHAPE to upper,
            TagParamField.NECKLINE to upper,
            TagParamField.CLOSURE to upper,
            TagParamField.WAISTLINE to setOf(Category.BOTTOM, Category.DRESS),
            TagParamField.BOTTOM_SHAPE to setOf(Category.BOTTOM),
            TagParamField.SHOE_SHAPE to setOf(Category.SHOES),
            TagParamField.BAG_SHAPE to setOf(Category.BAG),
            TagParamField.BAG_SIZE to setOf(Category.BAG),
            TagParamField.SHEERNESS to clothing,
            TagParamField.PAIRS_WITH_BOTTOM to upper,
            TagParamField.PAIRS_WITH_TOP_LENGTH to setOf(Category.BOTTOM, Category.DRESS),
        )
        applicability.forEach { (field, allowed) ->
            if (json.has(field) && category !in allowed) {
                reject(MusePackageFailure.INVALID_LABELS, "参数 $field 不适用于该品类")
            }
        }

        val secondaryColors = if (!json.has(TagParamField.SECONDARY_COLORS)) {
            emptyList()
        } else {
            val array = json.optJSONArray(TagParamField.SECONDARY_COLORS)
                ?: reject(MusePackageFailure.INVALID_LABELS, "辅色不合法")
            if (array.length() > ItemTagParams.MAX_SECONDARY_COLORS) {
                reject(MusePackageFailure.INVALID_LABELS, "辅色最多 ${ItemTagParams.MAX_SECONDARY_COLORS} 个")
            }
            (0 until array.length()).map { index ->
                val obj = array.optJSONObject(index)
                    ?: reject(MusePackageFailure.INVALID_LABELS, "辅色不合法")
                if (obj.keys().asSequence().toSet() - setOf("name", "hex") != emptySet<String>()) {
                    reject(MusePackageFailure.INVALID_LABELS, "辅色字段不认识")
                }
                SecondaryColor(
                    name = obj.reqString("name", MusePackageFailure.INVALID_LABELS),
                    hex = obj.reqString("hex", MusePackageFailure.INVALID_LABELS),
                )
            }
        }

        val tempRange = if (!json.has(TagParamField.TEMP_RANGE)) {
            null
        } else {
            val obj = json.optJSONObject(TagParamField.TEMP_RANGE)
                ?: reject(MusePackageFailure.INVALID_LABELS, "温度区间不合法")
            if (obj.keys().asSequence().toSet() - setOf("minC", "maxC") != emptySet<String>()) {
                reject(MusePackageFailure.INVALID_LABELS, "温度区间字段不认识")
            }
            TempRange(
                minC = obj.reqInt("minC", MusePackageFailure.INVALID_LABELS),
                maxC = obj.reqInt("maxC", MusePackageFailure.INVALID_LABELS),
            )
        }

        val stylingTips = if (!json.has(TagParamField.STYLING_TIPS)) {
            emptyList()
        } else {
            val array = json.optJSONArray(TagParamField.STYLING_TIPS)
                ?: reject(MusePackageFailure.INVALID_LABELS, "穿法提示不合法")
            if (array.length() > ItemTagParams.MAX_STYLING_TIPS) {
                reject(MusePackageFailure.INVALID_LABELS, "穿法提示最多 ${ItemTagParams.MAX_STYLING_TIPS} 条")
            }
            (0 until array.length()).map { index ->
                val value = array.opt(index)
                if (value !is String || value.isBlank() || value.length > 30) {
                    reject(MusePackageFailure.INVALID_LABELS, "穿法提示每条最长 30 字")
                }
                value
            }
        }

        val params = ItemTagParams(
            subcategory = subcategory,
            secondaryColors = secondaryColors,
            colorFamily = single(TagParamField.COLOR_FAMILY, ColorFamily.entries.toTypedArray()),
            lightness = single(TagParamField.LIGHTNESS, Lightness.entries.toTypedArray()),
            temperature = single(TagParamField.TEMPERATURE, TemperatureTone.entries.toTypedArray()),
            saturation = single(TagParamField.SATURATION, Saturation.entries.toTypedArray()),
            pattern = single(TagParamField.PATTERN, Pattern.entries.toTypedArray()),
            patternIntensity = single(
                TagParamField.PATTERN_INTENSITY, PatternIntensity.entries.toTypedArray(),
            ),
            silhouette = single(TagParamField.SILHOUETTE, Silhouette.entries.toTypedArray()),
            length = single(TagParamField.LENGTH, GarmentLength.entries.toTypedArray()),
            sleeveLength = single(TagParamField.SLEEVE_LENGTH, SleeveLength.entries.toTypedArray()),
            sleeveShape = single(TagParamField.SLEEVE_SHAPE, SleeveShape.entries.toTypedArray()),
            neckline = single(TagParamField.NECKLINE, Neckline.entries.toTypedArray()),
            waistline = single(TagParamField.WAISTLINE, Waistline.entries.toTypedArray()),
            bottomShape = single(TagParamField.BOTTOM_SHAPE, BottomShape.entries.toTypedArray()),
            closure = single(TagParamField.CLOSURE, Closure.entries.toTypedArray()),
            details = list(
                TagParamField.DETAILS, GarmentDetail.entries.toTypedArray(),
                ItemTagParams.MAX_DETAILS,
            ),
            shoeShape = single(TagParamField.SHOE_SHAPE, ShoeShape.entries.toTypedArray()),
            bagShape = single(TagParamField.BAG_SHAPE, BagShape.entries.toTypedArray()),
            bagSize = single(TagParamField.BAG_SIZE, BagSize.entries.toTypedArray()),
            materialLook = single(TagParamField.MATERIAL_LOOK, MaterialLook.entries.toTypedArray()),
            texture = list(
                TagParamField.TEXTURE, Texture.entries.toTypedArray(), ItemTagParams.MAX_TEXTURE,
            ),
            thickness = single(TagParamField.THICKNESS, Thickness.entries.toTypedArray()),
            warmth = intInRange(TagParamField.WARMTH, 1..5),
            sheerness = single(TagParamField.SHEERNESS, Sheerness.entries.toTypedArray()),
            tempRange = tempRange,
            traits = list(TagParamField.TRAITS, GarmentTrait.entries.toTypedArray()),
            styleTags = list(
                TagParamField.STYLE_TAGS, StyleTag.entries.toTypedArray(),
                ItemTagParams.MAX_STYLE_TAGS,
            ),
            occasions = list(
                TagParamField.OCCASIONS, Occasion.entries.toTypedArray(),
                ItemTagParams.MAX_OCCASIONS,
            ),
            formality = intInRange(TagParamField.FORMALITY, 1..5),
            prominence = single(TagParamField.PROMINENCE, Prominence.entries.toTypedArray()),
            layerRoles = list(TagParamField.LAYER_ROLES, LayerRole.entries.toTypedArray()),
            canLayerInner = triState(TagParamField.CAN_LAYER_INNER),
            canLayerOuter = triState(TagParamField.CAN_LAYER_OUTER),
            pairsWithBottom = list(TagParamField.PAIRS_WITH_BOTTOM, BottomShape.entries.toTypedArray()),
            pairsWithTopLength = list(
                TagParamField.PAIRS_WITH_TOP_LENGTH, GarmentLength.entries.toTypedArray(),
            ),
            pairsWithShoes = list(TagParamField.PAIRS_WITH_SHOES, Subcategory.entries.toTypedArray()),
            conflictPatterns = list(TagParamField.CONFLICT_PATTERNS, Pattern.entries.toTypedArray()),
            conflictColorFamilies = list(
                TagParamField.CONFLICT_COLOR_FAMILIES, ColorFamily.entries.toTypedArray(),
            ),
            needsWaistDefinition = triState(TagParamField.NEEDS_WAIST_DEFINITION),
            stylingTips = stylingTips,
        )
        return params to ignored
    }

    private fun parseConfidence(item: JSONObject, paramsJson: JSONObject): Map<String, Double> {
        val provided = mutableMapOf<String, Double>()
        if (item.has("confidence") && item.isNull("confidence")) {
            reject(MusePackageFailure.INVALID_LABELS, "置信度不能为 null")
        }
        if (item.has("confidence")) {
            val obj = item.optJSONObject("confidence")
                ?: reject(MusePackageFailure.INVALID_LABELS, "置信度不合法")
            val allowedKeys = setOf(
                TagParamField.CATEGORY, TagParamField.NAME, TagParamField.SEASONS,
            ) + TagParamField.PARAM_FIELDS.filter {
                paramsJson.has(it) && !paramsJson.isNull(it)
            }
            obj.keys().forEach { key ->
                if (key !in allowedKeys) {
                    reject(MusePackageFailure.INVALID_LABELS, "置信度字段不认识：$key")
                }
                val value = obj.opt(key)
                val number = (value as? Number)?.toDouble()
                    ?: reject(MusePackageFailure.INVALID_LABELS, "置信度不合法")
                if (number.isNaN() || number.isInfinite() || number !in 0.0..1.0) {
                    reject(MusePackageFailure.CONFIDENCE_OUT_OF_RANGE, "置信度应在 0 到 1")
                }
                provided[key] = number
            }
        }
        // 有值字段没给置信度按 0.5 兜底，落入拿不准档。
        val presentFields = listOf(
            TagParamField.CATEGORY, TagParamField.NAME, TagParamField.SEASONS,
        ) + TagParamField.PARAM_FIELDS.filter { paramsJson.has(it) && !paramsJson.isNull(it) }
        return presentFields.associateWith { provided[it] ?: 0.5 }
    }

    // ---- checksums / signature ----

    private fun verifyChecksums(json: JSONObject, entries: Map<String, ByteArray>) {
        val reason = MusePackageFailure.CHECKSUM_MISMATCH
        if (json.reqString("algorithm", reason) != "sha256") reject(reason, "校验方式不合法")
        val files = json.optJSONObject("files") ?: reject(reason, "缺少文件校验表")
        val expected = entries.keys - setOf("checksums.json", "signature.json")
        val actual = files.keys().asSequence().toSet()
        if (actual != expected) reject(reason, "文件校验表和包内容对不上")
        expected.forEach { name ->
            val declared = files.opt(name)
            if (declared !is String || !SHA256_REGEX.matches(declared)) {
                reject(reason, "文件校验值不合法")
            }
            if (declared != sha256Hex(entries.getValue(name))) {
                reject(reason, "文件校验对不上：$name")
            }
        }
    }

    private fun verifySignature(
        json: JSONObject,
        entries: Map<String, ByteArray>,
        manifest: Manifest,
    ) {
        val reason = MusePackageFailure.SIGNATURE_MISMATCH
        if (json.reqString("algorithm", reason) != "sha256-integrity") {
            reject(reason, "完整性校验方式不合法")
        }
        if (json.reqString("source", reason) != "muse") reject(reason, "来源标记不合法")
        if (json.reqString("packageId", reason) != manifest.packageId) {
            reject(reason, "包编号对不上")
        }
        val declared = json.reqString("checksumsSha256", reason)
        if (!SHA256_REGEX.matches(declared) ||
            declared != sha256Hex(entries.getValue("checksums.json"))
        ) {
            reject(reason, "完整性校验对不上")
        }
        val createdAt = json.reqString("createdAt", reason)
        parseIsoTime(createdAt, reason)
        if (createdAt != manifest.createdAt) reject(reason, "包时间对不上")
    }

    private fun sha256Hex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it) }
}
