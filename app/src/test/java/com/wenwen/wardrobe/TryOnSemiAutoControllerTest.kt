package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import com.wenwen.wardrobe.data.tryon.TryOnPhotoPreparer
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.data.tryon.TryOnTransport
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueue
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import com.wenwen.wardrobe.ui.tryon.TryOnWritebackResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 半自动队列（Issue #264/#265）：同意、配置、上传、轮询、下载导入、ack、取消、撤回。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnSemiAutoControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3, 4, 5)
    private val webp = "RIFF".toByteArray() + byteArrayOf(8, 0, 0, 0) +
        "WEBP".toByteArray() + byteArrayOf(1, 2, 3, 4)

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()
        override fun decrypt(cipherText: String): String? =
            cipherText.removePrefix("enc:").reversed().takeIf { cipherText.startsWith("enc:") }
    }

    private class FakeTransport : TryOnTransport {
        var createResponse = TryOnHttpResponse(201, """{"id":"tryon-0123abcd","status":"queued"}""")
        var statusResponse = TryOnHttpResponse(200, """{"id":"tryon-0123abcd","status":"queued"}""")
        var resultResponse = TryOnHttpResponse(200, bytes = ByteArray(0))
        var ackResponse = TryOnHttpResponse(200, """{"status":"done"}""")
        var cancelResponse = TryOnHttpResponse(200, """{"status":"cancelled"}""")
        var calls = mutableListOf<String>()
        var lastMeta: String? = null
        var lastToken: String? = null

        override fun postMultipart(
            url: String,
            token: String,
            metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "create:$url"
            lastMeta = metaJson
            lastToken = token
            return createResponse
        }

        override fun get(url: String, token: String, acceptBytes: Boolean, headers: Map<String, String>): TryOnHttpResponse {
            calls += "get:$url"
            return if (url.endsWith("/result")) resultResponse else statusResponse
        }

        override fun postEmpty(url: String, token: String, headers: Map<String, String>): TryOnHttpResponse {
            calls += "post:$url"
            return if (url.endsWith("/ack")) ackResponse else cancelResponse
        }

        override fun postJson(url: String, token: String, json: String, headers: Map<String, String>): TryOnHttpResponse {
            calls += "json:$url"
            return TryOnHttpResponse(200, "{}")
        }
    }

    private fun fixture(
        transport: FakeTransport = FakeTransport(),
        resultWriteback: (
            (String, List<String>, ByteArray) -> TryOnWritebackResult
        )? = null,
    ): Triple<
        TryOnSemiAutoController, TryOnSemiAutoStore, TryOnQueueStore> {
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
            resultWriteback = resultWriteback,
        )
        return Triple(controller, store, queueStore)
    }

    private fun request(id: String = "tryon-0123abcd") = TryOnRequest(
        id = id,
        createdAtMillis = now,
        outfitId = "outfit-1",
        itemNames = listOf("羊绒大衣", "针织打底"),
    )

    private fun configured(controller: TryOnSemiAutoController) {
        controller.saveConfig(TryOnSemiAuto.Config("https://queue.example.com", "secret-token"))
        controller.recordConsent(now)
    }

    @Test fun consentDefaultsOffAndVersionGate() {
        val (controller, store, _) = fixture()
        assertFalse(controller.consent().isConsented)
        controller.recordConsent(now)
        assertTrue(controller.consent().isConsented)
        assertEquals(TryOnSemiAuto.CONSENT_VERSION, controller.consent().version)
        controller.revokeConsent(now + 1)
        assertFalse(controller.consent().isConsented)
        // 旧版本同意不覆盖新文案
        assertFalse(
            com.wenwen.wardrobe.data.tryon.TryOnConsentRecord(
                version = 0, consentedAtMillis = now,
            ).isConsented,
        )
        assertTrue(store.loadConsent().revokedAtMillis > 0)
    }

    @Test fun configHttpsOnlyAndTokenEncryptedAtRest() {
        assertNull(TryOnSemiAuto.validateBaseUrl("https://queue.example.com"))
        assertTrue(TryOnSemiAuto.validateBaseUrl("http://queue.example.com") != null)
        assertTrue(TryOnSemiAuto.validateBaseUrl("") != null)
        val (controller, _, _) = fixture()
        controller.saveConfig(TryOnSemiAuto.Config("https://queue.example.com/", "secret-token"))
        val loaded = controller.config()
        assertEquals("https://queue.example.com", loaded.baseUrl)
        assertEquals("secret-token", loaded.token)
        assertTrue(loaded.isConfigured)
        val raw = File(tempFolder.root, "").walkTopDown()
            .filter { it.name == "config.properties" }.first().readText()
        assertFalse(raw.contains("secret-token"))
    }

    @Test fun uploadBlockedWithoutConsentOrConfigNoNetwork() {
        val transport = FakeTransport()
        val (controller, _, queueStore) = fixture(transport)
        queueStore.upsert(request())
        val noConfig = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(noConfig is TryOnSemiAutoController.Outcome.Failed)
        controller.saveConfig(TryOnSemiAuto.Config("https://queue.example.com", "t"))
        val noConsent = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(noConsent is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.calls.isEmpty())
    }

    @Test fun uploadSuccessMetaShapeAndIdempotent() {
        val transport = FakeTransport()
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(request(), jpeg, listOf(jpeg, jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(TryOnRemoteState.QUEUED, controller.recordFor(request().id)?.state)
        val meta = transport.lastMeta!!
        assertTrue(meta.contains("\"field\":\"photo0\""))
        assertTrue(meta.contains("\"role\":\"person\""))
        assertTrue(meta.contains("\"role\":\"item\""))
        assertTrue(meta.contains("\"deviceId\":\"dev_"))
        assertTrue(meta.contains("\"consentVersion\":1"))
        // 未传 label 的旧调用保留单品名清单 note，不被人物照挤掉。
        assertTrue(meta.contains("\"note\":\"单品：羊绒大衣、针织打底\""))
        assertFalse(meta.contains("markerId"))
        assertEquals("secret-token", transport.lastToken)
        // 重复上传不重复建单
        val again = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(again is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(1, transport.calls.count { it.startsWith("create") })
    }

    // Issue #436：label 透传、persons=1 双层、label 进内容指纹。
    @Test fun uploadCarriesPhotoLabelsInOrderNote436() {
        val transport = FakeTransport()
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(
            request(), jpeg, listOf(jpeg, jpeg, jpeg), now,
            itemLabels = listOf("羊绒大衣·封面", "羊绒大衣·上身图", "针织打底·细节图"),
        )
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        val meta = transport.lastMeta!!
        // 顺序说明与 photos 顺序一致：人物照在前，封面/上身/细节不丢不串。
        assertTrue(
            meta.contains(
                "\"note\":\"照片顺序：人物照；羊绒大衣·封面；" +
                    "羊绒大衣·上身图；针织打底·细节图\"",
            ),
        )
        // Worker 现行契约不收结构化 label 字段，绝不偷偷带上被拒单。
        assertFalse(meta.contains("\"label\""))
        assertEquals(1, meta.split("\"role\":\"person\"").size - 1)
        assertEquals(3, meta.split("\"role\":\"item\"").size - 1)
    }

    @Test fun uploadLabelMismatchFailsLocallyZeroNetwork436() {
        val transport = FakeTransport()
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        // label 张数少于照片、或有空 label：本地失败，零请求。
        val short = controller.upload(
            request(), jpeg, listOf(jpeg, jpeg), now,
            itemLabels = listOf("羊绒大衣·封面"),
        )
        assertTrue(short is TryOnSemiAutoController.Outcome.Failed)
        val blank = controller.upload(
            request(), jpeg, listOf(jpeg), now,
            itemLabels = listOf("  "),
        )
        assertTrue(blank is TryOnSemiAutoController.Outcome.Failed)
        // label 多于照片同样对不上，不静默忽略。
        val extra = controller.upload(
            request(), jpeg, listOf(jpeg), now,
            itemLabels = listOf("大衣·封面", "大衣·上身图"),
        )
        assertTrue(extra is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.calls.isEmpty())
        // 部分空 label 占位保留位置，不压缩顺序。
        assertEquals(
            "照片顺序：人物照；未标注；大衣·上身图",
            TryOnSemiAuto.photoOrderNote(
                listOf("大衣"), listOf("人物照", "", "大衣·上身图"),
            ),
        )
    }

    @Test fun personsExactlyOneBothLayers436() {
        fun photo(role: String) = TryOnSemiAuto.UploadPhoto(role, jpeg)
        // 上传校验层：0 张、2 张人物照都拒绝。
        assertTrue(
            TryOnSemiAuto.validateUpload(listOf(photo("item"))) != null,
        )
        assertTrue(
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("person"), photo("item")),
            ) != null,
        )
        assertEquals(
            null,
            TryOnSemiAuto.validateUpload(
                listOf(photo("person"), photo("item")),
            ),
        )
        // 清单校验层（缓存路径）同口径。
        val sha = "a".repeat(64)
        assertTrue(
            TryOnSemiAuto.validateEntries(
                listOf(
                    TryOnSemiAuto.PhotoEntry.Inline("photo0", "person", sha),
                    TryOnSemiAuto.PhotoEntry.Inline("photo1", "person", sha),
                    TryOnSemiAuto.PhotoEntry.Inline("photo2", "item", sha),
                ),
            ) != null,
        )
        // 组装层：无人物照零请求。
        val transport = FakeTransport()
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(request(), null, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(transport.calls.isEmpty())
    }

    @Test fun labelChangeChangesContentHash436() {
        val cover = listOf(
            TryOnSemiAuto.UploadPhoto("person", jpeg, label = "人物照"),
            TryOnSemiAuto.UploadPhoto("item", jpeg, label = "大衣·封面"),
        )
        val worn = listOf(
            TryOnSemiAuto.UploadPhoto("person", jpeg, label = "人物照"),
            TryOnSemiAuto.UploadPhoto("item", jpeg, label = "大衣·上身图"),
        )
        assertTrue(
            TryOnSemiAuto.uploadContentHash(cover) !=
                TryOnSemiAuto.uploadContentHash(worn),
        )
        // 旧指纹不含 label：升级前待发送记录同照片仍可核对。
        assertEquals(
            TryOnSemiAuto.uploadContentHash(cover, includeLabel = false),
            TryOnSemiAuto.uploadContentHash(worn, includeLabel = false),
        )
        // entries 路径 note 同样带顺序说明。
        val sha = "b".repeat(64)
        val meta = TryOnSemiAuto.metaJsonWithEntries(
            "tryon-0123abcd", "outfit-1", listOf("大衣"),
            listOf(
                TryOnSemiAuto.PhotoEntry.Inline("photo0", "person", sha, "人物照"),
                TryOnSemiAuto.PhotoEntry.Cached(
                    "marker-0123456789abcdef", "item", sha, "大衣·上身图",
                ),
            ),
            "device-0123456789abcdef",
        )
        assertTrue(meta.contains("照片顺序：人物照；大衣·上身图"))
    }

    @Test fun uploadFailureStaysLocalPendingWithManualFallback() {
        val transport = FakeTransport().apply {
            createResponse = TryOnHttpResponse(503, """{"error":{"code":"queue_unavailable"}}""")
        }
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue((outcome as TryOnSemiAutoController.Outcome.Failed).message.contains("手动转发"))
        assertEquals(
            TryOnRemoteState.LOCAL_PENDING,
            controller.recordFor(request().id)?.state,
        )
    }

    @Test fun demoNoItemPhotosRejected() {
        val (controller, _, queueStore) = fixture()
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(request(), jpeg, emptyList(), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
    }

    @Test fun pollResultReadyDownloadsImportsAndAcks() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, """{"status":"result_ready"}""")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, contentType = "image/webp",
                sha256Header = TryOnSemiAuto.sha256Hex(webp),
            )
        }
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.CLAIMED))
        val outcome = controller.refresh(request().id, now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(TryOnRemoteState.DONE, controller.recordFor(request().id)?.state)
        assertFalse(controller.recordFor(request().id)!!.ackPending)
        val manual = queueStore.load().first { it.id == request().id }
        assertEquals(TryOnRequestStatus.DONE, manual.status)
        assertEquals("tryon-results/${request().id}-result.webp", manual.resultPath)
        assertTrue(File(queueStore.resultsDir, "${request().id}-result.webp").isFile)
        assertTrue(transport.calls.any { it.endsWith("/ack") })
    }

    @Test fun badResultHashNotImportedNotAcked() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, """{"status":"result_ready"}""")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, sha256Header = "0".repeat(64),
            )
        }
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.CLAIMED))
        val outcome = controller.refresh(request().id, now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertEquals(TryOnRemoteState.RESULT_READY, controller.recordFor(request().id)?.state)
        assertEquals(
            TryOnRequestStatus.PENDING,
            queueStore.load().first { it.id == request().id }.status,
        )
        assertFalse(transport.calls.any { it.endsWith("/ack") })
    }

    @Test fun ackFailurePendingAndRetry() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, """{"status":"result_ready"}""")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, sha256Header = TryOnSemiAuto.sha256Hex(webp),
            )
            ackResponse = TryOnHttpResponse(503, "{}")
        }
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.CLAIMED))
        controller.refresh(request().id, now)
        assertTrue(controller.recordFor(request().id)!!.ackPending)
        transport.ackResponse = TryOnHttpResponse(200, """{"status":"done"}""")
        controller.refresh(request().id, now + 1)
        assertFalse(controller.recordFor(request().id)!!.ackPending)
        // 只导入一次
        assertEquals(
            1,
            queueStore.resultsDir.listFiles()?.count { it.name.endsWith("-result.webp") },
        )
    }

    @Test fun writebackFailureNotAckedKeepsResultReadyForRetry() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, """{"status":"result_ready"}""")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, contentType = "image/webp",
                sha256Header = TryOnSemiAuto.sha256Hex(webp),
            )
        }
        val (controller, store, queueStore) = fixture(transport) { _, _, _ ->
            TryOnWritebackResult.Failed("试穿图已保存，但没挂到搭配上，可以再试一次。")
        }
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.CLAIMED))
        val outcome = controller.refresh(request().id, now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertEquals(TryOnRemoteState.RESULT_READY, controller.recordFor(request().id)?.state)
        assertEquals(
            TryOnRequestStatus.PENDING,
            queueStore.load().first { it.id == request().id }.status,
        )
        assertFalse(transport.calls.any { it.endsWith("/ack") })
    }

    @Test fun writebackLinkedAckedWithLinkedNote() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, """{"status":"result_ready"}""")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, contentType = "image/webp",
                sha256Header = TryOnSemiAuto.sha256Hex(webp),
            )
        }
        var seenOutfitId: String? = null
        val (controller, store, queueStore) = fixture(transport) { outfitId, _, _ ->
            seenOutfitId = outfitId
            TryOnWritebackResult.Linked("a".repeat(64))
        }
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.CLAIMED))
        val outcome = controller.refresh(request().id, now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(
            (outcome as TryOnSemiAutoController.Outcome.Ok)
                .message.contains("已挂到这套搭配上"),
        )
        assertEquals("outfit-1", seenOutfitId)
        assertTrue(transport.calls.any { it.endsWith("/ack") })
        assertEquals(
            TryOnRequestStatus.DONE,
            queueStore.load().first { it.id == request().id }.status,
        )
    }

    @Test fun cancelAndUnconfirmedDelete() {
        val transport = FakeTransport()
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.QUEUED))
        val outcome = controller.cancel(request().id, now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(TryOnRemoteState.CANCELLED, controller.recordFor(request().id)?.state)
        assertFalse(controller.recordFor(request().id)!!.cancelUnconfirmed)

        val transport2 = FakeTransport().apply {
            cancelResponse = TryOnHttpResponse(503, "{}")
        }
        val (controller2, store2, queueStore2) = fixture(transport2)
        configured(controller2)
        queueStore2.upsert(request("tryon-89abcdef"))
        store2.upsertRecord(TryOnRemoteRecord("tryon-89abcdef", TryOnRemoteState.QUEUED))
        val outcome2 = controller2.cancel("tryon-89abcdef", now)
        assertTrue(outcome2 is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(controller2.recordFor("tryon-89abcdef")!!.cancelUnconfirmed)
        assertTrue(
            (outcome2 as TryOnSemiAutoController.Outcome.Ok).message.contains("还没确认"),
        )
    }

    @Test fun revokeCancelsActiveAndBlocksUpload() {
        val transport = FakeTransport()
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord(request().id, TryOnRemoteState.QUEUED))
        val outcome = controller.revokeConsent(now + 10)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertFalse(controller.consent().isConsented)
        assertEquals(TryOnRemoteState.CANCELLED, controller.recordFor(request().id)?.state)
        val upload = controller.upload(request("tryon-89abcdef"), jpeg, listOf(jpeg), now)
        assertTrue(upload is TryOnSemiAutoController.Outcome.Failed)
    }

    @Test fun terminalStateNeverRegressesAndPollInterval() {
        assertEquals(
            TryOnRemoteState.DONE,
            TryOnSemiAuto.converge(TryOnRemoteState.DONE, TryOnRemoteState.QUEUED),
        )
        assertEquals(
            TryOnRemoteState.CLAIMED,
            TryOnSemiAuto.converge(TryOnRemoteState.QUEUED, TryOnRemoteState.CLAIMED),
        )
        assertEquals(20_000L, TryOnSemiAuto.POLL_INTERVAL_MILLIS)
        assertEquals("排队中，等 Marley 来领取", TryOnRemoteState.QUEUED.label)
        assertFalse(TryOnRemoteState.QUEUED.label.contains("生成中"))
    }

    @Test fun personPhotoStoreAndDelete() {
        val (controller, _, _) = fixture()
        assertFalse(controller.hasPersonPhoto())
        controller.savePersonPhoto(jpeg)
        assertTrue(controller.hasPersonPhoto())
        assertTrue(
            controller.deletePersonPhoto(now) is
                TryOnSemiAutoController.Outcome.Ok,
        )
        assertFalse(controller.hasPersonPhoto())
        assertFalse(controller.hasPersonPhoto())
    }

    @Test fun photoScalingAndResultValidation() {
        assertEquals(1600 to 800, TryOnPhotoPreparer.scaledSize(3200, 1600))
        assertEquals(800 to 600, TryOnPhotoPreparer.scaledSize(800, 600))
        assertNull(TryOnSemiAuto.validateResult(webp, TryOnSemiAuto.sha256Hex(webp)))
        assertTrue(TryOnSemiAuto.validateResult(byteArrayOf(1, 2, 3), null) != null)
        assertTrue(TryOnSemiAuto.validateResult(ByteArray(0), null) != null)
        assertEquals("image/jpeg", TryOnSemiAuto.detectImageType(jpeg))
    }

    @Test fun recordsPersistAcrossStoreInstances() {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        store.upsertRecord(
            TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.CLAIMED, updatedAtMillis = now),
        )
        val reopened = TryOnSemiAutoStore(filesDir, FakeCipher())
        assertEquals(TryOnRemoteState.CLAIMED, reopened.recordFor("tryon-0123abcd")?.state)
        assertTrue(TryOnManualQueue.isValidRequestId("tryon-0123abcd"))
    }

    @Test fun pureLogicBranches() {
        // 地址校验各分支
        assertTrue(TryOnSemiAuto.validateBaseUrl("https://") != null)
        assertTrue(TryOnSemiAuto.validateBaseUrl("https://user:pw@queue.example.com") != null)
        assertTrue(TryOnSemiAuto.validateBaseUrl("https://queue.example.com?a=1") != null)
        assertTrue(TryOnSemiAuto.validateBaseUrl("not a url ::") != null)
        assertEquals("https://queue.example.com", TryOnSemiAuto.normalizedBaseUrl(" https://queue.example.com/ "))
        // 上传校验各分支
        fun photo(role: String, bytes: ByteArray = jpeg) = TryOnSemiAuto.UploadPhoto(role, bytes)
        assertTrue(TryOnSemiAuto.validateUpload(List(7) { photo("item") }) != null)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("item"))) != null)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("person"), photo("person"), photo("item"))) != null)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("person"), photo("other"))) != null)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("person", ByteArray(0)), photo("item"))) != null)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("person", byteArrayOf(1, 2, 3)), photo("item"))) != null)
        val big = ByteArray((TryOnSemiAuto.MAX_PHOTO_BYTES + 1).toInt())
        jpeg.copyInto(big)
        assertTrue(TryOnSemiAuto.validateUpload(listOf(photo("person", big), photo("item"))) != null)
        assertNull(TryOnSemiAuto.validateUpload(listOf(photo("person"), photo("item"))))
        // meta outfitId 不合法时省略，note 截断
        val meta = TryOnSemiAuto.metaJson("tryon-0123abcd", "bad id!", List(50) { "很长的单品名字".repeat(3) }, listOf(photo("person"), photo("item")), "device-0123456789abcdef")
        assertFalse(meta.contains("outfitId"))
        assertTrue(meta.length < 700)
        // 错误文案各分支
        for (status in listOf(null, 401, 403, 404, 409, 410, 413, 415, 429, 500, 503, 422)) {
            assertTrue(TryOnSemiAuto.friendlyError(status, null).isNotBlank())
        }
        assertTrue(TryOnSemiAuto.friendlyError(422, "id_conflict").contains("已经发过"))
        // JSON 字段与状态解析
        assertEquals("queued", TryOnSemiAuto.jsonStringField("{\"status\":\"queued\"}", "status"))
        assertNull(TryOnSemiAuto.jsonStringField("{}", "status"))
        assertNull(TryOnRemoteState.fromWireName("nope"))
        assertNull(TryOnRemoteState.fromWireName(null))
        for (state in TryOnRemoteState.entries) {
            assertEquals(state, TryOnRemoteState.fromWireName(state.wireName))
            assertTrue(state.label.isNotBlank())
        }
        assertEquals("png", TryOnSemiAuto.extensionFor("image/png"))
        assertEquals("jpg", TryOnSemiAuto.extensionFor("image/jpeg"))
        assertEquals("webp", TryOnSemiAuto.extensionFor(null))
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
        assertEquals("image/png", TryOnSemiAuto.detectImageType(png))
        assertNull(TryOnSemiAuto.detectImageType(byteArrayOf(1)))
        assertTrue(TryOnSemiAuto.validateResult(ByteArray((TryOnSemiAuto.MAX_RESULT_BYTES + 1).toInt()), null) != null)
        assertEquals(0 to 0, TryOnPhotoPreparer.scaledSize(0, 100))
        assertEquals(800 to 1600, TryOnPhotoPreparer.scaledSize(1600, 3200))
    }

    @Test fun storeBranches() {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        assertEquals("", store.loadConfig().baseUrl)
        store.saveConfig(TryOnSemiAuto.Config("https://queue.example.com", ""))
        assertFalse(store.loadConfig().isConfigured)
        store.clearConfig()
        assertEquals("", store.loadConfig().baseUrl)
        assertTrue(store.deletePersonPhoto()) // 不存在也算删干净
        store.savePersonPhoto(jpeg)
        store.savePersonPhoto(jpeg)
        assertTrue(store.hasPersonPhoto())
        // 坏行跳过
        val recordsFile = File(filesDir, "tryon-semi-auto/remote-records.jsonl")
        recordsFile.appendText("not json\n")
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        assertEquals(1, store.loadRecords().size)
        store.upsertRecord(
            TryOnRemoteRecord(
                "tryon-0123abcd", TryOnRemoteState.FAILED,
                failureReason = "生成失败", ackPending = true, cancelUnconfirmed = true,
                resultSha256 = "abc", updatedAtMillis = now,
            ),
        )
        val loaded = store.recordFor("tryon-0123abcd")!!
        assertEquals("生成失败", loaded.failureReason)
        assertTrue(loaded.ackPending)
        assertTrue(loaded.cancelUnconfirmed)
        assertNull(store.recordFor("tryon-89abcdef"))
    }

    @Test fun controllerRefreshBranches() {
        val transport = FakeTransport()
        val (controller, store, queueStore) = fixture(transport)
        // 未配置刷新
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        assertTrue(controller.refresh("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(controller.refresh("tryon-89abcdef", now) is TryOnSemiAutoController.Outcome.Failed)
        configured(controller)
        queueStore.upsert(request())
        // 终态直接返回
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.DONE))
        assertTrue(controller.refresh("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Ok)
        // 过期收敛
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        transport.statusResponse = TryOnHttpResponse(410, "{}")
        controller.refresh("tryon-0123abcd", now)
        assertEquals(TryOnRemoteState.EXPIRED, controller.recordFor("tryon-0123abcd")?.state)
        // 失败收敛带原因
        queueStore.upsert(request("tryon-89abcdef"))
        store.upsertRecord(TryOnRemoteRecord("tryon-89abcdef", TryOnRemoteState.CLAIMED))
        transport.statusResponse = TryOnHttpResponse(
            200, "{\"status\":\"failed\",\"failReason\":\"照片看不清\"}",
        )
        controller.refresh("tryon-89abcdef", now)
        assertEquals(TryOnRemoteState.FAILED, controller.recordFor("tryon-89abcdef")?.state)
        assertEquals("照片看不清", controller.recordFor("tryon-89abcdef")?.failureReason)
        // 服务端错误与看不懂状态
        store.upsertRecord(TryOnRemoteRecord("tryon-89abcdef", TryOnRemoteState.QUEUED))
        transport.statusResponse = TryOnHttpResponse(503, "{}")
        assertTrue(controller.refresh("tryon-89abcdef", now) is TryOnSemiAutoController.Outcome.Failed)
        transport.statusResponse = TryOnHttpResponse(200, "{}")
        assertTrue(controller.refresh("tryon-89abcdef", now) is TryOnSemiAutoController.Outcome.Failed)
        // refreshAll 只查待处理
        assertTrue(controller.refreshAll(now).isNotEmpty())
        assertTrue(controller.activeRecords().isNotEmpty())
    }

    @Test fun controllerCancelBranches() {
        val transport = FakeTransport()
        val (controller, store, queueStore) = fixture(transport)
        assertTrue(controller.cancel("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Failed)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.DONE))
        assertTrue(controller.cancel("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Failed)
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.FAILED))
        assertTrue(controller.cancel("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Ok)
        // 409 带终态如实显示
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        transport.cancelResponse = TryOnHttpResponse(409, "{\"status\":\"done\"}")
        controller.cancel("tryon-0123abcd", now)
        assertEquals(TryOnRemoteState.DONE, controller.recordFor("tryon-0123abcd")?.state)
        // 409 无终态提示刷新
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        transport.cancelResponse = TryOnHttpResponse(409, "{}")
        assertTrue(controller.cancel("tryon-0123abcd", now) is TryOnSemiAutoController.Outcome.Failed)
    }

    @Test fun uploadTerminalResponseAndNoPerson() {
        val transport = FakeTransport().apply {
            createResponse = TryOnHttpResponse(409, "{\"status\":\"cancelled\"}")
        }
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        assertTrue(
            controller.upload(request(), null, listOf(jpeg), now)
                is TryOnSemiAutoController.Outcome.Failed,
        )
        val outcome = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertEquals(TryOnRemoteState.CANCELLED, controller.recordFor("tryon-0123abcd")?.state)
    }

    @Test fun retryWithChangedPhotosRefused() {
        val transport = FakeTransport().apply {
            createResponse = TryOnHttpResponse(503, "{}")
        }
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        controller.upload(request(), jpeg, listOf(jpeg), now)
        val changed = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9, 9, 9)
        val outcome = controller.upload(request(), changed, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(
            (outcome as TryOnSemiAutoController.Outcome.Failed).message.contains("结果还没确认"),
        )
        assertEquals(1, transport.calls.count { it.startsWith("create") })
        // 同内容重试放行
        transport.createResponse = TryOnHttpResponse(201, "{\"status\":\"queued\"}")
        assertTrue(
            controller.upload(request(), jpeg, listOf(jpeg), now)
                is TryOnSemiAutoController.Outcome.Ok,
        )
    }

    @Test fun revokeCleansAckPendingResult() {
        val transport = FakeTransport()
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(
            TryOnRemoteRecord(
                "tryon-0123abcd", TryOnRemoteState.DONE, ackPending = true,
            ),
        )
        val outcome = controller.revokeConsent(now + 10)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(transport.calls.any { it.endsWith("/cancel") })
        assertFalse(controller.recordFor("tryon-0123abcd")!!.ackPending)
        assertEquals(TryOnRemoteState.CANCELLED, controller.recordFor("tryon-0123abcd")?.state)
    }

    @Test fun revokeAckPendingCancelFailureRetriesDeleteNotAck() {
        val transport = FakeTransport().apply {
            cancelResponse = TryOnHttpResponse(503, "{}")
        }
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(
            TryOnRemoteRecord(
                "tryon-0123abcd", TryOnRemoteState.DONE, ackPending = true,
            ),
        )
        controller.revokeConsent(now + 10)
        val after = controller.recordFor("tryon-0123abcd")!!
        assertTrue(after.cancelUnconfirmed)
        assertFalse(after.ackPending)
        transport.cancelResponse = TryOnHttpResponse(200, "{\"status\":\"cancelled\"}")
        controller.refresh("tryon-0123abcd", now + 20)
        assertFalse(controller.recordFor("tryon-0123abcd")!!.cancelUnconfirmed)
        assertFalse(transport.calls.any { it.endsWith("/ack") })
    }

    @Test fun uploadServerErrorWordingUnknown() {
        val transport = FakeTransport().apply {
            createResponse = TryOnHttpResponse(503, "{}")
        }
        val (controller, _, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        val outcome = controller.upload(request(), jpeg, listOf(jpeg), now)
        val message = (outcome as TryOnSemiAutoController.Outcome.Failed).message
        assertTrue(message.contains("还没确认"))
        assertFalse(message.contains("还没发出去"))
    }

    @Test fun refreshNotFoundWording() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(404, "{}")
        }
        val (controller, store, queueStore) = fixture(transport)
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        val outcome = controller.refresh("tryon-0123abcd", now)
        val message = (outcome as TryOnSemiAutoController.Outcome.Failed).message
        assertTrue(message.contains("找不到"))
        assertFalse(message.contains("还在队列"))
        // 退回待发送，重新上传不被已在队列拦截
        assertEquals(
            TryOnRemoteState.LOCAL_PENDING,
            controller.recordFor("tryon-0123abcd")?.state,
        )
        transport.createResponse = TryOnHttpResponse(201, "{\"status\":\"queued\"}")
        assertTrue(
            controller.upload(request(), jpeg, listOf(jpeg), now)
                is TryOnSemiAutoController.Outcome.Ok,
        )
    }

    @Test fun clientUrlsAndStoreConsentBranches() {
        val transport = FakeTransport()
        val (controller, store, _) = fixture(transport)
        configured(controller)
        val client = com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient(
            config = { store.loadConfig() }, transport = transport,
            deviceId = { store.deviceId() },
            deviceCredential = { store.deviceCredential() },
        )
        client.fetchStatus("tryon-0123abcd")
        client.downloadResult("tryon-0123abcd")
        client.ack("tryon-0123abcd")
        client.cancel("tryon-0123abcd")
        assertTrue(transport.calls.any { it.contains("/v1/requests/tryon-0123abcd/result") })
        assertTrue(transport.calls.any { it.endsWith("/ack") })
        // 同意记录落盘与撤回时间
        val consent = store.loadConsent()
        assertTrue(consent.isConsented)
        store.recordRevoke(now + 5)
        assertFalse(store.loadConsent().isConsented)
        store.recordConsent(now + 10)
        assertTrue(store.loadConsent().isConsented)
        // 配置清空后令牌不残留
        store.saveConfig(TryOnSemiAuto.Config("", ""))
        assertEquals("", store.loadConfig().token)
        // 图片处理空输入
        assertNull(TryOnPhotoPreparer.prepareStream(java.io.ByteArrayInputStream(ByteArray(0))))
        assertNull(TryOnPhotoPreparer.prepareFile(File(tempFolder.root, "missing.jpg")))
        // 响应字段解析分支
        val resp = TryOnHttpResponse(409, "{\"error\":{\"code\":\"state_conflict\"},\"status\":\"done\"}")
        assertEquals("state_conflict", resp.errorCode)
        assertEquals(TryOnRemoteState.DONE, resp.remoteState)
        assertFalse(resp.isSuccess)
        assertTrue(TryOnHttpResponse(200).isSuccess)
    }

    @Test fun networkExceptionPaths() {
        val throwing = object : TryOnTransport {
            override fun postMultipart(
                url: String, token: String, metaJson: String,
                photos: List<TryOnSemiAuto.UploadPhoto>,
                headers: Map<String, String>,
            ): TryOnHttpResponse = throw java.io.IOException("down")
            override fun get(url: String, token: String, acceptBytes: Boolean, headers: Map<String, String>):
                TryOnHttpResponse = throw java.io.IOException("down")
            override fun postEmpty(url: String, token: String, headers: Map<String, String>):
                TryOnHttpResponse = throw java.io.IOException("down")
            override fun postJson(url: String, token: String, json: String, headers: Map<String, String>):
                TryOnHttpResponse = throw java.io.IOException("down")
        }
        val (controller, store, queueStore) = fixture()
        val throwingController = TryOnSemiAutoController(
            store = store, queueStore = queueStore,
            client = TryOnSemiAutoClient(config = { store.loadConfig() }, transport = throwing, deviceId = { store.deviceId() }, deviceCredential = { store.deviceCredential() }),
            imageValidator = { true },
        )
        configured(throwingController)
        queueStore.upsert(request())
        val upload = throwingController.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(
            (upload as TryOnSemiAutoController.Outcome.Failed).message.contains("还没确认"),
        )
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.QUEUED))
        assertTrue(
            throwingController.refresh("tryon-0123abcd", now)
                is TryOnSemiAutoController.Outcome.Failed,
        )
        val cancel = throwingController.cancel("tryon-0123abcd", now)
        assertTrue(cancel is TryOnSemiAutoController.Outcome.Ok)
        assertTrue(throwingController.recordFor("tryon-0123abcd")!!.cancelUnconfirmed)
        assertTrue(controller.activeRecords().isNotEmpty())
    }

    @Test fun downloadValidatorRejects() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, "{\"status\":\"result_ready\"}")
            resultResponse = TryOnHttpResponse(
                200, bytes = webp, sha256Header = TryOnSemiAuto.sha256Hex(webp),
            )
        }
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val queueStore = TryOnQueueStore(filesDir)
        val controller = TryOnSemiAutoController(
            store = store, queueStore = queueStore,
            client = TryOnSemiAutoClient(config = { store.loadConfig() }, transport = transport, deviceId = { store.deviceId() }, deviceCredential = { store.deviceCredential() }),
            imageValidator = { false },
        )
        configured(controller)
        queueStore.upsert(request())
        store.upsertRecord(TryOnRemoteRecord("tryon-0123abcd", TryOnRemoteState.CLAIMED))
        val outcome = controller.refresh("tryon-0123abcd", now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertEquals(TryOnRemoteState.RESULT_READY, controller.recordFor("tryon-0123abcd")?.state)
        assertFalse(transport.calls.any { it.endsWith("/ack") })
    }

    @Test fun dataLayerMoreBranches() {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        // 损坏配置与同意文件
        val dir = File(filesDir, "tryon-semi-auto").apply { mkdirs() }
        File(dir, "config.properties").writeText("badline\nbaseUrl=https://queue.example.com\ntokenEnc=broken\n")
        assertEquals("", store.loadConfig().token)
        File(dir, "consent.properties").writeText("version=abc\n")
        assertFalse(store.loadConsent().isConsented)
        // 远程记录坏状态行跳过、字段往返
        File(dir, "remote-records.jsonl").writeText(
            "{\"id\":\"tryon-0123abcd\",\"state\":\"nope\"}\n" +
                "{\"state\":\"queued\"}\n",
        )
        assertTrue(store.loadRecords().isEmpty())
        store.upsertRecord(
            TryOnRemoteRecord(
                "tryon-0123abcd", TryOnRemoteState.RESULT_READY,
                contentHash = "hash-1", updatedAtMillis = now,
            ),
        )
        assertEquals("hash-1", store.recordFor("tryon-0123abcd")?.contentHash)
        // 上传内容指纹稳定且区分顺序
        val a = TryOnSemiAuto.UploadPhoto("person", jpeg)
        val b = TryOnSemiAuto.UploadPhoto("item", jpeg)
        assertEquals(
            TryOnSemiAuto.uploadContentHash(listOf(a, b)),
            TryOnSemiAuto.uploadContentHash(listOf(a, b)),
        )
        assertFalse(
            TryOnSemiAuto.uploadContentHash(listOf(a, b)) ==
                TryOnSemiAuto.uploadContentHash(listOf(b, a)),
        )
        assertEquals(a, TryOnSemiAuto.UploadPhoto("person", jpeg))
        assertEquals(a.hashCode(), TryOnSemiAuto.UploadPhoto("person", jpeg).hashCode())
        // meta 正常 outfitId 与转义
        val meta = TryOnSemiAuto.metaJson(
            "tryon-0123abcd", "outfit-1", listOf("大衣\"x", "打底"), listOf(a, b),
            "device-0123456789abcdef",
        )
        assertTrue(meta.contains("\"outfitId\":\"outfit-1\""))
        assertTrue(TryOnSemiAuto.jsonQuote("a\nb\tc\\d").contains("\\n"))
        assertEquals(
            "a\"b",
            TryOnSemiAuto.jsonStringField("{\"k\":\"a\\\"b\"}", "k"),
        )
        // 配置判定分支
        assertFalse(TryOnSemiAuto.Config("https://queue.example.com", "").isConfigured)
        assertFalse(TryOnSemiAuto.Config("", "token").isConfigured)
        assertTrue(TryOnSemiAuto.Config("https://queue.example.com", "token").isConfigured)
        // 状态分类
        assertTrue(TryOnRemoteState.QUEUED.isActive)
        assertTrue(TryOnRemoteState.EXPIRED.isTerminal)
        assertEquals(
            TryOnRemoteState.QUEUED,
            TryOnSemiAuto.converge(TryOnRemoteState.LOCAL_PENDING, TryOnRemoteState.QUEUED),
        )
    }
    @Test fun refreshAllBackoffAdvancesOncePerRound() {
        val transport = FakeTransport().apply {
            statusResponse = TryOnHttpResponse(200, "{\"status\":\"queued\"}")
        }
        val (controller, store, _) = fixture(transport)
        configured(controller)
        store.upsertRecord(TryOnRemoteRecord("tryon-aaaa0001", TryOnRemoteState.QUEUED))
        store.upsertRecord(TryOnRemoteRecord("tryon-aaaa0002", TryOnRemoteState.QUEUED))
        // 两条记录一轮无变化：退避只推进一档（20s -> 40s），不按条数累加
        controller.refreshAll(now)
        assertEquals(40_000L, controller.nextPollDelayMillis())
        controller.refreshAll(now + 1)
        assertEquals(80_000L, controller.nextPollDelayMillis())
        // 手动刷新清退避
        controller.refreshAll(now + 2, manual = true)
        assertEquals(40_000L, controller.nextPollDelayMillis())
    }
}
