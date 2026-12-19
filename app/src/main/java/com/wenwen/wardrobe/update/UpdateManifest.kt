package com.wenwen.wardrobe.update

import org.json.JSONObject
import java.net.URI

enum class UpdateChannel(val id: String, val label: String) {
    Stable("stable", "稳定版"),
    Test("test", "测试版");

    companion object {
        fun fromId(id: String): UpdateChannel =
            entries.firstOrNull { it.id == id } ?: Stable
    }
}

data class UpdateManifest(
    val schemaVersion: Int,
    val packageName: String,
    val channel: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
    val releaseNotes: String,
    val publishedAt: String,
    val mandatory: Boolean,
) {
    /**
     * 旧校验入口，语义不变：apkUrl 只收 GitHub 更新仓 Releases 地址。
     * 184a 不借保留旧签名悄悄放宽接受面。
     */
    fun validate(
        expectedPackageName: String,
        expectedChannel: UpdateChannel,
        deviceSdk: Int,
    ) {
        validateFields(expectedPackageName, expectedChannel, deviceSdk)
        val uri = URI(apkUrl)
        require(uri.scheme == "https") { "安装包地址必须使用 HTTPS" }
        require(uri.host == "github.com") { "安装包地址不在公开更新渠道" }
        require(
            uri.path.startsWith("/song0333/wenwen-wardrobe-updates/releases/download/"),
        ) { "安装包地址不在公开更新渠道" }
    }

    /**
     * 带更新源的校验（Issue #184）：字段校验与旧入口完全一致，
     * apkUrl 改按允许源校验，GitHub、主源、自定义前缀三种形态
     * 都必须落在 canonical 路径内，其余一律拒绝，不放松校验。
     */
    fun validate(
        expectedPackageName: String,
        expectedChannel: UpdateChannel,
        deviceSdk: Int,
        sourceConfig: UpdateSourceConfig,
    ) {
        validateFields(expectedPackageName, expectedChannel, deviceSdk)
        UpdateSourceUrls.canonicalApkPath(apkUrl, sourceConfig)
    }

    private fun validateFields(
        expectedPackageName: String,
        expectedChannel: UpdateChannel,
        deviceSdk: Int,
    ) {
        require(schemaVersion == 1) { "更新清单版本不受支持" }
        require(packageName == expectedPackageName) { "更新包名不一致" }
        require(channel == expectedChannel.id) { "更新渠道不一致" }
        require(versionName.isNotBlank()) { "更新版本号为空" }
        require(versionCode > 0) { "更新版本代码无效" }
        require(minSdk in 1..deviceSdk) { "新版需要更高的系统版本" }
        require(apkSize > 0) { "安装包大小无效" }
        require(sha256.matches(Regex("[0-9a-f]{64}"))) { "安装包校验值无效" }
    }

    fun isNewerThan(currentVersionCode: Long): Boolean = versionCode > currentVersionCode

    companion object {
        fun parse(bytes: ByteArray): UpdateManifest {
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            return UpdateManifest(
                schemaVersion = json.getInt("schemaVersion"),
                packageName = json.getString("packageName"),
                channel = json.getString("channel"),
                versionName = json.getString("versionName"),
                versionCode = json.getLong("versionCode"),
                minSdk = json.getInt("minSdk"),
                apkUrl = json.getString("apkUrl"),
                apkSize = json.getLong("apkSize"),
                sha256 = json.getString("sha256").lowercase(),
                releaseNotes = json.optString("releaseNotes"),
                publishedAt = json.optString("publishedAt"),
                mandatory = json.optBoolean("mandatory", false),
            )
        }
    }
}

object UpdateChannelConfig {
    const val PACKAGE_NAME = "com.wenwen.wardrobe"

    // Ed25519 公钥的 X.509 编码。私钥只存放在源码仓库的 Actions Secrets。
    const val MANIFEST_PUBLIC_KEY_SPKI_BASE64 =
        "MCowBQYDK2VwAyEAGrHNlE2NrN8aFoOODv+CV4stZEXJse6GN+0zwjTDXF8="

    /** 旧入口保持 GitHub 清单地址，行为不变。 */
    fun manifestUrl(channel: UpdateChannel): String =
        UpdateSourceUrls.manifestUrl(UpdateSourceConfig.Github, channel)

    fun signatureUrl(channel: UpdateChannel): String = manifestUrl(channel) + ".sig"

    /** 按更新源生成清单、签名与 APK 地址，收口到 UpdateSourceUrls。 */
    fun manifestUrl(config: UpdateSourceConfig, channel: UpdateChannel): String =
        UpdateSourceUrls.manifestUrl(config, channel)

    fun signatureUrl(config: UpdateSourceConfig, channel: UpdateChannel): String =
        UpdateSourceUrls.signatureUrl(config, channel)

    fun apkUrl(config: UpdateSourceConfig, manifest: UpdateManifest): String =
        UpdateSourceUrls.apkUrl(config, manifest)
}
