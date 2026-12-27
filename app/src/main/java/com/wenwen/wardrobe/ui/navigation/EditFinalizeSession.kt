package com.wenwen.wardrobe.ui.navigation

import android.content.Context
import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.ui.detail.ComboSuggestion
import com.wenwen.wardrobe.ui.detail.DetailField
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.photoGroupSignature
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoDailyOutfits
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * 20 编辑与 21 定版的宿主数据解析（Issue #126 线 A）。
 *
 * 数据来源分三类，不许混拼：本地库里有真实单品或搭配就读本地库；
 * 本地库没有、且 id 是已知演示 id，就读演示会话（内存，带演示徽标，
 * 编辑与定版只改会话，不写生产本地库，避免演示数据污染真实衣橱）；
 * 真实搭配缺件时明示不完整，不拿演示单品补位。
 * 来源由解析结果携带，不靠 id 前缀或照片名猜。
 */

fun Category.flowLabel(): String = when (this) {
    Category.TOP -> "上衣"
    Category.BOTTOM -> "下装"
    Category.DRESS -> "连衣裙"
    Category.OUTERWEAR -> "外套"
    Category.SHOES -> "鞋"
    Category.BAG -> "包"
    Category.ACCESSORY -> "配饰"
    Category.OTHER -> "其他"
}

fun Season.flowLabel(): String = when (this) {
    Season.SPRING -> "春季"
    Season.SUMMER -> "夏季"
    Season.AUTUMN -> "秋季"
    Season.WINTER -> "冬季"
    Season.ALL_SEASON -> "四季"
}

/** 演示会话里的一件单品。只活在本次打开 App 的内存里。 */
data class SessionItem(
    val id: String,
    val name: String,
    val category: Category,
    val seasonLabel: String = "四季",
    val meta: String = "",
    @DrawableRes val imageRes: Int = R.drawable.demo_item_coat,
    val liked: Boolean = false,
    val deleted: Boolean = false,
    val seasons: Set<Season> = emptySet(),
    val tagParams: ItemTagParams? = null,
)

/**
 * 演示会话存储。种子来自现有演示数据源（详情、衣橱、搭配池、今日套），
 * 同 id 先到为准；编辑、删除、定版记录只改这里，重启即回到演示种子。
 */
class DemoSessionStore {
    private val items = linkedMapOf<String, SessionItem>()
    private val outfits = linkedMapOf<String, TodayOutfit>()
    // 穿着记录用 StateFlow 持有：详情或定版写一条，宿主推荐管线
    // 立刻收到发射重新聚合信号，与真实 Room 仓储同一观察口径。
    private val wearRecords = MutableStateFlow<List<WearRecord>>(emptyList())

    init {
        val detail = ItemDetailData()
        put(
            SessionItem(
                id = detail.id,
                name = detail.name,
                category = Category.OUTERWEAR,
                meta = detail.meta,
                imageRes = detail.imageRes ?: R.drawable.demo_item_coat,
                liked = detail.liked,
            ),
        )
        demoWardrobeEntries.forEach { entry ->
            put(
                SessionItem(
                    id = entry.id,
                    name = entry.name,
                    category = entry.category,
                    meta = entry.detail,
                    seasons = entry.seasons,
                    tagParams = entry.tagParams,
                    imageRes = entry.imageRes ?: R.drawable.demo_item_coat,
                ),
            )
        }
        demoMatchPool.forEach { item ->
            put(
                SessionItem(
                    id = item.id,
                    name = item.name,
                    category = item.slot.category,
                    meta = item.detail,
                    imageRes = item.imageRes ?: R.drawable.demo_item_coat,
                ),
            )
        }
        demoDailyOutfits.forEach { outfit ->
            outfits[outfit.id] = outfit
            outfit.items.forEach { item ->
                if (item.id.isNotBlank()) {
                    put(
                        SessionItem(
                            id = item.id,
                            name = item.name,
                            category = item.kind.toCategory(),
                            meta = item.detail,
                            imageRes = item.kind.demoImageRes(),
                        ),
                    )
                }
            }
        }
    }

    private fun put(item: SessionItem) {
        if (item.id !in items) {
            items[item.id] = item
        }
    }

    fun item(id: String): SessionItem? = items[id]?.takeIf { !it.deleted }

    fun outfit(id: String): TodayOutfit? = outfits[id]

    /** 试穿页当前套快照进会话，定版按 outfitId 解析到同一套，不回退初始套。 */
    fun rememberOutfit(outfit: TodayOutfit) {
        outfits[outfit.id] = outfit
        outfit.items.forEach { item ->
            if (item.id.isNotBlank()) {
                put(
                    SessionItem(
                        id = item.id,
                        name = item.name,
                        category = item.kind.toCategory(),
                        meta = item.detail,
                        imageRes = item.kind.demoImageRes(),
                    ),
                )
            }
        }
    }

    /** 20 编辑回写演示会话：名称、品类、季节、标签参数、删除都落在这里。 */
    fun applyEdit(editable: EditableItem, deleted: Boolean) {
        val current = items[editable.id] ?: return
        items[editable.id] = current.copy(
            name = editable.name,
            category = editable.category ?: current.category,
            seasons = if (editable.hasSeasons) editable.seasons else current.seasons,
            tagParams = if (editable.hasTagParams) {
                editable.tagParams
            } else {
                current.tagParams
            },
            deleted = deleted,
        )
    }

    /** 08 详情喜欢、删除回写演示会话。记录穿着只进穿着记录，不回写展示字段。 */
    fun applyDetail(data: ItemDetailData, deleted: Boolean) {
        val current = items[data.id] ?: return
        items[data.id] = current.copy(
            name = data.name,
            liked = data.liked,
            deleted = deleted,
        )
    }

    fun wearRecordsOf(itemId: String): List<WearRecord> =
        wearRecords.value.filter { it.itemId == itemId }

    fun allWearRecords(): List<WearRecord> = wearRecords.value

    /** 全部演示穿着记录的持续观察流，写记录即发射新列表。 */
    fun observeWearRecords(): Flow<List<WearRecord>> = wearRecords.asStateFlow()

    internal fun addDemoWearRecords(records: List<WearRecord>) {
        records.forEach { record ->
            val item = items[record.itemId]
            check(item != null && !item.deleted) { "演示会话里没有这件单品" }
        }
        wearRecords.value = wearRecords.value + records
    }

    internal fun deleteDemoWearRecords(ids: List<String>) {
        wearRecords.value = wearRecords.value.filterNot { it.id in ids }
    }
}

private fun GarmentKind.toCategory(): Category = when (this) {
    GarmentKind.COAT -> Category.OUTERWEAR
    GarmentKind.TOP -> Category.TOP
    GarmentKind.BOTTOM -> Category.BOTTOM
    GarmentKind.DRESS -> Category.DRESS
    GarmentKind.SHOES -> Category.SHOES
    GarmentKind.BAG -> Category.BAG
}

@DrawableRes
private fun GarmentKind.demoImageRes(): Int = when (this) {
    GarmentKind.COAT -> R.drawable.demo_item_coat
    GarmentKind.TOP -> R.drawable.demo_item_knit
    GarmentKind.BOTTOM -> R.drawable.demo_item_trousers
    GarmentKind.DRESS -> R.drawable.demo_item_skirt
    GarmentKind.SHOES -> R.drawable.demo_item_loafers
    GarmentKind.BAG -> R.drawable.demo_item_tote
}

/**
 * 演示定版的穿着记录仓储：与真实仓储同一接口、同一记录器逻辑，
 * 只写演示会话内存，不碰生产本地库。误确认纠正按记录 id 真实撤销。
 */
class DemoWearRecordRepository(
    private val store: DemoSessionStore,
) : WearRecordRepository {
    override fun observeWearRecords(itemId: String): Flow<List<WearRecord>> =
        store.observeWearRecords()
            .map { records -> records.filter { it.itemId == itemId } }

    override fun observeAllWearRecords(): Flow<List<WearRecord>> =
        store.observeWearRecords()

    override suspend fun addWearRecord(record: WearRecord): WearRecord =
        addWearRecords(listOf(record)).first()

    override suspend fun addWearRecords(records: List<WearRecord>): List<WearRecord> {
        store.addDemoWearRecords(records)
        return records
    }

    override suspend fun deleteWearRecord(id: String) = deleteWearRecords(listOf(id))

    override suspend fun deleteWearRecords(ids: List<String>) {
        store.deleteDemoWearRecords(ids)
    }
}

sealed interface ItemResolution {
    data object Loading : ItemResolution
    data class Persisted(val item: WardrobeItem) : ItemResolution
    data class Demo(val item: SessionItem) : ItemResolution
    data object Missing : ItemResolution
}

fun resolveItem(
    itemId: String?,
    roomItems: List<WardrobeItem>?,
    store: DemoSessionStore,
): ItemResolution {
    if (itemId.isNullOrBlank()) return ItemResolution.Missing
    if (roomItems == null) return ItemResolution.Loading
    roomItems.firstOrNull { it.id == itemId }?.let { return ItemResolution.Persisted(it) }
    store.item(itemId)?.let { return ItemResolution.Demo(it) }
    return ItemResolution.Missing
}

sealed interface OutfitResolution {
    data object Loading : OutfitResolution
    data class Persisted(val outfit: Outfit, val items: List<WardrobeItem>) : OutfitResolution
    data class Demo(val outfit: TodayOutfit) : OutfitResolution

    /** 真实搭配缺件：明示不完整，不拿演示单品补位。 */
    data class Incomplete(val message: String) : OutfitResolution
    data object Empty : OutfitResolution
}

fun resolveOutfit(
    outfitId: String?,
    roomOutfits: List<Outfit>?,
    roomItems: List<WardrobeItem>?,
    store: DemoSessionStore,
): OutfitResolution {
    if (outfitId.isNullOrBlank()) return OutfitResolution.Empty
    if (roomOutfits == null || roomItems == null) return OutfitResolution.Loading
    val outfit = roomOutfits.firstOrNull { it.id == outfitId }
    if (outfit != null) {
        val byId = roomItems.associateBy { it.id }
        val items = outfit.itemIds.map { byId[it] }
        if (items.any { it == null }) {
            return OutfitResolution.Incomplete(
                "这套里有单品已经不在衣橱里了，先回搭配页调整，再定版。",
            )
        }
        return OutfitResolution.Persisted(outfit, items.filterNotNull())
    }
    store.outfit(outfitId)?.let { return OutfitResolution.Demo(it) }
    return OutfitResolution.Empty
}

fun WardrobeItem.toEditableItem(): EditableItem = EditableItem(
    id = id,
    name = name,
    categoryLabel = tagParams?.subcategory?.let { "${category.flowLabel()} · ${it.label}" }
        ?: category.flowLabel(),
    seasonLabel = seasons.takeIf { it.isNotEmpty() }
        ?.joinToString("、") { it.flowLabel() } ?: "未标注",
    photoLabel = if (photoHash.isNotBlank()) "已录入照片" else "",
    category = category,
    seasons = seasons.toSet(),
    tagParams = tagParams,
    // 真实单品参数与季节为空也是真状态，撤销回空必须写空。
    hasTagParams = true,
    hasSeasons = true,
    // 真实照片哈希带进编辑页显真图、换图可撤销（Issue #239）。
    photoHash = photoHash.takeIf { it.isNotBlank() },
    hasPhoto = true,
    // 照片组由宿主观察照片流注入（Issue #270）；单品模型自带时直接带入。
    photos = photos,
    hasPhotos = photos.isNotEmpty(),
    photosBaseSignature = photoGroupSignature(photos),
)

fun SessionItem.toEditableItem(): EditableItem = EditableItem(
    id = id,
    name = name,
    categoryLabel = tagParams?.subcategory?.let { "${category.flowLabel()} · ${it.label}" }
        ?: category.flowLabel(),
    seasonLabel = seasons.takeIf { it.isNotEmpty() }
        ?.joinToString("、") { it.flowLabel() } ?: seasonLabel,
    category = category,
    seasons = seasons,
    tagParams = tagParams,
    hasTagParams = true,
    hasSeasons = true,
)


/**
 * 详情方案 A 字段表（Issue #239）：核心表格只放品类/子品类/颜色/季节/
 * 版型/图案，更多参数折叠放其余已保存字段。没填不生成行；
 * 置信度、来源、不确定标记、冲突约束等质量层不进详情，
 * 尺码/身高/体重/存放/状态/上次穿/利用率模型里就没有，不展示。
 */
fun detailFieldsFor(
    category: Category,
    colorName: String?,
    seasons: Collection<Season>,
    params: ItemTagParams?,
    tags: List<String> = emptyList(),
    note: String? = null,
): Pair<List<DetailField>, List<DetailField>> {
    fun row(label: String, value: String?): DetailField? =
        value?.takeIf { it.isNotBlank() }?.let { DetailField(label, it) }
    fun <T> labels(values: List<T>, label: (T) -> String): String? =
        values.takeIf { it.isNotEmpty() }?.joinToString("、") { label(it) }
    fun yesNo(value: Boolean?): String? = value?.let { if (it) "是" else "否" }

    val core = listOfNotNull(
        row("品类", category.flowLabel()),
        row("子品类", params?.subcategory?.label),
        row("颜色", colorName),
        row(
            "季节",
            seasons.distinct().takeIf { it.isNotEmpty() }
                ?.joinToString("、") { it.flowLabel() },
        ),
        row("版型", params?.silhouette?.label),
        row("图案", params?.pattern?.label),
    )
    val more = listOfNotNull(
        row("辅色", labels(params?.secondaryColors.orEmpty()) { it.name }),
        row("色系", params?.colorFamily?.label),
        row("明度", params?.lightness?.label),
        row("冷暖", params?.temperature?.label),
        row("饱和度", params?.saturation?.label),
        row("图案强度", params?.patternIntensity?.label),
        row("长度", params?.length?.label),
        row("袖长", params?.sleeveLength?.label),
        row("袖型", params?.sleeveShape?.label),
        row("领型", params?.neckline?.label),
        row("腰线", params?.waistline?.label),
        row("下装版型", params?.bottomShape?.label),
        row("门襟", params?.closure?.label),
        row("细节", labels(params?.details.orEmpty()) { it.label }),
        row("鞋型", params?.shoeShape?.label),
        row("包型", params?.bagShape?.label),
        row("包大小", params?.bagSize?.label),
        row("材质外观", params?.materialLook?.label),
        row("质感", labels(params?.texture.orEmpty()) { it.label }),
        row("厚度", params?.thickness?.label),
        row("保暖度", params?.warmth?.let { "$it/5" }),
        row("透度", params?.sheerness?.label),
        row(
            "适合温度",
            params?.tempRange?.let { "${it.minC}°C 到 ${it.maxC}°C" },
        ),
        row("特性", labels(params?.traits.orEmpty()) { it.label }),
        row("风格", labels(params?.styleTags.orEmpty()) { it.label }),
        row("场合", labels(params?.occasions.orEmpty()) { it.label }),
        row("正式度", params?.formality?.let { "$it/5" }),
        row("显眼程度", params?.prominence?.label),
        row("穿着层次", labels(params?.layerRoles.orEmpty()) { it.label }),
        row("可作内搭", yesNo(params?.canLayerInner)),
        row("可作外搭", yesNo(params?.canLayerOuter)),
        row("适合下装", labels(params?.pairsWithBottom.orEmpty()) { it.label }),
        row("适合上装长度", labels(params?.pairsWithTopLength.orEmpty()) { it.label }),
        row("适合鞋", labels(params?.pairsWithShoes.orEmpty()) { it.label }),
        row("需要腰线强调", yesNo(params?.needsWaistDefinition)),
        row("穿法提示", labels(params?.stylingTips.orEmpty()) { it }),
        row("标签", labels(tags.filter { it.isNotBlank() }) { it }),
        row("备注", note),
    )
    return core to more
}

fun WardrobeItem.toDetailData(): ItemDetailData {
    val (core, more) = detailFieldsFor(category, colorName, seasons, tagParams, tags, note)
    return ItemDetailData(
        id = id,
        name = name,
        meta = listOfNotNull(
            colorName?.takeIf { it.isNotBlank() }, category.flowLabel(),
        ).joinToString(" · "),
        coreFields = core,
        moreFields = more,
        // 真实单品不带演示图，大图按真实照片哈希显示（Issue #239）。
        imageRes = null,
        photoHash = photoHash.takeIf { it.isNotBlank() },
        photos = photos,
        note = note?.takeIf { it.isNotBlank() },
        tags = tags.filter { it.isNotBlank() },
        excludeFromRecommendation = excludeFromRecommendation,
        combos = emptyList(),
    )
}

/**
 * 详情常搭组合真数据（Issue #239）：已保存搭配里含本件、未删除的，
 * 按最近更新取两套；卡面显搭配名和同套其他单品的真实照片，
 * 其他单品已删或没照片时该半幅诚实占位，不编造组合。
 * 没有这样的搭配返回空，页面整段不占位（方案 A）。
 */
fun detailCombosFor(
    itemId: String,
    outfits: List<Outfit>,
    items: List<WardrobeItem>,
): List<ComboSuggestion> {
    val itemById = items.filter { it.deletedAt == null }.associateBy { it.id }
    return outfits
        .filter { it.deletedAt == null && itemId in it.itemIds }
        .sortedByDescending { it.updatedAt }
        .take(2)
        .map { outfit ->
            val others = outfit.itemIds.filter { it != itemId }
                .mapNotNull { itemById[it] }
            ComboSuggestion(
                label = outfit.name,
                outfitId = outfit.id,
                photoHashA = others.getOrNull(0)?.photoHash?.takeIf { it.isNotBlank() },
                photoHashB = others.getOrNull(1)?.photoHash?.takeIf { it.isNotBlank() },
                isFavorite = outfit.isFavorite,
                isLiked = outfit.isLiked,
            )
        }
}

fun SessionItem.toDetailData(): ItemDetailData {
    // 演示会话没有独立颜色字段，不从 meta 文案里猜颜色行。
    val (core, more) = detailFieldsFor(category, null, seasons, tagParams)
    return ItemDetailData(
        id = id,
        name = name,
        meta = meta.ifBlank { category.flowLabel() },
        coreFields = core,
        moreFields = more,
        imageRes = imageRes,
        liked = liked,
        combos = if (id == ItemDetailData().id) ItemDetailData().combos else emptyList(),
    )
}

fun persistedFinalizeSlots(items: List<WardrobeItem>): List<FinalizeSlot> = items.map { item ->
    FinalizeSlot(
        partLabel = item.category.flowLabel(),
        itemName = item.name,
        itemId = item.id,
        photoHash = item.photoHash.takeIf { it.isNotBlank() },
    )
}

fun demoFinalizeSlots(outfit: TodayOutfit): List<FinalizeSlot> =
    outfit.items.map { item ->
        FinalizeSlot(
            // 部位标签按单品品类，不按清单位置硬套：包是包，连衣裙是连衣裙。
            partLabel = item.kind.toCategory().flowLabel(),
            itemName = item.name,
            itemId = item.id,
            photoHash = item.photoHash,
        )
    }

/**
 * 真实单品喜欢状态的本机偏好。数据模型没有喜欢字段，先存本机偏好，
 * 重启后仍在；演示单品的喜欢只进演示会话，不写这里。
 */
object LikedPrefs {
    private const val PREFS_NAME = "liked-items"
    private const val KEY_IDS = "liked-ids"

    fun load(context: Context): Set<String> =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_IDS, emptySet())
            ?.toSet() ?: emptySet()

    fun save(context: Context, ids: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_IDS, ids)
            .apply()
    }
}

/**
 * 收藏与喜欢两个列表各自移除过的搭配 id，本机偏好持久化（Issue #132）。
 * 引用已删单品的套在本页移除后，重启不再复现；两列表分开记，
 * 移除一处不影响另一处。清空全部数据时由 BackupService 同步清掉。
 */
object RemovedOutfitPrefs {
    const val PREFS_NAME = "outfit-lists"
    private const val KEY_REMOVED_FAVORITES = "removed-favorite-ids"
    private const val KEY_REMOVED_LIKES = "removed-like-ids"

    fun loadFavorites(context: Context): Set<String> = load(context, KEY_REMOVED_FAVORITES)

    fun loadLikes(context: Context): Set<String> = load(context, KEY_REMOVED_LIKES)

    fun saveFavorites(context: Context, ids: Set<String>) =
        save(context, KEY_REMOVED_FAVORITES, ids)

    fun saveLikes(context: Context, ids: Set<String>) =
        save(context, KEY_REMOVED_LIKES, ids)

    private fun load(context: Context, key: String): Set<String> =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(key, emptySet())
            ?.toSet() ?: emptySet()

    private fun save(context: Context, key: String, ids: Set<String>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(key, ids)
            .apply()
    }
}
