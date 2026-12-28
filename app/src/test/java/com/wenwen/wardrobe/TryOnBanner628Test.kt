package com.wenwen.wardrobe

import com.wenwen.wardrobe.data.tryon.SecretCipher
import com.wenwen.wardrobe.data.tryon.TryOnCompletionLogic
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnRemoteRecord
import com.wenwen.wardrobe.data.tryon.TryOnRemoteState
import com.wenwen.wardrobe.data.tryon.TryOnSemiAutoStore
import com.wenwen.wardrobe.ui.tryon.TryOnSemiAutoController
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #628：旧单未查看横幅误弹修复——横幅已展示落盘去重、
 * unseen 首次发现超 72 小时不弹只留红点、旧格式未知时间不弹、
 * 心动详情打开上身图按身份与结果哈希清标记。
 */
class TryOnBanner628Test {

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: String): String = plain
        override fun decrypt(cipherText: String): String = cipherText
    }

    private val now = 1_800_000_000_000L
    private val hour = 60L * 60L * 1000L

    private fun record(
        id: String,
        state: TryOnRemoteState = TryOnRemoteState.DONE,
        outfitId: String? = "outfit-1",
        resultSha256: String? = "hash-1",
    ) = TryOnRemoteRecord(
        id = id,
        state = state,
        outfitId = outfitId,
        resultSha256 = resultSha256,
        updatedAtMillis = now,
    )

    private fun candidate(
        records: List<TryOnRemoteRecord>,
        unseenAt: Map<String, Long>,
        bannerShown: Set<String> = emptySet(),
        hasResult: Boolean = true,
    ) = TryOnCompletionLogic.readyBannerCandidate(
        records = records,
        unseenAtMillis = unseenAt,
        bannerShownIds = bannerShown,
        nowMillis = now,
        hasLocalResult = { hasResult },
    )?.id

    @Test fun freshUnseenIsBannerCandidate() {
        assertEquals(
            "req-1",
            candidate(listOf(record("req-1")), mapOf("req-1" to now - hour)),
        )
        // 恰好 72 小时未超过窗口，仍弹；超过才不弹。
        assertEquals(
            "req-1",
            candidate(
                listOf(record("req-1")),
                mapOf("req-1" to now - TryOnCompletionLogic.BANNER_MAX_AGE_MILLIS),
            ),
        )
    }

    @Test fun staleUnseenKeepsDotButNoBanner() {
        assertNull(
            candidate(
                listOf(record("req-1")),
                mapOf(
                    "req-1" to now -
                        TryOnCompletionLogic.BANNER_MAX_AGE_MILLIS - 1L,
                ),
            ),
        )
        assertNull(
            candidate(listOf(record("req-1")), mapOf("req-1" to now - 73 * hour)),
        )
    }

    @Test fun legacyUnknownDiscoveryTimeNoBanner() {
        // 旧格式 id=1 读成发现时间未知 0：不弹横幅，红点仍在
        // （unseen 集合本身不清，见落盘用例）。
        assertNull(candidate(listOf(record("req-1")), mapOf("req-1" to 0L)))
    }

    @Test fun bannerShownExcludedAndOtherGatesHold() {
        assertNull(
            candidate(
                listOf(record("req-1")),
                mapOf("req-1" to now - hour),
                bannerShown = setOf("req-1"),
            ),
        )
        assertNull(
            candidate(
                listOf(record("req-1", TryOnRemoteState.QUEUED)),
                mapOf("req-1" to now - hour),
            ),
        )
        assertNull(
            candidate(
                listOf(record("req-1")),
                mapOf("req-1" to now - hour),
                hasResult = false,
            ),
        )
        assertNull(candidate(listOf(record("req-1")), emptyMap()))
        // 时钟回拨发现时间在未来：按刚发现处理，不吞新提示。
        assertEquals(
            "req-1",
            candidate(listOf(record("req-1")), mapOf("req-1" to now + hour)),
        )
    }

    @Test fun bannerShownAndUnseenTimePersistAcrossReopen() {
        val dir = Files.createTempDirectory("tryon-628-store").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            store.markDoneUnseen("req-1", now - 2 * hour)
            // 重复记未查看不刷新首次发现时刻，旧单不洗成新单。
            store.markDoneUnseen("req-1", now)
            assertTrue(store.markBannerShownDone("req-1"))
            assertFalse(store.markBannerShownDone("req-1"))
            assertFalse(store.markBannerShownDone(" "))

            // 杀进程重进：新实例读同一目录，去重与时间都在，
            // 红点（unseen）不因横幅展示被清。
            val reopened = TryOnSemiAutoStore(dir, FakeCipher())
            assertEquals(setOf("req-1"), reopened.loadBannerShownDoneIds())
            assertEquals(setOf("req-1"), reopened.loadUnseenDoneIds())
            assertEquals(
                mapOf("req-1" to now - 2 * hour),
                reopened.loadUnseenDoneAtMillis(),
            )
            assertNull(
                candidate(
                    listOf(record("req-1")),
                    reopened.loadUnseenDoneAtMillis(),
                    bannerShown = reopened.loadBannerShownDoneIds(),
                ),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun legacyUnseenFileReadsAsUnknownAndSeenPreservesOthers() {
        val dir = Files.createTempDirectory("tryon-628-legacy").toFile()
        try {
            val storeDir = File(dir, TryOnSemiAutoStore.DIR).apply { mkdirs() }
            File(storeDir, "unseen-done.properties")
                .writeText("req-old=1\nreq-new=${now - hour}\n")
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            assertEquals(setOf("req-old", "req-new"), store.loadUnseenDoneIds())
            assertEquals(
                mapOf("req-old" to 0L, "req-new" to now - hour),
                store.loadUnseenDoneAtMillis(),
            )
            // 清一条不洗掉另一条的发现时刻，未知时间仍未知。
            store.markDoneSeen("req-new")
            assertEquals(
                mapOf("req-old" to 0L),
                TryOnSemiAutoStore(dir, FakeCipher()).loadUnseenDoneAtMillis(),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun viewElsewhereClearsOnlyMatchingIdentityAndHash() {
        val dir = Files.createTempDirectory("tryon-628-view").toFile()
        try {
            val store = TryOnSemiAutoStore(dir, FakeCipher())
            val controller = TryOnSemiAutoController(
                store = store,
                queueStore = TryOnQueueStore(dir),
            )
            store.upsertRecord(record("req-1"))
            store.upsertRecord(record("req-2", resultSha256 = "hash-2"))
            store.upsertRecord(
                record("req-3", outfitId = "outfit-2", resultSha256 = "hash-1"),
            )
            listOf("req-1", "req-2", "req-3").forEach {
                store.markDoneUnseen(it, now - hour)
            }
            // 打开 outfit-1 的 hash-1 上身图：只清 req-1；
            // 同套新单 req-2（图还没挂上）与别套 req-3 不清。
            assertEquals(
                listOf("req-1"),
                controller.markDoneSeenForViewedOutfit("outfit-1", "hash-1"),
            )
            assertEquals(setOf("req-2", "req-3"), store.loadUnseenDoneIds())
            // 封面回退单品图（哈希对不上任何结果）不清。
            assertTrue(
                controller.markDoneSeenForViewedOutfit("outfit-1", "item-photo")
                    .isEmpty(),
            )
            assertTrue(
                controller.markDoneSeenForViewedOutfit("outfit-1", null)
                    .isEmpty(),
            )
            assertEquals(setOf("req-2", "req-3"), store.loadUnseenDoneIds())
        } finally {
            dir.deleteRecursively()
        }
    }
}
