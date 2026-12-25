package com.wenwen.wardrobe.data.tryon

import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Issue #561（B2A）：试穿非 UI 逻辑补分支。
 * 主流程对应「试穿」：配置导入验签与过期、诚实失败文案、状态机、
 * 选图、队列记录持久化。断言结果与副作用，不真联网、不真生成。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnBranch561Test {

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0)
    private val webp = "RIFFxxxxWEBP".toByteArray(Charsets.US_ASCII)
    private val deviceId = "device-1234567890"

    // ---- 配置导入 ----

    private val keyPair: KeyPair =
        KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val trusted = mapOf(
        "test-key-1" to Base64.getEncoder().encodeToString(keyPair.public.encoded),
    )
    private val issuedMillis = Instant.parse("2026-12-20T00:00:00Z").toEpochMilli()
    private val nowMillis = issuedMillis + 60_000L

    private fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    private fun configJson(
        signer: KeyPair = keyPair,
        mutate: (MutableMap<String, Any>) -> Unit = {},
    ): ByteArray {
        val fields = mutableMapOf<String, Any>(
            "format_version" to 1,
            "issuer" to TryOnConfigImport.ISSUER,
            "key_id" to "test-key-1",
            "issued_at" to iso(issuedMillis),
            "import_deadline" to iso(issuedMillis + TryOnConfigImport.IMPORT_WINDOW_MILLIS),
            "expires_at" to iso(issuedMillis + TryOnConfigImport.CONFIG_VALIDITY_MILLIS),
            "queue_url" to "https://queue.example.com/",
            "app_token" to "token-1234567890abcdef",
        )
        mutate(fields)
        val canonical = TryOnConfigImport.canonicalBytes(
            formatVersion = (fields["format_version"] as? Number)?.toInt() ?: 1,
            issuer = fields["issuer"].toString(),
            keyId = fields["key_id"].toString(),
            issuedAt = fields["issued_at"].toString(),
            importDeadline = fields["import_deadline"].toString(),
            expiresAt = fields["expires_at"].toString(),
            queueUrl = fields["queue_url"].toString(),
            appToken = fields["app_token"].toString(),
        )
        val signature = Signature.getInstance("Ed25519").run {
            initSign(signer.private)
            update(canonical)
            Base64.getEncoder().encodeToString(sign())
        }
        val json = JSONObject()
        fields.forEach { (k, v) -> json.put(k, v) }
        json.put("signature", signature)
        return json.toString().toByteArray()
    }

    private fun parseFailure(
        bytes: ByteArray,
        now: Long = nowMillis,
    ): TryOnConfigImport.Failure {
        val result = TryOnConfigImport.parse(bytes, now, trusted)
        assertTrue("expected failure, got $result", result is TryOnConfigImport.ParseResult.Failed)
        return (result as TryOnConfigImport.ParseResult.Failed).failure
    }

    @Test fun configImportHappyPathAndStagedLabels() {
        val result = TryOnConfigImport.parse(configJson(), nowMillis, trusted)
        assertTrue(result is TryOnConfigImport.ParseResult.Ok)
        val staged = (result as TryOnConfigImport.ParseResult.Ok).staged
        assertEquals("https://queue.example.com", staged.queueUrl)
        assertEquals("cdef", staged.tokenTail)
        assertEquals("queue.example.com", staged.hostLabel)
        assertEquals(
            issuedMillis + TryOnConfigImport.CONFIG_VALIDITY_MILLIS,
            staged.expiresAtMillis,
        )
        val config = staged.toConfig()
        assertTrue(config.isConfigured)
        assertEquals("test-key-1", config.keyId)
        // 带端口与坏地址的 hostLabel 回退。
        assertEquals(
            "queue.example.com:8443",
            staged.copy(queueUrl = "https://queue.example.com:8443").hostLabel,
        )
        assertEquals("not a url", staged.copy(queueUrl = "not a url").hostLabel)
    }

    @Test fun configImportRejectionMatrix() {
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(ByteArray(0)),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(ByteArray(TryOnConfigImport.MAX_FILE_BYTES + 1) { 0x20 }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure("not json".toByteArray()),
        )
        // 重复字段、缺字段、多字段。
        val good = String(configJson(), Charsets.UTF_8)
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(good.replaceFirst("{", "{\"issuer\":\"x\",").toByteArray()),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(JSONObject(good).also { it.remove("app_token") }.toString().toByteArray()),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(JSONObject(good).put("extra", 1).toString().toByteArray()),
        )
        // 类型与空值。
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["format_version"] = 1.5 }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["format_version"] = "1" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["issuer"] = "" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["issuer"] = "bad\u0001issuer" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["format_version"] = 0 }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FORMAT_TOO_NEW,
            parseFailure(configJson { it["format_version"] = 2 }),
        )
        // 签名类：错 issuer、坏 key_id、未知 key、他人签名、坏签名编码。
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(configJson { it["issuer"] = "other" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(configJson { it["key_id"] = "bad key!" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(configJson { it["key_id"] = "unknown-key" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(
                configJson(
                    signer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair(),
                ),
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(
                JSONObject(good).put("signature", "!!!not-base64!!!")
                    .toString().toByteArray(),
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.SIGNATURE_INVALID,
            parseFailure(
                JSONObject(good)
                    .put("signature", Base64.getEncoder().encodeToString(ByteArray(10)))
                    .toString().toByteArray(),
            ),
        )
        // 地址与令牌规则（签名有效也拒绝）。
        listOf(
            "http://queue.example.com",
            "https://user:pass@queue.example.com",
            "https://queue.example.com?x=1",
            "https://queue.example.com#frag",
            " https://queue.example.com ",
        ).forEach { url ->
            assertEquals(
                url,
                TryOnConfigImport.Failure.FILE_DAMAGED,
                parseFailure(configJson { it["queue_url"] = url }),
            )
        }
        listOf("short", "x".repeat(513), "token with space-1234", "token\"quote-123456")
            .forEach { token ->
                assertEquals(
                    TryOnConfigImport.Failure.FILE_DAMAGED,
                    parseFailure(configJson { it["app_token"] = token }),
                )
            }
        // 时间规则：格式、未来签发、跨度封顶。
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["issued_at"] = "2026-12-20" }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(
                configJson {
                    it["issued_at"] = iso(nowMillis + 10 * 60_000L)
                    it["import_deadline"] =
                        iso(nowMillis + 10 * 60_000L + TryOnConfigImport.IMPORT_WINDOW_MILLIS)
                    it["expires_at"] =
                        iso(nowMillis + 10 * 60_000L + TryOnConfigImport.CONFIG_VALIDITY_MILLIS)
                },
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(
                configJson {
                    it["import_deadline"] =
                        iso(issuedMillis + TryOnConfigImport.IMPORT_WINDOW_MILLIS + 1000)
                },
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(
                configJson {
                    it["expires_at"] =
                        iso(issuedMillis + TryOnConfigImport.CONFIG_VALIDITY_MILLIS + 1000)
                },
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["import_deadline"] = iso(issuedMillis - 1000) }),
        )
        assertEquals(
            TryOnConfigImport.Failure.FILE_DAMAGED,
            parseFailure(configJson { it["expires_at"] = iso(issuedMillis) }),
        )
        // 导入窗与有效期过期分类。
        assertEquals(
            TryOnConfigImport.Failure.IMPORT_WINDOW_PASSED,
            parseFailure(
                configJson(),
                now = issuedMillis + TryOnConfigImport.IMPORT_WINDOW_MILLIS + 1,
            ),
        )
        assertEquals(
            TryOnConfigImport.Failure.CONFIG_EXPIRED,
            parseFailure(
                configJson {
                    it["expires_at"] = iso(issuedMillis + 3_600_000L)
                },
                now = issuedMillis + 3_600_000L,
            ),
        )
    }

    @Test fun configFreshnessHealthAndPreservedNote() {
        val unconfigured = TryOnSemiAuto.Config(baseUrl = "", token = "")
        assertEquals(
            TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED,
            TryOnConfigImport.freshness(unconfigured, nowMillis),
        )
        val manual = TryOnSemiAuto.Config(
            baseUrl = "https://queue.example.com", token = "token-1234",
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.ACTIVE,
            TryOnConfigImport.freshness(manual, nowMillis),
        )
        val expiring = manual.copy(
            expiresAtMillis = nowMillis + TryOnConfigImport.EXPIRY_REMINDER_MILLIS,
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.EXPIRING_SOON,
            TryOnConfigImport.freshness(expiring, nowMillis),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.ACTIVE,
            TryOnConfigImport.freshness(
                manual.copy(
                    expiresAtMillis =
                        nowMillis + TryOnConfigImport.EXPIRY_REMINDER_MILLIS + 1,
                ),
                nowMillis,
            ),
        )
        assertEquals(
            TryOnConfigImport.ConfigFreshness.EXPIRED,
            TryOnConfigImport.freshness(manual.copy(expiresAtMillis = nowMillis), nowMillis),
        )

        fun health(status: Int?, body: String = "") =
            TryOnConfigImport.mapHealth(status, body)
        assertEquals(
            TryOnConfigImport.Failure.ADDRESS_UNREACHABLE, health(null).failure,
        )
        assertEquals(listOf(false, false, false), health(null).stepStates)
        assertEquals(TryOnConfigImport.Failure.SERVICE_UNSUPPORTED, health(404).failure)
        assertEquals(TryOnConfigImport.Failure.TOKEN_INVALID, health(401).failure)
        assertEquals(TryOnConfigImport.Failure.TOKEN_ROLE, health(403).failure)
        assertEquals(TryOnConfigImport.Failure.RATE_LIMITED, health(429).failure)
        assertEquals(listOf(true, true, false), health(429).stepStates)
        assertEquals(TryOnConfigImport.Failure.QUEUE_UNAVAILABLE, health(503).failure)
        assertTrue(health(200, "{\"status\":\"available\"}").allPassed)
        assertEquals(
            TryOnConfigImport.Failure.QUEUE_UNAVAILABLE,
            health(200, "{\"status\":\"busy\"}").failure,
        )
        assertEquals(TryOnConfigImport.Failure.QUEUE_UNAVAILABLE, health(204).failure)
        assertEquals(TryOnConfigImport.Failure.QUEUE_UNAVAILABLE, health(500).failure)
        assertEquals(TryOnConfigImport.Failure.TOKEN_INVALID, health(400).failure)
        assertFalse(health(400).allPassed)

        assertTrue(TryOnConfigImport.preservedNote(hadConfig = true).contains("旧配置仍可用"))
        assertTrue(TryOnConfigImport.preservedNote(hadConfig = false).contains("未配置"))
        // 失败分类文案不带令牌、不为空。
        TryOnConfigImport.Failure.entries.forEach { failure ->
            assertTrue(failure.title.isNotBlank())
            assertTrue(failure.detail.isNotBlank())
            assertFalse(failure.detail.contains("token-1234"))
        }
        assertFalse(
            TryOnConfigImport.verifySignature(ByteArray(3), "bad", "bad-key"),
        )
    }

    // ---- SemiAuto 纯逻辑 ----

    @Test fun semiAutoUrlUploadAndResultValidation() {
        assertEquals("还没填队列地址", TryOnSemiAuto.validateBaseUrl("  "))
        assertEquals("队列地址格式不对", TryOnSemiAuto.validateBaseUrl("https://exa mple.com"))
        assertEquals(
            "队列地址必须以 https:// 开头",
            TryOnSemiAuto.validateBaseUrl("http://queue.example.com"),
        )
        assertEquals("队列地址缺少域名", TryOnSemiAuto.validateBaseUrl("https:///path"))
        assertEquals(
            "队列地址里不要带账号密码",
            TryOnSemiAuto.validateBaseUrl("https://u:p@queue.example.com"),
        )
        assertEquals(
            "队列地址不要带参数",
            TryOnSemiAuto.validateBaseUrl("https://queue.example.com?x=1"),
        )
        assertNull(TryOnSemiAuto.validateBaseUrl("https://queue.example.com/base"))
        assertEquals(
            "https://queue.example.com",
            TryOnSemiAuto.normalizedBaseUrl(" https://queue.example.com/// "),
        )
        assertFalse(TryOnSemiAuto.Config("", "token").isConfigured)
        assertFalse(
            TryOnSemiAuto.Config("https://queue.example.com", " ").isConfigured,
        )
        assertEquals("1234", TryOnSemiAuto.Config("https://q.example.com", " token1234 ").tokenTail)

        fun photo(role: String, bytes: ByteArray = jpeg, label: String = "") =
            TryOnSemiAuto.UploadPhoto(role, bytes, label = label)
        assertNull(TryOnSemiAuto.validateUpload(listOf(photo("person"), photo("item"))))
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person")) + (1..6).map { photo("item") },
            )!!.contains("照片太多"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(listOf(photo("item")))!!.contains("人物照"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("person"), photo("item")),
            )!!.contains("人物照"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(listOf(photo("person")))!!.contains("没有真实单品"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("item"), photo("other")),
            )!!.contains("角色不对"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("item", ByteArray(0))),
            )!!.contains("空文件"),
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("item", byteArrayOf(1, 2, 3))),
            )!!.contains("不是 WebP"),
        )
        val big = ByteArray((TryOnSemiAuto.MAX_PHOTO_BYTES + 1).toInt())
        jpeg.copyInto(big)
        assertTrue(
            TryOnSemiAuto.validateUpload(listOf(photo("person"), photo("item", big)))!!
                .contains("太大"),
        )
        // UploadPhoto 相等语义只看角色、哈希、标注。
        assertEquals(photo("item", jpeg, "封面"), photo("item", jpeg.copyOf(), "封面"))
        assertEquals(
            photo("item", jpeg, "封面").hashCode(),
            photo("item", jpeg.copyOf(), "封面").hashCode(),
        )
        assertFalse(photo("item", jpeg, "封面") == photo("person", jpeg, "封面"))
        assertFalse(photo("item", jpeg, "封面").equals("x"))

        assertEquals("image/jpeg", TryOnSemiAuto.detectImageType(jpeg))
        assertEquals("image/png", TryOnSemiAuto.detectImageType(png))
        assertEquals("image/webp", TryOnSemiAuto.detectImageType(webp))
        assertNull(TryOnSemiAuto.detectImageType(ByteArray(2)))
        assertNull(TryOnSemiAuto.detectImageType("RIFFxxxxWEBQ".toByteArray()))
        assertEquals("png", TryOnSemiAuto.extensionFor("image/png"))
        assertEquals("jpg", TryOnSemiAuto.extensionFor("image/jpeg"))
        assertEquals("webp", TryOnSemiAuto.extensionFor("image/webp"))
        assertEquals("webp", TryOnSemiAuto.extensionFor(null))

        assertTrue(TryOnSemiAuto.validateResult(ByteArray(0), null)!!.contains("空文件"))
        assertTrue(TryOnSemiAuto.validateResult(byteArrayOf(1), null)!!.contains("不是图片"))
        assertNull(TryOnSemiAuto.validateResult(jpeg, null))
        assertNull(TryOnSemiAuto.validateResult(jpeg, " "))
        assertNull(
            TryOnSemiAuto.validateResult(
                jpeg, TryOnSemiAuto.sha256Hex(jpeg).uppercase(),
            ),
        )
        assertTrue(
            TryOnSemiAuto.validateResult(jpeg, "0".repeat(64))!!.contains("校验对不上"),
        )
    }

    @Test fun semiAutoJsonBuildersAndParsers() {
        val photos = listOf(
            TryOnSemiAuto.UploadPhoto("person", jpeg, label = "人物照"),
            TryOnSemiAuto.UploadPhoto("item", png, label = "开衫·封面"),
        )
        val meta = TryOnSemiAuto.metaJson("req-1", "outfit_1", listOf("开衫"), photos, deviceId)
        assertTrue(meta.contains("\"outfitId\":\"outfit_1\""))
        assertTrue(meta.contains("照片顺序：人物照；开衫·封面"))
        assertTrue(meta.contains("\"field\":\"photo1\""))
        // outfitId 不合字符集时省略，不拒单。
        val metaBadOutfit =
            TryOnSemiAuto.metaJson("req-1", "bad outfit!", listOf("开衫"), photos, deviceId)
        assertFalse(metaBadOutfit.contains("outfitId"))
        // 无 label 回退单品清单；空 label 占位；超长截断 200。
        assertEquals(
            "单品：开衫、裤子",
            TryOnSemiAuto.photoOrderNote(listOf("开衫", "裤子"), listOf("", " ")),
        )
        assertEquals(
            "照片顺序：人物照；未标注",
            TryOnSemiAuto.photoOrderNote(emptyList(), listOf("人物照", "")),
        )
        assertEquals(
            200,
            TryOnSemiAuto.photoOrderNote(listOf("长".repeat(300)), emptyList()).length,
        )
        try {
            TryOnSemiAuto.metaJson("r", "o", emptyList(), photos, "short")
            fail("bad deviceId should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("deviceId"))
        }

        val sha = "a".repeat(64)
        val entries = listOf(
            TryOnSemiAuto.PhotoEntry.Cached("mk_0123456789abcdef0123456789abcdef", "person", sha, "人物照"),
            TryOnSemiAuto.PhotoEntry.Inline("photo0", "item", sha, "开衫·封面"),
        )
        val entryMeta = TryOnSemiAuto.metaJsonWithEntries(
            "req-2", "outfit-2", listOf("开衫"), entries, deviceId,
        )
        assertTrue(entryMeta.contains("\"markerId\":\"mk_0123456789abcdef0123456789abcdef\""))
        assertTrue(entryMeta.contains("\"field\":\"photo0\""))
        assertNull(TryOnSemiAuto.validateEntries(entries))
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(TryOnSemiAuto.PhotoEntry.Inline("photo0", "item", sha)),
            )!!.contains("人物照"),
        )
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(TryOnSemiAuto.PhotoEntry.Inline("photo0", "person", sha)),
            )!!.contains("没有真实单品"),
        )
        assertTrue(
            TryOnSemiAuto.validateEntries(
                entries + TryOnSemiAuto.PhotoEntry.Inline("photo1", "other", sha),
            )!!.contains("角色不对"),
        )
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(
                    TryOnSemiAuto.PhotoEntry.Inline("photo0", "person", "bad-sha"),
                    TryOnSemiAuto.PhotoEntry.Inline("photo1", "item", sha),
                ),
            )!!.contains("校验信息不对"),
        )
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(
                    TryOnSemiAuto.PhotoEntry.Cached("bad marker!", "person", sha),
                    TryOnSemiAuto.PhotoEntry.Inline("photo0", "item", sha),
                ),
            )!!.contains("标记不对"),
        )
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(
                    TryOnSemiAuto.PhotoEntry.Cached("mk_0123456789abcdef0123456789abcdef", "person", sha),
                    TryOnSemiAuto.PhotoEntry.Cached("mk_0123456789abcdef0123456789abcdef", "item", sha),
                ),
            )!!.contains("标记重复"),
        )

        assertTrue(
            TryOnSemiAuto.consentGrantJson(deviceId, listOf("queue"), 1)
                .contains("\"scopes\":[\"queue\"]"),
        )
        assertFalse(TryOnSemiAuto.consentRevokeJson(deviceId, null).contains("scope"))
        assertTrue(
            TryOnSemiAuto.consentRevokeJson(deviceId, "queue").contains("\"scope\":\"queue\""),
        )
        assertTrue(TryOnSemiAuto.markerRevokeJson(deviceId).contains(deviceId))

        // JSON 字段解析：转义、缺失、数组、整数、ISO 时间。
        assertEquals(
            "a\"b\\c\nd/e",
            TryOnSemiAuto.jsonStringField(
                "{\"status\":\"a\\\"b\\\\c\\nd\\/e\"}", "status",
            ),
        )
        assertNull(TryOnSemiAuto.jsonStringField("{}", "status"))
        assertEquals(
            listOf("h1", "h2"),
            TryOnSemiAuto.jsonStringArrayField("{\"hits\":[\"h1\",\"h2\"]}", "hits"),
        )
        assertTrue(TryOnSemiAuto.jsonStringArrayField("{}", "hits").isEmpty())
        assertEquals(42L, TryOnSemiAuto.jsonLongField("{\"n\":42}", "n"))
        assertEquals(-7L, TryOnSemiAuto.jsonLongField("{\"n\":-7}", "n"))
        assertNull(TryOnSemiAuto.jsonLongField("{\"n\":\"42\"}", "n"))
        assertEquals(
            issuedMillis,
            TryOnSemiAuto.parseIsoMillis("{\"expiresAt\":\"${iso(issuedMillis)}\"}", "expiresAt"),
        )
        assertNull(TryOnSemiAuto.parseIsoMillis("{\"expiresAt\":\"soon\"}", "expiresAt"))
        assertNull(TryOnSemiAuto.parseIsoMillis("{}", "expiresAt"))
        assertEquals(
            "\"a\\\"b\\\\c\\n\\r\\t\\u0001\"",
            TryOnSemiAuto.jsonQuote("a\"b\\c\n\r\t\u0001"),
        )

        // 标记清单核对严格性。
        val sent = setOf("m1", "m2")
        assertEquals(
            setOf("m1") to setOf("m2"),
            TryOnSemiAuto.parseCacheCheck(
                "{\"hits\":[\"m1\"],\"missing\":[\"m2\"]}", sent,
            ),
        )
        listOf(
            "{\"hits\":[\"m1\"]}",
            "{\"missing\":[\"m2\"]}",
            "{\"hits\":[\"m1\",\"m1\"],\"missing\":[\"m2\"]}",
            "{\"hits\":[\"m1\"],\"missing\":[\"m2\",\"m2\"]}",
            "{\"hits\":[\"m1\",\"m2\"],\"missing\":[\"m2\"]}",
            "{\"hits\":[\"m1\"],\"missing\":[\"ghost\"]}",
            "{\"hits\":[],\"missing\":[\"m2\"]}",
        ).forEach { body ->
            assertNull(body, TryOnSemiAuto.parseCacheCheck(body, sent))
        }

        // 内容指纹含 label 与旧口径不同，顺序敏感。
        val withLabel = TryOnSemiAuto.uploadContentHash(photos)
        val withoutLabel = TryOnSemiAuto.uploadContentHash(photos, includeLabel = false)
        assertFalse(withLabel == withoutLabel)
        assertFalse(withLabel == TryOnSemiAuto.uploadContentHash(photos.reversed()))
        assertEquals(withLabel, TryOnSemiAuto.uploadContentHash(photos))
    }

    @Test fun semiAutoStateConvergePollAndFriendlyError() {
        TryOnRemoteState.entries.forEach { state ->
            assertEquals(state, TryOnRemoteState.fromWireName(state.wireName))
            assertEquals(state.isTerminal, !state.isActive)
        }
        assertNull(TryOnRemoteState.fromWireName(null))
        assertNull(TryOnRemoteState.fromWireName("unknown"))
        assertEquals(
            TryOnRemoteState.DONE,
            TryOnSemiAuto.converge(TryOnRemoteState.DONE, TryOnRemoteState.CLAIMED),
        )
        assertEquals(
            TryOnRemoteState.CLAIMED,
            TryOnSemiAuto.converge(TryOnRemoteState.QUEUED, TryOnRemoteState.CLAIMED),
        )
        assertEquals(TryOnSemiAuto.POLL_INTERVAL_MILLIS, TryOnSemiAuto.pollDelayMillis(0))
        assertEquals(TryOnSemiAuto.POLL_INTERVAL_MILLIS, TryOnSemiAuto.pollDelayMillis(-3))
        assertTrue(
            TryOnSemiAuto.pollDelayMillis(3) > TryOnSemiAuto.pollDelayMillis(1),
        )
        assertEquals(
            TryOnSemiAuto.POLL_MAX_INTERVAL_MILLIS,
            TryOnSemiAuto.pollDelayMillis(100),
        )
        val cases = mapOf<Int?, String>(
            null to "没连上",
            401 to "令牌不对",
            403 to "令牌不对",
            404 to "找不到",
            409 to "状态已经变了",
            410 to "已过期",
            413 to "照片太大",
            415 to "格式队列不收",
            429 to "查得太密",
            500 to "暂时不可用",
            400 to "没收下",
        )
        cases.forEach { (status, part) ->
            assertTrue(
                "$status",
                TryOnSemiAuto.friendlyError(status, null).contains(part),
            )
        }
        assertTrue(
            TryOnSemiAuto.friendlyError(400, "id_conflict").contains("内容不同"),
        )
        // 响应派生字段。
        val ok = TryOnHttpResponse(200, "{\"status\":\"claimed\",\"code\":\"x\"}")
        assertTrue(ok.isSuccess)
        assertEquals("x", ok.errorCode)
        assertEquals(TryOnRemoteState.CLAIMED, ok.remoteState)
        assertFalse(TryOnHttpResponse(500).isSuccess)
        assertNull(TryOnHttpResponse(200, "{}").remoteState)
    }

    // ---- 页面状态机 ----

    private fun record(
        state: TryOnRemoteState,
        ackPending: Boolean = false,
        cancelUnconfirmed: Boolean = false,
        failureReason: String? = null,
        enqueuedAt: Long = 0L,
        updatedAt: Long = 0L,
    ) = TryOnRemoteRecord(
        id = "req-1", state = state, ackPending = ackPending,
        cancelUnconfirmed = cancelUnconfirmed, failureReason = failureReason,
        enqueuedAtMillis = enqueuedAt, updatedAtMillis = updatedAt,
    )

    @Test fun pageStateDeriveMatrix() {
        val active = TryOnConfigImport.ConfigFreshness.ACTIVE
        fun derive(
            freshness: TryOnConfigImport.ConfigFreshness = active,
            consented: Boolean = true,
            person: Boolean = true,
            latest: TryOnRemoteRecord? = null,
            previous: Boolean = false,
            now: Long = 120_000L,
        ) = TryOnPageStates.derive(freshness, consented, person, latest, previous, now)

        assertEquals(TryOnPagePhase.READY, derive().phase)
        assertTrue(derive().canSubmitNew)
        assertEquals(
            TryOnPagePhase.RESULT_READY,
            derive(previous = true).phase,
        )
        assertEquals(
            TryOnPagePhase.NOT_CONFIGURED,
            derive(TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED).phase,
        )
        assertEquals(
            TryOnPagePhase.CONFIG_EXPIRED,
            derive(TryOnConfigImport.ConfigFreshness.EXPIRED).phase,
        )
        assertEquals(
            TryOnPagePhase.READY,
            derive(TryOnConfigImport.ConfigFreshness.EXPIRING_SOON).phase,
        )
        assertEquals(TryOnPagePhase.NOT_CONSENTED, derive(consented = false).phase)
        assertEquals(TryOnPagePhase.NO_PERSON_PHOTO, derive(person = false).phase)
        assertFalse(derive(consented = false).canSubmitNew)

        // 活动单优先于配置门禁。
        val queued = derive(
            freshness = TryOnConfigImport.ConfigFreshness.EXPIRED,
            latest = record(TryOnRemoteState.QUEUED, enqueuedAt = 60_000L),
        )
        assertEquals(TryOnPagePhase.QUEUED, queued.phase)
        assertEquals(1L, queued.waitingMinutes)
        assertFalse(queued.canSubmitNew)
        assertEquals(
            TryOnPagePhase.GENERATING,
            derive(latest = record(TryOnRemoteState.CLAIMED)).phase,
        )
        assertEquals(
            TryOnPagePhase.QUEUED,
            derive(latest = record(TryOnRemoteState.LOCAL_PENDING)).phase,
        )
        assertEquals(
            TryOnPagePhase.RESULT_READY,
            derive(latest = record(TryOnRemoteState.RESULT_READY)).phase,
        )
        val ackDone = derive(latest = record(TryOnRemoteState.DONE, ackPending = true))
        assertEquals(TryOnPagePhase.RESULT_READY, ackDone.phase)
        assertFalse(ackDone.canSubmitNew)
        val cancelPending = derive(
            latest = record(TryOnRemoteState.CANCELLED, cancelUnconfirmed = true),
        )
        assertEquals(TryOnPagePhase.CANCELLED, cancelPending.phase)
        assertFalse(cancelPending.canSubmitNew)
        assertTrue(cancelPending.statusLabel.contains("删除确认中"))

        // 终态与门禁组合。
        val failed = derive(
            latest = record(TryOnRemoteState.FAILED, failureReason = "网络断了"),
        )
        assertEquals(TryOnPagePhase.FAILED, failed.phase)
        assertTrue(failed.canSubmitNew)
        assertTrue(failed.statusLabel.contains("没连上网"))
        val expiredNoReason = derive(latest = record(TryOnRemoteState.EXPIRED))
        assertEquals(TryOnPagePhase.FAILED, expiredNoReason.phase)
        assertTrue(expiredNoReason.failureReason!!.isNotBlank())
        val done = derive(latest = record(TryOnRemoteState.DONE))
        assertEquals(TryOnPagePhase.RESULT_READY, done.phase)
        assertTrue(done.hasPreviousResult)
        assertTrue(done.canSubmitNew)
        val cancelled = derive(latest = record(TryOnRemoteState.CANCELLED))
        assertEquals(TryOnPagePhase.CANCELLED, cancelled.phase)
        assertTrue(cancelled.canSubmitNew)
        assertEquals("已取消", cancelled.statusLabel)
        // 门禁时保留失败原因供展示。
        val gatedFailed = derive(
            consented = false,
            latest = record(TryOnRemoteState.FAILED, failureReason = "原因"),
        )
        assertEquals(TryOnPagePhase.NOT_CONSENTED, gatedFailed.phase)
        assertEquals("原因", gatedFailed.failureReason)
    }

    @Test fun pageStateLabelsWaitingAndHumanFailure() {
        assertEquals(0L, TryOnPageStates.waitingMinutes(0L, 100_000L))
        assertEquals(0L, TryOnPageStates.waitingMinutes(100_000L, 50_000L))
        assertEquals(2L, TryOnPageStates.waitingMinutes(0L + 1L, 121_000L))
        assertEquals("已等待不到 1 分钟", TryOnPageStates.waitingLabel(0))
        assertEquals("已等待约 5 分钟", TryOnPageStates.waitingLabel(5))
        assertEquals("已等待约 2 小时", TryOnPageStates.waitingLabel(120))
        assertEquals("已等待约 1 小时 5 分钟", TryOnPageStates.waitingLabel(65))
        assertEquals(
            "已等待约 1 分钟",
            TryOnPageStates.elapsedLabel(60_000L, 120_000L),
        )
        assertEquals(
            "这次没生成成功，再试一次",
            TryOnPageStates.humanFailureReason(null),
        )
        assertEquals(
            "这次没生成成功，再试一次",
            TryOnPageStates.humanFailureReason("  "),
        )
        assertTrue(
            TryOnPageStates.humanFailureReason("等太久了").contains("重新发一次"),
        )
        assertTrue(
            TryOnPageStates.humanFailureReason("网络错误").contains("没连上网"),
        )
        assertTrue(
            TryOnPageStates.humanFailureReason("令牌失效").contains("配置需要更新"),
        )
        assertTrue(
            TryOnPageStates.humanFailureReason("照片读不出来").contains("换一张"),
        )
        assertEquals(
            "这次没生成成功，再试一次",
            TryOnPageStates.humanFailureReason("Worker claimed 请求编号 123"),
        )
        assertEquals("光线太暗", TryOnPageStates.humanFailureReason(" 光线太暗 "))
        // 各 phase 状态文案无禁词。
        TryOnPagePhase.entries.forEach { phase ->
            val label = TryOnPageState(phase).statusLabel
            assertTrue(label.isNotBlank())
            TryOnPageStates.BANNED_WORDS.forEach { banned ->
                assertFalse("$phase label contains $banned", label.contains(banned))
            }
        }
        assertTrue(
            TryOnPageState(
                TryOnPagePhase.QUEUED,
                record = record(TryOnRemoteState.LOCAL_PENDING),
            ).statusLabel.contains("还没发出去"),
        )
        assertTrue(
            TryOnPageState(
                TryOnPagePhase.QUEUED, waitingMinutes = 3,
            ).statusLabel.contains("已等待约 3 分钟"),
        )
        assertTrue(
            TryOnPageState(
                TryOnPagePhase.RESULT_READY,
                record = record(TryOnRemoteState.RESULT_READY),
            ).statusLabel.contains("正在取回来"),
        )
        assertEquals(
            "试穿图好了",
            TryOnPageState(TryOnPagePhase.RESULT_READY).statusLabel,
        )
        assertNull(TryOnPageState(TryOnPagePhase.READY).waitingLabel)
        assertFalse(TryOnPageStates.isBlocking(record(TryOnRemoteState.DONE)))
        assertTrue(TryOnPageStates.isBlocking(record(TryOnRemoteState.QUEUED)))
        assertTrue(
            TryOnPageStates.isBlocking(record(TryOnRemoteState.DONE, ackPending = true)),
        )
    }

    // ---- 选图与照片准备 ----

    @Test fun photoSelectionMatrix() {
        fun row(
            id: String,
            hash: String,
            cover: Boolean = false,
            kind: PhotoKind = PhotoKind.FLAT,
            caption: String? = null,
            sort: Int = 0,
            deletedAt: Long? = null,
        ) = ItemPhoto(
            id = id, itemId = "i1", photoHash = hash, sortOrder = sort,
            isCover = cover, caption = caption, kind = kind, deletedAt = deletedAt,
        )
        val items = listOf(
            TryOnPhotoSelection.ItemInput(
                "i1", "开衫", "cover-hash",
                listOf(
                    row("p1", "cover-hash", cover = true, caption = "正面"),
                    row("p2", "detail-hash", kind = PhotoKind.DETAIL, sort = 2),
                    row("p3", "worn-hash", kind = PhotoKind.WORN, sort = 1),
                    row("p4", "flat-hash", kind = PhotoKind.FLAT, sort = 0),
                ),
            ),
            TryOnPhotoSelection.ItemInput("i2", "裤子", "pants-cover", emptyList()),
            TryOnPhotoSelection.ItemInput("i3", "鞋", null, emptyList()),
            TryOnPhotoSelection.ItemInput(
                "i4", "包", "  ",
                listOf(row("p5", "bag-detail", kind = PhotoKind.WORN, caption = "背着")),
            ),
        )
        val result = TryOnPhotoSelection.select(items, maxItemPhotos = 10)
        assertEquals(
            listOf("cover-hash", "pants-cover", "detail-hash", "bag-detail"),
            result.picks.map { it.photoHash },
        )
        assertEquals("封面·正面", result.picks[0].label)
        assertEquals("细节图", result.picks[2].label)
        assertEquals("背着", result.picks[3].label)
        assertEquals(0, result.droppedDetailCount)
        assertEquals(0, result.droppedCoverCount)
        // 上限截断：封面优先，角度图补位，截断如实计数。
        val capped = TryOnPhotoSelection.select(items, maxItemPhotos = 2)
        assertEquals(listOf("cover-hash", "pants-cover"), capped.picks.map { it.photoHash })
        assertEquals(2, capped.droppedDetailCount)
        val coverCapped = TryOnPhotoSelection.select(items, maxItemPhotos = 1)
        assertEquals(1, coverCapped.droppedCoverCount)
        val zero = TryOnPhotoSelection.select(items, maxItemPhotos = -1)
        assertTrue(zero.picks.isEmpty())
        assertEquals(2, zero.droppedCoverCount)
        // 已删照片不选；封面行缺失回退封面哈希；无 caption 角度图用种类名。
        val deleted = TryOnPhotoSelection.select(
            listOf(
                TryOnPhotoSelection.ItemInput(
                    "i1", "开衫", "fallback-cover",
                    listOf(
                        row("p1", "gone", cover = true, deletedAt = 5L),
                        row("p2", "worn-hash", kind = PhotoKind.WORN),
                    ),
                ),
            ),
            maxItemPhotos = 5,
        )
        assertEquals(listOf("fallback-cover", "worn-hash"), deleted.picks.map { it.photoHash })
        assertEquals("上身图", deleted.picks[1].label)
        assertEquals("封面", deleted.picks[0].label)
    }

    @Test fun photoPreparerScaledSizeAndBadInput() {
        assertEquals(0 to 0, TryOnPhotoPreparer.scaledSize(0, 100))
        assertEquals(0 to 0, TryOnPhotoPreparer.scaledSize(100, -1))
        assertEquals(800 to 600, TryOnPhotoPreparer.scaledSize(800, 600))
        assertEquals(1600 to 800, TryOnPhotoPreparer.scaledSize(3200, 1600))
        assertEquals(800 to 1600, TryOnPhotoPreparer.scaledSize(1600, 3200))
        assertEquals(1 to 1600, TryOnPhotoPreparer.scaledSize(1, 10000))
        assertNull(TryOnPhotoPreparer.prepareStream(ByteArrayInputStream(ByteArray(0))))
        assertNull(TryOnPhotoPreparer.prepareFile(File("/nonexistent/photo.jpg")))
        val dir = Files.createTempDirectory("tryon-preparer").toFile()
        try {
            assertNull(TryOnPhotoPreparer.prepareFile(dir))
            val empty = File(dir, "empty.jpg").apply { writeBytes(ByteArray(0)) }
            assertNull(TryOnPhotoPreparer.prepareFile(empty))
        } finally {
            dir.deleteRecursively()
        }
    }

    // ---- 队列记录存储 ----

    @Test fun queueStoreRoundTripCorruptionAndBackup() {
        val dir = Files.createTempDirectory("tryon-queue").toFile()
        try {
            val store = TryOnQueueStore(dir)
            assertTrue(store.load().isEmpty())
            assertEquals("tryon-results", store.resultsDir.name)
            val first = TryOnRequest(
                id = "tryon-00000001", createdAtMillis = 1000L, outfitId = "o1",
                itemNames = listOf("开衫\"粉\"", "裤子\\黑"),
                itemIds = listOf("i1", "i2"),
                status = TryOnRequestStatus.PENDING,
            )
            val second = first.copy(
                id = "tryon-00000002", status = TryOnRequestStatus.DONE,
                resultPath = "tryon-results/a.jpg", failureReason = null,
            )
            store.save(listOf(first))
            assertEquals(listOf(first), store.load())
            val upserted = store.upsert(second)
            assertEquals(2, upserted.size)
            val replaced = store.upsert(first.copy(failureReason = "失败\n原因"))
            assertEquals(2, replaced.size)
            assertEquals("失败\n原因", store.load().first().failureReason)
            assertEquals(second, store.load()[1])

            // 坏行跳过，好行保留；旧记录无 itemIds 解码为空表。
            val queueFile = File(dir, "tryon-queue/requests.jsonl")
            val goodLine = queueFile.readLines().first()
            queueFile.writeText(
                "not json\n\n$goodLine\n{\"id\":\"bad\"}\n" +
                    "{\"id\":\"tryon-00000003\",\"createdAtMillis\":5," +
                    "\"outfitId\":\"o9\",\"itemNames\":[\"鞋\"]," +
                    "\"status\":\"pending\",\"resultPath\":null," +
                    "\"failureReason\":null,\"extra\":true,\"flag\":false}\n",
            )
            val loaded = store.load()
            assertEquals(2, loaded.size)
            assertEquals(emptyList<String>(), loaded[1].itemIds)
            // 主文件整份损坏退回备份。
            store.save(loaded)
            queueFile.writeText("garbage{{{")
            assertEquals(loaded.map { it.id }, store.load().map { it.id })
            // 保存空表后主文件为空，仍退回备份不丢记录；删备份后才为空。
            store.save(emptyList())
            assertEquals(loaded.map { it.id }, store.load().map { it.id })
            File(dir, "tryon-queue/requests.jsonl.bak").delete()
            store.save(emptyList())
            assertTrue(store.load().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun transportDefaultsAndHttpsGuard() {
        val calls = mutableListOf<String>()
        val transport = object : TryOnTransport {
            override fun postMultipart(
                url: String,
                token: String,
                metaJson: String,
                photos: List<TryOnSemiAuto.UploadPhoto>,
                headers: Map<String, String>,
            ): TryOnHttpResponse {
                calls += "multipart:${photos.size}"
                return TryOnHttpResponse(200, "{}")
            }

            override fun get(
                url: String,
                token: String,
                acceptBytes: Boolean,
                headers: Map<String, String>,
            ): TryOnHttpResponse {
                calls += "get:$acceptBytes"
                return TryOnHttpResponse(200, "{}")
            }

            override fun postEmpty(
                url: String,
                token: String,
                headers: Map<String, String>,
            ) = TryOnHttpResponse(200, "{}")

            override fun postJson(
                url: String,
                token: String,
                json: String,
                headers: Map<String, String>,
            ) = TryOnHttpResponse(200, "{}")
        }
        // 默认 postMultipartFields 退回 photoN 命名路径；默认 getHealth 委托 get。
        transport.postMultipartFields(
            "https://q.example.com", "t", "{}",
            listOf("photo" to TryOnSemiAuto.UploadPhoto("person", jpeg)),
        )
        transport.getHealth("https://q.example.com/v1/health", "t")
        assertEquals(listOf("multipart:1", "get:false"), calls)
        // 生产传输拒绝明文地址，不真联网。
        try {
            HttpTryOnTransport().get("http://q.example.com", "t", acceptBytes = false)
            fail("http should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("HTTPS"))
        }
    }
}

/** 客户端端点、标记存储与半自动存储分支（假传输，不真联网）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnClientStore561Test {

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1)
    private val credential = "cred_" + "a".repeat(40)

    private class FakeTransport(
        var enrollStatus: Int = 200,
        var healthThrows: Boolean = false,
    ) : TryOnTransport {
        val calls = mutableListOf<String>()
        val headersSeen = mutableListOf<Map<String, String>>()
        override fun postMultipart(
            url: String, token: String, metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>, headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "POST $url photos=${photos.size} meta=$metaJson"
            headersSeen += headers
            return TryOnHttpResponse(201, "{\"status\":\"queued\"}")
        }
        override fun get(
            url: String, token: String, acceptBytes: Boolean,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "GET $url bytes=$acceptBytes"
            headersSeen += headers
            return TryOnHttpResponse(200, "{\"status\":\"claimed\"}", jpegResult)
        }
        override fun postEmpty(
            url: String, token: String, headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "POST-EMPTY $url"
            headersSeen += headers
            return TryOnHttpResponse(200, "{}")
        }
        override fun postJson(
            url: String, token: String, json: String, headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "POST-JSON $url $json"
            headersSeen += headers
            return if (url.endsWith("/v1/devices/enroll")) {
                TryOnHttpResponse(enrollStatus, "{}")
            } else {
                TryOnHttpResponse(200, "{\"hits\":[],\"missing\":[]}")
            }
        }
        override fun getHealth(url: String, token: String): TryOnHttpResponse {
            if (healthThrows) throw java.io.IOException("down")
            calls += "HEALTH $url"
            return TryOnHttpResponse(200, "{\"status\":\"available\"}")
        }
        companion object {
            val jpegResult = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9)
        }
    }

    private fun client(
        transport: FakeTransport,
        credentialValue: String = credential,
    ) = TryOnSemiAutoClient(
        config = {
            TryOnSemiAuto.Config("https://queue.example.com/", " token-1234 ")
        },
        transport = transport,
        deviceId = { "device-1234567890" },
        deviceCredential = { credentialValue },
    )

    @Test fun clientEndpointsEnrollCacheAndHeaders() {
        val transport = FakeTransport()
        val client = client(transport)
        val photos = listOf(
            TryOnSemiAuto.UploadPhoto("person", jpeg, label = "人物照"),
            TryOnSemiAuto.UploadPhoto("item", jpeg, label = "开衫·封面"),
        )
        assertEquals(201, client.createRequest("r1", "o1", listOf("开衫"), photos).status)
        // 登记只发生一次，后续请求复用进程内登记。
        assertEquals(
            TryOnRemoteState.CLAIMED, client.fetchStatus("r1").remoteState,
        )
        assertEquals(1, transport.calls.count { it.contains("/v1/devices/enroll") })
        assertTrue(client.downloadResult("r1").bytes.isNotEmpty())
        assertEquals(200, client.ack("r1").status)
        assertEquals(200, client.cancel("r1").status)
        val sha = "b".repeat(64)
        client.createRequestWithEntries(
            "r2", "o1", listOf("开衫"),
            listOf(
                TryOnSemiAuto.PhotoEntry.Cached(
                    "mk_0123456789abcdef0123456789abcdef", "person", sha, "人物照",
                ),
            ),
            listOf(TryOnSemiAuto.UploadPhoto("item", jpeg)),
        )
        client.grantConsent(listOf("queue"), 1)
        client.revokeConsent(null)
        client.revokeConsent("queue")
        val marker = TryOnPhotoMarker(
            marker = "mk_0123456789abcdef0123456789abcdef",
            scope = TryOnCacheScope.PERSON, sourceKey = "person", sha256 = sha,
        )
        client.checkMarkers(listOf(marker))
        client.uploadMarker(marker, TryOnSemiAuto.UploadPhoto("person", jpeg))
        client.revokeMarker(marker.marker)
        val joined = transport.calls.joinToString("\n")
        listOf(
            "/v1/requests", "/v1/requests/r1/result", "/v1/requests/r1/ack",
            "/v1/requests/r1/cancel", "/v1/consent", "/v1/consent/revoke",
            "/v1/markers/check", "/v1/markers/mk_0123456789abcdef0123456789abcdef/revoke",
        ).forEach { assertTrue(it, joined.contains(it)) }
        assertTrue(
            transport.headersSeen.all {
                it["x-device-id"] == "device-1234567890" &&
                    it["x-device-credential"] == credential
            },
        )
        // 健康检查不登记、不带凭据。
        val before = transport.calls.size
        assertTrue(client.healthCheck("https://queue.example.com", "t").allPassed)
        assertEquals(before + 1, transport.calls.size)
        assertEquals(
            TryOnConfigImport.Failure.ADDRESS_UNREACHABLE,
            client.healthCheck("http://queue.example.com", "t").failure,
        )
        assertEquals(
            TryOnConfigImport.Failure.ADDRESS_UNREACHABLE,
            client.healthCheck("https://queue.example.com", " ").failure,
        )
        val throwing = client(FakeTransport(healthThrows = true))
        assertEquals(
            TryOnConfigImport.Failure.ADDRESS_UNREACHABLE,
            throwing.healthCheck("https://queue.example.com", "t").failure,
        )
    }

    @Test fun clientEnrollFailureBlocksAndBadCredentialThrows() {
        val transport = FakeTransport(enrollStatus = 403)
        val client = client(transport)
        val response = client.fetchStatus("r1")
        assertEquals(403, response.status)
        assertFalse(transport.calls.any { it.startsWith("GET") })
        try {
            client(FakeTransport(), credentialValue = "short").fetchStatus("r1")
            fail("bad credential should throw")
        } catch (e: IllegalArgumentException) {
            assertTrue((e.message ?: "").contains("凭据"))
        }
    }

    @Test fun markerStoreConsentAndCorruption() {
        val dir = Files.createTempDirectory("tryon-marker").toFile()
        try {
            val store = TryOnPhotoMarkerStore(dir)
            assertTrue(store.loadMarkers().isEmpty())
            assertFalse(store.loadCacheConsent().anyConsented)
            val marker = TryOnPhotoMarker(
                marker = TryOnPhotoMarkers.newMarker(),
                scope = TryOnCacheScope.ITEM,
                sourceKey = TryOnPhotoMarkers.itemSourceKey("i1", isCover = true),
                sha256 = "c".repeat(64),
                state = TryOnMarkerState.CACHED,
                createdAtMillis = 1, updatedAtMillis = 2, expiresAtMillis = 10_000,
            )
            assertTrue(TryOnPhotoMarkers.isValidMarker(marker.marker))
            assertFalse(TryOnPhotoMarkers.isValidMarker("mk_xyz"))
            assertEquals("i1#detail", TryOnPhotoMarkers.itemSourceKey("i1", false))
            assertTrue(marker.isUsableAt(9_999))
            assertFalse(marker.isUsableAt(10_000))
            val revoked = marker.copy(
                marker = TryOnPhotoMarkers.newMarker(),
                state = TryOnMarkerState.REVOKED, deletePending = true,
            )
            store.saveMarkers(listOf(marker, revoked))
            assertEquals(2, store.loadMarkers().size)
            assertEquals(
                marker.marker,
                store.activeMarkerFor(
                    TryOnCacheScope.ITEM, "i1#cover", "c".repeat(64),
                )?.marker,
            )
            assertNull(
                store.activeMarkerFor(TryOnCacheScope.ITEM, "i1#cover", "d".repeat(64)),
            )
            assertEquals(listOf(revoked.marker), store.pendingDeletes().map { it.marker })
            // 坏行跳过：坏标记、坏 scope、坏 state、缺字段。
            val file = File(dir, "${TryOnSemiAutoStore.DIR}/photo-markers.jsonl")
            file.appendText(
                "{\"marker\":\"bad\",\"scope\":\"item\",\"sourceKey\":\"x\"," +
                    "\"sha256\":\"s\",\"state\":\"cached\"}\n" +
                    "{\"marker\":\"${marker.marker}\",\"scope\":\"nope\"," +
                    "\"sourceKey\":\"x\",\"sha256\":\"s\",\"state\":\"cached\"}\n" +
                    "{\"marker\":\"${marker.marker}\",\"scope\":\"item\"," +
                    "\"sourceKey\":\"x\",\"sha256\":\"s\",\"state\":\"nope\"}\n" +
                    "{\"scope\":\"item\"}\n\n",
            )
            assertEquals(2, store.loadMarkers().size)
            store.saveMarkers(emptyList())
            assertTrue(store.loadMarkers().isEmpty())

            val consent = TryOnCacheConsentRecord(
                version = TryOnSemiAuto.CACHE_CONSENT_VERSION,
                personConsentedAtMillis = 100, personRevokedAtMillis = 50,
                itemConsentedAtMillis = 100, itemRevokedAtMillis = 100,
            )
            assertTrue(consent.isConsented(TryOnCacheScope.PERSON))
            assertFalse(consent.isConsented(TryOnCacheScope.ITEM))
            assertTrue(consent.anyConsented)
            assertFalse(consent.copy(version = 1).anyConsented)
            store.saveCacheConsent(consent)
            assertEquals(consent, store.loadCacheConsent())
            assertEquals(
                TryOnCacheScope.PERSON, TryOnCacheScope.fromWireName("person"),
            )
            assertNull(TryOnCacheScope.fromWireName(null))
            assertNull(TryOnMarkerState.fromWireName("nope"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun semiAutoStoreConfigConsentRecordsAndPersonPhoto() {
        val dir = Files.createTempDirectory("tryon-store").toFile()
        try {
            val cipher = object : SecretCipher {
                override fun encrypt(plain: String): String =
                    "enc:" + plain.reversed()
                override fun decrypt(cipherText: String): String? =
                    cipherText.removePrefix("enc:").reversed()
                        .takeIf { cipherText.startsWith("enc:") }
            }
            val store = TryOnSemiAutoStore(dir, cipher)
            assertFalse(store.loadConfig().isConfigured)
            store.saveConfig(
                TryOnSemiAuto.Config(
                    baseUrl = "https://queue.example.com/",
                    token = "token-1234", expiresAtMillis = 999,
                    keyId = "k1", issuer = "issuer",
                ),
            )
            val loaded = store.loadConfig()
            assertEquals("https://queue.example.com", loaded.baseUrl)
            assertEquals("token-1234", loaded.token)
            assertEquals(999L, loaded.expiresAtMillis)
            assertEquals("k1", loaded.keyId)
            // 手动保存不继承导入元数据；令牌不存明文。
            store.saveConfig(
                TryOnSemiAuto.Config("https://queue.example.com", "token-5678"),
            )
            assertNull(store.loadConfig().expiresAtMillis)
            val raw = File(dir, "${TryOnSemiAutoStore.DIR}/config.properties")
                .readText()
            assertFalse(raw.contains("token-5678"))
            store.clearConfig()
            assertFalse(store.loadConfig().isConfigured)

            assertFalse(store.loadConsent().isConsented)
            assertTrue(store.recordConsent(100).isConsented)
            assertFalse(store.recordRevoke(200).isConsented)
            assertTrue(store.recordConsent(300).isConsented)

            val deviceId = store.deviceId()
            assertEquals(deviceId, store.deviceId())
            assertTrue(deviceId.isNotBlank())
            val credential1 = store.deviceCredential()
            assertEquals(credential1, store.deviceCredential())
            assertTrue(credential1.length >= 32)

            store.markPendingConsentRevoke(null, 100)
            store.markPendingConsentRevoke("queue", 200)
            assertEquals(2, store.pendingConsentRevokes().size)
            store.clearPendingConsentRevoke(null, 100)
            assertEquals(setOf("queue"), store.pendingConsentRevokes().keys)
            store.clearPendingConsentRevoke("queue", 999)
            assertEquals(1, store.pendingConsentRevokes().size)

            assertFalse(store.hasPersonPhoto())
            store.savePersonPhoto(jpeg)
            assertTrue(store.hasPersonPhoto())
            assertTrue(store.deletePersonPhoto())
            assertFalse(store.hasPersonPhoto())
            assertTrue(store.deletePersonPhoto())

            val record = TryOnRemoteRecord(
                id = "r1", state = TryOnRemoteState.QUEUED,
                outfitId = "o1", attempt = 2, enqueuedAtMillis = 50,
                updatedAtMillis = 60,
            )
            store.upsertRecord(record)
            store.upsertRecord(record.copy(state = TryOnRemoteState.CLAIMED))
            assertEquals(1, store.loadRecords().size)
            assertEquals(TryOnRemoteState.CLAIMED, store.recordFor("r1")?.state)
            assertNull(store.recordFor("missing"))

            store.markDoneUnseen("r1")
            assertEquals(setOf("r1"), store.loadUnseenDoneIds())
            store.markDoneSeen("r1")
            assertTrue(store.loadUnseenDoneIds().isEmpty())
            assertTrue(store.markDoneNotified("r1"))
            assertFalse(store.markDoneNotified("r1"))
            assertEquals(setOf("r1"), store.loadNotifiedDoneIds())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun storeCancelIntentsRecordsCorruptionAndPhotoBackup() {
        val dir = Files.createTempDirectory("tryon-store2").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, object : SecretCipher {
                override fun encrypt(plain: String) = plain
                override fun decrypt(cipherText: String) = cipherText
            })
            store.markCancelIntent("", 1000)
            assertTrue(store.loadCancelIntents(1000).isEmpty())
            store.markCancelIntent("o1", 1000, sendSeq = 3)
            store.markCancelIntent("o2", 2000, sendSeq = 1)
            assertEquals(mapOf("o1" to 1000L, "o2" to 2000L), store.loadCancelIntents(3000))
            // 过期意图自动失效。
            assertTrue(
                store.loadCancelIntents(1000 + TryOnSemiAutoStore.CANCEL_INTENT_TTL_MILLIS + 1)
                    .keys == setOf("o2"),
            )
            store.clearCancelIntentIfBeforeSeq("o1", beforeSeq = 3, nowMillis = 3000)
            assertTrue("o1" in store.loadCancelIntents(3000))
            store.clearCancelIntentIfBeforeSeq("o1", beforeSeq = 4, nowMillis = 3000)
            assertFalse("o1" in store.loadCancelIntents(3000))
            store.clearCancelIntentIfBeforeSeq("missing", 9, 3000)
            store.clearCancelIntent("missing", 3000)
            store.clearCancelIntent("o2", 3000)
            assertTrue(store.loadCancelIntents(3000).isEmpty())

            store.markDoneUnseen(" ")
            assertTrue(store.loadUnseenDoneIds().isEmpty())
            assertFalse(store.markDoneNotified(""))
            store.markDoneSeen("missing")

            // 记录坏行跳过，旧记录缺字段回退默认。
            val records = File(dir, "${TryOnSemiAutoStore.DIR}/remote-records.jsonl")
            records.parentFile.mkdirs()
            records.writeText(
                "{\"state\":\"queued\"}\n" +
                    "{\"id\":\"r-old\",\"state\":\"done\"}\n" +
                    "{\"id\":\"r-bad\",\"state\":\"nope\"}\n\n",
            )
            val loaded = store.loadRecords()
            assertEquals(1, loaded.size)
            assertEquals(1, loaded[0].attempt)
            assertNull(loaded[0].outfitId)

            // 人物照只剩备份时自愈恢复；换照保留新照。
            val photoDir = File(dir, TryOnSemiAutoStore.DIR)
            File(photoDir, "person-photo.jpg.bak").writeBytes(jpeg)
            assertTrue(store.hasPersonPhoto())
            assertTrue(File(photoDir, "person-photo.jpg").isFile)
            store.savePersonPhoto(byteArrayOf(9, 9, 9))
            assertEquals(3, File(photoDir, "person-photo.jpg").length())
            assertFalse(File(photoDir, "person-photo.jpg.bak").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun queueParserEscapesAndPreparerRealBitmap() {
        val dir = Files.createTempDirectory("tryon-queue2").toFile()
        try {
            val store = TryOnQueueStore(dir)
            val queueDir = File(dir, "tryon-queue").apply { mkdirs() }
            File(queueDir, "requests.jsonl").writeText(
                "{\"id\":\"tryon-0000000a\",\"createdAtMillis\":-5," +
                    "\"outfitId\":\"o\\u0041\",\"itemNames\":[\"a\\/b\",\"c\\bd\",\"e\\ff\"]," +
                    "\"itemIds\":[],\"status\":\"failed\",\"resultPath\":null," +
                    "\"failureReason\":\"x\\ty\"}\n" +
                    "{\"id\":\"tryon-0000000b\",\"createdAtMillis\":1," +
                    "\"outfitId\":\"o\",\"itemNames\":[1],\"status\":\"pending\"}\n" +
                    "{\"id\":\"tryon-0000000c\",\"createdAtMillis\":\"1\"," +
                    "\"outfitId\":\"o\",\"itemNames\":[],\"status\":\"pending\"}\n" +
                    "{bad json}\n" +
                    "{\"id\":\"tryon-0000000d\"}\n",
            )
            val loaded = store.load()
            assertEquals(1, loaded.size)
            assertEquals("oA", loaded[0].outfitId)
            assertEquals(listOf("a/b", "c\bd", "e\u000Cf"), loaded[0].itemNames)
            assertEquals(-5L, loaded[0].createdAtMillis)

            // 真位图压缩往返：小图不放大，大图长边收敛。
            fun pngBytes(w: Int, h: Int): ByteArray {
                val bitmap = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888,
                )
                val out = java.io.ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                return out.toByteArray()
            }
            val small = TryOnPhotoPreparer.prepareStream(
                ByteArrayInputStream(pngBytes(64, 48)),
            )!!
            assertEquals("image/jpeg", TryOnSemiAuto.detectImageType(small))
            val smallBounds = android.graphics.BitmapFactory.Options()
                .apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(small, 0, small.size, smallBounds)
            assertEquals(64, smallBounds.outWidth)
            assertEquals(48, smallBounds.outHeight)
            val largeFile = File(dir, "large.png").apply {
                writeBytes(pngBytes(3200, 1600))
            }
            val large = TryOnPhotoPreparer.prepareFile(largeFile)!!
            assertEquals("image/jpeg", TryOnSemiAuto.detectImageType(large))
            val largeBounds = android.graphics.BitmapFactory.Options()
                .apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(large, 0, large.size, largeBounds)
            assertTrue(largeBounds.outWidth in 1..TryOnPhotoPreparer.MAX_EDGE)
            assertTrue(largeBounds.outHeight in 1..TryOnPhotoPreparer.MAX_EDGE)
        } finally {
            dir.deleteRecursively()
        }
    }
}
