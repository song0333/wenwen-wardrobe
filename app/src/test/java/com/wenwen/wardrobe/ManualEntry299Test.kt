package com.wenwen.wardrobe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.flowimport.CaptureFlowScreen
import com.wenwen.wardrobe.ui.flowimport.CaptureUiState
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.ManualEnqueueResult
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingField
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.flowimport.manualPendingItem
import com.wenwen.wardrobe.ui.flowimport.shouldDeleteManualSourceOnFailure
import com.wenwen.wardrobe.ui.imports.ImportScreen
import com.wenwen.wardrobe.ui.imports.ImportUiState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #299 B 手动添加：拍或选一张进 A 一屏空表单，必须有照片，
 * 必填三项校验，多图封面复用，与识别件同照片去重，识别失败
 * 手动出口，手动件与识别件同库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class ManualEntry299Test {
    @get:Rule val composeRule = createComposeRule()
    @get:Rule val temp = TemporaryFolder()

    private class FakeItemRepository : ItemRepository {
        val items = MutableStateFlow<List<WardrobeItem>>(emptyList())
        override fun observeItems(): Flow<List<WardrobeItem>> = items
        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id && it.deletedAt == null }

        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            val saved = item.copy(id = item.id.ifBlank { "item-1" })
            items.value = items.value.filterNot { it.id == saved.id } + saved
            return saved
        }

        override suspend fun deleteItem(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun restoreItem(id: String) = Unit
    }

    private fun hash(seed: String) = seed.repeat(64).take(64)

    @Test fun manualItemIsEmptyFormWithPhotoAndRequiredThree() {
        val item = manualPendingItem("pending-manual-1", hash("a"), "/tmp/list.webp")
        assertEquals("", item.name)
        assertEquals(null, item.category)
        assertTrue(item.seasons.isEmpty())
        assertEquals(
            listOf(PendingField.CATEGORY, PendingField.NAME, PendingField.SEASON),
            item.missingFields,
        )
        assertFalse(item.canConfirm)
        assertFalse(item.isReadyForBatch)
        assertEquals(hash("a"), item.photoHash)
        assertEquals(hash("a"), item.coverPhoto?.hash)
        assertFalse(item.isDemoRecognition)
        // 不新增收集字段：参数全空，没有尺码价格品牌预填。
        assertEquals(null, item.tagParams?.colorFamily)
        assertTrue(item.tags.isEmpty())
    }

    @Test fun manualItemWithoutPhotoIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            manualPendingItem("pending-manual-x", "")
        }
        assertThrows(IllegalArgumentException::class.java) {
            manualPendingItem("pending-manual-x", "   ")
        }
    }

    @Test fun manualItemKeepsExtraPhotosWithSingleCover() {
        val item = manualPendingItem(
            "pending-manual-2",
            hash("a"),
            extraPhotoHashes = listOf(hash("b"), hash("a"), hash("c")),
        )
        assertEquals(listOf(hash("a"), hash("b"), hash("c")), item.photos.map { it.hash })
        assertEquals(1, item.photos.count { it.isCover })
        assertEquals(hash("a"), item.coverPhoto?.hash)
        // 封面复用既有口径：点选角度图设封面，photoHash 同步。
        val controller = PendingConfirmController(listOf(item))
        assertTrue(controller.setCoverPhoto(hash("c")))
        assertEquals(hash("c"), controller.current?.photoHash)
        assertEquals(hash("c"), controller.current?.coverPhoto?.hash)
    }

    @Test fun enqueueManualDedupesPendingAndWardrobe() = runBlocking {
        val dir = temp.newFolder("manual-dedup")
        val store = FileIntakeQueueStore(dir)
        val recognized = PendingItem(
            id = "pending-recognized",
            name = "米白针织开衫",
            aiLine = "识别预填",
            confidencePercent = 82,
            categoryLabel = "上衣",
            category = Category.TOP,
            seasons = setOf(Season.SPRING),
            photoHash = hash("a"),
        )
        store.savePending(listOf(recognized))
        val service = IntakeService(FakeItemRepository(), store)

        // 同一张照片手动添加：不建第二件，打开识别件继续填。
        val dupPending = service.enqueueManual(
            manualPendingItem("pending-manual-dup", hash("a")),
            wardrobePhotoHashes = emptySet(),
        )
        assertTrue(dupPending is ManualEnqueueResult.AlreadyPending)
        assertEquals(
            "pending-recognized",
            (dupPending as ManualEnqueueResult.AlreadyPending).existing.id,
        )
        assertEquals(1, store.loadPending().size)

        // 已在衣橱：不建件，队列不动。
        val dupWardrobe = service.enqueueManual(
            manualPendingItem("pending-manual-dup2", hash("b")),
            wardrobePhotoHashes = setOf(hash("b")),
        )
        assertEquals(ManualEnqueueResult.AlreadyInWardrobe, dupWardrobe)
        assertEquals(1, store.loadPending().size)

        // 新照片：入队落盘，重启读回仍在。
        val added = service.enqueueManual(
            manualPendingItem("pending-manual-new", hash("c")),
            wardrobePhotoHashes = setOf(hash("b")),
        )
        assertTrue(added is ManualEnqueueResult.Enqueued)
        assertEquals(2, store.loadPending().size)
        assertEquals(
            "pending-manual-new",
            FileIntakeQueueStore(dir).loadPending().last().id,
        )
    }


    @Test fun manualItemConfirmsIntoSameWardrobe() = runBlocking {
        val store = FileIntakeQueueStore(temp.newFolder("manual-confirm"))
        val repository = FakeItemRepository()
        val service = IntakeService(repository, store)
        val manual = manualPendingItem("pending-manual-3", hash("d"))
        service.enqueueManual(manual, emptySet())
        // 必填没齐确认被拦，队列保留。
        assertThrows(IllegalStateException::class.java) {
            runBlocking { service.confirmPending(manual) }
        }
        assertEquals(1, store.loadPending().size)
        // 填齐三项后与识别件同一条确认路进同一衣橱。
        val filled = manual.copy(
            name = "黑色长裤",
            category = Category.BOTTOM,
            categoryLabel = "下装",
            seasons = setOf(Season.AUTUMN),
        )
        val saved = service.confirmPending(filled)
        assertEquals("黑色长裤", saved.name)
        assertEquals(hash("d"), saved.photoHash)
        assertEquals(listOf(saved.id), repository.items.value.map { it.id })
        assertTrue(store.loadPending().isEmpty())
    }

    @Test fun importScreenManualSecondaryEntryResponds() {
        var camera = 0
        var album = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ImportScreen(
                    onBack = {},
                    initialState = ImportUiState.Content(importedCount = 3),
                    onManualCamera = { camera++ },
                    onManualAlbum = { album++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("手动添加 · 拍一张")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("手动添加 · 选一张")
            .performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, camera)
        assertEquals(1, album)
    }

    @Test fun failedShotOffersManualFillExit() {
        var manualShot: CapturedShot? = null
        val failed = CapturedShot(
            id = "shot-failed",
            label = "第1件",
            status = ShotStatus.FAILED,
            failureReason = "识别失败",
            photoHash = hash("e"),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CaptureFlowScreen(
                    onBack = {},
                    initialState = CaptureUiState.Content(shots = listOf(failed)),
                    externalShots = listOf(failed),
                    onManualFillFailed = { manualShot = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("第1件识别失败，手动填这一件")
            .performScrollTo().assertIsDisplayed().performClick()
        assertEquals("shot-failed", manualShot?.id)
    }

    @Test fun failedShotSourceKeptWhenManualImportFailsAgain() {
        // 识别失败件无哈希、靠 sourceUri 恢复：转手填再导入
        // 失败不能删唯一原图；新拍手动件失败才删缓存换一张。
        val failed = CapturedShot(
            id = "shot-failed-source",
            label = "第1件",
            status = ShotStatus.FAILED,
            sourceUri = "content://com.wenwen.wardrobe.fileprovider/cache/shot.jpg",
        )
        assertFalse(shouldDeleteManualSourceOnFailure(failed))
        assertTrue(shouldDeleteManualSourceOnFailure(null))
    }

    @Test fun manualItemOpensDirectlyInOneScreenForm() {
        val manual = manualPendingItem("pending-manual-ui", hash("f"))
        val other = PendingItem(
            id = "pending-other",
            name = "米白针织开衫",
            aiLine = "识别预填",
            confidencePercent = 82,
            categoryLabel = "上衣",
            category = Category.TOP,
            seasons = setOf(Season.SPRING),
            photoHash = hash("a"),
        )
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(other, manual)),
                    initialDetailItemId = manual.id,
                )
            }
        }
        // 直达空表单不先停总览：必填缺失就近提示可见，确认吸底。
        composeRule.onNodeWithText("品类还没选，选完就能入库；暂不确定可以先跳过这件")
            .assertIsDisplayed()
        composeRule.onNodeWithText("没走识别，填完三项就能入库", useUnmergedTree = true).assertExists()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("确认入库，下一件").assertIsDisplayed()
    }
}
