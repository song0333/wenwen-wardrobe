package com.wenwen.wardrobe.domain

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.markIdentityEdited
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WardrobeValidation
import com.wenwen.wardrobe.domain.model.mergeRecognizedParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 结构化参数合并与校验（Issue #144）：朋友改值不被重新识别覆盖。 */
class ItemTagParamsTest {

    @Test fun mergeKeepsUserEditedField() {
        val old = ItemTagParams(
            pattern = Pattern.FLORAL,
            length = GarmentLength.LONG,
            source = mapOf(TagParamField.PATTERN to ParamSource.USER),
            lastUserEditedAt = 500L,
        )
        val recognized = ItemTagParams(
            pattern = Pattern.PLAID,
            length = GarmentLength.SHORT,
            confidence = mapOf(TagParamField.PATTERN to 0.9),
            uncertainFields = setOf(TagParamField.PATTERN),
            source = mapOf(TagParamField.PATTERN to ParamSource.MODEL),
            modelVersion = "v2",
            lastRecognizedAt = 900L,
        )
        val merged = mergeRecognizedParams(old, recognized)
        assertEquals(Pattern.FLORAL, merged.pattern)
        assertEquals(GarmentLength.SHORT, merged.length)
        assertEquals(ParamSource.USER, merged.source[TagParamField.PATTERN])
        assertTrue(TagParamField.PATTERN !in merged.confidence)
        assertTrue(TagParamField.PATTERN !in merged.uncertainFields)
        assertEquals("v2", merged.modelVersion)
        assertEquals(900L, merged.lastRecognizedAt)
        assertEquals(500L, merged.lastUserEditedAt)
    }

    @Test fun mergeKeepsUserClearedFieldEmpty() {
        val old = ItemTagParams(
            pattern = null,
            source = mapOf(TagParamField.PATTERN to ParamSource.USER),
        )
        val recognized = ItemTagParams(pattern = Pattern.STRIPES)
        val merged = mergeRecognizedParams(old, recognized)
        assertNull(merged.pattern)
        assertEquals(ParamSource.USER, merged.source[TagParamField.PATTERN])
    }

    @Test fun mergeWithNoOldReturnsRecognized() {
        val recognized = ItemTagParams(pattern = Pattern.SOLID)
        assertEquals(recognized, mergeRecognizedParams(null, recognized))
    }

    @Test fun withUserEditMarksSourceAndClearsUncertain() {
        val params = ItemTagParams(
            pattern = Pattern.PLAID,
            confidence = mapOf(TagParamField.PATTERN to 0.5),
            uncertainFields = setOf(TagParamField.PATTERN),
        ).withUserEdit(TagParamField.PATTERN, 123L) { it.copy(pattern = Pattern.SOLID) }
        assertEquals(Pattern.SOLID, params.pattern)
        assertEquals(ParamSource.USER, params.source[TagParamField.PATTERN])
        assertTrue(params.confidence.isEmpty())
        assertTrue(params.uncertainFields.isEmpty())
        assertEquals(123L, params.lastUserEditedAt)
    }

    @Test fun validateRejectsOverLimitAndOutOfRange() {
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(
                styleTags = listOf(
                    StyleTag.GENTLE, StyleTag.SWEET, StyleTag.CASUAL, StyleTag.SHARP,
                ),
            ).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(warmth = 6).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(confidence = mapOf("warmth" to 1.2)).validate()
        }
    }

    @Test fun structuredParamsDoNotCountTowardFreeTagLimit() {
        val item = WardrobeItem(
            name = "米白针织开衫",
            category = Category.TOP,
            seasons = listOf(Season.SPRING),
            photoHash = "abc",
            tags = listOf("针织", "春秋", "常穿"),
            tagParams = ItemTagParams(
                subcategory = Subcategory.CARDIGAN,
                styleTags = listOf(StyleTag.GENTLE, StyleTag.CASUAL, StyleTag.MINIMAL),
            ),
        )
        WardrobeValidation.validateItem(item)
    }

    @Test fun subcategoryVocabularyGroupedByCategory() {
        assertTrue(Subcategory.ofCategory(Category.TOP).contains(Subcategory.CARDIGAN))
        assertTrue(Subcategory.ofCategory(Category.SHOES).contains(Subcategory.LOAFERS))
        Subcategory.entries.forEach { sub ->
            assertTrue(sub.label.isNotBlank())
        }
    }

    @Test fun mergeCoversAllFieldsAndIdentitySource() {
        val old = ItemTagParams(
            source = mapOf(
                TagParamField.CATEGORY to ParamSource.USER,
                TagParamField.NAME to ParamSource.USER,
                TagParamField.SEASONS to ParamSource.USER,
            ),
            photoHash = "old-hash",
        )
        val recognized = ItemTagParams(
            subcategory = Subcategory.COAT,
            colorFamily = com.wenwen.wardrobe.domain.model.ColorFamily.BEIGE_BROWN,
            lightness = com.wenwen.wardrobe.domain.model.Lightness.DARK,
            temperature = com.wenwen.wardrobe.domain.model.TemperatureTone.WARM,
            saturation = com.wenwen.wardrobe.domain.model.Saturation.LOW,
            pattern = Pattern.SOLID,
            patternIntensity =
                com.wenwen.wardrobe.domain.model.PatternIntensity.NONE,
            silhouette = com.wenwen.wardrobe.domain.model.Silhouette.STRAIGHT,
            length = GarmentLength.LONG,
            sleeveLength =
                com.wenwen.wardrobe.domain.model.SleeveLength.LONG_SLEEVE,
            sleeveShape = com.wenwen.wardrobe.domain.model.SleeveShape.REGULAR,
            neckline = com.wenwen.wardrobe.domain.model.Neckline.LAPEL,
            waistline = com.wenwen.wardrobe.domain.model.Waistline.CINCHED,
            bottomShape = com.wenwen.wardrobe.domain.model.BottomShape.PENCIL,
            closure = com.wenwen.wardrobe.domain.model.Closure.BUTTONS,
            details = listOf(com.wenwen.wardrobe.domain.model.GarmentDetail.BELT),
            shoeShape = com.wenwen.wardrobe.domain.model.ShoeShape.LOW_HEEL,
            bagShape = com.wenwen.wardrobe.domain.model.BagShape.TOTE,
            bagSize = com.wenwen.wardrobe.domain.model.BagSize.MEDIUM,
            materialLook = com.wenwen.wardrobe.domain.model.MaterialLook.LEATHER,
            texture = listOf(com.wenwen.wardrobe.domain.model.Texture.GLOSSY),
            thickness = com.wenwen.wardrobe.domain.model.Thickness.THICK,
            warmth = 4,
            sheerness = com.wenwen.wardrobe.domain.model.Sheerness.SEMI_SHEER,
            tempRange = com.wenwen.wardrobe.domain.model.TempRange(0, 10),
            traits = listOf(com.wenwen.wardrobe.domain.model.GarmentTrait.FORMAL),
            styleTags = listOf(StyleTag.SHARP),
            occasions = listOf(com.wenwen.wardrobe.domain.model.Occasion.WORK),
            formality = 4,
            prominence = com.wenwen.wardrobe.domain.model.Prominence.NORMAL,
            layerRoles = listOf(com.wenwen.wardrobe.domain.model.LayerRole.OUTER),
            canLayerInner = false,
            canLayerOuter = true,
            pairsWithBottom =
                listOf(com.wenwen.wardrobe.domain.model.BottomShape.STRAIGHT),
            pairsWithTopLength = listOf(GarmentLength.REGULAR),
            pairsWithShoes = listOf(Subcategory.LOAFERS),
            conflictPatterns = listOf(Pattern.PLAID),
            conflictColorFamilies =
                listOf(com.wenwen.wardrobe.domain.model.ColorFamily.PURPLE),
            needsWaistDefinition = false,
            stylingTips = listOf("露脚踝"),
            secondaryColors = listOf(
                com.wenwen.wardrobe.domain.model.SecondaryColor("黑", "#111111"),
            ),
        )
        val merged = mergeRecognizedParams(old, recognized)
        assertEquals(recognized.copy(
            source = mapOf(
                TagParamField.CATEGORY to ParamSource.USER,
                TagParamField.NAME to ParamSource.USER,
                TagParamField.SEASONS to ParamSource.USER,
            ),
            photoHash = "old-hash",
        ), merged)
        assertTrue(merged.hasValues)
        assertTrue(!ItemTagParams().hasValues)
    }

    @Test fun validateRejectsBadSecondaryColorAndTips() {
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(
                secondaryColors = listOf(
                    com.wenwen.wardrobe.domain.model.SecondaryColor("粉", "pink"),
                ),
            ).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(stylingTips = listOf("a", "b", "c")).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(
                tempRange = com.wenwen.wardrobe.domain.model.TempRange(20, 10),
            ).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ItemTagParams(schemaVersion = 0).validate()
        }
    }

    @Test fun identityEditsMarkUserSourceFromEmpty() {
        val marked = (null as ItemTagParams?)
            .markIdentityEdited(TagParamField.NAME, 5L)
            .withIdentityEdit(TagParamField.SEASONS, 6L)
        assertTrue(marked.isUserEdited(TagParamField.NAME))
        assertTrue(marked.isUserEdited(TagParamField.SEASONS))
        assertEquals(6L, marked.lastUserEditedAt)
        val merged = mergeRecognizedParams(
            marked,
            ItemTagParams(
                source = mapOf(TagParamField.NAME to ParamSource.MODEL),
                confidence = mapOf(TagParamField.NAME to 0.9),
            ),
        )
        assertEquals(ParamSource.USER, merged.source[TagParamField.NAME])
        assertTrue(TagParamField.NAME !in merged.confidence)
    }
}
