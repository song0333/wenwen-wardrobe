package com.wenwen.wardrobe.ui.navigation

import android.content.Context
import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.model.WearRecord
import com.wenwen.wardrobe.domain.repository.WearRecordRepository
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.match.demoMatchPool
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayOutfit
import com.wenwen.wardrobe.ui.today.demoTodayOutfits
import com.wenwen.wardrobe.ui.wardrobe.demoWardrobeEntries
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.wenwen.wardrobe.ui.detail.ItemStatus as DetailItemStatus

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

fun ItemStatus.toDetailStatus(): DetailItemStatus = when (this) {
    ItemStatus.WEARABLE -> DetailItemStatus.WEARABLE
    ItemStatus.WASHING -> DetailItemStatus.WASHING
    ItemStatus.STORED -> DetailItemStatus.STORED
    ItemStatus.NEEDS_REPAIR -> DetailItemStatus.REPAIR
}

fun DetailItemStatus.toDomainStatus(): ItemStatus = when (this) {
    DetailItemStatus.WEARABLE -> ItemStatus.WEARABLE
    DetailItemStatus.WASHING -> ItemStatus.WASHING
    DetailItemStatus.STORED -> ItemStatus.STORED
    DetailItemStatus.REPAIR -> ItemStatus.NEEDS_REPAIR
}

/** 演示会话里的一件单品。只活在本次打开 App 的内存里。 */
data class SessionItem(
    val id: String,
    val name: String,
    val category: Category,
    val seasonLabel: String = "四季",
    val status: ItemStatus = ItemStatus.WEARABLE,
    val meta: String = "",
    @DrawableRes val imageRes: Int = R.drawable.demo_item_coat,
    val wearCount: Int = 0,
    val lastWornDaysAgo: Int? = null,
    val storageLocation: String = "未标注",
    val liked: Boolean = false,
    val deleted: Boolean = false,
)

/**
 * 演示会话存储。种子来自现有演示数据源（详情、衣橱、搭配池、今日套），
 * 同 id 先到为准；编辑、删除、定版记录只改这里，重启即回到演示种子。
 */
class DemoSessionStore {
    private val items = linkedMapOf<String, SessionItem>()
    private val outfits = linkedMapOf<String, TodayOutfit>()
    private val wearRecords = mutableListOf<WearRecord>()
    // 种子最近穿着基线：定版纠正删记录后按剩余记录重算，无剩余回基线，
    // 不把撤销后的单品留成今天穿过。
    private val seedLastWornById = mutableMapOf<String, Int?>()
    // 详情手动记录的最近穿着基线，与定版记录分开：纠正定版不覆盖手动记录。
    private val manualLastWornById = mutableMapOf<String, Int?>()

    init {
        val detail = ItemDetailData()
        put(
            SessionItem(
                id = detail.id,
                name = detail.name,
                category = Category.OUTERWEAR,
                meta = detail.meta,
                imageRes = detail.imageRes ?: R.drawable.demo_item_coat,
                wearCount = detail.wearCount,
                lastWornDaysAgo = detail.lastWornDaysAgo,
                storageLocation = detail.storageLocation,
                status = detail.status.toDomainStatus(),
                liked = detail.liked,
            ),
        )
        // 14 统计页闲置三件与衣橱演示条目同图不同名，独立 id 种子，
        // 点统计行进详情看到的是统计行上那件，不串到衣橱同图单品。
        put(
            SessionItem(
                id = "stats-floral-dress",
                name = "碎花连衣裙",
                category = Category.DRESS,
                imageRes = R.drawable.demo_item_skirt,
                lastWornDaysAgo = 62,
            ),
        )
        put(
            SessionItem(
                id = "stats-denim-jacket",
                name = "牛仔外套",
                category = Category.OUTERWEAR,
                imageRes = R.drawable.demo_item_blazer,
                lastWornDaysAgo = 48,
            ),
        )
        put(
            SessionItem(
                id = "stats-cardigan",
                name = "针织开衫",
                category = Category.TOP,
                imageRes = R.drawable.demo_item_cardigan,
                lastWornDaysAgo = 35,
            ),
        )
        demoWardrobeEntries.forEach { entry ->
            put(
                SessionItem(
                    id = entry.id,
                    name = entry.name,
                    category = entry.category,
                    meta = entry.detail,
                    imageRes = entry.imageRes ?: R.drawable.demo_item_coat,
                    status = entry.status,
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
                    status = item.status,
                ),
            )
        }
        demoTodayOutfits.forEach { outfit ->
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
            seedLastWornById[item.id] = item.lastWornDaysAgo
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

    /** 20 编辑回写演示会话：改名、改状态、删除与撤销删除都落在这里。 */
    fun applyEdit(editable: EditableItem, deleted: Boolean) {
        val current = items[editable.id] ?: return
        items[editable.id] = current.copy(
            name = editable.name,
            status = editable.status,
            deleted = deleted,
        )
    }

    /** 08 详情改状态、喜欢、记录穿着、删除回写演示会话。 */
    fun applyDetail(data: ItemDetailData, deleted: Boolean) {
        val current = items[data.id] ?: return
        // 详情手动记录穿着（次数增加）单独记基线，不进定版记录集；
        // 普通状态回写不固化定版产生的今天。纠正定版只撤销定版那批。
        if (data.wearCount > current.wearCount) {
            manualLastWornById[data.id] = data.lastWornDaysAgo
        }
        items[data.id] = current.copy(
            name = data.name,
            status = data.status.toDomainStatus(),
            wearCount = data.wearCount,
            lastWornDaysAgo = data.lastWornDaysAgo,
            storageLocation = data.storageLocation,
            liked = data.liked,
            deleted = deleted,
        )
    }

    fun wearRecordsOf(itemId: String): List<WearRecord> =
        wearRecords.filter { it.itemId == itemId }

    internal fun addDemoWearRecords(records: List<WearRecord>) {
        records.forEach { record ->
            val item = items[record.itemId]
            check(item != null && !item.deleted) { "演示会话里没有这件单品" }
        }
        records.forEach { record ->
            wearRecords.add(record)
            val item = items.getValue(record.itemId)
            items[record.itemId] = item.copy(
                wearCount = item.wearCount + 1,
                lastWornDaysAgo = 0,
            )
        }
    }

    internal fun deleteDemoWearRecords(ids: List<String>) {
        val removed = wearRecords.filter { it.id in ids }
        wearRecords.removeAll { it.id in ids }
        removed.forEach { record ->
            val item = items[record.itemId] ?: return@forEach
            val remaining = wearRecords.filter { it.itemId == record.itemId }
            val fromRecords = remaining.maxOfOrNull { it.wornDate }?.let {
                (java.time.LocalDate.now().toEpochDay() - it).toInt().coerceAtLeast(0)
            }
            // 种子、手动、剩余定版记录三者取最近（天数最小）。
            val lastWorn = listOfNotNull(
                seedLastWornById[record.itemId],
                manualLastWornById[record.itemId],
                fromRecords,
            ).minOrNull()
            items[record.itemId] = item.copy(
                wearCount = (item.wearCount - 1).coerceAtLeast(0),
                lastWornDaysAgo = lastWorn,
            )
        }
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
        flowOf(store.wearRecordsOf(itemId))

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
    categoryLabel = category.flowLabel(),
    seasonLabel = seasons.takeIf { it.isNotEmpty() }
        ?.joinToString("、") { it.flowLabel() } ?: "未标注",
    status = status,
    photoLabel = if (photoHash.isNotBlank()) "已录入照片" else "",
)

fun SessionItem.toEditableItem(): EditableItem = EditableItem(
    id = id,
    name = name,
    categoryLabel = category.flowLabel(),
    seasonLabel = seasonLabel,
    status = status,
)

fun WardrobeItem.toDetailData(nowMillis: Long = System.currentTimeMillis()): ItemDetailData =
    ItemDetailData(
        id = id,
        name = name,
        meta = listOfNotNull(colorName, category.flowLabel()).joinToString(" · "),
        wearCount = wearCount,
        lastWornDaysAgo = lastWornAt?.let {
            ((nowMillis - it) / 86_400_000L).toInt().coerceAtLeast(0)
        },
        storageLocation = storageLocation ?: "未标注",
        status = status.toDetailStatus(),
        // 真实单品不带演示图：照片文件渲染未接线前详情显示占位文案。
        imageRes = null,
        combos = emptyList(),
    )

fun SessionItem.toDetailData(): ItemDetailData = ItemDetailData(
    id = id,
    name = name,
    meta = meta.ifBlank { category.flowLabel() },
    imageRes = imageRes,
    wearCount = wearCount,
    lastWornDaysAgo = lastWornDaysAgo,
    storageLocation = storageLocation,
    status = status.toDetailStatus(),
    liked = liked,
    combos = if (id == ItemDetailData().id) ItemDetailData().combos else emptyList(),
)

fun persistedFinalizeSlots(items: List<WardrobeItem>): List<FinalizeSlot> = items.map { item ->
    FinalizeSlot(
        partLabel = item.category.flowLabel(),
        itemName = item.name,
        itemId = item.id,
    )
}

fun demoFinalizeSlots(outfit: TodayOutfit): List<FinalizeSlot> =
    outfit.items.map { item ->
        FinalizeSlot(
            // 部位标签按单品品类，不按清单位置硬套：包是包，连衣裙是连衣裙。
            partLabel = item.kind.toCategory().flowLabel(),
            itemName = item.name,
            itemId = item.id,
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
