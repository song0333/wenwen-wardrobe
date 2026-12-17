package com.wenwen.wardrobe.domain.rules

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 推荐降级规则。依据 docs/SPECS-DRAFT.md AI 接口一：
 * 推荐 8 秒超时降级本地规则；候选先过滤洗衣中和已收纳；
 * 理由只许一句话最长 30 字；输出单品必须在候选内，校验不过整套丢弃。
 * 真 AI 和模拟实现都在批次 4 B4 接入，这里只定领域形状和降级行为，
 * 不出现服务商和模型名。
 */
enum class RecommendationSourceKind { AI, LOCAL_RULE }

data class RecommendationRequest(
    val candidateItems: List<WardrobeItem>,
    val lockedItemIds: List<String> = emptyList(),
    val excludedOutfitKeys: Set<String> = emptySet(),
    val count: Int = 1,
    val season: Season? = null,
)

data class RecommendedOutfit(
    val itemIds: List<String>,
    val reason: String,
    val source: RecommendationSourceKind,
) {
    /** 排除和去重用的稳定键，单品顺序不影响。 */
    val key: String get() = itemIds.sorted().joinToString(",")
}

object LocalRuleRecommender {
    const val REASON = "按季节和闲置优先凑的一套"

    /**
     * 本地规则凑套：只用可穿单品，锁定单品保留，
     * 其余部位按季节匹配、闲置久、穿得少、id 顺序确定性挑选。
     * 凑不齐上装或连衣裙时返回空，不硬凑。count 套之间轮换未锁定部位。
     */
    fun recommend(request: RecommendationRequest): List<RecommendedOutfit> {
        if (request.count <= 0) return emptyList()
        val eligible = EligibilityRules.eligibleItems(
            request.candidateItems,
            OutfitSurface.RECOMMENDATION,
        )
        val byId = eligible.associateBy { it.id }
        val locked = request.lockedItemIds.mapNotNull { byId[it] }
        if (locked.size != request.lockedItemIds.size) return emptyList()

        val results = mutableListOf<RecommendedOutfit>()
        val seen = request.excludedOutfitKeys.toMutableSet()
        var variant = 0
        // 轮换次数有上限，候选太少凑不出新套时停下，不死循环
        while (results.size < request.count && variant < request.count + eligible.size + 1) {
            val outfit = buildOne(eligible, locked, request.season, variant)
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
        variant: Int,
    ): RecommendedOutfit? {
        val chosen = locked.toMutableList()
        val lockedCategories = locked.map { it.category }.toSet()
        val hasDress = Category.DRESS in lockedCategories
        val hasTop = Category.TOP in lockedCategories

        fun pick(category: Category): WardrobeItem? {
            if (category in lockedCategories) return null
            val options = eligible
                .filter { it.category == category && it.id !in chosen.map { c -> c.id } }
                .sortedWith(rankComparator(season))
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
        pick(Category.SHOES)?.let { chosen += it }
        pick(Category.BAG)?.let { chosen += it }

        val ordered = chosen.sortedBy { WearStatsRules.SLOT_ORDER.indexOf(it.category) }
        return RecommendedOutfit(
            itemIds = ordered.map { it.id },
            reason = REASON,
            source = RecommendationSourceKind.LOCAL_RULE,
        )
    }

    /** 季节匹配排前面，其次没穿过和闲置久的，再按 id 保证结果稳定。 */
    private fun rankComparator(season: Season?): Comparator<WardrobeItem> =
        compareBy<WardrobeItem> { item ->
            if (season == null || season in item.seasons || Season.ALL_SEASON in item.seasons) 0 else 1
        }.thenBy { it.wearCount }
            .thenBy { it.lastWornAt ?: Long.MIN_VALUE }
            .thenBy { it.id }
}

/**
 * 推荐入口：先走外部推荐（真 AI 或模拟），超时、失败或结果全不合法时
 * 降级本地规则，界面至少有一套能穿。调用方取消时不降级，直接抛取消。
 */
class RecommendationService(
    private val remote: suspend (RecommendationRequest) -> List<RecommendedOutfit>,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    suspend fun recommend(request: RecommendationRequest): List<RecommendedOutfit> {
        val filtered = request.copy(
            candidateItems = EligibilityRules.eligibleItems(
                request.candidateItems,
                OutfitSurface.RECOMMENDATION,
            ),
        )
        val remoteResult = try {
            withTimeoutOrNull(timeoutMs) { remote(filtered) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val valid = remoteResult.orEmpty().filter { isValid(it, filtered) }
            .distinctBy { it.key }
            .filter { it.key !in filtered.excludedOutfitKeys }
            .take(maxOf(0, filtered.count))
        return valid.ifEmpty { LocalRuleRecommender.recommend(filtered) }
    }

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
