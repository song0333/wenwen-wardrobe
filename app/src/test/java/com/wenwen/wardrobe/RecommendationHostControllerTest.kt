package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.rules.WearSignal
import com.wenwen.wardrobe.ui.navigation.DemoSessionStore
import com.wenwen.wardrobe.ui.navigation.DemoWearRecordRepository
import com.wenwen.wardrobe.ui.navigation.HostRecommendation
import com.wenwen.wardrobe.ui.navigation.buildHostRecommendation
import com.wenwen.wardrobe.ui.navigation.demoCandidateItems
import com.wenwen.wardrobe.ui.navigation.observeHostRecommendations
import com.wenwen.wardrobe.ui.navigation.seasonOfMonth
import com.wenwen.wardrobe.ui.navigation.recommendedOutfitId
import com.wenwen.wardrobe.ui.navigation.shuffleDeckOf
import com.wenwen.wardrobe.ui.navigation.todayDisplayFor
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.TodayUiState
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宿主推荐管线实证（Issue #132）：生产宿主构造 RecommendationRequest
 * 走推荐规则产出今日套，演示候选池也真走管线；经穿着仓储写一条
 * 记录后，持续观察的 Flow 发射并重新聚合信号，今日首套排序随之变化。
 */
class RecommendationHostControllerTest {

    @Test fun demoPoolPipelineFirstOutfitMatchesDesign() {
        val host = buildHostRecommendation(
            candidateItems = demoCandidateItems(),
            records = emptyList(),
            isDemo = true,
            season = Season.WINTER,
        )
        // 请求真构造：候选是演示池转的单品，信号为空，每日产出 10 套
        assertEquals(demoCandidateItems().map { it.id }, host.request.candidateItems.map { it.id })
        assertTrue(host.request.wearSignals.isEmpty())
        assertEquals(10, host.request.count)
        assertEquals(10, host.outfits.size)
        assertEquals(10, host.todayOutfits.size)
        assertEquals(10, host.todayOutfits.map { it.items.map { item -> item.id } }.distinct().size)
        // 无信号首套逐件等于设计初始套，整屏截图口径不变
        val first = host.todayOutfits.first()
        assertEquals(
            listOf("outer-coat", "top-knit", "bottom-trousers", "shoes-loafers", "bag-tote"),
            first.items.map { it.id },
        )
        assertEquals("羊绒大衣配直筒西裤，保暖又利落。", first.reason)
    }

    @Test fun recordingWearThroughRepositoryReordersTodayFirstOutfit() = runBlocking {
        val store = DemoSessionStore()
        val repository = DemoWearRecordRepository(store)
        val updates = mutableListOf<HostRecommendation>()
        val job = launch {
            observeHostRecommendations(
                wearRecords = repository.observeAllWearRecords(),
                candidateItems = { demoCandidateItems() },
                isDemo = { true },
                season = Season.WINTER,
            ) { updates += it }
        }
        try {
            withTimeout(5_000) { while (updates.isEmpty()) delay(10) }
            assertEquals(
                "top-knit",
                updates.last().todayOutfits.first().items[1].id,
            )
            // 经仓储真写一条穿着记录（详情记录穿着同一路径），
            // Flow 发射后宿主重构造请求，信号进请求且首套换上衣。
            repository.addWearRecord(
                WearRecord(itemId = "top-knit", wornDate = 20_000L),
            )
            withTimeout(5_000) { while (updates.size < 2) delay(10) }
            val after = updates.last()
            assertEquals(
                WearSignal(count = 1, lastWornEpochDay = 20_000L),
                after.request.wearSignals["top-knit"],
            )
            assertEquals(
                "top-stripe",
                after.todayOutfits.first().items[1].id,
            )
        } finally {
            job.cancel()
        }
        Unit
    }

    @Test fun wearFlowFailureKeepsLastRecommendationAndStops() = runBlocking {
        val updates = mutableListOf<HostRecommendation>()
        observeHostRecommendations(
            wearRecords = flow {
                emit(emptyList())
                throw IllegalStateException("仓储观察失败")
            },
            candidateItems = { demoCandidateItems() },
            isDemo = { true },
        ) { updates += it }
        assertEquals(1, updates.size)
        Unit
    }

    @Test fun realCandidatesMapDisplayAndInsufficientProducesNoTodayOutfit() {
        fun real(id: String, category: Category) = WardrobeItem(
            id = id,
            name = "真实$id",
            category = category,
            colorName = "米白",
            photoHash = "$id.webp",
        )
        val full = listOf(
            real("r-top", Category.TOP),
            real("r-bottom", Category.BOTTOM),
            real("r-outer", Category.OUTERWEAR),
            real("r-shoes", Category.SHOES),
            real("r-bag", Category.BAG),
        )
        val host = buildHostRecommendation(full, emptyList(), isDemo = false)
        val first = host.todayOutfits.first()
        assertEquals(
            listOf("r-outer", "r-top", "r-bottom", "r-shoes", "r-bag"),
            first.items.map { it.id },
        )
        assertEquals("真实r-top", first.items[1].name)
        // 真实套不显示假天气，理由是规则一句话
        assertEquals("", first.weatherLine)
        assertTrue(first.reason.isNotBlank())

        // Issue #232：上装加下装两件就成立，不再卡五部位
        val twoPiece = buildHostRecommendation(
            candidateItems = full.take(2),
            records = emptyList(),
            isDemo = false,
        )
        assertEquals(1, twoPiece.todayOutfits.size)
        assertEquals(2, twoPiece.todayOutfits.first().items.size)
        assertTrue(twoPiece.missingLabels.isEmpty())

        // 衣橱非空但凑不齐：明说缺部位，不回退演示套
        val insufficient = buildHostRecommendation(
            candidateItems = listOf(real("only-top", Category.TOP)),
            records = emptyList(),
            isDemo = false,
        )
        assertTrue(insufficient.todayOutfits.isEmpty())
        assertEquals(listOf("下装"), insufficient.missingLabels)
        val missing = todayDisplayFor(insufficient, isDemo = false)
        assertTrue(missing.outfits.isEmpty())
        assertTrue(!missing.isDemo)
        assertEquals(
            TodayUiState.Empty(missingLabels = listOf("下装"), wardrobeCount = 1),
            missing.uiState,
        )
        val real = todayDisplayFor(host, isDemo = false)
        assertEquals(host.todayOutfits, real.outfits)
        assertTrue(!real.isDemo)
        // 只有衣橱为空才回退演示套并标演示
        val empty = buildHostRecommendation(emptyList(), emptyList(), isDemo = false)
        val emptyDisplay = todayDisplayFor(empty, isDemo = false)
        assertEquals(demoDailyOutfits, emptyDisplay.outfits)
        assertTrue(emptyDisplay.isDemo)
    }

    @Test fun thirtyThreeRealItemsProduceTenRealOutfitsOrDemoFallback() {
        // 用户已有 33 件真衣服：直接出真实推荐 10 套；
        // 缺配饰部位时仍出真实套（Issue #232 推翻五部位门槛），
        // 46 件缺配饰整页演示的反馈根因在此。
        fun real(id: String, category: Category) = WardrobeItem(
            id = id,
            name = "真实$id",
            category = category,
            colorName = "米白",
            photoHash = "$id.webp",
        )
        val full33 = buildList {
            repeat(7) { add(real("outer-$it", Category.OUTERWEAR)) }
            repeat(7) { add(real("top-$it", Category.TOP)) }
            repeat(7) { add(real("bottom-$it", Category.BOTTOM)) }
            repeat(6) { add(real("shoes-$it", Category.SHOES)) }
            repeat(6) { add(real("bag-$it", Category.BAG)) }
        }
        assertEquals(33, full33.size)
        val host = buildHostRecommendation(full33, emptyList(), isDemo = false)
        assertEquals(10, host.todayOutfits.size)
        assertEquals(
            10,
            host.todayOutfits.map { it.items.map { item -> item.id } }.distinct().size,
        )
        val display = todayDisplayFor(host, isDemo = false)
        assertTrue(!display.isDemo)
        assertTrue(display.outfits.all { outfit ->
            outfit.items.all { it.id in full33.map { item -> item.id } }
        })

        val noBag33 = full33.filter { it.category != Category.BAG } +
            (0 until 6).map { real("extra-top-$it", Category.TOP) }
        assertEquals(33, noBag33.size)
        val noBag = buildHostRecommendation(noBag33, emptyList(), isDemo = false)
        assertEquals(10, noBag.todayOutfits.size)
        assertTrue(noBag.todayOutfits.all { it.items.size == 4 })
        val noBagDisplay = todayDisplayFor(noBag, isDemo = false)
        assertTrue(!noBagDisplay.isDemo)
        assertTrue(noBagDisplay.outfits.all { outfit ->
            outfit.items.all { it.id in noBag33.map { item -> item.id } }
        })
    }

    @Test fun dressAndThreeFourFivePieceOutfitsEnterToday() {
        // Issue #232：连衣裙单件成立，有鞋外套配饰则加，
        // 3/4/5 件都进今日页，拼图按实际件数。
        fun real(id: String, category: Category) = WardrobeItem(
            id = id, name = "真实$id", category = category,
            colorName = "米白", photoHash = "$id.webp",
        )
        val dressOnly = buildHostRecommendation(
            listOf(real("dress", Category.DRESS)), emptyList(), isDemo = false,
        )
        assertEquals(1, dressOnly.todayOutfits.first().items.size)
        assertEquals(
            GarmentKind.DRESS,
            dressOnly.todayOutfits.first().items.first().kind,
        )
        val dressPlus = buildHostRecommendation(
            listOf(
                real("dress", Category.DRESS),
                real("coat", Category.OUTERWEAR),
                real("shoes", Category.SHOES),
            ),
            emptyList(),
            isDemo = false,
        )
        assertEquals(
            listOf("coat", "dress", "shoes"),
            dressPlus.todayOutfits.first().items.map { it.id },
        )
        val three = buildHostRecommendation(
            listOf(
                real("top", Category.TOP),
                real("bottom", Category.BOTTOM),
                real("shoes", Category.SHOES),
            ),
            emptyList(),
            isDemo = false,
        )
        assertEquals(3, three.todayOutfits.first().items.size)
        val four = buildHostRecommendation(
            listOf(
                real("top", Category.TOP),
                real("bottom", Category.BOTTOM),
                real("coat", Category.OUTERWEAR),
                real("bag", Category.ACCESSORY),
            ),
            emptyList(),
            isDemo = false,
        )
        assertEquals(4, four.todayOutfits.first().items.size)
        // 只有配饰凑不齐，缺上装与下装都明说
        val accessoryOnly = buildHostRecommendation(
            listOf(real("bag", Category.BAG)), emptyList(), isDemo = false,
        )
        assertEquals(listOf("上装", "下装"), accessoryOnly.missingLabels)
    }

    @Test fun preferenceScoresReorderTodayFirstOutfit() {
        // 左右滑喜好分喂排序：给条纹衬衫高分，首套上衣换成它
        val host = buildHostRecommendation(
            candidateItems = demoCandidateItems(),
            records = emptyList(),
            isDemo = true,
            season = Season.WINTER,
            preferenceScores = mapOf("top-stripe" to 5),
        )
        assertEquals(mapOf("top-stripe" to 5), host.request.preferenceScores)
        assertEquals("top-stripe", host.todayOutfits.first().items[1].id)
        assertEquals(10, host.todayOutfits.size)
    }

    @Test fun realOutfitCarriesPhotoHashAndSavedFlags() {
        // Issue #169：真实套带 photoHash 渲染真照片；同单品集合已保存
        // 过复用原行 id 与收藏/喜欢标记，顺序不同也认同一套。
        fun real(id: String, category: Category) = WardrobeItem(
            id = id, name = "真实$id", category = category,
            colorName = "米白", photoHash = "$id-hash",
        )
        val full = listOf(
            real("r-top", Category.TOP), real("r-bottom", Category.BOTTOM),
            real("r-outer", Category.OUTERWEAR), real("r-shoes", Category.SHOES),
            real("r-bag", Category.BAG),
        )
        val saved = Outfit(
            id = "saved-1", name = "我的搭配",
            itemIds = listOf("r-bag", "r-shoes", "r-bottom", "r-top", "r-outer"),
            tryOnPhotoHash = "tryon-hash", isFavorite = true, isLiked = true,
        )
        val host = buildHostRecommendation(
            full, emptyList(), isDemo = false, savedOutfits = listOf(saved),
        )
        val first = host.todayOutfits.first()
        assertEquals("saved-1", first.id)
        assertTrue(first.isFavorite)
        assertTrue(first.isLiked)
        assertEquals("tryon-hash", first.tryOnPhotoHash)
        assertEquals(
            listOf("r-outer-hash", "r-top-hash", "r-bottom-hash", "r-shoes-hash", "r-bag-hash"),
            first.items.map { it.photoHash },
        )
        // 没保存过时稳定 id 与单品顺序无关
        assertEquals(
            recommendedOutfitId(listOf("b", "a")),
            recommendedOutfitId(listOf("a", "b")),
        )
        val unsaved = buildHostRecommendation(full, emptyList(), isDemo = false)
        assertEquals(
            recommendedOutfitId(full.map { it.id }),
            unsaved.todayOutfits.first().id,
        )
    }

    @Test fun observePassesSavedOutfitsToRecommendation() = runBlocking {
        // Issue #169 终审：持续观察管线也要传已保存搭配，
        // 否则收藏/喜欢标记初值在后台更新时丢失。
        fun real(id: String, category: Category) = WardrobeItem(
            id = id, name = "真实$id", category = category,
            colorName = "米白", photoHash = "$id-hash",
        )
        val full = listOf(
            real("r-top", Category.TOP), real("r-bottom", Category.BOTTOM),
            real("r-outer", Category.OUTERWEAR), real("r-shoes", Category.SHOES),
            real("r-bag", Category.BAG),
        )
        val saved = Outfit(
            id = "saved-1", name = "我的搭配",
            itemIds = full.map { it.id }, isFavorite = true,
        )
        val updates = mutableListOf<HostRecommendation>()
        observeHostRecommendations(
            wearRecords = flow { emit(emptyList()) },
            candidateItems = { full },
            isDemo = { false },
            savedOutfits = { listOf(saved) },
        ) { updates += it }
        assertEquals(1, updates.size)
        assertEquals("saved-1", updates.first().todayOutfits.first().id)
        assertTrue(updates.first().todayOutfits.first().isFavorite)
        Unit
    }

    @Test fun shuffleDeckAcceptsFewerThanFiveItemOutfits() {
        // Issue #307（信任批 P0-1）：洗牌复用今日成套门槛，
        // 删鞋产出的四件套照常进洗牌牌组，不再要求五部位齐全。
        fun real(id: String, category: Category) = WardrobeItem(
            id = id, name = "真实$id", category = category,
            colorName = "米白", photoHash = "$id-hash",
        )
        val withoutShoes = listOf(
            real("r-top", Category.TOP), real("r-bottom", Category.BOTTOM),
            real("r-outer", Category.OUTERWEAR), real("r-bag", Category.BAG),
        )
        val host = buildHostRecommendation(
            candidateItems = withoutShoes,
            records = emptyList(),
            isDemo = false,
            season = Season.WINTER,
        )
        assertTrue(host.todayOutfits.isNotEmpty())
        assertTrue(host.todayOutfits.all { it.items.size == 4 })
        assertEquals(host.todayOutfits, shuffleDeckOf(host.todayOutfits))
        val full = withoutShoes + real("r-shoes", Category.SHOES)
        val fullHost = buildHostRecommendation(
            candidateItems = full,
            records = emptyList(),
            isDemo = false,
            season = Season.WINTER,
        )
        assertEquals(fullHost.todayOutfits, shuffleDeckOf(fullHost.todayOutfits))
    }

    @Test fun seasonOfMonthMapping() {
        assertEquals(Season.SPRING, seasonOfMonth(3))
        assertEquals(Season.SUMMER, seasonOfMonth(7))
        assertEquals(Season.AUTUMN, seasonOfMonth(10))
        assertEquals(Season.WINTER, seasonOfMonth(12))
        assertEquals(Season.WINTER, seasonOfMonth(1))
    }

    @Test fun shuffleDeckGateMatchesTodayThreshold() {
        // Issue #307：上装加下装两件、连衣裙单件进牌组；
        // 缺必需部位、部位重复、连衣裙混上下装不进。
        fun item(id: String, kind: GarmentKind) =
            TodayItem("单品$id", "米白", kind, id = id)
        fun outfit(id: String, vararg items: TodayItem) =
            TodayOutfit(
                id = id, weatherLine = "", reason = "真实搭配。", items = items.toList(),
            )
        val two = outfit("two", item("t", GarmentKind.TOP), item("b", GarmentKind.BOTTOM))
        val dress = outfit("dress", item("d", GarmentKind.DRESS))
        val topOnly = outfit("top", item("t2", GarmentKind.TOP))
        val dup = outfit("dup", item("t3", GarmentKind.TOP), item("t4", GarmentKind.TOP), item("b2", GarmentKind.BOTTOM))
        val mixed = outfit("mixed", item("d2", GarmentKind.DRESS), item("t5", GarmentKind.TOP))
        assertEquals(
            listOf("two", "dress"),
            shuffleDeckOf(listOf(two, dress, topOnly, dup, mixed)).map { it.id },
        )
    }
}
