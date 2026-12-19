package com.wenwen.wardrobe.update

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 更新源核心单测（Issue #184 的 184a）：假传输层记录访问 URL，
 * 覆盖 159-2-01 主源成功、02 超时切换、03 签名失败不切源、
 * 04 前缀校验、06 都失败保序，及下载切换与校验不切源。
 * 不碰真实网络，主源域名是否已通不在本测试结论内。
 */
@RunWith(RobolectricTestRunner::class)
class UpdateSourceTest {
    private val keyPair: KeyPair =
        KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val publicKey: String =
        Base64.getEncoder().encodeToString(keyPair.public.encoded)
    private val apkBytes = "fake-apk-content".toByteArray()
    private val apkSha256: String = MessageDigest.getInstance("SHA-256")
        .digest(apkBytes).joinToString("") { "%02x".format(it) }

    private fun manifestJson(
        apkUrl: String =
            "https://github.com/song0333/wenwen-wardrobe-updates/releases/download/" +
                "v0.1.0-test.23/wenwen-wardrobe-v0.1.0-test.23.apk",
        apkSize: Long = apkBytes.size.toLong(),
        sha256: String = apkSha256,
        packageName: String = UpdateChannelConfig.PACKAGE_NAME,
    ): ByteArray = """
        {
          "schemaVersion": 1,
          "packageName": "$packageName",
          "channel": "test",
          "versionName": "0.1.0-test.23",
          "versionCode": 100230,
          "minSdk": 33,
          "apkUrl": "$apkUrl",
          "apkSize": $apkSize,
          "sha256": "$sha256",
          "releaseNotes": "更新说明",
          "publishedAt": "2026-12-19T10:00:00Z",
          "mandatory": false
        }
    """.trimIndent().toByteArray()

    private fun sign(bytes: ByteArray): ByteArray =
        Base64.getEncoder().encodeToString(
            Signature.getInstance("Ed25519").run {
                initSign(keyPair.private)
                update(bytes)
                sign()
            },
        ).toByteArray()

    /** 假传输层：按 URL 子串路由，记录每次访问的完整 URL。 */
    private class FakeTransport(
        private val handler: (URI) -> UpdateTransportResponse,
    ) : UpdateTransport {
        val visited = mutableListOf<String>()
        val timeoutsSeen = mutableListOf<UpdateTimeouts>()

        override fun open(
            url: URI,
            config: UpdateSourceConfig,
            timeouts: UpdateTimeouts,
        ): UpdateTransportResponse {
            visited += url.toString()
            timeoutsSeen += timeouts
            return handler(url)
        }
    }

    private fun ok(bytes: ByteArray) =
        UpdateTransportResponse(200, ByteArrayInputStream(bytes))

    private fun status(code: Int) =
        UpdateTransportResponse(code, ByteArrayInputStream(ByteArray(0)))

    /** 清单与签名都正常服务的假传输层，可按 host 注入失败。 */
    private fun servingTransport(
        manifest: ByteArray = manifestJson(),
        signature: ByteArray = sign(manifest),
        failHosts: Map<String, () -> UpdateTransportResponse> = emptyMap(),
    ): FakeTransport = FakeTransport { url ->
        failHosts[url.host]?.invoke() ?: when {
            url.path.endsWith("manifest.json") -> ok(manifest)
            url.path.endsWith("manifest.json.sig") -> ok(signature)
            url.path.endsWith(".apk") -> ok(apkBytes)
            else -> status(404)
        }
    }

    private fun client(transport: UpdateTransport) =
        UpdateClient(publicKey, transport)

    // 159-2-01：主源成功只访问主源。
    @Test
    fun primarySuccessOnlyVisitsPrimary() {
        val transport = servingTransport()
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.Success)
        result as UpdateFetchResult.Success
        assertEquals(UpdateSourceKind.Primary, result.source)
        assertEquals("0.1.0-test.23", result.manifest.versionName)
        assertEquals(2, transport.visited.size)
        assertTrue(
            transport.visited.all {
                it.startsWith("https://update.mar.localhost.cc/")
            },
        )
        assertEquals(
            "https://update.mar.localhost.cc/song0333/wenwen-wardrobe-updates/" +
                "main/channels/test/manifest.json",
            transport.visited[0],
        )
    }

    // 159-2-02：主源连接超时自动切 GitHub 成功。
    @Test
    fun primaryTimeoutFallsBackToGithub() {
        val transport = servingTransport(
            failHosts = mapOf(
                "update.mar.localhost.cc" to { throw SocketTimeoutException() },
            ),
        )
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.Success)
        assertEquals(
            UpdateSourceKind.Github,
            (result as UpdateFetchResult.Success).source,
        )
        assertTrue(transport.visited[0].contains("update.mar.localhost.cc"))
        assertTrue(
            transport.visited.drop(1).all {
                it.startsWith("https://raw.githubusercontent.com/")
            },
        )
    }

    // 主源 404（映射未配）与 5xx 也归传输失败切源。
    @Test
    fun primary404And5xxFallBackToGithub() {
        listOf(404, 500, 503, 429, 408).forEach { code ->
            val transport = servingTransport(
                failHosts = mapOf(
                    "update.mar.localhost.cc" to { status(code) },
                ),
            )
            val result = client(transport).fetch(
                UpdateChannel.Test,
                33,
                UpdateSourceConfig.Primary,
            )
            assertTrue("HTTP $code 应切源", result is UpdateFetchResult.Success)
            assertEquals(
                UpdateSourceKind.Github,
                (result as UpdateFetchResult.Success).source,
            )
        }
    }

    // 其他 4xx 是来源错误，不切源。
    @Test
    fun primary403DoesNotFallBack() {
        val transport = servingTransport(
            failHosts = mapOf(
                "update.mar.localhost.cc" to { status(403) },
            ),
        )
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.ValidationFailure)
        assertEquals(1, transport.visited.size)
    }

    // 159-2-03：签名失败直接失败，不访问备用源。
    @Test
    fun signatureFailureDoesNotFallBack() {
        val manifest = manifestJson()
        val transport = servingTransport(
            manifest = manifest,
            signature = sign(manifest + byteArrayOf(1)),
        )
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.ValidationFailure)
        assertEquals(
            UpdateSourceKind.Primary,
            (result as UpdateFetchResult.ValidationFailure).source,
        )
        assertTrue(
            transport.visited.none { it.contains("githubusercontent") },
        )
    }

    // 清单字段校验失败（包名错）同样不切源。
    @Test
    fun manifestFieldFailureDoesNotFallBack() {
        val manifest = manifestJson(packageName = "com.example.other")
        val transport = servingTransport(manifest = manifest)
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.ValidationFailure)
        assertTrue(
            transport.visited.none { it.contains("githubusercontent") },
        )
    }

    // 159-2-06：两源都传输失败，保序保留两源原因。
    @Test
    fun bothSourcesFailKeepsOrderedFailures() {
        val transport = FakeTransport { throw IOException("unreachable") }
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(result is UpdateFetchResult.TransportFailure)
        result as UpdateFetchResult.TransportFailure
        assertEquals(
            listOf(UpdateSourceKind.Primary, UpdateSourceKind.Github),
            result.failures.map { it.source },
        )
        assertEquals(UpdateSourceKind.Github, result.source)
    }

    // 选 GitHub 时顺序 GitHub 到主源；选自定义时自定义、主源、GitHub。
    @Test
    fun attemptOrderFollowsSelection() {
        assertEquals(
            listOf(UpdateSourceKind.Primary, UpdateSourceKind.Github),
            UpdateSourceConfig.Primary.attemptOrder().map { it.kind },
        )
        assertEquals(
            listOf(UpdateSourceKind.Github, UpdateSourceKind.Primary),
            UpdateSourceConfig.Github.attemptOrder().map { it.kind },
        )
        val custom = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "https://mirror.example.com/gh",
        )
        assertEquals(
            listOf(
                UpdateSourceKind.Custom,
                UpdateSourceKind.Primary,
                UpdateSourceKind.Github,
            ),
            custom.attemptOrder().map { it.kind },
        )
    }

    @Test
    fun customSourceSuccessUsesPrefixPaths() {
        val transport = servingTransport()
        val custom = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "https://mirror.example.com/gh/",
        )
        val result = client(transport).fetch(UpdateChannel.Test, 33, custom)
        assertTrue(result is UpdateFetchResult.Success)
        assertEquals(
            "https://mirror.example.com/gh/song0333/wenwen-wardrobe-updates/" +
                "main/channels/test/manifest.json",
            transport.visited[0],
        )
    }

    // 自定义配置非法：任何网络访问前返回校验失败。
    @Test
    fun invalidCustomConfigFailsBeforeNetwork() {
        val transport = servingTransport()
        val result = client(transport).fetch(
            UpdateChannel.Test,
            33,
            UpdateSourceConfig(UpdateSourceKind.Custom, "http://mirror.example.com"),
        )
        assertTrue(result is UpdateFetchResult.ValidationFailure)
        assertTrue(transport.visited.isEmpty())
    }

    // 159-2-04：自定义前缀校验矩阵。
    @Test
    fun customPrefixValidationMatrix() {
        val valid = mapOf(
            "https://mirror.example.com" to "https://mirror.example.com",
            "https://mirror.example.com/" to "https://mirror.example.com",
            "https://Mirror.Example.COM/gh/" to "https://mirror.example.com/gh",
            "https://mirror.example.com:443/gh" to "https://mirror.example.com/gh",
            " https://mirror.example.com/gh/proxy " to
                "https://mirror.example.com/gh/proxy",
        )
        valid.forEach { (input, expected) ->
            assertEquals(expected, UpdateSourceConfig.validateCustomPrefix(input))
        }
        val invalid = listOf(
            "",
            "http://mirror.example.com",
            "https://user:pass@mirror.example.com",
            "https://mirror.example.com/gh?token=1",
            "https://mirror.example.com/gh#frag",
            "https://mirror.example.com:8443/gh",
            "https://127.0.0.1/gh",
            "https://192.168.1.1/gh",
            "https://[::1]/gh",
            "https://localhost/gh",
            "https://foo.localhost/gh",
            "https://nas.local/gh",
            "https://svc.internal/gh",
            "https://mirror.example.com/../etc",
            "https://mirror.example.com/gh/../etc",
            "https://mirror.example.com\\gh",
            "https://mirror.example.com/%2e%2e/etc",
            "https://mirror.example.com/gh%2fetc",
            "https://mirror.example.com//gh",
            "https://mirror.example.com./gh",
            "https://mirror.example.com/" + "a".repeat(600),
            "mirror.example.com/gh",
        )
        invalid.forEach { input ->
            try {
                UpdateSourceConfig.validateCustomPrefix(input)
                fail("应拒绝前缀：$input")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotBlank())
            }
        }
        try {
            UpdateSourceConfig.validateCustomPrefix(null)
            fail("应拒绝空前缀")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }

    // 配置编码解码：往返一致，坏存量回退 GitHub 不启用主源。
    @Test
    fun configEncodeDecodeRoundTripAndFallback() {
        assertEquals(
            UpdateSourceConfig.Primary,
            UpdateSourceConfig.decode(UpdateSourceConfig.Primary.encode()),
        )
        assertEquals(
            UpdateSourceConfig.Github,
            UpdateSourceConfig.decode(UpdateSourceConfig.Github.encode()),
        )
        val custom = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "https://mirror.example.com/gh",
        )
        assertEquals(custom, UpdateSourceConfig.decode(custom.encode()))
        assertEquals(UpdateSourceConfig.Github, UpdateSourceConfig.decode(null))
        assertEquals(UpdateSourceConfig.Github, UpdateSourceConfig.decode(""))
        assertEquals(UpdateSourceConfig.Github, UpdateSourceConfig.decode("bogus"))
        assertEquals(
            UpdateSourceConfig.Github,
            UpdateSourceConfig.decode("custom|http://mirror.example.com"),
        )
        assertEquals(
            UpdateSourceConfig.Github,
            UpdateSourceConfig.decode("custom"),
        )
    }

    // apkUrl 允许源校验与映射：GitHub 清单地址映射到主源与自定义。
    @Test
    fun apkUrlMappingAndAllowlist() {
        val manifest = UpdateManifest.parse(manifestJson())
        assertEquals(
            "https://github.com/song0333/wenwen-wardrobe-updates/releases/" +
                "download/v0.1.0-test.23/wenwen-wardrobe-v0.1.0-test.23.apk",
            UpdateSourceUrls.apkUrl(UpdateSourceConfig.Github, manifest),
        )
        assertEquals(
            "https://update.mar.localhost.cc/song0333/wenwen-wardrobe-updates/" +
                "releases/download/v0.1.0-test.23/wenwen-wardrobe-v0.1.0-test.23.apk",
            UpdateSourceUrls.apkUrl(UpdateSourceConfig.Primary, manifest),
        )
        val custom = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "https://mirror.example.com/gh",
        )
        assertEquals(
            "https://mirror.example.com/gh/song0333/wenwen-wardrobe-updates/" +
                "releases/download/v0.1.0-test.23/wenwen-wardrobe-v0.1.0-test.23.apk",
            UpdateSourceUrls.apkUrl(custom, manifest),
        )
        // 清单 apkUrl 本身指向主源或自定义前缀也接受并可映射回 GitHub。
        val primaryManifest = UpdateManifest.parse(
            manifestJson(
                apkUrl = "https://update.mar.localhost.cc/song0333/" +
                    "wenwen-wardrobe-updates/releases/download/v0.1.0-test.23/" +
                    "wenwen-wardrobe-v0.1.0-test.23.apk",
            ),
        )
        primaryManifest.validate(
            UpdateChannelConfig.PACKAGE_NAME,
            UpdateChannel.Test,
            33,
            UpdateSourceConfig.Primary,
        )
        assertTrue(
            UpdateSourceUrls.apkUrl(UpdateSourceConfig.Github, primaryManifest)
                .startsWith("https://github.com/"),
        )
        // 旧 validate 仍只收 GitHub，不悄悄放宽。
        try {
            primaryManifest.validate(
                UpdateChannelConfig.PACKAGE_NAME,
                UpdateChannel.Test,
                33,
            )
            fail("旧 validate 应拒绝主源 apkUrl")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.isNotBlank())
        }
        // 允许源之外的 host、路径与参数一律拒绝。
        val rejected = listOf(
            "https://example.com/song0333/wenwen-wardrobe-updates/releases/" +
                "download/v1/app.apk",
            "https://github.com/other/repo/releases/download/v1/app.apk",
            "https://github.com/song0333/wenwen-wardrobe-updates/releases/" +
                "download/v1/app.apk?token=1",
            "https://mirror.example.com/other/song0333/wenwen-wardrobe-updates/" +
                "releases/download/v1/app.apk",
            "https://mirror.example.com/gh-evil/song0333/" +
                "wenwen-wardrobe-updates/releases/download/v1/app.apk",
        )
        rejected.forEach { url ->
            try {
                UpdateSourceUrls.canonicalApkPath(url, custom)
                fail("应拒绝 apkUrl：$url")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotBlank())
            }
        }
    }

    // 重定向校验：同 host 与 GitHub 资产白名单放行，其余拒绝。
    @Test
    fun redirectValidation() {
        val primary = UpdateSourceConfig.Primary
        assertTrue(
            UpdateSourceUrls.isAllowedRedirect(
                primary,
                URI("https://update.mar.localhost.cc/a"),
                URI("https://update.mar.localhost.cc/b"),
            ),
        )
        assertFalse(
            UpdateSourceUrls.isAllowedRedirect(
                primary,
                URI("https://update.mar.localhost.cc/a"),
                URI("https://example.com/b"),
            ),
        )
        assertFalse(
            UpdateSourceUrls.isAllowedRedirect(
                primary,
                URI("https://update.mar.localhost.cc/a"),
                URI("http://update.mar.localhost.cc/b"),
            ),
        )
        val github = UpdateSourceConfig.Github
        assertTrue(
            UpdateSourceUrls.isAllowedRedirect(
                github,
                URI("https://github.com/song0333/x/releases/download/v1/app.apk"),
                URI("https://release-assets.githubusercontent.com/asset?sig=1"),
            ),
        )
        assertFalse(
            UpdateSourceUrls.isAllowedRedirect(
                github,
                URI("https://github.com/a"),
                URI("https://example.com/b"),
            ),
        )
        val custom = UpdateSourceConfig(
            UpdateSourceKind.Custom,
            "https://mirror.example.com/gh",
        )
        assertFalse(
            UpdateSourceUrls.isAllowedRedirect(
                custom,
                URI("https://mirror.example.com/gh/a"),
                URI("https://127.0.0.1/b"),
            ),
        )
        assertFalse(
            UpdateSourceUrls.isAllowedRedirect(
                custom,
                URI("https://mirror.example.com/gh/a"),
                URI("https://other.example.com/b"),
            ),
        )
    }

    // 超时策略：主源短超时快速切换，GitHub 保持原值，注入可覆盖。
    @Test
    fun timeoutDefaultsAndInjection() {
        assertEquals(
            UpdateTimeouts(5_000, 10_000),
            defaultUpdateTimeouts(
                UpdateSourceKind.Primary,
                UpdateRequestKind.Manifest,
            ),
        )
        assertEquals(
            UpdateTimeouts(15_000, 30_000),
            defaultUpdateTimeouts(
                UpdateSourceKind.Github,
                UpdateRequestKind.Manifest,
            ),
        )
        assertEquals(
            UpdateTimeouts(15_000, 60_000),
            defaultUpdateTimeouts(
                UpdateSourceKind.Github,
                UpdateRequestKind.Apk,
            ),
        )
        val transport = servingTransport()
        val injected = UpdateTimeouts(123, 456)
        UpdateClient(publicKey, transport) { _, _ -> injected }
            .fetch(UpdateChannel.Test, 33, UpdateSourceConfig.Primary)
        assertTrue(transport.timeoutsSeen.all { it == injected })
    }

    private fun tempDestination(): File {
        val dir = Files.createTempDirectory("wenwen-update-test").toFile()
        dir.deleteOnExit()
        return File(dir, "update.apk")
    }

    // 下载主源成功：只访问主源，文件完整落盘无半包。
    @Test
    fun downloadPrimarySuccess() {
        val manifest = UpdateManifest.parse(manifestJson())
        val transport = servingTransport()
        val destination = tempDestination()
        val progress = mutableListOf<Long>()
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig.Primary,
            destination,
        ) { downloaded, _ -> progress += downloaded }
        assertTrue(result is UpdateDownloadResult.Success)
        assertEquals(
            UpdateSourceKind.Primary,
            (result as UpdateDownloadResult.Success).source,
        )
        assertTrue(destination.readBytes().contentEquals(apkBytes))
        assertFalse(File(destination.parentFile, "update.apk.part").exists())
        assertTrue(
            transport.visited.all {
                it.startsWith("https://update.mar.localhost.cc/")
            },
        )
        assertEquals(0L, progress.first())
        assertEquals(apkBytes.size.toLong(), progress.last())
    }

    // 下载中途断开：整包切 GitHub 重下，进度重置，不留半包。
    @Test
    fun downloadInterruptedFallsBackWholePackage() {
        val manifest = UpdateManifest.parse(manifestJson())
        val breaking = object : InputStream() {
            private var sent = false
            override fun read(): Int = throw IOException("reset")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (!sent) {
                    sent = true
                    buffer[offset] = apkBytes[0]
                    return 1
                }
                throw IOException("reset")
            }
        }
        val transport = FakeTransport { url ->
            if (url.host == "update.mar.localhost.cc") {
                UpdateTransportResponse(200, breaking)
            } else {
                ok(apkBytes)
            }
        }
        val destination = tempDestination()
        val progress = mutableListOf<Long>()
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig.Primary,
            destination,
        ) { downloaded, _ -> progress += downloaded }
        assertTrue(result is UpdateDownloadResult.Success)
        assertEquals(
            UpdateSourceKind.Github,
            (result as UpdateDownloadResult.Success).source,
        )
        assertTrue(destination.readBytes().contentEquals(apkBytes))
        assertFalse(File(destination.parentFile, "update.apk.part").exists())
        // 第二次尝试进度从零重新开始。
        assertEquals(2, progress.count { it == 0L })
    }

    // 哈希不符：校验失败不切源，不留半包与目标文件。
    @Test
    fun downloadHashMismatchDoesNotFallBack() {
        val manifest = UpdateManifest.parse(
            manifestJson(sha256 = "a".repeat(64)),
        )
        val transport = servingTransport()
        val destination = tempDestination()
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig.Primary,
            destination,
        )
        assertTrue(result is UpdateDownloadResult.ValidationFailure)
        assertEquals(1, transport.visited.size)
        assertFalse(destination.exists())
        assertFalse(File(destination.parentFile, "update.apk.part").exists())
    }

    // 大小超清单与完整响应长度不符：校验失败不切源。
    @Test
    fun downloadSizeMismatchDoesNotFallBack() {
        val oversize = UpdateManifest.parse(
            manifestJson(apkSize = apkBytes.size - 1L),
        )
        val transport = servingTransport()
        val destination = tempDestination()
        val result = client(transport).downloadApk(
            oversize,
            UpdateSourceConfig.Primary,
            destination,
        )
        assertTrue(result is UpdateDownloadResult.ValidationFailure)
        assertEquals(1, transport.visited.size)
        assertFalse(File(destination.parentFile, "update.apk.part").exists())

        val undersize = UpdateManifest.parse(
            manifestJson(apkSize = apkBytes.size + 10L),
        )
        val transport2 = servingTransport()
        val result2 = client(transport2).downloadApk(
            undersize,
            UpdateSourceConfig.Primary,
            tempDestination(),
        )
        assertTrue(result2 is UpdateDownloadResult.ValidationFailure)
        assertEquals(1, transport2.visited.size)
    }

    // 旧 API 保持 GitHub 单源：只访问 GitHub，失败抛异常不切主源。
    @Test
    fun legacyApiStaysGithubOnly() {
        val transport = servingTransport()
        val manifest = client(transport).fetchManifest(UpdateChannel.Test, 33)
        assertEquals("0.1.0-test.23", manifest.versionName)
        assertTrue(
            transport.visited.all {
                it.startsWith("https://raw.githubusercontent.com/")
            },
        )
        val failing = FakeTransport { throw IOException("unreachable") }
        try {
            client(failing).fetchManifest(UpdateChannel.Test, 33)
            fail("旧 API 失败应抛异常")
        } catch (expected: IOException) {
            assertEquals(1, failing.visited.size)
            assertTrue(failing.visited[0].contains("raw.githubusercontent.com"))
        }
    }

    // 自定义形态 apkUrl 下载中断后切主源整包成功，不被备用源误拒。
    @Test
    fun customApkUrlDownloadFallsBackToPrimary() {
        val manifest = UpdateManifest.parse(
            manifestJson(
                apkUrl = "https://mirror.example.com/gh/song0333/" +
                    "wenwen-wardrobe-updates/releases/download/v0.1.0-test.23/" +
                    "wenwen-wardrobe-v0.1.0-test.23.apk",
            ),
        )
        val transport = FakeTransport { url ->
            if (url.host == "mirror.example.com") {
                throw IOException("unreachable")
            } else {
                ok(apkBytes)
            }
        }
        val destination = tempDestination()
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig(
                UpdateSourceKind.Custom,
                "https://mirror.example.com/gh",
            ),
            destination,
        )
        assertTrue(result is UpdateDownloadResult.Success)
        assertEquals(
            UpdateSourceKind.Primary,
            (result as UpdateDownloadResult.Success).source,
        )
        assertTrue(destination.readBytes().contentEquals(apkBytes))
        assertTrue(transport.visited[0].startsWith("https://mirror.example.com/"))
        assertTrue(
            transport.visited[1].startsWith("https://update.mar.localhost.cc/"),
        )
    }

    // 旧 fetchManifest 保持原接受范围：主源形态 apkUrl 拒绝。
    @Test
    fun legacyFetchRejectsPrimaryApkUrl() {
        val manifest = manifestJson(
            apkUrl = "https://update.mar.localhost.cc/song0333/" +
                "wenwen-wardrobe-updates/releases/download/v0.1.0-test.23/" +
                "wenwen-wardrobe-v0.1.0-test.23.apk",
        )
        val transport = servingTransport(manifest = manifest)
        try {
            client(transport).fetchManifest(UpdateChannel.Test, 33)
            fail("旧入口应拒绝主源 apkUrl")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.isNotBlank())
        }
    }

    // 本地存储失败不切源：目标目录不可写直接校验失败，不发请求。
    @Test
    fun localStorageFailureDoesNotFallBack() {
        val manifest = UpdateManifest.parse(manifestJson())
        val transport = servingTransport()
        val blocker = tempDestination()
        blocker.writeBytes(byteArrayOf(1))
        val destination = File(blocker, "update.apk")
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig.Primary,
            destination,
        )
        assertTrue(result is UpdateDownloadResult.ValidationFailure)
        assertEquals(
            "安装包保存失败",
            (result as UpdateDownloadResult.ValidationFailure).reason,
        )
        assertTrue(transport.visited.isEmpty())
    }

    // 本地读回算哈希失败归校验失败不切源：下载后半包不可读。
    @Test
    fun localReadBackFailureDoesNotFallBack() {
        val manifest = UpdateManifest.parse(manifestJson())
        val destination = tempDestination()
        val partial = File(destination.parentFile, "update.apk.part")
        val sabotaging = object : InputStream() {
            private val delegate = ByteArrayInputStream(apkBytes)
            override fun read(): Int = delegate.read()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                val read = delegate.read(buffer, offset, length)
                if (read < 0) {
                    // 长度仍等于清单，读回算哈希时才失败。
                    partial.setReadable(false, false)
                }
                return read
            }
        }
        val transport = FakeTransport {
            UpdateTransportResponse(200, sabotaging)
        }
        val result = client(transport).downloadApk(
            manifest,
            UpdateSourceConfig.Primary,
            destination,
        )
        assertTrue(result is UpdateDownloadResult.ValidationFailure)
        assertEquals(1, transport.visited.size)
        assertFalse(destination.exists())
    }
}
