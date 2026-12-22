package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnCacheConsentRecord
import com.wenwen.wardrobe.data.tryon.TryOnCacheScope
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import com.wenwen.wardrobe.data.tryon.TryOnMarkerState
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarker
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkerStore
import com.wenwen.wardrobe.data.tryon.TryOnPhotoMarkers
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.data.tryon.TryOnTransport
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 照片标记缓存 App 侧：双同意默认关、首次按需上传、增量清单补传、
 * 第二次只发清单、换图删图撤销、失败退手动、轮询退避。
 */
// 纯 JVM 用例：控制器与标记存储不依赖 Android 运行时，离线可跑。
class TryOnPhotoMarkerControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val jpegA = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
    private val jpegB = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9, 8, 7, 6)
    private val jpegC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 5, 5, 5, 5, 5)

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()
        override fun decrypt(cipherText: String): String? =
            cipherText.removePrefix("enc:").reversed()
                .takeIf { cipherText.startsWith("enc:") }
    }

    /** 模拟 Worker 标记端（统一契约）：stored 集合决定 check 缺失。 */
    private class FakeCacheTransport : TryOnTransport {
        val stored = mutableSetOf<String>()
        var checkStatus = 200
        var cacheUploadStatus = 200
        var revokeStatus = 200
        var grantStatus = 200
        var revokeDeletionPending = false
        var statusResponse = TryOnHttpResponse(200, """{"status":"queued"}""")
        val checkJsons = mutableListOf<String>()
        val revokeUrls = mutableListOf<String>()
        val grantJsons = mutableListOf<String>()
        val consentRevokeJsons = mutableListOf<String>()
        val cacheUploadPhotoCounts = mutableListOf<Int>()
        val cacheUploadFields = mutableListOf<String>()
        val cacheUploadMetas = mutableListOf<String>()
        val createMetas = mutableListOf<String>()
        val createPhotoCounts = mutableListOf<Int>()
        var statusCalls = 0
        var checkBodyOverride: String? = null
        var consentRevokeStatus = 200
        var grantFailScopes = setOf<String>()
        val seenHeaders = mutableListOf<Map<String, String>>()

        private fun markersIn(text: String): List<String> =
            Regex("mk_[0-9a-f]{32}").findAll(text).map { it.value }.toList()

        override fun postMultipart(
            url: String,
            token: String,
            metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            createMetas += metaJson
            createPhotoCounts += photos.size
            return TryOnHttpResponse(201, """{"status":"queued"}""")
        }

        override fun postMultipartFields(
            url: String,
            token: String,
            metaJson: String,
            fields: List<Pair<String, TryOnSemiAuto.UploadPhoto>>,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            check(url.endsWith("/v1/markers")) { "unexpected url $url" }
            cacheUploadPhotoCounts += fields.size
            cacheUploadFields += fields.map { it.first }
            cacheUploadMetas += metaJson
            if (cacheUploadStatus !in 200..299) {
                return TryOnHttpResponse(cacheUploadStatus, "{}")
            }
            val marker = markersIn(metaJson).single()
            stored += marker
            return TryOnHttpResponse(
                201,
                """{"markerId":"$marker","expiresAt":"2030-01-01T00:00:00Z"}""",
            )
        }

        override fun get(url: String, token: String, acceptBytes: Boolean, headers: Map<String, String>): TryOnHttpResponse {
            statusCalls++
            return statusResponse
        }

        override fun postEmpty(url: String, token: String, headers: Map<String, String>): TryOnHttpResponse =
            TryOnHttpResponse(200, """{"status":"cancelled"}""")

        override fun postJson(url: String, token: String, json: String, headers: Map<String, String>): TryOnHttpResponse {
            seenHeaders += headers
            return when {
                url.endsWith("/v1/devices/enroll") ->
                    TryOnHttpResponse(200, "{\"enrolled\":true}")
                url.endsWith("/v1/consent") -> {
                    grantJsons += json
                    val failed = grantFailScopes.any { json.contains(it) }
                    TryOnHttpResponse(
                        if (failed) 403 else grantStatus,
                        """{"granted":[]}""",
                    )
                }
                url.endsWith("/v1/consent/revoke") -> {
                    consentRevokeJsons += json
                    TryOnHttpResponse(
                        consentRevokeStatus, """{"revoked":true}""",
                    )
                }
                url.endsWith("/v1/markers/check") -> {
                    checkJsons += json
                    if (checkStatus !in 200..299) {
                        TryOnHttpResponse(checkStatus, "{}")
                    } else if (checkBodyOverride != null) {
                        TryOnHttpResponse(200, checkBodyOverride!!)
                    } else {
                        val ids = markersIn(json)
                        val missing = ids.filter { it !in stored }
                        val hits = ids.filter { it in stored }
                        TryOnHttpResponse(
                            200,
                            """{"hits":[${hits.joinToString(",") { "\"$it\"" }}],""" +
                                """"missing":[${missing.joinToString(",") { "\"$it\"" }}]}""",
                        )
                    }
                }
                url.contains("/v1/markers/") && url.endsWith("/revoke") -> {
                    revokeUrls += url
                    if (revokeStatus !in 200..299) {
                        TryOnHttpResponse(revokeStatus, "{}")
                    } else {
                        val marker = markersIn(url).single()
                        if (!revokeDeletionPending) stored -= marker
                        TryOnHttpResponse(
                            200,
                            """{"markerId":"$marker","revoked":true,""" +
                                """"deletionPending":$revokeDeletionPending}""",
                        )
                    }
                }
                else -> TryOnHttpResponse(404, "{}")
            }
        }
    }

    private fun fixture(
        transport: FakeCacheTransport = FakeCacheTransport(),
    ): Pair<TryOnSemiAutoController, TryOnQueueStore> {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val queueStore = TryOnQueueStore(filesDir)
        val controller = TryOnSemiAutoController(
            store = store,
            queueStore = queueStore,
            client = TryOnSemiAutoClient(
                config = { store.loadConfig() }, transport = transport,
                deviceId = { store.deviceId() },
                deviceCredential = { store.deviceCredential() },
            ),
            imageValidator = { true },
        )
        controller.saveConfig(
            TryOnSemiAuto.Config("https://queue.example.com", "secret-token"),
        )
        return controller to queueStore
    }

    private fun request(id: String) = TryOnRequest(
        id = id,
        createdAtMillis = now,
        outfitId = "outfit-1",
        itemNames = listOf("羊绒大衣"),
    )

    private fun consentedWithCache(
        controller: TryOnSemiAutoController,
        person: Boolean = true,
        item: Boolean = true,
    ) {
        controller.recordConsent(now)
        if (person) controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        if (item) controller.setCacheConsent(TryOnCacheScope.ITEM, true, now)
    }

    @Test fun cacheConsentDefaultsOffSeparateAndNoPreUpload() {
        val transport = FakeCacheTransport()
        val (controller, _) = fixture(transport)
        assertFalse(controller.cacheConsent().isConsented(TryOnCacheScope.PERSON))
        assertFalse(controller.cacheConsent().isConsented(TryOnCacheScope.ITEM))
        // 没同意上传之前不能打开缓存
        val blocked = controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        assertTrue(blocked is TryOnSemiAutoController.Outcome.Failed)
        controller.recordConsent(now)
        controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        assertTrue(controller.cacheConsent().isConsented(TryOnCacheScope.PERSON))
        assertFalse(controller.cacheConsent().isConsented(TryOnCacheScope.ITEM))
        // 打开开关不预上传、不建标记，首次试穿才按需
        assertTrue(transport.checkJsons.isEmpty())
        assertTrue(transport.cacheUploadPhotoCounts.isEmpty())
        assertTrue(controller.photoMarkers().isEmpty())
        // 旧版本缓存同意不延续
        assertFalse(
            TryOnCacheConsentRecord(
                version = 0, personConsentedAtMillis = now,
            ).isConsented(TryOnCacheScope.PERSON),
        )
    }

    @Test fun firstUploadCachesThenSecondOnlyManifest() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        val first = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(first is TryOnSemiAutoController.Outcome.Ok)
        // 首次：清单核对全缺失，补传 2 张，建请求只带标记不带照片字节
        assertEquals(listOf(1, 1), transport.cacheUploadPhotoCounts)
        assertEquals(listOf("photo", "photo"), transport.cacheUploadFields)
        assertEquals(listOf(0), transport.createPhotoCounts)
        assertTrue(transport.createMetas.single().contains("\"markerId\":\"mk_"))
        assertTrue(transport.createMetas.single().contains("\"deviceId\":\"dev_"))
        assertTrue(transport.createMetas.single().contains("\"consentVersion\":1"))
        // 同意分次登记：queue v1 与标记 v2 各一次
        assertTrue(transport.grantJsons.any { it.contains("\"queue\"") && it.contains("\"version\":1") })
        assertTrue(transport.grantJsons.any { it.contains("marker_person") && it.contains("\"version\":2") })
        assertFalse(transport.createMetas.single().contains("\"field\""))
        // 清单不带本地来源槽位
        assertFalse(transport.checkJsons.single().contains("item-1"))
        val markers = controller.photoMarkers()
        assertEquals(2, markers.size)
        assertTrue(markers.all { it.state == TryOnMarkerState.CACHED })
        assertTrue(markers.all { TryOnPhotoMarkers.isValidMarker(it.marker) })
        assertTrue(markers.none { it.marker.contains(it.sha256) })
        assertTrue(markers.all { it.expiresAtMillis > now })

        // 同套活动单先取消再发第二单（Issue #420 幂等），缓存标记保留。
        controller.cancel("tryon-aaaa0001", now + 500)
        queueStore.upsert(request("tryon-aaaa0002"))
        val second = controller.upload(
            request("tryon-aaaa0002"), jpegA, listOf(jpegB), now + 1000,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(second is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(
            (second as TryOnSemiAutoController.Outcome.Ok)
                .message.contains("只发了标记清单"),
        )
        // 第二次：只发清单核对加标记建请求，零照片补传、零内联照片
        assertEquals(listOf(1, 1), transport.cacheUploadPhotoCounts)
        assertEquals(listOf(0, 0), transport.createPhotoCounts)
        assertEquals(2, transport.checkJsons.size)
    }

    @Test fun incrementalOnlyMissingUploaded() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        controller.cancel("tryon-aaaa0001", now + 500)
        queueStore.upsert(request("tryon-aaaa0002"))
        val outcome = controller.upload(
            request("tryon-aaaa0002"), jpegA, listOf(jpegC), now + 1000,
            itemSourceKeys = listOf("item-2#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        // 人物照命中，只补传新单品 1 张
        assertEquals(listOf(1, 1, 1), transport.cacheUploadPhotoCounts)
        assertEquals(listOf(0, 0), transport.createPhotoCounts)
    }

    @Test fun mixedConsentPersonInlineItemCached() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller, person = false, item = true)
        queueStore.upsert(request("tryon-aaaa0001"))
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(listOf(1), transport.cacheUploadPhotoCounts)
        assertEquals(listOf(1), transport.createPhotoCounts)
        val meta = transport.createMetas.single()
        assertTrue(meta.contains("\"field\":\"photo0\""))
        assertTrue(meta.contains("\"role\":\"person\""))
        assertTrue(meta.contains("\"markerId\":\"mk_"))
        // 人物照不建标记
        assertEquals(1, controller.photoMarkers().size)
        assertEquals(TryOnCacheScope.ITEM, controller.photoMarkers().single().scope)
    }

    @Test fun cacheFailureFallsBackManualNoSilentInline() {
        val transport = FakeCacheTransport().apply { checkStatus = 503 }
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(
            (outcome as TryOnSemiAutoController.Outcome.Failed)
                .message.contains("手动转发"),
        )
        // 不静默改回整包上传，请求留待发送可重试
        assertTrue(transport.createMetas.isEmpty())
        assertEquals(
            TryOnRemoteState.LOCAL_PENDING,
            controller.recordFor("tryon-aaaa0001")?.state,
        )
        assertTrue(
            controller.photoMarkers().none { it.state == TryOnMarkerState.CACHED },
        )
    }

    @Test fun serverExpiredReuploadsSameMarkers() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        val before = controller.photoMarkers().map { it.marker }.toSet()
        transport.stored.clear() // 服务端缓存过期清掉
        controller.cancel("tryon-aaaa0001", now + 500)
        queueStore.upsert(request("tryon-aaaa0002"))
        val outcome = controller.upload(
            request("tryon-aaaa0002"), jpegA, listOf(jpegB), now + 1000,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(listOf(1, 1, 1, 1), transport.cacheUploadPhotoCounts)
        assertEquals(before, controller.photoMarkers().map { it.marker }.toSet())
    }

    @Test fun changeAndDeletePersonPhotoRevokesOldMarker() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        controller.savePersonPhoto(jpegA, now)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        val oldPerson = controller.photoMarkers()
            .first { it.scope == TryOnCacheScope.PERSON }
        // 同内容重复保存不撤销
        controller.savePersonPhoto(jpegA, now + 1)
        assertEquals(
            TryOnMarkerState.CACHED,
            controller.photoMarkers().first { it.marker == oldPerson.marker }.state,
        )
        // 换人物照：旧标记撤销且服务端删除确认
        val changed = controller.savePersonPhoto(jpegC, now + 2)
        assertTrue(changed is TryOnSemiAutoController.Outcome.Ok)
        val revoked = controller.photoMarkers().first { it.marker == oldPerson.marker }
        assertEquals(TryOnMarkerState.REVOKED, revoked.state)
        assertFalse(revoked.deletePending)
        assertFalse(oldPerson.marker in transport.stored)
        // 下次试穿建新标记，不复用旧的；同套活动单先取消（Issue #420）。
        controller.cancel("tryon-aaaa0001", now + 2)
        queueStore.upsert(request("tryon-aaaa0002"))
        controller.upload(
            request("tryon-aaaa0002"), jpegC, listOf(jpegB), now + 3,
            itemSourceKeys = listOf("item-1#cover"),
        )
        val newPerson = controller.photoMarkers().first {
            it.scope == TryOnCacheScope.PERSON &&
                it.state == TryOnMarkerState.CACHED
        }
        assertTrue(newPerson.marker != oldPerson.marker)
        // 删除人物照撤销新标记
        controller.deletePersonPhoto(now + 4)
        assertEquals(
            TryOnMarkerState.REVOKED,
            controller.photoMarkers().first { it.marker == newPerson.marker }.state,
        )
        assertFalse(controller.hasPersonPhoto())
    }

    @Test fun itemRemovedRevokesAndPendingDeleteFlushesOnRefresh() {
        val transport = FakeCacheTransport().apply { revokeStatus = 503 }
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        val itemMarker = controller.photoMarkers()
            .first { it.scope == TryOnCacheScope.ITEM }
        val revokedCount = controller.onItemPhotosRemoved("item-1", now + 1)
        assertEquals(1, revokedCount)
        val pending = controller.photoMarkers().first { it.marker == itemMarker.marker }
        assertEquals(TryOnMarkerState.REVOKED, pending.state)
        assertTrue(pending.deletePending)
        // 服务端恢复后刷新队列重试待删
        transport.revokeStatus = 200
        controller.refreshAll(now + 2)
        val flushed = controller.photoMarkers().first { it.marker == itemMarker.marker }
        assertFalse(flushed.deletePending)
        assertFalse(itemMarker.marker in transport.stored)
        // 人物照标记不受影响
        assertEquals(
            TryOnMarkerState.CACHED,
            controller.photoMarkers()
                .first { it.scope == TryOnCacheScope.PERSON }.state,
        )
    }

    @Test fun revokeCacheScopeSeparateAndBaseRevokeRevokesAll() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        controller.setCacheConsent(TryOnCacheScope.ITEM, false, now + 1)
        assertFalse(controller.cacheConsent().isConsented(TryOnCacheScope.ITEM))
        assertTrue(controller.cacheConsent().isConsented(TryOnCacheScope.PERSON))
        assertEquals(
            TryOnMarkerState.REVOKED,
            controller.photoMarkers()
                .first { it.scope == TryOnCacheScope.ITEM }.state,
        )
        assertEquals(
            TryOnMarkerState.CACHED,
            controller.photoMarkers()
                .first { it.scope == TryOnCacheScope.PERSON }.state,
        )
        controller.revokeConsent(now + 2)
        assertFalse(controller.cacheConsent().anyConsented)
        assertTrue(
            controller.photoMarkers()
                .all { it.state == TryOnMarkerState.REVOKED },
        )
        assertTrue(transport.stored.isEmpty())
    }

    @Test fun pollBackoffDoublesCapsAndResets() {
        assertEquals(20_000L, TryOnSemiAuto.pollDelayMillis(0))
        assertEquals(40_000L, TryOnSemiAuto.pollDelayMillis(1))
        assertEquals(80_000L, TryOnSemiAuto.pollDelayMillis(2))
        assertEquals(160_000L, TryOnSemiAuto.pollDelayMillis(3))
        assertEquals(300_000L, TryOnSemiAuto.pollDelayMillis(4))
        assertEquals(300_000L, TryOnSemiAuto.pollDelayMillis(20))

        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertEquals(20_000L, controller.nextPollDelayMillis())
        controller.refresh("tryon-aaaa0001", now + 1) // queued 没变化
        assertEquals(40_000L, controller.nextPollDelayMillis())
        controller.refresh("tryon-aaaa0001", now + 2)
        assertEquals(80_000L, controller.nextPollDelayMillis())
        // 手动刷新清退避
        controller.refreshAll(now + 3, manual = true)
        assertEquals(40_000L, controller.nextPollDelayMillis())
        // 429 带 Retry-After 时退避不低于服务端要求
        transport.statusResponse = TryOnHttpResponse(
            429, "{}", retryAfterSeconds = 180,
        )
        controller.refresh("tryon-aaaa0001", now + 4)
        assertTrue(controller.nextPollDelayMillis() >= 180_000L)
    }

    @Test fun markerStoreRoundTripAndCorruptLinesSkipped() {
        val filesDir = tempFolder.newFolder()
        val store = TryOnPhotoMarkerStore(filesDir)
        val marker = TryOnPhotoMarker(
            marker = TryOnPhotoMarkers.newMarker(),
            scope = TryOnCacheScope.ITEM,
            sourceKey = "item-1#cover",
            sha256 = "a".repeat(64),
            state = TryOnMarkerState.CACHED,
            createdAtMillis = now,
            updatedAtMillis = now,
            expiresAtMillis = now + 1000,
        )
        store.saveMarkers(listOf(marker))
        assertEquals(listOf(marker), store.loadMarkers())
        val file = File(filesDir, "tryon-semi-auto/photo-markers.jsonl")
        file.appendText("not json\n{\"marker\":\"bad\"}\n")
        assertEquals(listOf(marker), store.loadMarkers())
        store.saveCacheConsent(
            TryOnCacheConsentRecord(
                version = TryOnSemiAuto.CACHE_CONSENT_VERSION,
                itemConsentedAtMillis = now,
            ),
        )
        assertTrue(store.loadCacheConsent().isConsented(TryOnCacheScope.ITEM))
        assertFalse(store.loadCacheConsent().isConsented(TryOnCacheScope.PERSON))
    }

    @Test fun entryValidationAndManifestShape() {
        val marker = TryOnPhotoMarkers.newMarker()
        val ok = listOf(
            TryOnSemiAuto.PhotoEntry.Cached(marker, "person", "a".repeat(64)),
            TryOnSemiAuto.PhotoEntry.Inline("photo0", "item", "b".repeat(64)),
        )
        assertEquals(null, TryOnSemiAuto.validateEntries(ok))
        val duplicate = listOf(
            TryOnSemiAuto.PhotoEntry.Cached(marker, "person", "a".repeat(64)),
            TryOnSemiAuto.PhotoEntry.Cached(marker, "item", "b".repeat(64)),
        )
        assertTrue(TryOnSemiAuto.validateEntries(duplicate) != null)
        val badMarker = listOf(
            TryOnSemiAuto.PhotoEntry.Cached("not-a-marker", "person", "a".repeat(64)),
            TryOnSemiAuto.PhotoEntry.Inline("photo0", "item", "b".repeat(64)),
        )
        assertTrue(TryOnSemiAuto.validateEntries(badMarker) != null)
        val meta = TryOnSemiAuto.metaJsonWithEntries(
            "tryon-aaaa0001", "outfit-1", listOf("大衣"), ok,
            "device-0123456789abcdef",
        )
        assertTrue(meta.contains("\"schemaVersion\":2"))
        assertTrue(meta.contains("\"markerId\":\"$marker\""))
        assertEquals(
            listOf("mk_1", "mk_2"),
            TryOnSemiAuto.jsonStringArrayField(
                """{"missing":["mk_1","mk_2"]}""", "missing",
            ),
        )
    }

    @Test fun withoutCacheConsentOldUploadShapeUnchanged() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        controller.recordConsent(now)
        queueStore.upsert(request("tryon-aaaa0001"))
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(transport.checkJsons.isEmpty())
        assertTrue(transport.cacheUploadPhotoCounts.isEmpty())
        assertEquals(listOf(2), transport.createPhotoCounts)
        assertTrue(transport.createMetas.single().contains("\"field\":\"photo0\""))
        assertFalse(transport.createMetas.single().contains("markerId"))
        assertTrue(controller.photoMarkers().isEmpty())
    }

    @Test fun grantFailureBlocksCacheUploadNoSilentInline() {
        val transport = FakeCacheTransport().apply { grantStatus = 503 }
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(
            (outcome as TryOnSemiAutoController.Outcome.Failed)
                .message.contains("手动转发"),
        )
        assertTrue(transport.createMetas.isEmpty())
        assertTrue(transport.cacheUploadPhotoCounts.isEmpty())
    }

    @Test fun deletionPendingKeepsPendingDeleteUntilConfirmed() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        consentedWithCache(controller)
        queueStore.upsert(request("tryon-aaaa0001"))
        controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        val itemMarker = controller.photoMarkers()
            .first { it.scope == TryOnCacheScope.ITEM }
        transport.revokeDeletionPending = true
        controller.onItemPhotosRemoved("item-1", now + 1)
        controller.refreshAll(now + 2)
        // 在途引用未清：待删保留，不假装已删
        assertTrue(
            controller.photoMarkers()
                .first { it.marker == itemMarker.marker }.deletePending,
        )
        transport.revokeDeletionPending = false
        controller.refreshAll(now + 3)
        assertFalse(
            controller.photoMarkers()
                .first { it.marker == itemMarker.marker }.deletePending,
        )
        assertFalse(itemMarker.marker in transport.stored)
    }

    @Test fun deviceIdStableAndContractJsonShapes() {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val first = store.deviceId()
        assertTrue(first.matches(Regex("dev_[0-9a-f]{32}")))
        assertEquals(first, store.deviceId())
        assertEquals(first, TryOnSemiAutoStore(filesDir, FakeCipher()).deviceId())
        val grant = TryOnSemiAuto.consentGrantJson(
            first, listOf("marker_person", "marker_item"), 2,
        )
        assertTrue(grant.contains("\"deviceId\":\"$first\""))
        assertTrue(grant.contains("\"scopes\":[\"marker_person\",\"marker_item\"]"))
        assertTrue(grant.contains("\"version\":2"))
        assertTrue(
            TryOnSemiAuto.consentRevokeJson(first, null)
                .contains("\"deviceId\":\"$first\""),
        )
        assertTrue(
            TryOnSemiAuto.consentRevokeJson(first, "marker_item")
                .contains("\"scope\":\"marker_item\""),
        )
        assertEquals(
            1_893_456_000_000L,
            TryOnSemiAuto.parseIsoMillis(
                """{"expiresAt":"2030-01-01T00:00:00Z"}""", "expiresAt",
            ),
        )
        assertEquals(
            null,
            TryOnSemiAuto.parseIsoMillis("""{"expiresAt":"nope"}""", "expiresAt"),
        )
        assertEquals(null, TryOnSemiAuto.parseIsoMillis("{}", "expiresAt"))
    }
    @Test fun cacheCheckHitsStrictlyValidated() {
        val sent = setOf("mk_a", "mk_b")
        assertEquals(
            setOf("mk_a") to setOf("mk_b"),
            TryOnSemiAuto.parseCacheCheck(
                """{"hits":["mk_a"],"missing":["mk_b"]}""", sent,
            ),
        )
        // 重复、未知、交集、缺覆盖、缺字段都拒绝，不推断命中
        for (body in listOf(
            """{"hits":["mk_a","mk_a"],"missing":["mk_b"]}""",
            """{"hits":["mk_a","mk_x"],"missing":["mk_b"]}""",
            """{"hits":["mk_a"],"missing":["mk_a","mk_b"]}""",
            """{"hits":["mk_a"],"missing":[]}""",
            """{"missing":["mk_b"]}""",
            """{"hits":["mk_a","mk_b"]}""",
        )) {
            assertEquals(null, TryOnSemiAuto.parseCacheCheck(body, sent))
        }
        // 控制器层：清单对不上就不补传、不建请求、不记已缓存
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        controller.recordConsent(now)
        controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        controller.setCacheConsent(TryOnCacheScope.ITEM, true, now)
        queueStore.upsert(request("tryon-aaaa0001"))
        transport.checkBodyOverride = """{"hits":[],"missing":[]}"""
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.createMetas.isEmpty())
        assertTrue(transport.cacheUploadMetas.isEmpty())
        assertTrue(
            controller.photoMarkers().none { it.state == TryOnMarkerState.CACHED },
        )
    }

    @Test fun serverConsentRevokePendingUntilConfirmed() {
        val transport = FakeCacheTransport()
        val (controller, _) = fixture(transport)
        controller.recordConsent(now)
        controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        // 服务端撤回回 503 清理未确认：本地已关，但待撤回保留
        transport.consentRevokeStatus = 503
        controller.setCacheConsent(TryOnCacheScope.PERSON, false, now + 1)
        assertFalse(controller.cacheConsent().isConsented(TryOnCacheScope.PERSON))
        val revokesBefore = transport.consentRevokeJsons.size
        // 下一轮刷新重试；仍失败继续保留
        controller.refreshAll(now + 2)
        assertTrue(transport.consentRevokeJsons.size > revokesBefore)
        // 服务端恢复后刷新重试成功，之后不再重复撤回
        transport.consentRevokeStatus = 200
        controller.refreshAll(now + 3)
        val revokesAfter = transport.consentRevokeJsons.size
        controller.refreshAll(now + 4)
        assertEquals(revokesAfter, transport.consentRevokeJsons.size)
    }

    @Test fun stalePhotoSnapshotNeverUploads() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        controller.recordConsent(now)
        controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        controller.savePersonPhoto(jpegA, now)
        queueStore.upsert(request("tryon-aaaa0001"))
        val epoch = controller.photoEpoch()
        // 准备期间换了人物照：旧快照上传必须被拦下且不发网络
        controller.savePersonPhoto(jpegC, now + 1)
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now + 2,
            itemSourceKeys = listOf("item-1#cover"),
            expectedPhotoEpoch = epoch,
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.createMetas.isEmpty())
        assertTrue(transport.cacheUploadMetas.isEmpty())
        // 直调上传带旧人物照字节同样被哈希复核拦下
        val direct = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now + 3,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(direct is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.createMetas.isEmpty())
    }

    @Test fun activeMarkerRequiresCurrentPhotoHash() {
        val dir = tempFolder.newFolder()
        val markerStore = TryOnPhotoMarkerStore(dir)
        val marker = TryOnPhotoMarker(
            marker = "mk_" + "a".repeat(32),
            scope = TryOnCacheScope.PERSON,
            sourceKey = TryOnPhotoMarkers.PERSON_SOURCE_KEY,
            sha256 = "b".repeat(64),
            state = TryOnMarkerState.CACHED,
            createdAtMillis = now,
            updatedAtMillis = now,
            expiresAtMillis = now + 86_400_000L,
        )
        markerStore.saveMarkers(listOf(marker))
        assertEquals(
            marker,
            markerStore.activeMarkerFor(
                TryOnCacheScope.PERSON,
                TryOnPhotoMarkers.PERSON_SOURCE_KEY,
                "b".repeat(64),
            ),
        )
        // 换图后哈希不同，旧标记不再算当前照片的标记
        assertEquals(
            null,
            markerStore.activeMarkerFor(
                TryOnCacheScope.PERSON,
                TryOnPhotoMarkers.PERSON_SOURCE_KEY,
                "c".repeat(64),
            ),
        )
    }

    @Test fun markerGrantFailureIsolatedByScope() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        controller.recordConsent(now)
        // 只开人物照缓存；单品 scope 登记失败不该影响人物照路径
        controller.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        transport.grantFailScopes = setOf("marker_item")
        queueStore.upsert(request("tryon-aaaa0001"))
        val ok = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(ok is TryOnSemiAutoController.Outcome.Ok)
        // 人物照 scope 登记失败：不发照片、不建请求
        val transport2 = FakeCacheTransport()
        val (controller2, queueStore2) = fixture(transport2)
        controller2.recordConsent(now)
        controller2.setCacheConsent(TryOnCacheScope.PERSON, true, now)
        transport2.grantFailScopes = setOf("marker_person")
        queueStore2.upsert(request("tryon-aaaa0002"))
        val failed = controller2.upload(
            request("tryon-aaaa0002"), jpegA, listOf(jpegB), now,
            itemSourceKeys = listOf("item-1#cover"),
        )
        assertTrue(failed is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport2.createMetas.isEmpty())
        assertTrue(transport2.cacheUploadMetas.isEmpty())
    }

    @Test fun deviceCredentialHeadersSentAndStable() {
        val transport = FakeCacheTransport()
        val (controller, queueStore) = fixture(transport)
        controller.recordConsent(now)
        queueStore.upsert(request("tryon-aaaa0001"))
        val outcome = controller.upload(
            request("tryon-aaaa0001"), jpegA, listOf(jpegB), now,
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        val credentialHeaders = transport.seenHeaders
            .mapNotNull { it["x-device-credential"] }
        assertTrue(credentialHeaders.isNotEmpty())
        assertTrue(credentialHeaders.all { it.length == 64 })
        assertEquals(1, credentialHeaders.toSet().size)
        assertTrue(
            transport.seenHeaders.all {
                it["x-device-id"]?.matches(Regex("[A-Za-z0-9_-]{16,64}")) == true
            },
        )
    }
}
