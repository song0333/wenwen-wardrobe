package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchSaveCompletion
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.match.demoMatchController
import com.wenwen.wardrobe.ui.match.toMatchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Issue #598 搭配片2：AI 理由与当前套绑定。
 * 真实推荐理由才写入，亲手改变当前套清除，锁定与心动保存不清除，
 * 无理由不造假；保存请求带真实理由落库。
 */
class MatchLayout598Test {

    private fun realItem(id: String, category: Category, name: String) =
        WardrobeItem(
            id = id,
            name = name,
            category = category,
            colorName = "奶白",
            photoHash = "hash-$id",
            createdAt = 1L,
            updatedAt = 1L,
        ).toMatchItem()

    /** 真实池起始自动补全一套，每部位两件供换件类用例。 */
    private fun autoCompleted(): MatchController {
        val pool = listOf(
            realItem("t1", Category.TOP, "上衣一"),
            realItem("t2", Category.TOP, "上衣二"),
            realItem("b1", Category.BOTTOM, "下装一"),
            realItem("b2", Category.BOTTOM, "下装二"),
            realItem("o1", Category.OUTERWEAR, "外套一"),
            realItem("o2", Category.OUTERWEAR, "外套二"),
            realItem("s1", Category.SHOES, "鞋一"),
            realItem("s2", Category.SHOES, "鞋二"),
            realItem("bag1", Category.BAG, "包一"),
        )
        val controller = MatchController(emptyList())
        controller.reconcilePool(pool)
        return controller
    }

    @Test fun initialAutoCompleteWritesRealReason() {
        val controller = autoCompleted()
        assertNotNull(controller.itemOf(MatchSlot.TOP))
        assertNotNull(controller.itemOf(MatchSlot.BOTTOM))
        assertTrue(!controller.aiReason.isNullOrBlank())
        // 理由随试穿套与保存请求带走，不另造一句。
        assertEquals(
            controller.aiReason,
            controller.currentTryOnOutfit()?.reason,
        )
        val request = controller.beginSave()
        assertNotNull(request)
        assertEquals(controller.aiReason, request?.aiReason)
        assertEquals(
            MatchSaveCompletion.MATCHED,
            controller.completeSave(request!!),
        )
        // 心动保存本身不改变当前套，理由保留。
        assertTrue(!controller.aiReason.isNullOrBlank())
    }

    @Test fun demoDirectSelectionHasNoReason() {
        // 演示初始套是直接给定的选择，没有真实推荐理由整行隐藏。
        assertNull(demoMatchController().aiReason)
    }

    @Test fun manualChangesClearReason() {
        autoCompleted().also { controller ->
            val alt = controller.optionsOf(MatchSlot.BOTTOM)
                .first { it.id != controller.itemOf(MatchSlot.BOTTOM)?.id }
            assertTrue(controller.replace(MatchSlot.BOTTOM, alt))
            assertNull(controller.aiReason)
        }
        autoCompleted().also { controller ->
            assertTrue(controller.rotate(MatchSlot.TOP))
            assertNull(controller.aiReason)
        }
        autoCompleted().also { controller ->
            assertTrue(controller.clearSlot(MatchSlot.SHOES))
            assertNull(controller.aiReason)
        }
        autoCompleted().also { controller ->
            assertTrue(controller.shuffleUnlocked(Random(7)) > 0)
            assertNull(controller.aiReason)
        }
        autoCompleted().also { controller ->
            val outcome = controller.aiPickForSlot(MatchSlot.TOP)
            assertTrue(outcome.changed)
            // 单部位挑一件的理由不作整套理由，旧整套理由清除。
            assertNull(controller.aiReason)
        }
    }

    @Test fun lockAndNoChangeCompleteKeepReason() {
        val controller = autoCompleted()
        val reason = controller.aiReason
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertEquals(reason, controller.aiReason)
        assertTrue(controller.toggleLock(MatchSlot.TOP))
        assertEquals(reason, controller.aiReason)
        // 已选齐再点 AI 补全无变更，理由仍对应当前套保留。
        val outcome = controller.aiComplete()
        assertTrue(!outcome.changed)
        assertEquals(reason, controller.aiReason)
        // 围绕它无空位可补时只预锁定，当前套没变理由保留。
        controller.aroundSlot(MatchSlot.TOP)
        assertEquals(reason, controller.aiReason)
    }

    @Test fun aiCompleteFillingEmptyWritesReason() {
        // 鞋位未选（非亲手留空）时 AI 补全填入并写入真实理由。
        val pool = listOf(
            realItem("t1", Category.TOP, "上衣一"),
            realItem("b1", Category.BOTTOM, "下装一"),
            realItem("o1", Category.OUTERWEAR, "外套一"),
            realItem("s1", Category.SHOES, "鞋一"),
        )
        val controller = MatchController(
            pool = pool,
            initialSelections = mapOf(
                MatchSlot.TOP to pool[0],
                MatchSlot.BOTTOM to pool[1],
                MatchSlot.OUTERWEAR to pool[2],
            ),
        )
        assertNull(controller.aiReason)
        val outcome = controller.aiComplete()
        assertTrue(outcome.changed)
        assertNotNull(controller.itemOf(MatchSlot.SHOES))
        assertTrue(!controller.aiReason.isNullOrBlank())
    }
}
