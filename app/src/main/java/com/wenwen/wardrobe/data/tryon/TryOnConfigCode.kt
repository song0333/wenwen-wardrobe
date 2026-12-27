package com.wenwen.wardrobe.data.tryon

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * 配置兑换码兑换（Issue #645 片 2 短码、片 3 扫码长码）：8 位数字
 * 短码与二维码里 22 位 base64url 长码向同一内置 rendezvous 地址
 * 兑换回签名配置原文，再走现有验签、连通性三步与原子替换。
 * 兑换通道只搬运，不产生信任；签名仍是唯一信任根。码与幂等键
 * 不进日志、不进界面文案（输码框本身除外），不落缓存。
 */
object TryOnConfigCode {
    /**
     * 短码兑换的内置 rendezvous 地址（Issue #645 裁决二）。
     *
     * 输短码时 App 还没有配置，必须预知去哪兑换，所以生产队列地址
     * 硬编码为常量。它不是凭据：兑换端点靠码本身加全局限速，地址
     * 进公开仓库与 APK 的代价只是扫描与限速压力。这与
     * workers/tryon-queue/wrangler.toml.example「域名未定前不硬编码」
     * 的旧口径冲突，取舍已登记 docs/SPEC-CHANGELOG.md：域名已实际
     * 定版 workers.dev，将来换自定义域名随新版 App 更新此常量，
     * 文件导入通道不受影响。兑换回的配置里 queue_url 仍以签名
     * 内容为准，与本地址是两回事，不互相替代。
     */
    const val RENDEZVOUS_BASE_URL: String =
        "https://wenwen-tryon-queue.songw183.workers.dev"

    const val REDEEM_PATH: String = "/v1/config-codes/redeem"
    const val SHORT_CODE_LENGTH: Int = 8

    /** 二维码长码长度：128 位随机数 base64url 无填充恰 22 字符。 */
    const val LONG_CODE_LENGTH: Int = 22

    /** 兑换响应上限，与配置原文 64KB 上限同口径，超了按连不上处理。 */
    const val MAX_RESPONSE_BYTES: Int = 64 * 1024

    private val SHORT_CODE_PATTERN = Regex("\\d{8}")
    private val LONG_CODE_PATTERN = Regex("[A-Za-z0-9_-]{22}")
    private val IDEMPOTENCY_KEY_PATTERN = Regex("[A-Za-z0-9_-]{22}")

    fun isValidShortCode(code: String): Boolean = SHORT_CODE_PATTERN.matches(code)

    fun isValidLongCode(code: String): Boolean = LONG_CODE_PATTERN.matches(code)

    fun isValidIdempotencyKey(key: String): Boolean =
        IDEMPOTENCY_KEY_PATTERN.matches(key)

    /**
     * 输码归一：只留数字、最多 8 位。粘贴「1234 5678」自动去空格，
     * 混入的其它字符一并去掉，不把格式错误留到兑换时才报。
     */
    fun normalizeShortCodeInput(raw: String): String =
        raw.filter { it.isDigit() }.take(SHORT_CODE_LENGTH)

    /** 4+4 分组显示：12345678 显示为「1234 5678」，不足 8 位只分已输入部分。 */
    fun formatShortCode(digits: String): String {
        val clean = normalizeShortCodeInput(digits)
        return if (clean.length <= 4) clean
        else clean.substring(0, 4) + " " + clean.substring(4)
    }

    /** 128 位随机幂等键，base64url 无填充恰 22 字符。 */
    fun newIdempotencyKey(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * 码的绑定哈希（Issue #645 终审 P2）：幂等暂存只绑哈希不存明文
     * 码，域分离串防与其它 SHA-256 用途混淆。同码同哈希可复用同键
     * 重试，改输新码哈希不同必须换新键，否则新码首兑带旧键会被
     * 服务端按异键重放拒掉。哈希落盘再加密存（见 TryOnSemiAutoStore），
     * 8 位码空间小，明文哈希可离线枚举，不裸存。
     */
    fun codeHash(kind: String, code: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(
            "wenwen-config-code-pending:v1:$kind:$code"
                .toByteArray(Charsets.UTF_8),
        )
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isValidCodeHash(hash: String): Boolean =
        hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }

    fun redeemRequestJson(kind: String, code: String, idempotencyKey: String): String =
        JSONObject()
            .put("kind", kind)
            .put("code", code)
            .put("idempotency_key", idempotencyKey)
            .toString()
}

/**
 * 待完成兑换的幂等暂存：kind 加码哈希加幂等键，私有存储跨进程
 * 死亡保留，不存明文码。服务端首次兑换成功后 10 分钟窗内只认
 * 同幂等键重试，App 被杀后换键会被拒，所以键必须在发请求前
 * 落盘；码哈希绑住这把键只给同一个码用，改输新码换新键。
 * toString 不带哈希与键内容。
 */
data class PendingConfigCodeRedeem(
    val kind: String,
    val codeHash: String,
    val idempotencyKey: String,
) {
    override fun toString(): String = "PendingConfigCodeRedeem(kind=$kind)"
}

/** 幂等暂存读写口，生产实现走私有目录加密落盘，单测注入替身。 */
interface PendingConfigCodeStore {
    fun loadPendingConfigCodeRedeem(): PendingConfigCodeRedeem?
    fun savePendingConfigCodeRedeem(pending: PendingConfigCodeRedeem)
    fun clearPendingConfigCodeRedeem()
}

/** 兑换传输口，单测注入假传输，不真联网。 */
fun interface ConfigCodeRedeemTransport {
    fun postRedeem(url: String, jsonBody: String): TryOnHttpResponse
}

/**
 * 生产兑换传输：只走 https、短超时、不跟随任何重定向（跨 host
 * 重定向会把码送去别的主机，一律不跟随，3xx 按连不上处理）、
 * 请求与响应都不落缓存，响应有界读 64KB 加一字节供上限判定。
 * 不带令牌与设备头，码本身是凭据。
 */
class HttpConfigCodeRedeemTransport : ConfigCodeRedeemTransport {
    override fun postRedeem(url: String, jsonBody: String): TryOnHttpResponse {
        require(url.startsWith("https://")) { "兑换地址必须走 HTTPS" }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            useCaches = false
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            setRequestProperty("User-Agent", "WenwenWardrobe-TryOnQueue")
        }
        try {
            val body = jsonBody.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream =
                if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (out.size() <= TryOnConfigCode.MAX_RESPONSE_BYTES) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: ByteArray(0)
            return TryOnHttpResponse(
                status = status,
                body = String(bytes, Charsets.UTF_8),
            )
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * 兑换码客户端（短码 kind=short、扫码长码 kind=qr 同一管线）。
 * 幂等键在发请求前暂存；终局失败（码无效或格式
 * 不对）当场清除，成功与可重试失败（限流、服务故障、网络、响应
 * 异常）保留同键：成功后还要过验签与连通性三步，任一步因网络
 * 失败时同码同键可在重试窗内再兑换，导入真正成功才由调用方
 * 清除（见 TryOnSemiAutoController）。
 */
class TryOnConfigCodeClient(
    private val transport: ConfigCodeRedeemTransport =
        HttpConfigCodeRedeemTransport(),
    private val pendingStore: PendingConfigCodeStore,
    private val rendezvousBaseUrl: String = TryOnConfigCode.RENDEZVOUS_BASE_URL,
    private val keyGenerator: () -> String = { TryOnConfigCode.newIdempotencyKey() },
) {
    sealed interface RedeemResult {
        /** 兑换回的签名配置原文。toString 不带原文与令牌。 */
        data class Ok(val configText: String) : RedeemResult {
            override fun toString(): String =
                "Ok(configBytes=${configText.toByteArray(Charsets.UTF_8).size})"
        }

        data class Failed(
            val failure: TryOnConfigImport.Failure,
            /** 终局失败清幂等暂存；可重试失败保留同键。 */
            val terminal: Boolean,
        ) : RedeemResult
    }

    fun redeemShortCode(code: String): RedeemResult = redeem(KIND_SHORT, code)

    /** 扫码长码兑换（kind=qr），幂等口径与短码一致：绑码哈希。 */
    fun redeemQrCode(code: String): RedeemResult = redeem(KIND_QR, code)

    private fun redeem(kind: String, code: String): RedeemResult {
        val formatOk = when (kind) {
            KIND_SHORT -> TryOnConfigCode.isValidShortCode(code)
            KIND_QR -> TryOnConfigCode.isValidLongCode(code)
            else -> false
        }
        if (!formatOk) {
            // 本地格式不对不发请求，也不清已有暂存（可能是上一次
            // 可重试失败留下的同键重试机会）。
            return RedeemResult.Failed(invalidFailure(kind), terminal = true)
        }
        // 同码重试复用同键；改输新码哈希不同，生成新键覆盖暂存，
        // 不让新码首兑带上旧码的键被服务端按异键重放拒掉（P2）。
        val codeHash = TryOnConfigCode.codeHash(kind, code)
        val pending = pendingStore.loadPendingConfigCodeRedeem()
            ?.takeIf {
                it.kind == kind &&
                    it.codeHash == codeHash &&
                    TryOnConfigCode.isValidIdempotencyKey(it.idempotencyKey)
            }
            ?: PendingConfigCodeRedeem(
                kind, codeHash, keyGenerator(),
            ).also {
                pendingStore.savePendingConfigCodeRedeem(it)
            }
        val response = try {
            transport.postRedeem(
                rendezvousBaseUrl.trimEnd('/') + TryOnConfigCode.REDEEM_PATH,
                TryOnConfigCode.redeemRequestJson(
                    kind, code, pending.idempotencyKey,
                ),
            )
        } catch (e: Exception) {
            // 超时、断网、DNS 等一律同文案，保留同键重试。
            return RedeemResult.Failed(
                TryOnConfigImport.Failure.CODE_UNREACHABLE, terminal = false,
            )
        }
        if (response.body.toByteArray(Charsets.UTF_8).size >
            TryOnConfigCode.MAX_RESPONSE_BYTES
        ) {
            return RedeemResult.Failed(
                TryOnConfigImport.Failure.CODE_UNREACHABLE, terminal = false,
            )
        }
        return when (response.status) {
            200 -> {
                val configText = runCatching {
                    JSONObject(response.body).opt("config") as? String
                }.getOrNull()
                if (configText.isNullOrEmpty()) {
                    // 响应形状不对：服务端可能已记兑换，保留同键重试。
                    RedeemResult.Failed(
                        TryOnConfigImport.Failure.CODE_UNREACHABLE,
                        terminal = false,
                    )
                } else {
                    RedeemResult.Ok(configText)
                }
            }
            // 码错、过期、已用、已撤销服务端同形 404，不区分。
            400, 404 -> {
                pendingStore.clearPendingConfigCodeRedeem()
                RedeemResult.Failed(invalidFailure(kind), terminal = true)
            }
            429 -> RedeemResult.Failed(
                TryOnConfigImport.Failure.CODE_RATE_LIMITED, terminal = false,
            )
            // 503 服务故障与其它状态（含未跟随的 3xx）都可重试。
            else -> RedeemResult.Failed(
                TryOnConfigImport.Failure.CODE_UNREACHABLE, terminal = false,
            )
        }
    }

    private fun invalidFailure(kind: String): TryOnConfigImport.Failure =
        if (kind == KIND_QR) {
            TryOnConfigImport.Failure.QR_CODE_INVALID
        } else {
            TryOnConfigImport.Failure.CODE_INVALID
        }

    companion object {
        const val KIND_SHORT: String = "short"
        const val KIND_QR: String = "qr"
    }
}
