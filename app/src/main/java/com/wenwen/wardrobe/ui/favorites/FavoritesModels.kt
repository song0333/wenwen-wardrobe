package com.wenwen.wardrobe.ui.favorites

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 收藏卡里一件单品的小图。真实单品带照片哈希，演示单品带演示图，两者不混。 */
data class FavoriteItemThumb(
    val id: String,
    val name: String,
    val photoHash: String? = null,
    @DrawableRes val imageRes: Int? = null,
)

/**
 * 收藏页一张卡（Issue #167）。生产条目由 Room 收藏搭配与真实单品映射，
 * 封面与小图只带真实照片哈希；演示条目只给 Preview、截图与测试显式注入。
 * missingItemCount 是引用了已删单品的件数，本页提示并可移除，不进失效页。
 */
data class FavoriteOutfitEntry(
    val id: String,
    val name: String,
    /** 日期文案。真实搭配没有收藏时间字段，只报日期不冒充收藏时间。 */
    val dateLabel: String? = null,
    /** 一句 AI 理由，或存在单品名连接；都没有时为空，不编造。 */
    val detailLine: String? = null,
    /** 场景筛选值。真实搭配无场景字段，确定性命中才有，判不出只在全部出现。 */
    val scene: String? = null,
    val coverPhotoHash: String? = null,
    @DrawableRes val coverImageRes: Int? = null,
    val items: List<FavoriteItemThumb> = emptyList(),
    val missingItemCount: Int = 0,
) {
    val hasMissingItem: Boolean get() = missingItemCount > 0
}

/** 收藏页四种状态互斥，判定在数据层，界面只负责显示（同 #164 衣橱口径）。 */
sealed interface FavoritesUiState {
    data object Loading : FavoritesUiState

    /** 一套收藏都没有，诚实空状态，不塞演示卡。 */
    data object Empty : FavoritesUiState

    /** 读取失败且没有可用数据。界面给重新读取入口，不静默删数据。 */
    data class Error(
        val message: String,
        /** 本地库没接好这类重试也恢复不了的错误不给无效重试按钮。 */
        val canRetry: Boolean = true,
    ) : FavoritesUiState

    data class Content(
        val entries: List<FavoriteOutfitEntry>,
        /** 有旧数据但这次没读成功/正在重读时的提示，内容仍是上次读到的真实收藏。 */
        val warning: String? = null,
        /** warning 是否给「重新读取」入口，正在重读时不给，避免重复点。 */
        val canRetryWarning: Boolean = false,
    ) : FavoritesUiState
}

private val FAVORITE_SCENES = listOf("日常", "通勤", "约会")

/**
 * 场景确定性判定：搭配名或任一存在单品的标签精确命中场景词才算，
 * 多个命中按日常、通勤、约会顺序取第一个；判不出返回空，只在全部出现，
 * 不拿推断冒充真实场景。
 */
fun favoriteSceneOf(outfit: Outfit, items: List<WardrobeItem>): String? {
    val hits = FAVORITE_SCENES.filter { scene ->
        outfit.name.contains(scene) ||
            items.any { item -> item.tags.any { tag -> tag.trim() == scene } }
    }
    // 命中多个场景判不出归属，返回空只在全部出现，不任意选一个冒充事实。
    return hits.singleOrNull()
}

private val favoriteDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)

/** 日期只报月日，不写「收藏」：库里没有收藏时间，创建时间不等于收藏时间。 */
fun favoriteDateLabel(outfit: Outfit, zoneId: ZoneId = ZoneId.systemDefault()): String? {
    val millis = outfit.createdAt.takeIf { it > 0L } ?: outfit.updatedAt
    if (millis <= 0L) return null
    return Instant.ofEpochMilli(millis).atZone(zoneId).format(favoriteDateFormatter)
}

/**
 * Room 收藏搭配到收藏卡的唯一映射（Issue #167）。
 * 只认调用方传入的收藏列表（仓储已按 isFavorite 过滤），与喜欢双列表不合并；
 * 引用已删单品只计数提示，存在单品带真实照片，不补演示图。
 */
fun Outfit.toFavoriteEntry(
    itemsById: Map<String, WardrobeItem>,
    zoneId: ZoneId = ZoneId.systemDefault(),
): FavoriteOutfitEntry {
    val present = itemIds.mapNotNull { itemsById[it] }
    val thumbs = present.take(4).map { item ->
        FavoriteItemThumb(
            id = item.id,
            name = item.name,
            photoHash = item.photoHash.takeIf { it.isNotBlank() },
        )
    }
    val detail = aiReason?.takeIf { it.isNotBlank() }?.let { "AI：$it" }
        ?: present.joinToString(" · ") { it.name }.takeIf { it.isNotBlank() }
    return FavoriteOutfitEntry(
        id = id,
        name = name,
        dateLabel = favoriteDateLabel(this, zoneId),
        detailLine = detail,
        scene = favoriteSceneOf(this, present),
        coverPhotoHash = tryOnPhotoHash?.takeIf { it.isNotBlank() }
            ?: present.firstNotNullOfOrNull { it.photoHash.takeIf { hash -> hash.isNotBlank() } },
        items = thumbs,
        missingItemCount = itemIds.size - present.size,
    )
}

/**
 * 生产收藏状态判定（Issue #167）：收藏流与单品流分别记失败，
 * 任一路首帧未到是加载；失败且没有可用收藏是错误；有旧数据保留内容
 * 并明示没能更新；空收藏是空态。任何分支都不塞演示数据。
 */
fun favoritesUiState(
    favoriteOutfits: List<Outfit>?,
    items: List<WardrobeItem>?,
    favoritesLoadFailed: Boolean,
    itemsLoadFailed: Boolean,
    refreshing: Boolean = false,
    zoneId: ZoneId = ZoneId.systemDefault(),
): FavoritesUiState {
    val loadFailed = favoritesLoadFailed || itemsLoadFailed
    return when {
        // 任一路首帧未到且已失败：没有可用条目，进可重试错误态，
        // 不无限停在加载（单品流先失败、收藏流后发射也一样）。
        (favoriteOutfits == null || items == null) && loadFailed ->
            FavoritesUiState.Error("收藏没读出来，请再试一次")
        favoriteOutfits == null || items == null -> FavoritesUiState.Loading
        favoriteOutfits.isEmpty() && loadFailed ->
            FavoritesUiState.Error("收藏没读出来，请再试一次")
        favoriteOutfits.isEmpty() && refreshing -> FavoritesUiState.Loading
        favoriteOutfits.isEmpty() -> FavoritesUiState.Empty
        else -> {
            // 已删单品不进映射：封面与小图只请求存活单品照片（Issue #191），与喜欢页同口径。
            val itemsById = items.filter { it.deletedAt == null }.associateBy { it.id }
            val entries = favoriteOutfits.map { it.toFavoriteEntry(itemsById, zoneId) }
            when {
                loadFailed -> FavoritesUiState.Content(
                    entries = entries,
                    warning = "收藏没能更新，显示的是上次读到的",
                    canRetryWarning = true,
                )
                refreshing -> FavoritesUiState.Content(
                    entries = entries,
                    warning = "正在重新读取收藏…",
                )
                else -> FavoritesUiState.Content(entries)
            }
        }
    }
}

/**
 * 演示收藏，只给 Preview、截图基准与界面测试显式注入并带演示徽标，
 * 生产宿主不传（Issue #167）。缺失演示套与宿主演示会话同 id。
 */
val demoFavoriteEntries: List<FavoriteOutfitEntry> = listOf(
    FavoriteOutfitEntry(
        id = "outfit-coat-commute",
        name = "驼色大衣通勤",
        dateLabel = "12月15日收藏",
        detailLine = "AI：驼色配浅灰，干练显气色",
        scene = "通勤",
        coverImageRes = R.drawable.demo_item_coat,
        items = demoFavoriteThumbs(),
        missingItemCount = 1,
    ),
    FavoriteOutfitEntry(
        id = "outfit-knit-daily",
        name = "奶白针织日常",
        dateLabel = "12月12日收藏",
        detailLine = "AI：奶白配牛仔蓝，清爽柔软",
        scene = "日常",
        coverImageRes = R.drawable.demo_item_top,
        items = demoFavoriteThumbs(),
    ),
    FavoriteOutfitEntry(
        id = "outfit-blazer-commute",
        name = "藏青西装通勤",
        dateLabel = "12月8日收藏",
        detailLine = "AI：藏青配黑裤，利落显精神",
        scene = "通勤",
        coverImageRes = R.drawable.demo_item_blazer,
        items = demoFavoriteThumbs(),
    ),
)

private fun demoFavoriteThumbs(): List<FavoriteItemThumb> = listOf(
    FavoriteItemThumb("demo-coat", "驼色大衣", imageRes = R.drawable.demo_item_coat),
    FavoriteItemThumb("demo-top", "奶白针织", imageRes = R.drawable.demo_item_top),
    FavoriteItemThumb("demo-trousers", "浅灰直筒裤", imageRes = R.drawable.demo_item_trousers),
    FavoriteItemThumb("demo-loafers", "乐福鞋", imageRes = R.drawable.demo_item_loafers),
)
