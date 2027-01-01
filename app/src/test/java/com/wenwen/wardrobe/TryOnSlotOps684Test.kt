package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.data.tryon.TryOnQueueStore
import com.wenwen.wardrobe.data.tryon.TryOnSemiAuto
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.tryon.TryOnGenerationRequest
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.tryon.TryOnManualQueue
import com.wenwen.wardrobe.ui.tryon.TryOnRequest
import com.wenwen.wardrobe.ui.tryon.TryOnScreen
import com.wenwen.wardrobe.ui.tryon.TryOnSlotState
import com.wenwen.wardrobe.ui.tryon.TryOnUiState
import com.wenwen.wardrobe.ui.tryon.resolveTryOnSwapEmptySlots
import com.wenwen.wardrobe.ui.tryon.tryOnSlotCandidates
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #684：试穿页四槽可操作（叉不穿、点卡换衣、空槽加回、
 * 删状态行），空槽不送生成且提示词明示不要该部位。
 */
class TryOnSlotOps684Test {

    private fun item(
        id: String,
        category: Category,
        name: String = id,
    ) = TodayItem(
        name = name,
        detail = "",
        kind = when (category) {
            Category.OUTERWEAR -> GarmentKind.COAT
            Category.TOP -> GarmentKind.TOP
            Category.BOTTOM, Category.DRESS -> GarmentKind.BOTTOM
            Category.SHOES -> GarmentKind.SHOES
            else -> GarmentKind.BAG
        },
        id = id,
        category = category,
    )

    private fun outfit() = TodayOutfit(
        id = "outfit-1",
        weatherLine = "",
        reason = "理由",
        items = listOf(
            item("coat", Category.OUTERWEAR, "羊绒大衣"),
            item("top", Category.TOP, "针织打底"),
            item("bottom", Category.BOTTOM, "直筒西裤"),
            item("shoes", Category.SHOES, "乐福鞋"),
            item("bag", Category.BAG, "托特包"),
        ),
        tryOnPhotoHash = "result-hash",
        isFavorite = true,
    )

    @Test fun slotStateDerivesFourSlotsAndKeepsExtra() {
        val state = TryOnSlotState.fromOutfit(outfit())
        assertEquals(
            listOf("coat", "top", "bottom", "shoes"),
            state.wornItems.map { it.id },
        )
        assertEquals(listOf("bag"), state.extras.map { it.id })
        assertTrue(state.omittedSlots.isEmpty())
        assertTrue(state.canGenerate)
        // 没改动时原套原样（含旧试穿图与收藏标记）。
        assertEquals(outfit(), state.outfit())
    }

    @Test fun removeSlotOmitsFromGenerationAndUndoRestores() {
        val state = TryOnSlotState.fromOutfit(outfit())
        val removed = state.remove(MatchSlot.SHOES)
        assertEquals(listOf(MatchSlot.SHOES), removed.omittedSlots)
        assertEquals(listOf("鞋"), removed.omittedLabels)
        assertEquals(
            listOf("coat", "top", "bottom"),
            removed.wornItems.map { it.id },
        )
        assertTrue(MatchSlot.SHOES in removed.explicitEmptySlots)
        // 改过的组合是新组合：新 id、不冒充旧试穿图、不带收藏标记；
        // 历史附加件仍保留在组合清单里。
        val edited = removed.outfit()
        assertNotEquals("outfit-1", edited.id)
        assertNull(edited.tryOnPhotoHash)
        assertFalse(edited.isFavorite)
        assertEquals(
            listOf("coat", "top", "bottom", "bag"),
            edited.items.map { it.id },
        )
        // 撤销（把原单品放回）恢复原套身份。
        val restored = removed.replace(
            MatchSlot.SHOES,
            item("shoes", Category.SHOES, "乐福鞋"),
        )
        assertEquals("outfit-1", restored?.outfit()?.id)
        assertTrue(restored?.explicitEmptySlots?.isEmpty() == true)
    }

    @Test fun legacyChannelRequestCarriesOmittedInstruction() {
        // 旧通道（终审 P1）：只过滤 ID 不够，不穿部位与
        // 禁止补衣说明必须进最终生成指令。
        val removed = TryOnSlotState.fromOutfit(outfit())
            .remove(MatchSlot.SHOES)
        val request = TryOnGenerationRequest(
            outfitId = removed.outfit().id,
            itemIds = removed.wornItems.map { it.id },
            omittedSlotLabels = removed.omittedLabels,
        )
        assertFalse("shoes" in request.itemIds)
        assertEquals(
            "不穿鞋，不要生成这些部位，也不要用其他衣服补上。",
            request.generationInstruction,
        )
        assertEquals(
            "",
            TryOnGenerationRequest("o", listOf("top"))
                .generationInstruction,
        )
    }

    @Test fun swapEmptyConstraintsKeepEntryIntentUnlessAllEmpty() {
        // 终审二轮 P2：未编辑直接换套保留入口留空/锁空；
        // 编辑后仍有穿着件同样保留；只有编辑到全空才放开。
        val explicit = setOf(MatchSlot.SHOES)
        val locked = setOf(MatchSlot.SHOES)
        assertEquals(
            explicit to locked,
            resolveTryOnSwapEmptySlots(false, 0, explicit, locked),
        )
        assertEquals(
            explicit to locked,
            resolveTryOnSwapEmptySlots(true, 2, explicit, locked),
        )
        assertEquals(
            emptySet<MatchSlot>() to emptySet<MatchSlot>(),
            resolveTryOnSwapEmptySlots(true, 0, explicit, locked),
        )
    }

    @Test fun allSlotsEmptyCannotGenerate() {
        var state = TryOnSlotState.fromOutfit(outfit())
        for (slot in listOf(
            MatchSlot.OUTERWEAR, MatchSlot.TOP,
            MatchSlot.BOTTOM, MatchSlot.SHOES,
        )) {
            state = state.remove(slot)
        }
        assertFalse(state.canGenerate)
        assertEquals(
            listOf("外套", "上衣", "下装", "鞋"),
            state.omittedLabels,
        )
        assertTrue(state.wornItems.isEmpty())
    }

    @Test fun dressAndTopMutexMatchesMatchRules() {
        val state = TryOnSlotState.fromOutfit(outfit())
        // 上衣在场，下装不许换成连衣裙。
        assertNull(
            state.replace(
                MatchSlot.BOTTOM,
                item("dress", Category.DRESS, "连衣裙"),
            ),
        )
        val dressState = state.remove(MatchSlot.TOP)
            .replace(MatchSlot.BOTTOM, item("dress", Category.DRESS, "连衣裙"))
        assertTrue(dressState != null)
        // 下装是连衣裙，上衣不许换入。
        assertNull(
            dressState?.replace(
                MatchSlot.TOP,
                item("top2", Category.TOP, "衬衫"),
            ),
        )
    }

    @Test fun candidatesFilterSlotAndMutexButKeepCurrent() {
        val pool = listOf(
            item("coat", Category.OUTERWEAR),
            item("coat2", Category.OUTERWEAR),
            item("top", Category.TOP),
            item("dress", Category.DRESS),
            item("bottom", Category.BOTTOM),
            item("bag", Category.BAG),
        )
        val state = TryOnSlotState.fromOutfit(outfit())
        assertEquals(
            listOf("coat", "coat2"),
            tryOnSlotCandidates(MatchSlot.OUTERWEAR, pool, state)
                .map { it.id },
        )
        // 上衣在场：下装候选不含连衣裙，当前下装在列。
        assertEquals(
            listOf("bottom"),
            tryOnSlotCandidates(MatchSlot.BOTTOM, pool, state)
                .map { it.id },
        )
        // 当前下装本身是连衣裙且上衣也在场（旧数据）：
        // 当前件仍在列标「穿着」，其余连衣裙不进候选。
        val odd = TryOnSlotState.fromOutfit(
            outfit().copy(
                items = listOf(
                    item("top", Category.TOP),
                    item("dress", Category.DRESS),
                ),
            ),
        )
        assertEquals(
            listOf("dress", "bottom"),
            tryOnSlotCandidates(MatchSlot.BOTTOM, pool, odd)
                .map { it.id },
        )
        // 连衣裙在场且上衣空着：上衣候选为空，不拼叠穿。
        val dressOnly = TryOnSlotState.fromOutfit(
            outfit().copy(items = listOf(item("dress", Category.DRESS))),
        )
        assertTrue(
            tryOnSlotCandidates(MatchSlot.TOP, pool, dressOnly).isEmpty(),
        )
    }

    @Test fun manualInstructionNamesOmittedSlots() {
        val request = TryOnRequest(
            id = "tryon-0123abcd",
            createdAtMillis = 1L,
            outfitId = "outfit-1",
            itemNames = listOf("针织打底", "直筒西裤"),
            itemIds = listOf("top", "bottom"),
            omittedSlotLabels = listOf("外套", "鞋"),
        )
        val text = TryOnManualQueue.instructionText(
            request, isDemo = false, hasRealPhotos = true,
        )
        assertTrue(text.contains("不穿外套、鞋"))
        assertTrue(text.contains("不要生成"))
        assertFalse(text.contains("乐福鞋"))
        // 没空槽时不加这句，旧文案不变。
        val full = TryOnManualQueue.instructionText(
            request.copy(omittedSlotLabels = emptyList()),
            isDemo = false, hasRealPhotos = true,
        )
        assertFalse(full.contains("不穿"))
    }

    @Test fun semiAutoNoteNamesOmittedSlotsWithinCap() {
        val note = TryOnSemiAuto.photoOrderNote(
            itemNames = listOf("针织打底", "直筒西裤"),
            labels = listOf("人物照", "针织打底·封面", "直筒西裤·封面"),
            omittedSlotLabels = listOf("外套", "鞋"),
        )
        assertTrue(note.contains("不穿外套、鞋"))
        assertTrue(note.contains("不要生成"))
        assertTrue(note.contains("针织打底·封面"))
        // 长标注截断时不穿说明在前，不被截掉；总长不超 Worker 上限。
        val longNote = TryOnSemiAuto.photoOrderNote(
            itemNames = List(6) { "很长的单品名字".repeat(6) },
            labels = List(7) { "很长的单品名字".repeat(6) + "·封面" },
            omittedSlotLabels = listOf("外套", "上衣", "下装", "鞋"),
        )
        assertTrue(longNote.length <= 200)
        assertTrue(longNote.contains("不穿外套、上衣、下装、鞋"))
        // meta JSON 同样带不穿说明。
        val meta = TryOnSemiAuto.metaJson(
            requestId = "tryon-0123abcd",
            outfitId = "outfit-1",
            itemNames = listOf("针织打底"),
            photos = listOf(
                TryOnSemiAuto.UploadPhoto(
                    "person", byteArrayOf(1), label = "人物照",
                ),
                TryOnSemiAuto.UploadPhoto(
                    "item", byteArrayOf(2), label = "针织打底·封面",
                ),
            ),
            deviceId = "device-0123456789abcdef",
            omittedSlotLabels = listOf("鞋"),
        )
        assertTrue(meta.contains("不穿鞋"))
    }

    @Test fun requestStoreRoundTripsOmittedLabelsAndReadsOldRows() {
        val dir = Files.createTempDirectory("tryon-slot-684").toFile()
        try {
            val store = TryOnQueueStore(dir)
            val request = TryOnRequest(
                id = "tryon-0123abcd",
                createdAtMillis = 1L,
                outfitId = "outfit-1",
                itemNames = listOf("针织打底"),
                itemIds = listOf("top"),
                omittedSlotLabels = listOf("外套", "鞋"),
            )
            store.upsert(request)
            assertEquals(
                listOf("外套", "鞋"),
                store.load().single().omittedSlotLabels,
            )
            // 旧记录没有 omittedSlotLabels 字段，解码为空表不丢记录。
            val queueDir = java.io.File(dir, TryOnQueueStore.QUEUE_DIR)
            java.io.File(queueDir, TryOnQueueStore.QUEUE_FILE).writeText(
                """{"id":"tryon-89abcdef","createdAtMillis":2,""" +
                    """"outfitId":"outfit-1","itemNames":["针织打底"],""" +
                    """"itemIds":["top"],"status":"pending",""" +
                    """"resultPath":null,"failureReason":null}""" + "\n",
            )
            val old = store.load().single()
            assertEquals("tryon-89abcdef", old.id)
            assertTrue(old.omittedSlotLabels.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class TryOnSlotOps684UiTest {
    @get:Rule
    val composeRule =
        createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun pool(): List<TodayItem> =
        demoTodayOutfits.flatMap { it.items }.distinctBy { it.id }

    private fun setTryOn() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                TryOnScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = TryOnUiState.Content(
                        listOf(demoTodayOutfits.first()),
                    ),
                    isDemo = true,
                    slotCandidates = { pool() },
                )
            }
        }
    }

    @Test fun cardsShowSlotOnlyAndNoStatusLine() {
        setTryOn()
        for (label in listOf("外套", "上衣", "下装", "鞋")) {
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        // 卡片不显示衣服名称，状态文字行已删。
        composeRule.onNodeWithText("羊绒大衣").assertDoesNotExist()
        composeRule.onNodeWithText("乐福鞋").assertDoesNotExist()
        composeRule.onNodeWithText("可以生成这套的上身效果")
            .assertDoesNotExist()
        composeRule.onNodeWithText("开始试穿").assertIsDisplayed()
    }

    @Test fun removeShowsEmptySlotAndUndoRestores() {
        setTryOn()
        composeRule.onNodeWithContentDescription("不穿鞋").performClick()
        composeRule.onNodeWithContentDescription("鞋，空着，点按加一件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("已不穿鞋").assertIsDisplayed()
        composeRule.onNodeWithText("撤销").performClick()
        composeRule.onNodeWithContentDescription("不穿鞋").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("鞋，空着，点按加一件")
            .assertDoesNotExist()
    }

    @Test fun staleUndoDoesNotOverwriteLaterPick() {
        // 终审 P2：叉掉外套后加回另一件，旧撤销失效，
        // 不覆盖后续选择。
        setTryOn()
        composeRule.onNodeWithContentDescription("不穿外套")
            .performClick()
        composeRule
            .onNodeWithContentDescription("外套，空着，点按加一件")
            .performClick()
        composeRule.onNodeWithText("米色风衣").performClick()
        composeRule
            .onNodeWithContentDescription("外套，米色风衣，点按换一件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("撤销").performClick()
        composeRule
            .onNodeWithContentDescription("外套，米色风衣，点按换一件")
            .assertIsDisplayed()
    }

    @Test fun tapCardOpensPickerAndTapItemSwaps() {
        setTryOn()
        composeRule.onNodeWithContentDescription("外套，羊绒大衣，点按换一件")
            .performClick()
        composeRule.onNodeWithText("穿着").assertIsDisplayed()
        composeRule.onNodeWithText("羊绒大衣").assertIsDisplayed()
        composeRule.onNodeWithText("米色风衣").performClick()
        // 换上并返回试穿页。
        composeRule.onNodeWithContentDescription("外套，米色风衣，点按换一件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("开始试穿").assertIsDisplayed()
    }

    @Test fun tapEmptySlotAddsBackAndAllEmptyDisablesPrimary() {
        setTryOn()
        for (label in listOf("外套", "上衣", "下装", "鞋")) {
            composeRule.onNodeWithContentDescription("不穿$label")
                .performClick()
        }
        composeRule.onNodeWithContentDescription("开始试穿")
            .assertIsNotEnabled()
        // 点空槽进该类别页挑一件加回，主按钮恢复可用。
        composeRule.onNodeWithContentDescription("鞋，空着，点按加一件")
            .performClick()
        composeRule.onNodeWithText("乐福鞋").performClick()
        composeRule.onNodeWithContentDescription("开始试穿").assertIsEnabled()
    }
}
