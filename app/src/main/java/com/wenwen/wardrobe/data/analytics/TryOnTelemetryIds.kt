package com.wenwen.wardrobe.data.analytics

import android.content.Context
import java.util.UUID

/**
 * 试穿埋点关联 ID（Issue #445）：每条试穿记录在本机映射一个随机
 * UUID 作为 task_id，只用于同一任务事件串联。不得复用远端记录
 * id、单品或搭配 id，也不得由业务 id 哈希派生；映射表只存本机
 * 埋点偏好文件（已排除系统备份），永不导出。拿不到映射时调用方
 * 应放弃该条任务级事件，不拿业务 id 代替。
 */
object TryOnTelemetryIds {
    private const val KEY_PREFIX = "tryon_task_map_"
    private const val MAX_ENTRIES = 500
    const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000

    /** 取或生成记录的 task_id；记录 id 只作本机映射键，不落日志。 */
    fun taskIdFor(
        context: Context,
        recordId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        if (recordId.isBlank()) return null
        val prefs = context.getSharedPreferences(
            AnalyticsPrefs.PREFS_NAME, Context.MODE_PRIVATE,
        )
        val key = KEY_PREFIX + recordId
        prefs.getString(key, null)?.let { stored ->
            val parts = stored.split("|")
            if (parts.size == 2) return parts[0]
        }
        val taskId = UUID.randomUUID().toString()
        val editor = prefs.edit()
        editor.putString(key, "$taskId|$nowMillis")
        // 顺手清过期映射并封顶，映射表不无限长。
        val entries = prefs.all.entries
            .filter { it.key.startsWith(KEY_PREFIX) }
            .mapNotNull { entry ->
                val ts = (entry.value as? String)
                    ?.substringAfterLast("|")?.toLongOrNull()
                if (ts == null) null else entry.key to ts
            }
            .sortedBy { it.second }
        entries.forEach { (entryKey, ts) ->
            if (nowMillis - ts > RETENTION_MS) editor.remove(entryKey)
        }
        val alive = entries.filter { nowMillis - it.second <= RETENTION_MS }
        if (alive.size >= MAX_ENTRIES) {
            alive.take(alive.size - MAX_ENTRIES + 1)
                .forEach { editor.remove(it.first) }
        }
        editor.apply()
        return taskId
    }

    /**
     * 已有且未过 30 天保留期的映射才返回，不为已清理的旧记录
     * 新造关联；过期映射顺手删除（Issue #445）。
     */
    fun existingTaskId(
        context: Context,
        recordId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        if (recordId.isBlank()) return null
        val prefs = context.getSharedPreferences(
            AnalyticsPrefs.PREFS_NAME, Context.MODE_PRIVATE,
        )
        val key = KEY_PREFIX + recordId
        val stored = prefs.getString(key, null) ?: return null
        val parts = stored.split("|")
        val ts = parts.getOrNull(1)?.toLongOrNull()
        if (parts.size != 2 || ts == null ||
            nowMillis - ts > RETENTION_MS
        ) {
            prefs.edit().remove(key).apply()
            return null
        }
        return parts[0].takeIf { it.isNotBlank() }
    }
}
