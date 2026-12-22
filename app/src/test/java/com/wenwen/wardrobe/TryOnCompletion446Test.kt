package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #446：完成通知判定（新完成才弹、取消失败不弹、未落库不弹、
 * 重复只弹一次）、权限索取时机、监听窗口与退避、去重落盘。
 */
class TryOnCompletion446Test {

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

    @Test fun notificationIdsStableAndDistinctPerRecord() {
        assertEquals(
            TryOnCompletionLogic.notificationId("req-1"),
            TryOnCompletionLogic.notificationId("req-1"),
        )
        assertTrue(
            TryOnCompletionLogic.notificationId("req-1") !=
                TryOnCompletionLogic.notificationId("req-2"),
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
}
