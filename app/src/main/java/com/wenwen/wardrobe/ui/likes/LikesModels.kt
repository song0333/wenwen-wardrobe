package com.wenwen.wardrobe.ui.likes

import androidx.annotation.DrawableRes
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Outfit
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.favorites.FavoriteItemThumb
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId

/**
 * 15 喜欢页展示条目（Issue #168）。生产条目由 Room 里 isLiked 的真实
 * 搭配映射，封面走第一件未删单品的真实照片哈希；imageRes 只给演示
 * 条目。引用已删单品时 hasMissingItem 为真，页面提示并允许移除喜欢，
 * 不编造已删单品的名称。
 */
data class LikeEntry(
    val outfitId: String,
    val name: String,
    /** 未删单品名称，按搭配内顺序拼接展示。 */
    val itemNames: String,
    val hasMissingItem: Boolean,
    val photoHash: String? = null,
    val dateLabel: String = "",
    @DrawableRes val imageRes: Int? = null,
    /** 单品小图条，与收藏卡统一形态（Issue #294）。 */
    val items: List<FavoriteItemThumb> = emptyList(),
)

/** 喜欢页四种状态互斥，判定在数据层，界面只负责显示（同衣橱页口径）。 */
sealed interface LikesUiState {
    data object Loading : LikesUiState

    /** 还没有喜欢的搭配，引导去今日或洗牌右滑。 */
    data object Empty : LikesUiState

    /** 读取失败。文案说日常话，界面给重试入口，不静默塞演示数据。 */
    data class Error(val message: String) : LikesUiState

    data class Content(
        val entries: List<LikeEntry>,
        /** 有旧数据但这次没读成功/正在重读时的提示，内容仍是上次读到的真实搭配。 */
        val warning: String? = null,
        /** warning 是否给「重新读取」入口，正在重读时不给，避免重复点。 */
        val canRetryWarning: Boolean = false,
    ) : LikesUiState
}

/** Room 搭配到喜欢页条目的唯一映射（Issue #168）。 */
fun Outfit.toLikeEntry(itemsById: Map<String, WardrobeItem>): LikeEntry {
    val present = itemIds.mapNotNull { itemsById[it] }
    return LikeEntry(
        outfitId = id,
        name = name,
        itemNames = present.joinToString(" · ") { it.name },
        hasMissingItem = present.size != itemIds.size,
        // 封面回退与收藏同口径（Issue #523）：试穿图、外套图、首件有图。
        photoHash = tryOnPhotoHash?.takeIf { it.isNotBlank() }
            ?: present.firstOrNull {
                it.category == Category.OUTERWEAR && it.photoHash.isNotBlank()
            }?.photoHash
            ?: present.firstNotNullOfOrNull { it.photoHash.takeIf { hash -> hash.isNotBlank() } },
        dateLabel = likeDateLabel(updatedAt),
        items = present.take(4).map { item ->
            FavoriteItemThumb(
                id = item.id,
                name = item.name,
                photoHash = item.photoHash.takeIf { it.isNotBlank() },
            )
        },
    )
}

/** 喜欢日期只报月日；时间戳无效时留空，不编造日期。 */
fun likeDateLabel(updatedAtMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (updatedAtMillis <= 0L) return ""
    val date = Instant.ofEpochMilli(updatedAtMillis).atZone(zone).toLocalDate()
    return "${date.monthValue}月${date.dayOfMonth}日"
}

/**
 * 生产喜欢页状态判定（Issue #168）：只读 isLiked 的真实搭配，与收藏
 * 双列表不合并。搭配或单品首帧未到是加载（单品未到时判不了缺失，
 * 不先闪一遍假提示）；读失败且没有可用数据是错误；有旧数据保留内容
 * 并明示没更新；没有喜欢的是空态。任何分支都不塞演示数据。
 */
fun likesUiState(
    outfits: List<Outfit>?,
    items: List<WardrobeItem>?,
    loadFailed: Boolean,
    refreshing: Boolean = false,
): LikesUiState {
    val liked = outfits?.filter { it.isLiked && it.deletedAt == null }
    return when {
        liked == null && loadFailed ->
            LikesUiState.Error("喜欢的搭配没读出来，请再试一次")
        liked == null || items == null -> LikesUiState.Loading
        liked.isEmpty() && loadFailed ->
            LikesUiState.Error("喜欢的搭配没读出来，请再试一次")
        liked.isEmpty() && refreshing -> LikesUiState.Loading
        liked.isEmpty() -> LikesUiState.Empty
        else -> {
            val itemsById = items.filter { it.deletedAt == null }.associateBy { it.id }
            LikesUiState.Content(
                entries = liked
                    .sortedByDescending { it.updatedAt }
                    .map { it.toLikeEntry(itemsById) },
                warning = when {
                    loadFailed -> "喜欢的搭配没能更新，显示的是上次读到的"
                    refreshing -> "正在重新读取喜欢的搭配"
                    else -> null
                },
                canRetryWarning = loadFailed,
            )
        }
    }
}

/**
 * 今日/洗牌右滑喜欢整套落库的确定性搭配 id（Issue #168）：同一组单品
 * 不管顺序、隔多久再喜欢，都是同一套，不重复建。id 带 liked 前缀，
 * 与搭配页保存新建的随机 id 不撞。
 */
fun likedOutfitId(itemIds: List<String>): String {
    val key = itemIds.sorted().joinToString(",")
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(key.toByteArray(Charsets.UTF_8))
    return "liked-" + digest.joinToString("") { "%02x".format(it) }.take(32)
}

/** 同一组单品是否同一套（顺序不敏感），喜欢回写判重用。 */
fun sameItemSet(first: List<String>, second: List<String>): Boolean =
    first.size == second.size && first.toSet() == second.toSet()

/** 右滑喜欢新建搭配的名称：首件单品名派生，截断到搭配名上限。 */
fun likedOutfitName(firstItemName: String): String =
    (firstItemName.ifBlank { "喜欢" } + "搭配").take(30)

/**
 * 演示喜欢条目，只给 Preview、截图基准与界面测试显式注入并带演示
 * 徽标；生产路由不传，删除演示数据冒充（Issue #168）。
 */
val demoLikeEntries: List<LikeEntry> = listOf(
    LikeEntry(
        outfitId = "outfit-coat-commute",
        name = "柔和通勤",
        itemNames = "羊绒大衣 · 直筒西裤 · 乐福鞋",
        hasMissingItem = true,
        dateLabel = "12月15日",
        imageRes = R.drawable.demo_item_coat,
        items = demoLikeThumbs(),
    ),
    LikeEntry(
        outfitId = "outfit-weekend",
        name = "周末轻松",
        itemNames = "针织开衫 · 牛仔裤 · 小白鞋",
        hasMissingItem = false,
        dateLabel = "12月12日",
        imageRes = R.drawable.demo_item_cardigan,
        items = demoLikeThumbs(),
    ),
    LikeEntry(
        outfitId = "outfit-date",
        name = "温柔约会",
        itemNames = "碎花连衣裙 · 针织开衫 · 托特包",
        hasMissingItem = false,
        dateLabel = "12月8日",
        imageRes = R.drawable.demo_item_skirt,
        items = demoLikeThumbs(),
    ),
)

private fun demoLikeThumbs(): List<FavoriteItemThumb> = listOf(
    FavoriteItemThumb("demo-coat", "驼色大衣", imageRes = R.drawable.demo_item_coat),
    FavoriteItemThumb("demo-top", "奶白针织", imageRes = R.drawable.demo_item_top),
    FavoriteItemThumb("demo-trousers", "浅灰直筒裤", imageRes = R.drawable.demo_item_trousers),
    FavoriteItemThumb("demo-loafers", "乐福鞋", imageRes = R.drawable.demo_item_loafers),
)
