package com.wenwen.wardrobe.ui.navigation

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.rules.LocalRuleRecommender
import com.wenwen.wardrobe.domain.rules.RecommendationRequest
import com.wenwen.wardrobe.domain.rules.RecommendedOutfit
import com.wenwen.wardrobe.domain.rules.wearSignalsOf
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.toCandidateItem
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.DAILY_RECOMMENDATION_COUNT
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/**
 * 生产宿主的推荐管线（Issue #132）。
 *
 * 宿主持续观察穿着仓储的全部记录 Flow，每次发射都重新聚合后台信号、
 * 构造 [RecommendationRequest] 并走本地推荐规则产出今日推荐，
 * 不只读一次、不只给搭配控制器塞信号。候选池是演示池时也真走
 * 同一条请求管线，演示只决定候选来源和展示文案。
 * 穿了记录只喂排序，信号数字不在界面展示。
 */

/** 一次宿主推荐的完整产物：请求本身、规则产出与今日页展示套。 */
data class HostRecommendation(
    val request: RecommendationRequest,
    val outfits: List<RecommendedOutfit>,
    val todayOutfits: List<TodayOutfit>,
    /** 可参与推荐的真实单品数（未删除，Issue #232）：演示回退只看它是否为零。 */
    val candidateCount: Int = 0,
    /** 凑不齐一套时缺的必需部位，如「下装」；可选部位不算缺。 */
    val missingLabels: List<String> = emptyList(),
)

/** 今日页实际展示状态与演示标记，宿主按它给今日页状态。 */
data class TodayDisplay(
    val outfits: List<TodayOutfit>,
    val isDemo: Boolean,
    val uiState: TodayUiState = TodayUiState.Content(outfits),
)

/**
 * 今日页展示判定（Issue #232，用户反馈推翻 #137 五部位回退）：
 * 有推荐套就展示推荐套；衣橱为空才回退每日演示 10 套并标演示；
 * 衣橱非空但凑不齐一套时明说缺的必需部位并给录入入口，
 * 不拿演示套冒充。真实单品凑齐后下一次发射自动切回真实套。
 */
fun todayDisplayFor(host: HostRecommendation, isDemo: Boolean): TodayDisplay = when {
    host.todayOutfits.isNotEmpty() ->
        TodayDisplay(outfits = host.todayOutfits, isDemo = isDemo)
    isDemo || host.candidateCount == 0 ->
        TodayDisplay(outfits = demoDailyOutfits, isDemo = true)
    else -> TodayDisplay(
        outfits = emptyList(),
        isDemo = false,
        uiState = TodayUiState.Empty(
            missingLabels = host.missingLabels,
            wardrobeCount = host.candidateCount,
        ),
    )
}

/**
 * 洗牌牌组（Issue #307，信任批 P0-1）：复用今日成套门槛（Issue #232），
 * 上装加下装或连衣裙成立即可进洗牌，外套、鞋、包与配饰有则加，
 * 少于 5 件照常洗，拼图按实际件数。宿主产出的今日套本已满足门槛，
 * 这里再过滤一遍作防御：件数 1 到 5、部位不重复、连衣裙不与上下装混搭，
 * 不成套的套不进牌组，凑不出一套时牌组为空走诚实空状态。
 */
fun shuffleDeckOf(outfits: List<TodayOutfit>): List<TodayOutfit> =
    outfits.filter { outfit ->
        val kinds = outfit.items.map { it.kind }
        val hasDress = GarmentKind.DRESS in kinds
        val hasTopBottom = GarmentKind.TOP in kinds && GarmentKind.BOTTOM in kinds
        outfit.items.size in 1..5 &&
            kinds.distinct().size == kinds.size &&
            (hasDress != hasTopBottom) &&
            !(hasDress && (GarmentKind.TOP in kinds || GarmentKind.BOTTOM in kinds))
    }

/**
 * 成套必需部位缺项（Issue #232）：上装加下装或连衣裙成立，
 * 外套、鞋、包与配饰有则加，不算缺项。已有连衣裙或上下装
 * 齐全时返回空。
 */
fun missingOutfitLabels(candidateItems: List<WardrobeItem>): List<String> {
    val categories = candidateItems.filter { it.deletedAt == null }
        .map { it.category }.toSet()
    if (Category.DRESS in categories) return emptyList()
    val missing = mutableListOf<String>()
    if (Category.TOP !in categories) missing += "上装"
    if (Category.BOTTOM !in categories) missing += "下装"
    return missing
}

/** 演示候选池转推荐候选，池顺序即设计初始套顺序。 */
fun demoCandidateItems(): List<WardrobeItem> =
    demoMatchPool.map { it.toCandidateItem() }

/** 当前月份对应的季节，推荐请求按季节匹配排序。 */
fun seasonOfMonth(month: Int): Season = when (month) {
    3, 4, 5 -> Season.SPRING
    6, 7, 8 -> Season.SUMMER
    9, 10, 11 -> Season.AUTUMN
    else -> Season.WINTER
}

/**
 * 用当前候选与穿着记录构造一次推荐请求并产出今日套。
 * 每日推荐 10 套（Issue #137），组合不足时如实少于 10 套不硬凑；
 * 成套门槛（Issue #232）：上装加下装或连衣裙成立，外套、鞋、
 * 包与配饰有则加，3 到 5 件都进今日页；衣橱非空凑不齐时
 * todayOutfits 为空并带缺项，宿主经 todayDisplayFor 明说缺部位，
 * 只有衣橱为空才回退演示套，不冒充真实推荐。
 */
fun buildHostRecommendation(
    candidateItems: List<WardrobeItem>,
    records: List<WearRecord>,
    isDemo: Boolean,
    season: Season? = null,
    count: Int = DAILY_RECOMMENDATION_COUNT,
    preferenceScores: Map<String, Int> = emptyMap(),
    /** Room 已保存搭配：同单品集合的推荐套复用其 id 与收藏/喜欢标记（Issue #169）。 */
    savedOutfits: List<Outfit> = emptyList(),
): HostRecommendation {
    val request = RecommendationRequest(
        candidateItems = candidateItems,
        count = count,
        season = season,
        wearSignals = wearSignalsOf(records),
        preferenceScores = preferenceScores,
        // 暂不参与推荐（Issue #342）：开关打开的单品预筛排除，
        // 今日推荐与洗牌牌组同源，一并排除。
        excludedItemIds = candidateItems
            .filter { it.excludeFromRecommendation }
            .map { it.id }
            .toSet(),
    )
    val outfits = LocalRuleRecommender.recommend(request)
    val byId = candidateItems.associateBy { it.id }
    return HostRecommendation(
        request = request,
        outfits = outfits,
        todayOutfits = outfits.mapNotNull { it.toTodayOutfit(byId, isDemo, savedOutfits) },
        candidateCount = candidateItems.count {
            it.deletedAt == null && !it.excludeFromRecommendation
        },
        missingLabels = missingOutfitLabels(
            candidateItems.filter { !it.excludeFromRecommendation },
        ),
    )
}

/**
 * 持续观察穿着记录并重产推荐：详情或定版写一条新记录，
 * 仓储 Flow 发射后立刻重新聚合信号、重构造请求、重排今日套。
 */
suspend fun observeHostRecommendations(
    wearRecords: Flow<List<WearRecord>>,
    candidateItems: () -> List<WardrobeItem>,
    isDemo: () -> Boolean,
    season: Season? = null,
    preferenceScores: () -> Map<String, Int> = { emptyMap() },
    savedOutfits: () -> List<Outfit> = { emptyList() },
    onUpdate: (HostRecommendation) -> Unit,
) {
    try {
        wearRecords.collect { records ->
            onUpdate(
                buildHostRecommendation(
                    candidateItems = candidateItems(),
                    records = records,
                    isDemo = isDemo(),
                    season = season,
                    preferenceScores = preferenceScores(),
                    savedOutfits = savedOutfits(),
                ),
            )
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // 穿着仓储观察失败只停后台信号更新，保留上一份推荐，
        // 不让后台管线把宿主带崩。取消不吞，照常向上抛。
    }
}

/** 今日展示部位（Issue #232）：连衣裙独立成部位，不再映射成空丢弃整套。 */
private enum class TodaySlot { OUTERWEAR, DRESS, TOP, BOTTOM, SHOES, ACCESSORY }

private fun Category.toTodaySlot(): TodaySlot? = when (this) {
    Category.TOP -> TodaySlot.TOP
    Category.BOTTOM -> TodaySlot.BOTTOM
    Category.DRESS -> TodaySlot.DRESS
    Category.OUTERWEAR -> TodaySlot.OUTERWEAR
    Category.SHOES -> TodaySlot.SHOES
    Category.BAG, Category.ACCESSORY -> TodaySlot.ACCESSORY
    Category.OTHER -> null
}

private fun TodaySlot.toGarmentKind(): GarmentKind = when (this) {
    TodaySlot.TOP -> GarmentKind.TOP
    TodaySlot.BOTTOM -> GarmentKind.BOTTOM
    TodaySlot.DRESS -> GarmentKind.DRESS
    TodaySlot.OUTERWEAR -> GarmentKind.COAT
    TodaySlot.SHOES -> GarmentKind.SHOES
    TodaySlot.ACCESSORY -> GarmentKind.BAG
}

/** 今日横条展示顺序：外套、连衣裙或上衣、下装、鞋、配饰。 */
private val TODAY_SLOT_ORDER = listOf(
    TodaySlot.OUTERWEAR,
    TodaySlot.DRESS,
    TodaySlot.TOP,
    TodaySlot.BOTTOM,
    TodaySlot.SHOES,
    TodaySlot.ACCESSORY,
)

/** 推荐套稳定 id：单品集合排序后拼接，顺序变化不重复建搭配（Issue #169）。 */
fun recommendedOutfitId(itemIds: List<String>): String =
    "recommended-" + itemIds.sorted().joinToString("-")

private fun RecommendedOutfit.toTodayOutfit(
    candidateById: Map<String, WardrobeItem>,
    isDemo: Boolean,
    savedOutfits: List<Outfit> = emptyList(),
): TodayOutfit? {
    val items = itemIds.map { candidateById[it] ?: return null }
    if (items.map { it.id }.distinct().size != items.size) return null
    val bySlot = items.groupBy { it.category.toTodaySlot() ?: return null }
    // 同部位重复、连衣裙与上下装混搭都不成套（Issue #232）
    if (bySlot.values.any { it.size != 1 }) return null
    val hasDress = TodaySlot.DRESS in bySlot
    val hasTopBottom = TodaySlot.TOP in bySlot && TodaySlot.BOTTOM in bySlot
    if (hasDress && (TodaySlot.TOP in bySlot || TodaySlot.BOTTOM in bySlot)) return null
    if (!hasDress && !hasTopBottom) return null
    val ordered = TODAY_SLOT_ORDER.mapNotNull { bySlot[it]?.single() }
    val todayItems = ordered.map { item ->
        val slot = item.category.toTodaySlot()!!
        val demoItem = if (isDemo) demoMatchPool.firstOrNull { it.id == item.id } else null
        if (demoItem != null) {
            TodayItem(
                name = demoItem.name,
                detail = demoItem.detail,
                kind = demoItem.kind,
                colorTier = demoItem.colorTier,
                id = demoItem.id,
                category = item.category,
                warmth = item.tagParams?.warmth,
            )
        } else {
            TodayItem(
                name = item.name,
                detail = item.colorName ?: "",
                kind = slot.toGarmentKind(),
                id = item.id,
                // 真实照片哈希原样传递，缺图为空走占位不冒充演示（Issue #169）
                photoHash = item.photoHash.takeIf { it.isNotBlank() },
                category = item.category,
                warmth = item.tagParams?.warmth,
            )
        }
    }
    // 推荐套与演示套同件时复用演示理由；天气一律留空（Issue #232），
    // 今日页只显示真实日期加查看天气入口，不显示写死的假温度。
    val demoOutfit = if (isDemo) {
        demoTodayOutfits.firstOrNull { demo ->
            demo.items.map { it.id }.toSet() == itemIds.toSet()
        }
    } else {
        null
    }
    // 同单品集合已保存过就复用那套的 id 与标记，收藏/喜欢回写
    // 落在同一行，不重复建搭配覆盖锁定与试穿照片（Issue #169）。
    val saved = if (isDemo) {
        null
    } else {
        savedOutfits.firstOrNull {
            it.deletedAt == null && it.itemIds.toSet() == itemIds.toSet()
        }
    }
    return TodayOutfit(
        id = demoOutfit?.id ?: saved?.id ?: recommendedOutfitId(itemIds),
        weatherLine = "",
        reason = demoOutfit?.reason ?: reasonWithSource,
        items = todayItems,
        tryOnPhotoHash = saved?.tryOnPhotoHash?.takeIf { it.isNotBlank() },
        isFavorite = saved?.isFavorite ?: false,
        isLiked = saved?.isLiked ?: false,
    )
}
