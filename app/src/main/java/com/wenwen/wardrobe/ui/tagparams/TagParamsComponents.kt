package com.wenwen.wardrobe.ui.tagparams

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.BagShape
import com.wenwen.wardrobe.domain.model.BagSize
import com.wenwen.wardrobe.domain.model.BottomShape
import com.wenwen.wardrobe.domain.model.Category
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
import com.wenwen.wardrobe.domain.model.Pattern
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PatternIntensity
import com.wenwen.wardrobe.domain.model.Prominence
import com.wenwen.wardrobe.domain.model.Saturation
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
import com.wenwen.wardrobe.ui.components.WenwenPrimaryButton
import com.wenwen.wardrobe.ui.components.WenwenSecondaryButton
import com.wenwen.wardrobe.ui.flowimport.FlowChip
import com.wenwen.wardrobe.ui.lazy.WenwenLazyContentType
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * 结构化标签参数共用组件（Issue #144）：17 待确认与 20 编辑共用同一套，
 * 避免两处口径不一致。现有风格最小改：胶囊、surface 行、底部拉框，
 * 颜色只引用令牌，不加新图标。必填只在页面层管，这里全是可选参数。
 */

data class ParamOption(val key: String, val label: String)

private fun <T : Enum<T>> optionsOf(values: Array<T>, label: (T) -> String): List<ParamOption> =
    values.map { ParamOption(it.name, label(it)) }

private fun <T : Enum<T>> pick(values: Array<T>, keys: Set<String>): T? =
    values.firstOrNull { it.name in keys }

private fun <T : Enum<T>> pickList(values: Array<T>, keys: Set<String>): List<T> =
    values.filter { it.name in keys }

/** 一个参数字段的界面定义：标题、候选、单选多选、适用品类、读写。 */
class ParamFieldSpec(
    val field: String,
    val title: String,
    val group: String,
    val options: List<ParamOption>,
    val multi: Boolean = false,
    val maxSelect: Int = 1,
    val applicable: Set<Category>? = null,
    val readKeys: (ItemTagParams) -> Set<String>,
    val writeKeys: (ItemTagParams, Set<String>) -> ItemTagParams,
) {
    fun appliesTo(category: Category?): Boolean =
        applicable == null || category == null || category in applicable

    fun displayValue(params: ItemTagParams): String {
        val keys = readKeys(params)
        if (keys.isEmpty()) return "未设置"
        return options.filter { it.key in keys }.joinToString("、") { it.label }
            .ifEmpty { "未设置" }
    }
}

private val CLOTHING = setOf(Category.TOP, Category.BOTTOM, Category.DRESS, Category.OUTERWEAR)
private val TOP_LIKE = setOf(Category.TOP, Category.DRESS, Category.OUTERWEAR)

private fun boolSpec(
    field: String,
    title: String,
    applicable: Set<Category>? = null,
    read: (ItemTagParams) -> Boolean?,
    write: (ItemTagParams, Boolean?) -> ItemTagParams,
) = ParamFieldSpec(
    field = field,
    title = title,
    group = "搭配约束",
    applicable = applicable,
    options = listOf(ParamOption("true", "可以"), ParamOption("false", "不可以")),
    readKeys = { read(it)?.let { v -> setOf(v.toString()) } ?: emptySet() },
    writeKeys = { params, keys -> write(params, keys.firstOrNull()?.toBooleanStrictOrNull()) },
)

private fun scoreSpec(
    field: String,
    title: String,
    group: String,
    applicable: Set<Category>? = null,
    read: (ItemTagParams) -> Int?,
    write: (ItemTagParams, Int?) -> ItemTagParams,
) = ParamFieldSpec(
    field = field,
    title = title,
    group = group,
    applicable = applicable,
    options = (1..5).map { ParamOption(it.toString(), "$it") },
    readKeys = { read(it)?.let { v -> setOf(v.toString()) } ?: emptySet() },
    writeKeys = { params, keys -> write(params, keys.firstOrNull()?.toIntOrNull()) },
)

/** 全部可编辑参数字段。辅色与穿法提示只展示不编辑，见 TagParamsSection。 */
val paramFieldSpecs: List<ParamFieldSpec> = listOf(
    // 颜色与图案
    ParamFieldSpec(
        TagParamField.COLOR_FAMILY, "色系", "颜色与图案",
        optionsOf(ColorFamily.entries.toTypedArray()) { it.label },
        readKeys = { it.colorFamily?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(colorFamily = pick(ColorFamily.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.PATTERN, "图案", "颜色与图案",
        optionsOf(Pattern.entries.toTypedArray()) { it.label },
        readKeys = { it.pattern?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(pattern = pick(Pattern.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.PATTERN_INTENSITY, "图案强度", "颜色与图案",
        optionsOf(PatternIntensity.entries.toTypedArray()) { it.label },
        readKeys = { it.patternIntensity?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k ->
            p.copy(patternIntensity = pick(PatternIntensity.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.LIGHTNESS, "明暗", "颜色与图案",
        optionsOf(Lightness.entries.toTypedArray()) { it.label },
        readKeys = { it.lightness?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(lightness = pick(Lightness.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.TEMPERATURE, "冷暖", "颜色与图案",
        optionsOf(TemperatureTone.entries.toTypedArray()) { it.label },
        readKeys = { it.temperature?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k ->
            p.copy(temperature = pick(TemperatureTone.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.SATURATION, "饱和度", "颜色与图案",
        optionsOf(Saturation.entries.toTypedArray()) { it.label },
        readKeys = { it.saturation?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(saturation = pick(Saturation.entries.toTypedArray(), k)) },
    ),
    // 版型与结构
    ParamFieldSpec(
        TagParamField.SILHOUETTE, "廓形", "版型",
        optionsOf(Silhouette.entries.toTypedArray()) { it.label },
        applicable = CLOTHING,
        readKeys = { it.silhouette?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(silhouette = pick(Silhouette.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.LENGTH, "长度", "版型",
        optionsOf(GarmentLength.entries.toTypedArray()) { it.label },
        applicable = CLOTHING,
        readKeys = { it.length?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(length = pick(GarmentLength.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.SLEEVE_LENGTH, "袖长", "版型",
        optionsOf(SleeveLength.entries.toTypedArray()) { it.label },
        applicable = TOP_LIKE,
        readKeys = { it.sleeveLength?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k ->
            p.copy(sleeveLength = pick(SleeveLength.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.SLEEVE_SHAPE, "袖型", "版型",
        optionsOf(SleeveShape.entries.toTypedArray()) { it.label },
        applicable = TOP_LIKE,
        readKeys = { it.sleeveShape?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(sleeveShape = pick(SleeveShape.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.NECKLINE, "领型", "版型",
        optionsOf(Neckline.entries.toTypedArray()) { it.label },
        applicable = TOP_LIKE,
        readKeys = { it.neckline?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(neckline = pick(Neckline.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.WAISTLINE, "腰线", "版型",
        optionsOf(Waistline.entries.toTypedArray()) { it.label },
        applicable = setOf(Category.BOTTOM, Category.DRESS),
        readKeys = { it.waistline?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(waistline = pick(Waistline.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.BOTTOM_SHAPE, "下装版型", "版型",
        optionsOf(BottomShape.entries.toTypedArray()) { it.label },
        applicable = setOf(Category.BOTTOM),
        readKeys = { it.bottomShape?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(bottomShape = pick(BottomShape.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.CLOSURE, "开合", "版型",
        optionsOf(Closure.entries.toTypedArray()) { it.label },
        applicable = TOP_LIKE,
        readKeys = { it.closure?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(closure = pick(Closure.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.DETAILS, "细节", "版型",
        optionsOf(GarmentDetail.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = ItemTagParams.MAX_DETAILS,
        readKeys = { it.details.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(details = pickList(GarmentDetail.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.SHOE_SHAPE, "鞋跟", "版型",
        optionsOf(ShoeShape.entries.toTypedArray()) { it.label },
        applicable = setOf(Category.SHOES),
        readKeys = { it.shoeShape?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(shoeShape = pick(ShoeShape.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.BAG_SHAPE, "包型", "版型",
        optionsOf(BagShape.entries.toTypedArray()) { it.label },
        applicable = setOf(Category.BAG),
        readKeys = { it.bagShape?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(bagShape = pick(BagShape.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.BAG_SIZE, "包大小", "版型",
        optionsOf(BagSize.entries.toTypedArray()) { it.label },
        applicable = setOf(Category.BAG),
        readKeys = { it.bagSize?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(bagSize = pick(BagSize.entries.toTypedArray(), k)) },
    ),
    // 材质外观与功能
    ParamFieldSpec(
        TagParamField.MATERIAL_LOOK, "材质外观", "材质与保暖",
        optionsOf(MaterialLook.entries.toTypedArray()) { it.label },
        readKeys = { it.materialLook?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k ->
            p.copy(materialLook = pick(MaterialLook.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.TEXTURE, "质感", "材质与保暖",
        optionsOf(Texture.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = ItemTagParams.MAX_TEXTURE,
        readKeys = { it.texture.map { v -> v.name }.toSet() },
        writeKeys = { p, k -> p.copy(texture = pickList(Texture.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.THICKNESS, "厚度", "材质与保暖",
        optionsOf(Thickness.entries.toTypedArray()) { it.label },
        // 软禁 BAG/OTHER（Issue #349 矩阵）：默认隐藏，已有值告警保留。
        applicable = CLOTHING + Category.SHOES + Category.ACCESSORY,
        readKeys = { it.thickness?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(thickness = pick(Thickness.entries.toTypedArray(), k)) },
    ),
    scoreSpec(
        TagParamField.WARMTH, "保暖度（1 最薄，5 最保暖）", "材质与保暖",
        applicable = CLOTHING + Category.SHOES + Category.ACCESSORY,
        read = { it.warmth }, write = { p, v -> p.copy(warmth = v) },
    ),
    ParamFieldSpec(
        TagParamField.SHEERNESS, "透视程度", "材质与保暖",
        optionsOf(Sheerness.entries.toTypedArray()) { it.label },
        applicable = CLOTHING,
        readKeys = { it.sheerness?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(sheerness = pick(Sheerness.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.TEMP_RANGE, "适合温度", "材质与保暖",
        options = listOf(
            ParamOption("-10_0", "0 度以下"),
            ParamOption("0_10", "0 到 10 度"),
            ParamOption("10_20", "10 到 20 度"),
            ParamOption("20_30", "20 到 30 度"),
            ParamOption("30_40", "30 度以上"),
        ),
        readKeys = { it.tempRange?.let { v -> setOf("${v.minC}_${v.maxC}") } ?: emptySet() },
        writeKeys = { p, k ->
            val range = k.firstOrNull()?.split("_")?.mapNotNull { it.toIntOrNull() }
            p.copy(
                tempRange = if (range != null && range.size == 2) {
                    TempRange(range[0], range[1])
                } else {
                    null
                },
            )
        },
    ),
    ParamFieldSpec(
        TagParamField.TRAITS, "功能", "材质与保暖",
        optionsOf(GarmentTrait.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = GarmentTrait.entries.size,
        readKeys = { it.traits.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(traits = pickList(GarmentTrait.entries.toTypedArray(), k))
        },
    ),
    // 风格与场合
    ParamFieldSpec(
        TagParamField.STYLE_TAGS, "风格", "风格与场合",
        optionsOf(StyleTag.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = ItemTagParams.MAX_STYLE_TAGS,
        readKeys = { it.styleTags.map { v -> v.name }.toSet() },
        writeKeys = { p, k -> p.copy(styleTags = pickList(StyleTag.entries.toTypedArray(), k)) },
    ),
    ParamFieldSpec(
        TagParamField.OCCASIONS, "适合场合", "风格与场合",
        optionsOf(Occasion.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = ItemTagParams.MAX_OCCASIONS,
        readKeys = { it.occasions.map { v -> v.name }.toSet() },
        writeKeys = { p, k -> p.copy(occasions = pickList(Occasion.entries.toTypedArray(), k)) },
    ),
    scoreSpec(
        TagParamField.FORMALITY, "正式度（1 很休闲，5 很正式）", "风格与场合",
        read = { it.formality }, write = { p, v -> p.copy(formality = v) },
    ),
    ParamFieldSpec(
        TagParamField.PROMINENCE, "存在感", "风格与场合",
        optionsOf(Prominence.entries.toTypedArray()) { it.label },
        readKeys = { it.prominence?.let { v -> setOf(v.name) } ?: emptySet() },
        writeKeys = { p, k -> p.copy(prominence = pick(Prominence.entries.toTypedArray(), k)) },
    ),
    // 搭配约束
    ParamFieldSpec(
        TagParamField.LAYER_ROLES, "穿着角色", "搭配约束",
        optionsOf(LayerRole.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = LayerRole.entries.size,
        applicable = CLOTHING,
        readKeys = { it.layerRoles.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(layerRoles = pickList(LayerRole.entries.toTypedArray(), k))
        },
    ),
    boolSpec(
        TagParamField.CAN_LAYER_INNER, "可内搭",
        applicable = TOP_LIKE,
        read = { it.canLayerInner }, write = { p, v -> p.copy(canLayerInner = v) },
    ),
    boolSpec(
        TagParamField.CAN_LAYER_OUTER, "可外搭",
        applicable = TOP_LIKE,
        read = { it.canLayerOuter }, write = { p, v -> p.copy(canLayerOuter = v) },
    ),
    ParamFieldSpec(
        TagParamField.PAIRS_WITH_BOTTOM, "适合下装版型", "搭配约束",
        optionsOf(BottomShape.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = BottomShape.entries.size,
        applicable = TOP_LIKE,
        readKeys = { it.pairsWithBottom.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(pairsWithBottom = pickList(BottomShape.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.PAIRS_WITH_TOP_LENGTH, "适合上装长度", "搭配约束",
        optionsOf(GarmentLength.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = GarmentLength.entries.size,
        applicable = setOf(Category.BOTTOM, Category.DRESS),
        readKeys = { it.pairsWithTopLength.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(pairsWithTopLength = pickList(GarmentLength.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.CONFLICT_PATTERNS, "避开的图案", "搭配约束",
        optionsOf(Pattern.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = Pattern.entries.size,
        readKeys = { it.conflictPatterns.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(conflictPatterns = pickList(Pattern.entries.toTypedArray(), k))
        },
    ),
    ParamFieldSpec(
        TagParamField.CONFLICT_COLOR_FAMILIES, "避开的色系", "搭配约束",
        optionsOf(ColorFamily.entries.toTypedArray()) { it.label },
        multi = true, maxSelect = ColorFamily.entries.size,
        readKeys = { it.conflictColorFamilies.map { v -> v.name }.toSet() },
        writeKeys = { p, k ->
            p.copy(conflictColorFamilies = pickList(ColorFamily.entries.toTypedArray(), k))
        },
    ),
    boolSpec(
        TagParamField.NEEDS_WAIST_DEFINITION, "需要腰线",
        applicable = setOf(Category.TOP, Category.BOTTOM, Category.DRESS),
        read = { it.needsWaistDefinition },
        write = { p, v -> p.copy(needsWaistDefinition = v) },
    ),
)

fun paramSpec(field: String): ParamFieldSpec = paramFieldSpecs.first { it.field == field }

/** 大品类中文名，与现有页面文案一致。 */
fun categoryLabel(category: Category): String = when (category) {
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.OUTERWEAR -> "外套"
    Category.SHOES -> "鞋子"
    Category.BAG -> "包包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER -> "其他"
}

/**
 * 三层参数归类（Issue #298，用户 2026-12-20 确认 A+C）：
 * 必填层在页面（品类含子品类/名称/季节）；自动预填层 11 项按品类露
 * 最多 6 个胶囊；其余进折叠高级层，展开默认只露已填行与请核对行。
 * 置信口径沿用既有三段：不低于 0.9 预填不警告，0.7 到 0.9 预填标
 * 请核对，低于 0.7 不预填、只留建议胶囊点按填入（值已被上游清掉，
 * 点按开拉框由朋友选，不拿低置信猜测直接入库）。朋友改过的字段
 * 来源记 USER，不再标请核对，也不作建议。
 */
internal val PREFILL_FIELDS: List<String> = listOf(
    TagParamField.COLOR_FAMILY, TagParamField.PATTERN, TagParamField.SILHOUETTE,
    TagParamField.LENGTH, TagParamField.SLEEVE_LENGTH, TagParamField.BOTTOM_SHAPE,
    TagParamField.SHOE_SHAPE, TagParamField.BAG_SHAPE, TagParamField.STYLE_TAGS,
    TagParamField.WARMTH, TagParamField.OCCASIONS,
)

internal const val MAX_PREFILL_CAPSULES = 6

/** 低于 0.7 的未填字段：只作建议，点按填入，不预填。 */
internal fun ParamFieldSpec.isSuggestion(params: ItemTagParams): Boolean =
    readKeys(params).isEmpty() &&
        !params.isUserEdited(field) &&
        (params.confidence[field]?.let { it < 0.7 } == true ||
            (field in params.uncertainFields && params.confidence[field] == null &&
                params.source[field] == ParamSource.MODEL))

/** 请核对定位：中置信已填，或低置信建议，都要朋友看一眼。 */
internal fun ParamFieldSpec.needsCheck(params: ItemTagParams): Boolean =
    !params.isUserEdited(field) &&
        (field in params.uncertainFields || isSuggestion(params))

/**
 * 预填胶囊：11 项里适用于当前品类、已填或有建议的字段，
 * 请核对的排前面定位，最多 6 个；溢出的请核对进更多参数计数。
 */
internal fun prefillCapsuleSpecs(
    category: Category?,
    params: ItemTagParams,
): List<ParamFieldSpec> = PREFILL_FIELDS.map { paramSpec(it) }
    .filter { it.appliesTo(category) }
    .filter { it.readKeys(params).isNotEmpty() || it.isSuggestion(params) }
    .sortedByDescending { it.needsCheck(params) }
    .take(MAX_PREFILL_CAPSULES)

/**
 * 更多参数展开默认露的行：已填行加请核对行（未填的请核对也要能改），
 * 不含已在胶囊层露出的字段。显示全部时才露未填的普通行，
 * 编辑页补新参数走这条，不回归。
 */
/**
 * 已有软禁值（Issue #349 D2）：字段通常不适用于当前品类但已有值。
 * 不静默丢弃，更多参数里露行告警，朋友可改可清；无值时默认隐藏。
 */
/** 软禁字段集（Issue #349 矩阵 — 格）：硬禁字段不在此列，不露行编辑。 */
internal val SOFT_BANNED_FIELDS: Set<String> = setOf(
    TagParamField.SILHOUETTE, TagParamField.LENGTH,
    TagParamField.THICKNESS, TagParamField.WARMTH,
    TagParamField.LAYER_ROLES, TagParamField.CAN_LAYER_INNER,
    TagParamField.CAN_LAYER_OUTER, TagParamField.NEEDS_WAIST_DEFINITION,
)

internal fun ParamFieldSpec.hasSoftBannedValue(
    category: Category?,
    params: ItemTagParams,
): Boolean = category != null && field in SOFT_BANNED_FIELDS &&
    !appliesTo(category) && readKeys(params).isNotEmpty()

/** pairsWithShoes 只存不编辑的已有软禁值（鞋与其他品类）。 */
internal fun hasPairsWithShoesSoftValue(
    category: Category?,
    params: ItemTagParams,
): Boolean = (category == Category.SHOES || category == Category.OTHER) &&
    params.pairsWithShoes.isNotEmpty()

internal fun moreParamSpecs(
    category: Category?,
    params: ItemTagParams,
    capsuleFields: Set<String>,
    showAll: Boolean,
): List<ParamFieldSpec> = paramFieldSpecs
    .filter {
        (it.appliesTo(category) || it.hasSoftBannedValue(category, params)) &&
            it.field !in capsuleFields
    }
    .filter {
        showAll || it.readKeys(params).isNotEmpty() || it.needsCheck(params)
    }

/** 更多参数折叠行计数：已填几项、还有几项请核对藏在折叠里。 */
internal fun moreParamCounts(
    category: Category?,
    params: ItemTagParams,
    capsuleFields: Set<String>,
): Pair<Int, Int> {
    val rest = paramFieldSpecs
        .filter {
            (it.appliesTo(category) ||
                it.hasSoftBannedValue(category, params)) &&
                it.field !in capsuleFields
        }
    val pairsSoft = hasPairsWithShoesSoftValue(category, params)
    return (rest.count { it.readKeys(params).isNotEmpty() } +
        if (pairsSoft) 1 else 0) to
        (rest.count {
            it.needsCheck(params) || it.hasSoftBannedValue(category, params)
        } + if (pairsSoft) 1 else 0)
}

/**
 * 自动预填胶囊加更多参数折叠（Issue #298 三层参数）。
 * 胶囊最多 6 个、请核对排前定位，点胶囊开拉框改；低置信建议胶囊
 * 点按填入。更多参数折叠行带已填与请核对计数，展开只露已填行与
 * 请核对行，点「显示全部参数」才露全部，编辑页补参数不回归。
 * onChange 传回改完的参数（来源已记朋友修改）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagParamsSection(
    params: ItemTagParams?,
    category: Category?,
    onChange: (ItemTagParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWenwenColors.current
    val current = params ?: ItemTagParams()
    var expanded by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var editingSpec by remember { mutableStateOf<ParamFieldSpec?>(null) }

    fun applyEdit(spec: ParamFieldSpec, keys: Set<String>) {
        val edited = current.withUserEdit(spec.field, System.currentTimeMillis()) {
            spec.writeKeys(it, keys)
        }
        onChange(edited)
    }

    val capsules = prefillCapsuleSpecs(category, current)
    val capsuleFields = capsules.map { it.field }.toSet()
    val (filledMore, checkMore) = moreParamCounts(category, current, capsuleFields)

    Column(modifier.fillMaxWidth()) {
        if (capsules.isEmpty()) {
            Text(
                "还没有自动预填，展开更多参数可以补",
                style = WenwenTokens.Typography.caption,
                color = colors.textSecondary,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.looseGap),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                capsules.forEach { spec ->
                    val suggestion = spec.isSuggestion(current)
                    val uncertain = spec.needsCheck(current)
                    val shortTitle = spec.title.substringBefore("（")
                    FlowChip(
                        // 高置信只露值省一屏高度，请核对与建议保留字段名定位；
                        // 字段名在更多参数行与拉框标题里都有。
                        label = when {
                            suggestion -> "$shortTitle · 建议填入 · 请核对"
                            uncertain ->
                                "$shortTitle · ${spec.displayValue(current)} · 请核对"
                            else -> spec.displayValue(current)
                        },
                        selected = uncertain,
                        onClick = { editingSpec = spec },
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .height(WenwenTokens.Spacing.minTouchTarget)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    contentDescription = if (expanded) "收起更多参数" else "展开更多参数"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "更多参数",
                style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
            )
            Spacer(Modifier.size(WenwenTokens.TagParams.sectionSpacerSize))
            Text(
                buildString {
                    append("已填 $filledMore 项")
                    if (checkMore > 0) append(" · 请核对 $checkMore 项")
                },
                style = WenwenTokens.Typography.caption,
                color = if (checkMore > 0) colors.accentCamel else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (expanded) "收起" else "展开",
                style = WenwenTokens.Typography.caption,
                color = colors.accentCamel,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(WenwenTokens.TagParams.sectionIconSize),
            )
        }
        if (expanded) {
            val specs = moreParamSpecs(category, current, capsuleFields, showAll)
            if (specs.isEmpty()) {
                Text(
                    "还没有已填的更多参数",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            specs.groupBy { it.group }.forEach { (group, groupSpecs) ->
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    group,
                    style = WenwenTokens.Typography.caption
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentCamel,
                )
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                groupSpecs.forEach { spec ->
                    val softBanned = spec.hasSoftBannedValue(category, current)
                    ParamRow(
                        spec = spec,
                        value = when {
                            spec.isSuggestion(current) -> "建议填入"
                            softBanned && category != null ->
                                spec.displayValue(current) +
                                    " · 通常不适用于${categoryLabel(category)}"
                            else -> spec.displayValue(current)
                        },
                        uncertain = spec.needsCheck(current) || softBanned,
                        onClick = { editingSpec = spec },
                    )
                }
            }
            // pairsWithShoes 只存不编辑（Issue #349）：鞋与其他品类已有值
            // 不静默丢弃，露行告警并给清除入口，改具体值不在本片范围。
            if (hasPairsWithShoesSoftValue(category, current)) {
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
                        .clickable(role = Role.Button) {
                            onChange(
                                current.withUserEdit(
                                    TagParamField.PAIRS_WITH_SHOES,
                                    System.currentTimeMillis(),
                                ) { it.copy(pairsWithShoes = emptyList()) },
                            )
                        }
                        .semantics {
                            contentDescription =
                                "适合鞋型通常不适用于${categoryLabel(category!!)}，" +
                                    "已有值仍保留，点按清除"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "适合鞋型通常不适用于${categoryLabel(category!!)}，" +
                            "已有值仍保留 · 请核对",
                        style = WenwenTokens.Typography.caption,
                        color = colors.accentCamel,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "清除",
                        style = WenwenTokens.Typography.caption
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accentCamel,
                    )
                }
            }
            if (current.secondaryColors.isNotEmpty()) {
                Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
                Text(
                    "辅色 · " + current.secondaryColors.joinToString("、") { it.name },
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            if (current.stylingTips.isNotEmpty()) {
                Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
                Text(
                    "穿法提示 · " + current.stylingTips.joinToString("；"),
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            Row(
                Modifier.fillMaxWidth()
                    .height(WenwenTokens.Spacing.minTouchTarget)
                    .clickable(role = Role.Button) { showAll = !showAll }
                    .semantics {
                        contentDescription =
                            if (showAll) "只看已填参数" else "显示全部参数"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (showAll) "只看已填" else "显示全部参数",
                    style = WenwenTokens.Typography.caption
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentCamel,
                )
            }
        }
    }

    editingSpec?.let { spec ->
        ParamOptionSheet(
            title = spec.title,
            options = spec.options,
            selectedKeys = spec.readKeys(current),
            multi = spec.multi,
            maxSelect = spec.maxSelect,
            onConfirm = { keys ->
                applyEdit(spec, keys)
                editingSpec = null
            },
            onDismiss = { editingSpec = null },
        )
    }
}

@Composable
private fun ParamRow(
    spec: ParamFieldSpec,
    value: String,
    uncertain: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .height(WenwenTokens.Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "${spec.title}，$value" +
                    if (uncertain) "，请核对，点按修改" else "，点按修改"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            spec.title,
            style = WenwenTokens.Typography.caption,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            value + if (uncertain) " · 请核对" else "",
            style = WenwenTokens.Typography.body,
            color = if (uncertain) colors.accentCamel else colors.textPrimary,
            maxLines = 1,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WenwenTokens.TagParams.paramRowSize),
        )
    }
}

/**
 * 参数选择抽屉（Issue #365 定版）：标题左参数名、右计数胶囊「已选 N/上限」，
 * 副文案说明点完成才保存；选项整行可点（行高 56dp），已选行高亮加右侧
 * 勾选圆标（仓内统一勾选 ic_check，与生成图标组同体系亮暗同尺寸），
 * 不再用「已选」文字；底部取消/完成平分等宽高 48dp 固定在安全区上方，
 * 列表滚动时不动。草稿态：打开展示已保存值，修改只存草稿，点完成才
 * 写回；取消、Android 返回、下滑关闭统一放弃本次修改。选满再点未选项
 * 给轻提示不静默，取消已选后恢复可选。单选同样走草稿加完成提交，
 * 「未设置」行点选后点完成清空，朋友主动清空记来源不被重新识别填回。
 * 计数三处同步：标题胶囊、勾选状态、完成按钮「完成（N）」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParamOptionSheet(
    title: String,
    options: List<ParamOption>,
    selectedKeys: Set<String>,
    multi: Boolean,
    maxSelect: Int,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.pageBackground,
    ) {
        ParamOptionSheetContent(
            title = title,
            options = options,
            selectedKeys = selectedKeys,
            multi = multi,
            maxSelect = maxSelect,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

/**
 * 抽屉内容本体，生产走上面的 ModalBottomSheet 包同一份内容；
 * 截图测试直接截内容贴底，与筛选抽屉同一口径。
 */
@Composable
internal fun ParamOptionSheetContent(
    title: String,
    options: List<ParamOption>,
    selectedKeys: Set<String>,
    multi: Boolean,
    maxSelect: Int,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    val limit = if (multi) maxSelect else 1
    var query by remember { mutableStateOf("") }
    var picked by remember(selectedKeys) { mutableStateOf(selectedKeys) }
    var limitHint by remember { mutableStateOf(false) }
    val visible = if (query.isBlank()) {
        options
    } else {
        options.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    fun toggle(key: String) {
        val selected = key in picked
        when {
            selected -> {
                picked = picked - key
                limitHint = false
            }
            multi && picked.size >= maxSelect -> limitHint = true
            multi -> {
                picked = picked + key
                limitHint = false
            }
            else -> {
                picked = setOf(key)
                limitHint = false
            }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = WenwenTokens.Spacing.contentGap)
            .padding(bottom = WenwenTokens.Spacing.contentGap),
    ) {
        SheetHeader(
            title = title,
            countText = "已选 ${picked.size}/$limit",
            subtitle = if (multi) {
                "最多选 $maxSelect 个，点完成才保存"
            } else {
                "选一个，点完成才保存"
            },
        )
        if (options.size > 12) {
            Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
            SheetSearchField(query = query, onQueryChange = { query = it })
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        LazyColumn(Modifier.heightIn(max = WenwenTokens.TagParams.paramOptionSheetContentMax)) {
            if (!multi) {
                item(
                    key = "tag-params:unset",
                    contentType = "tag-params:option-row",
                ) {
                    OptionRow(
                        label = "未设置",
                        selected = picked.isEmpty(),
                        onClick = {
                            picked = emptySet()
                            limitHint = false
                        },
                    )
                }
            }
            items(
                visible,
                key = { "tag-params:option:${it.key}" },
                contentType = { "tag-params:option-row" },
            ) { option ->
                OptionRow(
                    label = option.label,
                    selected = option.key in picked,
                    onClick = { toggle(option.key) },
                )
            }
        }
        if (limitHint) {
            Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
            Text(
                "最多选择 $maxSelect 个${title.removePrefix("适合")}",
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentCamel,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                },
            )
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        SheetActionBar(
            confirmText = "完成（${picked.size}）",
            onCancel = onDismiss,
            onConfirm = { onConfirm(picked) },
        )
    }
}

/** 抽屉标题行：左参数名，右计数胶囊；副文案说明草稿提交语义。 */
@Composable
private fun SheetHeader(title: String, countText: String, subtitle: String) {
    val colors = LocalWenwenColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = WenwenTokens.Typography.titleSmall
                .copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(colors.surface)
                .border(1.dp, colors.iconBackground, RoundedCornerShape(50))
                .padding(horizontal = WenwenTokens.Spacing.looseGap, vertical = WenwenTokens.Spacing.tinyGap)
                .semantics { contentDescription = countText },
        ) {
            Text(
                countText,
                style = WenwenTokens.Typography.caption
                    .copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(WenwenTokens.Spacing.tinyGap))
    Text(
        subtitle,
        style = WenwenTokens.Typography.caption,
        color = colors.textSecondary,
    )
}

/**
 * 底部操作栏：取消/完成平分等宽（361dp 外边距各 16、间距 12、
 * 各约 158.5dp），高 48dp，取消描边次要、完成实心主按钮。
 */
@Composable
private fun SheetActionBar(
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
        WenwenSecondaryButton(
            text = "取消",
            onClick = onCancel,
            modifier = Modifier.weight(1f),
        )
        WenwenPrimaryButton(
            text = confirmText,
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
            height = WenwenTokens.TagParams.sheetActionBarHeight,
        )
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .height(WenwenTokens.TagParams.optionRowHeight)
            .clip(WenwenTokens.Radius.smallSurface)
            .background(if (selected) colors.surface else colors.pageBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = if (selected) "$label，已选" else label
            }
            .padding(horizontal = WenwenTokens.Spacing.cardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = WenwenTokens.Typography.body.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) colors.accentCamel else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Box(
                Modifier.size(WenwenTokens.TagParams.optionRowSize)
                    .clip(CircleShape)
                    .background(colors.accentCamel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.onBottomBarAdd,
                    modifier = Modifier.size(WenwenTokens.TagParams.optionCheckIconSize),
                )
            }
        }
    }
}

@Composable
private fun SheetSearchField(query: String, onQueryChange: (String) -> Unit) {
    val colors = LocalWenwenColors.current
    Row(
        Modifier.fillMaxWidth()
            .height(WenwenTokens.TagParams.sheetSearchFieldHeight)
            .clip(WenwenTokens.Radius.smallSurface)
            .background(colors.surface)
            .border(1.dp, colors.iconBackground, WenwenTokens.Radius.smallSurface)
            .padding(horizontal = WenwenTokens.Spacing.contentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    "搜索",
                    style = WenwenTokens.Typography.caption,
                    color = colors.textSecondary,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = WenwenTokens.Typography.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentCamel),
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = "搜索选项" },
            )
        }
    }
}

/**
 * 品类拉框：先大品类分组，再子品类，可搜索子品类。
 * 与参数抽屉同一语言（Issue #365）：草稿态点完成才写回，
 * 取消/返回/下滑统一放弃；每组第一行是只选大品类，
 * 找不到子品类时选其他并改名称。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorySubcategorySheet(
    currentCategory: Category?,
    currentSubcategory: Subcategory?,
    onPick: (Category, Subcategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.pageBackground,
    ) {
        CategorySubcategorySheetContent(
            currentCategory = currentCategory,
            currentSubcategory = currentSubcategory,
            onPick = onPick,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun CategorySubcategorySheetContent(
    currentCategory: Category?,
    currentSubcategory: Subcategory?,
    onPick: (Category, Subcategory?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    var query by remember { mutableStateOf("") }
    var pickedCategory by remember(currentCategory) {
        mutableStateOf(currentCategory)
    }
    var pickedSubcategory by remember(currentSubcategory) {
        mutableStateOf(currentSubcategory)
    }
    val pickedCount = if (pickedCategory == null) 0 else 1
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = WenwenTokens.Spacing.contentGap)
            .padding(bottom = WenwenTokens.Spacing.contentGap),
    ) {
        SheetHeader(
            title = "品类",
            countText = "已选 $pickedCount/1",
            subtitle = "选一个，点完成才保存",
        )
        Spacer(Modifier.height(WenwenTokens.Spacing.looseGap))
        SheetSearchField(query = query, onQueryChange = { query = it })
        Spacer(Modifier.height(WenwenTokens.Spacing.compactGap))
        LazyColumn(Modifier.heightIn(max = WenwenTokens.TagParams.categorySubcategorySheetContentMax)) {
            Category.entries.forEach { category ->
                val subs = Subcategory.ofCategory(category).filter {
                    query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) ||
                        categoryLabel(category).contains(query.trim())
                }
                if (subs.isNotEmpty() || query.isBlank()) {
                    item(
                        key = "cat-${category.name}",
                        contentType = WenwenLazyContentType.HEADER,
                    ) {
                        Text(
                            categoryLabel(category),
                            style = WenwenTokens.Typography.caption
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accentCamel,
                            modifier = Modifier.padding(top = WenwenTokens.Spacing.cardGap, bottom = WenwenTokens.Spacing.microGap),
                        )
                    }
                    item(
                        key = "cat-only-${category.name}",
                        contentType = "tag-params:option-row",
                    ) {
                        OptionRow(
                            label = "${categoryLabel(category)}（不选子品类）",
                            selected = pickedCategory == category &&
                                pickedSubcategory == null,
                            onClick = {
                                pickedCategory = category
                                pickedSubcategory = null
                            },
                        )
                    }
                    items(
                        subs,
                        key = { "tag-params:sub:${it.name}" },
                        contentType = { "tag-params:option-row" },
                    ) { sub ->
                        OptionRow(
                            label = sub.label,
                            selected = pickedCategory == category &&
                                pickedSubcategory == sub,
                            onClick = {
                                pickedCategory = category
                                pickedSubcategory = sub
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(WenwenTokens.Spacing.cardGap))
        SheetActionBar(
            confirmText = "完成（$pickedCount）",
            onCancel = onDismiss,
            onConfirm = {
                pickedCategory?.let { onPick(it, pickedSubcategory) } ?: onDismiss()
            },
        )
    }
}
