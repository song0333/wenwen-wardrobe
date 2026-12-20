package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.flowimport.IntakeCodec
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingFilter
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.filterPendingItems
import com.wenwen.wardrobe.ui.flowimport.pendingCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #234 待确认总览：筛选计数、缺必填置顶、删除撤销、上一件下一件。 */
class PendingOverviewControllerTest {
    private fun pending(
        id: String,
        category: Category? = Category.TOP,
        seasons: Set<Season> = setOf(Season.SPRING),
        uncertain: Set<PendingField> = emptySet(),
        photoHash: String? = null,
        name: String = id,
    ) = PendingItem(
        id = id,
        name = name,
        aiLine = id,
        confidencePercent = 82,
        categoryLabel = "上衣 · 针织衫",
        category = category,
        seasons = seasons,
        uncertainFields = uncertain,
        photoHash = photoHash,
    )

    @Test fun countsOverlapAndMissingRequiredFirst() {
        val items = listOf(
            pending("ok"),
            pending("low", uncertain = setOf(PendingField.SEASON)),
            pending("missing", category = null, uncertain = setOf(PendingField.CATEGORY)),
            pending("dup1", photoHash = "a".repeat(64)),
            pending("dup2", photoHash = "a".repeat(64)),
        )
        val counts = pendingCounts(items)
        assertEquals(5, counts.all)
        assertEquals(2, counts.lowConfidence)
        assertEquals(1, counts.missingRequired)
        assertEquals(2, counts.conflict)
        // 缺必填置顶，其次低把握，其余保持队列顺序
        assertEquals(
            listOf("missing", "low", "ok", "dup1", "dup2"),
            filterPendingItems(items, PendingFilter.ALL).map { it.id },
        )
        assertEquals(
            listOf("missing", "low"),
            filterPendingItems(items, PendingFilter.LOW_CONFIDENCE).map { it.id },
        )
        assertEquals(
            listOf("dup1", "dup2"),
            filterPendingItems(items, PendingFilter.CONFLICT).map { it.id },
        )
        // 删掉重复件后冲突自动消除
        assertEquals(0, pendingCounts(items.dropLast(1)).conflict)
    }

    @Test fun selectAndEditOnlySelectedItem() {
        val c = PendingConfirmController(listOf(pending("a"), pending("b"), pending("c")))
        assertTrue(c.select("b"))
        c.updateName("改名")
        assertEquals("a", c.queue[0].name)
        assertEquals("改名", c.queue[1].name)
        assertEquals("b", c.current!!.id)
        assertFalse(c.select("missing"))
    }

    @Test fun moveInOrderClampsAtEnds() {
        val c = PendingConfirmController(listOf(pending("a"), pending("b"), pending("c")))
        val order = listOf("c", "a", "b")
        assertTrue(c.select("c"))
        assertFalse(c.moveIn(order, -1))
        assertTrue(c.moveIn(order, 1))
        assertEquals("a", c.current!!.id)
        assertTrue(c.moveIn(order, 1))
        assertFalse(c.moveIn(order, 1))
        assertEquals("b", c.current!!.id)
    }

    @Test fun deleteSelectsNextAndUndoRestoresOriginalSpot() {
        val c = PendingConfirmController(
            listOf(pending("a"), pending("b"), pending("c"), pending("d")),
        )
        val order = listOf("a", "b", "c", "d")
        val deleted = c.deleteById("b", order)!!
        assertEquals(listOf("a", "c", "d"), c.queue.map { it.id })
        assertEquals("c", c.current!!.id)
        assertEquals(1, c.sessionDeletedCount)
        // 期间确认掉 a，撤销仍插回 c 之前，不按旧下标错位
        assertTrue(c.confirmById("a"))
        assertTrue(c.undoDelete(deleted))
        assertEquals(listOf("b", "c", "d"), c.queue.map { it.id })
        assertEquals("b", c.current!!.id)
        assertEquals(0, c.sessionDeletedCount)
        assertFalse(c.undoDelete(deleted))
    }

    @Test fun deleteLastSelectsPreviousAndDeleteAllEmpties() {
        val c = PendingConfirmController(listOf(pending("a"), pending("b")))
        c.deleteById("b", listOf("a", "b"))
        assertEquals("a", c.current!!.id)
        c.deleteById("a", listOf("a"))
        assertEquals(0, c.remaining)
        assertEquals(2, c.sessionDeletedCount)
    }

    @Test fun fiftyItemsFilterAndCounts() {
        val items = (1..50).map { i ->
            pending(
                "p$i",
                category = if (i % 5 == 0) null else Category.TOP,
                uncertain = if (i % 2 == 0) setOf(PendingField.SEASON) else emptySet(),
            )
        }
        val counts = pendingCounts(items)
        assertEquals(50, counts.all)
        assertEquals(25, counts.lowConfidence)
        assertEquals(10, counts.missingRequired)
        val visible = filterPendingItems(items, PendingFilter.ALL)
        assertEquals(50, visible.size)
        assertTrue(visible.take(10).all { it.missingFields.isNotEmpty() })
    }

    @Test fun batchDeleteUndoRestoresOrderAndCounts() {
        val c = PendingConfirmController(listOf(pending("a"), pending("b"), pending("c"), pending("d")))
        val deleted = c.batchDelete(setOf("b", "d", "missing-id"))
        assertEquals(listOf("b", "d"), deleted.map { it.item.id })
        assertEquals(listOf("a", "c"), c.queue.map { it.id })
        assertEquals(2, c.sessionDeletedCount)
        assertEquals(2, c.undoBatchDelete(deleted))
        assertEquals(listOf("a", "b", "c", "d"), c.queue.map { it.id })
        assertEquals(0, c.sessionDeletedCount)
        // 重复撤销不重复插入
        assertEquals(0, c.undoBatchDelete(deleted))
        assertEquals(4, c.queue.size)
    }

    @Test fun batchConfirmUndoRestoresOrderAndIdempotent() {
        val c = PendingConfirmController(
            listOf(pending("a"), pending("b"), pending("c"), pending("d")),
        )
        val snapshots = c.batchConfirmSnapshots(setOf("b", "d"))
        snapshots.forEach { assertTrue(c.confirmById(it.item.id)) }
        assertEquals(listOf("a", "c"), c.queue.map { it.id })
        assertEquals(2, c.confirmed.size)
        assertEquals(2, c.restoreConfirmedBatch(snapshots))
        assertEquals(listOf("a", "b", "c", "d"), c.queue.map { it.id })
        assertTrue(c.confirmed.isEmpty())
        // 重复撤销不重复插入
        assertEquals(0, c.restoreConfirmedBatch(snapshots))
        assertEquals(4, c.queue.size)
    }

    @Test fun batchConfirmableSkipsMissingRequired() {
        val c = PendingConfirmController(
            listOf(pending("ok"), pending("nocat", category = null), pending("noseason", seasons = emptySet())),
        )
        assertEquals(
            listOf("ok"),
            c.batchConfirmable(setOf("ok", "nocat", "noseason")).map { it.id },
        )
    }

    /** Issue #296 ready gate：中置信必填未核对不进批量，接受原值后才 ready。 */
    @Test fun batchGateSkipsUnverifiedRequiredUntilAccepted() {
        val mid = pending("mid", uncertain = setOf(PendingField.SEASON))
        val c = PendingConfirmController(listOf(pending("ok"), mid))
        assertFalse(mid.isReadyForBatch)
        assertEquals(listOf(PendingField.SEASON), mid.unverifiedRequiredFields)
        assertEquals(listOf("ok"), c.batchConfirmable(setOf("ok", "mid")).map { it.id })
        val preview = c.batchPreview()
        assertEquals(1, preview.readyCount)
        assertEquals(1, preview.skipCount)
        assertEquals(0, preview.missingCount)
        assertEquals(1, preview.unverifiedCount)
        // 接受原值：值不变，标记清除、来源记朋友修改，变 ready。
        assertTrue(c.select("mid"))
        assertTrue(c.acceptRequiredField(PendingField.SEASON, editedAt = 123L))
        val accepted = c.current!!
        assertEquals(setOf(Season.SPRING), accepted.seasons)
        assertTrue(accepted.uncertainFields.isEmpty())
        assertEquals(
            ParamSource.USER,
            accepted.tagParams!!.source[TagParamField.SEASONS],
        )
        assertTrue(accepted.isReadyForBatch)
        // 已核对再接受返回 false，不重复记。
        assertFalse(c.acceptRequiredField(PendingField.SEASON, editedAt = 124L))
        // 接受原值落盘往返不回退（复用队列格式，无新字段）。
        val decoded = IntakeCodec.decodePending(IntakeCodec.encodePending(accepted))
        assertEquals(accepted, decoded)
        assertTrue(decoded.isReadyForBatch)
    }

    /** 季节缺失暂不确定留队列：算缺必填不算未核对，接受原值不放行。 */
    @Test fun missingSeasonIsNotAcceptable() {
        val item = pending(
            "noseason",
            seasons = emptySet(),
            uncertain = setOf(PendingField.SEASON),
        )
        val c = PendingConfirmController(listOf(item))
        assertEquals(listOf(PendingField.SEASON), item.missingFields)
        assertTrue(item.unverifiedRequiredFields.isEmpty())
        assertFalse(c.acceptRequiredField(PendingField.SEASON))
        assertFalse(item.isReadyForBatch)
        val preview = c.batchPreview()
        assertEquals(1, preview.missingCount)
        assertEquals(0, preview.unverifiedCount)
    }

    /** 品类行含子品类：只有子品类中置信也拦批量，接受品类一并核对。 */
    @Test fun subcategoryUnverifiedBlocksBatchUntilCategoryAccepted() {
        val item = pending("sub").copy(
            tagParams = ItemTagParams(
                subcategory = Subcategory.KNIT_TOP,
                confidence = mapOf(TagParamField.SUBCATEGORY to 0.8),
                uncertainFields = setOf(TagParamField.SUBCATEGORY),
                source = mapOf(TagParamField.SUBCATEGORY to ParamSource.MODEL),
            ),
        )
        assertEquals(listOf(PendingField.CATEGORY), item.unverifiedRequiredFields)
        assertFalse(item.isReadyForBatch)
        val c = PendingConfirmController(listOf(item))
        assertTrue(c.acceptRequiredField(PendingField.CATEGORY, editedAt = 9L))
        val accepted = c.current!!
        assertEquals(Subcategory.KNIT_TOP, accepted.tagParams!!.subcategory)
        assertTrue(accepted.tagParams.uncertainFields.isEmpty())
        assertEquals(
            ParamSource.USER,
            accepted.tagParams.source[TagParamField.SUBCATEGORY],
        )
        assertTrue(accepted.isReadyForBatch)
    }

    /** 徽标只计必填加预填层：高级层不计，身份层重复标记不双计。 */
    @Test fun reviewBadgeCountsRequiredAndPrefillOnly() {
        val item = pending("badge", uncertain = setOf(PendingField.SEASON)).copy(
            tagParams = ItemTagParams(
                colorFamily = ColorFamily.PINK,
                warmth = 3,
                styleTags = listOf(StyleTag.GENTLE),
                uncertainFields = setOf(
                    TagParamField.SEASONS,
                    TagParamField.COLOR_FAMILY,
                    TagParamField.WARMTH,
                    // 高级层与未预填字段不进徽标。
                    TagParamField.MATERIAL_LOOK,
                    TagParamField.PATTERN,
                ),
            ),
        )
        // 季节 1 + 色系 1 + 保暖度 1 = 3。
        assertEquals(3, item.reviewBadgeCount)
        assertEquals(3, item.lowConfidenceCount)
        // 预填层拿不准可跳过，不拦批量；必填季节未核对才拦。
        assertFalse(item.isReadyForBatch)
        val c = PendingConfirmController(listOf(item))
        assertTrue(c.acceptRequiredField(PendingField.SEASON, editedAt = 1L))
        assertTrue(c.current!!.isReadyForBatch)
        assertEquals(2, c.current!!.reviewBadgeCount)
    }

    /** 总览速览：季节、色系、风格；没填的不编，季节缺失明示待定。 */
    @Test fun overviewGlanceShowsSeasonColorStyle() {
        val item = pending(
            "glance",
            seasons = setOf(Season.SPRING, Season.AUTUMN),
        ).copy(
            tagParams = ItemTagParams(
                colorFamily = ColorFamily.BEIGE_BROWN,
                styleTags = listOf(StyleTag.GENTLE, StyleTag.CASUAL, StyleTag.RETRO),
            ),
        )
        assertEquals("春秋 · 米棕 · 温柔/休闲", item.overviewGlance)
        assertEquals(
            "季节待定",
            pending("bare", seasons = emptySet()).overviewGlance,
        )
    }
}
