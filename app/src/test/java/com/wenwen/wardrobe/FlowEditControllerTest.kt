package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.ItemStatus
import com.wenwen.wardrobe.ui.flowedit.BodyInfo
import com.wenwen.wardrobe.ui.flowedit.BodyInfoValidation
import com.wenwen.wardrobe.ui.flowedit.EditItemController
import com.wenwen.wardrobe.ui.flowedit.EditableItem
import com.wenwen.wardrobe.ui.flowedit.FinalizeController
import com.wenwen.wardrobe.ui.flowedit.FinalizeSlot
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitController
import com.wenwen.wardrobe.ui.flowedit.InvalidOutfitItem
import com.wenwen.wardrobe.ui.flowedit.TryOnState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20/21/22 纯逻辑（Issue #87）：即时生效撤销、单位校验、定版分线、失效修复。 */
class FlowEditControllerTest {

    private fun item() = EditableItem(
        id = "item-1",
        name = "米白针织开衫",
        categoryLabel = "上衣",
        seasonLabel = "春秋",
        status = ItemStatus.WEARABLE,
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

    @Test fun statusChangeToUnwearableWarnsOutfitsKept() {
        val controller = EditItemController(item())
        controller.changeStatus(ItemStatus.WASHING)
        assertEquals(ItemStatus.WASHING, controller.item.status)
        assertTrue(controller.message!!.contains("不会被删"))
        controller.undo()
        assertEquals(ItemStatus.WEARABLE, controller.item.status)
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

    @Test fun bodyInfoValidationRejectsBadUnitsAndKeepsOriginal() {
        val controller = EditItemController(item(), BodyInfo(165, 52))
        // 填成米/斤的量级要拦下并提示单位，原值保留。
        assertFalse(controller.saveBodyInfo("1.65", "52"))
        assertEquals(BodyInfo(165, 52), controller.bodyInfo)
        assertFalse(controller.saveBodyInfo("165", "abc"))
        assertEquals(BodyInfo(165, 52), controller.bodyInfo)
        assertTrue(controller.saveBodyInfo("166", "53"))
        assertEquals(BodyInfo(166, 53), controller.bodyInfo)
        assertTrue(controller.bodyInfo.sizeAdviceEnabled)
    }

    @Test fun bodyInfoEmptyFieldsAllowedAndClearDisablesSizeAdvice() {
        val parsed = BodyInfoValidation.parse("", "")
        assertTrue(parsed.isSuccess)
        assertTrue(parsed.getOrThrow().isEmpty)

        val controller = EditItemController(item(), BodyInfo(165, 52))
        controller.clearBodyInfo()
        assertTrue(controller.bodyInfo.isEmpty)
        assertFalse(controller.bodyInfo.sizeAdviceEnabled)
        assertTrue(controller.message!!.contains("尺码建议停用"))
        controller.undo()
        assertEquals(BodyInfo(165, 52), controller.bodyInfo)
    }

    @Test fun saveEmptyBodyInfoDoesNotBypassClearConfirmation() {
        val controller = EditItemController(item(), BodyInfo(165, 52))
        assertFalse(controller.saveBodyInfo("", ""))
        assertEquals(BodyInfo(165, 52), controller.bodyInfo)
        assertTrue(controller.message!!.contains("清空入口"))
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
        val controller = EditItemController(item().copy(photoLabel = "旧照片"))
        controller.replacePhoto("新照片")
        assertEquals("新照片", controller.item.photoLabel)
        controller.undo()
        assertEquals("旧照片", controller.item.photoLabel)
    }

    @Test fun tryOnReadyAfterGenerating() {
        val controller = finalize()
        controller.startTryOn()
        controller.tryOnReady()
        assertEquals(TryOnState.Ready, controller.tryOn)
    }

    // ------------------------------------------------------------ 22 失效

    private fun invalid() = InvalidOutfitController(
        initialItems = listOf(
            InvalidOutfitItem("a", "驼色大衣", ItemStatus.WEARABLE),
            InvalidOutfitItem("b", "米白针织", ItemStatus.WASHING),
            InvalidOutfitItem("c", "直筒牛仔裤", ItemStatus.WEARABLE),
        ),
        affectedLabels = listOf("周三计划", "收藏 1 套"),
    )

    @Test fun bannerNamesBrokenItemAndPromisesNothingDeleted() {
        val controller = invalid()
        assertTrue(controller.bannerText().contains("「米白针织」已改为洗衣中"))
        assertTrue(controller.bannerText().contains("不会被删"))
        assertEquals("受影响：周三计划、收藏 1 套", controller.affectedText())
        assertFalse(controller.outfitUsable)
    }

    @Test fun replaceOneRepairsAndRestoresUsable() {
        val controller = invalid()
        assertTrue(controller.replaceItem("b", "燕麦色毛衣"))
        assertTrue(controller.outfitUsable)
        assertEquals(1, controller.repairedItems.size)
        assertTrue(controller.stillBrokenItems.isEmpty())
        // 可穿件不许被换。
        assertFalse(controller.replaceItem("a", "别的"))
    }

    @Test fun aiFillFailureKeepsOriginalOutfit() {
        val controller = invalid()
        assertFalse(controller.aiFill(null))
        assertFalse(controller.outfitUsable)
        assertEquals("米白针织", controller.brokenItems.single().name)
        assertTrue(controller.aiFill("燕麦色毛衣"))
        assertTrue(controller.outfitUsable)
    }

    @Test fun keepWaitingLabelFollowsStatus() {
        val washing = invalid()
        assertEquals("先保留，等洗好", washing.brokenItems.single().keepLabel)
        washing.keepWaiting()
        assertTrue(washing.keptWaiting)
        assertTrue(washing.message!!.contains("洗好"))

        val stored = InvalidOutfitController(
            listOf(InvalidOutfitItem("x", "羽绒服", ItemStatus.STORED)),
        )
        assertEquals("先保留，等取出", stored.brokenItems.single().keepLabel)

        val repair = InvalidOutfitController(
            listOf(InvalidOutfitItem("x", "衬衫", ItemStatus.NEEDS_REPAIR)),
        )
        assertEquals("先保留，等修好", repair.brokenItems.single().keepLabel)

        val deleted = InvalidOutfitController(
            listOf(InvalidOutfitItem("x", "旧毛衣", deleted = true)),
        )
        assertEquals("先保留，撤销删除", deleted.brokenItems.single().keepLabel)
        assertTrue(deleted.bannerText().contains("已被删除"))
    }

    @Test fun replaceWithBlankNameKeepsBrokenItem() {
        val controller = invalid()
        assertFalse(controller.replaceItem("b", "  "))
        assertFalse(controller.outfitUsable)
        assertTrue(controller.message!!.contains("原搭配保留"))
    }

    @Test fun partialRepairListsRepairedAndStillBroken() {
        val controller = InvalidOutfitController(
            listOf(
                InvalidOutfitItem("a", "米白针织", ItemStatus.WASHING),
                InvalidOutfitItem("b", "白衬衫", ItemStatus.NEEDS_REPAIR),
            ),
        )
        assertTrue(controller.replaceItem("a", "燕麦色毛衣"))
        assertFalse(controller.outfitUsable)
        assertEquals(listOf("米白针织"), controller.repairedItems.map { it.name })
        assertEquals(listOf("白衬衫"), controller.stillBrokenItems.map { it.name })
    }
}
