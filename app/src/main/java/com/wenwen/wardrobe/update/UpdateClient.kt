package com.wenwen.wardrobe.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 公开更新渠道的网络读取和安装包下载。所有结果先校验，再交给界面安装。 */
class UpdateClient(
    private val manifestPublicKeySpkiBase64: String =
        UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
) {
    fun fetchManifest(
        channel: UpdateChannel,
        deviceSdk: Int,
    ): UpdateManifest {
        val manifestBytes = getBytes(UpdateChannelConfig.manifestUrl(channel), MAX_MANIFEST_BYTES)
        val signature = getBytes(
            UpdateChannelConfig.signatureUrl(channel),
            MAX_SIGNATURE_BYTES,
        ).toString(Charsets.UTF_8)
        require(
            UpdateCrypto.verifyManifestSignature(
                manifestBytes,
                signature,
                manifestPublicKeySpkiBase64,
            ),
        ) { "更新清单签名校验失败" }
        return UpdateManifest.parse(manifestBytes).also {
            it.validate(UpdateChannelConfig.PACKAGE_NAME, channel, deviceSdk)
        }
    }

    fun downloadApk(
        manifest: UpdateManifest,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        partial.delete()
        val connection = open(manifest.apkUrl)
        try {
            require(connection.responseCode in 200..299) {
                "安装包下载失败（${connection.responseCode}）"
            }
            var downloaded = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        downloaded += read
                        require(downloaded <= manifest.apkSize) { "安装包大小超过清单" }
                        output.write(buffer, 0, read)
                        onProgress(downloaded, manifest.apkSize)
                    }
                }
            }
        } catch (error: Throwable) {
            partial.delete()
            throw error
        } finally {
            connection.disconnect()
        }
        require(partial.length() == manifest.apkSize) { "安装包下载不完整" }
        require(UpdateCrypto.sha256(partial) == manifest.sha256) {
            partial.delete()
            "安装包校验失败"
        }
        destination.delete()
        require(partial.renameTo(destination)) { "安装包保存失败" }
        return destination
    }

    private fun getBytes(url: String, maxBytes: Int): ByteArray {
        val connection = open(url)
        try {
            require(connection.responseCode in 200..299) {
                "检查更新失败（${connection.responseCode}）"
            }
            val bytes = connection.inputStream.use { it.readBytes() }
            require(bytes.size <= maxBytes) { "更新清单过大" }
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "WenwenWardrobe-Updater")
            setRequestProperty("Accept", "application/octet-stream, application/json")
        }

    private companion object {
        const val MAX_MANIFEST_BYTES = 64 * 1024
        const val MAX_SIGNATURE_BYTES = 4 * 1024
    }
}
