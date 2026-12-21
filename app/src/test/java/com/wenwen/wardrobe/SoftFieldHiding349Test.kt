package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.Thickness
import com.wenwen.wardrobe.ui.tagparams.moreParamCounts
import com.wenwen.wardrobe.ui.tagparams.moreParamSpecs
import com.wenwen.wardrobe.ui.tagparams.paramSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 软禁字段按品类隐藏（Issue #349 D2）：矩阵以 MUSE-IMPORT-SPEC
 * 参数适用表为准，无值默认隐藏，已有值露行告警不静默丢弃，
 * 手填不被约束，计数同步。
 */
class SoftFieldHiding349Test {

    @Test fun softFieldsFollowMatrix() {
        val thickness = paramSpec(TagParamField.THICKNESS)
        val warmth = paramSpec(TagParamField.WARMTH)
        listOf(thickness, warmth).forEach { spec ->
            assertTrue(spec.appliesTo(Category.TOP))
            assertTrue(spec.appliesTo(Category.SHOES))
            assertTrue(spec.appliesTo(Category.ACCESSORY))
            assertFalse(spec.appliesTo(Category.BAG))
            assertFalse(spec.appliesTo(Category.OTHER))
        }
        listOf(
            TagParamField.CAN_LAYER_INNER,
            TagParamField.CAN_LAYER_OUTER,
        ).forEach { field ->
            val spec = paramSpec(field)
            assertTrue(spec.appliesTo(Category.TOP))
            assertTrue(spec.appliesTo(Category.DRESS))
            assertTrue(spec.appliesTo(Category.OUTERWEAR))
            assertFalse(spec.appliesTo(Category.BOTTOM))
            assertFalse(spec.appliesTo(Category.SHOES))
            assertFalse(spec.appliesTo(Category.BAG))
        }
        val waist = paramSpec(TagParamField.NEEDS_WAIST_DEFINITION)
        assertTrue(waist.appliesTo(Category.TOP))
        assertTrue(waist.appliesTo(Category.BOTTOM))
        assertTrue(waist.appliesTo(Category.DRESS))
        assertFalse(waist.appliesTo(Category.OUTERWEAR))
        assertFalse(waist.appliesTo(Category.BAG))
    }

    @Test fun emptySoftFieldsHiddenEvenShowAll() {
        val specs = moreParamSpecs(
            Category.BAG, ItemTagParams(), emptySet(), showAll = true,
        )
        val fields = specs.map { it.field }
        assertFalse(TagParamField.THICKNESS in fields)
        assertFalse(TagParamField.WARMTH in fields)
        assertFalse(TagParamField.CAN_LAYER_INNER in fields)
        assertFalse(TagParamField.NEEDS_WAIST_DEFINITION in fields)
        // 适用字段照常露
        assertTrue(TagParamField.BAG_SHAPE in fields)
    }

    @Test fun existingSoftValueShownWithCheckCount() {
        val params = ItemTagParams(thickness = Thickness.THICK, warmth = 3)
        val specs = moreParamSpecs(
            Category.BAG, params, emptySet(), showAll = false,
        )
        val fields = specs.map { it.field }
        assertTrue(TagParamField.THICKNESS in fields)
        assertTrue(TagParamField.WARMTH in fields)
        val (filled, check) = moreParamCounts(Category.BAG, params, emptySet())
        assertEquals(2, filled)
        assertEquals(2, check)
    }

    @Test fun applicableValueNotCountedAsCheck() {
        val params = ItemTagParams(thickness = Thickness.THICK)
        val (filled, check) = moreParamCounts(Category.TOP, params, emptySet())
        assertEquals(1, filled)
        assertEquals(0, check)
    }

    /** 硬禁字段已有值不露行编辑，硬禁口径不变（Issue #349）。 */
    @Test fun hardBannedValueNotShown() {
        val params = ItemTagParams(sleeveLength = SleeveLength.LONG_SLEEVE)
        val specs = moreParamSpecs(
            Category.BOTTOM, params, emptySet(), showAll = true,
        )
        assertFalse(specs.any { it.field == TagParamField.SLEEVE_LENGTH })
    }

    /** pairsWithShoes 软禁已有值计入折叠计数（Issue #349）。 */
    @Test fun pairsWithShoesSoftValueCounted() {
        val params = ItemTagParams(
            pairsWithShoes = listOf(Subcategory.SNEAKERS),
        )
        val (filled, check) = moreParamCounts(Category.SHOES, params, emptySet())
        assertEquals(1, filled)
        assertEquals(1, check)
        val (filledTop, checkTop) =
            moreParamCounts(Category.TOP, params, emptySet())
        assertEquals(0, filledTop)
        assertEquals(0, checkTop)
    }
}
