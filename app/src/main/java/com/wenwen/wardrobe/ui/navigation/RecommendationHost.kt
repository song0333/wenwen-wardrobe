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
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.match.toCandidateItem
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.DAILY_RECOMMENDATION_COUNT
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
)

/** 今日页实际展示的套与演示标记，宿主按它给今日页状态。 */
data class TodayDisplay(
    val outfits: List<TodayOutfit>,
    val isDemo: Boolean,
)

/**
 * 今日页展示判定（Issue #137）：有推荐套就展示推荐套；
 * 真实衣橱凑不齐五部位、推荐套为空时回退每日演示 10 套并标演示，
 * 穿搭卡不整张消失。真实单品凑齐后下一次发射自动切回真实套。
 */
fun todayDisplayFor(host: HostRecommendation, isDemo: Boolean): TodayDisplay =
    if (host.todayOutfits.isNotEmpty()) {
        TodayDisplay(outfits = host.todayOutfits, isDemo = isDemo)
    } else {
        TodayDisplay(outfits = demoDailyOutfits, isDemo = true)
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
 * 今日页固定展示五部位，只收恰好映射五部位的推荐套；
 * 候选不足凑不齐时 todayOutfits 为空，宿主经 todayDisplayFor
 * 回退演示套显示穿搭卡（Issue #137），不冒充真实推荐。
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
    )
    val outfits = LocalRuleRecommender.recommend(request)
    val byId = candidateItems.associateBy { it.id }
    return HostRecommendation(
        request = request,
        outfits = outfits,
        todayOutfits = outfits.mapNotNull { it.toTodayOutfit(byId, isDemo, savedOutfits) },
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

private fun Category.toMatchSlot(): MatchSlot? = when (this) {
    Category.TOP -> MatchSlot.TOP
    Category.BOTTOM -> MatchSlot.BOTTOM
    Category.OUTERWEAR -> MatchSlot.OUTERWEAR
    Category.SHOES -> MatchSlot.SHOES
    Category.BAG, Category.ACCESSORY -> MatchSlot.ACCESSORY
    Category.DRESS, Category.OTHER -> null
}

private fun MatchSlot.toGarmentKind(): GarmentKind = when (this) {
    MatchSlot.TOP -> GarmentKind.TOP
    MatchSlot.BOTTOM -> GarmentKind.BOTTOM
    MatchSlot.OUTERWEAR -> GarmentKind.COAT
    MatchSlot.SHOES -> GarmentKind.SHOES
    MatchSlot.ACCESSORY -> GarmentKind.BAG
}

/** 今日横条展示顺序：外套、上衣、下装、鞋、配饰，与设计图一致。 */
private val TODAY_SLOT_ORDER = listOf(
    MatchSlot.OUTERWEAR,
    MatchSlot.TOP,
    MatchSlot.BOTTOM,
    MatchSlot.SHOES,
    MatchSlot.ACCESSORY,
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
    val bySlot = items.groupBy { it.category.toMatchSlot() ?: return null }
    if (bySlot.size != TODAY_SLOT_ORDER.size ||
        TODAY_SLOT_ORDER.any { bySlot[it]?.size != 1 }
    ) {
        return null
    }
    val ordered = TODAY_SLOT_ORDER.map { bySlot.getValue(it).single() }
    val todayItems = ordered.map { item ->
        val slot = item.category.toMatchSlot()!!
        val demoItem = if (isDemo) demoMatchPool.firstOrNull { it.id == item.id } else null
        if (demoItem != null) {
            TodayItem(
                name = demoItem.name,
                detail = demoItem.detail,
                kind = demoItem.kind,
                colorTier = demoItem.colorTier,
                id = demoItem.id,
            )
        } else {
            TodayItem(
                name = item.name,
                detail = item.colorName ?: "",
                kind = slot.toGarmentKind(),
                id = item.id,
                // 真实照片哈希原样传递，缺图为空走占位不冒充演示（Issue #169）
                photoHash = item.photoHash.takeIf { it.isNotBlank() },
            )
        }
    }
    // 推荐套与演示套同件时复用演示文案；其余演示套保留演示天气、
    // 理由用规则一句话。真实套天气留空，今日页只显示日期不显示假天气。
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
        weatherLine = demoOutfit?.weatherLine
            ?: if (isDemo) demoTodayOutfits.first().weatherLine else "",
        reason = demoOutfit?.reason ?: reason,
        items = todayItems,
        tryOnPhotoHash = saved?.tryOnPhotoHash?.takeIf { it.isNotBlank() },
        isFavorite = saved?.isFavorite ?: false,
        isLiked = saved?.isLiked ?: false,
    )
}
