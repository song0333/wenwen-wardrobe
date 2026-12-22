package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoClient
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.data.tryon.TryOnTransport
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

/**
 * 试穿页改版片 1（Issue #420）：状态机与客户端幂等。
 * 真机连发两单的根因是每次点击新建请求 id，片 1 在控制器层
 * 按搭配拦截活动单，按钮禁用只是视觉层。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnStateIdempotency420ControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()
        override fun decrypt(cipherText: String): String? =
            cipherText.removePrefix("enc:").reversed()
                .takeIf { cipherText.startsWith("enc:") }
    }

    private class FakeTransport : TryOnTransport {
        var createResponse =
            TryOnHttpResponse(201, """{"id":"x","status":"queued"}""")
        var statusResponse =
            TryOnHttpResponse(200, """{"id":"x","status":"queued"}""")
        var cancelResponse =
            TryOnHttpResponse(200, """{"status":"cancelled"}""")
        var calls = mutableListOf<String>()

        val createCalls: Int get() = calls.count { it.startsWith("create:") }

        override fun postMultipart(
            url: String,
            token: String,
            metaJson: String,
            photos: List<TryOnSemiAuto.UploadPhoto>,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "create:$url"
            return createResponse
        }

        override fun get(
            url: String,
            token: String,
            acceptBytes: Boolean,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "get:$url"
            return statusResponse
        }

        override fun postEmpty(
            url: String,
            token: String,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "post:$url"
            return if (url.endsWith("/ack")) {
                TryOnHttpResponse(200, """{"status":"done"}""")
            } else {
                cancelResponse
            }
        }

        override fun postJson(
            url: String,
            token: String,
            json: String,
            headers: Map<String, String>,
        ): TryOnHttpResponse {
            calls += "json:$url"
            return TryOnHttpResponse(200, "{}")
        }
    }

    private class Fixture(
        val controller: TryOnSemiAutoController,
        val store: TryOnSemiAutoStore,
        val queueStore: TryOnQueueStore,
        val transport: FakeTransport,
        val filesDir: File,
    )

    private fun fixture(transport: FakeTransport = FakeTransport()): Fixture {
        val filesDir = tempFolder.newFolder()
        val store = TryOnSemiAutoStore(filesDir, FakeCipher())
        val queueStore = TryOnQueueStore(filesDir)
        val controller = TryOnSemiAutoController(
            store = store,
            queueStore = queueStore,
            client = TryOnSemiAutoClient(
                config = { store.loadConfig() },
                transport = transport,
                deviceId = { store.deviceId() },
                deviceCredential = { store.deviceCredential() },
            ),
            imageValidator = { true },
        )
        return Fixture(controller, store, queueStore, transport, filesDir)
    }

    private fun request(
        id: String,
        outfitId: String = "outfit-1",
    ) = TryOnRequest(
        id = id,
        createdAtMillis = now,
        outfitId = outfitId,
        itemNames = listOf("羊绒大衣"),
        itemIds = listOf("item-1"),
    )

    private fun configured(f: Fixture, expiresAtMillis: Long? = null) {
        f.controller.saveConfig(
            TryOnSemiAuto.Config(
                "https://queue.example.com", "secret-token",
                expiresAtMillis = expiresAtMillis,
            ),
        )
        f.controller.recordConsent(now)
        f.controller.savePersonPhoto(jpeg, now)
    }

    private fun upload(
        f: Fixture,
        id: String,
        outfitId: String = "outfit-1",
        at: Long = now,
    ): TryOnSemiAutoController.Outcome {
        val req = request(id, outfitId)
        f.queueStore.upsert(req)
        return f.controller.upload(req, jpeg, listOf(jpeg), at)
    }

    @Test fun duplicateClickWhileQueuedDoesNotCreateSecondOrder() {
        val f = fixture()
        configured(f)
        val first = upload(f, "tryon-00000001")
        assertTrue(first is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(1, f.transport.createCalls)

        // 连点第二单：新请求 id、同套搭配，只展示已有单状态。
        val second = upload(f, "tryon-00000002", at = now + 60_000L)
        assertTrue(second is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(
            "tryon-00000001",
            (second as TryOnSemiAutoController.Outcome.Ok).record?.id,
        )
        assertEquals(1, f.transport.createCalls)
        assertEquals(1, f.controller.records().size)
        // 重复的手动记录如实标失败合并，不留假排队单。
        val duplicate = f.queueStore.load().first { it.id == "tryon-00000002" }
        assertEquals(TryOnRequestStatus.FAILED, duplicate.status)
        // 另一套搭配不受影响，可以正常建单。
        val other = upload(f, "tryon-00000003", outfitId = "outfit-2")
        assertTrue(other is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(2, f.transport.createCalls)
    }

    @Test fun duplicateClickWhileGeneratingBlockedAndRefreshCreatesNothing() {
        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        f.transport.statusResponse =
            TryOnHttpResponse(200, """{"id":"x","status":"claimed"}""")
        f.controller.refresh("tryon-00000001", now + 1_000L)
        assertEquals(
            TryOnRemoteState.CLAIMED,
            f.controller.recordFor("tryon-00000001")?.state,
        )
        val createsBefore = f.transport.createCalls
        val second = upload(f, "tryon-00000002", at = now + 2_000L)
        assertTrue(second is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(createsBefore, f.transport.createCalls)
        // 刷新只查状态，不创建新请求。
        f.controller.refresh("tryon-00000001", now + 3_000L)
        assertEquals(createsBefore, f.transport.createCalls)
        assertEquals(1, f.controller.records().size)
    }

    @Test fun failedRetryNewAttemptKeepsFailureRecord() {
        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        f.transport.statusResponse = TryOnHttpResponse(
            200,
            """{"id":"x","status":"failed","failReason":"照片太暗，没看清衣服"}""",
        )
        f.controller.refresh("tryon-00000001", now + 1_000L)
        val failed = f.controller.recordFor("tryon-00000001")
        assertEquals(TryOnRemoteState.FAILED, failed?.state)
        assertEquals(1, failed?.attempt)
        val state = f.controller.pageStateForOutfit("outfit-1", now + 2_000L)
        assertEquals(TryOnPagePhase.FAILED, state.phase)
        assertEquals("照片太暗，没看清衣服", state.failureReason)
        assertTrue(state.canSubmitNew)

        val retry = upload(f, "tryon-00000002", at = now + 3_000L)
        assertTrue(retry is TryOnSemiAutoController.Outcome.Ok)
        val records = f.controller.records()
        assertEquals(2, records.size)
        // 失败记录保留，新单是新尝试号。
        assertEquals(
            TryOnRemoteState.FAILED,
            records.first { it.id == "tryon-00000001" }.state,
        )
        assertEquals(2, records.first { it.id == "tryon-00000002" }.attempt)
    }

    @Test fun localPendingRetrySameIdKeepsAttempt() {
        val f = fixture()
        configured(f)
        f.transport.createResponse = TryOnHttpResponse(503, "{}")
        val first = upload(f, "tryon-00000001")
        assertTrue(first is TryOnSemiAutoController.Outcome.Failed)
        assertEquals(
            TryOnRemoteState.LOCAL_PENDING,
            f.controller.recordFor("tryon-00000001")?.state,
        )
        f.transport.createResponse =
            TryOnHttpResponse(201, """{"id":"x","status":"queued"}""")
        // 同 id 待发送重试沿用原尝试号，入队时间以受理成功为准。
        val req = request("tryon-00000001")
        val retry = f.controller.upload(req, jpeg, listOf(jpeg), now + 5_000L)
        assertTrue(retry is TryOnSemiAutoController.Outcome.Ok)
        val record = f.controller.recordFor("tryon-00000001")
        assertEquals(1, record?.attempt)
        assertEquals(now + 5_000L, record?.enqueuedAtMillis)
        assertEquals(1, f.controller.records().size)
    }

    @Test fun cancelTerminalNotRevivedByCallback() {
        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        f.controller.cancel("tryon-00000001", now + 1_000L)
        assertEquals(
            TryOnRemoteState.CANCELLED,
            f.controller.recordFor("tryon-00000001")?.state,
        )
        // 后台回调说生成中也不复活：终态刷新不发网络请求。
        f.transport.statusResponse =
            TryOnHttpResponse(200, """{"id":"x","status":"claimed"}""")
        val callsBefore = f.transport.calls.size
        val outcome = f.controller.refresh("tryon-00000001", now + 2_000L)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(callsBefore, f.transport.calls.size)
        assertEquals(
            TryOnRemoteState.CANCELLED,
            f.controller.recordFor("tryon-00000001")?.state,
        )
        // 收敛函数本身也守终态。
        assertEquals(
            TryOnRemoteState.CANCELLED,
            TryOnSemiAuto.converge(
                TryOnRemoteState.CANCELLED, TryOnRemoteState.CLAIMED,
            ),
        )
    }

    @Test fun cancelUnconfirmedStaysCancelledWhenServerStillGenerating() {
        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        f.transport.cancelResponse = TryOnHttpResponse(503, "{}")
        f.controller.cancel("tryon-00000001", now + 1_000L)
        var record = f.controller.recordFor("tryon-00000001")
        assertEquals(TryOnRemoteState.CANCELLED, record?.state)
        assertEquals(true, record?.cancelUnconfirmed)
        // 删除未确认期间不许建新单，页面状态不可提交。
        assertFalse(
            f.controller.pageStateForOutfit("outfit-1", now + 2_000L)
                .canSubmitNew,
        )
        // 刷新重试取消，服务端回 409 生成中，本地仍是已取消终态。
        f.transport.cancelResponse = TryOnHttpResponse(
            409, """{"id":"x","status":"claimed"}""",
        )
        f.controller.refresh("tryon-00000001", now + 3_000L)
        record = f.controller.recordFor("tryon-00000001")
        assertEquals(TryOnRemoteState.CANCELLED, record?.state)
        assertEquals(true, record?.cancelUnconfirmed)
    }

    @Test fun gatesCreateNoOrderAndSendNoPhoto() {
        // 未配置。
        var f = fixture()
        f.controller.recordConsent(now)
        var outcome = upload(f, "tryon-00000001")
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(f.transport.calls.isEmpty())
        assertTrue(f.controller.records().isEmpty())
        assertEquals(
            TryOnPagePhase.NOT_CONFIGURED,
            f.controller.pageStateForOutfit("outfit-1", now).phase,
        )

        // 配置过期。
        f = fixture()
        configured(f, expiresAtMillis = now - 1_000L)
        outcome = upload(f, "tryon-00000001")
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(f.transport.calls.isEmpty())
        assertTrue(f.controller.records().isEmpty())
        assertEquals(
            TryOnPagePhase.CONFIG_EXPIRED,
            f.controller.pageStateForOutfit("outfit-1", now).phase,
        )

        // 未同意。
        f = fixture()
        f.controller.saveConfig(
            TryOnSemiAuto.Config("https://queue.example.com", "secret-token"),
        )
        f.controller.savePersonPhoto(jpeg, now)
        outcome = upload(f, "tryon-00000001")
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(f.transport.calls.isEmpty())
        assertTrue(f.controller.records().isEmpty())
        assertEquals(
            TryOnPagePhase.NOT_CONSENTED,
            f.controller.pageStateForOutfit("outfit-1", now).phase,
        )

        // 无人物照。
        f = fixture()
        f.controller.saveConfig(
            TryOnSemiAuto.Config("https://queue.example.com", "secret-token"),
        )
        f.controller.recordConsent(now)
        val req = request("tryon-00000001")
        f.queueStore.upsert(req)
        outcome = f.controller.upload(req, null, listOf(jpeg), now)
        assertTrue(outcome is TryOnSemiAutoController.Outcome.Failed)
        assertTrue(f.transport.calls.isEmpty())
        assertTrue(f.controller.records().isEmpty())
        assertEquals(
            TryOnPagePhase.NO_PERSON_PHOTO,
            f.controller.pageStateForOutfit("outfit-1", now).phase,
        )
    }

    @Test fun regenerateAfterDoneKeepsOldResultAndRecord() {
        val f = fixture()
        configured(f)
        // 已有一条完成单和旧结果记录。
        f.queueStore.upsert(
            request("tryon-00000001").copy(
                status = TryOnRequestStatus.DONE,
                resultPath = "tryon-results/tryon-00000001-result.jpg",
            ),
        )
        f.store.upsertRecord(
            TryOnRemoteRecord(
                id = "tryon-00000001",
                state = TryOnRemoteState.DONE,
                outfitId = "outfit-1",
                attempt = 1,
                enqueuedAtMillis = now - 600_000L,
                updatedAtMillis = now - 300_000L,
            ),
        )
        val state = f.controller.pageStateForOutfit("outfit-1", now)
        assertEquals(TryOnPagePhase.RESULT_READY, state.phase)
        assertTrue(state.canSubmitNew)
        assertTrue(state.hasPreviousResult)

        val again = upload(f, "tryon-00000002")
        assertTrue(again is TryOnSemiAutoController.Outcome.Ok)
        // 旧完成记录与旧结果引用原样保留，新单尝试号递增。
        val old = f.controller.recordFor("tryon-00000001")
        assertEquals(TryOnRemoteState.DONE, old?.state)
        assertEquals(
            "tryon-results/tryon-00000001-result.jpg",
            f.queueStore.load().first { it.id == "tryon-00000001" }.resultPath,
        )
        assertEquals(2, f.controller.recordFor("tryon-00000002")?.attempt)
        // 新单生成期间页面仍知道有旧结果可展示。
        val generating = f.controller.pageStateForOutfit("outfit-1", now)
        assertEquals(TryOnPagePhase.QUEUED, generating.phase)
        assertTrue(generating.hasPreviousResult)
        assertFalse(generating.canSubmitNew)
    }

    @Test fun waitingMinutesFromEnqueuedTimeNoFakePercent() {
        assertEquals(0L, TryOnPageStates.waitingMinutes(now, now + 30_000L))
        assertEquals(1L, TryOnPageStates.waitingMinutes(now, now + 60_000L))
        assertEquals(7L, TryOnPageStates.waitingMinutes(now, now + 7 * 60_000L + 59_000L))
        // 时钟回拨与旧记录缺入队时间都不给负数。
        assertEquals(0L, TryOnPageStates.waitingMinutes(now, now - 60_000L))
        assertEquals(0L, TryOnPageStates.waitingMinutes(0L, now))

        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        val state = f.controller.pageStateForOutfit(
            "outfit-1", now + 7 * 60_000L,
        )
        assertEquals(TryOnPagePhase.QUEUED, state.phase)
        assertEquals(7L, state.waitingMinutes)
        assertEquals("已等待约 7 分钟", state.waitingLabel)
        assertTrue(state.statusLabel.contains("已等待约 7 分钟"))
        assertFalse(state.statusLabel.contains("%"))
        val early = f.controller.pageStateForOutfit("outfit-1", now + 10_000L)
        assertEquals("已等待不到 1 分钟", early.waitingLabel)
    }

    @Test fun pageStateDeriveFullSetAndActiveBeatsGates() {
        fun record(state: TryOnRemoteState) = TryOnRemoteRecord(
            id = "tryon-00000001",
            state = state,
            outfitId = "outfit-1",
            enqueuedAtMillis = now,
            updatedAtMillis = now,
            failureReason = "人话原因",
        )
        fun derive(
            freshness: TryOnConfigImport.ConfigFreshness =
                TryOnConfigImport.ConfigFreshness.ACTIVE,
            consented: Boolean = true,
            person: Boolean = true,
            latest: TryOnRemoteRecord? = null,
            previous: Boolean = false,
        ) = TryOnPageStates.derive(
            freshness, consented, person, latest, previous, now + 120_000L,
        )

        assertEquals(TryOnPagePhase.READY, derive().phase)
        assertEquals(
            TryOnPagePhase.RESULT_READY,
            derive(previous = true).phase,
        )
        assertEquals(
            TryOnPagePhase.QUEUED,
            derive(latest = record(TryOnRemoteState.QUEUED)).phase,
        )
        assertEquals(
            TryOnPagePhase.QUEUED,
            derive(latest = record(TryOnRemoteState.LOCAL_PENDING)).phase,
        )
        assertEquals(
            TryOnPagePhase.GENERATING,
            derive(latest = record(TryOnRemoteState.CLAIMED)).phase,
        )
        assertEquals(
            TryOnPagePhase.RESULT_READY,
            derive(latest = record(TryOnRemoteState.RESULT_READY)).phase,
        )
        assertEquals(
            TryOnPagePhase.FAILED,
            derive(latest = record(TryOnRemoteState.FAILED)).phase,
        )
        assertEquals(
            TryOnPagePhase.FAILED,
            derive(latest = record(TryOnRemoteState.EXPIRED)).phase,
        )
        assertEquals(
            TryOnPagePhase.CANCELLED,
            derive(latest = record(TryOnRemoteState.CANCELLED)).phase,
        )
        // 活动单优先于过期门禁展示，已建单不被过期阻断。
        val activeExpired = derive(
            freshness = TryOnConfigImport.ConfigFreshness.EXPIRED,
            latest = record(TryOnRemoteState.CLAIMED),
        )
        assertEquals(TryOnPagePhase.GENERATING, activeExpired.phase)
        assertFalse(activeExpired.canSubmitNew)
        // 失败后配置过期：先更新配置，不给点不通的再试一次。
        assertEquals(
            TryOnPagePhase.CONFIG_EXPIRED,
            derive(
                freshness = TryOnConfigImport.ConfigFreshness.EXPIRED,
                latest = record(TryOnRemoteState.FAILED),
            ).phase,
        )
        assertNull(derive().record)
        // 状态行人话全集，片 2 直接可用。
        assertEquals(
            "还没配置好，配好就能生成试穿图",
            derive(
                freshness = TryOnConfigImport.ConfigFreshness.NOT_CONFIGURED,
            ).statusLabel,
        )
        assertEquals(
            "配置已过期，照片不会发出去",
            derive(
                freshness = TryOnConfigImport.ConfigFreshness.EXPIRED,
            ).statusLabel,
        )
        assertEquals("发送前先确认上传同意", derive(consented = false).statusLabel)
        assertEquals("先添加一张人物照", derive(person = false).statusLabel)
        assertEquals("可以生成这套的上身效果", derive().statusLabel)
        assertEquals("试穿图好了", derive(previous = true).statusLabel)
        assertEquals(
            TryOnRemoteState.RESULT_READY.label,
            derive(latest = record(TryOnRemoteState.RESULT_READY)).statusLabel,
        )
        assertEquals(
            "人话原因",
            derive(latest = record(TryOnRemoteState.FAILED)).statusLabel,
        )
        assertEquals(
            TryOnRemoteState.CANCELLED.label,
            derive(latest = record(TryOnRemoteState.CANCELLED)).statusLabel,
        )
        assertTrue(derive().canSubmitNew)
        assertFalse(
            derive(latest = record(TryOnRemoteState.QUEUED)).canSubmitNew,
        )
    }

    @Test fun recordFieldsPersistAndLegacyDecodeDefaults() {
        val f = fixture()
        configured(f)
        upload(f, "tryon-00000001")
        val reopened = TryOnSemiAutoStore(f.filesDir, FakeCipher())
        val record = reopened.recordFor("tryon-00000001")
        assertEquals("outfit-1", record?.outfitId)
        assertEquals(1, record?.attempt)
        assertEquals(now, record?.enqueuedAtMillis)

        // 旧格式记录没有三项新字段：解码给默认值，不丢单。
        val legacyDir = tempFolder.newFolder()
        val dir = File(legacyDir, TryOnSemiAutoStore.DIR).apply { mkdirs() }
        File(dir, "remote-records.jsonl").writeText(
            """{"id":"tryon-00000009","state":"queued","ackPending":false,""" +
                """"resultSha256":null,"cancelUnconfirmed":false,""" +
                """"failureReason":null,"updatedAtMillis":123,""" +
                """"contentHash":null}""" + "\n",
        )
        val legacy = TryOnSemiAutoStore(legacyDir, FakeCipher())
            .recordFor("tryon-00000009")
        assertEquals(TryOnRemoteState.QUEUED, legacy?.state)
        assertNull(legacy?.outfitId)
        assertEquals(1, legacy?.attempt)
        assertEquals(0L, legacy?.enqueuedAtMillis)
    }

    @Test fun concurrentDoubleClickCreatesOnlyOneOrder() {
        val f = fixture()
        configured(f)
        val ids = listOf("tryon-00000001", "tryon-00000002")
        ids.forEach { f.queueStore.upsert(request(it)) }
        val outcomes = java.util.Collections.synchronizedList(
            mutableListOf<TryOnSemiAutoController.Outcome>(),
        )
        val threads = ids.map { id ->
            Thread {
                outcomes += f.controller.upload(
                    request(id), jpeg, listOf(jpeg), now,
                )
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(2, outcomes.size)
        assertTrue(
            outcomes.all { it is TryOnSemiAutoController.Outcome.Ok },
        )
        // 控制器锁串行加同套拦截：并发连点也只建一单。
        assertEquals(1, f.transport.createCalls)
        assertEquals(1, f.controller.records().size)
    }

    @Test fun ackPendingBlocksNewOrderUntilConfirmed() {
        val f = fixture()
        configured(f)
        f.queueStore.upsert(
            request("tryon-00000001").copy(
                status = TryOnRequestStatus.DONE,
                resultPath = "tryon-results/tryon-00000001-result.jpg",
            ),
        )
        f.store.upsertRecord(
            TryOnRemoteRecord(
                id = "tryon-00000001",
                state = TryOnRemoteState.DONE,
                ackPending = true,
                outfitId = "outfit-1",
                updatedAtMillis = now,
            ),
        )
        val state = f.controller.pageStateForOutfit("outfit-1", now)
        assertEquals(TryOnPagePhase.RESULT_READY, state.phase)
        assertFalse(state.canSubmitNew)
        val second = upload(f, "tryon-00000002", at = now + 1_000L)
        assertTrue(second is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(0, f.transport.createCalls)
        assertEquals(1, f.controller.records().size)
    }

    @Test fun legacyRecordMatchedViaManualQueueOutfit() {
        val f = fixture()
        configured(f)
        // 旧记录没有 outfitId，靠手动队列同 id 对号参与幂等拦截。
        f.queueStore.upsert(request("tryon-00000001"))
        f.store.upsertRecord(
            TryOnRemoteRecord(
                id = "tryon-00000001",
                state = TryOnRemoteState.QUEUED,
                updatedAtMillis = now,
            ),
        )
        val second = upload(f, "tryon-00000002", at = now + 1_000L)
        assertTrue(second is TryOnSemiAutoController.Outcome.Ok)
        assertEquals(0, f.transport.createCalls)
        assertEquals(
            "tryon-00000001",
            f.controller.activeRecordForOutfit("outfit-1")?.id,
        )
    }
}
