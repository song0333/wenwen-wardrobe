package com.wenwen.wardrobe.data.tryon

import com.wenwen.wardrobe.crypto.Ed25519Verify
import org.json.JSONObject
import java.net.URI
import java.time.Instant
import java.util.Base64

/**
 * 试穿配置文件 `.wenwen-tryon` 导入（Issue #402）。
 *
 * 文件是 JSON，字段固定九个，`signature` 是 Ed25519 签名，签名对象是
 * 除 signature 外全部字段的规范化行格式（见 [canonicalBytes]）。
 * 私钥只在 Marley 侧保管，不进 App、仓库、聊天和备份；App 只内置
 * 受信公钥，按 `key_id` 选钥验签。无签名、签名错、未知 key_id
 * 一律拒绝，现有配置原样保留。配置文件不含同意状态，导入不等于同意。
 */
object TryOnConfigImport {
    const val FORMAT_VERSION: Int = 1
    const val ISSUER: String = "wenwen-tryon-marley"
    const val MAX_FILE_BYTES: Int = 64 * 1024
    const val MIN_TOKEN_LENGTH: Int = 16
    const val IMPORT_WINDOW_MILLIS: Long = 72L * 60 * 60 * 1000
    const val CONFIG_VALIDITY_MILLIS: Long = 90L * 24 * 60 * 60 * 1000
    const val EXPIRY_REMINDER_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

    /** 内置受信公钥（Ed25519 X.509 SPKI base64），key_id 轮换随新版更新。 */
    val TRUSTED_PUBLIC_KEYS: Map<String, String> = mapOf(
        "tryon-config-2026-12-a" to
            "MCowBQYDK2VwAyEAZFO7bPMwygM6/9WZIdUZORkY2P8g7E1vogXEYbFeL+c=",
    )

    private val FIELDS = listOf(
        "format_version", "issuer", "key_id", "issued_at", "import_deadline",
        "expires_at", "queue_url", "app_token", "signature",
    )
    private val ID_PATTERN = Regex("[A-Za-z0-9._-]{1,64}")
    private val TIME_PATTERN =
        Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?Z")

    /** 失败分类，文案分开写、人话表达，不带令牌内容。 */
    enum class Failure(val title: String, val detail: String) {
        FILE_DAMAGED(
            "配置文件读不出来",
            "这个文件损坏了，或者不是试穿配置文件。确认选对了文件，再重试。",
        ),
        FORMAT_TOO_NEW(
            "配置文件版本太新",
            "这个文件需要更新版本的 App 才能导入。先升级 App，再重试。",
        ),
        SIGNATURE_INVALID(
            "签名验证不过",
            "这个文件不可信，可能被改过或不是 Marley 生成的。不要导入，联系 Marley 重新生成。",
        ),
        UNKNOWN_KEY(
            "配置文件不认识",
            "这个文件不是给当前版本用的，可能太旧或太新。先升级 App，再联系 Marley 重新生成。",
        ),
        IMPORT_WINDOW_PASSED(
            "导入时间已过",
            "这个文件已经过了 72 小时导入期限。联系 Marley 重新生成一份再导入。",
        ),
        CONFIG_EXPIRED(
            "配置已过期",
            "这份配置的有效期已经结束。联系 Marley 重新生成一份再导入。",
        ),
        ADDRESS_UNREACHABLE(
            "地址连不上",
            "连不上队列服务，可能是网络问题，也可能是地址不对。检查网络后重试。",
        ),
        SERVICE_UNSUPPORTED(
            "队列服务版本不支持",
            "这个地址能连上，但服务还不支持连接测试。联系 Marley 更新队列服务后再导入。",
        ),
        TOKEN_INVALID(
            "令牌无效",
            "队列服务不认这份配置里的令牌，可能已经轮换。联系 Marley 重新生成配置文件。",
        ),
        TOKEN_ROLE(
            "令牌角色不对",
            "这份配置里的令牌不是 App 用的令牌。联系 Marley 重新生成配置文件。",
        ),
        QUEUE_UNAVAILABLE(
            "队列暂不可用",
            "队列服务暂时不能接收新请求。可以稍后重试，或先用手动转发。",
        ),
        RATE_LIMITED(
            "测试太频繁",
            "刚才测试次数太多了。稍等一会儿再重试。",
        ),
        // 短码兑换失败（Issue #645 片 2），与文件导入失败共用弹窗与
        // 旧配置保留语义，文案不带内部词、不区分码错与过期。
        CODE_INVALID(
            "短码无效或已过期",
            "这个短码用不了，可能输错了，或者已经过期。核对后重试，或联系 Marley 重新发一个。",
        ),
        CODE_RATE_LIMITED(
            "尝试太频繁",
            "刚才尝试太多次了。稍等一会儿再试。",
        ),
        CODE_UNREACHABLE(
            "连不上兑换服务",
            "现在连不上兑换服务。检查网络后重试。",
        ),
        // 扫码导入失败（Issue #645 片 3）：与短码、文件导入共用
        // 失败弹窗与旧配置保留语义；非法载荷明说不是本 App 的
        // 配置二维码，不打开浏览器、不跳转。
        QR_CODE_INVALID(
            "二维码无效或已过期",
            "这个二维码用不了，可能已经过期。联系 Marley 重新发一个，" +
                "或改用输入短码、导入配置文件。",
        ),
        QR_NOT_CONFIG(
            "这不是文文衣橱的配置二维码",
            "这张图里的二维码不是试穿配置二维码。确认选的是 Marley 发的" +
                "配置二维码，或改用输入短码、导入配置文件。",
        ),
        QR_NOT_FOUND(
            "没找到二维码",
            "这张图里没识别出二维码。换一张更清楚、二维码完整的图，" +
                "或改用输入短码、导入配置文件。",
        ),
    }

    /** 校验通过的暂存配置。只在内存里，连通性三步全绿才写入替换旧配置。 */
    data class StagedConfig(
        val issuer: String,
        val keyId: String,
        val queueUrl: String,
        val token: String,
        val expiresAtMillis: Long,
    ) {
        val tokenTail: String get() = token.takeLast(4)
        val hostLabel: String
            get() {
                val uri = runCatching { URI(queueUrl) }.getOrNull()
                val host = uri?.host ?: queueUrl
                val port = uri?.port ?: -1
                return if (port > 0) "$host:$port" else host
            }

        fun toConfig(): TryOnSemiAuto.Config = TryOnSemiAuto.Config(
            baseUrl = queueUrl,
            token = token,
            expiresAtMillis = expiresAtMillis,
            keyId = keyId,
            issuer = issuer,
        )
    }

    sealed interface ParseResult {
        data class Ok(val staged: StagedConfig) : ParseResult
        data class Failed(val failure: Failure) : ParseResult
    }

    /**
     * 解析顺序：大小上限 → JSON 解析 → 字段齐全与类型 → format_version
     * → 验签 → 地址规则 → 令牌 → import_deadline → expires_at。
     * 任一步失败只回分类，不触碰现有配置。
     */
    fun parse(
        bytes: ByteArray,
        nowMillis: Long,
        trustedKeys: Map<String, String> = TRUSTED_PUBLIC_KEYS,
    ): ParseResult {
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        val text = String(bytes, Charsets.UTF_8)
        // 重复字段拒绝：解析器静默覆盖会让验签对象与使用对象有歧义。
        for (field in FIELDS) {
            val occurrences = Regex(
                "\"" + field + "\"\\s*:",
            ).findAll(text).count()
            if (occurrences != 1) {
                return ParseResult.Failed(Failure.FILE_DAMAGED)
            }
        }
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        val keys = json.keys().asSequence().toSet()
        if (keys != FIELDS.toSet()) return ParseResult.Failed(Failure.FILE_DAMAGED)
        val versionRaw = json.opt("format_version")
        val formatVersion = (versionRaw as? Number)?.takeIf {
            it.toDouble() == it.toInt().toDouble()
        }?.toInt() ?: return ParseResult.Failed(Failure.FILE_DAMAGED)
        fun stringField(name: String): String? =
            (json.opt(name) as? String)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } }
        val issuer = stringField("issuer")
        val keyId = stringField("key_id")
        val issuedAt = stringField("issued_at")
        val importDeadline = stringField("import_deadline")
        val expiresAt = stringField("expires_at")
        val queueUrl = stringField("queue_url")
        val appToken = stringField("app_token")
        val signature = stringField("signature")
        if (issuer == null || keyId == null || issuedAt == null ||
            importDeadline == null || expiresAt == null || queueUrl == null ||
            appToken == null || signature == null
        ) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        if (formatVersion != FORMAT_VERSION) {
            return ParseResult.Failed(
                if (formatVersion > FORMAT_VERSION) Failure.FORMAT_TOO_NEW
                else Failure.FILE_DAMAGED,
            )
        }
        if (issuer != ISSUER || !ID_PATTERN.matches(keyId)) {
            return ParseResult.Failed(Failure.UNKNOWN_KEY)
        }
        val publicKey = trustedKeys[keyId]
            ?: return ParseResult.Failed(Failure.UNKNOWN_KEY)
        val canonical = canonicalBytes(
            formatVersion, issuer, keyId, issuedAt, importDeadline,
            expiresAt, queueUrl, appToken,
        )
        if (!verifySignature(canonical, signature, publicKey)) {
            return ParseResult.Failed(Failure.SIGNATURE_INVALID)
        }
        if (TryOnSemiAuto.validateBaseUrl(queueUrl) != null ||
            queueUrl != queueUrl.trim()
        ) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        if (appToken.length < MIN_TOKEN_LENGTH || appToken.length > 512 ||
            appToken.any { it.isWhitespace() || it == '"' || it == '\\' }
        ) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        val issuedMillis = parseTime(issuedAt)
        val deadlineMillis = parseTime(importDeadline)
        val expiresMillis = parseTime(expiresAt)
        if (issuedMillis == null || deadlineMillis == null || expiresMillis == null) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        // 时间跨度按定版口径严格封顶，不给容差：签名方写超了也拒绝，
        // 不让一份文件把导入窗或有效期拉长。时钟偏差只容忍签发时间
        // 略在未来 5 分钟内。
        if (issuedMillis > nowMillis + 5L * 60 * 1000 ||
            deadlineMillis < issuedMillis ||
            deadlineMillis > issuedMillis + IMPORT_WINDOW_MILLIS ||
            expiresMillis <= issuedMillis ||
            expiresMillis > issuedMillis + CONFIG_VALIDITY_MILLIS
        ) {
            return ParseResult.Failed(Failure.FILE_DAMAGED)
        }
        if (nowMillis > deadlineMillis) {
            return ParseResult.Failed(Failure.IMPORT_WINDOW_PASSED)
        }
        if (nowMillis >= expiresMillis) {
            return ParseResult.Failed(Failure.CONFIG_EXPIRED)
        }
        return ParseResult.Ok(
            StagedConfig(
                issuer = issuer,
                keyId = keyId,
                queueUrl = TryOnSemiAuto.normalizedBaseUrl(queueUrl),
                token = appToken,
                expiresAtMillis = expiresMillis,
            ),
        )
    }

    /**
     * 规范化签名串：首行固定标识，其后按固定字段顺序逐行 key=value，
     * UTF-8，末尾换行。全部值已校验不含控制字符，行格式无歧义；
     * 生成侧（Marley 仓外脚本）必须逐字节一致。
     */
    fun canonicalBytes(
        formatVersion: Int,
        issuer: String,
        keyId: String,
        issuedAt: String,
        importDeadline: String,
        expiresAt: String,
        queueUrl: String,
        appToken: String,
    ): ByteArray = buildString {
        append("wenwen-tryon-config-v1\n")
        append("format_version=").append(formatVersion).append('\n')
        append("issuer=").append(issuer).append('\n')
        append("key_id=").append(keyId).append('\n')
        append("issued_at=").append(issuedAt).append('\n')
        append("import_deadline=").append(importDeadline).append('\n')
        append("expires_at=").append(expiresAt).append('\n')
        append("queue_url=").append(queueUrl).append('\n')
        append("app_token=").append(appToken).append('\n')
    }.toByteArray(Charsets.UTF_8)

    /**
     * Bundled verification (Issue #603): the platform KeyFactory
     * Ed25519 path is not guaranteed by Android and breaks on some
     * OEM providers, so it must not adjudicate.
     */
    fun verifySignature(
        canonical: ByteArray,
        signatureBase64: String,
        publicKeySpkiBase64: String,
    ): Boolean = runCatching {
        val signatureBytes = Base64.getDecoder().decode(signatureBase64.trim())
        val spki = Base64.getDecoder().decode(publicKeySpkiBase64)
        val rawKey = Ed25519Verify.rawPublicKeyFromSpki(spki) ?: return false
        Ed25519Verify.verify(rawKey, canonical, signatureBytes)
    }.getOrDefault(false)

    private fun parseTime(raw: String): Long? {
        if (!TIME_PATTERN.matches(raw)) return null
        return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
    }

    /** 已导入配置的过期状态。手动配置无有效期，恒为可用。 */
    enum class ConfigFreshness { NOT_CONFIGURED, ACTIVE, EXPIRING_SOON, EXPIRED }

    fun freshness(config: TryOnSemiAuto.Config, nowMillis: Long): ConfigFreshness {
        if (!config.isConfigured) return ConfigFreshness.NOT_CONFIGURED
        val expiresAt = config.expiresAtMillis ?: return ConfigFreshness.ACTIVE
        return when {
            nowMillis >= expiresAt -> ConfigFreshness.EXPIRED
            expiresAt - nowMillis <= EXPIRY_REMINDER_MILLIS ->
                ConfigFreshness.EXPIRING_SOON
            else -> ConfigFreshness.ACTIVE
        }
    }

    /** 连通性三步结果。stepStates 三项依次为地址可达、令牌有效、队列健康。 */
    data class HealthResult(
        val stepStates: List<Boolean>,
        val failure: Failure?,
    ) {
        val allPassed: Boolean get() = failure == null && stepStates.all { it }
    }

    /**
     * 健康检查响应映射（GET /v1/health 只读端点）：
     * 连不上/超时停第一步，401/403 停第二步，503/限流停第三步，
     * 200 且 status=available 三步全过。404 是旧服务没有这个端点，
     * 停第一步并明说服务版本不支持，不误报地址或令牌问题。
     */
    fun mapHealth(status: Int?, body: String): HealthResult = when {
        status == null ->
            HealthResult(listOf(false, false, false), Failure.ADDRESS_UNREACHABLE)
        status == 404 ->
            HealthResult(listOf(false, false, false), Failure.SERVICE_UNSUPPORTED)
        status == 401 ->
            HealthResult(listOf(true, false, false), Failure.TOKEN_INVALID)
        status == 403 ->
            HealthResult(listOf(true, false, false), Failure.TOKEN_ROLE)
        status == 429 ->
            HealthResult(listOf(true, true, false), Failure.RATE_LIMITED)
        status == 503 ->
            HealthResult(listOf(true, true, false), Failure.QUEUE_UNAVAILABLE)
        status == 200 &&
            TryOnSemiAuto.jsonStringField(body, "status") == "available" ->
            HealthResult(listOf(true, true, true), null)
        status in 200..299 ->
            HealthResult(listOf(true, true, false), Failure.QUEUE_UNAVAILABLE)
        status >= 500 ->
            HealthResult(listOf(true, true, false), Failure.QUEUE_UNAVAILABLE)
        else ->
            HealthResult(listOf(true, false, false), Failure.TOKEN_INVALID)
    }

    /** 失败页第二段：明示旧配置状态。出口按钮由界面给重试与手动填写。 */
    fun preservedNote(hadConfig: Boolean): String =
        if (hadConfig) {
            "当前配置没有被替换，旧配置仍可用，你仍可继续使用之前的队列配置。"
        } else {
            "当前仍为未配置，没有写入任何配置。"
        }
}
