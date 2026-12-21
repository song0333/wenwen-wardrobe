package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.rules.LocalRuleRecommender
import com.wenwen.wardrobe.domain.rules.RecommendationRequest
import com.wenwen.wardrobe.domain.rules.RecommendationService
import com.wenwen.wardrobe.domain.rules.RecommendationSourceKind
import com.wenwen.wardrobe.domain.rules.RecommendedOutfit
import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.domain.rules.wearSignalsOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationRulesTest {
    private fun item(
        id: String,
        category: Category,
        seasons: List<Season> = emptyList(),
        deletedAt: Long? = null,
    ) = WardrobeItem(
        id = id,
        name = "单品$id",
        category = category,
        seasons = seasons,
        photoHash = "$id.webp",
        deletedAt = deletedAt,
    )

    private fun wardrobe() = listOf(
        item("top-idle", Category.TOP),
        item("top-worn", Category.TOP),
        item("bottom", Category.BOTTOM),
        item("shoes", Category.SHOES),
        item("bag", Category.BAG),
        item("top-deleted", Category.TOP, deletedAt = 1L),
        item("bottom-deleted", Category.BOTTOM, deletedAt = 1L),
    )

    /** 穿了记录后台信号：top-worn 穿得多且最近穿过，排序靠后。 */
    private fun wearSignals() = mapOf(
        "top-worn" to WearSignal(count = 20, lastWornEpochDay = 20_000L),
    )

    private fun request(
        items: List<WardrobeItem> = wardrobe(),
        locked: List<String> = emptyList(),
        count: Int = 1,
        season: Season? = null,
        excluded: Set<String> = emptySet(),
    ) = RecommendationRequest(
        candidateItems = items,
        lockedItemIds = locked,
        excludedOutfitKeys = excluded,
        count = count,
        season = season,
        wearSignals = wearSignals(),
    )

    @Test fun localRulePicksLessWornFirstWithShortReason() {
        val result = LocalRuleRecommender.recommend(request())
        assertEquals(1, result.size)
        val outfit = result.single()
        assertEquals(RecommendationSourceKind.LOCAL_RULE, outfit.source)
        assertTrue(outfit.reason.length <= 30)
        // 穿得少的上装优先，已删除不进来
        assertEquals(listOf("top-idle", "bottom", "shoes", "bag"), outfit.itemIds)
    }

    @Test fun localRuleRespectsSeasonAndLocked() {
        val items = listOf(
            item("top-summer", Category.TOP, seasons = listOf(Season.SUMMER)),
            item("top-winter", Category.TOP, seasons = listOf(Season.WINTER)),
            item("bottom", Category.BOTTOM),
            item("shoes-locked", Category.SHOES, deletedAt = 1L),
        )
        val seasonal = LocalRuleRecommender.recommend(
            request(items = items, season = Season.WINTER),
        )
        assertEquals("top-winter", seasonal.single().itemIds.first())

        // 锁定单品保留；锁定的已删除时整套不凑，返回空
        val locked = LocalRuleRecommender.recommend(
            request(locked = listOf("top-worn")),
        )
        assertEquals("top-worn", locked.single().itemIds.first())
        assertTrue(
            LocalRuleRecommender.recommend(
                request(items = items, locked = listOf("shoes-locked")),
            ).isEmpty(),
        )
        assertTrue(
            LocalRuleRecommender.recommend(
                request(locked = listOf("missing")),
            ).isEmpty(),
        )
    }

    @Test fun localRuleDressAndInsufficientWardrobe() {
        val dressOnly = listOf(item("dress", Category.DRESS), item("shoes", Category.SHOES))
        assertEquals(
            listOf("dress", "shoes"),
            LocalRuleRecommender.recommend(RecommendationRequest(candidateItems = dressOnly)).single().itemIds,
        )
        // 只有上装没下装没连衣裙，凑不出一套
        assertTrue(
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = listOf(item("top", Category.TOP))),
            ).isEmpty(),
        )
        assertTrue(LocalRuleRecommender.recommend(RecommendationRequest(candidateItems = emptyList())).isEmpty())
        assertTrue(
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = wardrobe(), count = 0),
            ).isEmpty(),
        )
    }

    @Test fun localRuleVariantsAndExclusions() {
        val items = wardrobe() + item("bottom2", Category.BOTTOM)
        val two = LocalRuleRecommender.recommend(
            request(items = items, count = 2),
        )
        assertEquals(2, two.size)
        assertEquals(2, two.map { it.key }.distinct().size)

        val excluded = LocalRuleRecommender.recommend(
            request(
                excluded = setOf(two.first().key, "bag,bottom,shoes,top-idle"),
            ),
        )
        assertTrue(excluded.none { it.key == "bag,bottom,shoes,top-idle" })

        // 候选只够一套时要 5 套也只给能凑出的，不死循环不重复
        val capped = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = dressWardrobe(), count = 5),
        )
        assertEquals(1, capped.size)
    }

    @Test fun localRuleLockedDressAndBottom() {
        val items = wardrobe() + item("dress", Category.DRESS)
        val lockedDress = LocalRuleRecommender.recommend(
            request(items = items, locked = listOf("dress")),
        )
        assertEquals(listOf("dress", "shoes", "bag"), lockedDress.single().itemIds)
        val lockedBottom = LocalRuleRecommender.recommend(
            request(items = items, locked = listOf("bottom", "shoes")),
        )
        assertEquals(listOf("top-idle", "bottom", "shoes", "bag"), lockedBottom.single().itemIds)
    }

    private fun dressWardrobe() = listOf(item("dress", Category.DRESS), item("shoes", Category.SHOES))

    @Test fun remoteSuccessPassesThroughFilteredCandidates() = runBlocking {
        var seenCandidateIds: List<String> = emptyList()
        val service = RecommendationService(remote = { request ->
            seenCandidateIds = request.candidateItems.map { it.id }
            listOf(RecommendedOutfit(listOf("top-worn", "bottom"), "这样搭清爽", RecommendationSourceKind.AI))
        })
        val result = service.recommend(request())
        assertEquals(RecommendationSourceKind.AI, result.single().source)
        assertEquals(listOf("top-worn", "bottom"), result.single().itemIds)
        // 发给外部推荐的候选已过滤已删除
        assertTrue("top-deleted" !in seenCandidateIds && "bottom-deleted" !in seenCandidateIds)
    }

    @Test fun timeoutFallsBackToLocalRule() = runBlocking {
        val service = RecommendationService(
            remote = {
                delay(5_000)
                listOf(RecommendedOutfit(listOf("top-worn", "bottom"), "太晚了", RecommendationSourceKind.AI))
            },
            timeoutMs = 50,
        )
        val result = service.recommend(request())
        assertEquals(RecommendationSourceKind.LOCAL_RULE, result.single().source)
        assertEquals(listOf("top-idle", "bottom", "shoes", "bag"), result.single().itemIds)
        assertEquals(8_000L, RecommendationService.DEFAULT_TIMEOUT_MS)
    }

    @Test fun failureAndInvalidRemoteOutputFallBack() = runBlocking {
        val failing = RecommendationService(remote = { throw IllegalStateException("服务忙") })
        assertEquals(
            RecommendationSourceKind.LOCAL_RULE,
            failing.recommend(request()).single().source,
        )

        // 输出含候选外单品、理由超长、缺锁定单品，整套丢弃后降级
        val invalid = RecommendationService(remote = {
            listOf(
                RecommendedOutfit(listOf("ghost", "bottom"), "理由", RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("top-idle", "bottom"), "理".repeat(31), RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("top-idle", "top-idle"), "重复", RecommendationSourceKind.AI),
                RecommendedOutfit(emptyList(), "空", RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("top-idle", "bottom"), "  ", RecommendationSourceKind.AI),
            )
        })
        assertEquals(
            RecommendationSourceKind.LOCAL_RULE,
            invalid.recommend(request()).single().source,
        )

        val missingLocked = RecommendationService(remote = {
            listOf(RecommendedOutfit(listOf("top-idle", "bottom"), "没带锁定", RecommendationSourceKind.AI))
        })
        val lockedResult = missingLocked.recommend(
            request(locked = listOf("bag")),
        )
        assertEquals(RecommendationSourceKind.LOCAL_RULE, lockedResult.single().source)
        assertTrue("bag" in lockedResult.single().itemIds)
    }

    @Test fun remoteDuplicatesExclusionsAndCountAreTrimmed() = runBlocking {
        val service = RecommendationService(remote = {
            listOf(
                RecommendedOutfit(listOf("top-idle", "bottom"), "第一套", RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("bottom", "top-idle"), "重复套", RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("top-worn", "bottom"), "被排除", RecommendationSourceKind.AI),
                RecommendedOutfit(listOf("top-worn", "bottom", "shoes"), "第三套", RecommendationSourceKind.AI),
            )
        })
        val result = service.recommend(
            request(
                excluded = setOf("bottom,top-worn"),
                count = 2,
            ),
        )
        assertEquals(2, result.size)
        assertEquals(listOf("第一套", "第三套"), result.map { it.reason })
    }

    /**
     * 穿着仓储记录聚合进推荐请求后真影响排序（Issue #132）：
     * 没有记录时按 id 选 top-idle；top-idle 有穿着记录后改选没穿过的
     * top-worn。已删除记录不算信号。
     */
    @Test fun wearRecordsFeedRequestAndChangeRanking() {
        val items = wardrobe()
        val noSignal = LocalRuleRecommender.recommend(
            RecommendationRequest(
                candidateItems = items,
                wearSignals = wearSignalsOf(emptyList()),
            ),
        ).single()
        // 无信号时按候选池顺序，池首件 top-idle 先选
        assertEquals("top-idle", noSignal.itemIds.first())

        val records = listOf(
            WearRecord(id = "w1", itemId = "top-idle", wornDate = 19_990L),
            WearRecord(id = "w2", itemId = "top-idle", wornDate = 20_000L),
            WearRecord(
                id = "w3",
                itemId = "top-worn",
                wornDate = 20_000L,
                deletedAt = 1L,
            ),
        )
        val signals = wearSignalsOf(records)
        assertEquals(WearSignal(count = 2, lastWornEpochDay = 20_000L), signals["top-idle"])
        assertEquals(null, signals["top-worn"])

        val withSignal = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = items, wearSignals = signals),
        ).single()
        assertEquals("top-worn", withSignal.itemIds.first())
    }

    /**
     * 外套与配饰补凑（Issue #132）：有外套补外套，包与配饰只取一件
     * 且包优先；没有包时取配饰；已锁定配饰时不再加包。
     */
    @Test fun localRuleCompletesOuterwearAndAccessory() {
        val withBag = listOf(
            item("top", Category.TOP),
            item("bottom", Category.BOTTOM),
            item("outer", Category.OUTERWEAR),
            item("shoes", Category.SHOES),
            item("accessory", Category.ACCESSORY),
            item("bag", Category.BAG),
        )
        assertEquals(
            listOf("top", "bottom", "outer", "shoes", "bag"),
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = withBag),
            ).single().itemIds,
        )
        val accessoryOnly = withBag.filter { it.id != "bag" }
        assertEquals(
            listOf("top", "bottom", "outer", "shoes", "accessory"),
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = accessoryOnly),
            ).single().itemIds,
        )
        val lockedAccessory = LocalRuleRecommender.recommend(
            RecommendationRequest(
                candidateItems = withBag,
                lockedItemIds = listOf("accessory"),
            ),
        ).single()
        assertEquals(
            listOf("top", "bottom", "outer", "shoes", "accessory"),
            lockedAccessory.itemIds,
        )
    }

    @Test fun callerCancellationIsNotSwallowed() {
        val service = RecommendationService(remote = { throw CancellationException("取消") })
        assertThrows(CancellationException::class.java) {
            runBlocking { service.recommend(request()) }
        }
        Unit
    }

    /** 预筛排除禁推（Issue #341）：禁推件不进本地推荐。 */
    @Test fun localRuleExcludesBannedItems() {
        val result = LocalRuleRecommender.recommend(
            request().copy(excludedItemIds = setOf("top-idle", "shoes")),
        ).single()
        assertEquals(listOf("top-worn", "bottom", "bag"), result.itemIds)
    }

    /** 锁定件被禁推时不凑套、不替换锁定件（Issue #341）。 */
    @Test fun lockedBannedItemReturnsEmpty() {
        val result = LocalRuleRecommender.recommend(
            request(locked = listOf("top-idle"))
                .copy(excludedItemIds = setOf("top-idle")),
        )
        assertTrue(result.isEmpty())
    }

    /** 降级链（Issue #341）：AI 失败先用缓存并标 CACHE 来源。 */
    @Test fun aiFailureFallsBackToCacheWithSource() = runBlocking {
        val service = RecommendationService(
            remote = { throw IllegalStateException("AI 不可用") },
            cached = {
                listOf(
                    RecommendedOutfit(
                        itemIds = listOf("top-idle", "bottom"),
                        reason = "上次凑的一套",
                        source = RecommendationSourceKind.AI,
                    ),
                )
            },
        )
        val result = service.recommend(request()).single()
        assertEquals(RecommendationSourceKind.CACHE, result.source)
        assertEquals(listOf("top-idle", "bottom"), result.itemIds)
        assertTrue(result.reasonWithSource.contains("沿用上次推荐"))
        assertTrue(result.reasonWithSource.length <= 30)
    }

    /** 缓存含禁推件时校验不过，回本地规则（Issue #341）。 */
    @Test fun invalidCacheFallsBackToLocalRule() = runBlocking {
        val service = RecommendationService(
            remote = { emptyList() },
            cached = {
                listOf(
                    RecommendedOutfit(
                        itemIds = listOf("top-idle", "bottom"),
                        reason = "上次凑的一套",
                        source = RecommendationSourceKind.CACHE,
                    ),
                )
            },
        )
        val result = service.recommend(
            request().copy(excludedItemIds = setOf("top-idle")),
        ).single()
        assertEquals(RecommendationSourceKind.LOCAL_RULE, result.source)
        assertTrue("top-idle" !in result.itemIds)
        assertTrue(result.reasonWithSource.contains("按衣橱规则推荐"))
    }

    /** AI 结果标 AI 来源，理由带来源标签不超长（Issue #341）。 */
    @Test fun aiResultCarriesSourceLabel() = runBlocking {
        val service = RecommendationService(
            remote = {
                listOf(
                    RecommendedOutfit(
                        itemIds = listOf("top-idle", "bottom"),
                        reason = "清爽利落的一套",
                        source = RecommendationSourceKind.LOCAL_RULE,
                    ),
                )
            },
        )
        val result = service.recommend(request()).single()
        assertEquals(RecommendationSourceKind.AI, result.source)
        assertTrue(result.reasonWithSource.contains("AI 推荐"))
        assertTrue(result.reasonWithSource.length <= 30)
    }
}
