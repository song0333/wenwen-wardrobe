package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.TryOnPagePhase
import com.wenwen.wardrobe.data.tryon.TryOnPageState
import com.wenwen.wardrobe.data.tryon.TryOnPageStates
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.ui.tryon.TryOnOptimisticState
import com.wenwen.wardrobe.ui.tryon.tryOnStatusZoneModel
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #438：单一状态区映射全表、禁词、已等待格式、
 * 失败人话化与未读红点持久化。
 */
class TryOnStatusZone438Test {

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = plain
        override fun decrypt(cipherText: String): String = cipherText
    }

    private fun record(
        state: TryOnRemoteState,
        ackPending: Boolean = false,
        cancelUnconfirmed: Boolean = false,
        enqueuedAtMillis: Long = 1_000_000L,
    ) = TryOnRemoteRecord(
        id = "req-1",
        state = state,
        ackPending = ackPending,
        cancelUnconfirmed = cancelUnconfirmed,
        outfitId = "outfit-1",
        enqueuedAtMillis = enqueuedAtMillis,
        updatedAtMillis = enqueuedAtMillis,
    )

    private fun state(
        phase: TryOnPagePhase,
        record: TryOnRemoteRecord? = null,
        failureReason: String? = null,
    ) = TryOnPageState(
        phase = phase,
        record = record,
        failureReason = failureReason,
    )

    @Test fun optimisticSendingAndCancelling() {
        val sending = tryOnStatusZoneModel(
            state(TryOnPagePhase.READY),
            optimistic = TryOnOptimisticState.SENDING,
        )
        assertEquals("正在发送…", sending.statusText)
        assertFalse(sending.primary.enabled)
        assertTrue(sending.showCancel)
        assertNull(sending.waitingStartMillis)

        val cancelling = tryOnStatusZoneModel(
            state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
            optimistic = TryOnOptimisticState.CANCELLING,
        )
        assertEquals("正在取消…", cancelling.statusText)
        assertFalse(cancelling.showCancel)
        assertFalse(cancelling.showRefresh)
    }

    @Test fun queuedAndGeneratingSeparateWithWaitingStart() {
        val queued = tryOnStatusZoneModel(
            state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.QUEUED)),
        )
        assertEquals("已发送，排队中", queued.statusText)
        assertEquals(1_000_000L, queued.waitingStartMillis)
        assertTrue(queued.showCancel)
        assertTrue(queued.showRefresh)

        val generating = tryOnStatusZoneModel(
            state(TryOnPagePhase.GENERATING, record(TryOnRemoteState.CLAIMED)),
        )
        assertEquals("生成中", generating.statusText)
        assertTrue(generating.showCancel)
        assertTrue(generating.showRefresh)
    }

    @Test fun localPendingRetryReusesSameSend() {
        val model = tryOnStatusZoneModel(
            state(
                TryOnPagePhase.QUEUED,
                record(TryOnRemoteState.LOCAL_PENDING),
            ),
        )
        assertTrue(model.statusText.contains("还没发出去"))
        assertTrue(model.statusText.contains("不要同时手动转发"))
        assertEquals("再发一次", model.primary.label)
        assertTrue(model.primary.enabled)
        assertNull(model.waitingStartMillis)
    }

    @Test fun resultReadyFetchingHasNoCancel() {
        val fetching = tryOnStatusZoneModel(
            state(
                TryOnPagePhase.RESULT_READY,
                record(TryOnRemoteState.RESULT_READY),
            ),
        )
        assertEquals("试穿图好了，正在取回来", fetching.statusText)
        assertFalse(fetching.primary.enabled)
        assertFalse(fetching.showCancel)
        assertTrue(fetching.showRefresh)

        val done = tryOnStatusZoneModel(
            state(TryOnPagePhase.RESULT_READY, record(TryOnRemoteState.DONE)),
        )
        assertEquals("试穿图好了", done.statusText)
        assertEquals("重新生成", done.primary.label)
        assertTrue(done.primary.enabled)
    }

    @Test fun gatesAndFailureShowManualFallback() {
        val notConfigured = tryOnStatusZoneModel(
            state(TryOnPagePhase.NOT_CONFIGURED),
        )
        assertEquals("去配置", notConfigured.primary.label)
        assertTrue(notConfigured.showManualSend)

        val expired = tryOnStatusZoneModel(
            state(TryOnPagePhase.CONFIG_EXPIRED),
        )
        assertTrue(expired.showManualSend)

        val failed = tryOnStatusZoneModel(
            state(
                TryOnPagePhase.FAILED,
                record(TryOnRemoteState.FAILED),
                failureReason = "请求 req-1 失败，队列令牌不对",
            ),
        )
        assertEquals("配置需要更新，照片没有发出去", failed.statusText)
        assertEquals("再试一次", failed.primary.label)
        assertTrue(failed.showManualSend)
    }

    @Test fun cancelledUnconfirmedBlocksResend() {
        val model = tryOnStatusZoneModel(
            state(
                TryOnPagePhase.CANCELLED,
                record(
                    TryOnRemoteState.CANCELLED,
                    cancelUnconfirmed = true,
                ),
            ),
        )
        assertEquals("已取消，照片删除确认中", model.statusText)
        assertFalse(model.primary.enabled)
        assertTrue(model.showRefresh)
        assertFalse(model.showCancel)
    }

    @Test fun allZoneTextsPassBannedWords() {
        val models = listOf(
            tryOnStatusZoneModel(null),
            tryOnStatusZoneModel(state(TryOnPagePhase.NOT_CONFIGURED)),
            tryOnStatusZoneModel(state(TryOnPagePhase.CONFIG_EXPIRED)),
            tryOnStatusZoneModel(state(TryOnPagePhase.NOT_CONSENTED)),
            tryOnStatusZoneModel(state(TryOnPagePhase.NO_PERSON_PHOTO)),
            tryOnStatusZoneModel(state(TryOnPagePhase.READY)),
            tryOnStatusZoneModel(
                state(TryOnPagePhase.QUEUED, record(TryOnRemoteState.QUEUED)),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.QUEUED,
                    record(TryOnRemoteState.LOCAL_PENDING),
                ),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.GENERATING,
                    record(TryOnRemoteState.CLAIMED),
                ),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.RESULT_READY,
                    record(TryOnRemoteState.RESULT_READY),
                ),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.RESULT_READY,
                    record(TryOnRemoteState.DONE),
                ),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.FAILED,
                    record(TryOnRemoteState.FAILED),
                    failureReason = "result_ready claimed 请求编号 42",
                ),
            ),
            tryOnStatusZoneModel(
                state(
                    TryOnPagePhase.CANCELLED,
                    record(TryOnRemoteState.CANCELLED),
                ),
            ),
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                optimistic = TryOnOptimisticState.SENDING,
            ),
            tryOnStatusZoneModel(
                state(TryOnPagePhase.READY),
                optimistic = TryOnOptimisticState.CANCELLING,
            ),
            tryOnStatusZoneModel(null, legacyGenerating = true),
            tryOnStatusZoneModel(
                null,
                legacyFailedMessage = "生成超时，先看本套单品，稍后再重试。",
            ),
        )
        models.forEach { model ->
            val texts = listOf(
                model.statusText,
                model.primary.label,
                model.primary.subtitle,
            )
            texts.forEach { text ->
                TryOnPageStates.BANNED_WORDS.forEach { banned ->
                    assertFalse("$text 含禁词 $banned", banned in text)
                }
            }
        }
    }

    @Test fun elapsedLabelFormats() {
        assertEquals("已等待不到 1 分钟", TryOnPageStates.waitingLabel(0))
        assertEquals("已等待约 1 分钟", TryOnPageStates.waitingLabel(1))
        assertEquals("已等待约 59 分钟", TryOnPageStates.waitingLabel(59))
        assertEquals("已等待约 1 小时", TryOnPageStates.waitingLabel(60))
        assertEquals(
            "已等待约 2 小时 5 分钟",
            TryOnPageStates.waitingLabel(125),
        )
        // 时钟回拨钳零。
        assertEquals(
            "已等待不到 1 分钟",
            TryOnPageStates.elapsedLabel(2_000_000L, 1_000_000L),
        )
    }

    @Test fun humanFailureReasonMapping() {
        assertEquals(
            "等太久了，这次没生成，重新发一次",
            TryOnPageStates.humanFailureReason("等太久已过期，可以重新发"),
        )
        assertEquals(
            "没连上网，照片还没发出去，联网后再试",
            TryOnPageStates.humanFailureReason("没连上队列服务"),
        )
        assertEquals(
            "有张照片读不出来，换一张再试",
            TryOnPageStates.humanFailureReason("人物照读不出来"),
        )
        assertEquals(
            "这次没生成成功，再试一次",
            TryOnPageStates.humanFailureReason("请求 req-9：claimed"),
        )
        assertEquals(
            "这次没生成成功，再试一次",
            TryOnPageStates.humanFailureReason(null),
        )
        assertEquals(
            "生成超时，先看本套单品，稍后再重试。",
            TryOnPageStates.humanFailureReason(
                "生成超时，先看本套单品，稍后再重试。",
            ),
        )
    }

    @Test fun unseenDonePersistsAndClears() {
        val dir = Files.createTempDirectory("tryon-unseen").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            assertTrue(store.loadUnseenDoneIds().isEmpty())
            store.markDoneUnseen("req-1")
            store.markDoneUnseen("req-2")
            store.markDoneUnseen("req-1")
            assertEquals(setOf("req-1", "req-2"), store.loadUnseenDoneIds())
            // 进程重建恢复：新 store 实例读同一目录。
            val reopened = TryOnSemiAutoStore(dir, FakeCipher())
            assertEquals(setOf("req-1", "req-2"), reopened.loadUnseenDoneIds())
            reopened.markDoneSeen("req-1")
            assertEquals(setOf("req-2"), reopened.loadUnseenDoneIds())
            reopened.markDoneSeen("req-2")
            assertTrue(reopened.loadUnseenDoneIds().isEmpty())
            // 清不存在的 id 不报错。
            reopened.markDoneSeen("req-x")
            assertTrue(reopened.loadUnseenDoneIds().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun unseenFileIgnoredByOldRecordDecode() {
        val dir = Files.createTempDirectory("tryon-unseen-old").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            store.upsertRecord(record(TryOnRemoteState.DONE))
            store.markDoneUnseen("req-1")
            assertEquals(1, store.loadRecords().size)
            assertEquals(
                TryOnRemoteState.DONE,
                store.loadRecords().first().state,
            )
            assertTrue(File(dir, "tryon-semi-auto").isDirectory)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun cancelIntentPersistsExpiresAndClears() {
        val dir = Files.createTempDirectory("tryon-cancel-intent").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            val now = 1_000_000L
            store.markCancelIntent("outfit-1", now)
            // 进程重建恢复：离页/杀进程后意图还在。
            val reopened = TryOnSemiAutoStore(dir, FakeCipher())
            assertEquals(
                mapOf("outfit-1" to now),
                reopened.loadCancelIntents(now + 60_000L),
            )
            // 过期意图失效，不误杀之后的新发送。
            assertTrue(
                reopened.loadCancelIntents(
                    now + TryOnSemiAutoStore.CANCEL_INTENT_TTL_MILLIS + 1,
                ).isEmpty(),
            )
            // 同毫秒靠发送序号区分：本次序号的意图不被清，
            // 更早序号的旧意图被新发送清掉。
            reopened.markCancelIntent("outfit-1", now, sendSeq = 7L)
            reopened.clearCancelIntentIfBeforeSeq("outfit-1", 7L, now)
            assertTrue(reopened.loadCancelIntents(now).isNotEmpty())
            reopened.clearCancelIntentIfBeforeSeq("outfit-1", 8L, now)
            assertTrue(reopened.loadCancelIntents(now).isEmpty())
            reopened.clearCancelIntent("outfit-1", now)
            assertTrue(reopened.loadCancelIntents(now).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
