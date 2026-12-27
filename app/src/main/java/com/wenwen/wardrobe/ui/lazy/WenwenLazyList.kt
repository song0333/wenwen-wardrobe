package com.wenwen.wardrobe.ui.lazy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/**
 * Issue #192a 长列表 Lazy 基础：192b 页面接线统一走这里，
 * 稳定 key、contentType 与底部留白口径只定一处，页面不各写一份。
 * 本文件不改任何现有页面几何，接线在 192b 逐页做并附亮暗量测。
 */
object WenwenLazyContentType {
    const val HEADER = "header"
    const val OUTFIT_CARD = "outfit-card"
    const val ITEM_CARD = "item-card"
    const val PENDING_ROW = "pending-row"
    const val PHOTO_CELL = "photo-cell"
    const val SECTION = "section"
}

/** 集合页默认底部留白：毛玻璃底栏总占用 82dp 加净空 10dp，令牌口径 92dp（#625 量测），最后一项完整可点。 */
fun wenwenLazyBottomPadding(): PaddingValues =
    PaddingValues(bottom = WenwenTokens.BottomBar.contentBottomPadding)

/**
 * 通用懒列：首屏只组合可见项，key 以业务 id 为准（增删锚定原单品，不用下标），
 * contentType 区分卡片种类复用组合。header 段（如标题/筛选）以固定 key 占首项。
 */
@Composable
fun <T> WenwenLazyColumn(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentType: (T) -> Any? = { null },
    contentPadding: PaddingValues = wenwenLazyBottomPadding(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    header: (LazyListScope.() -> Unit)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
    ) {
        header?.invoke(this)
        items(items = items, key = key, contentType = contentType) { item ->
            itemContent(item)
        }
    }
}
