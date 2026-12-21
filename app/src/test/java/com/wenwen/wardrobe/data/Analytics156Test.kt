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
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 本地埋点 A1（Issue #156）：默认关零写入、白名单拒绝自由文本、
 * 保留期清理、导出格式、系统备份排除规则。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Analytics156Test {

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

    private fun logger() = AnalyticsLogger(
        context = context,
        appVersionCode = 100350,
        clock = { now },
        databaseProvider = { db },
    )

    @Test fun defaultOffWritesNothing() = runBlocking {
        assertFalse(AnalyticsPrefs.isEnabled(context))
        val logger = logger()
        logger.log(AnalyticsEvent(AnalyticsEventName.SESSION_STARTED))
        delay(200)
        assertEquals(0, db.analyticsDao().count())
        assertEquals(0, logger.count())
    }

    @Test fun whitelistRejectsFreeTextAndUnknownFields() {
        assertNotNull(
            AnalyticsProps.encode(
                AnalyticsEventName.WEAR_CONFIRMED,
                mapOf("source" to "today", "item_count" to 3),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.WEAR_CONFIRMED,
                mapOf("source" to "today", "item_name" to "羊绒大衣"),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.SEARCH_FILTER_APPLIED,
                mapOf("has_query" to true, "query" to "大衣"),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.INTAKE_STARTED,
                mapOf("source" to "随便写"),
            ),
        )
        assertNull(
            AnalyticsProps.encode(
                AnalyticsEventName.INTAKE_STARTED,
                mapOf("selected_count" to -1),
            ),
        )
    }

    @Test fun enabledLogsAndExports() = runBlocking {
        AnalyticsPrefs.setEnabled(context, true)
        val logger = logger()
        logger.log(
            AnalyticsEvent(
                AnalyticsEventName.WEAR_CONFIRMED,
                mapOf("source" to "today", "item_count" to 4),
                durationMs = 1200,
            ),
        )
        repeat(50) {
            if (db.analyticsDao().count() == 1) return@repeat
            delay(100)
        }
        assertEquals(1, db.analyticsDao().count())
        val exported = JSONObject(logger.exportJson())
        assertEquals(1, exported.getInt("count"))
        val event = exported.getJSONArray("events").getJSONObject(0)
        assertEquals("wear_confirmed", event.getString("event_name"))
        assertEquals(
            4,
            event.getJSONObject("props").getInt("item_count"),
        )
        logger.clear()
        assertEquals(0, db.analyticsDao().count())
        assertTrue(AnalyticsPrefs.isEnabled(context))
    }

    @Test fun retentionPrunesOldAndOverflow() = runBlocking {
        AnalyticsPrefs.setEnabled(context, true)
        val dao = db.analyticsDao()
        val day = 24L * 60 * 60 * 1000
        dao.insert(entity(now - 31 * day))
        dao.insert(entity(now - 1 * day))
        logger().pruneOnColdStart()
        assertEquals(1, dao.count())
        // 超量：灌满上限再多一条，冷启动清理删最旧。
        repeat(AnalyticsLogger.MAX_EVENTS) { dao.insert(entity(now)) }
        logger().pruneOnColdStart()
        assertEquals(AnalyticsLogger.MAX_EVENTS, dao.count())
    }

    @Test fun backupRulesExcludeAnalytics() {
        val backup = File("src/main/res/xml/backup_rules.xml").readText()
        val extraction =
            File("src/main/res/xml/data_extraction_rules.xml").readText()
        listOf(backup, extraction).forEach { rules ->
            assertTrue(rules.contains("wenwen-analytics.db"))
            assertTrue(rules.contains("wenwen-analytics.xml"))
        }
    }

    private fun entity(tsMs: Long) = AnalyticsEventEntity(
        tsMs = tsMs,
        sessionId = "session-test",
        eventName = AnalyticsEventName.SESSION_STARTED.key,
        durationMs = null,
        props = "{}",
        schemaVersion = AnalyticsLogger.SCHEMA_VERSION,
        appVersionCode = 100350,
    )

    /** A2 接线事件白名单（Issue #156）：录入与收藏喜欢字段可编码。 */
    @Test fun wiringEventsEncode() {
        assertNotNull(
            AnalyticsProps.encode(
                AnalyticsEventName.INTAKE_STARTED,
                mapOf("source" to "worn_single", "selected_count" to 1),
            ),
        )
        assertNotNull(
            AnalyticsProps.encode(
                AnalyticsEventName.INTAKE_FAILED,
                mapOf(
                    "source" to "camera",
                    "failure_code" to "undecodable",
                    "stage" to "import",
                ),
            ),
        )
        assertNotNull(
            AnalyticsProps.encode(
                AnalyticsEventName.FAVORITE_TOGGLED,
                mapOf("target" to "outfit", "on" to true),
            ),
        )
        assertNotNull(
            AnalyticsProps.encode(
                AnalyticsEventName.SESSION_STARTED,
                mapOf("entry" to "launcher"),
            ),
        )
    }
}
