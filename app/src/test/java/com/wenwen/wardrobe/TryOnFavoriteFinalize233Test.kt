package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.ui.match.MatchController
import com.wenwen.wardrobe.ui.match.MatchItem
import com.wenwen.wardrobe.ui.match.MatchSlot
import com.wenwen.wardrobe.ui.today.GarmentKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 试穿错套、收藏落库与定版诚实回归（Issue #233）。
 * 搭配进试穿带当前套、今日滑第几套带该套、收藏喜欢落库、
 * 无上身图不冒充、分享带照片、定版先落库穿了真记。
 */
class TryOnFavoriteFinalize233Test {

    private fun sourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(5) {
            val fromRoot = File(dir, "app/src/main/java/com/wenwen/wardrobe")
            if (fromRoot.isDirectory) return fromRoot
            val fromModule = File(dir, "src/main/java/com/wenwen/wardrobe")
            if (fromModule.isDirectory) return fromModule
            dir = dir?.parentFile
        }
        error("找不到源码目录")
    }

    private fun source(path: String): String = File(sourceRoot(), path).readText()

    private fun item(slot: MatchSlot, id: String) = MatchItem(
        id = id,
        slot = slot,
        name = "单品$id",
        detail = "驼色",
        kind = GarmentKind.TOP,
        photoHash = "hash-$id",
        category = Category.TOP,
    )

    @Test fun matchCurrentOutfitCarriesSelectedItemsAndPhotos() {
        val top = item(MatchSlot.TOP, "top-1")
        val bottom = item(MatchSlot.BOTTOM, "bottom-1")
        val controller = MatchController(
            pool = listOf(top, bottom),
            initialSelections = mapOf(
                MatchSlot.TOP to top,
                MatchSlot.BOTTOM to bottom,
            ),
        )
        val outfit = controller.currentTryOnOutfit()
        assertTrue(outfit != null)
        assertEquals(listOf("top-1", "bottom-1"), outfit!!.items.map { it.id })
        assertEquals(listOf("hash-top-1", "hash-bottom-1"), outfit.items.map { it.photoHash })
        // 理由留空，不造假 AI 理由；同一套 id 确定性一致。
        assertEquals("", outfit.reason)
        assertEquals(outfit.id, controller.currentTryOnOutfit()!!.id)
        assertTrue(outfit.id.startsWith("match-"))
    }

    @Test fun matchEmptySelectionHasNoTryOnOutfit() {
        val controller = MatchController(pool = emptyList())
        assertNull(controller.currentTryOnOutfit())
    }

    @Test fun todayAndMatchOpenTryOnWithCurrentOutfitOnly() {
        val today = source("ui/shuffle/ShuffleScreen.kt")
        assertTrue("onOpenTryOn" in today)
        assertTrue("onOpenTryOn?.invoke(controller.current)" in today)
        assertFalse(
            "今日不许再裸导航试穿丢当前套",
            "onFullscreenClick = { onNavigate(WenwenRoute.TryOn) }" in today,
        )
        val match = source("ui/match/MatchScreen.kt")
        assertTrue("controller.currentTryOnOutfit()" in match)
        assertTrue("onOpenTryOn(outfit)" in match)
        val host = source("ui/navigation/WenwenApp.kt")
        // Issue #669：openTryOn 增加换一套锁上下文可选参数。
        assertTrue("fun openTryOn(" in host)
        assertTrue("lockedItemIds: Set<String>? = null" in host)
        assertTrue("onOpenTryOn = { outfit -> openTryOn(outfit) }" in host)
    }

    @Test fun tryOnFavoriteAndLikePersistThroughHost() {
        val screen = source("ui/tryon/TryOnScreen.kt")
        // Issue #654：试穿页去掉收藏搭配，心动在搭配页；定版入口
        // 收进菜单确认穿着，穿了记录旅程保留。
        assertFalse("onToggleFavorite(current, target)" in screen)
        assertTrue("确认穿着" in screen)
                assertFalse("controller.toggleFavorite()" in screen)
        val host = source("ui/navigation/WenwenApp.kt")
        assertTrue("writeTodayOutfitFlag(outfit, favorite = target)" in host)
        assertTrue("writeTodayOutfitFlag(outfit, liked = target)" in host)
        assertTrue("onToggleLike = { outfit, target ->" in host)
    }

    @Test fun tryOnHonestImageShareAndMarleyEntry() {
        val screen = source("ui/tryon/TryOnScreen.kt")
        assertFalse("AI 生成试穿效果" in screen)
        assertFalse("drawTryOnFigure" in screen)
        assertTrue("手动发给 Marley" in screen)
        assertTrue("importedBitmap != null" in screen)
        assertFalse("photoPaths = emptyList()" in screen)
        assertTrue("photoPaths = pickedFiles.map { it.second }" in screen)
    }

    @Test fun finalizeHonestAndWearRecordReal() {
        val finalize = source("ui/flowedit/FinalizeScreen.kt")
        assertTrue("自动上身预览还没接好" in finalize)
        assertTrue("去补照片" in finalize)
        assertTrue("rememberItemPhoto(slot.photoHash, photoFileFor)" in finalize)
        val host = source("ui/navigation/WenwenApp.kt")
        assertFalse("aiReason ?: \"就穿这一套\"" in host)
        // 定版前先落库，解析真实搭配后穿着记录写真实仓储。
        assertTrue("repository.upsertOutfit(" in host)
        assertTrue("outfitId = persistedId" in host)
        // 锁定抽屉已随长按锁定删除（Issue #536），整套预览归洗牌卡
        val shuffle = source("ui/shuffle/ShuffleScreen.kt")
        assertTrue("rememberItemPhoto(" in shuffle)
    }
}
