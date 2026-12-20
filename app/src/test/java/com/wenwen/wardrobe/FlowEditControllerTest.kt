package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.flowedit.EditItemController
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeController
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.flowedit.TryOnState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20/21 纯逻辑：即时生效撤销、定版分线。状态、身体信息与失效页已随减法删除。 */
class FlowEditControllerTest {

    private fun item() = EditableItem(
        id = "item-1",
        name = "米白针织开衫",
        categoryLabel = "上衣",
        seasonLabel = "春秋",
    )

    // ------------------------------------------------------------ 20 编辑

    @Test fun renameAppliesImmediatelyAndUndoRestores() {
        val controller = EditItemController(item())
        assertTrue(controller.rename("米白开衫"))
        assertEquals("米白开衫", controller.item.name)
        assertTrue(controller.canUndo)
        assertTrue(controller.undo())
        assertEquals("米白针织开衫", controller.item.name)
        assertFalse(controller.canUndo)
    }

    @Test fun renameBlankKeepsOriginalName() {
        val controller = EditItemController(item())
        assertFalse(controller.rename("  "))
        assertEquals("米白针织开衫", controller.item.name)
        assertFalse(controller.canUndo)
    }

    @Test fun tagParamsAndCategoryEditUndo() {
        val controller = EditItemController(item())
        controller.updateCategory(
            com.wenwen.wardrobe.domain.model.Category.TOP,
            "上衣 · 针织开衫",
            com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
        )
        assertEquals(
            com.wenwen.wardrobe.domain.model.Subcategory.CARDIGAN,
            controller.item.tagParams!!.subcategory,
        )
        assertTrue(controller.item.tagParams!!.isUserEdited("subcategory"))
        controller.updateTagParams(
            controller.item.tagParams!!.copy(warmth = 3),
        )
        assertEquals(3, controller.item.tagParams!!.warmth)
        assertTrue(controller.undo())
        assertEquals(null, controller.item.tagParams!!.warmth)
    }

    @Test fun seasonToggleCannotClearLastSeason() {
        val controller = EditItemController(
            item().copy(seasons = setOf(com.wenwen.wardrobe.domain.model.Season.SPRING)),
        )
        assertFalse(
            controller.toggleSeason(
                com.wenwen.wardrobe.domain.model.Season.SPRING, "",
            ),
        )
        assertEquals(
            setOf(com.wenwen.wardrobe.domain.model.Season.SPRING),
            controller.item.seasons,
        )
        assertTrue(
            controller.toggleSeason(
                com.wenwen.wardrobe.domain.model.Season.AUTUMN, "春季、秋季",
            ),
        )
        assertEquals(2, controller.item.seasons.size)
    }

    @Test fun deleteThenUndoRestoresItem() {
        val controller = EditItemController(item())
        controller.confirmDelete()
        assertTrue(controller.deleted)
        assertTrue(controller.message!!.contains("不会被删"))
        // 删除后不许再编辑。
        assertFalse(controller.rename("新名"))
        assertTrue(controller.undo())
        assertFalse(controller.deleted)
        assertEquals("米白针织开衫", controller.item.name)
    }

    @Test fun saveFailureKeepsCurrentEdits() {
        val controller = EditItemController(item())
        controller.rename("米白开衫")
        controller.onSaveFailed("本机存储空间不足")
        assertEquals("米白开衫", controller.item.name)
        assertTrue(controller.message!!.contains("已保留当前修改"))
    }

    // ------------------------------------------------------------ 21 定版

    private fun finalize(tryOn: TryOnState = TryOnState.FlatLay) = FinalizeController(
        initialSlots = listOf(
            FinalizeSlot("外套", "驼色大衣", checked = true),
            FinalizeSlot("上衣", "米白针织", checked = true),
            FinalizeSlot("下装", "直筒牛仔裤", checked = true),
            FinalizeSlot("鞋", "白色运动鞋", checked = true),
        ),
        aiReason = "驼色大衣配米白针织，温柔利落。",
        initialTryOn = tryOn,
    )

    @Test fun slotsDefaultUncheckedCannotConfirm() {
        val controller = FinalizeController(
            initialSlots = listOf(FinalizeSlot("上衣", "米白针织")),
            aiReason = "一句话理由。",
        )
        assertFalse(controller.allChecked)
        assertFalse(controller.confirm())
        controller.toggleSlot(0)
        assertTrue(controller.confirm())
    }

    @Test fun confirmRequiresAllSlotsChecked() {
        val controller = finalize()
        controller.toggleSlot(1)
        assertFalse(controller.allChecked)
        assertFalse(controller.confirm())
        assertFalse(controller.confirmed)
        controller.toggleSlot(1)
        assertTrue(controller.confirm())
        assertTrue(controller.confirmed)
    }

    @Test fun misconfirmCanBeCorrected() {
        val controller = finalize()
        assertTrue(controller.confirm())
        assertTrue(controller.correctConfirmation())
        assertFalse(controller.confirmed)
        assertFalse(controller.correctConfirmation())
    }

    @Test fun tryOnSlowHintAt30AndTimeoutAt60KeepsFlatLay() {
        val controller = finalize()
        controller.startTryOn()
        controller.tickTryOn(29)
        assertFalse((controller.tryOn as TryOnState.Generating).showSlowHint)
        controller.tickTryOn(30)
        assertTrue((controller.tryOn as TryOnState.Generating).showSlowHint)
        controller.tickTryOn(60)
        assertEquals(TryOnState.Timeout, controller.tryOn)
        // 超时不拖定版：平铺照常确认。
        assertTrue(controller.confirm())
        assertTrue(controller.message!!.contains("不影响这套"))
    }

    @Test fun tryOnFailureDoesNotBlockFinalize() {
        val controller = finalize()
        controller.startTryOn()
        controller.tryOnFailed("生成服务无响应")
        assertTrue(controller.tryOn is TryOnState.Failed)
        assertTrue(controller.confirm())
        assertTrue(controller.confirmed)
    }

    @Test fun tryOnLateSuccessAfterTimeoutIgnoredAndRetryResetsTimer() {
        val controller = finalize()
        controller.startTryOn()
        controller.tickTryOn(60)
        assertEquals(TryOnState.Timeout, controller.tryOn)
        // 迟到成功回调不覆盖超时结果。
        controller.tryOnReady()
        assertEquals(TryOnState.Timeout, controller.tryOn)
        // 重试重置计时。
        controller.startTryOn()
        controller.tickTryOn(10)
        assertFalse((controller.tryOn as TryOnState.Generating).showSlowHint)
    }

    @Test fun tryOnLateFailureAfterTimeoutIgnored() {
        val controller = finalize()
        controller.startTryOn()
        controller.tickTryOn(60)
        assertEquals(TryOnState.Timeout, controller.tryOn)
        controller.tryOnFailed("生成服务无响应")
        assertEquals(TryOnState.Timeout, controller.tryOn)
    }

    @Test fun confirmedLocksChecklistAndTryOn() {
        val controller = finalize()
        assertTrue(controller.confirm())
        controller.toggleSlot(0)
        assertTrue(controller.allChecked)
        controller.startTryOn()
        assertFalse(controller.tryOn is TryOnState.Generating)
    }

    @Test fun repeatConfirmIsIdempotent() {
        val controller = finalize()
        assertTrue(controller.confirm())
        assertFalse(controller.confirm())
        assertTrue(controller.confirmed)
    }

    @Test fun replacePhotoUndoRestoresOldPhoto() {
        // Issue #239：换照片换的是真实照片哈希，撤销恢复旧哈希，
        // 回写标记为真，宿主把旧哈希写回库。
        val controller = EditItemController(
            item().copy(photoLabel = "已录入照片", photoHash = "old-hash", hasPhoto = true),
        )
        controller.replacePhoto("new-hash")
        assertEquals("new-hash", controller.item.photoHash)
        assertEquals("已录入照片", controller.item.photoLabel)
        assertTrue(controller.item.hasPhoto)
        controller.undo()
        assertEquals("old-hash", controller.item.photoHash)
    }

    @Test fun replacePhotoFromNoPhotoUndoRestoresEmpty() {
        // 原本没照片：换后撤销回没照片，hasPhoto 为真保证回写写空。
        val controller = EditItemController(item().copy(hasPhoto = true))
        controller.replacePhoto("new-hash")
        assertEquals("new-hash", controller.item.photoHash)
        controller.undo()
        assertEquals(null, controller.item.photoHash)
        assertTrue(controller.item.hasPhoto)
    }

    @Test fun tryOnReadyAfterGenerating() {
        val controller = finalize()
        controller.startTryOn()
        controller.tryOnReady()
        assertEquals(TryOnState.Ready, controller.tryOn)
    }


    @Test fun undoAddedParamsRestoresEmptyWithWriteFlag() {
        // 旧单品参数为空：添加后撤销，回写标记仍为真且参数为空，
        // 宿主据此写空，不保留刚添加的参数（PR #147 评审 P1）。
        val controller = EditItemController(item().copy(hasTagParams = true))
        controller.updateTagParams(
            com.wenwen.wardrobe.domain.model.ItemTagParams(
                pattern = com.wenwen.wardrobe.domain.model.Pattern.SOLID,
            ),
        )
        assertTrue(controller.item.hasTagParams)
        assertTrue(controller.undo())
        assertTrue(controller.item.hasTagParams)
        org.junit.Assert.assertNull(controller.item.tagParams)
    }

    @Test fun identityEditsMarkUserSource() {
        val controller = EditItemController(item())
        assertTrue(controller.rename("新名字"))
        assertEquals(
            com.wenwen.wardrobe.domain.model.ParamSource.USER,
            controller.item.tagParams?.source?.get(
                com.wenwen.wardrobe.domain.model.TagParamField.NAME,
            ),
        )
    }
}
