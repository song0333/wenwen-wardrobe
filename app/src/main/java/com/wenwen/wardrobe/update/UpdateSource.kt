package com.wenwen.wardrobe.update

import java.io.File
import java.net.IDN
import java.net.URI
import java.net.URISyntaxException

/**
 * 更新源核心模型（Issue #184 的 184a 核心段）。
 *
 * 本文件只管源定义、URL 生成、自定义前缀校验、尝试顺序、超时与
 * 重定向校验，不接设置页与宿主（184b 入口接线）。主源域名
 * update.mar.localhost.cc 与 fast1 映射是否已通未验证，这里只是
 * 客户端路径契约，不代表服务端已经部署。
 */
enum class UpdateSourceKind(val id: String, val label: String) {
    Primary("primary", "主源"),
    Github("github", "GitHub"),
    Custom("custom", "自定义"),
    ;

    companion object {
        fun fromId(id: String?): UpdateSourceKind? =
            entries.firstOrNull { it.id == id?.trim()?.lowercase() }
    }
}

/**
 * 用户选中的更新源。customPrefix 只在 Custom 时有意义，
 * 保存前必须过 [validateCustomPrefix]，规范化形式不带尾斜杠。
 */
data class UpdateSourceConfig(
    val kind: UpdateSourceKind = UpdateSourceKind.Primary,
    val customPrefix: String? = null,
) {
    /**
     * 校验并规范化配置：Custom 前缀非法抛 IllegalArgumentException
     * 并说明原因；其余源清掉无关前缀。保存与请求前都走这里，
     * 非法配置不许静默降级后继续发网络请求。
     */
    fun normalized(): UpdateSourceConfig = when (kind) {
        UpdateSourceKind.Custom ->
            copy(customPrefix = validateCustomPrefix(customPrefix))
        UpdateSourceKind.Primary, UpdateSourceKind.Github ->
            copy(customPrefix = null)
    }

    /**
     * 尝试顺序：用户选源优先，其余按主源、GitHub 兜底。
     * Custom 只在用户选中时出现，不当自动兜底。
     */
    fun attemptOrder(): List<UpdateSourceConfig> {
        val selected = normalized()
        val fallbacks = listOf(
            UpdateSourceConfig(UpdateSourceKind.Primary),
            UpdateSourceConfig(UpdateSourceKind.Github),
        ).filter { it.kind != selected.kind }
        return listOf(selected) + fallbacks
    }

    /** 持久化编码，184b 存偏好用；格式 kind|prefix，前缀不含竖线。 */
    fun encode(): String {
        val normalized = normalized()
        return if (normalized.kind == UpdateSourceKind.Custom) {
            "${normalized.kind.id}|${normalized.customPrefix}"
        } else {
            normalized.kind.id
        }
    }

    companion object {
        val Primary = UpdateSourceConfig(UpdateSourceKind.Primary)
        val Github = UpdateSourceConfig(UpdateSourceKind.Github)

        /**
         * 解码存量配置。未知 kind、前缀非法或字段损坏一律回退 GitHub，
         * 不自动启用未验证的主源，也不拿坏前缀发请求。
         */
        fun decode(raw: String?): UpdateSourceConfig {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return Github
            val kind = UpdateSourceKind.fromId(text.substringBefore('|'))
                ?: return Github
            val prefix = text.substringAfter('|', "").ifEmpty { null }
            return runCatching {
                UpdateSourceConfig(kind, prefix).normalized()
            }.getOrDefault(Github)
        }

        /**
         * 自定义反代前缀校验。只收 https 公网域名加可选路径前缀：
         * 禁 userinfo、query、fragment、非 443 端口、IP 字面量、
         * localhost 与 .local/.internal、点段、反斜杠、编码穿越
         * 与重复斜线。返回规范化形式（host 小写 punycode、无尾斜杠）。
         *
         * 注意：域名解析到私网地址的 DNS rebinding 靠纯校验防不住，
         * 本段如实标注未防护，不宣称私网已完全阻断。
         */
        fun validateCustomPrefix(raw: String?): String {
            val text = raw?.trim().orEmpty()
            require(text.isNotEmpty()) { "自定义更新源前缀不能为空" }
            require(text.length <= MAX_PREFIX_LENGTH) { "自定义更新源前缀过长" }
            require(text.none { it.isWhitespace() || it.isISOControl() || it == '|' }) {
                "自定义更新源前缀含非法字符"
            }
            require('\\' !in text) { "自定义更新源前缀不能含反斜杠" }
            val uri = try {
                URI(text)
            } catch (error: URISyntaxException) {
                throw IllegalArgumentException("自定义更新源前缀格式无效", error)
            }
            require(uri.scheme?.lowercase() == "https") {
                "自定义更新源前缀必须使用 HTTPS"
            }
            require(uri.userInfo == null) { "自定义更新源前缀不能带账号信息" }
            require(uri.query == null) { "自定义更新源前缀不能带查询参数" }
            require(uri.fragment == null) { "自定义更新源前缀不能带片段" }
            require(uri.port == -1 || uri.port == 443) {
                "自定义更新源前缀只能使用默认端口"
            }
            val host = normalizeHost(uri.host)
            val path = normalizePrefixPath(uri.rawPath.orEmpty())
            return "https://$host$path"
        }

        private const val MAX_PREFIX_LENGTH = 512
    }
}

/** 规范化并校验公网域名 host，返回小写 punycode 形式。 */
internal fun normalizeHost(rawHost: String?): String {
    val host = rawHost?.trim()?.lowercase().orEmpty()
    require(host.isNotEmpty()) { "更新源地址缺少域名" }
    require(!host.endsWith('.')) { "更新源域名不能以点结尾" }
    require(':' !in host && '[' !in host && ']' !in host) {
        "更新源不能使用 IP 地址"
    }
    require(!isIpv4Literal(host)) { "更新源不能使用 IP 地址" }
    require(host != "localhost" && !host.endsWith(".localhost")) {
        "更新源不能使用本机地址"
    }
    require(!host.endsWith(".local") && !host.endsWith(".internal")) {
        "更新源不能使用内网域名"
    }
    val ascii = try {
        IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).lowercase()
    } catch (error: IllegalArgumentException) {
        throw IllegalArgumentException("更新源域名无效", error)
    }
    require(ascii.contains('.')) { "更新源域名无效" }
    require(
        ascii.split('.').all { label ->
            label.isNotEmpty() && label.length <= 63 &&
                !label.startsWith('-') && !label.endsWith('-') &&
                label.all { it.isLetterOrDigit() || it == '-' }
        },
    ) { "更新源域名无效" }
    return ascii
}

private fun isIpv4Literal(host: String): Boolean {
    val parts = host.split('.')
    return parts.size == 4 && parts.all { part ->
        part.isNotEmpty() && part.all(Char::isDigit) &&
            (part.toIntOrNull() ?: 256) in 0..255
    }
}

/**
 * 规范化前缀路径：空或单斜杠归为空，尾斜杠去掉；
 * 点段、重复斜线、编码分隔符与编码穿越一律拒绝。
 */
internal fun normalizePrefixPath(rawPath: String): String {
    if (rawPath.isEmpty() || rawPath == "/") return ""
    require(rawPath.startsWith('/')) { "自定义更新源前缀路径必须以 / 开头" }
    val trimmed = rawPath.trimEnd('/')
    require(trimmed.isNotEmpty()) { "自定义更新源前缀路径无效" }
    val segments = trimmed.removePrefix("/").split('/')
    require(segments.none { it.isEmpty() }) {
        "自定义更新源前缀路径不能有重复斜线"
    }
    segments.forEach { segment -> requireSafePathSegment(segment) }
    return trimmed
}

/** 路径段安全校验：拒点段、反斜杠与百分号编码的分隔符和点。 */
internal fun requireSafePathSegment(segment: String) {
    require(segment.isNotEmpty() && segment != "." && segment != "..") {
        "更新源路径不能含点段"
    }
    require('\\' !in segment) { "更新源路径不能含反斜杠" }
    val lower = segment.lowercase()
    require(
        "%2f" !in lower && "%5c" !in lower && "%2e" !in lower &&
            "%252f" !in lower && "%255c" !in lower && "%252e" !in lower,
    ) { "更新源路径不能含编码穿越" }
    require(segment.none { it.isISOControl() }) { "更新源路径含非法字符" }
}

/** 单次请求的连接与读超时，毫秒，必须为正。 */
data class UpdateTimeouts(val connectMs: Int, val readMs: Int) {
    init {
        require(connectMs > 0 && readMs > 0) { "更新超时必须为正数" }
    }
}

enum class UpdateRequestKind { Manifest, Apk }

/**
 * 每源默认超时。主源与自定义连接给得短，不可达时尽快切备用；
 * GitHub 清单保持原 15/30 秒，APK 读超时放宽到 60 秒。
 * 数值是策略默认值，不是主源实测结果。
 */
fun defaultUpdateTimeouts(
    kind: UpdateSourceKind,
    request: UpdateRequestKind,
): UpdateTimeouts = when (kind) {
    UpdateSourceKind.Github -> when (request) {
        UpdateRequestKind.Manifest -> UpdateTimeouts(15_000, 30_000)
        UpdateRequestKind.Apk -> UpdateTimeouts(15_000, 60_000)
    }
    UpdateSourceKind.Primary, UpdateSourceKind.Custom -> when (request) {
        UpdateRequestKind.Manifest -> UpdateTimeouts(5_000, 10_000)
        UpdateRequestKind.Apk -> UpdateTimeouts(5_000, 30_000)
    }
}

/** 单个源的一次失败记录，顺序保留给宿主展示与日志。 */
data class UpdateSourceFailure(
    val source: UpdateSourceKind,
    val reason: String,
)

sealed interface UpdateFetchResult {
    data class Success(
        val manifest: UpdateManifest,
        val source: UpdateSourceKind,
        val config: UpdateSourceConfig,
    ) : UpdateFetchResult

    /** 全部候选源传输失败；source 与 reason 是最后一次，failures 保序全量。 */
    data class TransportFailure(
        val source: UpdateSourceKind,
        val reason: String,
        val failures: List<UpdateSourceFailure> = listOf(
            UpdateSourceFailure(source, reason),
        ),
    ) : UpdateFetchResult

    /** 签名、清单字段、URL 等校验失败，直接失败不切源掩盖。 */
    data class ValidationFailure(
        val source: UpdateSourceKind,
        val reason: String,
    ) : UpdateFetchResult
}

sealed interface UpdateDownloadResult {
    data class Success(
        val file: File,
        val source: UpdateSourceKind,
        val config: UpdateSourceConfig,
    ) : UpdateDownloadResult

    data class TransportFailure(
        val source: UpdateSourceKind,
        val reason: String,
        val failures: List<UpdateSourceFailure> = listOf(
            UpdateSourceFailure(source, reason),
        ),
    ) : UpdateDownloadResult

    data class ValidationFailure(
        val source: UpdateSourceKind,
        val reason: String,
    ) : UpdateDownloadResult
}

/**
 * 各源 URL 生成与清单 apkUrl 校验收口。
 *
 * 路径契约镜像更新仓结构：主源与自定义前缀下挂
 * /song0333/wenwen-wardrobe-updates/main/channels/{渠道}/manifest.json
 * 与 /song0333/wenwen-wardrobe-updates/releases/download/{tag}/{文件}.apk；
 * GitHub 清单走 raw.githubusercontent.com，APK 用清单内原始地址。
 * 签名清单内容不改，下载地址只按 canonical 路径映射到选中源。
 */
object UpdateSourceUrls {
    const val PRIMARY_HOST = "update.mar.localhost.cc"
    const val GITHUB_APK_HOST = "github.com"
    const val GITHUB_MANIFEST_HOST = "raw.githubusercontent.com"
    private const val REPO_PATH = "/song0333/wenwen-wardrobe-updates"
    private const val APK_PATH_PREFIX = "$REPO_PATH/releases/download/"

    /** GitHub 资产重定向的已知精确 host，只对 GitHub 源放行。 */
    val GITHUB_ASSET_HOSTS = setOf(
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun manifestUrl(config: UpdateSourceConfig, channel: UpdateChannel): String {
        val path = "$REPO_PATH/main/channels/${channel.id}/manifest.json"
        return when (config.normalized().kind) {
            UpdateSourceKind.Github -> "https://$GITHUB_MANIFEST_HOST$path"
            UpdateSourceKind.Primary -> "https://$PRIMARY_HOST$path"
            UpdateSourceKind.Custom -> config.normalized().customPrefix + path
        }
    }

    fun signatureUrl(config: UpdateSourceConfig, channel: UpdateChannel): String =
        manifestUrl(config, channel) + ".sig"

    /**
     * 按选中源生成 APK 下载地址。清单 apkUrl 先过允许源校验，
     * 取 canonical 路径再映射；GitHub 源用清单原始地址不改写。
     */
    fun apkUrl(config: UpdateSourceConfig, manifest: UpdateManifest): String =
        apkUrlForCanonical(
            config,
            canonicalApkPath(manifest.apkUrl, config.normalized()),
        )

    /**
     * 用已校验的 canonical 路径按源映射下载地址。切源时复用同一
     * canonical 路径，不拿备用源配置重新校验原清单地址，
     * 避免自定义形态 apkUrl 在备用源被误拒。
     */
    fun apkUrlForCanonical(
        config: UpdateSourceConfig,
        canonicalPath: String,
    ): String {
        val normalized = config.normalized()
        requireCanonicalApkPath(canonicalPath)
        return when (normalized.kind) {
            UpdateSourceKind.Github ->
                "https://$GITHUB_APK_HOST$canonicalPath"
            UpdateSourceKind.Primary -> "https://$PRIMARY_HOST$canonicalPath"
            UpdateSourceKind.Custom -> normalized.customPrefix + canonicalPath
        }
    }

    /**
     * 校验清单 apkUrl 落在允许源内并返回 canonical 路径。
     * 允许形态：GitHub、主源、或与自定义前缀 host 加路径前缀精确
     * 匹配的地址；其余 host、路径形态、query、fragment、非默认
     * 端口、userinfo、编码穿越一律拒绝。签名覆盖清单原文，
     * 这里只收窄接受面，不放松任何校验。
     */
    fun canonicalApkPath(apkUrl: String, config: UpdateSourceConfig): String {
        val normalized = config.normalized()
        val uri = try {
            URI(apkUrl.trim())
        } catch (error: URISyntaxException) {
            throw IllegalArgumentException("安装包地址不在允许的更新源内", error)
        }
        require(uri.scheme?.lowercase() == "https") {
            "安装包地址必须使用 HTTPS"
        }
        require(uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "安装包地址不在允许的更新源内"
        }
        require(uri.port == -1 || uri.port == 443) {
            "安装包地址不在允许的更新源内"
        }
        val host = uri.host?.lowercase()
            ?: throw IllegalArgumentException("安装包地址不在允许的更新源内")
        val rawPath = uri.rawPath.orEmpty()
        val canonical = when {
            host == GITHUB_APK_HOST || host == PRIMARY_HOST -> rawPath
            normalized.kind == UpdateSourceKind.Custom &&
                host == URI(normalized.customPrefix).host -> {
                val prefixPath = URI(normalized.customPrefix).rawPath.orEmpty()
                require(
                    prefixPath.isEmpty() ||
                        rawPath == prefixPath ||
                        rawPath.startsWith("$prefixPath/"),
                ) { "安装包地址不在允许的更新源内" }
                rawPath.removePrefix(prefixPath)
            }
            else -> throw IllegalArgumentException("安装包地址不在允许的更新源内")
        }
        requireCanonicalApkPath(canonical)
        return canonical
    }

    private fun requireCanonicalApkPath(path: String) {
        require(path.startsWith(APK_PATH_PREFIX)) {
            "安装包地址不在允许的更新源内"
        }
        val rest = path.removePrefix(APK_PATH_PREFIX).split('/')
        require(rest.size == 2) { "安装包地址不在允许的更新源内" }
        rest.forEach { segment -> requireSafePathSegment(segment) }
        require(rest[1].endsWith(".apk") && rest[1].length > 4) {
            "安装包地址不在允许的更新源内"
        }
    }

    /**
     * 重定向目标重新校验。只收 https、无 userinfo、默认端口；
     * 主源与自定义只许同 host，GitHub 只许清单、APK 与已知资产
     * host 精确白名单。query 允许（GitHub 资产签名参数要用），
     * fragment 与编码穿越拒绝。
     */
    fun isAllowedRedirect(
        config: UpdateSourceConfig,
        from: URI,
        to: URI,
    ): Boolean {
        val normalized = runCatching { config.normalized() }.getOrNull()
            ?: return false
        if (to.scheme?.lowercase() != "https") return false
        if (to.userInfo != null || to.fragment != null) return false
        if (to.port != -1 && to.port != 443) return false
        val toHost = to.host?.lowercase() ?: return false
        if (runCatching { normalizeHost(toHost) }.isFailure) return false
        val rawPath = to.rawPath.orEmpty()
        if ('\\' in rawPath) return false
        val segments = rawPath.split('/').filter { it.isNotEmpty() }
        if (segments.any { runCatching { requireSafePathSegment(it) }.isFailure }) {
            return false
        }
        return when (normalized.kind) {
            UpdateSourceKind.Primary -> toHost == PRIMARY_HOST
            UpdateSourceKind.Custom ->
                toHost == URI(normalized.customPrefix).host &&
                    toHost == from.host?.lowercase()
            UpdateSourceKind.Github -> toHost in setOf(
                GITHUB_MANIFEST_HOST,
                GITHUB_APK_HOST,
            ) + GITHUB_ASSET_HOSTS
        }
    }
}
