package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.rules.LocalRuleRecommender
import com.wenwen.wardrobe.domain.rules.RecommendationRequest
import com.wenwen.wardrobe.domain.rules.RecommendationService
import com.wenwen.wardrobe.domain.rules.RecommendationSourceKind
import com.wenwen.wardrobe.domain.rules.RecommendedOutfit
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
        status: ItemStatus = ItemStatus.WEARABLE,
        seasons: List<Season> = emptyList(),
        wearCount: Int = 0,
        lastWornAt: Long? = null,
    ) = WardrobeItem(
        id = id,
        name = "单品$id",
        category = category,
        status = status,
        seasons = seasons,
        photoHash = "$id.webp",
        wearCount = wearCount,
        lastWornAt = lastWornAt,
    )

    private fun wardrobe() = listOf(
        item("top-worn", Category.TOP, wearCount = 20, lastWornAt = 1_000L),
        item("top-idle", Category.TOP, wearCount = 0),
        item("bottom", Category.BOTTOM),
        item("shoes", Category.SHOES),
        item("bag", Category.BAG),
        item("top-washing", Category.TOP, status = ItemStatus.WASHING),
        item("bottom-stored", Category.BOTTOM, status = ItemStatus.STORED),
    )

    @Test fun localRulePicksWearableIdleFirstWithShortReason() {
        val result = LocalRuleRecommender.recommend(RecommendationRequest(candidateItems = wardrobe()))
        assertEquals(1, result.size)
        val outfit = result.single()
        assertEquals(RecommendationSourceKind.LOCAL_RULE, outfit.source)
        assertTrue(outfit.reason.length <= 30)
        // 闲置的上装优先，洗衣中和已收纳不进来
        assertEquals(listOf("top-idle", "bottom", "shoes", "bag"), outfit.itemIds)
    }

    @Test fun localRuleRespectsSeasonAndLocked() {
        val items = listOf(
            item("top-summer", Category.TOP, seasons = listOf(Season.SUMMER), wearCount = 0),
            item("top-winter", Category.TOP, seasons = listOf(Season.WINTER), wearCount = 5),
            item("bottom", Category.BOTTOM),
            item("shoes-locked", Category.SHOES, status = ItemStatus.WASHING),
        )
        val seasonal = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = items, season = Season.WINTER),
        )
        assertEquals("top-winter", seasonal.single().itemIds.first())

        // 锁定单品保留；锁定的不可穿时整套不凑，返回空
        val locked = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = wardrobe(), lockedItemIds = listOf("top-worn")),
        )
        assertEquals("top-worn", locked.single().itemIds.first())
        assertTrue(
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = items, lockedItemIds = listOf("shoes-locked")),
            ).isEmpty(),
        )
        assertTrue(
            LocalRuleRecommender.recommend(
                RecommendationRequest(candidateItems = wardrobe(), lockedItemIds = listOf("missing")),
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
        val items = wardrobe() + item("bottom2", Category.BOTTOM, wearCount = 3)
        val two = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = items, count = 2),
        )
        assertEquals(2, two.size)
        assertEquals(2, two.map { it.key }.distinct().size)

        val excluded = LocalRuleRecommender.recommend(
            RecommendationRequest(
                candidateItems = wardrobe(),
                excludedOutfitKeys = setOf(two.first().key, "bag,bottom,shoes,top-idle"),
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
            RecommendationRequest(candidateItems = items, lockedItemIds = listOf("dress")),
        )
        assertEquals(listOf("dress", "shoes", "bag"), lockedDress.single().itemIds)
        val lockedBottom = LocalRuleRecommender.recommend(
            RecommendationRequest(candidateItems = items, lockedItemIds = listOf("bottom", "shoes")),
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
        val result = service.recommend(RecommendationRequest(candidateItems = wardrobe()))
        assertEquals(RecommendationSourceKind.AI, result.single().source)
        assertEquals(listOf("top-worn", "bottom"), result.single().itemIds)
        // 发给外部推荐的候选已过滤洗衣中和已收纳
        assertTrue("top-washing" !in seenCandidateIds && "bottom-stored" !in seenCandidateIds)
    }

    @Test fun timeoutFallsBackToLocalRule() = runBlocking {
        val service = RecommendationService(
            remote = {
                delay(5_000)
                listOf(RecommendedOutfit(listOf("top-worn", "bottom"), "太晚了", RecommendationSourceKind.AI))
            },
            timeoutMs = 50,
        )
        val result = service.recommend(RecommendationRequest(candidateItems = wardrobe()))
        assertEquals(RecommendationSourceKind.LOCAL_RULE, result.single().source)
        assertEquals(listOf("top-idle", "bottom", "shoes", "bag"), result.single().itemIds)
        assertEquals(8_000L, RecommendationService.DEFAULT_TIMEOUT_MS)
    }

    @Test fun failureAndInvalidRemoteOutputFallBack() = runBlocking {
        val failing = RecommendationService(remote = { throw IllegalStateException("服务忙") })
        assertEquals(
            RecommendationSourceKind.LOCAL_RULE,
            failing.recommend(RecommendationRequest(candidateItems = wardrobe())).single().source,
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
            invalid.recommend(RecommendationRequest(candidateItems = wardrobe())).single().source,
        )

        val missingLocked = RecommendationService(remote = {
            listOf(RecommendedOutfit(listOf("top-idle", "bottom"), "没带锁定", RecommendationSourceKind.AI))
        })
        val lockedResult = missingLocked.recommend(
            RecommendationRequest(candidateItems = wardrobe(), lockedItemIds = listOf("bag")),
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
            RecommendationRequest(
                candidateItems = wardrobe(),
                excludedOutfitKeys = setOf("bottom,top-worn"),
                count = 2,
            ),
        )
        assertEquals(2, result.size)
        assertEquals(listOf("第一套", "第三套"), result.map { it.reason })
    }

    @Test fun callerCancellationIsNotSwallowed() {
        val service = RecommendationService(remote = { throw CancellationException("取消") })
        assertThrows(CancellationException::class.java) {
            runBlocking { service.recommend(RecommendationRequest(candidateItems = wardrobe())) }
        }
        Unit
    }
}
