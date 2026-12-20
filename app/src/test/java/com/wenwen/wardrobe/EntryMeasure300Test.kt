package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #300 测量口径单测：20 件合成夹具只验计数与分流判定，
 * 与 scripts/entry-measure-300.py 共用同一组数值（ready 14、
 * 跳过 6=缺必填 3+待核对 3、重叠 1、徽标上限 2、点击估算 18）。
 * 合成夹具不代表真机达成 ≤2 分钟/点击 ≤25/高置信批量 ≥90%，
 * 真机结论只认 docs/ENTRY-MEASURE-300.md 的实测记录。
 */
class EntryMeasure300Test {

    private fun item(
        id: String,
        confidencePercent: Int,
        category: Category? = Category.TOP,
        name: String = "样本$id",
        seasons: Set<Season> = setOf(Season.SPRING),
        uncertain: Set<PendingField> = emptySet(),
        params: ItemTagParams? = null,
    ) = PendingItem(
        id = id,
        name = name,
        aiLine = "样本",
        confidencePercent = confidencePercent,
        categoryLabel = if (category == null) "请选择品类" else "上衣",
        category = category,
        seasons = seasons,
        uncertainFields = uncertain,
        photoHash = id.hashCode().toString().padStart(64, '0').take(64),
        tagParams = params,
    )

    private fun prefillUncertain(vararg fields: String) = ItemTagParams(
        colorFamily = ColorFamily.NEUTRAL,
        pattern = Pattern.SOLID,
        silhouette = Silhouette.FITTED,
        styleTags = listOf(StyleTag.CASUAL),
        uncertainFields = fields.toSet(),
    )

    private fun fixture20(): List<PendingItem> {
        val high = (1..14).map { n ->
            item(
                id = "high-%02d".format(n),
                confidencePercent = 95,
                params = if (n <= 2) {
                    prefillUncertain(TagParamField.COLOR_FAMILY)
                } else {
                    null
                },
            )
        }
        val rest = listOf(
            item(
                "mid-season", 82,
                uncertain = setOf(PendingField.SEASON),
            ),
            item(
                "mid-category-name", 80,
                uncertain = setOf(PendingField.CATEGORY, PendingField.NAME),
            ),
            item(
                "mid-season-prefill", 85,
                uncertain = setOf(PendingField.SEASON),
                params = prefillUncertain(TagParamField.COLOR_FAMILY),
            ),
            item("missing-season-a", 60, seasons = emptySet()),
            item(
                "missing-season-b", 65,
                seasons = emptySet(),
                uncertain = setOf(PendingField.NAME),
            ),
            item(
                "missing-category-season", 55,
                category = null,
                seasons = emptySet(),
            ),
        )
        return high + rest
    }

    @Test fun fixtureCountsMatchMeasureScript() {
        val items = fixture20()
        assertEquals(20, items.size)
        val controller = PendingConfirmController(items)
        val preview = controller.batchPreview()
        assertEquals(14, preview.readyCount)
        assertEquals(6, preview.skipCount)
        assertEquals(3, preview.missingCount)
        assertEquals(3, preview.unverifiedCount)
        val overlap = items.count {
            it.missingFields.isNotEmpty() && it.unverifiedRequiredFields.isNotEmpty()
        }
        assertEquals(1, overlap)
        val high = items.filter { it.confidencePercent >= 90 }
        assertEquals(14, high.size)
        assertEquals(14, high.count { it.isReadyForBatch })
        assertEquals(2, items.maxOf { it.reviewBadgeCount })
        assertTrue(items.all { it.reviewBadgeCount <= 4 })
        // 点击估算模型与脚本同式：批量 1 + 点开剩余第一件 1 +
        // 每件剩余（补齐/核对点击 + 确认 1）。
        val missingClicks = mapOf(
            PendingField.CATEGORY to 2,
            PendingField.NAME to 1,
            PendingField.SEASON to 1,
        )
        val rest = items.filter { !it.isReadyForBatch }
        val estimated = 1 + 1 + rest.sumOf { pending ->
            pending.missingFields.sumOf { missingClicks.getValue(it) } +
                pending.unverifiedRequiredFields.size + 1
        }
        assertEquals(18, estimated)
    }

    @Test fun mediumUnverifiedAndMissingSeasonStayOutOfBatch() {
        val items = fixture20()
        val controller = PendingConfirmController(items)
        val confirmableIds = controller.batchConfirmable(items.map { it.id }.toSet())
            .map { it.id }
        assertTrue(confirmableIds.all { it.startsWith("high-") })
        assertFalse("mid-season" in confirmableIds)
        assertFalse("missing-season-a" in confirmableIds)
        // 中置信必填逐项核对无误后才 ready；季节缺失不核对、不入库，
        // 留在队列等逐件补（Issue #300 分流口径）。
        assertTrue(controller.select("mid-category-name"))
        assertTrue(controller.acceptRequiredField(PendingField.CATEGORY))
        assertFalse(controller.current!!.isReadyForBatch)
        assertTrue(controller.acceptRequiredField(PendingField.NAME))
        assertTrue(controller.current!!.isReadyForBatch)
        assertTrue(controller.select("missing-season-a"))
        assertFalse(controller.acceptRequiredField(PendingField.SEASON))
        assertFalse(controller.current!!.canConfirm)
        assertEquals(
            listOf(PendingField.SEASON),
            controller.current!!.missingFields,
        )
    }

    @Test fun badgeOverFourIsDetectableNotSilentlyCapped() {
        // 徽标上限 4 是测量目标不是代码截断：预填层多项拿不准时
        // 计数如实超 4，实测脚本据此判不达标，不许藏数。
        val item = item(
            "badge-over", 82,
            uncertain = setOf(PendingField.SEASON),
            params = prefillUncertain(
                TagParamField.COLOR_FAMILY,
                TagParamField.PATTERN,
                TagParamField.SILHOUETTE,
                TagParamField.STYLE_TAGS,
            ),
        )
        assertEquals(5, item.reviewBadgeCount)
        assertTrue(item.reviewBadgeCount > 4)
    }
}
