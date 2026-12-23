package com.wenwen.wardrobe.data.analytics

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 试穿埋点接线与报表（Issue #445 PR2）。口径见
 * docs/TRYON-TELEMETRY.md：埋点不阻塞主路径，记录失败静默丢弃；
 * 未接线的 Worker/守望/生成阶段报表显示 unavailable 不显示 0。
 */

/** 控制器与宿主的埋点出口：只传记录 id，task_id 映射在本层完成。 */
interface TryOnTelemetrySink {
    fun record(
        name: AnalyticsEventName,
        recordId: String,
        attempt: Int,
        resultCode: String = "ok",
        source: String = "manual",
        trigger: String? = null,
        photoCount: Int? = null,
        byteCount: Long? = null,
        cacheHit: Boolean? = null,
        queued: Boolean? = null,
        offPage: Boolean? = null,
        failureCode: String? = null,
        durationMs: Long? = null,
    )

    companion object {
        val NONE: TryOnTelemetrySink = object : TryOnTelemetrySink {
            override fun record(
                name: AnalyticsEventName,
                recordId: String,
                attempt: Int,
                resultCode: String,
                source: String,
                trigger: String?,
                photoCount: Int?,
                byteCount: Long?,
                cacheHit: Boolean?,
                queued: Boolean?,
                offPage: Boolean?,
                failureCode: String?,
                durationMs: Long?,
            ) = Unit
        }
    }
}

/**
 * 真实现：recordId 在本机映射成随机 task_id 后走 #156 analytics
 * （默认关零写入、异步、失败静默）。映射或记录任何异常都吞掉，
 * 永不影响生成与通知。演示会话由宿主不注入。
 */
class AnalyticsTryOnTelemetrySink(
    private val context: Context,
    private val logger: AnalyticsLogger,
) : TryOnTelemetrySink {
    override fun record(
        name: AnalyticsEventName,
        recordId: String,
        attempt: Int,
        resultCode: String,
        source: String,
        trigger: String?,
        photoCount: Int?,
        byteCount: Long?,
        cacheHit: Boolean?,
        queued: Boolean?,
        offPage: Boolean?,
        failureCode: String?,
        durationMs: Long?,
    ) {
        runCatching {
            val taskId = TryOnTelemetryIds.taskIdFor(context, recordId)
                ?: return
            val props = mutableMapOf<String, Any?>(
                "task_id" to taskId,
                "attempt" to attempt.coerceIn(1, 100),
                "source" to source,
                "result_code" to resultCode,
                "model_config" to "default",
            )
            trigger?.let { props["trigger"] = it }
            photoCount?.let { props["photo_count"] = it }
            byteCount?.let { props["byte_count"] = it }
            cacheHit?.let { props["cache_hit"] = it }
            queued?.let { props["queued"] = it }
            offPage?.let { props["off_page"] = it }
            failureCode?.let { props["failure_code"] = it }
            logger.log(AnalyticsEvent(name, props, durationMs))
        }
    }
}

/** 一条已落表事件的报表输入。 */
data class TryOnTelemetrySample(
    val eventName: String,
    val tsMs: Long,
    val props: Map<String, Any?>,
)

/** 单指标单分组统计：样本不足 100 时 p95 为 null 并明示样本数。 */
data class TryOnMetricStats(
    val sampleCount: Int,
    val p50Ms: Long?,
    val p95Ms: Long?,
    val p95SampleSufficient: Boolean,
)

data class TryOnTelemetryReport(
    val taskCount: Int,
    val failedTaskCount: Int,
    val missingStageTaskCount: Int,
    /** 逐阶段缺失 task 数：已入队但该阶段无成功事件。 */
    val missingStageCounts: Map<String, Int> = emptyMap(),
    /** 端到端可见耗时 enqueued 到 visible，按 source/cache/queued 分组。 */
    val endToEndVisible: Map<String, TryOnMetricStats>,
    val upload: Map<String, TryOnMetricStats>,
    val downloadToVisible: Map<String, TryOnMetricStats>,
    val notificationToVisible: Map<String, TryOnMetricStats>,
    val visibleToAck: Map<String, TryOnMetricStats>,
    /** 未接线阶段固定 unavailable，不冒充 0。 */
    val unavailableMetrics: List<String>,
    val cacheLookupCount: Int,
    val cacheHitCount: Int,
    val cacheHitRate: Double?,
    /** 命中与未命中端到端中位差，估算节省非因果证明。 */
    val cacheEstimatedSavingMs: Long?,
    val notificationShownTasks: Int,
    val notificationClickedTasks: Int,
    val notificationClickRate: Double?,
    val duplicateNotificationClicks: Int,
    val offPageVisibleTasks: Int,
    val visibleTasks: Int,
    val offPageVisibleRate: Double?,
) {
    fun toJson(): JSONObject {
        fun statsJson(stats: Map<String, TryOnMetricStats>): JSONObject {
            val obj = JSONObject()
            stats.forEach { (group, value) ->
                obj.put(
                    group,
                    JSONObject()
                        .put("sample_count", value.sampleCount)
                        .put("p50_ms", value.p50Ms ?: JSONObject.NULL)
                        .put("p95_ms", value.p95Ms ?: JSONObject.NULL)
                        .put(
                            "p95_sample_sufficient",
                            value.p95SampleSufficient,
                        ),
                )
            }
            return obj
        }
        return JSONObject()
            .put("task_count", taskCount)
            .put("failed_task_count", failedTaskCount)
            .put("missing_stage_task_count", missingStageTaskCount)
            .put(
                "missing_stage_counts",
                JSONObject(missingStageCounts),
            )
            .put("end_to_end_visible", statsJson(endToEndVisible))
            .put("upload", statsJson(upload))
            .put("download_to_visible", statsJson(downloadToVisible))
            .put(
                "notification_to_visible",
                statsJson(notificationToVisible),
            )
            .put("visible_to_ack", statsJson(visibleToAck))
            .put(
                "unavailable_metrics",
                JSONArray(unavailableMetrics),
            )
            .put("cache_lookup_count", cacheLookupCount)
            .put("cache_hit_count", cacheHitCount)
            .put("cache_hit_rate", cacheHitRate ?: JSONObject.NULL)
            .put(
                "cache_estimated_saving_ms",
                cacheEstimatedSavingMs ?: JSONObject.NULL,
            )
            .put("notification_shown_tasks", notificationShownTasks)
            .put("notification_clicked_tasks", notificationClickedTasks)
            .put(
                "notification_click_rate",
                notificationClickRate ?: JSONObject.NULL,
            )
            .put(
                "duplicate_notification_clicks",
                duplicateNotificationClicks,
            )
            .put("off_page_visible_tasks", offPageVisibleTasks)
            .put("visible_tasks", visibleTasks)
            .put(
                "off_page_visible_rate",
                offPageVisibleRate ?: JSONObject.NULL,
            )
    }
}

/**
 * 纯函数报表：按 task_id 串联，阶段只取第一次有效成功，重复刷新
 * 不污染计数；失败任务单独计数不从分母消失；分位数 nearest-rank，
 * 每指标每分组满 100 单才定 P95。
 */
object TryOnTelemetryReports {
    const val P95_MIN_SAMPLES = 100

    val UNAVAILABLE_METRICS = listOf(
        "watcher_discovery", "queue_wait", "generation",
    )

    fun build(samples: List<TryOnTelemetrySample>): TryOnTelemetryReport {
        val tryOn = samples.filter { it.eventName.startsWith("tryon_") }
        val byTask = tryOn.groupBy {
            it.props["task_id"] as? String
        }.filterKeys { !it.isNullOrBlank() }
        val tasks = byTask.values.map { events ->
            events.sortedBy { it.tsMs }
        }

        fun firstOk(
            events: List<TryOnTelemetrySample>,
            name: String,
        ): TryOnTelemetrySample? = events.firstOrNull {
            it.eventName == name && it.props["result_code"] == "ok"
        }

        fun groupKey(events: List<TryOnTelemetrySample>): String {
            val source = events.firstOrNull {
                it.props["source"] is String
            }?.props?.get("source") as? String ?: "unknown"
            val cache = firstOk(events, "tryon_cache")
                ?.props?.get("cache_hit") as? Boolean
            val queued = events.firstOrNull {
                it.props["queued"] is Boolean
            }?.props?.get("queued") as? Boolean
            return "source=$source" +
                "|cache=${cache?.let { if (it) "hit" else "miss" } ?: "unknown"}" +
                "|queued=${queued?.toString() ?: "unknown"}"
        }

        fun metric(
            from: String,
            to: String,
        ): Map<String, TryOnMetricStats> {
            val grouped = mutableMapOf<String, MutableList<Long>>()
            tasks.forEach { events ->
                val start = firstOk(events, from) ?: return@forEach
                val end = firstOk(events, to) ?: return@forEach
                val delta = end.tsMs - start.tsMs
                if (delta < 0) return@forEach
                grouped.getOrPut(groupKey(events)) { mutableListOf() }
                    .add(delta)
            }
            return grouped.mapValues { (_, values) -> stats(values) }
        }

        val cacheEvents = tasks.mapNotNull { firstOk(it, "tryon_cache") }
        val cacheHits = cacheEvents.count {
            it.props["cache_hit"] == true
        }
        // 缓存节省只在同维度内比较（source 加张数，trigger 与
        // model_config 当前恒定）：每维度中位差按较小样本数加权，
        // 无同维度对照时 unavailable 不硬算（Issue #445）。
        val byDimension = mutableMapOf<
            String, Pair<MutableList<Long>, MutableList<Long>>,
        >()
        tasks.forEach { events ->
            val cache = firstOk(events, "tryon_cache") ?: return@forEach
            val start = firstOk(events, "tryon_enqueued")
                ?: return@forEach
            val end = firstOk(events, "tryon_visible") ?: return@forEach
            val delta = end.tsMs - start.tsMs
            if (delta < 0) return@forEach
            val source = cache.props["source"] as? String ?: "unknown"
            val photoCount = (cache.props["photo_count"] as? Number)
                ?.toInt() ?: -1
            val pair = byDimension.getOrPut("$source|$photoCount") {
                mutableListOf<Long>() to mutableListOf()
            }
            if (cache.props["cache_hit"] == true) {
                pair.first.add(delta)
            } else {
                pair.second.add(delta)
            }
        }
        var weightedDiff = 0L
        var weightTotal = 0L
        byDimension.values.forEach { (hit, miss) ->
            if (hit.isEmpty() || miss.isEmpty()) return@forEach
            val weight = minOf(hit.size, miss.size).toLong()
            weightedDiff +=
                (percentile(miss, 50) - percentile(hit, 50)) * weight
            weightTotal += weight
        }
        val saving = if (weightTotal > 0) {
            weightedDiff / weightTotal
        } else {
            null
        }

        val shownTasks = tasks.count {
            firstOk(it, "tryon_notification_shown") != null
        }
        val clickedTasks = tasks.count { events ->
            firstOk(events, "tryon_notification_shown") != null &&
                firstOk(events, "tryon_notification_clicked") != null
        }
        val duplicateClicks = tasks.sumOf { events ->
            val clicks = events.count {
                it.eventName == "tryon_notification_clicked" &&
                    it.props["result_code"] == "ok"
            }
            (clicks - 1).coerceAtLeast(0)
        }
        val visibleTasks = tasks.count {
            firstOk(it, "tryon_visible") != null
        }
        val offPageVisible = tasks.count { events ->
            firstOk(events, "tryon_visible")
                ?.props?.get("off_page") == true
        }
        fun isFailure(events: List<TryOnTelemetrySample>): Boolean =
            events.any {
                val code = it.props["result_code"] as? String
                code != null && code != "ok" && code != "cancelled"
            }
        val failedTasks = tasks.count { events ->
            isFailure(events) &&
                firstOk(events, "tryon_visible") == null
        }
        val missingStage = tasks.count { events ->
            firstOk(events, "tryon_enqueued") != null &&
                firstOk(events, "tryon_visible") == null &&
                !isFailure(events)
        }
        // 逐阶段缺失：upload 以 click 为分母，其余以 enqueued 为
        // 分母；notification_shown 只对离页完成任务有期望，不把
        // 页内完成算缺失（Issue #445 终审）。
        val missingStageCounts = mapOf(
            "tryon_upload_done" to tasks.count { events ->
                firstOk(events, "tryon_click") != null &&
                    firstOk(events, "tryon_upload_done") == null &&
                    !isFailure(events)
            },
            "tryon_download_done" to tasks.count { events ->
                firstOk(events, "tryon_enqueued") != null &&
                    firstOk(events, "tryon_download_done") == null &&
                    !isFailure(events)
            },
            "tryon_visible" to tasks.count { events ->
                firstOk(events, "tryon_enqueued") != null &&
                    firstOk(events, "tryon_visible") == null &&
                    !isFailure(events)
            },
            "tryon_ack" to tasks.count { events ->
                firstOk(events, "tryon_download_done") != null &&
                    firstOk(events, "tryon_ack") == null
            },
            "tryon_notification_shown" to tasks.count { events ->
                firstOk(events, "tryon_visible")
                    ?.props?.get("off_page") == true &&
                    firstOk(events, "tryon_notification_shown") == null
            },
        )

        return TryOnTelemetryReport(
            taskCount = tasks.size,
            failedTaskCount = failedTasks,
            missingStageTaskCount = missingStage,
            missingStageCounts = missingStageCounts,
            endToEndVisible = metric("tryon_enqueued", "tryon_visible"),
            upload = metric("tryon_upload_started", "tryon_upload_done"),
            downloadToVisible = metric(
                "tryon_download_done", "tryon_visible",
            ),
            notificationToVisible = metric(
                "tryon_notification_shown", "tryon_visible",
            ),
            visibleToAck = metric("tryon_visible", "tryon_ack"),
            unavailableMetrics = UNAVAILABLE_METRICS,
            cacheLookupCount = cacheEvents.size,
            cacheHitCount = cacheHits,
            cacheHitRate = if (cacheEvents.isEmpty()) {
                null
            } else {
                cacheHits.toDouble() / cacheEvents.size
            },
            cacheEstimatedSavingMs = saving,
            notificationShownTasks = shownTasks,
            notificationClickedTasks = clickedTasks,
            notificationClickRate = if (shownTasks == 0) {
                null
            } else {
                clickedTasks.toDouble() / shownTasks
            },
            duplicateNotificationClicks = duplicateClicks,
            offPageVisibleTasks = offPageVisible,
            visibleTasks = visibleTasks,
            offPageVisibleRate = if (visibleTasks == 0) {
                null
            } else {
                offPageVisible.toDouble() / visibleTasks
            },
        )
    }

    fun stats(values: List<Long>): TryOnMetricStats {
        if (values.isEmpty()) {
            return TryOnMetricStats(0, null, null, false)
        }
        val sufficient = values.size >= P95_MIN_SAMPLES
        return TryOnMetricStats(
            sampleCount = values.size,
            p50Ms = percentile(values, 50),
            p95Ms = if (sufficient) percentile(values, 95) else null,
            p95SampleSufficient = sufficient,
        )
    }

    /** nearest-rank 分位数。 */
    fun percentile(values: List<Long>, percent: Int): Long {
        val sorted = values.sorted()
        val rank = kotlin.math.ceil(percent / 100.0 * sorted.size)
            .toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }
}
