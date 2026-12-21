package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.tryon.ExplodedLayout
import com.wenwen.wardrobe.ui.tryon.TryOnSavedState
import com.wenwen.wardrobe.ui.tryon.explodedLayout
import com.wenwen.wardrobe.ui.tryon.sortedTryOnItems
import com.wenwen.wardrobe.ui.tryon.tryOnItemKeys
import com.wenwen.wardrobe.ui.tryon.tryOnLayerLabel
import com.wenwen.wardrobe.ui.tryon.validated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Issue #368：图层整合进分解，层名按品类、件数版式不留空、旧保存态映射。 */
class TryOnExploded368ControllerTest {

    private fun item(name: String, category: Category?, warmth: Int? = null) = TodayItem(
        name = name,
        detail = "",
        kind = GarmentKind.TOP,
        id = name,
        category = category,
        warmth = warmth,
    )

    @Test fun layerLabelFromCategoryNotPosition() {
        // 用户截图同套乱序：衬衫、牛仔裤、羽绒服、乐福鞋
        val items = listOf(
            item("浅蓝条纹长袖衬衫", Category.TOP),
            item("深蓝阔腿牛仔长裤", Category.BOTTOM),
            item("蓝灰长款连帽羽绒服", Category.OUTERWEAR, warmth = 5),
            item("黑色乐福鞋", Category.SHOES),
        )
        val sorted = sortedTryOnItems(items)
        assertEquals(
            listOf("蓝灰长款连帽羽绒服", "浅蓝条纹长袖衬衫", "深蓝阔腿牛仔长裤", "黑色乐福鞋"),
            sorted.map { it.name },
        )
        assertEquals(
            listOf("外层", "内搭", "下装", "鞋履"),
            sorted.map { tryOnLayerLabel(it.category) },
        )
        assertEquals(ExplodedLayout.GRID, explodedLayout(sorted))
    }

    @Test fun stableKeysSurviveReorderAndBlankIds() {
        // Issue #385：空 id 演示单品不用排序后下标兜底，
        // 重排后同一件仍是同一个 key，内容相同多件 key 不重复。
        val coat = TodayItem("奶油开衫", "米白", GarmentKind.COAT, category = Category.OUTERWEAR)
        val shoes = TodayItem("乐福鞋", "黑色", GarmentKind.SHOES, category = Category.SHOES)
        val bag = TodayItem("托特包", "燕麦棕", GarmentKind.BAG, category = Category.BAG)
        val withId = item("衬衫", Category.TOP)
        val items = listOf(shoes, coat, withId, bag, shoes.copy())
        val keys = tryOnItemKeys(items)
        assertEquals(items.size, keys.toSet().size)
        assertEquals("tryon:item:衬衫", keys[2])
        // 排序（外到内）后 key 跟随单品，不跟随位置。
        val keyedSorted = items.zip(keys)
            .sortedBy { (it, _) -> com.wenwen.wardrobe.ui.tryon.tryOnLayerOrder(it.category) }
        assertEquals(keys[1], keyedSorted.first { it.first == coat }.second)
        assertEquals(keys[3], keyedSorted.first { it.first == bag }.second)
        // 入参重排后，内容可分辨的单品 key 不变。
        val reordered = listOf(bag, withId, coat)
        assertEquals(
            listOf(keys[3], keys[2], keys[1]),
            tryOnItemKeys(reordered),
        )
    }

    @Test fun dressAndMissingCategoryLabels() {
        assertEquals("连衣裙", tryOnLayerLabel(Category.DRESS))
        assertEquals("配饰", tryOnLayerLabel(Category.ACCESSORY))
        assertNull(tryOnLayerLabel(Category.OTHER))
        assertNull(tryOnLayerLabel(null))
    }

    @Test fun layoutByCount() {
        val outer = item("外套", Category.OUTERWEAR)
        val top = item("衬衫", Category.TOP)
        val bottom = item("长裤", Category.BOTTOM)
        val shoes = item("鞋", Category.SHOES)
        val bag = item("包", Category.BAG)
        val scarf = item("围巾", Category.ACCESSORY)
        assertEquals(ExplodedLayout.SINGLE, explodedLayout(listOf(top)))
        assertEquals(ExplodedLayout.PAIR, explodedLayout(listOf(top, bottom)))
        assertEquals(ExplodedLayout.OUTER_TOP, explodedLayout(listOf(outer, top, bottom)))
        assertEquals(ExplodedLayout.GRID, explodedLayout(listOf(top, bottom, shoes)))
        assertEquals(
            ExplodedLayout.FIVE_OUTER,
            explodedLayout(listOf(outer, top, bottom, shoes, bag)),
        )
        assertEquals(
            ExplodedLayout.GRID,
            explodedLayout(listOf(top, bottom, shoes, bag, scarf)),
        )
        assertEquals(
            ExplodedLayout.GRID_SCROLL,
            explodedLayout(listOf(outer, top, bottom, shoes, bag, scarf)),
        )
    }

    @Test fun multiOuterBothLabeledOuterAndStableOrder() {
        val items = listOf(
            item("衬衫", Category.TOP),
            item("大衣", Category.OUTERWEAR),
            item("羽绒服", Category.OUTERWEAR),
        )
        val sorted = sortedTryOnItems(items)
        assertEquals(listOf("大衣", "羽绒服", "衬衫"), sorted.map { it.name })
        assertEquals(
            listOf("外层", "外层", "内搭"),
            sorted.map { tryOnLayerLabel(it.category) },
        )
    }

    @Test fun legacyLayersSegmentMapsToExploded() {
        val validated = TryOnSavedState(segment = "LAYERS").validated()
        assertEquals("EXPLODED", validated?.segment)
    }
}
