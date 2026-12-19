package com.wenwen.wardrobe

import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ColorFamily
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.ui.today.GarmentKind
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteController
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteOperation
import com.wenwen.wardrobe.ui.wardrobe.WardrobeDeleteState
import com.wenwen.wardrobe.ui.wardrobe.WardrobeUiState
import com.wenwen.wardrobe.ui.wardrobe.toWardrobeEntry
import com.wenwen.wardrobe.ui.wardrobe.wardrobeUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 衣橱真实数据映射、状态判定与删除状态机（Issue #164）。 */
class WardrobeDeleteControllerTest {

    private fun item(
        id: String = "real-1",
        category: Category = Category.OUTERWEAR,
        colorName: String? = "驼色",
        photoHash: String = "abc123",
    ) = WardrobeItem(
        id = id,
        name = "我的大衣",
        category = category,
        colorName = colorName,
        seasons = listOf(Season.AUTUMN, Season.WINTER),
        photoHash = photoHash,
        tags = listOf("通勤"),
        tagParams = ItemTagParams(colorFamily = ColorFamily.BEIGE_BROWN, warmth = 4),
    )

    @Test
    fun mappingCoversAllCategoriesAndRealFields() {
        val expected = mapOf(
            Category.TOP to GarmentKind.TOP,
            Category.BOTTOM to GarmentKind.BOTTOM,
            Category.DRESS to GarmentKind.DRESS,
            Category.OUTERWEAR to GarmentKind.COAT,
            Category.SHOES to GarmentKind.SHOES,
            Category.BAG to GarmentKind.BAG,
            Category.ACCESSORY to GarmentKind.BAG,
            Category.OTHER to GarmentKind.BAG,
        )
        expected.forEach { (category, kind) ->
            assertEquals(kind, item(category = category).toWardrobeEntry().kind)
        }
        val entry = item().toWardrobeEntry()
        assertEquals("我的大衣", entry.name)
        assertEquals("驼色", entry.colorName)
        assertEquals("abc123", entry.photoHash)
        assertNull(entry.imageRes)
        assertEquals(setOf(Season.AUTUMN, Season.WINTER), entry.seasons)
        assertEquals(listOf("通勤"), entry.tags)
        assertEquals(4, entry.tagParams?.warmth)
        // 颜色缺失和照片哈希为空都不编造。
        assertEquals("", item(colorName = null).toWardrobeEntry().colorName)
        assertNull(item(photoHash = " ").toWardrobeEntry().photoHash)
    }

    @Test
    fun uiStateIsHonestForLoadingEmptyErrorAndStale() {
        assertEquals(WardrobeUiState.Loading, wardrobeUiState(null, loadFailed = false))
        assertTrue(wardrobeUiState(null, loadFailed = true) is WardrobeUiState.Error)
        assertEquals(
            WardrobeUiState.Empty,
            wardrobeUiState(emptyList(), loadFailed = false),
        )
        assertTrue(
            wardrobeUiState(emptyList(), loadFailed = true) is WardrobeUiState.Error,
        )
        // 重试中没有可用数据先显示加载，不闪空态。
        assertEquals(
            WardrobeUiState.Loading,
            wardrobeUiState(emptyList(), loadFailed = false, refreshing = true),
        )
        val content = wardrobeUiState(listOf(item()), loadFailed = false)
            as WardrobeUiState.Content
        assertEquals(listOf("我的大衣"), content.entries.map { it.name })
        assertNull(content.warning)
        // 有旧数据读失败保留内容并明示，可重新读取，不整页变空。
        val stale = wardrobeUiState(listOf(item()), loadFailed = true)
            as WardrobeUiState.Content
        assertEquals(1, stale.entries.size)
        assertTrue(stale.warning!!.contains("上次读到的"))
        assertTrue(stale.canRetryWarning)
        val refreshing = wardrobeUiState(
            listOf(item()), loadFailed = false, refreshing = true,
        ) as WardrobeUiState.Content
        assertTrue(refreshing.warning!!.contains("正在重新读取"))
        assertTrue(!refreshing.canRetryWarning)
    }

    @Test
    fun deleteSuccessThenUndoSuccess() = runBlocking {
        val controller = WardrobeDeleteController()
        var deletedId: String? = null
        controller.delete("real-1", "我的大衣") { deletedId = "real-1" }
        assertEquals("real-1", deletedId)
        assertEquals(
            WardrobeDeleteState.UndoAvailable("real-1", "我的大衣"),
            controller.state,
        )
        var restoredId: String? = null
        controller.undo { restoredId = it }
        assertEquals("real-1", restoredId)
        assertEquals(WardrobeDeleteState.Idle, controller.state)
    }

    @Test
    fun deleteFailureKeepsFailureStateAndCanRetry() = runBlocking {
        val controller = WardrobeDeleteController()
        controller.delete("real-1", "我的大衣") { error("disk") }
        val failed = controller.state as WardrobeDeleteState.Failed
        assertEquals(WardrobeDeleteOperation.DELETE, failed.operation)
        assertTrue(failed.message.contains("还在衣橱里"))
        // 失败后重试删除成功才进撤销态。
        controller.delete("real-1", "我的大衣") { }
        assertTrue(controller.state is WardrobeDeleteState.UndoAvailable)
        controller.expireUndo()
        assertEquals(WardrobeDeleteState.Idle, controller.state)
    }

    @Test
    fun undoFailureCanRetryAndDismiss() = runBlocking {
        val controller = WardrobeDeleteController()
        controller.delete("real-1", "我的大衣") { }
        controller.undo { error("disk") }
        val failed = controller.state as WardrobeDeleteState.Failed
        assertEquals(WardrobeDeleteOperation.UNDO, failed.operation)
        assertEquals("real-1", controller.undoTargetId)
        controller.undo { }
        assertEquals(WardrobeDeleteState.Idle, controller.state)

        controller.delete("real-1", "我的大衣") { error("disk") }
        controller.dismissFailure()
        assertEquals(WardrobeDeleteState.Idle, controller.state)
    }

    @Test
    fun concurrentDeleteIsIgnoredWhileDeleting() = runBlocking {
        val controller = WardrobeDeleteController()
        val gate = CompletableDeferred<Unit>()
        val first = async {
            controller.delete("real-1", "我的大衣") { gate.await() }
        }
        // 等第一件进入删除中，第二件删除请求被忽略不交错。
        while (controller.state !is WardrobeDeleteState.Deleting) {
            kotlinx.coroutines.yield()
        }
        var secondRan = false
        controller.delete("real-2", "另一件") { secondRan = true }
        assertTrue(!secondRan)
        gate.complete(Unit)
        first.await()
        assertEquals(
            WardrobeDeleteState.UndoAvailable("real-1", "我的大衣"),
            controller.state,
        )
    }

    @Test
    fun deleteDuringUndoWindowKeepsFirstUndo() = runBlocking {
        val controller = WardrobeDeleteController()
        controller.delete("real-1", "我的大衣") { }
        var secondRan = false
        controller.delete("real-2", "另一件") { secondRan = true }
        // 撤销窗口内第二件不启动删除，第一件撤销入口保留。
        assertTrue(!secondRan)
        assertEquals(
            WardrobeDeleteState.UndoAvailable("real-1", "我的大衣"),
            controller.state,
        )
        controller.expireUndo()
        controller.delete("real-2", "另一件") { secondRan = true }
        assertTrue(secondRan)
        assertEquals(
            WardrobeDeleteState.UndoAvailable("real-2", "另一件"),
            controller.state,
        )
    }
}
