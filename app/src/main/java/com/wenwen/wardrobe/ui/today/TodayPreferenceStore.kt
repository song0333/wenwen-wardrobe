package com.wenwen.wardrobe.ui.today

import android.content.Context

/**
 * 今日左右滑喜好信号（Issue #137）：右滑喜欢、左滑跳过，
 * 按套记录喜欢/跳过，并给套内每件单品记喜好分（喜欢加一、跳过减一，
 * 钳制在 -5 到 5）。信号只在本机偏好里持久化，重启后仍在，
 * 宿主在下一次构造推荐请求时把单品喜好分喂给推荐排序，
 * 不在界面展示分数。清空全部数据时由 BackupService 同步清掉。
 */
data class TodayPreferenceState(
    val likedOutfitKeys: Set<String> = emptySet(),
    val skippedOutfitKeys: Set<String> = emptySet(),
    val itemScores: Map<String, Int> = emptyMap(),
)

/** 一套搭配的稳定键：单品 id 排序拼接，顺序不影响判重。 */
fun todayOutfitKey(outfit: TodayOutfit): String =
    outfit.items.map { it.id }.sorted().joinToString(",")

/**
 * 把一次滑动并入喜好状态（纯逻辑方便单测）：
 * 喜欢与跳过互斥，后滑覆盖先滑。同一套重复同向滑动不重复计分；
 * 反向滑动先撤销旧方向再计新方向（净变化两分），
 * 单品分始终与套级记录方向一致，并钳制在 -5 到 5。
 */
fun applyTodayPreference(
    state: TodayPreferenceState,
    outfit: TodayOutfit,
    liked: Boolean,
): TodayPreferenceState {
    val key = todayOutfitKey(outfit)
    val wasLiked = key in state.likedOutfitKeys
    val wasSkipped = key in state.skippedOutfitKeys
    if ((liked && wasLiked) || (!liked && wasSkipped)) return state
    val delta = when {
        liked && wasSkipped -> 2
        !liked && wasLiked -> -2
        liked -> 1
        else -> -1
    }
    val scores = state.itemScores.toMutableMap()
    outfit.items.forEach { item ->
        if (item.id.isNotBlank()) {
            scores[item.id] = ((scores[item.id] ?: 0) + delta).coerceIn(-5, 5)
        }
    }
    return state.copy(
        likedOutfitKeys = if (liked) state.likedOutfitKeys + key else state.likedOutfitKeys - key,
        skippedOutfitKeys = if (liked) state.skippedOutfitKeys - key else state.skippedOutfitKeys + key,
        itemScores = scores.filterValues { it != 0 },
    )
}

/** 单品喜好分编码成偏好字符串集合，形如「单品id:分数」。 */
fun encodeTodayItemScores(scores: Map<String, Int>): Set<String> =
    scores.entries
        .filter { it.key.isNotBlank() && it.value != 0 }
        .map { "${it.key}:${it.value}" }
        .toSet()

/** 解码单品喜好分，坏行跳过不崩。 */
fun decodeTodayItemScores(encoded: Set<String>): Map<String, Int> =
    encoded.mapNotNull { line ->
        val id = line.substringBeforeLast(':')
        val score = line.substringAfterLast(':').toIntOrNull()
        if (id.isBlank() || score == null || score == 0) {
            null
        } else {
            id to score.coerceIn(-5, 5)
        }
    }.toMap()

object TodayPreferenceStore {
    const val PREFS_NAME = "today-preference"
    private const val KEY_LIKED_KEYS = "liked-outfit-keys"
    private const val KEY_SKIPPED_KEYS = "skipped-outfit-keys"
    private const val KEY_ITEM_SCORES = "item-scores"

    fun load(context: Context): TodayPreferenceState {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return TodayPreferenceState(
            likedOutfitKeys = prefs.getStringSet(KEY_LIKED_KEYS, emptySet())?.toSet()
                ?: emptySet(),
            skippedOutfitKeys = prefs.getStringSet(KEY_SKIPPED_KEYS, emptySet())?.toSet()
                ?: emptySet(),
            itemScores = decodeTodayItemScores(
                prefs.getStringSet(KEY_ITEM_SCORES, emptySet())?.toSet() ?: emptySet(),
            ),
        )
    }

    /** 记录一次滑动并持久化，返回合并后的状态。 */
    fun record(context: Context, outfit: TodayOutfit, liked: Boolean): TodayPreferenceState {
        val next = applyTodayPreference(load(context), outfit, liked)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_LIKED_KEYS, next.likedOutfitKeys)
            .putStringSet(KEY_SKIPPED_KEYS, next.skippedOutfitKeys)
            .putStringSet(KEY_ITEM_SCORES, encodeTodayItemScores(next.itemScores))
            .apply()
        return next
    }
}
