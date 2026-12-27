package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.ConfigCodeRedeemTransport
import com.wenwen.wardrobe.data.tryon.PendingConfigCodeRedeem
import com.wenwen.wardrobe.data.tryon.PendingConfigCodeStore
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnConfigCode
import com.wenwen.wardrobe.data.tryon.TryOnConfigCodeClient
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.data.tryon.TryOnTransport
import com.wenwen.wardrobe.ui.tryon.ShortCodeOffsetMapping
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import java.io.File
import java.net.SocketTimeoutException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 配置短码兑换（Issue #645 片 2）：输码格式化与粘贴、兑换客户端假
 * 传输、幂等键暂存与清除、兑换后验签或连通性失败保留旧配置。
 * 全程假码与假配置，不真联网，码与令牌不进断言输出。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnConfigCode645Test {

    @get:Rule val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli()
    private val keyPair: KeyPair =
        KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val trusted = mapOf(
        "test-key-1" to Base64.getEncoder().encodeToString(keyPair.public.encoded),
    )
    private val token = "app-token-0123456789abcdef-8F3A"
    private val fakeCode = "12345678"

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()
        override fun decrypt(cipherText: String): String? =
            cipherText.removePrefix("enc:").reversed()
                .takeIf { cipherText.startsWith("enc:") }
    }

    private class MemoryPendingStore : PendingConfigCodeStore {
        var pending: PendingConfigCodeRedeem? = null
        override fun loadPendingConfigCodeRedeem() = pending
        override fun savePendingConfigCodeRedeem(pending: PendingConfigCodeRedeem) {
            this.pending = pending
        }

        override fun clearPendingConfigCodeRedeem() {
            pending = null
        }
    }

    private class FakeRedeemTransport(
        var handler: (String, String) -> TryOnHttpResponse,
    ) : ConfigCodeRedeemTransport {
        var calls = 0
        var lastUrl: String? = null
        var lastBody: String? = null
        override fun postRedeem(url: String, jsonBody: String): TryOnHttpResponse {
            calls++
            lastUrl = url
            lastBody = jsonBody
            return handler(url, jsonBody)
        }
    }

    private fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    private fun signedConfigText(tamperUrl: Boolean = false): String {
        val issuedAt = now - 60_000
        val canonical = TryOnConfigImport.canonicalBytes(
            1, TryOnConfigImport.ISSUER, "test-key-1", iso(issuedAt),
            iso(issuedAt + TryOnConfigImport.IMPORT_WINDOW_MILLIS),
            iso(issuedAt + TryOnConfigImport.CONFIG_VALIDITY_MILLIS),
            "https://tryon.example.com", token,
        )
        val signature = Signature.getInstance("Ed25519").run {
            initSign(keyPair.private)
            update(canonical)
            Base64.getEncoder().encodeToString(sign())
        }
        val json = JSONObject()
            .put("format_version", 1)
            .put("issuer", TryOnConfigImport.ISSUER)
            .put("key_id", "test-key-1")
            .put("issued_at", iso(issuedAt))
            .put(
                "import_deadline",
                iso(issuedAt + TryOnConfigImport.IMPORT_WINDOW_MILLIS),
            )
            .put(
                "expires_at",
                iso(issuedAt + TryOnConfigImport.CONFIG_VALIDITY_MILLIS),
            )
            .put(
                "queue_url",
                if (tamperUrl) "https://evil.example.com"
                else "https://tryon.example.com",
            )
            .put("app_token", token)
            .put("signature", signature)
        return json.toString()
    }

    private fun client(
        transport: FakeRedeemTransport,
        pending: PendingConfigCodeStore,
        keys: ArrayDeque<String> = ArrayDeque(
            listOf("AAAAAAAAAAAAAAAAAAAAAA", "BBBBBBBBBBBBBBBBBBBBBB"),
        ),
    ) = TryOnConfigCodeClient(
        transport = transport,
        pendingStore = pending,
        keyGenerator = { keys.removeFirst() },
    )

    @Test fun shortCodeInputNormalizesPasteAndGroupsFourPlusFour() {
        assertEquals("12345678", TryOnConfigCode.normalizeShortCodeInput("1234 5678"))
        assertEquals("12345678", TryOnConfigCode.normalizeShortCodeInput(" 1234-5678 "))
        assertEquals("12345678", TryOnConfigCode.normalizeShortCodeInput("123456789"))
        assertEquals("", TryOnConfigCode.normalizeShortCodeInput("短码"))
        assertEquals("1234 5678", TryOnConfigCode.formatShortCode("12345678"))
        assertEquals("1234 5", TryOnConfigCode.formatShortCode("12345"))
        assertEquals("123", TryOnConfigCode.formatShortCode("123"))
        assertTrue(TryOnConfigCode.isValidShortCode("00000000"))
        assertFalse(TryOnConfigCode.isValidShortCode("1234567"))
        assertFalse(TryOnConfigCode.isValidShortCode("1234567a"))
        // 光标映射：分组空格不占数字位。
        val mapping = ShortCodeOffsetMapping(8)
        assertEquals(4, mapping.originalToTransformed(4))
        assertEquals(6, mapping.originalToTransformed(5))
        assertEquals(9, mapping.originalToTransformed(8))
        assertEquals(4, mapping.transformedToOriginal(4))
        assertEquals(4, mapping.transformedToOriginal(5))
        assertEquals(8, mapping.transformedToOriginal(9))
    }

    @Test fun redeemSuccessPostsContractAndKeepsPendingUntilImport() {
        val pending = MemoryPendingStore()
        val transport = FakeRedeemTransport { _, _ ->
            TryOnHttpResponse(
                200, JSONObject().put("config", signedConfigText()).toString(),
            )
        }
        val result = client(transport, pending).redeemShortCode(fakeCode)
        assertTrue(result is TryOnConfigCodeClient.RedeemResult.Ok)
        assertEquals(
            TryOnConfigCode.RENDEZVOUS_BASE_URL + "/v1/config-codes/redeem",
            transport.lastUrl,
        )
        val body = JSONObject(transport.lastBody!!)
        assertEquals("short", body.getString("kind"))
        assertEquals(fakeCode, body.getString("code"))
        assertEquals(
            "AAAAAAAAAAAAAAAAAAAAAA", body.getString("idempotency_key"),
        )
        // 成功先保留暂存，连通性失败同键重试；导入成功才清。
        assertNotNull(pending.pending)
        assertFalse(result.toString().contains(token))
    }

    @Test fun redeemFailureMappingAndPendingSemantics() {
        fun run(status: Int): Pair<TryOnConfigCodeClient.RedeemResult, MemoryPendingStore> {
            val pending = MemoryPendingStore()
            val transport = FakeRedeemTransport { _, _ ->
                TryOnHttpResponse(status, "{}")
            }
            return client(transport, pending).redeemShortCode(fakeCode) to pending
        }
        // 404 同形与 400 格式都是终局，清暂存。
        for (status in listOf(404, 400)) {
            val (result, pending) = run(status)
            val failed = result as TryOnConfigCodeClient.RedeemResult.Failed
            assertEquals(TryOnConfigImport.Failure.CODE_INVALID, failed.failure)
            assertTrue(failed.terminal)
            assertNull(pending.pending)
        }
        // 429 限流保留同键，稍后再试不换键。
        val (limited, limitedPending) = run(429)
        assertEquals(
            TryOnConfigImport.Failure.CODE_RATE_LIMITED,
            (limited as TryOnConfigCodeClient.RedeemResult.Failed).failure,
        )
        assertNotNull(limitedPending.pending)
        // 503 故障与未跟随的 302 都按连不上，保留同键。
        for (status in listOf(503, 302, 500)) {
            val (result, pending) = run(status)
            assertEquals(
                TryOnConfigImport.Failure.CODE_UNREACHABLE,
                (result as TryOnConfigCodeClient.RedeemResult.Failed).failure,
            )
            assertNotNull(pending.pending)
        }
    }

    @Test fun redeemTimeoutOversizeAndMalformedKeepSameKeyForRetry() {
        val pending = MemoryPendingStore()
        var mode = 0
        val transport = FakeRedeemTransport { _, _ ->
            when (mode) {
                0 -> throw SocketTimeoutException("timeout")
                1 -> TryOnHttpResponse(
                    200, "x".repeat(TryOnConfigCode.MAX_RESPONSE_BYTES + 1),
                )
                2 -> TryOnHttpResponse(200, """{"nope":true}""")
                else -> TryOnHttpResponse(
                    200,
                    JSONObject().put("config", signedConfigText()).toString(),
                )
            }
        }
        val redeemClient = client(transport, pending)
        val bodies = mutableListOf<String>()
        repeat(3) {
            val result = redeemClient.redeemShortCode(fakeCode)
            assertEquals(
                TryOnConfigImport.Failure.CODE_UNREACHABLE,
                (result as TryOnConfigCodeClient.RedeemResult.Failed).failure,
            )
            bodies += transport.lastBody!!
            mode++
        }
        val ok = redeemClient.redeemShortCode(fakeCode)
        assertTrue(ok is TryOnConfigCodeClient.RedeemResult.Ok)
        bodies += transport.lastBody!!
        // 四次请求同一幂等键，进程内重试不换键。
        val keys = bodies.map { JSONObject(it).getString("idempotency_key") }
        assertEquals(List(4) { "AAAAAAAAAAAAAAAAAAAAAA" }, keys)
    }

    @Test fun invalidLocalCodeDoesNotCallNetworkOrClearPending() {
        val pending = MemoryPendingStore().apply {
            pending = PendingConfigCodeRedeem(
                "short",
                TryOnConfigCode.codeHash("short", fakeCode),
                "AAAAAAAAAAAAAAAAAAAAAA",
            )
        }
        val transport = FakeRedeemTransport { _, _ -> TryOnHttpResponse(200, "{}") }
        val result = client(transport, pending).redeemShortCode("123")
        assertEquals(
            TryOnConfigImport.Failure.CODE_INVALID,
            (result as TryOnConfigCodeClient.RedeemResult.Failed).failure,
        )
        assertEquals(0, transport.calls)
        assertNotNull(pending.pending)
    }

    @Test fun pendingStoreSurvivesNewInstanceAndEncryptsKey() {
        val filesDir = temp.newFolder("pending")
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        // 非回文假键：假加密是反转，全同字符反转后与原文相同测不出加密。
        val key = "AbCdEfGhIjKlMnOpQrStUv"
        val codeHash = TryOnConfigCode.codeHash("short", fakeCode)
        store.savePendingConfigCodeRedeem(
            PendingConfigCodeRedeem("short", codeHash, key),
        )
        val raw = File(
            filesDir, "tryon-semi-auto/config-code-pending.properties",
        ).readText()
        assertFalse(raw.contains(key))
        // 不存明文码，码哈希也不裸存（8 位码空间可离线枚举）。
        assertFalse(raw.contains(fakeCode))
        assertFalse(raw.contains(codeHash))
        // 新实例模拟进程死亡后重启，暂存还在，哈希绑的还是同一个码。
        val reopened = TryOnSemiAutoStore(filesDir, FakeCipher())
        assertEquals(key, reopened.loadPendingConfigCodeRedeem()?.idempotencyKey)
        assertEquals(codeHash, reopened.loadPendingConfigCodeRedeem()?.codeHash)
        reopened.clearPendingConfigCodeRedeem()
        assertNull(reopened.loadPendingConfigCodeRedeem())
    }

    @Test fun changedCodeAfterNetworkFailureGetsFreshKeySameCodeKeepsKey() {
        // 终审 P2：码 A 网络失败后改输 B，B 首兑不能带 A 的旧键，
        // 否则服务端按异键重放拒掉，B 必 404；同码重试仍同键。
        val pending = MemoryPendingStore()
        var online = false
        val transport = FakeRedeemTransport { _, _ ->
            if (!online) throw SocketTimeoutException("timeout")
            TryOnHttpResponse(
                200, JSONObject().put("config", signedConfigText()).toString(),
            )
        }
        val keys = ArrayDeque(
            listOf(
                "AAAAAAAAAAAAAAAAAAAAAA",
                "BBBBBBBBBBBBBBBBBBBBBB",
                "CCCCCCCCCCCCCCCCCCCCCC",
            ),
        )
        val redeemClient = client(transport, pending, keys)
        val sentKeys = mutableListOf<String>()
        fun redeem(code: String): TryOnConfigCodeClient.RedeemResult {
            val result = redeemClient.redeemShortCode(code)
            sentKeys += JSONObject(transport.lastBody!!)
                .getString("idempotency_key")
            return result
        }
        // A 网络失败保留暂存；A 同码重试同键。
        assertTrue(
            redeem(fakeCode) is TryOnConfigCodeClient.RedeemResult.Failed,
        )
        assertTrue(
            redeem(fakeCode) is TryOnConfigCodeClient.RedeemResult.Failed,
        )
        // 改输 B：必须换新键，暂存哈希随之绑 B。
        assertTrue(
            redeem("87654321") is TryOnConfigCodeClient.RedeemResult.Failed,
        )
        assertEquals(
            TryOnConfigCode.codeHash("short", "87654321"),
            pending.pending?.codeHash,
        )
        // B 同码重试同新键，成功也不再换键。
        online = true
        assertTrue(
            redeem("87654321") is TryOnConfigCodeClient.RedeemResult.Ok,
        )
        assertEquals(
            listOf(
                "AAAAAAAAAAAAAAAAAAAAAA",
                "AAAAAAAAAAAAAAAAAAAAAA",
                "BBBBBBBBBBBBBBBBBBBBBB",
                "BBBBBBBBBBBBBBBBBBBBBB",
            ),
            sentKeys,
        )
        // 哈希不等于明文码，不同码哈希不同。
        assertFalse(
            TryOnConfigCode.codeHash("short", fakeCode) == fakeCode,
        )
        assertFalse(
            TryOnConfigCode.codeHash("short", fakeCode) ==
                TryOnConfigCode.codeHash("short", "87654321"),
        )
    }

    private class HealthTransport(var response: TryOnHttpResponse) : TryOnTransport {
        override fun postMultipart(
            url: String, token: String, metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun get(
            url: String, token: String, acceptBytes: Boolean,
            headers: Map<String, String>,
        ): TryOnHttpResponse = response

        override fun postEmpty(
            url: String, token: String, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun postJson(
            url: String, token: String, json: String, headers: Map<String, String>,
        ): TryOnHttpResponse = TryOnHttpResponse(500)

        override fun getHealth(url: String, token: String): TryOnHttpResponse =
            response
    }

    private fun controller(
        filesDir: File,
        health: HealthTransport,
        redeem: FakeRedeemTransport,
    ): Pair<TryOnSemiAutoStore, TryOnSemiAutoController> {
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val semiAutoClient = TryOnSemiAutoClient(
            config = { store.loadConfig() },
            transport = health,
            deviceId = { store.deviceId() },
            deviceCredential = { store.deviceCredential() },
        )
        return store to TryOnSemiAutoController(
            store = store,
            queueStore = TryOnQueueStore(filesDir),
            client = semiAutoClient,
            configCodeClient = TryOnConfigCodeClient(
                transport = redeem,
                pendingStore = store,
                keyGenerator = { "AAAAAAAAAAAAAAAAAAAAAA" },
            ),
        )
    }

    @Test fun redeemThenSignatureFailureKeepsOldConfigAndClearsPending() {
        val filesDir = temp.newFolder("sigfail")
        val redeem = FakeRedeemTransport { _, _ ->
            TryOnHttpResponse(
                200,
                JSONObject().put("config", signedConfigText(tamperUrl = true))
                    .toString(),
            )
        }
        val (store, controller) = controller(
            filesDir, HealthTransport(TryOnHttpResponse(200, "{}")), redeem,
        )
        store.saveConfig(
            TryOnSemiAuto.Config("https://old.example.com", "old-token-0123456789"),
        )
        val outcome = controller.redeemShortCode(fakeCode, now, trusted)
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            (outcome as TryOnSemiAutoController.ConfigCodeRedeemOutcome.Failed)
                .failure,
        )
        assertEquals("https://old.example.com", store.loadConfig().baseUrl)
        assertNull(store.loadPendingConfigCodeRedeem())
    }

    @Test fun redeemThenHealthFailureKeepsOldConfigAndPendingThenSuccessClears() {
        val filesDir = temp.newFolder("healthfail")
        val redeem = FakeRedeemTransport { _, _ ->
            TryOnHttpResponse(
                200, JSONObject().put("config", signedConfigText()).toString(),
            )
        }
        val health = HealthTransport(TryOnHttpResponse(401, "{}"))
        val (store, controller) = controller(filesDir, health, redeem)
        store.saveConfig(
            TryOnSemiAuto.Config("https://old.example.com", "old-token-0123456789"),
        )
        store.recordConsent(now - 1000)
        val outcome = controller.redeemShortCode(fakeCode, now, trusted)
        val staged =
            (outcome as TryOnSemiAutoController.ConfigCodeRedeemOutcome.Staged)
                .staged
        assertEquals("8F3A", staged.tokenTail)

        val failed = controller.importStagedConfig(staged)
        assertFalse(failed.allPassed)
        assertEquals("https://old.example.com", store.loadConfig().baseUrl)
        // 连通性失败保留幂等暂存，同意不动（导入不等于同意）。
        assertNotNull(store.loadPendingConfigCodeRedeem())
        assertTrue(store.loadConsent().isConsented)

        health.response =
            TryOnHttpResponse(200, """{"status":"available"}""")
        val passed = controller.importStagedConfig(staged)
        assertTrue(passed.allPassed)
        assertEquals("https://tryon.example.com", store.loadConfig().baseUrl)
        assertNull(store.loadPendingConfigCodeRedeem())
        assertTrue(store.loadConsent().isConsented)
    }
}
