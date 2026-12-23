package com.wenwen.wardrobe

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import com.wenwen.wardrobe.data.settings.ExternalOpenRouteRequest
import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import com.wenwen.wardrobe.data.tryon.TryOnCompletionNotifier
import com.wenwen.wardrobe.data.tryon.TryOnNotificationAnalytics
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnRequestStatus
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import java.io.File
import java.nio.file.Files
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPendingIntent
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #446：完成通知判定（新完成才弹、取消失败不弹、未落库不弹、
 * 重复只弹一次）、权限索取时机、监听窗口与退避、去重落盘。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnCompletion446ControllerTest {

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = plain
        override fun decrypt(cipherText: String): String = cipherText
    }

    private fun record(id: String, state: TryOnRemoteState) = TryOnRemoteRecord(
        id = id,
        state = state,
        outfitId = "outfit-1",
        enqueuedAtMillis = 1_000_000L,
        updatedAtMillis = 1_000_000L,
    )

    private fun newly(
        records: List<TryOnRemoteRecord>,
        unseenBefore: Set<String> = emptySet(),
        unseenAfter: Set<String> = records.map { it.id }.toSet(),
        notified: Set<String> = emptySet(),
        hasResult: Boolean = true,
    ) = TryOnCompletionLogic.newlyCompleted(
        unseenBefore = unseenBefore,
        records = records,
        unseenAfter = unseenAfter,
        notifiedIds = notified,
        hasLocalResult = { hasResult },
    ).map { it.id }

    @Test fun newlyDoneWithLocalResultNotifies() {
        assertEquals(
            listOf("req-1"),
            newly(listOf(record("req-1", TryOnRemoteState.DONE))),
        )
    }

    @Test fun cancelledFailedExpiredNeverNotify() {
        val records = listOf(
            record("req-c", TryOnRemoteState.CANCELLED),
            record("req-f", TryOnRemoteState.FAILED),
            record("req-e", TryOnRemoteState.EXPIRED),
            record("req-q", TryOnRemoteState.QUEUED),
            record("req-r", TryOnRemoteState.RESULT_READY),
        )
        assertTrue(newly(records).isEmpty())
    }

    @Test fun alreadyUnseenBeforeDoesNotRenotify() {
        // 页内完成或回 App 前已完成的旧未读不补弹，靠红点与横幅。
        assertTrue(
            newly(
                listOf(record("req-1", TryOnRemoteState.DONE)),
                unseenBefore = setOf("req-1"),
            ).isEmpty(),
        )
    }

    @Test fun alreadyNotifiedDoesNotNotifyAgain() {
        assertTrue(
            newly(
                listOf(record("req-1", TryOnRemoteState.DONE)),
                notified = setOf("req-1"),
            ).isEmpty(),
        )
    }

    @Test fun resultNotSavedLocallyDoesNotNotify() {
        assertTrue(
            newly(
                listOf(record("req-1", TryOnRemoteState.DONE)),
                hasResult = false,
            ).isEmpty(),
        )
    }

    @Test fun seenResultDoesNotNotify() {
        // 已查看清除未读后，重复刷新不复弹。
        assertTrue(
            newly(
                listOf(record("req-1", TryOnRemoteState.DONE)),
                unseenAfter = emptySet(),
            ).isEmpty(),
        )
    }

    @Test fun permissionAskedOnlyFirstTime() {
        assertTrue(TryOnCompletionLogic.shouldAskPermission(false, false))
        assertFalse(TryOnCompletionLogic.shouldAskPermission(true, false))
        assertFalse(TryOnCompletionLogic.shouldAskPermission(false, true))
        assertFalse(TryOnCompletionLogic.shouldAskPermission(true, true))
    }

    @Test fun watchWindowExpiresAfterTenMinutes() {
        val start = 1_000_000L
        assertFalse(TryOnCompletionLogic.watchExpired(start, start))
        assertFalse(
            TryOnCompletionLogic.watchExpired(
                start,
                start + TryOnCompletionLogic.WATCH_WINDOW_MILLIS - 1,
            ),
        )
        assertTrue(
            TryOnCompletionLogic.watchExpired(
                start,
                start + TryOnCompletionLogic.WATCH_WINDOW_MILLIS,
            ),
        )
    }

    @Test fun delayBacksOffOnFailureAndRespectsRateLimit() {
        assertEquals(5_000L, TryOnCompletionLogic.nextDelayMillis(0, 0L))
        assertEquals(10_000L, TryOnCompletionLogic.nextDelayMillis(1, 0L))
        assertEquals(20_000L, TryOnCompletionLogic.nextDelayMillis(2, 0L))
        assertEquals(60_000L, TryOnCompletionLogic.nextDelayMillis(10, 0L))
        // 服务端限流下限优先，不查得比 Retry-After 更密。
        assertEquals(120_000L, TryOnCompletionLogic.nextDelayMillis(0, 120_000L))
    }

    @Test fun requestIdsStrictlyIncreaseWithinSameMillisecond() {
        val first = TryOnCompletionLogic.nextRequestId(1_000L)
        val second = TryOnCompletionLogic.nextRequestId(1_000L)
        val third = TryOnCompletionLogic.nextRequestId(999L)
        assertTrue(second > first)
        assertTrue(third > second)
    }

    @Test fun deletedOutfitIsNotReconstructed() {
        // 已删搭配回搭配页靠红点，不重拼；从未保存的今日套可组装。
        assertFalse(
            TryOnCompletionLogic.shouldReconstructOutfit(
                savedOutfitExists = false,
                deletedOutfitExists = true,
            ),
        )
        assertFalse(
            TryOnCompletionLogic.shouldReconstructOutfit(
                savedOutfitExists = true,
                deletedOutfitExists = false,
            ),
        )
        assertTrue(
            TryOnCompletionLogic.shouldReconstructOutfit(
                savedOutfitExists = false,
                deletedOutfitExists = false,
            ),
        )
    }

    @Test fun notifiedMarkPersistsSeparatelyFromUnseen() {
        val dir = Files.createTempDirectory("tryon-notified").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            assertTrue(store.loadNotifiedDoneIds().isEmpty())
            assertTrue(store.markDoneNotified("req-1"))
            // 重复记账返回 false，重复结果回写只弹一次。
            assertFalse(store.markDoneNotified("req-1"))
            assertFalse(store.markDoneNotified(""))
            // 进程重建恢复。
            val reopened = TryOnSemiAutoStore(dir, FakeCipher())
            assertEquals(setOf("req-1"), reopened.loadNotifiedDoneIds())
            // 清红点不影响去重账本。
            reopened.markDoneUnseen("req-1")
            reopened.markDoneSeen("req-1")
            assertEquals(setOf("req-1"), reopened.loadNotifiedDoneIds())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun tryOnNotificationRouteParses() {
        assertEquals(
            "tryon",
            NotificationOpenRoute.parse(NotificationOpenRoute.TRYON),
        )
        assertEquals(
            "update",
            NotificationOpenRoute.parse(NotificationOpenRoute.UPDATE),
        )
        assertEquals(null, NotificationOpenRoute.parse("match"))
        assertEquals(null, NotificationOpenRoute.parse(null))
    }

    @Test fun notificationCopyCarriesNoPhotoOrItemName() {
        // 文案固定，只说试穿图好了，不带照片与单品名。
        assertEquals("试穿图好了", TryOnCompletionLogic.TITLE)
        assertEquals("点开看上身效果", TryOnCompletionLogic.TEXT)
    }

    @Test fun notifierPostsPrivateNotificationWithDeepLink() {
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(TryOnCompletionNotifier.hasPermission(context))
        assertTrue(
            TryOnCompletionNotifier.post(context, "req-1", "outfit-1"),
        )
        assertTrue(
            TryOnCompletionNotifier.post(context, "req-2", "outfit-2"),
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        val posted = manager.activeNotifications.toList()
        // 多单各一条，稳定 id 互不覆盖。
        assertEquals(2, posted.size)
        // 身份靠 tag=recordId 区分，任意记录不撞。
        assertEquals(setOf("req-1", "req-2"), posted.map { it.tag }.toSet())
        val first = posted.first { it.tag == "req-1" }.notification
        assertEquals(
            "试穿图好了",
            first.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        assertEquals(
            "点开看上身效果",
            first.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        // 锁屏只说试穿图好了，公开版不带正文。
        assertEquals(Notification.VISIBILITY_PRIVATE, first.visibility)
        assertEquals(
            "试穿图好了",
            first.publicVersion.extras
                .getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        assertEquals(
            null,
            first.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT),
        )
        val intent = (shadowOf(first.contentIntent) as ShadowPendingIntent)
            .savedIntent
        assertEquals(
            NotificationOpenRoute.TRYON,
            intent.getStringExtra(NotificationOpenRoute.EXTRA_OPEN_ROUTE),
        )
        assertEquals(
            "req-1",
            intent.getStringExtra(NotificationOpenRoute.EXTRA_TRYON_RECORD_ID),
        )
        assertEquals(
            "outfit-1",
            intent.getStringExtra(NotificationOpenRoute.EXTRA_TRYON_OUTFIT_ID),
        )
        assertEquals("wenwen://open/tryon/req-1", intent.data.toString())
        assertTrue(
            manager.getNotificationChannel("tryon-completion") != null,
        )
    }

    @Test fun notifierWithoutPermissionDoesNotPost() {
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(TryOnCompletionNotifier.hasPermission(context))
        assertFalse(
            TryOnCompletionNotifier.post(context, "req-1", "outfit-1"),
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun analyticsHookDefaultsToNoOp() {
        // #445 统一口径前只留挂点，默认不记录不崩。
        TryOnNotificationAnalytics.NONE.onShown()
        TryOnNotificationAnalytics.NONE.onClicked()
    }

    @Test fun controllerLocalResultAndNotifiedLedger() {
        val dir = Files.createTempDirectory("tryon-446-controller").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            val queueStore = TryOnQueueStore(dir)
            val controller = TryOnSemiAutoController(
                store = store,
                queueStore = queueStore,
            )
            // 没有手动队列记录、没有结果路径、文件不在：都算未落库。
            assertFalse(controller.hasLocalResult("tryon-00000001"))
            queueStore.upsert(
                TryOnRequest(
                    id = "tryon-00000001",
                    createdAtMillis = 1L,
                    outfitId = "outfit-1",
                    itemNames = listOf("上衣"),
                    status = TryOnRequestStatus.DONE,
                ),
            )
            assertFalse(controller.hasLocalResult("tryon-00000001"))
            val resultFile = File(queueStore.resultsDir, "tryon-00000001-result.jpg")
            resultFile.parentFile?.mkdirs()
            resultFile.writeBytes(byteArrayOf(1, 2, 3))
            queueStore.upsert(
                TryOnRequest(
                    id = "tryon-00000001",
                    createdAtMillis = 1L,
                    outfitId = "outfit-1",
                    itemNames = listOf("上衣"),
                    status = TryOnRequestStatus.DONE,
                    resultPath = "tryon-results/tryon-00000001-result.jpg",
                ),
            )
            assertTrue(controller.hasLocalResult("tryon-00000001"))
            // 深链归属：记录自带优先，旧记录回退手动队列对号。
            assertEquals(
                "outfit-1",
                controller.outfitIdForRecord(
                    record("tryon-00000001", TryOnRemoteState.DONE),
                ),
            )
            assertEquals(
                "outfit-1",
                controller.outfitIdForRecord(
                    record("tryon-00000001", TryOnRemoteState.DONE)
                        .copy(outfitId = null),
                ),
            )
            assertEquals(
                null,
                controller.outfitIdForRecord(
                    record("tryon-00000002", TryOnRemoteState.DONE)
                        .copy(outfitId = null),
                ),
            )
            assertTrue(controller.notifiedDoneIds().isEmpty())
            assertTrue(controller.markDoneNotified("tryon-00000001"))
            assertFalse(controller.markDoneNotified("tryon-00000001"))
            assertEquals(setOf("tryon-00000001"), controller.notifiedDoneIds())
            assertEquals(0L, controller.pollFloorMillis())
            assertEquals(0L, controller.consumePollFloorMillis())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun watcherRefreshDoesNotPollutePageBackoff() {
        val dir = Files.createTempDirectory("tryon-446-watcher").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            val controller = TryOnSemiAutoController(
                store = store,
                queueStore = TryOnQueueStore(dir),
            )
            store.upsertRecord(record("tryon-00000001", TryOnRemoteState.QUEUED))
            // 未配置队列时刷新失败；watcher 模式不计入页内退避，
            // 回试穿页轮询间隔不被顶长。
            val outcomes = controller.refreshAll(
                nowMillis = 2_000_000L,
                trackPollBackoff = false,
            )
            assertTrue(outcomes.isNotEmpty())
            assertEquals(20_000L, controller.nextPollDelayMillis())
            // 页内模式照常计退避。
            controller.refreshAll(nowMillis = 2_000_000L)
            assertEquals(40_000L, controller.nextPollDelayMillis())
            // 手动刷新清退避。
            controller.refreshAll(nowMillis = 2_000_000L, manual = true)
            assertTrue(controller.nextPollDelayMillis() >= 20_000L)
            // 无活动单时刷新为空，不报错。
            val emptyDir = Files.createTempDirectory("tryon-446-empty").toFile()
            try {
                val empty = TryOnSemiAutoController(
                    store = TryOnSemiAutoStore(emptyDir, FakeCipher()),
                    queueStore = TryOnQueueStore(emptyDir),
                )
                assertTrue(
                    empty.refreshAll(2_000_000L, trackPollBackoff = false)
                        .isEmpty(),
                )
                assertTrue(empty.activeRecords().isEmpty())
                assertTrue(empty.records().isEmpty())
                assertTrue(empty.unseenDoneIds().isEmpty())
            } finally {
                emptyDir.deleteRecursively()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun ledgerEdgeCasesAndDeepLinkRequest() {
        val dir = Files.createTempDirectory("tryon-446-ledger").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            store.markDoneUnseen("")
            store.markDoneSeen("")
            store.markDoneSeen("tryon-00000009")
            assertTrue(store.loadUnseenDoneIds().isEmpty())
            store.markDoneUnseen("tryon-00000001")
            store.markDoneUnseen("tryon-00000002")
            store.markDoneSeen("tryon-00000001")
            assertEquals(setOf("tryon-00000002"), store.loadUnseenDoneIds())
            assertTrue(store.markDoneNotified("tryon-00000002"))
            assertEquals(
                setOf("tryon-00000002"),
                TryOnSemiAutoStore(dir, FakeCipher()).loadNotifiedDoneIds(),
            )
        } finally {
            dir.deleteRecursively()
        }
        val request = ExternalOpenRouteRequest(
            requestId = 42L,
            route = NotificationOpenRoute.TRYON,
            tryOnRecordId = "tryon-00000001",
            tryOnOutfitId = "outfit-1",
        )
        assertEquals(42L, request.requestId)
        assertEquals("tryon", request.route)
        assertEquals("tryon-00000001", request.tryOnRecordId)
        assertEquals("outfit-1", request.tryOnOutfitId)
        assertEquals(request, request.copy())
        assertEquals(
            null,
            ExternalOpenRouteRequest(1L, NotificationOpenRoute.UPDATE)
                .tryOnRecordId,
        )
        assertEquals(null, NotificationOpenRoute.parse(""))
        assertEquals(null, NotificationOpenRoute.parse("TRYON"))
    }

    @Test fun logicBoundaryBranches() {
        assertEquals(5_000L, TryOnCompletionLogic.nextDelayMillis(-3, 0L))
        assertEquals(5_000L, TryOnCompletionLogic.nextDelayMillis(0, -1L))
        assertEquals(60_000L, TryOnCompletionLogic.nextDelayMillis(100, 0L))
        assertFalse(TryOnCompletionLogic.watchExpired(1_000L, 999L))
        // 多单混合：只有新完成且有本地结果的那条弹。
        val records = listOf(
            record("tryon-00000001", TryOnRemoteState.DONE),
            record("tryon-00000002", TryOnRemoteState.DONE),
            record("tryon-00000003", TryOnRemoteState.FAILED),
        )
        val result = TryOnCompletionLogic.newlyCompleted(
            unseenBefore = setOf("tryon-00000002"),
            records = records,
            unseenAfter = records.map { it.id }.toSet(),
            notifiedIds = emptySet(),
            hasLocalResult = { it == "tryon-00000001" },
        )
        assertEquals(listOf("tryon-00000001"), result.map { it.id })
        assertTrue(
            TryOnCompletionLogic.newlyCompleted(
                unseenBefore = emptySet(),
                records = emptyList(),
                unseenAfter = emptySet(),
                notifiedIds = emptySet(),
                hasLocalResult = { true },
            ).isEmpty(),
        )
    }
}
