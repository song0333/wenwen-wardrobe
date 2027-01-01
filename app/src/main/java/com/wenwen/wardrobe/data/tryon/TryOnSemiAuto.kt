package com.wenwen.wardrobe.data.tryon

import java.net.URI
import java.security.MessageDigest

/**
 * 试穿半自动队列纯逻辑（Issue #264/#265，父 #261）。
 * 契约见 docs/TRYON-SEMI-AUTO-QUEUE.md，Workers 形状以 workers/tryon-queue 为准：
 * meta 只收 id/outfitId/note/photos，同意版本只记本地不上传。
 * 生成仍在旁聊，App 只上传、轮询、下载，不调用任何生图 API。
 */
enum class TryOnRemoteState(val wireName: String, val label: String) {
    LOCAL_PENDING("local_pending", "还没发出去，联网后可以重试，也可以改走手动转发"),
    QUEUED("queued", "排队中，等 Marley 来领取"),
    CLAIMED("claimed", "Marley 已领取，正在生成"),
    RESULT_READY("result_ready", "试穿图好了，正在取回来"),
    DONE("done", "已完成"),
    FAILED("failed", "这次没生成成功，可以重试或改走手动转发"),
    CANCELLED("cancelled", "已取消"),
    EXPIRED("expired", "等太久已过期，可以重新发"),
    ;

    val isTerminal: Boolean get() = this in TERMINAL
    val isActive: Boolean get() = !isTerminal

    companion object {
        val TERMINAL: Set<TryOnRemoteState> = setOf(DONE, FAILED, CANCELLED, EXPIRED)
        fun fromWireName(name: String?): TryOnRemoteState? =
            entries.firstOrNull { it.wireName == name }
    }
}

object TryOnSemiAuto {
    /** 知情同意文案版本，契约第 7.1 节版本 1。文案变化必须升版并重新征求同意。 */
    const val CONSENT_VERSION: Int = 1

    /** 前台轮询间隔，契约下限 20 秒。 */
    const val POLL_INTERVAL_MILLIS: Long = 20_000L

    /** 轮询退避上限：状态没变化或查失败时逐步拉长，最多 5 分钟查一次。 */
    const val POLL_MAX_INTERVAL_MILLIS: Long = 300_000L

    /**
     * 轮询退避：连续 [unchangedOrFailed] 次没变化/失败后，下一次等待
     * 20 秒起翻倍封顶 5 分钟。状态一变或手动刷新就清零回 20 秒，
     * 不在后台常驻，回前台由页面重新触发。
     */
    fun pollDelayMillis(unchangedOrFailed: Int): Long {
        var delay = POLL_INTERVAL_MILLIS
        repeat(unchangedOrFailed.coerceIn(0, 10)) {
            delay = (delay * 2).coerceAtMost(POLL_MAX_INTERVAL_MILLIS)
        }
        return delay
    }

    /** 照片标记缓存同意文案版本 2（服务端 marker_person/marker_item 作用域），与上传同意 v1 分开登记，默认关。 */
    const val CACHE_CONSENT_VERSION: Int = 2

    /** 缓存保留上限 7 天，与排队过期窗口一致，到期按缺失补传不自动续。 */
    const val CACHE_TTL_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

    const val CACHE_CONSENT_TEXT_PERSON: String =
        "人物照缓存是单独开关，默认关闭。打开后，你第一次试穿时选的人物照会" +
            "留在排队服务里最多 7 天，下次试穿只发一个随机标记，不用重复上传" +
            "这张照片。标记本身不能用来下载照片，取图仍要过队列的令牌和同意检查。" +
            "换人物照、删除人物照或关掉这个开关时，旧标记立即失效，队列里的" +
            "缓存会删掉；删除没确认时会如实提示并自动重试。生成时 Marley 仍要在" +
            "聊天里打开照片，聊天记录里的那份不随缓存删除，这一点和上传同意里说的一样。"

    const val CACHE_CONSENT_TEXT_ITEM: String =
        "单品照缓存是单独开关，默认关闭。打开后，你试穿时实际选中的单品照片会" +
            "留在排队服务里最多 7 天，下次同一件衣服再试穿只发随机标记，不用重复" +
            "上传。没选中的衣服照片不会提前上传，整个衣橱不会发出去。换照片、" +
            "删单品或关掉这个开关时，旧标记立即失效，队列里的缓存会删掉；" +
            "删除没确认时会如实提示并自动重试。标记本身不能用来下载照片。"

    const val MAX_PHOTOS: Int = 6
    const val MAX_PHOTO_BYTES: Long = 5L * 1024 * 1024
    const val MAX_TOTAL_BYTES: Long = 15L * 1024 * 1024
    const val MAX_RESULT_BYTES: Long = 8L * 1024 * 1024

    const val CONSENT_TEXT: String =
        "发给 Marley 生成试穿图之前，先看清这几件事：\n\n" +
            "1. 你选的人物照和这套衣服的照片会离开这台手机，经过公网发到一个排队服务里等 Marley 领取。\n" +
            "2. Marley 会在聊天里打开这些照片，用来生成试穿图，照片会出现在和 Marley 的聊天记录里。" +
            "队列里的照片删掉，不等于聊天记录里的那份也删掉，这一点先说清。" +
            "生成不是自动的，要等 Marley 在线领取，排队时只会显示排队中。\n" +
            "3. 照片在排队服务里最多放 7 天。结果图回来后，输入照片就删掉；" +
            "结果图在你取回后删掉，最多放 3 天。取消、失败、过期也会删掉。\n" +
            "4. 只发人物照和这套选中的衣服照，不发整个衣橱，不发姓名和位置。" +
            "发之前 App 会压缩照片并去掉照片里带的位置信息。\n" +
            "5. 你可以随时在设置里撤回同意。撤回后不再自动上传，还在排队的请求会取消，" +
            "队列里的照片会删掉。也可以继续用手动转发的方式发给 Marley。\n\n" +
            "点「同意并发送」表示你看懂了上面这些，照片里的人也知道并同意这样发。"

    /**
     * 队列配置。地址与令牌由用户在试穿设置里导入或手填，源码不写死
     * 生产地址和令牌。导入配置带有效期与签名钥标识（Issue #402）；
     * 手动填写三项元数据为空，不继承旧导入配置的有效期。
     */
    data class Config(
        val baseUrl: String,
        val token: String,
        val expiresAtMillis: Long? = null,
        val keyId: String? = null,
        val issuer: String? = null,
    ) {
        val isConfigured: Boolean get() = validateBaseUrl(baseUrl) == null && token.isNotBlank()

        /** 令牌尾号，界面与日志只许显示这一截。 */
        val tokenTail: String get() = token.trim().takeLast(4)
    }

    /** 只走 HTTPS；返回错误说明，合法返回 null。 */
    fun validateBaseUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return "还没填服务地址"
        val uri = try {
            URI(value)
        } catch (e: Exception) {
            return "服务地址格式不对"
        }
        if (uri.scheme != "https") return "服务地址必须以 https:// 开头"
        if (uri.host.isNullOrBlank()) return "服务地址缺少域名"
        if (uri.userInfo != null) return "服务地址里不要带账号密码"
        if (uri.query != null || uri.fragment != null) return "服务地址不要带参数"
        return null
    }

    fun normalizedBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    data class UploadPhoto(
        val role: String, // person 或 item
        val bytes: ByteArray,
        val sha256: String = sha256Hex(bytes),
        /**
         * 照片语义标注（Issue #436）：人物照为「人物照」，单品照为
         * 「单品名·封面/细节图/上身图」，与手动转发文本同口径。
         * Worker 现行契约 photos 每项只收 field/markerId/role/sha256，
         * 未知字段直接拒单，所以 label 不进 photos 结构化字段，
         * 按照片顺序写进 meta.note 透传给领取侧；服务端结构化
         * label 与 persons 恰好 1 的收紧另开片（证据见 #435）。
         */
        val label: String = "",
    ) {
        override fun equals(other: Any?): Boolean =
            other is UploadPhoto && role == other.role &&
                sha256 == other.sha256 && label == other.label
        override fun hashCode(): Int =
            31 * (31 * role.hashCode() + sha256.hashCode()) + label.hashCode()
    }

    /**
     * meta.note 照片顺序说明（Issue #436）：有 label 时按上传顺序
     * 列「人物照；单品名·封面；单品名·上身图」，领取侧对照
     * photos 顺序认图；无 label（旧调用）回退单品名清单。
     * Worker 上限 200 字，截断如实发生，不编造没带上的标注。
     */
    fun photoOrderNote(
        itemNames: List<String>,
        labels: List<String>,
        omittedSlotLabels: List<String> = emptyList(),
    ): String {
        val clean = labels.map { it.trim() }
        val body = if (clean.all { it.isEmpty() }) {
            "单品：" + itemNames.joinToString("、")
        } else {
            // 空 label 占位保留位置，不压缩顺序免得错位认图。
            "照片顺序：" + clean.joinToString("；") {
                it.ifEmpty { "未标注" }
            }
        }
        // 不穿说明放最前（Issue #684）：空槽部位不送照片，
        // 提示词明示不要生成；200 字截断先截照片顺序尾巴，
        // 不截掉不穿说明。
        val omitted = if (omittedSlotLabels.isEmpty()) {
            ""
        } else {
            "不穿" + omittedSlotLabels.joinToString("、") +
                "，不要生成这些部位，也不要用其他衣服补上。"
        }
        return (omitted + body).take(200)
    }

    /** 上传前校验：张数、角色、单图与总大小、文件头。返回错误说明，合法返回 null。 */
    fun validateUpload(photos: List<UploadPhoto>): String? {
        if (photos.size > MAX_PHOTOS) return "照片太多，最多发 $MAX_PHOTOS 张"
        if (photos.count { it.role == "person" } != 1) return "需要恰好一张人物照"
        if (photos.none { it.role == "item" }) return "这套搭配还没有真实单品照片，没法上传，可以改走手动转发"
        if (photos.any { it.role !in setOf("person", "item") }) return "照片角色不对"
        var total = 0L
        for (photo in photos) {
            if (photo.bytes.isEmpty()) return "有一张照片是空文件"
            if (photo.bytes.size > MAX_PHOTO_BYTES) return "有一张照片压缩后还是太大，没法上传"
            if (detectImageType(photo.bytes) == null) return "有一张照片不是 WebP、JPEG 或 PNG"
            total += photo.bytes.size
        }
        if (total > MAX_TOTAL_BYTES) return "照片总大小超过上限，没法上传"
        return null
    }

    /**
     * Workers meta JSON。只含允许字段；note 带单品清单供旁聊对照，截断到 200 字。
     * outfitId 不合 Workers 字符集时省略，不让整单被拒。
     * deviceId 是本机随机队列标识（服务端只存哈希），consentVersion 是
     * 上传同意文案版本；服务端同意门槛靠这两项核对（契约
     * docs/TRYON-SUPABASE-MARKER.md，Worker 接口为准）。
     */
    fun metaJson(
        requestId: String,
        outfitId: String,
        itemNames: List<String>,
        photos: List<UploadPhoto>,
        deviceId: String,
        omittedSlotLabels: List<String> = emptyList(),
    ): String {
        requireValidDeviceId(deviceId)
        val note = photoOrderNote(
            itemNames, photos.map { it.label }, omittedSlotLabels,
        )
        return buildString {
            append("{\"id\":").append(jsonQuote(requestId))
            if (outfitId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
                append(",\"outfitId\":").append(jsonQuote(outfitId))
            }
            append(",\"note\":").append(jsonQuote(note))
            append(",\"schemaVersion\":2")
            appendDeviceAndConsent(deviceId)
            append(",\"photos\":[")
            photos.forEachIndexed { index, photo ->
                if (index > 0) append(',')
                append("{\"field\":\"photo").append(index)
                    .append("\",\"role\":").append(jsonQuote(photo.role))
                    .append(",\"sha256\":").append(jsonQuote(photo.sha256)).append('}')
            }
            append("]}")
        }
    }

    private fun StringBuilder.appendDeviceAndConsent(deviceId: String) {
        append(",\"deviceId\":").append(jsonQuote(deviceId))
        append(",\"consentVersion\":").append(CONSENT_VERSION)
    }

    /** 设备标识必填且格式固定；没有有效标识就不启用队列/缓存。 */
    fun requireValidDeviceId(deviceId: String) {
        require(deviceId.matches(Regex("[A-Za-z0-9_-]{16,64}"))) {
            "deviceId 必填且格式不合法"
        }
    }

    /**
     * 建请求清单里的一张照片，与 Worker meta 同形：
     * 内联照片带 field（multipart 里有对应 photoN 文件），
     * 缓存照片带 markerId（不带文件，服务端按标记取已缓存照片）。
     * 两者都带 role 与 sha256，服务端校验归属设备、角色与内容一致才受理。
     */
    sealed interface PhotoEntry {
        val role: String
        val sha256: String
        /** 照片语义标注，同 UploadPhoto.label，只进 meta.note 顺序说明。 */
        val label: String

        data class Inline(
            val field: String,
            override val role: String,
            override val sha256: String,
            override val label: String = "",
        ) : PhotoEntry

        data class Cached(
            val marker: String,
            override val role: String,
            override val sha256: String,
            override val label: String = "",
        ) : PhotoEntry
    }

    /**
     * 带标记清单的 meta JSON。全部命中缓存时 multipart 只剩这一份 meta，
     * 一张照片字节都不发；混合时只发内联那几张的文件。
     * schemaVersion 2 标明标记扩展形状，旧 Worker 不认 markerId 字段会
     * 明确拒绝，App 据此退手动，不静默改回整包上传。
     */
    fun metaJsonWithEntries(
        requestId: String,
        outfitId: String,
        itemNames: List<String>,
        entries: List<PhotoEntry>,
        deviceId: String,
        omittedSlotLabels: List<String> = emptyList(),
    ): String {
        requireValidDeviceId(deviceId)
        val note = photoOrderNote(
            itemNames, entries.map { it.label }, omittedSlotLabels,
        )
        return buildString {
            append("{\"id\":").append(jsonQuote(requestId))
            if (outfitId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
                append(",\"outfitId\":").append(jsonQuote(outfitId))
            }
            append(",\"note\":").append(jsonQuote(note))
            append(",\"schemaVersion\":2")
            appendDeviceAndConsent(deviceId)
            append(",\"photos\":[")
            entries.forEachIndexed { index, entry ->
                if (index > 0) append(',')
                append('{')
                when (entry) {
                    is PhotoEntry.Inline ->
                        append("\"field\":").append(jsonQuote(entry.field))
                    is PhotoEntry.Cached ->
                        append("\"markerId\":").append(jsonQuote(entry.marker))
                }
                append(",\"role\":").append(jsonQuote(entry.role))
                append(",\"sha256\":").append(jsonQuote(entry.sha256))
                append('}')
            }
            append("]}")
        }
    }

    /** 清单校验：张数、恰好一张人物照、至少一张单品、标记格式与角色命名空间。 */
    fun validateEntries(entries: List<PhotoEntry>): String? {
        if (entries.size > MAX_PHOTOS) return "照片太多，最多发 $MAX_PHOTOS 张"
        if (entries.count { it.role == "person" } != 1) return "需要恰好一张人物照"
        if (entries.none { it.role == "item" }) {
            return "这套搭配还没有真实单品照片，没法上传，可以改走手动转发"
        }
        if (entries.any { it.role !in setOf("person", "item") }) return "照片角色不对"
        if (entries.any { !it.sha256.matches(Regex("[0-9a-f]{64}")) }) {
            return "有一张照片校验信息不对，没法上传，可以改走手动转发"
        }
        val markers = entries.filterIsInstance<PhotoEntry.Cached>().map { it.marker }
        if (markers.any { !TryOnPhotoMarkers.isValidMarker(it) }) {
            return "照片标记不对，没法上传，可以改走手动转发"
        }
        if (markers.size != markers.toSet().size) return "照片标记重复，没法上传"
        return null
    }

    /**
     * 服务端同意登记请求（POST /v1/consent）：只发设备标识、作用域与
     * 文案版本，不发照片。上传同意 queue 是 v1，标记缓存
     * marker_person/marker_item 是 v2，版本不同必须分次登记。
     */
    fun consentGrantJson(deviceId: String, scopes: List<String>, version: Int): String {
        requireValidDeviceId(deviceId)
        return buildString {
            append("{\"deviceId\":").append(jsonQuote(deviceId))
            append(",\"scopes\":[")
            scopes.forEachIndexed { index, scope ->
                if (index > 0) append(',')
                append(jsonQuote(scope))
            }
            append("],\"version\":").append(version).append('}')
        }
    }

    /** 服务端同意撤回请求（POST /v1/consent/revoke），scope 为空表示全部。 */
    fun consentRevokeJson(deviceId: String, scope: String?): String {
        requireValidDeviceId(deviceId)
        return buildString {
        append("{\"deviceId\":").append(jsonQuote(deviceId))
        if (scope != null) append(",\"scope\":").append(jsonQuote(scope))
        append('}')
        }
    }

    /**
     * 增量清单核对请求（POST /v1/markers/check）：只发标记、角色、哈希，
     * 不发照片字节、不发本地来源。服务端回 hits/missing 标记数组
     * （含过期与他人标记同形），App 只补传缺失那几张。
     */
    fun cacheCheckJson(deviceId: String, markers: List<TryOnPhotoMarker>): String {
        requireValidDeviceId(deviceId)
        return buildString {
            append("{\"deviceId\":").append(jsonQuote(deviceId))
            append(",\"markers\":[")
            markers.forEachIndexed { index, marker ->
                if (index > 0) append(',')
                append("{\"markerId\":").append(jsonQuote(marker.marker))
                append(",\"role\":").append(jsonQuote(marker.scope.wireName))
                append(",\"sha256\":").append(jsonQuote(marker.sha256))
                append('}')
            }
            append("]}")
        }
    }

    /**
     * 单张标记补传 meta（POST /v1/markers，文件字段名 photo）：
     * 一次一张，服务端确认后回 markerId 与 expiresAt（ISO 时间）。
     */
    fun markerUploadMetaJson(
        deviceId: String,
        marker: TryOnPhotoMarker,
        photo: UploadPhoto,
    ): String {
        requireValidDeviceId(deviceId)
        return buildString {
        append("{\"markerId\":").append(jsonQuote(marker.marker))
        append(",\"deviceId\":").append(jsonQuote(deviceId))
        append(",\"role\":").append(jsonQuote(marker.scope.wireName))
        append(",\"sha256\":").append(jsonQuote(photo.sha256))
        append(",\"consentVersion\":").append(CACHE_CONSENT_VERSION)
        append('}')
        }
    }

    /** 单个标记撤销请求（POST /v1/markers/:markerId/revoke）。 */
    fun markerRevokeJson(deviceId: String): String {
        requireValidDeviceId(deviceId)
        return "{\"deviceId\":" + jsonQuote(deviceId) + "}"
    }

    /** 解析服务端 ISO 到期时间（expiresAt），取不到或格式不对返回 null。 */
    fun parseIsoMillis(json: String, field: String): Long? {
        val raw = jsonStringField(json, field) ?: return null
        return try {
            java.time.Instant.parse(raw).toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    /** 从响应 JSON 里取字符串数组字段（hits/missing 等），取不到返回空。 */
    fun jsonStringArrayField(json: String, field: String): List<String> {
        val arrayPattern = Regex(
            "\"" + Regex.escape(field) + "\"\\s*:\\s*\\[([^\\]]*)\\]",
        )
        val body = arrayPattern.find(json)?.groupValues?.get(1) ?: return emptyList()
        return Regex("\"((?:\\\\.|[^\"\\\\])*)\"").findAll(body)
            .map { it.groupValues[1] }.toList()
    }

    /**
     * 严格核验标记清单响应：hits 与 missing 必须都在、无重复、
     * 无未知标记、互不相交且完整覆盖本次发出的标记集合。
     * 任一不满足返回 null，调用方按失败处理，绝不把未确认的
     * 标记推断成命中。
     */
    fun parseCacheCheck(
        body: String,
        sentIds: Set<String>,
    ): Pair<Set<String>, Set<String>>? {
        fun fieldPresent(field: String): Boolean =
            Regex("\"" + Regex.escape(field) + "\"\\s*:\\s*\\[").containsMatchIn(body)
        if (!fieldPresent("hits") || !fieldPresent("missing")) return null
        val hits = jsonStringArrayField(body, "hits")
        val missing = jsonStringArrayField(body, "missing")
        if (hits.size != hits.toSet().size) return null
        if (missing.size != missing.toSet().size) return null
        val hitSet = hits.toSet()
        val missingSet = missing.toSet()
        if (hitSet.intersect(missingSet).isNotEmpty()) return null
        if (hitSet + missingSet != sentIds) return null
        return hitSet to missingSet
    }

    /** 从响应 JSON 里取整数字段（expiresAtMillis 等），取不到返回 null。 */
    fun jsonLongField(json: String, field: String): Long? =
        Regex("\"" + Regex.escape(field) + "\"\\s*:\\s*(-?\\d+)")
            .find(json)?.groupValues?.get(1)?.toLongOrNull()

    /**
     * 上传内容指纹：角色、照片哈希与 label 序列的哈希（Issue #436）。
     * 同一请求 id 重试时 label 变了也算内容变了，不许悄悄换语义重发；
     * 失败重试要改 label 必须新建请求。includeLabel=false 只供
     * 升级前已落本地的待发送记录核对旧指纹，不用于新单。
     */
    fun uploadContentHash(
        photos: List<UploadPhoto>,
        includeLabel: Boolean = true,
    ): String =
        sha256Hex(
            photos.joinToString("|") {
                if (includeLabel) "${it.role}:${it.sha256}:${it.label}"
                else "${it.role}:${it.sha256}"
            }.toByteArray(Charsets.UTF_8),
        )

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** 文件头判定，只认 WebP/JPEG/PNG，与 Workers 一致。 */
    fun detectImageType(bytes: ByteArray): String? {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return "image/png"
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) return "image/jpeg"
        if (bytes.size >= 12 &&
            String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
        ) return "image/webp"
        return null
    }

    fun extensionFor(contentType: String?): String = when (contentType) {
        "image/png" -> "png"
        "image/jpeg" -> "jpg"
        else -> "webp"
    }

    /**
     * 结果图校验：大小、文件头、哈希（服务端给了才比）。
     * 真解码校验由宿主注入的校验器在导入时再做一道。
     */
    fun validateResult(bytes: ByteArray, expectedSha256: String?): String? {
        if (bytes.isEmpty()) return "取回的结果图是空文件，还没导入，可以再刷新一次"
        if (bytes.size > MAX_RESULT_BYTES) return "取回的结果图太大，还没导入，可以改走手动导入"
        if (detectImageType(bytes) == null) return "取回的文件不是图片，还没导入，可以再刷新一次"
        if (!expectedSha256.isNullOrBlank() && sha256Hex(bytes) != expectedSha256.lowercase()) {
            return "取回的结果图校验对不上，还没导入，可以再刷新一次"
        }
        return null
    }

    /**
     * 状态收敛：终态不回退；本地终态优先保留；
     * 服务端终态覆盖本地非终态；其余以服务端为准。
     */
    fun converge(local: TryOnRemoteState, remote: TryOnRemoteState): TryOnRemoteState = when {
        local.isTerminal -> local
        else -> remote
    }

    /** 服务端错误转日常话。原始错误码只留日志，不贴给朋友看。 */
    fun friendlyError(httpStatus: Int?, code: String?): String = when {
        httpStatus == null -> "没连上队列服务，照片还没发出去。可以联网后重试，也可以改走手动转发"
        httpStatus == 401 || httpStatus == 403 ->
            "队列令牌不对或已失效，照片还没发出去。到试穿设置里检查令牌，也可以改走手动转发"
        httpStatus == 404 -> "队列里找不到这条请求，可以重新发，或改走手动转发"
        httpStatus == 409 -> "这条请求的状态已经变了，先刷新看最新状态"
        httpStatus == 410 -> "这条请求等太久已过期，照片已从队列删除，可以重新发"
        httpStatus == 413 -> "照片太大，队列没收下。可以改走手动转发"
        httpStatus == 415 -> "照片格式队列不收。可以改走手动转发"
        httpStatus == 429 -> "查得太密了，稍等一会儿再刷新"
        httpStatus >= 500 -> "队列服务暂时不可用，照片还没发出去。可以稍后重试，也可以改走手动转发"
        code == "id_conflict" -> "这条请求已经发过且内容不同，先刷新看状态"
        else -> "队列没收下这次请求，可以重试，也可以改走手动转发"
    }

    fun jsonQuote(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    /** 从扁平 JSON 响应里取字符串字段（status/id/failReason 等），取不到返回 null。 */
    fun jsonStringField(json: String, field: String): String? {
        val pattern = Regex(
            "\"" + Regex.escape(field) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"",
        )
        val raw = pattern.find(json)?.groupValues?.get(1) ?: return null
        return raw.replace("\\\"", "\"").replace("\\\\", "\\")
            .replace("\\n", "\n").replace("\\/", "/")
    }
}
