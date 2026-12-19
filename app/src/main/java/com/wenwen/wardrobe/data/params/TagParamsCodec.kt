package com.wenwen.wardrobe.data.params

import com.wenwen.wardrobe.domain.model.BagShape
import com.wenwen.wardrobe.domain.model.BagSize
import com.wenwen.wardrobe.domain.model.BottomShape
import com.wenwen.wardrobe.domain.model.Closure
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.GarmentDetail
import com.wenwen.wardrobe.domain.model.GarmentLength
import com.wenwen.wardrobe.domain.model.GarmentTrait
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.LayerRole
import com.wenwen.wardrobe.domain.model.Lightness
import com.wenwen.wardrobe.domain.model.MaterialLook
import com.wenwen.wardrobe.domain.model.Neckline
import com.wenwen.wardrobe.domain.model.Occasion
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.PatternIntensity
import com.wenwen.wardrobe.domain.model.Prominence
import com.wenwen.wardrobe.domain.model.Saturation
import com.wenwen.wardrobe.domain.model.SecondaryColor
import com.wenwen.wardrobe.domain.model.Sheerness
import com.wenwen.wardrobe.domain.model.ShoeShape
import com.wenwen.wardrobe.domain.model.Silhouette
import com.wenwen.wardrobe.domain.model.SleeveLength
import com.wenwen.wardrobe.domain.model.SleeveShape
import com.wenwen.wardrobe.domain.model.StyleTag
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.TagParamField
import com.wenwen.wardrobe.domain.model.TempRange
import com.wenwen.wardrobe.domain.model.TemperatureTone
import com.wenwen.wardrobe.domain.model.Texture
import com.wenwen.wardrobe.domain.model.Thickness
import com.wenwen.wardrobe.domain.model.Waistline
import org.json.JSONArray
import org.json.JSONObject

/**
 * 结构化参数 JSON 编解码（Issue #144）。Room 列、备份、待确认草稿共用同一份，
 * 放中立包避免备份层依赖本地库实现。
 *
 * 编码只写非空字段，枚举写英文稳定键。
 * 解码降级口径：坏枚举、错类型、越界数值只置空该字段并记入 uncertainFields，
 * 不整件失败；多选超上限截断、重复去重；未知字段忽略；
 * schemaVersion 高于当前时仍解析已知字段并把全部已填字段标不确定，
 * 调用方（备份恢复）可据 schemaVersion 决定整包拒绝。
 * 整份不是合法 JSON 对象时返回 null，单品本身照常打开。
 */
object TagParamsCodec {

    fun encodeToJson(params: ItemTagParams): JSONObject {
        val json = JSONObject()
        json.put("schemaVersion", params.schemaVersion)
        params.subcategory?.let { json.put(TagParamField.SUBCATEGORY, it.name) }
        if (params.secondaryColors.isNotEmpty()) {
            val array = JSONArray()
            params.secondaryColors.forEach {
                array.put(JSONObject().put("name", it.name).put("hex", it.hex))
            }
            json.put(TagParamField.SECONDARY_COLORS, array)
        }
        params.colorFamily?.let { json.put(TagParamField.COLOR_FAMILY, it.name) }
        params.lightness?.let { json.put(TagParamField.LIGHTNESS, it.name) }
        params.temperature?.let { json.put(TagParamField.TEMPERATURE, it.name) }
        params.saturation?.let { json.put(TagParamField.SATURATION, it.name) }
        params.pattern?.let { json.put(TagParamField.PATTERN, it.name) }
        params.patternIntensity?.let { json.put(TagParamField.PATTERN_INTENSITY, it.name) }
        params.silhouette?.let { json.put(TagParamField.SILHOUETTE, it.name) }
        params.length?.let { json.put(TagParamField.LENGTH, it.name) }
        params.sleeveLength?.let { json.put(TagParamField.SLEEVE_LENGTH, it.name) }
        params.sleeveShape?.let { json.put(TagParamField.SLEEVE_SHAPE, it.name) }
        params.neckline?.let { json.put(TagParamField.NECKLINE, it.name) }
        params.waistline?.let { json.put(TagParamField.WAISTLINE, it.name) }
        params.bottomShape?.let { json.put(TagParamField.BOTTOM_SHAPE, it.name) }
        params.closure?.let { json.put(TagParamField.CLOSURE, it.name) }
        putEnumList(json, TagParamField.DETAILS, params.details)
        params.shoeShape?.let { json.put(TagParamField.SHOE_SHAPE, it.name) }
        params.bagShape?.let { json.put(TagParamField.BAG_SHAPE, it.name) }
        params.bagSize?.let { json.put(TagParamField.BAG_SIZE, it.name) }
        params.materialLook?.let { json.put(TagParamField.MATERIAL_LOOK, it.name) }
        putEnumList(json, TagParamField.TEXTURE, params.texture)
        params.thickness?.let { json.put(TagParamField.THICKNESS, it.name) }
        params.warmth?.let { json.put(TagParamField.WARMTH, it) }
        params.sheerness?.let { json.put(TagParamField.SHEERNESS, it.name) }
        params.tempRange?.let {
            json.put(
                TagParamField.TEMP_RANGE,
                JSONArray().put(it.minC).put(it.maxC),
            )
        }
        putEnumList(json, TagParamField.TRAITS, params.traits)
        putEnumList(json, TagParamField.STYLE_TAGS, params.styleTags)
        putEnumList(json, TagParamField.OCCASIONS, params.occasions)
        params.formality?.let { json.put(TagParamField.FORMALITY, it) }
        params.prominence?.let { json.put(TagParamField.PROMINENCE, it.name) }
        putEnumList(json, TagParamField.LAYER_ROLES, params.layerRoles)
        params.canLayerInner?.let { json.put(TagParamField.CAN_LAYER_INNER, it) }
        params.canLayerOuter?.let { json.put(TagParamField.CAN_LAYER_OUTER, it) }
        putEnumList(json, TagParamField.PAIRS_WITH_BOTTOM, params.pairsWithBottom)
        putEnumList(json, TagParamField.PAIRS_WITH_TOP_LENGTH, params.pairsWithTopLength)
        putEnumList(json, TagParamField.PAIRS_WITH_SHOES, params.pairsWithShoes)
        putEnumList(json, TagParamField.CONFLICT_PATTERNS, params.conflictPatterns)
        putEnumList(
            json, TagParamField.CONFLICT_COLOR_FAMILIES, params.conflictColorFamilies,
        )
        params.needsWaistDefinition?.let {
            json.put(TagParamField.NEEDS_WAIST_DEFINITION, it)
        }
        if (params.stylingTips.isNotEmpty()) {
            json.put(TagParamField.STYLING_TIPS, JSONArray(params.stylingTips))
        }
        if (params.confidence.isNotEmpty()) {
            val obj = JSONObject()
            params.confidence.forEach { (field, value) -> obj.put(field, value) }
            json.put("confidence", obj)
        }
        if (params.uncertainFields.isNotEmpty()) {
            json.put("uncertainFields", JSONArray(params.uncertainFields.sorted()))
        }
        if (params.source.isNotEmpty()) {
            val obj = JSONObject()
            params.source.forEach { (field, value) -> obj.put(field, value.name) }
            json.put("source", obj)
        }
        params.modelVersion?.let { json.put("modelVersion", it) }
        params.promptVersion?.let { json.put("promptVersion", it) }
        params.photoHash?.let { json.put("photoHash", it) }
        params.lastRecognizedAt?.let { json.put("lastRecognizedAt", it) }
        params.lastUserEditedAt?.let { json.put("lastUserEditedAt", it) }
        return json
    }

    fun encode(params: ItemTagParams?): String? = params?.let { encodeToJson(it).toString() }

    fun decode(text: String?): ItemTagParams? {
        if (text.isNullOrBlank()) return null
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
        return decodeJson(json)
    }

    fun decodeJson(json: JSONObject): ItemTagParams {
        val uncertain = mutableSetOf<String>()
        val schemaVersion = run {
            if (!json.has("schemaVersion") || json.isNull("schemaVersion")) {
                return@run ItemTagParams.CURRENT_SCHEMA_VERSION
            }
            val raw = json.opt("schemaVersion") as? Number
            val value = raw?.toDouble()
            when {
                value == null || value % 1.0 != 0.0 || value < 1 ->
                    ItemTagParams.CURRENT_SCHEMA_VERSION
                // 超出 Int 范围的高版本不能截断回落，按最高版本标记，
                // 备份层据此整包拒绝。
                value > Int.MAX_VALUE -> Int.MAX_VALUE
                else -> value.toInt()
            }
        }

        fun <T : Enum<T>> enumField(field: String, values: Array<T>): T? {
            if (!json.has(field) || json.isNull(field)) return null
            val raw = json.opt(field) as? String
            val parsed = raw?.let { name -> values.firstOrNull { it.name == name } }
            if (parsed == null) uncertain += field
            return parsed
        }

        fun <T : Enum<T>> enumListField(
            field: String,
            values: Array<T>,
            max: Int,
        ): List<T> {
            if (!json.has(field) || json.isNull(field)) return emptyList()
            val array = json.optJSONArray(field)
            if (array == null) {
                uncertain += field
                return emptyList()
            }
            val parsed = mutableListOf<T>()
            for (i in 0 until array.length()) {
                val raw = array.opt(i) as? String
                val value = raw?.let { name -> values.firstOrNull { it.name == name } }
                if (value == null) {
                    uncertain += field
                } else if (value !in parsed) {
                    parsed += value
                }
            }
            if (parsed.size > max) uncertain += field
            return parsed.take(max)
        }

        fun intField(field: String, range: IntRange): Int? {
            if (!json.has(field) || json.isNull(field)) return null
            val raw = (json.opt(field) as? Number)?.toDouble()
            // 先验整数性与原始范围再转换，溢出值不许截断成可信值。
            if (raw == null || raw % 1.0 != 0.0 || raw < range.first || raw > range.last) {
                uncertain += field
                return null
            }
            return raw.toInt()
        }

        fun boolField(field: String): Boolean? {
            if (!json.has(field) || json.isNull(field)) return null
            val value = json.opt(field) as? Boolean
            if (value == null) uncertain += field
            return value
        }

        val secondaryColors = run {
            val field = TagParamField.SECONDARY_COLORS
            if (!json.has(field) || json.isNull(field)) return@run emptyList()
            val array = json.optJSONArray(field)
            if (array == null) {
                uncertain += field
                return@run emptyList()
            }
            val parsed = mutableListOf<SecondaryColor>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                val name = obj?.optString("name")?.takeIf { it.isNotBlank() && it.length <= 12 }
                val hex = obj?.optString("hex")
                    ?.takeIf { it.matches(ItemTagParams.HEX_REGEX) }
                if (name == null || hex == null) {
                    uncertain += field
                } else {
                    parsed += SecondaryColor(name, hex)
                }
            }
            if (parsed.size > ItemTagParams.MAX_SECONDARY_COLORS) uncertain += field
            parsed.take(ItemTagParams.MAX_SECONDARY_COLORS)
        }

        val tempRange = run {
            val field = TagParamField.TEMP_RANGE
            if (!json.has(field) || json.isNull(field)) return@run null
            val array = json.optJSONArray(field)
            fun strictInt(index: Int): Int? {
                val raw = (array?.opt(index) as? Number)?.toDouble() ?: return null
                if (raw % 1.0 != 0.0 || raw < -40 || raw > 50) return null
                return raw.toInt()
            }
            val min = strictInt(0)
            val max = strictInt(1)
            if (array == null || array.length() != 2 || min == null || max == null ||
                min > max
            ) {
                uncertain += field
                null
            } else {
                TempRange(min, max)
            }
        }

        val stylingTips = run {
            val field = TagParamField.STYLING_TIPS
            if (!json.has(field) || json.isNull(field)) return@run emptyList()
            val array = json.optJSONArray(field)
            if (array == null) {
                uncertain += field
                return@run emptyList()
            }
            val parsed = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val raw = (array.opt(i) as? String)?.trim()
                if (raw.isNullOrEmpty() || raw.length > 30) {
                    uncertain += field
                } else {
                    parsed += raw
                }
            }
            if (parsed.size > ItemTagParams.MAX_STYLING_TIPS) uncertain += field
            parsed.take(ItemTagParams.MAX_STYLING_TIPS)
        }

        val confidence = run {
            val obj = json.optJSONObject("confidence") ?: return@run emptyMap()
            val parsed = mutableMapOf<String, Double>()
            obj.keys().forEach { field ->
                val value = (obj.opt(field) as? Number)?.toDouble()
                if (value != null && value in 0.0..1.0) {
                    parsed[field] = value
                } else {
                    uncertain += field
                }
            }
            parsed
        }

        val source = run {
            val obj = json.optJSONObject("source") ?: return@run emptyMap()
            val parsed = mutableMapOf<String, ParamSource>()
            obj.keys().forEach { field ->
                val raw = obj.opt(field) as? String
                val value = raw?.let { name ->
                    ParamSource.entries.firstOrNull { it.name == name }
                }
                if (value != null) parsed[field] = value
            }
            parsed
        }

        json.optJSONArray("uncertainFields")?.let { array ->
            for (i in 0 until array.length()) {
                (array.opt(i) as? String)?.takeIf { it.isNotBlank() }?.let { uncertain += it }
            }
        }

        val params = ItemTagParams(
            schemaVersion = schemaVersion,
            subcategory = enumField(TagParamField.SUBCATEGORY, Subcategory.entries.toTypedArray()),
            secondaryColors = secondaryColors,
            colorFamily = enumField(TagParamField.COLOR_FAMILY, ColorFamily.entries.toTypedArray()),
            lightness = enumField(TagParamField.LIGHTNESS, Lightness.entries.toTypedArray()),
            temperature = enumField(
                TagParamField.TEMPERATURE, TemperatureTone.entries.toTypedArray(),
            ),
            saturation = enumField(TagParamField.SATURATION, Saturation.entries.toTypedArray()),
            pattern = enumField(TagParamField.PATTERN, Pattern.entries.toTypedArray()),
            patternIntensity = enumField(
                TagParamField.PATTERN_INTENSITY, PatternIntensity.entries.toTypedArray(),
            ),
            silhouette = enumField(TagParamField.SILHOUETTE, Silhouette.entries.toTypedArray()),
            length = enumField(TagParamField.LENGTH, GarmentLength.entries.toTypedArray()),
            sleeveLength = enumField(
                TagParamField.SLEEVE_LENGTH, SleeveLength.entries.toTypedArray(),
            ),
            sleeveShape = enumField(TagParamField.SLEEVE_SHAPE, SleeveShape.entries.toTypedArray()),
            neckline = enumField(TagParamField.NECKLINE, Neckline.entries.toTypedArray()),
            waistline = enumField(TagParamField.WAISTLINE, Waistline.entries.toTypedArray()),
            bottomShape = enumField(
                TagParamField.BOTTOM_SHAPE, BottomShape.entries.toTypedArray(),
            ),
            closure = enumField(TagParamField.CLOSURE, Closure.entries.toTypedArray()),
            details = enumListField(
                TagParamField.DETAILS,
                GarmentDetail.entries.toTypedArray(),
                ItemTagParams.MAX_DETAILS,
            ),
            shoeShape = enumField(TagParamField.SHOE_SHAPE, ShoeShape.entries.toTypedArray()),
            bagShape = enumField(TagParamField.BAG_SHAPE, BagShape.entries.toTypedArray()),
            bagSize = enumField(TagParamField.BAG_SIZE, BagSize.entries.toTypedArray()),
            materialLook = enumField(
                TagParamField.MATERIAL_LOOK, MaterialLook.entries.toTypedArray(),
            ),
            texture = enumListField(
                TagParamField.TEXTURE,
                Texture.entries.toTypedArray(),
                ItemTagParams.MAX_TEXTURE,
            ),
            thickness = enumField(TagParamField.THICKNESS, Thickness.entries.toTypedArray()),
            warmth = intField(TagParamField.WARMTH, 1..5),
            sheerness = enumField(TagParamField.SHEERNESS, Sheerness.entries.toTypedArray()),
            tempRange = tempRange,
            traits = enumListField(
                TagParamField.TRAITS, GarmentTrait.entries.toTypedArray(), Int.MAX_VALUE,
            ),
            styleTags = enumListField(
                TagParamField.STYLE_TAGS,
                StyleTag.entries.toTypedArray(),
                ItemTagParams.MAX_STYLE_TAGS,
            ),
            occasions = enumListField(
                TagParamField.OCCASIONS,
                Occasion.entries.toTypedArray(),
                ItemTagParams.MAX_OCCASIONS,
            ),
            formality = intField(TagParamField.FORMALITY, 1..5),
            prominence = enumField(TagParamField.PROMINENCE, Prominence.entries.toTypedArray()),
            layerRoles = enumListField(
                TagParamField.LAYER_ROLES, LayerRole.entries.toTypedArray(), Int.MAX_VALUE,
            ),
            canLayerInner = boolField(TagParamField.CAN_LAYER_INNER),
            canLayerOuter = boolField(TagParamField.CAN_LAYER_OUTER),
            pairsWithBottom = enumListField(
                TagParamField.PAIRS_WITH_BOTTOM,
                BottomShape.entries.toTypedArray(),
                Int.MAX_VALUE,
            ),
            pairsWithTopLength = enumListField(
                TagParamField.PAIRS_WITH_TOP_LENGTH,
                GarmentLength.entries.toTypedArray(),
                Int.MAX_VALUE,
            ),
            pairsWithShoes = enumListField(
                TagParamField.PAIRS_WITH_SHOES,
                Subcategory.entries.toTypedArray(),
                Int.MAX_VALUE,
            ),
            conflictPatterns = enumListField(
                TagParamField.CONFLICT_PATTERNS,
                Pattern.entries.toTypedArray(),
                Int.MAX_VALUE,
            ),
            conflictColorFamilies = enumListField(
                TagParamField.CONFLICT_COLOR_FAMILIES,
                ColorFamily.entries.toTypedArray(),
                Int.MAX_VALUE,
            ),
            needsWaistDefinition = boolField(TagParamField.NEEDS_WAIST_DEFINITION),
            stylingTips = stylingTips,
            confidence = confidence,
            uncertainFields = uncertain,
            source = source,
            modelVersion = json.optString("modelVersion").takeIf { it.isNotEmpty() },
            promptVersion = json.optString("promptVersion").takeIf { it.isNotEmpty() },
            photoHash = json.optString("photoHash").takeIf { it.isNotEmpty() },
            lastRecognizedAt = (json.opt("lastRecognizedAt") as? Number)?.toLong(),
            lastUserEditedAt = (json.opt("lastUserEditedAt") as? Number)?.toLong(),
        )
        // 结构版本比当前新：已知字段照常读，标不确定，不静默当可信；
        // 朋友已人工确认的字段不恢复请核对标记。
        return if (schemaVersion > ItemTagParams.CURRENT_SCHEMA_VERSION) {
            val userFields = params.source
                .filterValues { it == ParamSource.USER }.keys
            params.copy(
                uncertainFields = (params.uncertainFields +
                    TagParamField.PARAM_FIELDS) - userFields,
            )
        } else {
            params
        }
    }

    private fun putEnumList(json: JSONObject, field: String, values: List<Enum<*>>) {
        if (values.isNotEmpty()) {
            json.put(field, JSONArray(values.map { it.name }))
        }
    }
}
