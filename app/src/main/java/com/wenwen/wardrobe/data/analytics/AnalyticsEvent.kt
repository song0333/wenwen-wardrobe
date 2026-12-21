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
    )

    /** 枚举型字段的允许值，数值与布尔字段不在此表。 */
    private val enumValues: Map<String, Set<String>> = mapOf(
        "entry" to setOf("launcher", "notification", "unknown"),
        "source" to setOf(
            "camera", "album", "batch", "burst", "muse_package", "worn_single",
            "today", "finalize", "tryon",
        ),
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
        "trigger" to setOf("manual", "random", "ai_fill"),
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
    )

    private val boolFields = setOf("is_demo", "locked", "on", "has_query")

    /**
     * 白名单校验并序列化：未知字段、自由文本、越界数值直接丢弃
     * 整个事件返回 null，不静默改写。
     */
    fun encode(
        name: AnalyticsEventName,
        props: Map<String, Any?>,
    ): String? {
        val fields = allowed[name] ?: return null
        if (props.keys.any { it !in fields }) return null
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
                else -> {
                    val text = value as? String ?: return null
                    if (text !in enumValues[key].orEmpty()) return null
                    json.put(key, text)
                }
            }
        }
        return json.toString()
    }
}

/** 一条待落表事件，通用字段与白名单 props。 */
data class AnalyticsEvent(
    val name: AnalyticsEventName,
    val props: Map<String, Any?> = emptyMap(),
    val durationMs: Long? = null,
)
