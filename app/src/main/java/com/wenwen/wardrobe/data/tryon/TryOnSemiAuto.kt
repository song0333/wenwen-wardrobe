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

    /** 队列配置。地址与令牌由用户在设置里填入，源码不写死生产地址和令牌。 */
    data class Config(val baseUrl: String, val token: String) {
        val isConfigured: Boolean get() = validateBaseUrl(baseUrl) == null && token.isNotBlank()
    }

    /** 只走 HTTPS；返回错误说明，合法返回 null。 */
    fun validateBaseUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return "还没填队列地址"
        val uri = try {
            URI(value)
        } catch (e: Exception) {
            return "队列地址格式不对"
        }
        if (uri.scheme != "https") return "队列地址必须以 https:// 开头"
        if (uri.host.isNullOrBlank()) return "队列地址缺少域名"
        if (uri.userInfo != null) return "队列地址里不要带账号密码"
        if (uri.query != null || uri.fragment != null) return "队列地址不要带参数"
        return null
    }

    fun normalizedBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    data class UploadPhoto(
        val role: String, // person 或 item
        val bytes: ByteArray,
        val sha256: String = sha256Hex(bytes),
    ) {
        override fun equals(other: Any?): Boolean =
            other is UploadPhoto && role == other.role && sha256 == other.sha256
        override fun hashCode(): Int = 31 * role.hashCode() + sha256.hashCode()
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
     */
    fun metaJson(requestId: String, outfitId: String, itemNames: List<String>, photos: List<UploadPhoto>): String {
        val note = ("单品：" + itemNames.joinToString("、")).take(200)
        return buildString {
            append("{\"id\":").append(jsonQuote(requestId))
            if (outfitId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
                append(",\"outfitId\":").append(jsonQuote(outfitId))
            }
            append(",\"note\":").append(jsonQuote(note))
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

    /** 上传内容指纹：角色与照片哈希序列的哈希，重试同 id 必须一致。 */
    fun uploadContentHash(photos: List<UploadPhoto>): String =
        sha256Hex(
            photos.joinToString("|") { "${it.role}:${it.sha256}" }
                .toByteArray(Charsets.UTF_8),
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
            "队列令牌不对或已失效，照片还没发出去。到隐私与数据里检查令牌，也可以改走手动转发"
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
