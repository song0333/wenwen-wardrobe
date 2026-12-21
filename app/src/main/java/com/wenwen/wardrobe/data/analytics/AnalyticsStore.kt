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
 * 关着零写入不建库不生成会话号。保留 30 天且上限 5000 条。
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

@Dao
interface AnalyticsDao {
    @Insert
    suspend fun insert(event: AnalyticsEventEntity)

    @Query("SELECT COUNT(*) FROM analytics_events")
    suspend fun count(): Int

    @Query("SELECT * FROM analytics_events ORDER BY ts_ms ASC, id ASC")
    suspend fun all(): List<AnalyticsEventEntity>

    @Query("DELETE FROM analytics_events WHERE ts_ms < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query(
        "DELETE FROM analytics_events WHERE id IN " +
            "(SELECT id FROM analytics_events ORDER BY ts_ms ASC, id ASC LIMIT :count)",
    )
    suspend fun deleteOldest(count: Int)

    @Query("DELETE FROM analytics_events")
    suspend fun clear()
}

@Database(
    entities = [AnalyticsEventEntity::class],
    version = AnalyticsDatabase.VERSION,
    exportSchema = false,
)
abstract class AnalyticsDatabase : RoomDatabase() {
    abstract fun analyticsDao(): AnalyticsDao

    companion object {
        const val VERSION = 1
        const val NAME = "wenwen-analytics.db"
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
class AnalyticsLogger(
    private val context: Context,
    private val appVersionCode: Int,
    private val clock: () -> Long = System::currentTimeMillis,
    private val databaseProvider: () -> AnalyticsDatabase = {
        Room.databaseBuilder(
            context.applicationContext,
            AnalyticsDatabase::class.java,
            AnalyticsDatabase.NAME,
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var database: AnalyticsDatabase? = null
    private var sessionId: String? = null

    private fun db(): AnalyticsDatabase =
        database ?: databaseProvider().also { database = it }

    /** 记录一条事件。关闭、白名单不过、写失败都静默丢弃。 */
    fun log(event: AnalyticsEvent) {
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

    private suspend fun pruneLocked(dao: AnalyticsDao) {
        dao.deleteOlderThan(clock() - RETENTION_MS)
        val count = dao.count()
        if (count > MAX_EVENTS) dao.deleteOldest(count - MAX_EVENTS)
    }

    suspend fun count(): Int {
        if (!AnalyticsPrefs.isEnabled(context) && database == null) return 0
        return runCatching {
            mutex.withLock { db().analyticsDao().count() }
        }.getOrDefault(0)
    }

    /** 导出 JSON：元信息加事件数组，手动分享才离开设备。 */
    suspend fun exportJson(): String {
        // 从未开启过不建库，导出空清单。
        if (database == null &&
            !context.getDatabasePath(AnalyticsDatabase.NAME).exists()
        ) {
            return JSONObject()
                .put("exported_at_ms", clock())
                .put("app_version_code", appVersionCode)
                .put("schema_version", SCHEMA_VERSION)
                .put("count", 0)
                .put("events", JSONArray())
                .toString(2)
        }
        val events = runCatching {
            mutex.withLock { db().analyticsDao().all() }
        }.getOrDefault(emptyList())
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
        return JSONObject()
            .put("exported_at_ms", clock())
            .put("app_version_code", appVersionCode)
            .put("schema_version", SCHEMA_VERSION)
            .put("count", events.size)
            .put("events", array)
            .toString(2)
    }

    /** 清除全部事件，开关状态不变。从未开启过不建库。 */
    suspend fun clear() {
        if (database == null &&
            !context.getDatabasePath(AnalyticsDatabase.NAME).exists()
        ) {
            return
        }
        runCatching {
            mutex.withLock {
                db().analyticsDao().clear()
                sessionId = null
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val MAX_EVENTS = 5_000
        const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        private const val MAX_DURATION_MS = 24L * 60 * 60 * 1000
    }
}
