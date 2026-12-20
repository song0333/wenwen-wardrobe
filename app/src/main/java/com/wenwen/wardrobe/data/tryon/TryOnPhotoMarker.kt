package com.wenwen.wardrobe.data.tryon

import java.io.File
import java.security.SecureRandom

/**
 * 照片标记缓存（Supabase+Cloudflare 试穿队列 App 侧，草案 2026-12-20）。
 *
 * 口径：标记是照片版本的随机引用，不是访问令牌，也不用内容哈希充当标记。
 * 本地保存「来源槽位 + 内容哈希 -> 随机标记」映射；服务端只按标记找已缓存
 * 的照片，取图仍须过 Worker 的令牌、归属与同意检查。人物照与单品照分开
 * 命名空间、分开同意、分开撤回。缓存同意默认关；关掉或换图删图时旧标记
 * 立即本地失效，服务端删除未确认的进待删队列，下次队列交互时重试，
 * 不假装已删。标记映射只存 App 私有目录，不进备份包，换机恢复后
 * 旧标记不继承，首次试穿按缺失清单重新上传。
 */
enum class TryOnCacheScope(val wireName: String, val label: String) {
    PERSON("person", "人物照"),
    ITEM("item", "单品照"),
    ;

    companion object {
        fun fromWireName(name: String?): TryOnCacheScope? =
            entries.firstOrNull { it.wireName == name }
    }
}

enum class TryOnMarkerState(val wireName: String) {
    /** 已生成标记，照片还没确认存进服务端缓存，不可当命中用。 */
    PENDING_UPLOAD("pending_upload"),

    /** 服务端已确认存好且未过期，可只发标记清单。 */
    CACHED("cached"),

    /** 已撤销（撤回同意、换图、删图），永不再用；待删确认后只留墓碑防复用。 */
    REVOKED("revoked"),
    ;

    companion object {
        fun fromWireName(name: String?): TryOnMarkerState? =
            entries.firstOrNull { it.wireName == name }
    }
}

/**
 * 一条照片版本标记映射。sourceKey 是本地来源槽位（人物照固定 person，
 * 单品照 itemId#cover / itemId#detail），只存本地，永不发给服务端；
 * 发出去的只有随机 marker、role 与内容 sha256（完整性校验）。
 */
data class TryOnPhotoMarker(
    val marker: String,
    val scope: TryOnCacheScope,
    /** 本地来源槽位，不上网。 */
    val sourceKey: String,
    /** 上传字节（去 EXIF 压缩后）的 sha256，内容变了就是新版本。 */
    val sha256: String,
    val state: TryOnMarkerState = TryOnMarkerState.PENDING_UPLOAD,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    /** 缓存到期时间，0 表示还没确认存入。到期后按缺失补传，不续期偷用。 */
    val expiresAtMillis: Long = 0L,
    /** 撤销后服务端删除还没确认，下次交互重试。 */
    val deletePending: Boolean = false,
) {
    fun isUsableAt(nowMillis: Long): Boolean =
        state == TryOnMarkerState.CACHED && expiresAtMillis > nowMillis
}

/** 缓存同意记录：人物照、单品照分开记，默认全关，版本对上才算同意。 */
data class TryOnCacheConsentRecord(
    val version: Int = 0,
    val personConsentedAtMillis: Long = 0L,
    val personRevokedAtMillis: Long = 0L,
    val itemConsentedAtMillis: Long = 0L,
    val itemRevokedAtMillis: Long = 0L,
) {
    fun isConsented(scope: TryOnCacheScope): Boolean {
        if (version != TryOnSemiAuto.CACHE_CONSENT_VERSION) return false
        val (consentedAt, revokedAt) = when (scope) {
            TryOnCacheScope.PERSON -> personConsentedAtMillis to personRevokedAtMillis
            TryOnCacheScope.ITEM -> itemConsentedAtMillis to itemRevokedAtMillis
        }
        return consentedAt > 0L && consentedAt > revokedAt
    }

    val anyConsented: Boolean
        get() = TryOnCacheScope.entries.any { isConsented(it) }
}

object TryOnPhotoMarkers {
    /** 随机标记格式：mk_ 加 32 位十六进制（128 位随机），不含内容信息。
     * 与 Worker MARKER_ID_PATTERN（mk_ 加 22-64 位）对齐，契约见
     * docs/TRYON-SUPABASE-MARKER.md。 */
    val MARKER_PATTERN: Regex = Regex("mk_[0-9a-f]{32}")

    private val secureRandom = SecureRandom()

    fun newMarker(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return "mk_" + bytes.joinToString("") { "%02x".format(it) }
    }

    fun isValidMarker(marker: String): Boolean = MARKER_PATTERN.matches(marker)

    /** 人物照来源槽位固定一个，换人物照就是同槽位新版本。 */
    const val PERSON_SOURCE_KEY: String = "person"

    /** 单品照来源槽位：同一件的封面与角度图分开，换图同槽位比哈希。 */
    fun itemSourceKey(itemId: String, isCover: Boolean): String =
        "$itemId#${if (isCover) "cover" else "detail"}"
}

/**
 * 标记映射与缓存同意的本地存储，与半自动队列同目录
 * （tryon-semi-auto/），不进备份包。文件损坏时按空映射处理：
 * 标记丢了就重新上传，不猜归属、不复用旧标记。
 */
class TryOnPhotoMarkerStore(private val filesDir: File) {
    private val dir: File get() = File(filesDir, TryOnSemiAutoStore.DIR)
    private val markersFile: File get() = File(dir, "photo-markers.jsonl")
    private val cacheConsentFile: File get() = File(dir, "cache-consent.properties")

    @Synchronized
    fun loadMarkers(): List<TryOnPhotoMarker> {
        if (!markersFile.exists()) return emptyList()
        val text = try {
            markersFile.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            return emptyList()
        }
        return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { decodeMarker(it) }.toList()
    }

    @Synchronized
    fun saveMarkers(markers: List<TryOnPhotoMarker>) {
        dir.mkdirs()
        writeAtomic(
            markersFile,
            markers.joinToString("\n") { encodeMarker(it) } +
                if (markers.isEmpty()) "" else "\n",
        )
    }

    /**
     * 当前槽位未撤销且内容哈希与当前照片一致的标记。换图后哈希
     * 变了，旧标记不算当前照片的标记，调用方据此撤销旧标记、
     * 为新照片建新标记，绝不复用旧照片的缓存。
     */
    fun activeMarkerFor(
        scope: TryOnCacheScope,
        sourceKey: String,
        sha256: String,
    ): TryOnPhotoMarker? =
        loadMarkers().firstOrNull {
            it.scope == scope && it.sourceKey == sourceKey &&
                it.sha256 == sha256 &&
                it.state != TryOnMarkerState.REVOKED
        }

    fun pendingDeletes(): List<TryOnPhotoMarker> =
        loadMarkers().filter { it.state == TryOnMarkerState.REVOKED && it.deletePending }

    @Synchronized
    fun loadCacheConsent(): TryOnCacheConsentRecord {
        val props = readProps(cacheConsentFile)
        return TryOnCacheConsentRecord(
            version = props["version"]?.toIntOrNull() ?: 0,
            personConsentedAtMillis = props["personConsentedAt"]?.toLongOrNull() ?: 0L,
            personRevokedAtMillis = props["personRevokedAt"]?.toLongOrNull() ?: 0L,
            itemConsentedAtMillis = props["itemConsentedAt"]?.toLongOrNull() ?: 0L,
            itemRevokedAtMillis = props["itemRevokedAt"]?.toLongOrNull() ?: 0L,
        )
    }

    @Synchronized
    fun saveCacheConsent(record: TryOnCacheConsentRecord) {
        dir.mkdirs()
        writeAtomic(
            cacheConsentFile,
            "version=${record.version}\n" +
                "personConsentedAt=${record.personConsentedAtMillis}\n" +
                "personRevokedAt=${record.personRevokedAtMillis}\n" +
                "itemConsentedAt=${record.itemConsentedAtMillis}\n" +
                "itemRevokedAt=${record.itemRevokedAtMillis}\n",
        )
    }

    private fun encodeMarker(marker: TryOnPhotoMarker): String = buildString {
        append("{\"marker\":").append(TryOnSemiAuto.jsonQuote(marker.marker))
        append(",\"scope\":").append(TryOnSemiAuto.jsonQuote(marker.scope.wireName))
        append(",\"sourceKey\":").append(TryOnSemiAuto.jsonQuote(marker.sourceKey))
        append(",\"sha256\":").append(TryOnSemiAuto.jsonQuote(marker.sha256))
        append(",\"state\":").append(TryOnSemiAuto.jsonQuote(marker.state.wireName))
        append(",\"createdAtMillis\":").append(marker.createdAtMillis)
        append(",\"updatedAtMillis\":").append(marker.updatedAtMillis)
        append(",\"expiresAtMillis\":").append(marker.expiresAtMillis)
        append(",\"deletePending\":").append(marker.deletePending)
        append('}')
    }

    private fun decodeMarker(line: String): TryOnPhotoMarker? {
        val marker = TryOnSemiAuto.jsonStringField(line, "marker") ?: return null
        if (!TryOnPhotoMarkers.isValidMarker(marker)) return null
        val scope = TryOnCacheScope.fromWireName(
            TryOnSemiAuto.jsonStringField(line, "scope"),
        ) ?: return null
        val sourceKey = TryOnSemiAuto.jsonStringField(line, "sourceKey") ?: return null
        val sha256 = TryOnSemiAuto.jsonStringField(line, "sha256") ?: return null
        val state = TryOnMarkerState.fromWireName(
            TryOnSemiAuto.jsonStringField(line, "state"),
        ) ?: return null
        fun longField(name: String): Long =
            Regex("\"$name\"\\s*:\\s*(-?\\d+)").find(line)
                ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return TryOnPhotoMarker(
            marker = marker,
            scope = scope,
            sourceKey = sourceKey,
            sha256 = sha256,
            state = state,
            createdAtMillis = longField("createdAtMillis"),
            updatedAtMillis = longField("updatedAtMillis"),
            expiresAtMillis = longField("expiresAtMillis"),
            deletePending = Regex("\"deletePending\"\\s*:\\s*true").containsMatchIn(line),
        )
    }

    private fun readProps(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        return try {
            file.readLines(Charsets.UTF_8).mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }.toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun writeAtomic(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "保存失败" }
        }
    }
}
