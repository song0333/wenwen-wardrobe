package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.flowimport.BatchSeasonSkipReason
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.buildBatchSeasonPreview
import com.wenwen.wardrobe.ui.flowimport.seasonSetLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #239 批量改季节预览：跳过朋友改过的件，已是目标单列，未选不动。 */
class PendingBatchSeasonTest {
    private fun item(
        id: String,
        seasons: Set<Season>,
        userEdited: Boolean = false,
    ) = PendingItem(
        id = id,
        name = "衣服$id",
        aiLine = "",
        confidencePercent = 80,
        categoryLabel = "上衣",
        seasons = seasons,
        tagParams = if (userEdited) {
            ItemTagParams(source = mapOf(TagParamField.SEASONS to ParamSource.USER))
        } else {
            ItemTagParams(source = mapOf(TagParamField.SEASONS to ParamSource.MODEL))
        },
    )

    @Test fun previewSkipsUserEditedAndAlreadyTarget() {
        val queue = listOf(
            item("a", setOf(Season.SPRING)),
            item("b", setOf(Season.SUMMER), userEdited = true),
            item("c", setOf(Season.AUTUMN)),
            item("d", setOf(Season.WINTER)),
        )
        val preview = buildBatchSeasonPreview(
            queue, setOf("a", "b", "c"), setOf(Season.AUTUMN),
        )
        assertEquals(listOf("a"), preview.changes.map { it.item.id })
        assertEquals(setOf(Season.SPRING), preview.changes[0].from)
        assertEquals(setOf(Season.AUTUMN), preview.changes[0].to)
        assertEquals(2, preview.skips.size)
        assertEquals(
            BatchSeasonSkipReason.USER_EDITED,
            preview.skips.first { it.item.id == "b" }.reason,
        )
        assertEquals(
            BatchSeasonSkipReason.ALREADY_TARGET,
            preview.skips.first { it.item.id == "c" }.reason,
        )
        assertEquals(1, preview.userEditedSkipCount)
        assertEquals(1, preview.alreadyTargetCount)
        assertEquals(3, preview.selectedCount)
    }

    @Test fun userEditedAlreadyTargetStillCountsAsUserSkip() {
        val queue = listOf(item("a", setOf(Season.AUTUMN), userEdited = true))
        val preview = buildBatchSeasonPreview(queue, setOf("a"), setOf(Season.AUTUMN))
        assertTrue(preview.changes.isEmpty())
        assertEquals(BatchSeasonSkipReason.USER_EDITED, preview.skips[0].reason)
    }

    @Test fun emptySeasonsCanBeFilledAndLabelOrdersSeasons() {
        val queue = listOf(item("a", emptySet()))
        val preview = buildBatchSeasonPreview(
            queue, setOf("a"), setOf(Season.WINTER, Season.SPRING),
        )
        assertEquals(1, preview.changes.size)
        assertEquals("未填", seasonSetLabel(emptySet()))
        assertEquals("春冬", seasonSetLabel(setOf(Season.WINTER, Season.SPRING)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyTargetRejected() {
        buildBatchSeasonPreview(listOf(item("a", setOf(Season.SPRING))), setOf("a"), emptySet())
    }
}
