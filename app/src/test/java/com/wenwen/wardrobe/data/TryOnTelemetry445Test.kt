package com.wenwen.wardrobe.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.wenwen.wardrobe.data.analytics.AnalyticsDatabase
import com.wenwen.wardrobe.data.analytics.AnalyticsEvent
import com.wenwen.wardrobe.data.analytics.AnalyticsEventEntity
import com.wenwen.wardrobe.data.analytics.AnalyticsEventName
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.data.analytics.AnalyticsPrefs
import com.wenwen.wardrobe.data.analytics.AnalyticsProps
import com.wenwen.wardrobe.data.analytics.TryOnTelemetryIds
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 试穿全链路埋点基础设施（Issue #445 PR1）：事件字典白名单、
 * 隐私红线、随机 task_id 映射、详细 7 天折叠日聚合 30 天。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnTelemetry445Test {

    private val context get() =
        ApplicationProvider.getApplicationContext<android.content.Context>()

    private lateinit var db: AnalyticsDatabase
    private var now = 1_700_000_000_000L
    private val taskId = UUID.randomUUID().toString()

    @Before fun setUp() {
        AnalyticsPrefs.setEnabled(context, false)
        db = Room.inMemoryDatabaseBuilder(context, AnalyticsDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() {
        db.close()
        AnalyticsPrefs.setEnabled(context, false)
    }

    private fun logger() = AnalyticsLogger(
        context = context,
        appVersionCode = 100350,
        clock = { now },
        databaseProvider = { db },
    )

    private fun validProps() = mapOf<String, Any?>(
        "task_id" to taskId,
        "attempt" to 1,
        "source" to "manual",
        "result_code" to "ok",
    )

    @Test fun tryOnEventsEncodeWithCommonFields() {
        val tryOnEvents = AnalyticsEventName.entries.filter {
            it.key.startsWith("tryon_") && it.key !in setOf(
                "tryon_requested", "tryon_completed", "tryon_failed",
            )
        }
        assertEquals(12, tryOnEvents.size)
        tryOnEvents.forEach { name ->
            assertNotNull(
                name.key,
                AnalyticsProps.encode(
                    name,
                    validProps() + mapOf(
                        "photo_count" to 4,
                        "byte_count" to 2_500_000L,
                        "trigger" to "click",
                        "cache_hit" to false,
                        "queued" to true,
                        "off_page" to false,
                        "model_config" to "default",
                    ),
                ),
            )
        }
    }

    @Test fun whitelistRejectsForbiddenAndUnknownFields() {
        // 隐私红线：图像、令牌、URL、单品名、提示词、业务 id。
        listOf(
            "image", "token", "url", "item_name", "prompt",
            "outfit_id", "record_id", "sha256",
        ).forEach { field ->
            assertNull(
                field,
                AnalyticsProps.encode(
                    AnalyticsEventName.TRYON_CLICK,
                    validProps() + (field to "x"),
                ),
            )
        }
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_CLICK,
                validProps() + ("whatever" to "x"),
            ),
        )
    }

    @Test fun requiredFieldsAndTaskIdShapeEnforced() {
        // 缺必填字段整事件丢弃。
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_ENQUEUED,
                validProps() - "task_id",
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_ENQUEUED,
                validProps() - "result_code",
            ),
        )
        // 业务 id 形不是 task_id，不许回退复用记录 id。
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_ENQUEUED,
                validProps() + ("task_id" to "tryon-ab12cd34"),
            ),
        )
        // attempt 从 1 起，source/result_code 只许登记枚举。
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_RETRY,
                validProps() + ("attempt" to 0),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_CLICK,
                validProps() + ("source" to "camera"),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_CLICK,
                validProps() + ("result_code" to "maybe"),
            ),
        )
        // 字节数有界，负数与超限拒绝。
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.TRYON_UPLOAD_DONE,
                validProps() + ("byte_count" to -1L),
            ),
        )
    }

    @Test fun taskIdMappingIsRandomStableAndNotRecordId() {
        val first = TryOnTelemetryIds.taskIdFor(context, "tryon-ab12cd34", now)
        val again = TryOnTelemetryIds.taskIdFor(context, "tryon-ab12cd34", now)
        val other = TryOnTelemetryIds.taskIdFor(context, "tryon-99887766", now)
        assertNotNull(first)
        assertEquals(first, again)
        assertNotEquals(first, other)
        assertNotEquals("tryon-ab12cd34", first)
        assertEquals(first, TryOnTelemetryIds.existingTaskId(context, "tryon-ab12cd34", now))
        assertNull(TryOnTelemetryIds.existingTaskId(context, "tryon-00000000", now))
        assertNull(TryOnTelemetryIds.taskIdFor(context, "", now))
        // 过 30 天保留期的映射不再返回，过期即删。
        val day = 24L * 60 * 60 * 1000
        assertNull(
            TryOnTelemetryIds.existingTaskId(
                context, "tryon-ab12cd34", now + 31 * day,
            ),
        )
    }

    @Test fun detailFoldsIntoDailyAggregateAfterSevenDays() = runBlocking {
        AnalyticsPrefs.setEnabled(context, true)
        val dao = db.analyticsDao()
        val day = 24L * 60 * 60 * 1000
        dao.insert(entity(now - 8 * day, durationMs = 1_000))
        dao.insert(entity(now - 8 * day, durationMs = 3_000))
        dao.insert(entity(now - 1 * day, durationMs = 500))
        logger().pruneOnColdStart()
        // 详细只剩 7 天内一条，过期两条折叠成日聚合。
        assertEquals(1, dao.count())
        val aggregates = dao.aggregates()
        assertEquals(1, aggregates.size)
        assertEquals(2L, aggregates[0].count)
        assertEquals(4_000L, aggregates[0].durationSumMs)
        assertEquals(2L, aggregates[0].durationCount)
        assertEquals("manual", aggregates[0].groupKey)
        // 聚合过 30 天删除。
        now += 31 * day
        logger().pruneOnColdStart()
        assertTrue(dao.aggregates().isEmpty())
    }

    @Test fun exportIncludesAggregatesAndClearRemovesBoth() = runBlocking {
        AnalyticsPrefs.setEnabled(context, true)
        val log = logger()
        log.log(
            AnalyticsEvent(
                AnalyticsEventName.TRYON_ENQUEUED, validProps(), 1_200,
            ),
        )
        delay(300)
        val exported = JSONObject(log.exportJson())
        assertEquals(2, exported.getInt("schema_version"))
        assertEquals(1, exported.getInt("count"))
        assertTrue(exported.has("daily_aggregates"))
        val props = exported.getJSONArray("events")
            .getJSONObject(0).getJSONObject("props")
        assertEquals(taskId, props.getString("task_id"))
        assertTrue(log.clear())
        assertEquals(0, db.analyticsDao().count())
        assertTrue(db.analyticsDao().aggregates().isEmpty())
    }

    @Test fun defaultOffStillWritesNothing() = runBlocking {
        logger().log(
            AnalyticsEvent(AnalyticsEventName.TRYON_CLICK, validProps()),
        )
        delay(200)
        assertEquals(0, db.analyticsDao().count())
    }

    private fun entity(tsMs: Long, durationMs: Long?) =
        AnalyticsEventEntity(
            tsMs = tsMs,
            sessionId = "session-test",
            eventName = AnalyticsEventName.TRYON_ENQUEUED.key,
            durationMs = durationMs,
            props = """{"source":"manual"}""",
            schemaVersion = AnalyticsLogger.SCHEMA_VERSION,
            appVersionCode = 100350,
        )
}
