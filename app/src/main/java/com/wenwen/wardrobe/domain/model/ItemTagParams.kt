package com.wenwen.wardrobe.domain.model

/**
 * 结构化标签参数（Issue #144）。词表与字段约束定版见 docs/TAG-PARAMS-SPEC.md。
 *
 * 固定词表枚举：入库用英文稳定键（枚举名），界面显示中文 label。
 * 结构化参数不计入 WardrobeItem.tags 的最多 3 个自由标签上限；
 * 旧自由标签继续可读可搜索，不把参数自动复制成 tags。
 * 明确不记：尺码、身高、体重、存放位置、状态、上次穿、利用率、品牌、面料成分。
 * 所有字段可空/空集：空表示没识别到或不适用，AI 不拿空值扣分。
 */

/** 子品类，按大品类分组。模型只能从词表选，选不准返回空，不自造新词。 */
enum class Subcategory(val category: Category, val label: String) {
    T_SHIRT(Category.TOP, "T恤"),
    SHIRT(Category.TOP, "衬衫"),
    KNIT_TOP(Category.TOP, "针织衫"),
    CARDIGAN(Category.TOP, "针织开衫"),
    SWEATER(Category.TOP, "毛衣"),
    HOODIE(Category.TOP, "卫衣"),
    VEST(Category.TOP, "背心"),
    CAMISOLE(Category.TOP, "吊带"),
    BLOUSE(Category.TOP, "雪纺衫"),
    JEANS(Category.BOTTOM, "牛仔裤"),
    TROUSERS(Category.BOTTOM, "长裤"),
    WIDE_LEG_PANTS(Category.BOTTOM, "阔腿裤"),
    SHORTS(Category.BOTTOM, "短裤"),
    LEGGINGS(Category.BOTTOM, "打底裤"),
    SKIRT(Category.BOTTOM, "半身裙"),
    PLEATED_SKIRT(Category.BOTTOM, "百褶裙"),
    DRESS(Category.DRESS, "连衣裙"),
    SLIP_DRESS(Category.DRESS, "吊带裙"),
    SHIRT_DRESS(Category.DRESS, "衬衫裙"),
    COAT(Category.OUTERWEAR, "大衣"),
    DOWN_JACKET(Category.OUTERWEAR, "羽绒服"),
    JACKET(Category.OUTERWEAR, "夹克"),
    BLAZER(Category.OUTERWEAR, "西装外套"),
    TRENCH(Category.OUTERWEAR, "风衣"),
    DENIM_JACKET(Category.OUTERWEAR, "牛仔外套"),
    PARKA(Category.OUTERWEAR, "派克外套"),
    SNEAKERS(Category.SHOES, "运动鞋"),
    LOAFERS(Category.SHOES, "乐福鞋"),
    MARY_JANES(Category.SHOES, "玛丽珍"),
    BOOTS(Category.SHOES, "靴子"),
    HEELS(Category.SHOES, "高跟鞋"),
    SANDALS(Category.SHOES, "凉鞋"),
    FLATS(Category.SHOES, "平底鞋"),
    TOTE(Category.BAG, "托特包"),
    SHOULDER_BAG(Category.BAG, "腋下包"),
    CROSSBODY_BAG(Category.BAG, "斜挎包"),
    HANDBAG(Category.BAG, "手提包"),
    BACKPACK(Category.BAG, "双肩包"),
    SCARF(Category.ACCESSORY, "围巾"),
    HAT(Category.ACCESSORY, "帽子"),
    BELT(Category.ACCESSORY, "腰带"),
    JEWELRY(Category.ACCESSORY, "首饰"),
    SUNGLASSES(Category.ACCESSORY, "墨镜"),
    OTHER_SUB(Category.OTHER, "其他"),
    ;

    companion object {
        fun ofCategory(category: Category): List<Subcategory> =
            entries.filter { it.category == category }
    }
}

enum class ColorFamily(val label: String) {
    NEUTRAL("黑白灰"), BEIGE_BROWN("米棕"), PINK("粉"), RED("红"), ORANGE("橙"),
    YELLOW("黄"), GREEN("绿"), BLUE("蓝"), PURPLE("紫"), MULTI("多色"),
}

enum class Lightness(val label: String) { LIGHT("浅"), MEDIUM("中"), DARK("深") }

enum class TemperatureTone(val label: String) { COLD("冷"), WARM("暖"), NEUTRAL("中性") }

enum class Saturation(val label: String) { LOW("低"), MEDIUM("中"), HIGH("高") }

enum class Pattern(val label: String) {
    SOLID("纯色"), STRIPES("条纹"), PLAID("格纹"), FLORAL("碎花"), POLKA_DOT("波点"),
    PRINT("印花"), COLOR_BLOCK("拼色"), EMBROIDERY("刺绣"), OTHER_PATTERN("其他"),
}

enum class PatternIntensity(val label: String) {
    NONE("无"), WEAK("弱"), MEDIUM("中"), STRONG("强"),
}

enum class Silhouette(val label: String) {
    SLIM("修身"), FITTED("合体"), LOOSE("宽松"), OVERSIZE("oversize"),
    A_LINE("A字"), STRAIGHT("直筒"), COCOON("茧型"), UMBRELLA("伞形"),
}

enum class GarmentLength(val label: String) {
    SHORT("短款"), REGULAR("常规"), MIDI("中长"), LONG("长款"),
    MINI("迷你"), KNEE("及膝"), ANKLE("及踝"),
}

enum class SleeveLength(val label: String) {
    SLEEVELESS("无袖"), SHORT_SLEEVE("短袖"), HALF("五分"),
    THREE_QUARTER("七分"), LONG_SLEEVE("长袖"),
}

enum class SleeveShape(val label: String) {
    REGULAR("常规"), PUFF("泡泡袖"), LANTERN("灯笼袖"), BELL("喇叭袖"),
    DROP_SHOULDER("落肩"),
}

enum class Neckline(val label: String) {
    ROUND("圆领"), V_NECK("V领"), SQUARE("方领"), HIGH_NECK("高领"),
    LAPEL("翻领"), HOODED("连帽"), NONE("无领"),
}

enum class Waistline(val label: String) {
    HIGH_WAIST("高腰"), MID_WAIST("中腰"), LOW_WAIST("低腰"),
    CINCHED("收腰"), NO_WAIST("无腰线"),
}

enum class BottomShape(val label: String) {
    STRAIGHT("直筒"), WIDE_LEG("阔腿"), TAPERED("锥形"), SKINNY("紧身"),
    PLEATED("百褶"), UMBRELLA("伞裙"), PENCIL("包臀"), A_LINE("A字"),
}

enum class Closure(val label: String) {
    PULLOVER("套头"), ZIP("拉链"), BUTTONS("纽扣"), TIE("系带"),
    OPEN_FRONT("开衫"), NONE("无"),
}

enum class GarmentDetail(val label: String) {
    POCKET("口袋"), BELT("腰带"), BOW("蝴蝶结"), LACE("蕾丝"),
    RUFFLE("荷叶边"), PLEATS("褶皱"), FUR_COLLAR("毛领"), SLIT("开衩"),
}

enum class ShoeShape(val label: String) {
    FLAT("平底"), PLATFORM("厚底"), LOW_HEEL("低跟"), HIGH_HEEL("高跟"),
}

enum class BagShape(val label: String) {
    TOTE("托特"), SHOULDER("腋下"), CROSSBODY("斜挎"), HANDBAG("手提"),
    BACKPACK("双肩"),
}

enum class BagSize(val label: String) { SMALL("小"), MEDIUM("中"), LARGE("大") }

/** 材质只记看得见的外观，不猜成分。 */
enum class MaterialLook(val label: String) {
    KNIT("针织"), DENIM("牛仔"), TULLE("纱"), CHIFFON("雪纺感"), LEATHER("皮革感"),
    FUR("毛绒"), COTTON("棉感"), SATIN("缎面感"), DOWN("羽绒感"),
}

enum class Texture(val label: String) {
    MATTE("哑光"), GLOSSY("光泽"), SOFT("柔软"), STRUCTURED("挺括"),
    DRAPEY("垂坠"), FLUFFY("蓬松"), ROUGH("粗糙"), BREATHABLE("透气感"),
}

enum class Thickness(val label: String) {
    THIN("薄"), MEDIUM("中等"), THICK("厚"), VERY_THICK("很厚"),
}

enum class Sheerness(val label: String) { OPAQUE("不透"), SEMI_SHEER("微透"), SHEER("透") }

enum class GarmentTrait(val label: String) {
    WINDPROOF("防风"), WATER_RESISTANT("防水感"), SPORTY("运动"),
    HOME("居家"), FORMAL("正式"),
}

enum class StyleTag(val label: String) {
    GENTLE("温柔"), SWEET("甜美"), CASUAL("休闲"), COMMUTE("通勤"), SHARP("利落"),
    RETRO("复古"), SPORTY("运动"), COLLEGE("学院"), MINIMAL("极简"), ROMANTIC("浪漫"),
}

enum class Occasion(val label: String) {
    DAILY("日常"), WORK("上班"), DATE("约会"), PARTY("聚会"),
    TRAVEL("旅行"), SPORT("运动"), FORMAL("正式"), HOME("居家"),
}

enum class Prominence(val label: String) {
    LOW_KEY("低调"), NORMAL("正常"), STATEMENT("视觉重点"),
}

enum class LayerRole(val label: String) {
    BASE("贴身层"), MID("中间层"), OUTER("外层"), STANDALONE("单独穿"),
}

/** 参数来源。朋友改过的值优先级最高，重新识别不能覆盖。 */
enum class ParamSource { MODEL, USER, BEHAVIOR, DERIVED }

/** 辅色：名称加色值，最多 3 个。 */
data class SecondaryColor(val name: String, val hex: String)

/** 适合温度区间（摄氏度），拿不准留空。 */
data class TempRange(val minC: Int, val maxC: Int)

/**
 * 参数字段稳定键。来源、置信度、不确定标记共用同一套键，
 * 含身份层三键（品类/名称/季节），方便识别结果整份合并。
 */
object TagParamField {
    const val CATEGORY = "category"
    const val NAME = "name"
    const val SEASONS = "seasons"
    const val SUBCATEGORY = "subcategory"
    const val SECONDARY_COLORS = "secondaryColors"
    const val COLOR_FAMILY = "colorFamily"
    const val LIGHTNESS = "lightness"
    const val TEMPERATURE = "temperature"
    const val SATURATION = "saturation"
    const val PATTERN = "pattern"
    const val PATTERN_INTENSITY = "patternIntensity"
    const val SILHOUETTE = "silhouette"
    const val LENGTH = "length"
    const val SLEEVE_LENGTH = "sleeveLength"
    const val SLEEVE_SHAPE = "sleeveShape"
    const val NECKLINE = "neckline"
    const val WAISTLINE = "waistline"
    const val BOTTOM_SHAPE = "bottomShape"
    const val CLOSURE = "closure"
    const val DETAILS = "details"
    const val SHOE_SHAPE = "shoeShape"
    const val BAG_SHAPE = "bagShape"
    const val BAG_SIZE = "bagSize"
    const val MATERIAL_LOOK = "materialLook"
    const val TEXTURE = "texture"
    const val THICKNESS = "thickness"
    const val WARMTH = "warmth"
    const val SHEERNESS = "sheerness"
    const val TEMP_RANGE = "tempRange"
    const val TRAITS = "traits"
    const val STYLE_TAGS = "styleTags"
    const val OCCASIONS = "occasions"
    const val FORMALITY = "formality"
    const val PROMINENCE = "prominence"
    const val LAYER_ROLES = "layerRoles"
    const val CAN_LAYER_INNER = "canLayerInner"
    const val CAN_LAYER_OUTER = "canLayerOuter"
    const val PAIRS_WITH_BOTTOM = "pairsWithBottom"
    const val PAIRS_WITH_TOP_LENGTH = "pairsWithTopLength"
    const val PAIRS_WITH_SHOES = "pairsWithShoes"
    const val CONFLICT_PATTERNS = "conflictPatterns"
    const val CONFLICT_COLOR_FAMILIES = "conflictColorFamilies"
    const val NEEDS_WAIST_DEFINITION = "needsWaistDefinition"
    const val STYLING_TIPS = "stylingTips"

    /** 参数对象自身的全部字段键（不含身份层三键）。 */
    val PARAM_FIELDS: List<String> = listOf(
        SUBCATEGORY, SECONDARY_COLORS, COLOR_FAMILY, LIGHTNESS, TEMPERATURE,
        SATURATION, PATTERN, PATTERN_INTENSITY, SILHOUETTE, LENGTH, SLEEVE_LENGTH,
        SLEEVE_SHAPE, NECKLINE, WAISTLINE, BOTTOM_SHAPE, CLOSURE, DETAILS,
        SHOE_SHAPE, BAG_SHAPE, BAG_SIZE, MATERIAL_LOOK, TEXTURE, THICKNESS,
        WARMTH, SHEERNESS, TEMP_RANGE, TRAITS, STYLE_TAGS, OCCASIONS, FORMALITY,
        PROMINENCE, LAYER_ROLES, CAN_LAYER_INNER, CAN_LAYER_OUTER, PAIRS_WITH_BOTTOM,
        PAIRS_WITH_TOP_LENGTH, PAIRS_WITH_SHOES, CONFLICT_PATTERNS,
        CONFLICT_COLOR_FAMILIES, NEEDS_WAIST_DEFINITION, STYLING_TIPS,
    )
}

/**
 * 单品结构化参数。字段分组与上限见 docs/TAG-PARAMS-SPEC.md。
 * 朋友主动清空的字段值为空但 source 保留 USER，重新识别不许填回去。
 */
data class ItemTagParams(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    // 身份层
    val subcategory: Subcategory? = null,
    // 颜色与图案层
    val secondaryColors: List<SecondaryColor> = emptyList(),
    val colorFamily: ColorFamily? = null,
    val lightness: Lightness? = null,
    val temperature: TemperatureTone? = null,
    val saturation: Saturation? = null,
    val pattern: Pattern? = null,
    val patternIntensity: PatternIntensity? = null,
    // 版型与结构层
    val silhouette: Silhouette? = null,
    val length: GarmentLength? = null,
    val sleeveLength: SleeveLength? = null,
    val sleeveShape: SleeveShape? = null,
    val neckline: Neckline? = null,
    val waistline: Waistline? = null,
    val bottomShape: BottomShape? = null,
    val closure: Closure? = null,
    val details: List<GarmentDetail> = emptyList(),
    val shoeShape: ShoeShape? = null,
    val bagShape: BagShape? = null,
    val bagSize: BagSize? = null,
    // 材质外观与功能层
    val materialLook: MaterialLook? = null,
    val texture: List<Texture> = emptyList(),
    val thickness: Thickness? = null,
    val warmth: Int? = null,
    val sheerness: Sheerness? = null,
    val tempRange: TempRange? = null,
    val traits: List<GarmentTrait> = emptyList(),
    // 风格与场合层
    val styleTags: List<StyleTag> = emptyList(),
    val occasions: List<Occasion> = emptyList(),
    val formality: Int? = null,
    val prominence: Prominence? = null,
    // 搭配约束层
    val layerRoles: List<LayerRole> = emptyList(),
    val canLayerInner: Boolean? = null,
    val canLayerOuter: Boolean? = null,
    val pairsWithBottom: List<BottomShape> = emptyList(),
    val pairsWithTopLength: List<GarmentLength> = emptyList(),
    val pairsWithShoes: List<Subcategory> = emptyList(),
    val conflictPatterns: List<Pattern> = emptyList(),
    val conflictColorFamilies: List<ColorFamily> = emptyList(),
    val needsWaistDefinition: Boolean? = null,
    val stylingTips: List<String> = emptyList(),
    // 质量层，不展示给朋友
    val confidence: Map<String, Double> = emptyMap(),
    val uncertainFields: Set<String> = emptySet(),
    val source: Map<String, ParamSource> = emptyMap(),
    val modelVersion: String? = null,
    val promptVersion: String? = null,
    val photoHash: String? = null,
    val lastRecognizedAt: Long? = null,
    val lastUserEditedAt: Long? = null,
) {
    /** 有没有任何已填参数（质量层不算）。 */
    val hasValues: Boolean
        get() = subcategory != null || secondaryColors.isNotEmpty() ||
            colorFamily != null || pattern != null || silhouette != null ||
            length != null || materialLook != null || warmth != null ||
            styleTags.isNotEmpty() || occasions.isNotEmpty() || formality != null

    /** 字段是否被朋友改过（含主动清空）。改过的字段重新识别不覆盖。 */
    fun isUserEdited(field: String): Boolean = source[field] == ParamSource.USER

    /**
     * 朋友改一个字段：来源记 USER，清掉该字段置信度与不确定标记，
     * 记人工修改时间。transform 负责改值本身。
     */
    fun withUserEdit(
        field: String,
        editedAt: Long,
        transform: (ItemTagParams) -> ItemTagParams,
    ): ItemTagParams = transform(this).copy(
        source = source + (field to ParamSource.USER),
        confidence = confidence - field,
        uncertainFields = uncertainFields - field,
        lastUserEditedAt = editedAt,
    )

    /** 身份层（品类、名称、季节）朋友改过：记来源，重新识别不覆盖。 */
    fun withIdentityEdit(field: String, editedAt: Long): ItemTagParams = copy(
        source = source + (field to ParamSource.USER),
        confidence = confidence - field,
        uncertainFields = uncertainFields - field,
        lastUserEditedAt = editedAt,
    )

    fun validate() {
        // 高于当前版本的参数来自更新的 App：本地记录照常可编辑保存，
        // 不认识的字段在保存时丢弃并已标不确定；备份导入仍整包拒绝。
        require(schemaVersion >= 1) { "参数结构版本不合法：$schemaVersion" }
        require(secondaryColors.size <= MAX_SECONDARY_COLORS) { "辅色最多 $MAX_SECONDARY_COLORS 个" }
        secondaryColors.forEach {
            require(it.name.isNotBlank() && it.name.length <= 12) { "辅色名称不合法" }
            require(it.hex.matches(HEX_REGEX)) { "辅色色值格式应为 #RRGGBB" }
        }
        require(details.size <= MAX_DETAILS) { "细节最多 $MAX_DETAILS 个" }
        require(texture.size <= MAX_TEXTURE) { "质感最多 $MAX_TEXTURE 个" }
        require(styleTags.size <= MAX_STYLE_TAGS) { "风格标签最多 $MAX_STYLE_TAGS 个" }
        require(occasions.size <= MAX_OCCASIONS) { "适合场合最多 $MAX_OCCASIONS 个" }
        require(stylingTips.size <= MAX_STYLING_TIPS) { "穿法提示最多 $MAX_STYLING_TIPS 条" }
        stylingTips.forEach {
            require(it.isNotBlank() && it.length <= 30) { "穿法提示每条最长 30 字" }
        }
        warmth?.let { require(it in 1..5) { "保暖度应在 1 到 5" } }
        formality?.let { require(it in 1..5) { "正式度应在 1 到 5" } }
        tempRange?.let {
            require(it.minC <= it.maxC) { "温度区间下限不能大于上限" }
            require(it.minC in -40..50 && it.maxC in -40..50) { "温度区间超出合理范围" }
        }
        confidence.forEach { (field, value) ->
            require(value in 0.0..1.0) { "置信度应在 0 到 1：$field" }
        }
        listOf(details, texture, styleTags, occasions, layerRoles, traits).forEach { list ->
            require(list.distinct().size == list.size) { "多选参数不能重复" }
        }
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_SECONDARY_COLORS = 3
        const val MAX_DETAILS = 5
        const val MAX_TEXTURE = 3
        const val MAX_STYLE_TAGS = 3
        const val MAX_OCCASIONS = 3
        const val MAX_STYLING_TIPS = 2
        val HEX_REGEX = Regex("#[0-9A-Fa-f]{6}")
    }
}

/**
 * 重新识别合并：朋友改过的字段（含主动清空）保留原值、原来源，
 * 置信度与不确定标记一并清掉；其余字段取新识别值与新质量信息。
 * 模型版本、提示词版本、照片哈希、识别时间取新值，人工修改时间保留。
 */
fun mergeRecognizedParams(old: ItemTagParams?, recognized: ItemTagParams): ItemTagParams {
    if (old == null) return recognized
    fun <T> pick(field: String, oldValue: T, newValue: T): T =
        if (old.isUserEdited(field)) oldValue else newValue

    val protectedFields = TagParamField.PARAM_FIELDS.filter { old.isUserEdited(it) }.toSet()
    val mergedSource = recognized.source.toMutableMap()
    val mergedConfidence = recognized.confidence.toMutableMap()
    val mergedUncertain = recognized.uncertainFields.toMutableSet()
    protectedFields.forEach { field ->
        mergedSource[field] = ParamSource.USER
        mergedConfidence.remove(field)
        mergedUncertain.remove(field)
    }
    // 身份层三键的来源记录同样保留朋友修改标记。
    listOf(TagParamField.CATEGORY, TagParamField.NAME, TagParamField.SEASONS)
        .filter { old.isUserEdited(it) }
        .forEach { field ->
            mergedSource[field] = ParamSource.USER
            mergedConfidence.remove(field)
            mergedUncertain.remove(field)
        }

    return ItemTagParams(
        schemaVersion = recognized.schemaVersion,
        subcategory = pick(TagParamField.SUBCATEGORY, old.subcategory, recognized.subcategory),
        secondaryColors = pick(
            TagParamField.SECONDARY_COLORS, old.secondaryColors, recognized.secondaryColors,
        ),
        colorFamily = pick(TagParamField.COLOR_FAMILY, old.colorFamily, recognized.colorFamily),
        lightness = pick(TagParamField.LIGHTNESS, old.lightness, recognized.lightness),
        temperature = pick(TagParamField.TEMPERATURE, old.temperature, recognized.temperature),
        saturation = pick(TagParamField.SATURATION, old.saturation, recognized.saturation),
        pattern = pick(TagParamField.PATTERN, old.pattern, recognized.pattern),
        patternIntensity = pick(
            TagParamField.PATTERN_INTENSITY, old.patternIntensity, recognized.patternIntensity,
        ),
        silhouette = pick(TagParamField.SILHOUETTE, old.silhouette, recognized.silhouette),
        length = pick(TagParamField.LENGTH, old.length, recognized.length),
        sleeveLength = pick(
            TagParamField.SLEEVE_LENGTH, old.sleeveLength, recognized.sleeveLength,
        ),
        sleeveShape = pick(TagParamField.SLEEVE_SHAPE, old.sleeveShape, recognized.sleeveShape),
        neckline = pick(TagParamField.NECKLINE, old.neckline, recognized.neckline),
        waistline = pick(TagParamField.WAISTLINE, old.waistline, recognized.waistline),
        bottomShape = pick(TagParamField.BOTTOM_SHAPE, old.bottomShape, recognized.bottomShape),
        closure = pick(TagParamField.CLOSURE, old.closure, recognized.closure),
        details = pick(TagParamField.DETAILS, old.details, recognized.details),
        shoeShape = pick(TagParamField.SHOE_SHAPE, old.shoeShape, recognized.shoeShape),
        bagShape = pick(TagParamField.BAG_SHAPE, old.bagShape, recognized.bagShape),
        bagSize = pick(TagParamField.BAG_SIZE, old.bagSize, recognized.bagSize),
        materialLook = pick(
            TagParamField.MATERIAL_LOOK, old.materialLook, recognized.materialLook,
        ),
        texture = pick(TagParamField.TEXTURE, old.texture, recognized.texture),
        thickness = pick(TagParamField.THICKNESS, old.thickness, recognized.thickness),
        warmth = pick(TagParamField.WARMTH, old.warmth, recognized.warmth),
        sheerness = pick(TagParamField.SHEERNESS, old.sheerness, recognized.sheerness),
        tempRange = pick(TagParamField.TEMP_RANGE, old.tempRange, recognized.tempRange),
        traits = pick(TagParamField.TRAITS, old.traits, recognized.traits),
        styleTags = pick(TagParamField.STYLE_TAGS, old.styleTags, recognized.styleTags),
        occasions = pick(TagParamField.OCCASIONS, old.occasions, recognized.occasions),
        formality = pick(TagParamField.FORMALITY, old.formality, recognized.formality),
        prominence = pick(TagParamField.PROMINENCE, old.prominence, recognized.prominence),
        layerRoles = pick(TagParamField.LAYER_ROLES, old.layerRoles, recognized.layerRoles),
        canLayerInner = pick(
            TagParamField.CAN_LAYER_INNER, old.canLayerInner, recognized.canLayerInner,
        ),
        canLayerOuter = pick(
            TagParamField.CAN_LAYER_OUTER, old.canLayerOuter, recognized.canLayerOuter,
        ),
        pairsWithBottom = pick(
            TagParamField.PAIRS_WITH_BOTTOM, old.pairsWithBottom, recognized.pairsWithBottom,
        ),
        pairsWithTopLength = pick(
            TagParamField.PAIRS_WITH_TOP_LENGTH,
            old.pairsWithTopLength,
            recognized.pairsWithTopLength,
        ),
        pairsWithShoes = pick(
            TagParamField.PAIRS_WITH_SHOES, old.pairsWithShoes, recognized.pairsWithShoes,
        ),
        conflictPatterns = pick(
            TagParamField.CONFLICT_PATTERNS, old.conflictPatterns, recognized.conflictPatterns,
        ),
        conflictColorFamilies = pick(
            TagParamField.CONFLICT_COLOR_FAMILIES,
            old.conflictColorFamilies,
            recognized.conflictColorFamilies,
        ),
        needsWaistDefinition = pick(
            TagParamField.NEEDS_WAIST_DEFINITION,
            old.needsWaistDefinition,
            recognized.needsWaistDefinition,
        ),
        stylingTips = pick(
            TagParamField.STYLING_TIPS, old.stylingTips, recognized.stylingTips,
        ),
        confidence = mergedConfidence,
        uncertainFields = mergedUncertain,
        source = mergedSource,
        modelVersion = recognized.modelVersion,
        promptVersion = recognized.promptVersion,
        photoHash = recognized.photoHash ?: old.photoHash,
        lastRecognizedAt = recognized.lastRecognizedAt,
        lastUserEditedAt = old.lastUserEditedAt,
    )
}

/** 参数为空时新建只记身份层来源的对象，朋友改过品类、名称、季节不丢标记。 */
fun ItemTagParams?.markIdentityEdited(field: String, editedAt: Long): ItemTagParams =
    (this ?: ItemTagParams()).withIdentityEdit(field, editedAt)
