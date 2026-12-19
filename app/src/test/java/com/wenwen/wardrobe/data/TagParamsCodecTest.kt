package com.wenwen.wardrobe.data

import com.wenwen.wardrobe.data.params.TagParamsCodec
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.SecondaryColor
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.TempRange
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 结构化参数 codec（Issue #144）：往返、坏枚举降级、坏 JSON、未知版本。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagParamsCodecTest {

    private fun sample() = ItemTagParams(
        subcategory = Subcategory.CARDIGAN,
        secondaryColors = listOf(SecondaryColor("浅粉", "#F6B8C6")),
        colorFamily = ColorFamily.BEIGE_BROWN,
        pattern = Pattern.SOLID,
        length = GarmentLength.REGULAR,
        warmth = 2,
        tempRange = TempRange(10, 20),
        styleTags = listOf(StyleTag.GENTLE, StyleTag.CASUAL),
        occasions = listOf(Occasion.DAILY),
        formality = 2,
        canLayerOuter = true,
        stylingTips = listOf("敞开穿"),
        confidence = mapOf(TagParamField.WARMTH to 0.62),
        uncertainFields = setOf(TagParamField.WARMTH),
        source = mapOf(
            TagParamField.WARMTH to ParamSource.MODEL,
            TagParamField.PATTERN to ParamSource.USER,
        ),
        modelVersion = "demo-recognizer",
        photoHash = "abc",
        lastRecognizedAt = 100L,
        lastUserEditedAt = 200L,
    )

    @Test fun roundTripKeepsAllFields() {
        val decoded = TagParamsCodec.decode(TagParamsCodec.encode(sample()))
        assertEquals(sample(), decoded)
    }

    @Test fun encodeOnlyWritesNonEmptyFields() {
        val json = TagParamsCodec.encodeToJson(ItemTagParams(pattern = Pattern.FLORAL))
        assertTrue(json.has("schemaVersion"))
        assertTrue(json.has(TagParamField.PATTERN))
        assertTrue(!json.has(TagParamField.WARMTH))
        assertTrue(!json.has("confidence"))
    }

    @Test fun emptyAndBlankDecodeToNull() {
        assertNull(TagParamsCodec.decode(null))
        assertNull(TagParamsCodec.decode(""))
        assertNull(TagParamsCodec.decode("  "))
        assertNull(TagParamsCodec.encode(null))
    }

    @Test fun brokenJsonDecodesToNullNotCrash() {
        assertNull(TagParamsCodec.decode("{not json"))
        assertNull(TagParamsCodec.decode("[1,2]"))
    }

    @Test fun badEnumDropsFieldAndMarksUncertain() {
        val json = JSONObject()
            .put("schemaVersion", 1)
            .put(TagParamField.PATTERN, "SPARKLY_UNKNOWN")
            .put(TagParamField.LENGTH, GarmentLength.LONG.name)
        val decoded = TagParamsCodec.decodeJson(json)
        assertNull(decoded.pattern)
        assertEquals(GarmentLength.LONG, decoded.length)
        assertTrue(TagParamField.PATTERN in decoded.uncertainFields)
    }

    @Test fun badEnumInListKeepsGoodValues() {
        val json = JSONObject(
            """{"schemaVersion":1,"styleTags":["GENTLE","NOPE","CASUAL"]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(listOf(StyleTag.GENTLE, StyleTag.CASUAL), decoded.styleTags)
        assertTrue(TagParamField.STYLE_TAGS in decoded.uncertainFields)
    }

    @Test fun wrongTypesAndOutOfRangeDropToNull() {
        val json = JSONObject(
            """{"schemaVersion":1,"warmth":"hot","formality":9,"canLayerInner":"yes"}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertNull(decoded.warmth)
        assertNull(decoded.formality)
        assertNull(decoded.canLayerInner)
        assertTrue(TagParamField.WARMTH in decoded.uncertainFields)
        assertTrue(TagParamField.FORMALITY in decoded.uncertainFields)
    }

    @Test fun overLimitListsTruncateAndDedupe() {
        val json = JSONObject(
            """{"schemaVersion":1,"styleTags":["GENTLE","GENTLE","SWEET","CASUAL","SHARP"]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(
            listOf(StyleTag.GENTLE, StyleTag.SWEET, StyleTag.CASUAL),
            decoded.styleTags,
        )
    }

    @Test fun badSecondaryColorDropped() {
        val json = JSONObject(
            """{"schemaVersion":1,"secondaryColors":[{"name":"粉","hex":"pink"},""" +
                """{"name":"蓝","hex":"#A9C3DE"}]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(listOf(SecondaryColor("蓝", "#A9C3DE")), decoded.secondaryColors)
        assertTrue(TagParamField.SECONDARY_COLORS in decoded.uncertainFields)
    }

    @Test fun unknownSchemaParsesKnownFieldsAndMarksUncertain() {
        val json = JSONObject()
            .put("schemaVersion", 99)
            .put(TagParamField.PATTERN, Pattern.PLAID.name)
            .put("futureField", "whatever")
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(99, decoded.schemaVersion)
        assertEquals(Pattern.PLAID, decoded.pattern)
        assertTrue(TagParamField.PATTERN in decoded.uncertainFields)
    }

    @Test fun userClearedFieldKeepsSource() {
        val params = ItemTagParams(
            source = mapOf(TagParamField.PATTERN to ParamSource.USER),
        )
        val decoded = TagParamsCodec.decode(TagParamsCodec.encode(params))!!
        assertNull(decoded.pattern)
        assertEquals(ParamSource.USER, decoded.source[TagParamField.PATTERN])
        assertTrue(decoded.isUserEdited(TagParamField.PATTERN))
    }

    @Test fun decodedParamsAlwaysValidate() {
        val json = JSONObject(
            """{"schemaVersion":1,"warmth":0,"tempRange":[30,10],""" +
                """"confidence":{"warmth":1.5},"stylingTips":["${"长".repeat(40)}"]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        decoded.validate()
        assertNull(decoded.warmth)
        assertNull(decoded.tempRange)
        assertTrue(decoded.confidence.isEmpty())
        assertTrue(decoded.stylingTips.isEmpty())
    }

    @Test fun fullFieldRoundTrip() {
        val full = ItemTagParams(
            subcategory = Subcategory.DOWN_JACKET,
            secondaryColors = listOf(
                SecondaryColor("黑", "#111111"),
                SecondaryColor("白", "#FFFFFF"),
            ),
            colorFamily = ColorFamily.MULTI,
            lightness = com.wenwen.wardrobe.domain.model.Lightness.MEDIUM,
            temperature = com.wenwen.wardrobe.domain.model.TemperatureTone.COLD,
            saturation = com.wenwen.wardrobe.domain.model.Saturation.HIGH,
            pattern = Pattern.COLOR_BLOCK,
            patternIntensity = com.wenwen.wardrobe.domain.model.PatternIntensity.STRONG,
            silhouette = com.wenwen.wardrobe.domain.model.Silhouette.OVERSIZE,
            length = GarmentLength.LONG,
            sleeveLength = com.wenwen.wardrobe.domain.model.SleeveLength.LONG_SLEEVE,
            sleeveShape = com.wenwen.wardrobe.domain.model.SleeveShape.DROP_SHOULDER,
            neckline = com.wenwen.wardrobe.domain.model.Neckline.HOODED,
            waistline = com.wenwen.wardrobe.domain.model.Waistline.NO_WAIST,
            bottomShape = com.wenwen.wardrobe.domain.model.BottomShape.WIDE_LEG,
            closure = com.wenwen.wardrobe.domain.model.Closure.ZIP,
            details = listOf(
                com.wenwen.wardrobe.domain.model.GarmentDetail.POCKET,
                com.wenwen.wardrobe.domain.model.GarmentDetail.FUR_COLLAR,
            ),
            shoeShape = com.wenwen.wardrobe.domain.model.ShoeShape.PLATFORM,
            bagShape = com.wenwen.wardrobe.domain.model.BagShape.BACKPACK,
            bagSize = com.wenwen.wardrobe.domain.model.BagSize.LARGE,
            materialLook = com.wenwen.wardrobe.domain.model.MaterialLook.DOWN,
            texture = listOf(com.wenwen.wardrobe.domain.model.Texture.FLUFFY),
            thickness = com.wenwen.wardrobe.domain.model.Thickness.VERY_THICK,
            warmth = 5,
            sheerness = com.wenwen.wardrobe.domain.model.Sheerness.OPAQUE,
            tempRange = TempRange(-10, 0),
            traits = listOf(
                com.wenwen.wardrobe.domain.model.GarmentTrait.WINDPROOF,
                com.wenwen.wardrobe.domain.model.GarmentTrait.WATER_RESISTANT,
            ),
            styleTags = listOf(StyleTag.SPORTY),
            occasions = listOf(Occasion.TRAVEL, Occasion.SPORT),
            formality = 1,
            prominence = com.wenwen.wardrobe.domain.model.Prominence.STATEMENT,
            layerRoles = listOf(com.wenwen.wardrobe.domain.model.LayerRole.OUTER),
            canLayerInner = false,
            canLayerOuter = true,
            pairsWithBottom = listOf(
                com.wenwen.wardrobe.domain.model.BottomShape.SKINNY,
            ),
            pairsWithTopLength = listOf(GarmentLength.SHORT),
            pairsWithShoes = listOf(Subcategory.BOOTS),
            conflictPatterns = listOf(Pattern.FLORAL),
            conflictColorFamilies = listOf(ColorFamily.RED),
            needsWaistDefinition = true,
            stylingTips = listOf("敞开穿", "塞衣角"),
            confidence = mapOf("pattern" to 1.0, "warmth" to 0.0),
            uncertainFields = setOf("warmth"),
            source = mapOf(
                "pattern" to ParamSource.BEHAVIOR,
                "warmth" to ParamSource.DERIVED,
            ),
            modelVersion = "m1",
            promptVersion = "p1",
            photoHash = "hash",
            lastRecognizedAt = 10L,
            lastUserEditedAt = 20L,
        )
        assertEquals(full, TagParamsCodec.decode(TagParamsCodec.encode(full)))
        full.validate()
    }

    @Test fun nullFieldsInJsonStayEmpty() {
        val json = JSONObject(
            """{"schemaVersion":1,"pattern":null,"warmth":null,"styleTags":null,""" +
                """"canLayerInner":null,"tempRange":null,"secondaryColors":null,""" +
                """"stylingTips":null}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertNull(decoded.pattern)
        assertNull(decoded.warmth)
        assertTrue(decoded.styleTags.isEmpty())
        assertTrue(decoded.uncertainFields.isEmpty())
    }

    @Test fun nonArrayListFieldsMarkUncertain() {
        val json = JSONObject(
            """{"schemaVersion":1,"styleTags":"GENTLE","details":3,""" +
                """"secondaryColors":{},"stylingTips":"敞开穿","tempRange":"cold"}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertTrue(decoded.styleTags.isEmpty())
        assertTrue(decoded.details.isEmpty())
        assertTrue(decoded.secondaryColors.isEmpty())
        assertTrue(decoded.stylingTips.isEmpty())
        assertNull(decoded.tempRange)
        assertTrue(TagParamField.STYLE_TAGS in decoded.uncertainFields)
        assertTrue(TagParamField.TEMP_RANGE in decoded.uncertainFields)
    }

    @Test fun badConfidenceAndSourceEntriesDropped() {
        val json = JSONObject(
            """{"schemaVersion":1,"confidence":{"warmth":"high","pattern":0.5},""" +
                """"source":{"warmth":"ALIEN","pattern":"USER"},""" +
                """"uncertainFields":["warmth","",3]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(mapOf("pattern" to 0.5), decoded.confidence)
        assertEquals(mapOf("pattern" to ParamSource.USER), decoded.source)
        assertTrue("warmth" in decoded.uncertainFields)
    }

    @Test fun fractionalWarmthDropped() {
        val json = JSONObject("""{"schemaVersion":1,"warmth":2.5,"formality":3.0}""")
        val decoded = TagParamsCodec.decodeJson(json)
        assertNull(decoded.warmth)
        assertEquals(3, decoded.formality)
    }

    @Test fun missingSchemaVersionDefaultsCurrent() {
        val decoded = TagParamsCodec.decodeJson(JSONObject("""{"pattern":"SOLID"}"""))
        assertEquals(ItemTagParams.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(Pattern.SOLID, decoded.pattern)
    }

    @Test fun overflowNumbersNotTruncatedIntoTrustedValues() {
        val json = JSONObject(
            """{"schemaVersion":4294967297,"warmth":4294967298,""" +
                """"tempRange":[10.9,20.9]}""",
        )
        val decoded = TagParamsCodec.decodeJson(json)
        assertEquals(Int.MAX_VALUE, decoded.schemaVersion)
        assertNull(decoded.warmth)
        assertNull(decoded.tempRange)
        assertTrue(TagParamField.WARMTH in decoded.uncertainFields)
        assertTrue(TagParamField.TEMP_RANGE in decoded.uncertainFields)
    }

    @Test fun newerLocalParamsStayEditable() {
        // 高版本本地参数可校验保存，备份导入整包拒绝另测。
        ItemTagParams(schemaVersion = 99).validate()
    }

    @Test fun newerSchemaKeepsUserConfirmedFieldsCertain() {
        val edited = ItemTagParams(schemaVersion = 99, pattern = Pattern.SOLID)
            .withUserEdit(TagParamField.PATTERN, 7L) { it }
        val decoded = TagParamsCodec.decode(TagParamsCodec.encode(edited))
        assertTrue(TagParamField.PATTERN !in decoded!!.uncertainFields)
        assertTrue(TagParamField.WARMTH in decoded.uncertainFields)
    }
}
