package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.backup.BackupArchive
import com.wenwen.wardrobe.data.backup.BackupException
import com.wenwen.wardrobe.data.backup.BackupSettings
import com.wenwen.wardrobe.data.backup.WardrobeData
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.data.tryon.TryOnTransport
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 试穿配置文件导入（Issue #402）：验签、暂存三步全绿才替换、失败保留
 * 旧配置、过期语义、手动不继承元数据、备份排除与健康映射。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnConfigImport402ControllerTest {

    @get:Rule val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-21T10:00:00Z").toEpochMilli()
    private val keyPair: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val trusted = mapOf(
        "test-key-1" to Base64.getEncoder().encodeToString(keyPair.public.encoded),
    )
    private val token = "app-token-0123456789abcdef-8F3A"

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()
        override fun decrypt(cipherText: String): String? =
            cipherText.removePrefix("enc:").reversed()
                .takeIf { cipherText.startsWith("enc:") }
    }

    private fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    private fun signedFile(
        issuedAt: Long = now - 60_000,
        importDeadline: Long = issuedAt + TryOnConfigImport.IMPORT_WINDOW_MILLIS,
        expiresAt: Long = issuedAt + TryOnConfigImport.CONFIG_VALIDITY_MILLIS,
        queueUrl: String = "https://tryon.example.com",
        appToken: String = token,
        keyId: String = "test-key-1",
        issuer: String = TryOnConfigImport.ISSUER,
        formatVersion: Int = 1,
        signer: KeyPair = keyPair,
        tamper: ((JSONObject) -> Unit)? = null,
    ): ByteArray {
        val canonical = TryOnConfigImport.canonicalBytes(
            formatVersion, issuer, keyId, iso(issuedAt), iso(importDeadline),
            iso(expiresAt), queueUrl, appToken,
        )
        val signature = Signature.getInstance("Ed25519").run {
            initSign(signer.private)
            update(canonical)
            Base64.getEncoder().encodeToString(sign())
        }
        val json = JSONObject()
            .put("format_version", formatVersion)
            .put("issuer", issuer)
            .put("key_id", keyId)
            .put("issued_at", iso(issuedAt))
            .put("import_deadline", iso(importDeadline))
            .put("expires_at", iso(expiresAt))
            .put("queue_url", queueUrl)
            .put("app_token", appToken)
            .put("signature", signature)
        tamper?.invoke(json)
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun parse(bytes: ByteArray, at: Long = now) =
        TryOnConfigImport.parse(bytes, at, trusted)

    private fun failureOf(bytes: ByteArray, at: Long = now) =
        (parse(bytes, at) as TryOnConfigImport.ParseResult.Failed).failure

    @Test fun validFileParsesAndOnlyTailIsShown() {
        val result = parse(signedFile())
        val staged = (result as TryOnConfigImport.ParseResult.Ok).staged
        assertEquals("https://tryon.example.com", staged.queueUrl)
        assertEquals("8F3A", staged.tokenTail)
        assertEquals("tryon.example.com", staged.hostLabel)
        assertFalse(staged.toString().contains("令牌全文"))
    }

    @Test fun tamperingAnyFieldFailsSignature() {
        val tamperedUrl = signedFile(tamper = {
            it.put("queue_url", "https://evil.example.com")
        })
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID, failureOf(tamperedUrl),
        )
        val tamperedExpiry = signedFile(tamper = {
            it.put("expires_at", iso(now + 365L * 24 * 3600 * 1000))
        })
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID, failureOf(tamperedExpiry),
        )
        val wrongKey = signedFile(
            signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair(),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID, failureOf(wrongKey),
        )
        val unknownKey = signedFile(keyId = "unknown-key")
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID, failureOf(unknownKey),
        )
        val noSignature = signedFile(tamper = { it.remove("signature") })
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED, failureOf(noSignature),
        )
        val extraField = signedFile(tamper = { it.put("consent", true) })
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED, failureOf(extraField),
        )
    }

    @Test fun formatAndFieldRulesReject() {
        assertEquals(
            TryOnConfigImport.Failure.FORMAT_TOO_NEW,
            failureOf(signedFile(formatVersion = 2)),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf(signedFile(queueUrl = "http://tryon.example.com")),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf(signedFile(queueUrl = "https://user@tryon.example.com")),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf(signedFile(queueUrl = "https://tryon.example.com/?x=1")),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf(signedFile(appToken = "short")),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf("not json".toByteArray()),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            failureOf(ByteArray(TryOnConfigImport.MAX_FILE_BYTES + 1) { 0x20 }),
        )
    }

    @Test fun importWindowAndExpiryAreSeparate() {
        val issued = now - 4L * 24 * 3600 * 1000
        assertEquals(
            TryOnConfigImport.Failure.IMPORT_WINDOW_PASSED,
            failureOf(signedFile(issuedAt = issued)),
        )
        val expiredIssued = now - 100L * 24 * 3600 * 1000
        // 过期文件先撞导入窗；构造导入窗内但有效期已过的签名文件：
        // 签发 1 小时前、有效期写成签发后 30 分钟（跨度合法但已过期）。
        val shortLived = signedFile(
            issuedAt = now - 3600_000,
            expiresAt = now - 1800_000,
        )
        assertEquals(
            TryOnConfigImport.Failure.CONFIG_EXPIRED, failureOf(shortLived),
        )
        assertEquals(
            TryOnConfigImport.Failure.IMPORT_WINDOW_PASSED,
            failureOf(signedFile(issuedAt = expiredIssued)),
        )
        // 签名方把有效期拉到 1 年也拒绝，口径封顶在 App。
        val stretched = signedFile(
            expiresAt = now + 365L * 24 * 3600 * 1000,
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED, failureOf(stretched),
        )
    }

    @Test fun freshnessBoundaries() {
        val day = 24L * 3600 * 1000
        fun config(expires: Long?) = TryOnSemiAuto.Config(
            "https://tryon.example.com", token, expiresAtMillis = expires,
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.ACTIVE,
            TryOnConfigImport.freshness(config(now + 8 * day), now),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.EXPIRING_SOON,
            TryOnConfigImport.freshness(config(now + 7 * day), now),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.EXPIRED,
            TryOnConfigImport.freshness(config(now), now),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.ACTIVE,
            TryOnConfigImport.freshness(config(null), now),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED,
            TryOnConfigImport.freshness(TryOnSemiAuto.Config("", ""), now),
        )
    }

    @Test fun healthMappingSteps() {
        fun map(status: Int?, body: String = "") =
            TryOnConfigImport.mapHealth(status, body)
        assertEquals(
            TryOnConfigImport.Failure.ADDRESS_UNREACHABLE, map(null).failure,
        )
        assertEquals(
            listOf(true, false, false), map(401).stepStates,
        )
        assertEquals(
            TryOnConfigImport.Failure.TOKEN_ROLE, map(403).failure,
        )
        assertEquals(
            listOf(true, true, false), map(503).stepStates,
        )
        assertEquals(
            TryOnConfigImport.Failure.RATE_LIMITED, map(429).failure,
        )
        assertTrue(map(200, """{"status":"available"}""").allPassed)
        assertFalse(map(200, """{"status":"unavailable"}""").allPassed)
        assertEquals(
            TryOnConfigImport.Failure.SERVICE_UNSUPPORTED, map(404).failure,
        )
    }

    private class HealthTransport(var response: TryOnHttpResponse) : TryOnTransport {
        var healthCalls = 0
        var lastHeaders: Map<String, String>? = null
        override fun postMultipart(
            url: String, token: String, metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun get(
            url: String, token: String, acceptBytes: Boolean,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            lastHeaders = headers
            return response
        }

        override fun postEmpty(
            url: String, token: String, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun postJson(
            url: String, token: String, json: String, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun getHealth(url: String, token: String): TryOnHttpResponse {
            healthCalls++
            assertTrue(url.endsWith("/v1/health"))
            return response
        }
    }

    private fun controller(
        filesDir: File,
        transport: HealthTransport,
    ): Pair<TryOnSemiAutoStore, TryOnSemiAutoController> {
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val client = TryOnSemiAutoClient(
            config = { store.loadConfig() },
            transport = transport,
            deviceId = { store.deviceId() },
            deviceCredential = { store.deviceCredential() },
        )
        return store to TryOnSemiAutoController(
            store = store,
            queueStore = TryOnQueueStore(filesDir),
            client = client,
        )
    }

    @Test fun stagedImportOnlyReplacesWhenAllStepsPass() {
        val filesDir = temp.newFolder("files")
        val transport = HealthTransport(TryOnHttpResponse(401, "{}"))
        val (store, controller) = controller(filesDir, transport)
        store.saveConfig(
            TryOnSemiAuto.Config("https://old.example.com", "old-token-0123456789"),
        )
        store.recordConsent(now - 1000)
        val deviceIdBefore = store.deviceId()
        val staged = (parse(signedFile()) as TryOnConfigImport.ParseResult.Ok).staged

        val failed = controller.importStagedConfig(staged)
        assertFalse(failed.allPassed)
        assertEquals(
            TryOnConfigImport.Failure.TOKEN_INVALID, failed.failure,
        )
        // 失败保留旧配置、同意与设备凭据原样。
        assertEquals("https://old.example.com", store.loadConfig().baseUrl)
        assertTrue(store.loadConsent().isConsented)
        assertEquals(deviceIdBefore, store.deviceId())

        transport.response = TryOnHttpResponse(200, """{"status":"available"}""")
        val passed = controller.importStagedConfig(staged)
        assertTrue(passed.allPassed)
        val saved = store.loadConfig()
        assertEquals("https://tryon.example.com", saved.baseUrl)
        assertEquals(token, saved.token)
        assertEquals(staged.expiresAtMillis, saved.expiresAtMillis)
        assertEquals("test-key-1", saved.keyId)
        assertTrue(store.loadConsent().isConsented)
        // 落盘文件不含令牌明文。
        val raw = File(filesDir, "tryon-semi-auto/config.properties").readText()
        assertFalse(raw.contains(token))
    }

    @Test fun manualSaveDoesNotInheritImportMetadata() {
        val filesDir = temp.newFolder("manual")
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        store.saveConfig(
            TryOnSemiAuto.Config(
                "https://tryon.example.com", token,
                expiresAtMillis = now + 1000, keyId = "test-key-1",
                issuer = TryOnConfigImport.ISSUER,
            ),
        )
        store.saveConfig(
            TryOnSemiAuto.Config("https://manual.example.com", token),
        )
        val saved = store.loadConfig()
        assertEquals(null, saved.expiresAtMillis)
        assertEquals(null, saved.keyId)
        assertEquals(null, saved.issuer)
    }

    @Test fun expiredConfigBlocksNewUploadOnly() {
        val filesDir = temp.newFolder("expired")
        val transport = HealthTransport(
            TryOnHttpResponse(200, """{"status":"available"}"""),
        )
        val (store, controller) = controller(filesDir, transport)
        store.saveConfig(
            TryOnSemiAuto.Config(
                "https://tryon.example.com", token,
                expiresAtMillis = now - 1000, keyId = "test-key-1",
            ),
        )
        store.recordConsent(now - 2000)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2)
        val request = TryOnRequest(
            id = "tryon-0123abcd",
            outfitId = "outfit-1",
            itemNames = listOf("针织衫"),
            status = TryOnRequestStatus.PENDING,
            createdAtMillis = now,
        )
        val outcome = controller.upload(request, jpeg, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(
            (outcome as TryOnSemiAutoController.Outcome.Failed)
                .message.contains("已过期"),
        )
        // 取消不被过期阻断：本地取消路径仍给出结果而不是过期拦截。
        val cancel = controller.cancel("tryon-0123abcd", now)
        assertFalse(
            (cancel as? TryOnSemiAutoController.Outcome.Failed)
                ?.message?.contains("配置已过期") == true,
        )
    }

    @Test fun backupArchiveNeverContainsTryOnDirectory() {
        val out = ByteArrayOutputStream()
        BackupArchive.write(
            out, WardrobeData(), BackupSettings(), null, "0.1.0", now,
        )
        val file = File(temp.newFolder("backup"), "backup.zip")
        file.writeBytes(out.toByteArray())
        ZipFile(file).use { zip ->
            val names = zip.entries().toList().map { it.name }
            assertTrue(names.none { it.contains("tryon-semi-auto") })
        }
        // 塞入试穿配置条目的包整包拒绝，恢复不覆盖现有配置。
        val poisoned = File(file.parentFile, "poisoned.zip")
        ZipOutputStream(poisoned.outputStream()).use { zip ->
            ZipFile(file).use { source ->
                source.entries().toList().forEach { entry ->
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(source.getInputStream(entry).readBytes())
                    zip.closeEntry()
                }
            }
            zip.putNextEntry(ZipEntry("tryon-semi-auto/config.properties"))
            zip.write("baseUrl=https://evil.example.com".toByteArray())
            zip.closeEntry()
        }
        var rejected = false
        try {
            BackupArchive.read(poisoned)
        } catch (e: BackupException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test fun systemBackupRulesExcludeTryOnDirectory() {
        val backupRules = File("src/main/res/xml/backup_rules.xml").readText()
        val extraction = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(backupRules.contains("""path="tryon-semi-auto/""""))
        assertEquals(
            2, extraction.split("""path="tryon-semi-auto/"""").size - 1,
        )
    }
}
