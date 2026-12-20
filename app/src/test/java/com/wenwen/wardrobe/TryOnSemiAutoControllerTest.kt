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
        ): TryOnHttpResponse {
            calls += "create:$url"
            lastMeta = metaJson
            lastToken = token
            return createResponse
        }

        override fun get(url: String, token: String, acceptBytes: Boolean): TryOnHttpResponse {
            calls += "get:$url"
            return if (url.endsWith("/result")) resultResponse else statusResponse
        }

        override fun postEmpty(url: String, token: String): TryOnHttpResponse {
            calls += "post:$url"
            return if (url.endsWith("/ack")) ackResponse else cancelResponse
        }
    }

    private fun fixture(transport: FakeTransport = FakeTransport()): Triple<
        TryOnSemiAutoController, TryOnSemiAutoStore, TryOnQueueStore> {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val queueStore = TryOnQueueStore(filesDir)
        val controller = TryOnSemiAutoController(
            store = store,
            queueStore = queueStore,
            client = TryOnSemiAutoClient(config = { store.loadConfig() }, transport = transport),
            imageValidator = { true },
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
        assertFalse(meta.contains("consent"))
        assertEquals("secret-token", transport.lastToken)
        // 重复上传不重复建单
        val again = controller.upload(request(), jpeg, listOf(jpeg), now)
        assertTrue(again is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(1, transport.calls.count { it.startsWith("create") })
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
        assertTrue(controller.deletePersonPhoto())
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
}
