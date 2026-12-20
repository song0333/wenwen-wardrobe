package com.wenwen.wardrobe.data.tryon

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** 队列 HTTP 响应。body 只在成功或错误 JSON 时有，图片走 bytes。 */
data class TryOnHttpResponse(
    val status: Int,
    val body: String = "",
    val bytes: ByteArray = ByteArray(0),
    val contentType: String? = null,
    val sha256Header: String? = null,
    /** 429 时服务端给的等待秒数，轮询退避以它为下限。 */
    val retryAfterSeconds: Long? = null,
) {
    val isSuccess: Boolean get() = status in 200..299
    val errorCode: String? get() = TryOnSemiAuto.jsonStringField(body, "code")
    val remoteState: TryOnRemoteState?
        get() = TryOnRemoteState.fromWireName(TryOnSemiAuto.jsonStringField(body, "status"))
}

/** 传输层接口，单测注入替身，不真联网。 */
interface TryOnTransport {
    fun postMultipart(
        url: String,
        token: String,
        metaJson: String,
        photos: List<TryOnSemiAuto.UploadPhoto>,
    ): TryOnHttpResponse

    fun get(url: String, token: String, acceptBytes: Boolean): TryOnHttpResponse
    fun postEmpty(url: String, token: String): TryOnHttpResponse

    /** JSON 请求（同意登记、标记清单核对、撤销），不带照片字节。 */
    fun postJson(url: String, token: String, json: String): TryOnHttpResponse

    /**
     * 带指定文件字段名的 multipart（单张标记补传的字段名是 photo，
     * 不是建请求的 photoN）。默认实现退回 photoN 命名，生产传输覆盖。
     */
    fun postMultipartFields(
        url: String,
        token: String,
        metaJson: String,
        fields: List<Pair<String, TryOnSemiAuto.UploadPhoto>>,
    ): TryOnHttpResponse = postMultipart(url, token, metaJson, fields.map { it.second })
}

/** 生产传输：HttpURLConnection，只走 HTTPS 地址校验后的配置，不跟随重定向到明文。 */
class HttpTryOnTransport : TryOnTransport {
    override fun postMultipart(
        url: String,
        token: String,
        metaJson: String,
        photos: List<TryOnSemiAuto.UploadPhoto>,
    ): TryOnHttpResponse = postMultipartFields(
        url, token, metaJson,
        photos.mapIndexed { index, photo -> "photo$index" to photo },
    )

    override fun postMultipartFields(
        url: String,
        token: String,
        metaJson: String,
        fields: List<Pair<String, TryOnSemiAuto.UploadPhoto>>,
    ): TryOnHttpResponse {
        val boundary = "wenwen-" + UUID.randomUUID().toString().replace("-", "")
        val payload = ByteArrayOutputStream()
        fun write(text: String) = payload.write(text.toByteArray(Charsets.UTF_8))
        write("--$boundary\r\nContent-Disposition: form-data; name=\"meta\"\r\n" +
            "Content-Type: application/json\r\n\r\n$metaJson\r\n")
        fields.forEach { (field, photo) ->
            val type = TryOnSemiAuto.detectImageType(photo.bytes) ?: "application/octet-stream"
            val ext = TryOnSemiAuto.extensionFor(type)
            write("--$boundary\r\nContent-Disposition: form-data; name=\"$field\"; " +
                "filename=\"$field.$ext\"\r\nContent-Type: $type\r\n\r\n")
            payload.write(photo.bytes)
            write("\r\n")
        }
        write("--$boundary--\r\n")
        val connection = open(url, token, readTimeoutMs = 120_000)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        val body = payload.toByteArray()
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return readResponse(connection, acceptBytes = false)
    }

    override fun get(url: String, token: String, acceptBytes: Boolean): TryOnHttpResponse {
        val connection = open(url, token, readTimeoutMs = 30_000)
        connection.requestMethod = "GET"
        return readResponse(connection, acceptBytes)
    }

    override fun postEmpty(url: String, token: String): TryOnHttpResponse {
        val connection = open(url, token, readTimeoutMs = 30_000)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        val body = "{}".toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return readResponse(connection, acceptBytes = false)
    }

    override fun postJson(url: String, token: String, json: String): TryOnHttpResponse {
        val connection = open(url, token, readTimeoutMs = 30_000)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        val body = json.toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return readResponse(connection, acceptBytes = false)
    }

    private fun open(url: String, token: String, readTimeoutMs: Int): HttpURLConnection {
        require(url.startsWith("https://")) { "队列地址必须走 HTTPS" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("User-Agent", "WenwenWardrobe-TryOnQueue")
            setRequestProperty("Accept", "application/json, image/*")
        }
    }

    private fun readResponse(connection: HttpURLConnection, acceptBytes: Boolean): TryOnHttpResponse {
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    // 结果图上限 8MB，超了就停，不整包驻留无限数据。
                    if (out.size() > TryOnSemiAuto.MAX_RESULT_BYTES + 1024 * 1024) break
                }
                out.toByteArray()
            } ?: ByteArray(0)
            return TryOnHttpResponse(
                status = status,
                body = if (acceptBytes && status in 200..299) "" else String(bytes, Charsets.UTF_8),
                bytes = if (acceptBytes) bytes else ByteArray(0),
                contentType = connection.contentType,
                sha256Header = connection.getHeaderField("x-content-sha256"),
                retryAfterSeconds = connection.getHeaderField("Retry-After")
                    ?.trim()?.toLongOrNull(),
            )
        } finally {
            connection.disconnect()
        }
    }
}

/** App 侧队列接口（契约第 4 节），地址和令牌来自本地配置。 */
class TryOnSemiAutoClient(
    private val config: () -> TryOnSemiAuto.Config,
    private val transport: TryOnTransport = HttpTryOnTransport(),
    /** 本机随机队列设备标识，服务端同意与标记归属靠它核对。 */
    private val deviceId: () -> String = { "" },
) {
    private fun base(): String = TryOnSemiAuto.normalizedBaseUrl(config().baseUrl)
    private fun token(): String = config().token.trim()
    fun deviceId(): String = deviceId.invoke()

    fun createRequest(
        requestId: String,
        outfitId: String,
        itemNames: List<String>,
        photos: List<TryOnSemiAuto.UploadPhoto>,
    ): TryOnHttpResponse = transport.postMultipart(
        url = "${base()}/v1/requests",
        token = token(),
        metaJson = TryOnSemiAuto.metaJson(requestId, outfitId, itemNames, photos, deviceId()),
        photos = photos,
    )

    fun fetchStatus(requestId: String): TryOnHttpResponse =
        transport.get("${base()}/v1/requests/$requestId", token(), acceptBytes = false)

    fun downloadResult(requestId: String): TryOnHttpResponse =
        transport.get("${base()}/v1/requests/$requestId/result", token(), acceptBytes = true)

    fun ack(requestId: String): TryOnHttpResponse =
        transport.postEmpty("${base()}/v1/requests/$requestId/ack", token())

    fun cancel(requestId: String): TryOnHttpResponse =
        transport.postEmpty("${base()}/v1/requests/$requestId/cancel", token())

    /**
     * 带标记清单建请求：与现有 POST /v1/requests 同一入口同形扩展。
     * inlinePhotos 只含没走缓存的照片，字段名与 entries 里的 field 对齐；
     * 全部命中缓存时 inlinePhotos 为空，只发 meta 清单。
     */
    fun createRequestWithEntries(
        requestId: String,
        outfitId: String,
        itemNames: List<String>,
        entries: List<TryOnSemiAuto.PhotoEntry>,
        inlinePhotos: List<TryOnSemiAuto.UploadPhoto>,
    ): TryOnHttpResponse = transport.postMultipart(
        url = "${base()}/v1/requests",
        token = token(),
        metaJson = TryOnSemiAuto.metaJsonWithEntries(requestId, outfitId, itemNames, entries, deviceId()),
        photos = inlinePhotos,
    )

    /**
     * 登记服务端同意（POST /v1/consent）。queue 是文案 v1，
     * marker_person/marker_item 是 v2，版本不同分次调用。
     * 只发设备标识与作用域，不发照片。
     */
    fun grantConsent(scopes: List<String>, version: Int): TryOnHttpResponse =
        transport.postJson(
            "${base()}/v1/consent",
            token(),
            TryOnSemiAuto.consentGrantJson(deviceId(), scopes, version),
        )

    /** 撤回服务端同意（POST /v1/consent/revoke），scope 为空撤全部。 */
    fun revokeConsent(scope: String?): TryOnHttpResponse =
        transport.postJson(
            "${base()}/v1/consent/revoke",
            token(),
            TryOnSemiAuto.consentRevokeJson(deviceId(), scope),
        )

    /** 增量清单核对（POST /v1/markers/check）：服务端回 hits/missing。 */
    fun checkMarkers(markers: List<TryOnPhotoMarker>): TryOnHttpResponse =
        transport.postJson(
            "${base()}/v1/markers/check",
            token(),
            TryOnSemiAuto.cacheCheckJson(deviceId(), markers),
        )

    /**
     * 单张标记补传（POST /v1/markers，文件字段 photo）。
     * 服务端确认后回 markerId 与 expiresAt（ISO）。
     */
    fun uploadMarker(
        marker: TryOnPhotoMarker,
        photo: TryOnSemiAuto.UploadPhoto,
    ): TryOnHttpResponse = transport.postMultipartFields(
        url = "${base()}/v1/markers",
        token = token(),
        metaJson = TryOnSemiAuto.markerUploadMetaJson(deviceId(), marker, photo),
        fields = listOf("photo" to photo),
    )

    /**
     * 撤销单个标记（POST /v1/markers/:markerId/revoke）。
     * 回 deletionPending 表示还有在途请求引用、对象待清扫补删；
     * 404 表示服务端已无此标记，按已删除确认处理。
     */
    fun revokeMarker(markerId: String): TryOnHttpResponse =
        transport.postJson(
            "${base()}/v1/markers/$markerId/revoke",
            token(),
            TryOnSemiAuto.markerRevokeJson(deviceId()),
        )
}
