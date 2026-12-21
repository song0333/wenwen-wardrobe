package com.wenwen.wardrobe.domain.rules

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.WearRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 推荐降级规则。依据 docs/SPECS-DRAFT.md AI 接口一：
 * 推荐 8 秒超时降级本地规则；候选先过滤已删除；穿了记录只作后台信号参与排序，不展示数字；
 * 理由只许一句话最长 30 字；输出单品必须在候选内，校验不过整套丢弃。
 * 真 AI 和模拟实现都在批次 4 B4 接入，这里只定领域形状和降级行为，
 * 不出现服务商和模型名。
 */
/**
 * 推荐来源（Issue #341）：AI、缓存、本地规则可判定，
 * 界面在理由行末尾带一句来源标签，不展示分数次数。
 */
enum class RecommendationSourceKind(val label: String) {
    AI("AI 推荐"),
    CACHE("沿用上次推荐"),
    LOCAL_RULE("按衣橱规则推荐"),
}

/**
 * 穿了记录的后台信号：由穿着记录汇总，只喂推荐排序，不在界面展示。
 * count 是穿过次数，lastWornEpochDay 是最近一次穿着日。
 */
data class WearSignal(val count: Int = 0, val lastWornEpochDay: Long? = null)

/**
 * 把穿着仓储读出的记录聚合成后台信号，构造推荐请求时传入
 * [RecommendationRequest.wearSignals]，也供搭配补全排序共用同一口径。
 * 已删除记录不算；wornDate 本身就是 epochDay。信号只喂排序，不展示数字。
 */
fun wearSignalsOf(records: List<WearRecord>): Map<String, WearSignal> =
    records.filter { it.deletedAt == null }
        .groupBy { it.itemId }
        .mapValues { (_, itemRecords) ->
            WearSignal(
                count = itemRecords.size,
                lastWornEpochDay = itemRecords.maxOf { it.wornDate },
            )
        }

/**
 * 后台信号排序口径，推荐请求和搭配补全共用：穿得少排前面，
 * 其次久未穿。没穿过的单品信号缺省为零次、从未穿过，排最前。
 * 调用方再接自己的稳定次序（id 或候选池顺序）。
 */
fun <T> wearSignalComparator(
    wearSignals: Map<String, WearSignal>,
    idOf: (T) -> String,
): Comparator<T> =
    compareBy<T> { wearSignals[idOf(it)]?.count ?: 0 }
        .thenBy { wearSignals[idOf(it)]?.lastWornEpochDay ?: Long.MIN_VALUE }

data class RecommendationRequest(
    val candidateItems: List<WardrobeItem>,
    val lockedItemIds: List<String> = emptyList(),
    val excludedOutfitKeys: Set<String> = emptySet(),
    val count: Int = 1,
    val season: Season? = null,
    val wearSignals: Map<String, WearSignal> = emptyMap(),
    /**
     * 今日左右滑收集的单品喜好分（Issue #137）：右滑喜欢加分、
     * 左滑跳过减分，只喂排序不在界面展示。缺省零分。
     */
    val preferenceScores: Map<String, Int> = emptyMap(),
    /**
     * 禁推单品（Issue #341）：朋友暂不参与推荐的单品 id，
     * 预筛先排除。锁定件若在禁推集合里不凑套、不替换锁定件。
     */
    val excludedItemIds: Set<String> = emptySet(),
)

data class RecommendedOutfit(
    val itemIds: List<String>,
    val reason: String,
    val source: RecommendationSourceKind,
) {
    /** 排除和去重用的稳定键，单品顺序不影响。 */
    val key: String get() = itemIds.sorted().joinToString(",")

    /** 页面一句理由带来源标签（Issue #341），总长不超理由上限。 */
    val reasonWithSource: String
        get() {
            val suffix = " · ${source.label}"
            val base = reason.removeSuffix("。")
            return if (base.length + suffix.length <=
                WardrobeValidation.MAX_AI_REASON_LENGTH
            ) {
                base + suffix
            } else {
                base.take(
                    (WardrobeValidation.MAX_AI_REASON_LENGTH - suffix.length)
                        .coerceAtLeast(0),
                ) + suffix
            }
        }
}

object LocalRuleRecommender {
    const val REASON = "按季节和最近穿着凑的一套"

    /**
     * 本地规则凑套：只用未删除单品，锁定单品保留，
     * 其余部位按季节匹配、穿得少、久未穿、候选池顺序确定性挑选。
     * 候选池顺序是调用方给的优先级（演示池首件即设计初始套），
     * 与搭配补全的池顺序口径一致。外套、包或配饰有就补一件，
     * 包与配饰只取一件。凑不齐上装或连衣裙时返回空，不硬凑。
     * count 套之间轮换未锁定部位。
     */
    fun recommend(request: RecommendationRequest): List<RecommendedOutfit> {
        if (request.count <= 0) return emptyList()
        val eligible = EligibilityRules.eligibleItems(
            request.candidateItems,
            OutfitSurface.RECOMMENDATION,
            request.excludedItemIds,
        )
        val byId = eligible.associateBy { it.id }
        val locked = request.lockedItemIds.mapNotNull { byId[it] }
        if (locked.size != request.lockedItemIds.size) return emptyList()

        val results = mutableListOf<RecommendedOutfit>()
        val seen = request.excludedOutfitKeys.toMutableSet()
        var variant = 0
        // 轮换次数有上限，候选太少凑不出新套时停下，不死循环
        while (results.size < request.count && variant < request.count + eligible.size + 1) {
            val outfit = buildOne(eligible, locked, request.season, request.wearSignals, request.preferenceScores, variant)
            variant++
            if (outfit == null) break
            if (outfit.key in seen) continue
            seen += outfit.key
            results += outfit
        }
        return results
    }

    private fun buildOne(
        eligible: List<WardrobeItem>,
        locked: List<WardrobeItem>,
        season: Season?,
        wearSignals: Map<String, WearSignal>,
        preferenceScores: Map<String, Int>,
        variant: Int,
    ): RecommendedOutfit? {
        val chosen = locked.toMutableList()
        val lockedCategories = locked.map { it.category }.toSet()
        val hasDress = Category.DRESS in lockedCategories
        val hasTop = Category.TOP in lockedCategories

        val poolOrder = eligible.withIndex().associate { (index, item) -> item.id to index }
        fun pick(category: Category): WardrobeItem? {
            if (category in lockedCategories) return null
            val options = eligible
                .filter { it.category == category && it.id !in chosen.map { c -> c.id } }
                .sortedWith(rankComparator(season, wearSignals, preferenceScores, poolOrder))
            if (options.isEmpty()) return null
            return options[variant % options.size]
        }

        if (!hasDress && !hasTop) {
            val dress = pick(Category.DRESS)
            val top = pick(Category.TOP)
            // 有下装可搭时优先上装加下装，没有下装时连衣裙一套成立
            val bottomAvailable = Category.BOTTOM in lockedCategories ||
                eligible.any { it.category == Category.BOTTOM }
            when {
                top != null && bottomAvailable -> chosen += top
                dress != null -> chosen += dress
                top != null -> chosen += top
                else -> return null
            }
        }
        val wearingDress = chosen.any { it.category == Category.DRESS }
        if (!wearingDress && Category.BOTTOM !in lockedCategories) {
            val bottom = pick(Category.BOTTOM) ?: return null
            chosen += bottom
        }
        pick(Category.OUTERWEAR)?.let { chosen += it }
        pick(Category.SHOES)?.let { chosen += it }
        // 包与配饰同属搭配页配饰部位，只取一件；已锁定其一不再加另一件。
        if (chosen.none { it.category == Category.BAG || it.category == Category.ACCESSORY }) {
            (pick(Category.BAG) ?: pick(Category.ACCESSORY))?.let { chosen += it }
        }

        val ordered = chosen.sortedBy { OutfitSlotRules.SLOT_ORDER.indexOf(it.category) }
        return RecommendedOutfit(
            itemIds = ordered.map { it.id },
            reason = REASON,
            source = RecommendationSourceKind.LOCAL_RULE,
        )
    }

    /**
     * 季节匹配排前面，其次左右滑喜好分高的，再穿得少、久未穿的，
     * 最后按候选池顺序保证结果稳定。喜好分只排序不展示。
     */
    private fun rankComparator(
        season: Season?,
        wearSignals: Map<String, WearSignal>,
        preferenceScores: Map<String, Int>,
        poolOrder: Map<String, Int>,
    ): Comparator<WardrobeItem> =
        compareBy<WardrobeItem> { item ->
            if (season == null || season in item.seasons || Season.ALL_SEASON in item.seasons) 0 else 1
        }.thenByDescending { preferenceScores[it.id] ?: 0 }
            .then(wearSignalComparator(wearSignals) { it.id })
            .thenBy { poolOrder[it.id] ?: Int.MAX_VALUE }
}

/**
 * 推荐入口：先走外部推荐（真 AI 或模拟），超时、失败或结果全不合法时
 * 降级本地规则，界面至少有一套能穿。调用方取消时不降级，直接抛取消。
 */
class RecommendationService(
    private val remote: suspend (RecommendationRequest) -> List<RecommendedOutfit>,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    /**
     * 上次推荐缓存（Issue #341）：AI 失败时先用缓存，
     * 缓存结果过同一校验并标 CACHE 来源，校验不过再回本地规则。
     * 缺省无缓存，直接本地规则。
     */
    private val cached: suspend (RecommendationRequest) -> List<RecommendedOutfit> =
        { emptyList() },
) {
    suspend fun recommend(request: RecommendationRequest): List<RecommendedOutfit> {
        val filtered = request.copy(
            candidateItems = EligibilityRules.eligibleItems(
                request.candidateItems,
                OutfitSurface.RECOMMENDATION,
                request.excludedItemIds,
            ),
        )
        // 锁定件被删或禁推时不凑套、不替换锁定件（Issue #341）。
        val candidateIds = filtered.candidateItems.map { it.id }.toSet()
        if (!candidateIds.containsAll(filtered.lockedItemIds)) return emptyList()
        val remoteResult = try {
            withTimeoutOrNull(timeoutMs) { remote(filtered) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val validRemote = validated(remoteResult, filtered, RecommendationSourceKind.AI)
        if (validRemote.isNotEmpty()) return validRemote
        val cachedResult = try {
            cached(filtered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val validCached = validated(cachedResult, filtered, RecommendationSourceKind.CACHE)
        return validCached.ifEmpty { LocalRuleRecommender.recommend(filtered) }
    }

    /** 统一校验并标来源：AI 与缓存结果都过同一关，不天然可信。 */
    private fun validated(
        result: List<RecommendedOutfit>?,
        request: RecommendationRequest,
        source: RecommendationSourceKind,
    ): List<RecommendedOutfit> = result.orEmpty()
        .filter { isValid(it, request) }
        .distinctBy { it.key }
        .filter { it.key !in request.excludedOutfitKeys }
        .take(maxOf(0, request.count))
        .map { it.copy(source = source) }

    /** 输出校验：单品都在候选内、不重复、包含全部锁定单品、理由一句话不超长。 */
    private fun isValid(outfit: RecommendedOutfit, request: RecommendationRequest): Boolean {
        val candidateIds = request.candidateItems.map { it.id }.toSet()
        return outfit.itemIds.isNotEmpty() &&
            outfit.itemIds.distinct().size == outfit.itemIds.size &&
            outfit.itemIds.all { it in candidateIds } &&
            outfit.itemIds.containsAll(request.lockedItemIds) &&
            outfit.reason.isNotBlank() &&
            outfit.reason.length <= WardrobeValidation.MAX_AI_REASON_LENGTH
    }

    companion object {
        /** 推荐超时上限 8 秒，见 docs/SPECS-DRAFT.md AI 接口一。 */
        const val DEFAULT_TIMEOUT_MS = 8_000L
    }
}
