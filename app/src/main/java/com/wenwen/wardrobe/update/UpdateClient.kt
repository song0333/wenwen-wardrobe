package com.wenwen.wardrobe.update

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * 传输层抽象，单测用假传输层注入，不碰真实网络。
 * 实现负责跟随并校验重定向，返回最终状态码与响应流；
 * 连接类失败抛 IOException，由客户端按传输失败分类切源。
 */
interface UpdateTransport {
    fun open(
        url: URI,
        config: UpdateSourceConfig,
        timeouts: UpdateTimeouts,
    ): UpdateTransportResponse
}

class UpdateTransportResponse(
    val statusCode: Int,
    val body: InputStream?,
    private val onClose: () -> Unit = {},
) : Closeable {
    override fun close() {
        runCatching { body?.close() }
        onClose()
    }
}

/** 重定向不合法或超限，归传输失败切备用源，不跟随目标。 */
class UpdateRedirectException(message: String) : IOException(message)

/**
 * 公开更新渠道的网络读取和安装包下载。所有结果先校验，再交给界面安装。
 *
 * 184a 核心段（Issue #184）：新增带源配置的 fetch/download，
 * 用户选源优先、传输失败自动切备用、校验失败直接失败不切源掩盖；
 * 旧签名保持 GitHub 单源行为不变，设置与宿主接线在 184b。
 * 签名、哈希、包名、证书校验一律不放松（证书在 UpdateInstaller）。
 */
class UpdateClient(
    private val manifestPublicKeySpkiBase64: String =
        UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    private val transport: UpdateTransport = HttpUpdateTransport(),
    private val timeoutsFor: (UpdateSourceKind, UpdateRequestKind) -> UpdateTimeouts =
        ::defaultUpdateTimeouts,
) {
    /** 旧入口：GitHub 单源，失败抛异常，行为与 184a 之前一致。 */
    fun fetchManifest(
        channel: UpdateChannel,
        deviceSdk: Int,
    ): UpdateManifest =
        when (
            val result = fetchFrom(
                listOf(UpdateSourceConfig.Github),
                channel,
                deviceSdk,
                legacyGithubOnly = true,
            )
        ) {
            is UpdateFetchResult.Success -> result.manifest
            is UpdateFetchResult.TransportFailure ->
                throw IOException(result.reason)
            is UpdateFetchResult.ValidationFailure ->
                throw IllegalArgumentException(result.reason)
        }

    /**
     * 按源配置检查更新：选源优先，其余主源、GitHub 兜底。
     * 只对传输失败（DNS、超时、断开、5xx、404 等）切源；
     * 签名、清单字段与 URL 校验失败直接返回不切源。
     */
    fun fetch(
        channel: UpdateChannel,
        deviceSdk: Int,
        config: UpdateSourceConfig,
    ): UpdateFetchResult {
        val normalized = try {
            config.normalized()
        } catch (error: IllegalArgumentException) {
            return UpdateFetchResult.ValidationFailure(
                config.kind,
                error.message ?: "更新源配置无效",
            )
        }
        return fetchFrom(normalized.attemptOrder(), channel, deviceSdk)
    }

    private fun fetchFrom(
        attempts: List<UpdateSourceConfig>,
        channel: UpdateChannel,
        deviceSdk: Int,
        legacyGithubOnly: Boolean = false,
    ): UpdateFetchResult {
        val failures = mutableListOf<UpdateSourceFailure>()
        for (config in attempts) {
            try {
                // apkUrl 按用户选源校验，不按实际取清单的备用源校验，
                // 自定义形态地址切到备用源取清单时不误拒。
                val manifest = fetchFromSource(
                    config,
                    attempts.first(),
                    channel,
                    deviceSdk,
                    legacyGithubOnly,
                )
                return UpdateFetchResult.Success(manifest, config.kind, config)
            } catch (error: UpdateValidationException) {
                return UpdateFetchResult.ValidationFailure(
                    config.kind,
                    error.message ?: "更新清单校验失败",
                )
            } catch (error: UpdateTransportFailureException) {
                failures += UpdateSourceFailure(
                    config.kind,
                    error.message ?: "暂时没连上更新服务",
                )
            }
        }
        val last = failures.last()
        return UpdateFetchResult.TransportFailure(last.source, last.reason, failures)
    }

    private fun fetchFromSource(
        config: UpdateSourceConfig,
        validationConfig: UpdateSourceConfig,
        channel: UpdateChannel,
        deviceSdk: Int,
        legacyGithubOnly: Boolean,
    ): UpdateManifest {
        val timeouts = timeoutsFor(config.kind, UpdateRequestKind.Manifest)
        val manifestBytes = getBytes(
            URI(UpdateChannelConfig.manifestUrl(config, channel)),
            config,
            timeouts,
            MAX_MANIFEST_BYTES,
            "更新清单过大",
        )
        val signature = getBytes(
            URI(UpdateChannelConfig.signatureUrl(config, channel)),
            config,
            timeouts,
            MAX_SIGNATURE_BYTES,
            "更新签名过大",
        ).toString(Charsets.UTF_8)
        if (
            !UpdateCrypto.verifyManifestSignature(
                manifestBytes,
                signature,
                manifestPublicKeySpkiBase64,
            )
        ) {
            throw UpdateValidationException("更新清单签名校验失败")
        }
        val manifest = try {
            UpdateManifest.parse(manifestBytes)
        } catch (error: Exception) {
            throw UpdateValidationException("更新清单格式无效")
        }
        try {
            if (legacyGithubOnly) {
                // 旧入口保持原接受范围：apkUrl 只收 GitHub 地址。
                manifest.validate(
                    UpdateChannelConfig.PACKAGE_NAME,
                    channel,
                    deviceSdk,
                )
            } else {
                manifest.validate(
                    UpdateChannelConfig.PACKAGE_NAME,
                    channel,
                    deviceSdk,
                    validationConfig,
                )
            }
        } catch (error: IllegalArgumentException) {
            throw UpdateValidationException(error.message ?: "更新清单校验失败")
        }
        return manifest
    }

    /** 旧入口：GitHub 单源下载，失败抛异常，行为与 184a 之前一致。 */
    fun downloadApk(
        manifest: UpdateManifest,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File =
        when (
            val result = downloadFrom(
                listOf(UpdateSourceConfig.Github),
                manifest,
                destination,
                onProgress,
            )
        ) {
            is UpdateDownloadResult.Success -> result.file
            is UpdateDownloadResult.TransportFailure ->
                throw IOException(result.reason)
            is UpdateDownloadResult.ValidationFailure ->
                throw IllegalArgumentException(result.reason)
        }

    /**
     * 按源配置下载安装包。首选传 fetch 成功源，传输失败整包切
     * 下一源重下不续传，每次尝试清理半包、进度从零开始；
     * 大小与 SHA-256 校验失败直接失败不切源、不留半包。
     */
    fun downloadApk(
        manifest: UpdateManifest,
        config: UpdateSourceConfig,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): UpdateDownloadResult {
        val normalized = try {
            config.normalized()
        } catch (error: IllegalArgumentException) {
            return UpdateDownloadResult.ValidationFailure(
                config.kind,
                error.message ?: "更新源配置无效",
            )
        }
        return downloadFrom(
            normalized.attemptOrder(),
            manifest,
            destination,
            onProgress,
        )
    }

    private fun downloadFrom(
        attempts: List<UpdateSourceConfig>,
        manifest: UpdateManifest,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): UpdateDownloadResult {
        // 先按用户选源校验清单地址并保留 canonical 路径，非法不发
        // 任何网络请求；切备用源只映射路径，不重新校验原地址形态。
        val canonicalPath = try {
            UpdateSourceUrls.canonicalApkPath(manifest.apkUrl, attempts.first())
        } catch (error: IllegalArgumentException) {
            return UpdateDownloadResult.ValidationFailure(
                attempts.first().kind,
                error.message ?: "安装包地址不在允许的更新源内",
            )
        }
        val failures = mutableListOf<UpdateSourceFailure>()
        for (config in attempts) {
            try {
                val file = downloadFromSource(
                    config,
                    manifest,
                    canonicalPath,
                    destination,
                    onProgress,
                )
                return UpdateDownloadResult.Success(file, config.kind, config)
            } catch (error: UpdateValidationException) {
                return UpdateDownloadResult.ValidationFailure(
                    config.kind,
                    error.message ?: "安装包校验失败",
                )
            } catch (error: UpdateTransportFailureException) {
                failures += UpdateSourceFailure(
                    config.kind,
                    error.message ?: "暂时没连上更新服务",
                )
            }
        }
        val last = failures.last()
        return UpdateDownloadResult.TransportFailure(
            last.source,
            last.reason,
            failures,
        )
    }

    private fun downloadFromSource(
        config: UpdateSourceConfig,
        manifest: UpdateManifest,
        canonicalPath: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        partial.delete()
        onProgress(0, manifest.apkSize)
        try {
            val url = URI(UpdateSourceUrls.apkUrlForCanonical(config, canonicalPath))
            val timeouts = timeoutsFor(config.kind, UpdateRequestKind.Apk)
            // 本地文件先建好再发请求：磁盘满或目录不可写是本地失败，
            // 不切源重下，也不误报成连接失败。
            val output = try {
                partial.outputStream()
            } catch (error: IOException) {
                throw UpdateValidationException("安装包保存失败")
            }
            output.use {
                openChecked(url, config, timeouts).use { response ->
                    val input = response.body
                        ?: throw UpdateTransportFailureException("安装包下载失败")
                    var downloaded = 0L
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = try {
                            input.read(buffer)
                        } catch (error: IOException) {
                            throw UpdateTransportFailureException("安装包下载中断")
                        }
                        if (read < 0) break
                        if (read == 0) continue
                        downloaded += read
                        if (downloaded > manifest.apkSize) {
                            throw UpdateValidationException("安装包大小超过清单")
                        }
                        try {
                            output.write(buffer, 0, read)
                        } catch (error: IOException) {
                            throw UpdateValidationException("安装包保存失败")
                        }
                        onProgress(downloaded, manifest.apkSize)
                    }
                }
            }
            if (partial.length() != manifest.apkSize) {
                throw UpdateValidationException("安装包下载不完整")
            }
            if (UpdateCrypto.sha256(partial) != manifest.sha256) {
                throw UpdateValidationException("安装包校验失败")
            }
        } catch (error: UpdateValidationException) {
            partial.delete()
            throw error
        } catch (error: UpdateTransportFailureException) {
            partial.delete()
            throw error
        } catch (error: IOException) {
            // 本地文件关闭、读回算哈希等本地 I/O 错误归校验失败，
            // 不切源，也不逸出结果类型之外。
            partial.delete()
            throw UpdateValidationException("安装包保存失败")
        } catch (error: Throwable) {
            partial.delete()
            throw error
        }
        destination.delete()
        if (!partial.renameTo(destination)) {
            partial.delete()
            throw UpdateValidationException("安装包保存失败")
        }
        return destination
    }

    private fun getBytes(
        url: URI,
        config: UpdateSourceConfig,
        timeouts: UpdateTimeouts,
        maxBytes: Int,
        tooLargeReason: String,
    ): ByteArray {
        openChecked(url, config, timeouts).use { response ->
            val input = response.body
                ?: throw UpdateTransportFailureException("检查更新失败")
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            try {
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    if (output.size() + read > maxBytes) {
                        throw UpdateValidationException(tooLargeReason)
                    }
                    output.write(buffer, 0, read)
                }
            } catch (error: IOException) {
                throw UpdateTransportFailureException("检查更新中断")
            }
            return output.toByteArray()
        }
    }

    /**
     * 打开请求并按状态码分类：2xx 通过；404、408、429 与 5xx
     * 归传输失败切源（主源映射未配时 404 是真实场景）；
     * 其余 4xx 是来源或请求错误，不切源；连接类 IOException
     * 归传输失败。原因文案不带状态码，宿主平静提示。
     */
    private fun openChecked(
        url: URI,
        config: UpdateSourceConfig,
        timeouts: UpdateTimeouts,
    ): UpdateTransportResponse {
        val response = try {
            transport.open(url, config, timeouts)
        } catch (error: IOException) {
            throw UpdateTransportFailureException("暂时没连上更新服务")
        }
        return when {
            response.statusCode in 200..299 -> response
            response.statusCode == 404 ||
                response.statusCode == 408 ||
                response.statusCode == 429 ||
                response.statusCode >= 500 -> {
                response.close()
                throw UpdateTransportFailureException("暂时没连上更新服务")
            }
            else -> {
                response.close()
                throw UpdateValidationException("更新源请求被拒绝")
            }
        }
    }

    private class UpdateValidationException(message: String) :
        IllegalArgumentException(message)

    private class UpdateTransportFailureException(message: String) :
        IOException(message)

    private companion object {
        const val MAX_MANIFEST_BYTES = 64 * 1024
        const val MAX_SIGNATURE_BYTES = 4 * 1024
    }
}

/**
 * 生产传输层：HttpURLConnection 手动跟随重定向，最多五跳，
 * 每跳目标过 UpdateSourceUrls.isAllowedRedirect 重新校验，
 * 不合法或超限抛 UpdateRedirectException 不跟随。
 */
class HttpUpdateTransport : UpdateTransport {
    override fun open(
        url: URI,
        config: UpdateSourceConfig,
        timeouts: UpdateTimeouts,
    ): UpdateTransportResponse {
        var current = url
        repeat(MAX_REDIRECTS + 1) { hop ->
            val connection = (URL(current.toString()).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = timeouts.connectMs
                readTimeout = timeouts.readMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "WenwenWardrobe-Updater")
                setRequestProperty(
                    "Accept",
                    "application/octet-stream, application/json",
                )
            }
            val status = connection.responseCode
            if (status !in REDIRECT_CODES) {
                val body = if (status in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                return UpdateTransportResponse(status, body) {
                    connection.disconnect()
                }
            }
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (hop == MAX_REDIRECTS || location.isNullOrBlank()) {
                throw UpdateRedirectException("更新源重定向无效")
            }
            val next = try {
                current.resolve(location.trim())
            } catch (error: IllegalArgumentException) {
                throw UpdateRedirectException("更新源重定向无效")
            }
            if (!UpdateSourceUrls.isAllowedRedirect(config, current, next)) {
                throw UpdateRedirectException("更新源重定向目标不允许")
            }
            current = next
        }
        throw UpdateRedirectException("更新源重定向过多")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
