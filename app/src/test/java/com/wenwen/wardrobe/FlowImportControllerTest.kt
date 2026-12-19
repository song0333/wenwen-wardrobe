package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.CaptureSource
import com.wenwen.wardrobe.ui.flowimport.FlowImportController
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 16/17 纯逻辑：分流、部分失败、草稿、必填两项、跳过队列、直入库纠正。 */
class FlowImportControllerTest {

    private fun shot(id: String, status: ShotStatus, confidence: Float? = null) =
        CapturedShot(id = id, label = id, status = status, confidence = confidence)

    @Test fun finishSplitsDirectPendingAndFailed() {
        val c = FlowImportController(
            listOf(
                shot("a", ShotStatus.READY, 0.96f),
                shot("b", ShotStatus.READY, 0.82f),
                shot("c", ShotStatus.RECOGNIZING),
                shot("d", ShotStatus.FAILED),
            ),
        )
        val summary = c.finish()
        assertEquals(listOf("a"), summary.directImported.map { it.id })
        assertEquals(listOf("b", "c"), summary.pending.map { it.id })
        assertEquals(listOf("d"), summary.failed.map { it.id })
        assertTrue(summary.hasPartialFailure)
        assertEquals(4, summary.total)
    }

    @Test fun copyFailureNeverCountsAsImported() {
        val c = FlowImportController(listOf(shot("a", ShotStatus.RECOGNIZING)))
        c.recognitionFailed("a", "照片复制失败，空间不足")
        val summary = c.finish()
        assertTrue(summary.directImported.isEmpty())
        assertEquals("照片复制失败，空间不足", summary.failed.single().failureReason)
    }

    @Test fun retryOnlyFailedKeepsSuccess() {
        val c = FlowImportController(
            listOf(
                shot("a", ShotStatus.READY, 0.96f),
                shot("b", ShotStatus.FAILED),
                shot("c", ShotStatus.FAILED),
            ),
        )
        assertEquals(2, c.retryFailed())
        assertEquals(ShotStatus.READY, c.shots[0].status)
        assertEquals(0.96f, c.shots[0].confidence)
        assertEquals(2, c.recognizingCount)
        assertFalse(c.hasFailure)
    }

    @Test fun captureRemoveAndDraftRestore() {
        val c = FlowImportController(source = CaptureSource.ALBUM)
        assertFalse(c.needsDraftOnExit)
        c.capture(shot("a", ShotStatus.READY, 0.5f))
        c.capture(shot("b", ShotStatus.RECOGNIZING))
        assertTrue(c.needsDraftOnExit)
        assertEquals(2, c.recognizingCount)
        assertTrue(c.removeShot("a"))
        assertFalse(c.removeShot("a"))
        val restored = FlowImportController.fromDraft(c.toDraft())
        assertEquals(CaptureSource.ALBUM, restored.source)
        assertEquals(listOf("b"), restored.shots.map { it.id })
    }

    private fun pending(
        id: String,
        category: Category? = Category.TOP,
        seasons: Set<Season> = setOf(Season.SPRING),
        uncertain: Set<PendingField> = emptySet(),
    ) = PendingItem(
        id = id,
        name = id,
        aiLine = id,
        confidencePercent = 82,
        categoryLabel = "上衣 · 针织衫",
        category = category,
        seasons = seasons,
        uncertainFields = uncertain,
    )

    @Test fun requiredThreeFieldsGateConfirm() {
        val incomplete = PendingConfirmController(
            listOf(pending("a", category = null, seasons = emptySet())),
        )
        assertFalse(incomplete.current!!.canConfirm)
        assertEquals(
            listOf(PendingField.CATEGORY, PendingField.SEASON),
            incomplete.current!!.missingFields,
        )
        assertFalse(incomplete.confirmCurrent())
        assertEquals(1, incomplete.remaining)

        incomplete.updateCategory(Category.TOP, "上衣 · 针织衫")
        incomplete.toggleSeason(Season.AUTUMN)
        assertTrue(incomplete.current!!.canConfirm)
        assertTrue(incomplete.confirmCurrent())
        assertEquals(0, incomplete.remaining)
        assertEquals(listOf("a"), incomplete.confirmed.map { it.id })
    }

    @Test fun editingFieldClearsItsUncertainMarkOnly() {
        val c = PendingConfirmController(
            listOf(
                pending(
                    "a",
                    uncertain = setOf(PendingField.SEASON, PendingField.CATEGORY),
                ),
            ),
        )
        c.toggleSeason(Season.AUTUMN)
        assertEquals(setOf(PendingField.CATEGORY), c.current!!.uncertainFields)
        c.updateCategory(Category.TOP, "上衣 · 针织衫")
        assertTrue(c.current!!.uncertainFields.isEmpty())
    }

    @Test fun skipKeepsItemInQueue() {
        val c = PendingConfirmController(listOf(pending("a"), pending("b"), pending("c")))
        assertTrue(c.skipCurrent())
        assertEquals(listOf("b", "c", "a"), c.queue.map { it.id })
        assertTrue(c.confirmed.isEmpty())
        val single = PendingConfirmController(listOf(pending("a")))
        assertFalse(single.skipCurrent())
        assertEquals(1, single.remaining)
    }

    @Test fun correctDirectImportedRequeuesAtFront() {
        val c = PendingConfirmController(listOf(pending("b")))
        c.correctDirectImported(pending("a"))
        assertEquals(listOf("a", "b"), c.queue.map { it.id })
        assertTrue(c.confirmCurrent())
        c.correctDirectImported(c.confirmed.single())
        assertEquals("a", c.current!!.id)
        assertTrue(c.confirmed.isEmpty())
    }

    @Test fun blankNameBlocksConfirmAndNameEditFixes() {
        val c = PendingConfirmController(
            listOf(pending("a").copy(name = "")),
        )
        assertFalse(c.current!!.canConfirm)
        assertEquals(listOf(PendingField.NAME), c.current!!.missingFields)
        c.updateName("米白针织开衫")
        assertTrue(c.current!!.canConfirm)
        c.updateName("  ")
        assertFalse(c.current!!.canConfirm)
    }

    @Test fun categoryPickSetsSubcategoryAsUserEdit() {
        val c = PendingConfirmController(listOf(pending("a")))
        c.updateCategoryAndSubcategory(
            Category.TOP, "上衣 · 针织开衫",
            com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN, 123L,
        )
        val item = c.current!!
        assertEquals(
            com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
            item.tagParams!!.subcategory,
        )
        assertTrue(item.tagParams!!.isUserEdited("subcategory"))
        assertEquals("上衣 · 针织开衫", item.categoryLabel)
    }

    @Test fun seasonToggleOffBlocksConfirm() {
        val c = PendingConfirmController(listOf(pending("a")))
        c.toggleSeason(Season.SPRING)
        assertFalse(c.current!!.canConfirm)
        assertEquals(listOf(PendingField.SEASON), c.current!!.missingFields)
    }
}
