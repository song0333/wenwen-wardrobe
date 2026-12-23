package com.wenwen.wardrobe.data.analytics

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地埋点存储（Issue #156 A1）：独立 Room 库与核心衣橱库物理
 * 分开，埋点可丢弃，损坏或迁移失败不波及核心数据。默认关，
 * 关着零写入不建库不生成会话号。详细日志保留 7 天，过期折叠
 * 成日聚合保留 30 天（Issue #445），详细上限 5000 条。
 * 不上报、不接第三方 SDK，手动导出才离开设备。
 */
@Entity(
    tableName = "analytics_events",
    indices = [Index("ts_ms"), Index("session_id")],
)
data class AnalyticsEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @androidx.room.ColumnInfo(name = "ts_ms") val tsMs: Long,
    @androidx.room.ColumnInfo(name = "session_id") val sessionId: String,
    @androidx.room.ColumnInfo(name = "event_name") val eventName: String,
    @androidx.room.ColumnInfo(name = "duration_ms") val durationMs: Long?,
    val props: String,
    @androidx.room.ColumnInfo(name = "schema_version") val schemaVersion: Int,
    @androidx.room.ColumnInfo(name = "app_version_code") val appVersionCode: Int,
)

/**
 * 日聚合（Issue #445）：详细事件过 7 天后按 UTC 日、事件名与
 * 来源分组折叠，只留计数与时长和/计数，不留 task_id 等明细。
 * 聚合不能还原任务级链路与分位数，报表口径见
 * docs/TRYON-TELEMETRY.md。保留 30 天。
 */
@Entity(
    tableName = "analytics_daily_aggregates",
    primaryKeys = ["day_utc", "event_name", "group_key"],
)
data class AnalyticsDailyAggregateEntity(
    @androidx.room.ColumnInfo(name = "day_utc") val dayUtc: String,
    @androidx.room.ColumnInfo(name = "event_name") val eventName: String,
    @androidx.room.ColumnInfo(name = "group_key") val groupKey: String,
    val count: Long,
    @androidx.room.ColumnInfo(name = "duration_sum_ms")
    val durationSumMs: Long,
    @androidx.room.ColumnInfo(name = "duration_count")
    val durationCount: Long,
)

@Dao
interface AnalyticsDao {
    @Insert
    suspend fun insert(event: AnalyticsEventEntity)

    @Query("SELECT COUNT(*) FROM analytics_events")
    suspend fun count(): Int

    @Query("SELECT * FROM analytics_events ORDER BY ts_ms ASC, id ASC")
    suspend fun all(): List<AnalyticsEventEntity>

    @Query("SELECT * FROM analytics_events WHERE ts_ms < :cutoffMs")
    suspend fun olderThan(cutoffMs: Long): List<AnalyticsEventEntity>

    @Query(
        "SELECT * FROM analytics_events " +
            "ORDER BY ts_ms ASC, id ASC LIMIT :count",
    )
    suspend fun oldest(count: Int): List<AnalyticsEventEntity>

    @Query("DELETE FROM analytics_events WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query(
        "DELETE FROM analytics_events WHERE id IN " +
            "(SELECT id FROM analytics_events ORDER BY ts_ms ASC, id ASC LIMIT :count)",
    )
    suspend fun deleteOldest(count: Int)

    @Query("DELETE FROM analytics_events")
    suspend fun clear()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertAggregate(aggregate: AnalyticsDailyAggregateEntity)

    @Query("SELECT * FROM analytics_daily_aggregates ORDER BY day_utc ASC")
    suspend fun aggregates(): List<AnalyticsDailyAggregateEntity>

    @Query(
        "DELETE FROM analytics_daily_aggregates WHERE day_utc < :cutoffDay",
    )
    suspend fun deleteAggregatesOlderThan(cutoffDay: String)

    @Query("DELETE FROM analytics_daily_aggregates")
    suspend fun clearAggregates()
}

@Database(
    entities = [
        AnalyticsEventEntity::class,
        AnalyticsDailyAggregateEntity::class,
    ],
    version = AnalyticsDatabase.VERSION,
    exportSchema = false,
)
abstract class AnalyticsDatabase : RoomDatabase() {
    abstract fun analyticsDao(): AnalyticsDao

    companion object {
        const val VERSION = 2
        const val NAME = "wenwen-analytics.db"

        /** v1 到 v2 只加日聚合表，保留已有详细事件（Issue #445）。 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS " +
                        "`analytics_daily_aggregates` (" +
                        "`day_utc` TEXT NOT NULL, " +
                        "`event_name` TEXT NOT NULL, " +
                        "`group_key` TEXT NOT NULL, " +
                        "`count` INTEGER NOT NULL, " +
                        "`duration_sum_ms` INTEGER NOT NULL, " +
                        "`duration_count` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`day_utc`, `event_name`, `group_key`))",
                )
            }
        }
    }
}

/** 埋点开关偏好，默认关，独立文件便于系统备份排除。 */
object AnalyticsPrefs {
    const val PREFS_NAME = "wenwen-analytics"
    private const val KEY_ENABLED = "analytics_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}

/**
 * 埋点日志器：开关关直接返回不建库；开启后异步串行写入，
 * 写失败静默丢弃永不阻塞业务。导出与清除同锁串行。
 */
open class AnalyticsLogger(
    private val context: Context,
    private val appVersionCode: Int,
    private val clock: () -> Long = System::currentTimeMillis,
    private val databaseProvider: () -> AnalyticsDatabase = {
        Room.databaseBuilder(
            context.applicationContext,
            AnalyticsDatabase::class.java,
            AnalyticsDatabase.NAME,
        ).addMigrations(AnalyticsDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigration(dropAllTables = true).build()
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var database: AnalyticsDatabase? = null
    private var sessionId: String? = null

    private fun db(): AnalyticsDatabase =
        database ?: databaseProvider().also { database = it }

    /** 记录一条事件。关闭、白名单不过、写失败都静默丢弃。 */
    open fun log(event: AnalyticsEvent) {
        if (!AnalyticsPrefs.isEnabled(context)) return
        val propsJson = AnalyticsProps.encode(event.name, event.props) ?: return
        val duration = event.durationMs?.takeIf { it in 0..MAX_DURATION_MS }
        scope.launch {
            runCatching {
                mutex.withLock {
                    val session = sessionId
                        ?: UUID.randomUUID().toString().also { sessionId = it }
                    val dao = db().analyticsDao()
                    dao.insert(
                        AnalyticsEventEntity(
                            tsMs = clock(),
                            sessionId = session,
                            eventName = event.name.key,
                            durationMs = duration,
                            props = propsJson,
                            schemaVersion = SCHEMA_VERSION,
                            appVersionCode = appVersionCode,
                        ),
                    )
                    pruneLocked(dao)
                }
            }
        }
    }

    /** 冷启动清理过期与超量，开关关时不建库直接返回。 */
    suspend fun pruneOnColdStart() {
        if (!AnalyticsPrefs.isEnabled(context)) return
        runCatching {
            mutex.withLock { pruneLocked(db().analyticsDao()) }
        }
    }

    /**
     * 过期清理（Issue #445）：详细事件过 7 天先折叠成日聚合再删，
     * 超量最旧事件同样折叠不静默丢；日聚合过 30 天删。折叠只
     * 保留计数与时长和，不留 task_id。
     */
    private suspend fun pruneLocked(dao: AnalyticsDao) {
        // 折叠与删除同事务：聚合写成但明细没删、或明细删了聚合
        // 没写成，都不许发生（Issue #445）。
        db().withTransaction { pruneInTransaction(dao) }
    }

    private suspend fun pruneInTransaction(dao: AnalyticsDao) {
        val now = clock()
        foldAndDelete(dao, dao.olderThan(now - DETAIL_RETENTION_MS))
        val count = dao.count()
        if (count > MAX_EVENTS) {
            foldAndDelete(dao, dao.oldest(count - MAX_EVENTS))
        }
        dao.deleteAggregatesOlderThan(
            utcDay(now - AGGREGATE_RETENTION_MS),
        )
    }

    private suspend fun foldAndDelete(
        dao: AnalyticsDao,
        events: List<AnalyticsEventEntity>,
    ) {
        if (events.isEmpty()) return
        val existing = dao.aggregates().associateBy {
            Triple(it.dayUtc, it.eventName, it.groupKey)
        }.toMutableMap()
        events.groupBy { event ->
            Triple(
                utcDay(event.tsMs),
                event.eventName,
                groupKeyOf(event.props),
            )
        }.forEach { (key, group) ->
            val previous = existing[key]
            val merged = AnalyticsDailyAggregateEntity(
                dayUtc = key.first,
                eventName = key.second,
                groupKey = key.third,
                count = (previous?.count ?: 0L) + group.size,
                durationSumMs = (previous?.durationSumMs ?: 0L) +
                    group.sumOf { it.durationMs ?: 0L },
                durationCount = (previous?.durationCount ?: 0L) +
                    group.count { it.durationMs != null },
            )
            dao.upsertAggregate(merged)
            existing[key] = merged
        }
        dao.deleteByIds(events.map { it.id })
    }

    private fun groupKeyOf(propsJson: String): String = runCatching {
        JSONObject(propsJson).optString("source").ifBlank { "all" }
    }.getOrDefault("all")

    private fun utcDay(tsMs: Long): String =
        java.time.Instant.ofEpochMilli(tsMs)
            .atZone(java.time.ZoneOffset.UTC)
            .toLocalDate().toString()

    suspend fun count(): Int {
        if (!AnalyticsPrefs.isEnabled(context) && database == null) return 0
        return runCatching {
            mutex.withLock { db().analyticsDao().count() }
        }.getOrDefault(0)
    }

    /** 导出 JSON：元信息加事件数组，手动分享才离开设备。 */
    suspend fun exportJson(): String {
        // 从未开启过不建库，导出空清单；存在性检查在锁内，
        // 与异步写入串行，不漏排队中的事件。
        // 明细与聚合在同一把锁内读同一快照，导出期间写入与清理
        // 不串进半截结果（Issue #445）。
        val (events, aggregates) = runCatching {
            mutex.withLock {
                if (database == null &&
                    !context.getDatabasePath(AnalyticsDatabase.NAME).exists()
                ) {
                    emptyList<AnalyticsEventEntity>() to
                        emptyList<AnalyticsDailyAggregateEntity>()
                } else {
                    val dao = db().analyticsDao()
                    dao.all() to dao.aggregates()
                }
            }
        }.getOrDefault(
            emptyList<AnalyticsEventEntity>() to
                emptyList<AnalyticsDailyAggregateEntity>(),
        )
        val array = JSONArray()
        events.forEach { event ->
            array.put(
                JSONObject()
                    .put("ts_ms", event.tsMs)
                    .put("session_id", event.sessionId)
                    .put("event_name", event.eventName)
                    .put("duration_ms", event.durationMs ?: JSONObject.NULL)
                    .put("props", JSONObject(event.props)),
            )
        }
        val aggregateArray = JSONArray()
        aggregates.forEach { aggregate ->
            aggregateArray.put(
                JSONObject()
                    .put("day_utc", aggregate.dayUtc)
                    .put("event_name", aggregate.eventName)
                    .put("group_key", aggregate.groupKey)
                    .put("count", aggregate.count)
                    .put("duration_sum_ms", aggregate.durationSumMs)
                    .put("duration_count", aggregate.durationCount),
            )
        }
        return JSONObject()
            .put("exported_at_ms", clock())
            .put("app_version_code", appVersionCode)
            .put("schema_version", SCHEMA_VERSION)
            .put("count", events.size)
            .put("events", array)
            .put("daily_aggregates", aggregateArray)
            .put(
                "tryon_report",
                TryOnTelemetryReports.build(
                    events.map { event ->
                        TryOnTelemetrySample(
                            eventName = event.eventName,
                            tsMs = event.tsMs,
                            props = runCatching {
                                val json = JSONObject(event.props)
                                json.keys().asSequence().associateWith {
                                    json.opt(it)
                                }
                            }.getOrDefault(emptyMap()),
                        )
                    },
                ).toJson(),
            )
            .toString(2)
    }

    /** 清除全部事件，开关状态不变。从未开启过不建库。成功返回 true。 */
    suspend fun clear(): Boolean = runCatching {
        mutex.withLock {
            if (database != null ||
                context.getDatabasePath(AnalyticsDatabase.NAME).exists()
            ) {
                db().analyticsDao().clear()
                db().analyticsDao().clearAggregates()
            }
            sessionId = null
        }
        true
    }.getOrDefault(false)

    companion object {
        const val SCHEMA_VERSION = 2
        const val MAX_EVENTS = 5_000
        /** 详细日志保留 7 天（Issue #445）。 */
        const val DETAIL_RETENTION_MS = 7L * 24 * 60 * 60 * 1000
        /** 日聚合保留 30 天（Issue #445）。 */
        const val AGGREGATE_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        @Deprecated("改用 DETAIL_RETENTION_MS 与 AGGREGATE_RETENTION_MS")
        const val RETENTION_MS = DETAIL_RETENTION_MS
        private const val MAX_DURATION_MS = 24L * 60 * 60 * 1000
    }
}
