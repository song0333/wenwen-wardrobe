package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.today.TodayItem
import com.wenwen.wardrobe.ui.tryon.TryOnSavedState
import com.wenwen.wardrobe.ui.tryon.tryOnGridRows
import com.wenwen.wardrobe.ui.tryon.sortedTryOnItems
import com.wenwen.wardrobe.ui.tryon.tryOnItemKeys
import com.wenwen.wardrobe.ui.tryon.validated
import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #368 分解排序与 #420 片 2 自适应网格行规则、旧保存态映射。 */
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
        // 分类胶囊已按 #420 片 2 减法删除，排序仍按外到内。
        assertEquals(listOf(2, 2), tryOnGridRows(sorted.size, hasOuter = true))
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

    @Test fun gridRowsByCount() {
        // Issue #420 片 2：1 大图、2 并排、3 上1下2 或上2下1、
        // 4 件 2x2、5 件上2下3、6 件 3x2、7 件以上区内滚动。
        assertEquals(listOf(1), tryOnGridRows(1, hasOuter = false))
        assertEquals(listOf(2), tryOnGridRows(2, hasOuter = true))
        assertEquals(listOf(1, 2), tryOnGridRows(3, hasOuter = true))
        assertEquals(listOf(2, 1), tryOnGridRows(3, hasOuter = false))
        assertEquals(listOf(2, 2), tryOnGridRows(4, hasOuter = true))
        assertEquals(listOf(2, 3), tryOnGridRows(5, hasOuter = true))
        assertEquals(listOf(2, 3), tryOnGridRows(5, hasOuter = false))
        assertEquals(listOf(3, 3), tryOnGridRows(6, hasOuter = true))
        assertEquals(emptyList<Int>(), tryOnGridRows(7, hasOuter = true))
        assertEquals(emptyList<Int>(), tryOnGridRows(0, hasOuter = false))
    }

    @Test fun multiOuterStableOrder() {
        val items = listOf(
            item("衬衫", Category.TOP),
            item("大衣", Category.OUTERWEAR),
            item("羽绒服", Category.OUTERWEAR),
        )
        val sorted = sortedTryOnItems(items)
        assertEquals(listOf("大衣", "羽绒服", "衬衫"), sorted.map { it.name })

    }

    @Test fun legacyLayersSegmentMapsToExploded() {
        val validated = TryOnSavedState(segment = "LAYERS").validated()
        assertEquals("EXPLODED", validated?.segment)
    }
}
