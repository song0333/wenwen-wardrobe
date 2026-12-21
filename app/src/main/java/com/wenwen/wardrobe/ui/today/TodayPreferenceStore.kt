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

/**
 * 一次滑动喜好记录的可撤销凭据（Issue #232）：只反转这次操作
 * 实际造成的变化，不恢复整表快照覆盖期间的其他写入。
 * delta 是名义增量（同向重复滑为 0，反向覆盖为 ±2），
 * itemDeltas 是每件单品钳制后的实际增量：分数已到 ±5 上限时
 * 实际增量小于名义值，撤销只减实际增量，不把饱和分改错。
 * wasLiked/wasSkipped 是滑动前这套的记录方向。
 */
data class TodayPreferenceUndo(
    val outfitKey: String,
    val itemIds: List<String>,
    val liked: Boolean,
    val delta: Int,
    val itemDeltas: Map<String, Int> = emptyMap(),
    val wasLiked: Boolean,
    val wasSkipped: Boolean,
)

/** 滑动记录前捕获撤销凭据，口径与 [applyTodayPreference] 一致。 */
fun captureTodayPreferenceUndo(
    state: TodayPreferenceState,
    outfit: TodayOutfit,
    liked: Boolean,
): TodayPreferenceUndo {
    val key = todayOutfitKey(outfit)
    val wasLiked = key in state.likedOutfitKeys
    val wasSkipped = key in state.skippedOutfitKeys
    val delta = when {
        liked && wasLiked -> 0
        !liked && wasSkipped -> 0
        liked && wasSkipped -> 2
        !liked && wasLiked -> -2
        liked -> 1
        else -> -1
    }
    val itemDeltas = outfit.items.map { it.id }.filter { it.isNotBlank() }
        .distinct().associateWith { id ->
            val beforeScore = state.itemScores[id] ?: 0
            (beforeScore + delta).coerceIn(-5, 5) - beforeScore
        }
    return TodayPreferenceUndo(
        outfitKey = key,
        itemIds = outfit.items.map { it.id }.filter { it.isNotBlank() },
        liked = liked,
        delta = delta,
        itemDeltas = itemDeltas,
        wasLiked = wasLiked,
        wasSkipped = wasSkipped,
    )
}

/**
 * 反转一次滑动喜好记录：套级方向恢复滑动前，单品分只减回
 * 钳制后的实际增量。期间其他套的写入原样保留。
 */
fun undoTodayPreference(
    state: TodayPreferenceState,
    undo: TodayPreferenceUndo,
): TodayPreferenceState {
    if (undo.delta == 0) return state
    val scores = state.itemScores.toMutableMap()
    undo.itemIds.distinct().forEach { id ->
        val actual = undo.itemDeltas[id] ?: undo.delta
        scores[id] = ((scores[id] ?: 0) - actual).coerceIn(-5, 5)
    }
    return state.copy(
        likedOutfitKeys = if (undo.wasLiked) {
            state.likedOutfitKeys + undo.outfitKey
        } else {
            state.likedOutfitKeys - undo.outfitKey
        },
        skippedOutfitKeys = if (undo.wasSkipped) {
            state.skippedOutfitKeys + undo.outfitKey
        } else {
            state.skippedOutfitKeys - undo.outfitKey
        },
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
    private const val KEY_SWIPE_HINT_SHOWN = "swipe-hint-shown-count"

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
        save(context, next)
        return next
    }

    /** 撤销一次滑动喜好记录并持久化（Issue #232），只反转这次操作。 */
    fun undo(context: Context, undo: TodayPreferenceUndo): TodayPreferenceState {
        val next = undoTodayPreference(load(context), undo)
        save(context, next)
        return next
    }

    /** 滑动提示已曝光次数（Issue #363）：前 3 次显示，之后淡出。 */
    fun loadSwipeHintShownCount(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SWIPE_HINT_SHOWN, 0)
            .coerceAtLeast(0)

    /** 记录一次滑动提示曝光，只增不减，上限钳到 3 防无限增长。 */
    fun recordSwipeHintShown(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = (prefs.getInt(KEY_SWIPE_HINT_SHOWN, 0) + 1).coerceAtMost(3)
        prefs.edit().putInt(KEY_SWIPE_HINT_SHOWN, next).apply()
    }

    private fun save(context: Context, state: TodayPreferenceState) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_LIKED_KEYS, state.likedOutfitKeys)
            .putStringSet(KEY_SKIPPED_KEYS, state.skippedOutfitKeys)
            .putStringSet(KEY_ITEM_SCORES, encodeTodayItemScores(state.itemScores))
            .apply()
    }
}
