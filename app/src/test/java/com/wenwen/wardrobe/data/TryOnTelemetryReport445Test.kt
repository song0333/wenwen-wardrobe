package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.analytics.AnalyticsDatabase
import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.data.analytics.AnalyticsPrefs
import com.wenwen.wardrobe.data.analytics.AnalyticsTryOnTelemetrySink
import com.wenwen.wardrobe.data.analytics.TryOnTelemetryReports
import com.wenwen.wardrobe.data.analytics.TryOnTelemetrySample
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 试穿埋点报表与接线（Issue #445 PR2）：合成单全链路 task_id
 * 串联、P50/P95 分组与样本不足、缓存/通知/离页单列、记录失败
 * 不影响主路径、导出附报表且未同意不导出由设置页确认把关。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnTelemetryReport445Test {

    private val context get() =
        ApplicationProvider.getApplicationContext<android.content.Context>()

    private lateinit var db: AnalyticsDatabase
    private var now = 1_700_000_000_000L

    @Before fun setUp() {
        AnalyticsPrefs.setEnabled(context, false)
        db = Room.inMemoryDatabaseBuilder(context, AnalyticsDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() {
        db.close()
        AnalyticsPrefs.setEnabled(context, false)
    }

    private fun sample(
        name: String,
        ts: Long,
        taskId: String,
        extra: Map<String, Any?> = emptyMap(),
    ) = TryOnTelemetrySample(
        name, ts,
        mapOf(
            "task_id" to taskId,
            "attempt" to 1,
            "source" to "manual",
            "result_code" to "ok",
        ) + extra,
    )

    private fun fullChain(taskId: String, base: Long, cacheHit: Boolean) =
        listOf(
            sample("tryon_click", base, taskId),
            sample("tryon_upload_started", base + 100, taskId),
            sample(
                "tryon_cache", base + 200, taskId,
                mapOf("cache_hit" to cacheHit),
            ),
            sample("tryon_upload_done", base + 1_100, taskId),
            sample(
                "tryon_enqueued", base + 1_200, taskId,
                mapOf("queued" to true, "cache_hit" to cacheHit),
            ),
            sample("tryon_download_done", base + 61_200, taskId),
            sample(
                "tryon_notification_shown", base + 62_200, taskId,
                mapOf("off_page" to true),
            ),
            sample(
                "tryon_notification_clicked", base + 72_200, taskId,
                mapOf("off_page" to true),
            ),
            sample(
                "tryon_visible", base + 73_200, taskId,
                mapOf("off_page" to true),
            ),
            sample("tryon_ack", base + 74_200, taskId),
        )

    @Test fun syntheticChainReportAnswersFourQuestions() {
        val hit = UUID.randomUUID().toString()
        val miss = UUID.randomUUID().toString()
        val report = TryOnTelemetryReports.build(
            fullChain(hit, 0, cacheHit = true) +
                fullChain(miss, 1_000_000, cacheHit = false),
        )
        assertEquals(2, report.taskCount)
        assertEquals(0, report.failedTaskCount)
        // 端到端可见 72000ms，上传 1000ms，通知到可见 11000ms。
        val endToEnd = report.endToEndVisible.values
        assertEquals(2, endToEnd.size)
        endToEnd.forEach {
            assertEquals(72_000L, it.p50Ms)
            assertNull(it.p95Ms)
            assertEquals(false, it.p95SampleSufficient)
            assertEquals(1, it.sampleCount)
        }
        assertEquals(
            1_000L, report.upload.values.first().p50Ms,
        )
        assertEquals(
            11_000L,
            report.notificationToVisible.values.first().p50Ms,
        )
        // 发现/排队/生成未接线，unavailable 不冒充 0。
        assertTrue("watcher_discovery" in report.unavailableMetrics)
        assertTrue("generation" in report.unavailableMetrics)
        // 缓存命中率与估算节省单列。
        assertEquals(2, report.cacheLookupCount)
        assertEquals(1, report.cacheHitCount)
        assertEquals(0.5, report.cacheHitRate!!, 0.001)
        assertEquals(0L, report.cacheEstimatedSavingMs)
        // 通知点击率与离页可见占比单列。
        assertEquals(1.0, report.notificationClickRate!!, 0.001)
        assertEquals(1.0, report.offPageVisibleRate!!, 0.001)
    }

    @Test fun p95NeedsOneHundredSamplesPerGroup() {
        val samples = (1..100).flatMap { index ->
            val taskId = UUID.randomUUID().toString()
            listOf(
                sample("tryon_enqueued", 0, taskId),
                sample("tryon_visible", index * 1_000L, taskId),
            )
        }
        val report = TryOnTelemetryReports.build(samples)
        val stats = report.endToEndVisible.values.single()
        assertEquals(100, stats.sampleCount)
        assertEquals(50_000L, stats.p50Ms)
        assertEquals(95_000L, stats.p95Ms)
        assertTrue(stats.p95SampleSufficient)
        // 99 单时 P95 不定版，明示样本数。
        val fewer = TryOnTelemetryReports.build(samples.dropLast(2))
        val fewerStats = fewer.endToEndVisible.values.single()
        assertEquals(99, fewerStats.sampleCount)
        assertNull(fewerStats.p95Ms)
    }

    @Test fun duplicatesFailuresAndMissingStagesCounted() {
        val taskId = UUID.randomUUID().toString()
        val failed = UUID.randomUUID().toString()
        val report = TryOnTelemetryReports.build(
            listOf(
                sample("tryon_enqueued", 0, taskId),
                sample("tryon_notification_shown", 1_000, taskId),
                sample("tryon_notification_clicked", 2_000, taskId),
                sample("tryon_notification_clicked", 3_000, taskId),
                sample("tryon_visible", 4_000, taskId),
                sample("tryon_visible", 9_000, taskId),
                sample("tryon_enqueued", 0, failed),
                sample(
                    "tryon_upload_done", 1_000, failed,
                    mapOf("result_code" to "network"),
                ),
            ),
        )
        // 重复 visible 只取首次，重复 click 去重计数。
        assertEquals(
            4_000L, report.endToEndVisible.values.single().p50Ms,
        )
        assertEquals(1, report.duplicateNotificationClicks)
        assertEquals(1, report.failedTaskCount)
        // network/rate_limited 等非 ok 结果码同样计失败，逐阶段
        // 缺失单列（Issue #445 终审修复）。
        assertEquals(1, report.missingStageCounts["tryon_visible"])
    }

    @Test fun sinkRecordsThroughMappingAndExportHasReport() = runBlocking {
        AnalyticsPrefs.setEnabled(context, true)
        val logger = AnalyticsLogger(
            context = context,
            appVersionCode = 100350,
            clock = { now },
            databaseProvider = { db },
        )
        val sink = AnalyticsTryOnTelemetrySink(context, logger)
        sink.record(
            AnalyticsEventName.TRYON_ENQUEUED, "tryon-ab12cd34", 1,
            trigger = "click", queued = true,
        )
        now += 60_000
        sink.record(
            AnalyticsEventName.TRYON_VISIBLE, "tryon-ab12cd34", 1,
            trigger = "poll", offPage = false,
        )
        delay(400)
        val exported = JSONObject(logger.exportJson())
        assertEquals(2, exported.getInt("count"))
        val report = exported.getJSONObject("tryon_report")
        assertEquals(1, report.getInt("task_count"))
        // 导出不含业务记录 id，只含随机 task_id。
        assertTrue(!exported.toString().contains("tryon-ab12cd34"))
    }

    @Test fun sinkFailureNeverThrows() {
        AnalyticsPrefs.setEnabled(context, true)
        val broken = AnalyticsLogger(
            context = context,
            appVersionCode = 100350,
            clock = { now },
            databaseProvider = { error("db broken") },
        )
        val sink = AnalyticsTryOnTelemetrySink(context, broken)
        // 记录失败静默，不影响生成与通知主路径。
        sink.record(
            AnalyticsEventName.TRYON_CLICK, "tryon-ab12cd34", 1,
        )
        sink.record(AnalyticsEventName.TRYON_CLICK, "", 1)
    }

    @Test fun defaultOffSinkWritesNothing() = runBlocking {
        val logger = AnalyticsLogger(
            context = context,
            appVersionCode = 100350,
            clock = { now },
            databaseProvider = { db },
        )
        AnalyticsTryOnTelemetrySink(context, logger).record(
            AnalyticsEventName.TRYON_CLICK, "tryon-ab12cd34", 1,
        )
        delay(200)
        assertEquals(0, db.analyticsDao().count())
    }
}
