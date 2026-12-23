package com.wenwen.wardrobe.data.analytics

import org.json.JSONObject

/**
 * 本地埋点事件（Issue #156 A1）：只记闭环关键动作的枚举、计数、
 * 时长与布尔，不记照片、名称、搜索词、单品或搭配 id、设备标识。
 * 纯本地不上报不接第三方 SDK，默认关，手动导出才离开设备。
 */
enum class AnalyticsEventName(val key: String) {
    SESSION_STARTED("session_started"),
    INTAKE_STARTED("intake_started"),
    INTAKE_COMPLETED("intake_completed"),
    INTAKE_FAILED("intake_failed"),
    RECOMMENDATION_SHOWN("recommendation_shown"),
    RECOMMENDATION_ACTION("recommendation_action"),
    OUTFIT_LOCK_TOGGLED("outfit_lock_toggled"),
    OUTFIT_ITEM_REPLACED("outfit_item_replaced"),
    TRYON_REQUESTED("tryon_requested"),
    TRYON_COMPLETED("tryon_completed"),
    TRYON_FAILED("tryon_failed"),
    WEAR_CONFIRMED("wear_confirmed"),
    FAVORITE_TOGGLED("favorite_toggled"),
    LIKE_TOGGLED("like_toggled"),
    SEARCH_FILTER_APPLIED("search_filter_applied"),
    ERROR_SHOWN("error_shown"),
    OPERATION_TIMEOUT("operation_timeout"),

    // 试穿全链路埋点（Issue #445）：App 侧真实信号事件。Worker、
    // 守望与生成侧事件只在 docs/TRYON-TELEMETRY.md 契约登记，
    // 未接线前不进运行时注册表，不假装已记录。
    TRYON_CLICK("tryon_click"),
    TRYON_UPLOAD_STARTED("tryon_upload_started"),
    TRYON_UPLOAD_DONE("tryon_upload_done"),
    TRYON_ENQUEUED("tryon_enqueued"),
    TRYON_DOWNLOAD_DONE("tryon_download_done"),
    TRYON_VISIBLE("tryon_visible"),
    TRYON_ACK("tryon_ack"),
    TRYON_RETRY("tryon_retry"),
    TRYON_CLEANUP("tryon_cleanup"),
    TRYON_CACHE("tryon_cache"),
    TRYON_NOTIFICATION_SHOWN("tryon_notification_shown"),
    TRYON_NOTIFICATION_CLICKED("tryon_notification_clicked"),
}

/** 事件属性白名单：每个事件只许登记的标量字段，自由文本一律拒绝。 */
object AnalyticsProps {

    private val allowed: Map<AnalyticsEventName, Set<String>> = mapOf(
        AnalyticsEventName.SESSION_STARTED to setOf("entry"),
        AnalyticsEventName.INTAKE_STARTED to setOf("source", "selected_count"),
        AnalyticsEventName.INTAKE_COMPLETED to setOf(
            "source", "saved_count", "needs_confirm_count",
        ),
        AnalyticsEventName.INTAKE_FAILED to setOf(
            "source", "failure_code", "stage",
        ),
        AnalyticsEventName.RECOMMENDATION_SHOWN to setOf(
            "shown_count", "is_demo", "missing_slot",
        ),
        AnalyticsEventName.RECOMMENDATION_ACTION to setOf(
            "action", "position_index", "shown_count",
        ),
        AnalyticsEventName.OUTFIT_LOCK_TOGGLED to setOf("slot", "locked"),
        AnalyticsEventName.OUTFIT_ITEM_REPLACED to setOf("slot", "trigger"),
        AnalyticsEventName.TRYON_REQUESTED to setOf("mode"),
        AnalyticsEventName.TRYON_COMPLETED to setOf("mode"),
        AnalyticsEventName.TRYON_FAILED to setOf("mode", "failure_code"),
        AnalyticsEventName.WEAR_CONFIRMED to setOf("source", "item_count"),
        AnalyticsEventName.FAVORITE_TOGGLED to setOf("target", "on"),
        AnalyticsEventName.LIKE_TOGGLED to setOf("target", "on"),
        AnalyticsEventName.SEARCH_FILTER_APPLIED to setOf(
            "has_query", "filter_count", "result_count_bucket",
        ),
        AnalyticsEventName.ERROR_SHOWN to setOf("screen", "error_code"),
        AnalyticsEventName.OPERATION_TIMEOUT to setOf("screen", "operation"),
        // 试穿事件公共字段 task_id/attempt/source/result_code，
        // 阶段附加张数/字节/触发/缓存命中/排队/离页/模型配置。
        AnalyticsEventName.TRYON_CLICK to tryOnFields(),
        AnalyticsEventName.TRYON_UPLOAD_STARTED to tryOnFields(),
        AnalyticsEventName.TRYON_UPLOAD_DONE to tryOnFields(),
        AnalyticsEventName.TRYON_ENQUEUED to tryOnFields(),
        AnalyticsEventName.TRYON_DOWNLOAD_DONE to tryOnFields(),
        AnalyticsEventName.TRYON_VISIBLE to tryOnFields(),
        AnalyticsEventName.TRYON_ACK to tryOnFields(),
        AnalyticsEventName.TRYON_RETRY to tryOnFields(),
        AnalyticsEventName.TRYON_CLEANUP to tryOnFields(),
        AnalyticsEventName.TRYON_CACHE to tryOnFields(),
        AnalyticsEventName.TRYON_NOTIFICATION_SHOWN to tryOnFields(),
        AnalyticsEventName.TRYON_NOTIFICATION_CLICKED to tryOnFields(),
    )

    private fun tryOnFields(): Set<String> = setOf(
        "task_id", "attempt", "source", "result_code", "failure_code",
        "photo_count", "byte_count", "trigger", "cache_hit", "queued",
        "off_page", "model_config",
    )

    /** #156 预留的旧试穿事件：无调用点，保留兼容不改语义。 */
    private val legacyTryOn = setOf(
        AnalyticsEventName.TRYON_REQUESTED,
        AnalyticsEventName.TRYON_COMPLETED,
        AnalyticsEventName.TRYON_FAILED,
    )

    /** 试穿事件必填字段：缺一整事件丢弃，不记半截链路。 */
    private val required: Map<AnalyticsEventName, Set<String>> =
        AnalyticsEventName.entries
            .filter { it.key.startsWith("tryon_") && it !in legacyTryOn }
            .associateWith {
                setOf("task_id", "attempt", "source", "result_code")
            }

    /**
     * 隐私红线字段（Issue #445）：图像、令牌、URL、单品名、提示词
     * 及业务标识出现即整事件丢弃。白名单外字段本来就拒绝，这里
     * 显式登记防未来扩白名单时顺手放行。
     */
    val forbiddenFields: Set<String> = setOf(
        "image", "image_url", "photo", "photo_url", "token",
        "access_token", "url", "item_name", "item_names", "prompt",
        "outfit_id", "item_id", "item_ids", "record_id", "device_id",
        "user_id", "name", "title", "note", "hash", "sha256",
    )

    /** 枚举型字段的允许值，数值与布尔字段不在此表。 */
    private val enumValues: Map<String, Set<String>> = mapOf(
        "entry" to setOf("launcher", "notification", "unknown"),
        "source" to setOf(
            "camera", "album", "batch", "burst", "muse_package", "worn_single",
            "today", "finalize", "tryon",
            // 试穿触发来源（Issue #445）：手动点击与投机提前生成。
            "manual", "speculative",
        ),
        "result_code" to setOf(
            "ok", "failed", "timeout", "cancelled", "rate_limited",
            "network", "server", "unknown",
        ),
        "model_config" to setOf("default", "unknown"),
        "failure_code" to setOf(
            "undecodable", "too_small", "io_failed", "timeout",
            "network", "server", "unknown",
        ),
        "stage" to setOf("import", "recognize", "confirm", "save"),
        "missing_slot" to setOf(
            "top", "bottom", "dress", "outerwear", "shoes", "accessory",
        ),
        "action" to setOf(
            "swipe_skip", "swipe_like", "reshuffle", "confirm_wear",
        ),
        "slot" to setOf(
            "top", "bottom", "dress", "outerwear", "shoes", "accessory",
        ),
        "trigger" to setOf(
            "manual", "random", "ai_fill",
            "click", "retry", "poll", "notification", "speculative",
            "cleanup", "cache", "watcher",
        ),
        "mode" to setOf("manual", "semi_auto"),
        "target" to setOf("outfit"),
        "result_count_bucket" to setOf("0", "1-9", "10+"),
        "screen" to setOf(
            "today", "wardrobe", "match", "settings", "intake",
            "pending", "detail", "edit", "tryon", "shuffle",
        ),
        "error_code" to setOf(
            "load_failed", "save_failed", "network", "timeout", "unknown",
        ),
        "operation" to setOf("load", "save", "recognize", "tryon"),
    )

    private val intFields = setOf(
        "selected_count", "saved_count", "needs_confirm_count",
        "shown_count", "position_index", "item_count", "filter_count",
        "photo_count",
    )

    /** 字节数可超 int 计数上限，单独有界校验。 */
    private val longFields = setOf("byte_count")

    private val boolFields = setOf(
        "is_demo", "locked", "on", "has_query",
        "cache_hit", "queued", "off_page",
    )

    /**
     * 试穿事件字段枚举收窄：source/trigger 与旧事件同名但值域不同，
     * 按事件校验，不让旧值域串进试穿链路（Issue #445）。
     */
    private val tryOnEnumValues: Map<String, Set<String>> = mapOf(
        "source" to setOf("manual", "speculative"),
        "trigger" to setOf(
            "click", "retry", "poll", "notification", "speculative",
            "cleanup", "cache", "watcher", "manual",
        ),
        "failure_code" to setOf(
            "undecodable", "too_small", "io_failed", "timeout",
            "network", "server", "unknown",
        ),
    )

    /** task_id 只许随机 UUID 形，业务 id 形一律拒绝。 */
    private val taskIdPattern = Regex(
        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}",
    )

    /**
     * 白名单校验并序列化：未知字段、自由文本、越界数值直接丢弃
     * 整个事件返回 null，不静默改写。
     */
    fun encode(
        name: AnalyticsEventName,
        props: Map<String, Any?>,
    ): String? {
        val fields = allowed[name] ?: return null
        if (props.keys.any { it in forbiddenFields }) return null
        if (props.keys.any { it !in fields }) return null
        val requiredFields = required[name].orEmpty()
        if (requiredFields.any { props[it] == null }) return null
        val json = JSONObject()
        for ((key, value) in props) {
            if (value == null) continue
            when {
                key in intFields -> {
                    val number = value as? Int ?: return null
                    if (number < 0 || number > 10_000) return null
                    json.put(key, number)
                }
                key in boolFields -> {
                    val flag = value as? Boolean ?: return null
                    json.put(key, flag)
                }
                key in longFields -> {
                    val number = (value as? Number)?.toLong() ?: return null
                    if (number < 0 || number > MAX_BYTE_COUNT) return null
                    json.put(key, number)
                }
                key == "task_id" -> {
                    val text = value as? String ?: return null
                    if (!taskIdPattern.matches(text)) return null
                    json.put(key, text)
                }
                key == "attempt" -> {
                    val number = value as? Int ?: return null
                    if (number < 1 || number > MAX_ATTEMPT) return null
                    json.put(key, number)
                }
                else -> {
                    val text = value as? String ?: return null
                    val allowedValues =
                        if (name in required && key in tryOnEnumValues) {
                            tryOnEnumValues[key].orEmpty()
                        } else {
                            enumValues[key].orEmpty()
                        }
                    if (text !in allowedValues) return null
                    json.put(key, text)
                }
            }
        }
        return json.toString()
    }

    private const val MAX_BYTE_COUNT = 100L * 1024 * 1024
    private const val MAX_ATTEMPT = 100
}

/** 一条待落表事件，通用字段与白名单 props。 */
data class AnalyticsEvent(
    val name: AnalyticsEventName,
    val props: Map<String, Any?> = emptyMap(),
    val durationMs: Long? = null,
)
