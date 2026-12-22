package com.wenwen.wardrobe

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemPhoto
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.domain.model.Subcategory
import com.wenwen.wardrobe.domain.model.WardrobeItem
import com.wenwen.wardrobe.domain.repository.ItemRepository
import com.wenwen.wardrobe.ui.detail.ItemDetailData
import com.wenwen.wardrobe.ui.detail.ItemDetailScreen
import com.wenwen.wardrobe.ui.detail.ItemDetailUiState
import com.wenwen.wardrobe.ui.flowimport.FileIntakeQueueStore
import com.wenwen.wardrobe.ui.flowimport.IntakeCodec
import com.wenwen.wardrobe.ui.flowimport.IntakeService
import com.wenwen.wardrobe.ui.flowimport.clonePendingItem
import com.wenwen.wardrobe.ui.flowimport.manualPendingItem
import com.wenwen.wardrobe.ui.flowimport.pendingConflictIds
import com.wenwen.wardrobe.ui.flowimport.toWardrobeItem
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
 * Issue #339 单品克隆：详情菜单复制一件进待确认草稿，预填原品信息，
 * 换照片改信息后确认入库成独立新单品；不复制删除状态、穿着记录、
 * 喜欢与暂不参与推荐开关，改克隆不影响原品。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class CloneItem339Test {
    @get:Rule val composeRule = createComposeRule()
    @get:Rule val temp = TemporaryFolder()

    private fun hash(seed: String) = seed.repeat(64).take(64)

    private fun source(
        name: String = "米色针织开衫",
        exclude: Boolean = true,
    ) = WardrobeItem(
        id = "item-source",
        name = name,
        category = Category.TOP,
        colorName = "米色",
        colorHex = "#E8DCC8",
        seasons = listOf(Season.SPRING, Season.AUTUMN),
        photoHash = hash("a"),
        cutoutHash = hash("c"),
        tags = listOf("通勤", "柔软"),
        note = "袖口有点松",
        tagParams = ItemTagParams(
            subcategory = Subcategory.CARDIGAN,
            warmth = 2,
            confidence = mapOf("warmth" to 0.6),
            uncertainFields = setOf("warmth"),
            source = mapOf("warmth" to ParamSource.USER),
            modelVersion = "model-x",
            photoHash = hash("a"),
            lastRecognizedAt = 123L,
        ),
        createdAt = 1000L,
        updatedAt = 2000L,
        photos = listOf(
            ItemPhoto(
                id = "photo-1", itemId = "item-source", photoHash = hash("a"),
                sortOrder = 1000, isCover = true, caption = "正面",
                kind = PhotoKind.FLAT,
            ),
            ItemPhoto(
                id = "photo-2", itemId = "item-source", photoHash = hash("b"),
                sortOrder = 2000, isCover = false, caption = "背面",
                kind = PhotoKind.DETAIL,
            ),
        ),
        excludeFromRecommendation = exclude,
    )

    @Test fun cloneDraftPrefillsSourceWithoutState() {
        val draft = clonePendingItem(source(), "pending-clone-1", coverEditedAt = 42L)
        assertEquals("米色针织开衫（副本）", draft.name)
        assertEquals("上衣 · 针织开衫", draft.categoryLabel)
        assertEquals(Category.TOP, draft.category)
        assertEquals(setOf(Season.SPRING, Season.AUTUMN), draft.seasons)
        assertEquals("米色", draft.colorName)
        assertEquals("#E8DCC8", draft.colorHex)
        assertEquals(listOf("通勤", "柔软"), draft.tags)
        assertEquals("袖口有点松", draft.note)
        assertEquals(hash("c"), draft.cutoutHash)
        assertEquals(hash("a"), draft.photoHash)
        assertEquals(listOf(hash("a"), hash("b")), draft.photos.map { it.hash })
        assertEquals(1, draft.photos.count { it.isCover })
        assertEquals("正面", draft.photos[0].caption)
        // 独立身份：来源只作标记，确认目标为空，不写回原品。
        assertEquals("item-source", draft.cloneOfItemId)
        assertNull(draft.itemId)
        assertFalse(draft.isDemoRecognition)
        // 已确认信息不带请核对标记，批量确认不误拦；USER 来源保留。
        assertTrue(draft.uncertainFields.isEmpty())
        assertTrue(draft.tagParams!!.uncertainFields.isEmpty())
        assertTrue(draft.tagParams.confidence.isEmpty())
        assertEquals(ParamSource.USER, draft.tagParams.source["warmth"])
        assertNull(draft.tagParams.modelVersion)
        assertEquals(hash("a"), draft.tagParams.photoHash)
        assertTrue(draft.canConfirm)
        assertTrue(draft.isReadyForBatch)
        // 确认转单品：暂不参与推荐不复制，新件默认参与。
        val item = draft.toWardrobeItem()!!
        assertEquals("", item.id)
        assertFalse(item.excludeFromRecommendation)
        assertNull(item.deletedAt)
        assertEquals("袖口有点松", item.note)
        assertEquals(hash("c"), item.cutoutHash)
        assertTrue(item.photos.all { it.id.isBlank() })
    }

    @Test fun cloneNameSuffixTruncatesToLimit() {
        val long = "这是一件名字特别特别特别特别特别长的针织开衫外套衣服啊啊啊"
        val draft = clonePendingItem(source(name = long), "pending-clone-long")
        assertEquals(30, draft.name.length)
        assertTrue(draft.name.endsWith("（副本）"))
    }

    @Test fun cloneRejectsDeletedOrPhotolessSource() {
        assertThrows(IllegalArgumentException::class.java) {
            clonePendingItem(source().copy(deletedAt = 9L), "pending-clone-x")
        }
        assertThrows(IllegalArgumentException::class.java) {
            clonePendingItem(source().copy(photoHash = ""), "pending-clone-y")
        }
    }

    @Test fun cloneDraftSurvivesQueueCodecAndLegacyDecodes() {
        val draft = clonePendingItem(source(), "pending-clone-1", coverEditedAt = 42L)
        val decoded = IntakeCodec.decodePending(IntakeCodec.encodePending(draft))
        assertEquals(draft, decoded)
        // 旧 21 字段记录（无克隆三字段）照常恢复，三项留空。
        val legacy = IntakeCodec.encodePending(draft).split(".")
            .take(21).joinToString(".")
        val restored = IntakeCodec.decodePending(legacy)
        assertNull(restored.cloneOfItemId)
        assertNull(restored.note)
        assertNull(restored.cutoutHash)
        assertEquals(draft.name, restored.name)
    }

    @Test fun sameSourceClonesAreNotPhotoConflicts() {
        val one = clonePendingItem(source(), "pending-clone-1")
        val two = clonePendingItem(source(), "pending-clone-2")
        assertTrue(pendingConflictIds(listOf(one, two)).isEmpty())
        // 混入普通录入同照片仍报冲突，不掩盖重复录入。
        val manual = manualPendingItem("pending-manual-1", hash("a"))
        assertEquals(
            setOf(one.id, manual.id),
            pendingConflictIds(listOf(one, manual)),
        )
    }

    private class FakeItemRepository(
        initial: List<WardrobeItem>,
    ) : ItemRepository {
        val items = MutableStateFlow(initial)
        override fun observeItems(): Flow<List<WardrobeItem>> = items
        override suspend fun getItem(id: String): WardrobeItem? =
            items.value.firstOrNull { it.id == id && it.deletedAt == null }

        override suspend fun upsertItem(item: WardrobeItem): WardrobeItem {
            val saved = item.copy(
                id = item.id.ifBlank { "item-new" },
                photos = item.photos.mapIndexed { index, photo ->
                    photo.copy(
                        id = photo.id.ifBlank { "photo-new-$index" },
                        itemId = item.id,
                    )
                },
            )
            items.value = items.value.filterNot { it.id == saved.id } + saved
            return saved
        }

        override suspend fun deleteItem(id: String) {
            items.value = items.value.map {
                if (it.id == id) it.copy(deletedAt = 99L) else it
            }
        }

        override suspend fun restoreItem(id: String) {
            items.value = items.value.map {
                if (it.id == id) it.copy(deletedAt = null) else it
            }
        }
    }

    @Test fun enqueueCloneAllowsSamePhotoTwiceAndConfirmIsIndependent() =
        runBlocking {
            val repo = FakeItemRepository(listOf(source()))
            val store = FileIntakeQueueStore(temp.newFolder("clone-queue"))
            val service = IntakeService(repo, store)
            val first = clonePendingItem(source(), "pending-clone-1")
            val second = clonePendingItem(source(), "pending-clone-2")
            // 同照片连复制两份都入队，不被手动去重拦；同 id 重试不重复建。
            assertEquals(1, service.enqueueClone(first).queue.size)
            assertEquals(2, service.enqueueClone(second).queue.size)
            assertEquals(2, service.enqueueClone(first).queue.size)
            assertEquals(2, store.loadPending().size)

            // 朋友换照片改名后确认：独立新 id，照片行新 id，
            // 原品名称、照片与开关都不受影响。
            val edited = first.copy(
                // 换照片路径会刷新封面选择时间（replacePendingPhoto），
                // 确认时以较新的封面为准。
                coverEditedAt = 999L,
                name = "黑色针织开衫",
                photoHash = hash("d"),
                cutoutHash = null,
                photos = first.photos.map {
                    if (it.isCover) it.copy(hash = hash("d")) else it
                },
            )
            val saved = service.confirmPending(edited)
            assertNotEquals("item-source", saved.id)
            assertEquals("item-pending-clone-1", saved.id)
            assertEquals("黑色针织开衫", saved.name)
            assertEquals(hash("d"), saved.photoHash)
            assertNull(saved.cutoutHash)
            assertEquals(hash("d"), saved.tagParams!!.photoHash)
            assertTrue(saved.photos.none { it.id in setOf("photo-1", "photo-2") })
            val original = repo.getItem("item-source")!!
            assertEquals("米色针织开衫", original.name)
            assertEquals(hash("a"), original.photoHash)
            assertTrue(original.excludeFromRecommendation)
            // 确认后只出队这一件，另一份克隆草稿还在。
            assertEquals(
                listOf("pending-clone-2"),
                store.loadPending().map { it.id },
            )
            // 删克隆只删克隆，原品还在。
            repo.deleteItem(saved.id)
            assertNull(repo.getItem(saved.id))
            assertEquals("米色针织开衫", repo.getItem("item-source")!!.name)
        }

    @Test fun confirmWithStalePageSnapshotDoesNotRestoreOldCutout() =
        runBlocking {
            val repo = FakeItemRepository(listOf(source()))
            val store = FileIntakeQueueStore(temp.newFolder("clone-stale"))
            val service = IntakeService(repo, store)
            val draft = clonePendingItem(source(), "pending-clone-stale")
            service.enqueueClone(draft)
            // 队列里已换封面并清空抠图，页面确认时仍持有旧对象：
            // 合并较新封面时旧抠图不许跟着回来（终审 P1）。
            store.savePending(
                listOf(
                    draft.copy(
                        photoHash = hash("d"),
                        cutoutHash = null,
                        coverEditedAt = 999L,
                        photos = draft.photos.map {
                            if (it.isCover) it.copy(hash = hash("d")) else it
                        },
                    ),
                ),
            )
            val saved = service.confirmPending(draft)
            assertEquals(hash("d"), saved.photoHash)
            assertNull(saved.cutoutHash)
        }

    @Test fun enqueueCloneRejectsMissingSourceOrTarget() { runBlocking {
        val repo = FakeItemRepository(emptyList())
        val service = IntakeService(
            repo, FileIntakeQueueStore(temp.newFolder("clone-guard")),
        )
        val draft = clonePendingItem(source(), "pending-clone-1")
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.enqueueClone(draft.copy(cloneOfItemId = null)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { service.enqueueClone(draft.copy(itemId = "item-source")) }
        }
    } }

    @Test fun detailMenuCloneClickAndDemoHidesClone() {
        var cloneCalls = 0
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = false,
                    onClone = { cloneCalls++; true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("复制一件").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { cloneCalls == 1 }
        // 菜单已收起，删除入口仍在菜单里。
        composeRule.onNodeWithContentDescription("删除单品").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("删除单品").assertExists()
    }

    @Test fun detailMenuWithoutCloneCallbackHidesClone() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                ItemDetailScreen(
                    onBack = {},
                    onNavigate = {},
                    initialState = ItemDetailUiState.Content(ItemDetailData()),
                    isDemo = true,
                )
            }
        }
        composeRule.onNodeWithContentDescription("更多").performClick()
        composeRule.onNodeWithContentDescription("复制一件").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("删除单品").assertExists()
    }
}
