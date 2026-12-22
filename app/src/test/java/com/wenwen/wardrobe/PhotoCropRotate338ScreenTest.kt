package com.wenwen.wardrobe

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wenwen.wardrobe.data.photo.AndroidPhotoTransform
import com.wenwen.wardrobe.data.photo.PhotoCropRect
import com.wenwen.wardrobe.data.photo.PhotoEditSpec
import com.wenwen.wardrobe.data.photo.PhotoImportException
import com.wenwen.wardrobe.domain.model.Category
import com.wenwen.wardrobe.domain.model.ItemTagParams
import com.wenwen.wardrobe.domain.model.ParamSource
import com.wenwen.wardrobe.domain.model.PhotoKind
import com.wenwen.wardrobe.domain.model.Season
import com.wenwen.wardrobe.ui.flowimport.CropRotateResult
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmController
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.PendingItem
import com.wenwen.wardrobe.ui.flowimport.PendingPhoto
import com.wenwen.wardrobe.ui.flowimport.PendingUiState
import com.wenwen.wardrobe.ui.flowimport.PhotoCropRotateContent
import com.wenwen.wardrobe.ui.flowimport.mergePendingQueue
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #338 裁剪旋转：坐标映射、草稿封面更新、失败保原图。
 * 抠图延后 #471，本文件不覆盖抠图。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class PhotoCropRotate338ScreenTest {
    @get:Rule val composeRule = createComposeRule()

    // ---------- 纯坐标映射 ----------

    @Test fun cropCenterNoRotation() {
        val rect = PhotoEditSpec().cropRectInOriginal(1200, 900)
        assertEquals(PhotoCropRect(262, 0, 676, 900), rect)
    }

    @Test fun panClampedToFrameEdges() {
        val spec = PhotoEditSpec(panX = 10f).clamped(1200, 900)
        assertTrue(spec.panX in 0.38f..0.39f)
        assertEquals(0, spec.cropRectInOriginal(1200, 900).left)
        val other = PhotoEditSpec(panX = -10f).cropRectInOriginal(1200, 900)
        assertEquals(1200, other.left + other.width)
    }

    @Test fun zoomClampedAndShrinksRect() {
        val spec = PhotoEditSpec(zoom = 99f).clamped(1200, 900)
        assertEquals(PhotoEditSpec.MAX_ZOOM, spec.zoom)
        val rect = PhotoEditSpec(zoom = 2f).cropRectInOriginal(1200, 900)
        assertEquals(450, rect.height)
        assertTrue(rect.width in 337..339)
    }

    @Test fun rotate90FullFrameAndPanMapping() {
        val full = PhotoEditSpec(rotationQuarterTurns = 1)
            .cropRectInOriginal(1200, 900)
        assertEquals(PhotoCropRect(0, 0, 1200, 900), full)
        assertEquals(900 to 1200, full.outputSize(1))
        // 1600x900 转 90 度后 900x1600，1:1 框居中取原图 x=350 起的方块；
        // panY 拉满（图片下移看顶部）取原图最左侧方块。
        val centered = PhotoEditSpec(
            rotationQuarterTurns = 1, aspectWidth = 1, aspectHeight = 1,
        ).cropRectInOriginal(1600, 900)
        assertEquals(PhotoCropRect(350, 0, 900, 900), centered)
        val top = PhotoEditSpec(
            rotationQuarterTurns = 1, aspectWidth = 1, aspectHeight = 1,
            panY = 10f,
        ).cropRectInOriginal(1600, 900)
        assertEquals(PhotoCropRect(0, 0, 900, 900), top)
    }

    @Test fun rotate270And180PanMapping() {
        val left270 = PhotoEditSpec(
            rotationQuarterTurns = 3, aspectWidth = 1, aspectHeight = 1,
            panY = 10f,
        ).cropRectInOriginal(1600, 900)
        assertEquals(PhotoCropRect(700, 0, 900, 900), left270)
        val rect180 = PhotoEditSpec(
            rotationQuarterTurns = 2, panX = 10f,
        ).cropRectInOriginal(1200, 900)
        assertEquals(525, rect180.left)
        assertEquals(1200, rect180.left + rect180.width)
    }

    @Test fun identityOnlyWhenFullFrameNoRotation() {
        assertTrue(PhotoEditSpec().isIdentityFor(900, 1200))
        assertFalse(PhotoEditSpec(zoom = 1.1f).isIdentityFor(900, 1200))
        assertFalse(
            PhotoEditSpec(rotationQuarterTurns = 1).isIdentityFor(900, 1200),
        )
        assertFalse(PhotoEditSpec().isIdentityFor(1200, 900))
    }

    @Test fun extremeAspectRectFits() {
        val rect = PhotoEditSpec(aspectWidth = 4, aspectHeight = 3)
            .cropRectInOriginal(4000, 200)
        assertTrue(rect.fitsIn(4000, 200))
        assertEquals(200, rect.height)
        val tall = PhotoEditSpec().cropRectInOriginal(200, 4000)
        assertTrue(tall.fitsIn(200, 4000))
        assertEquals(200, tall.width)
    }

    // ---------- Android 变换 ----------

    private fun pngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    @Test fun transformRotatesClockwise() {
        // 左红右蓝，转 90 度顺时针后红在上、蓝在下。
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        for (x in 0 until 400) {
            for (y in 0 until 200) {
                bitmap.setPixel(
                    x, y,
                    if (x < 200) Color.rgb(220, 30, 30) else Color.rgb(30, 30, 220),
                )
            }
        }
        val out = AndroidPhotoTransform.transform(
            pngBytes(bitmap),
            PhotoEditSpec(rotationQuarterTurns = 1, aspectWidth = 1, aspectHeight = 2),
        )
        bitmap.recycle()
        val decoded = BitmapFactory.decodeByteArray(out, 0, out.size)
        assertEquals(200, decoded.width)
        assertEquals(400, decoded.height)
        val top = decoded.getPixel(100, 50)
        val bottom = decoded.getPixel(100, 350)
        assertTrue(Color.red(top) > Color.blue(top))
        assertTrue(Color.blue(bottom) > Color.red(bottom))
        decoded.recycle()
    }

    @Test fun transformFailureThrows() {
        assertThrows(PhotoImportException::class.java) {
            AndroidPhotoTransform.transform(ByteArray(0), PhotoEditSpec())
        }
        assertThrows(PhotoImportException::class.java) {
            AndroidPhotoTransform.transform(
                "not an image".toByteArray(), PhotoEditSpec(),
            )
        }
    }

    // ---------- 草稿封面更新 ----------

    private fun pendingItem(hash: String = "a".repeat(64)) = PendingItem(
        id = "pending-crop",
        name = "米白针织开衫",
        aiLine = "米白针织开衫，适合春秋",
        confidencePercent = 82,
        categoryLabel = "上衣 · 针织衫",
        category = Category.TOP,
        seasons = setOf(Season.SPRING),
        photoHash = hash,
        photoPath = "/photos/$hash-list.webp",
        photos = listOf(
            PendingPhoto(hash = hash, sortOrder = 0, isCover = true, kind = PhotoKind.FLAT),
            PendingPhoto(hash = "c".repeat(64), sortOrder = 1, kind = PhotoKind.WORN),
        ),
        cutoutHash = "d".repeat(64),
        tagParams = ItemTagParams(photoHash = hash),
    )

    @Test fun replaceCoverPhotoKeepsFormFields() {
        val controller = PendingConfirmController(listOf(pendingItem()))
        val newHash = "b".repeat(64)
        assertTrue(
            controller.replaceCoverPhoto(
                itemId = "pending-crop",
                expectedSourceHash = "a".repeat(64),
                newHash = newHash,
                newPhotoPath = "/photos/$newHash-list.webp",
                editedAt = 200L,
            ),
        )
        val item = controller.queue.single()
        assertEquals(newHash, item.photoHash)
        assertEquals("/photos/$newHash-list.webp", item.photoPath)
        assertEquals(newHash, item.photos.first { it.isCover }.hash)
        assertEquals(2, item.photos.size)
        assertEquals(ParamSource.USER, item.coverSource)
        assertEquals(200L, item.coverEditedAt)
        assertEquals(null, item.cutoutHash)
        assertEquals(newHash, item.tagParams?.photoHash)
        // 已填表单保留，未确认不产生单品：队列里仍是同一件草稿。
        assertEquals("米白针织开衫", item.name)
        assertEquals(Category.TOP, item.category)
        assertEquals(setOf(Season.SPRING), item.seasons)
        assertEquals(1, controller.queue.size)
        assertTrue(controller.confirmed.isEmpty())
    }

    @Test fun staleCallbackRejected() {
        val controller = PendingConfirmController(listOf(pendingItem()))
        assertFalse(
            controller.replaceCoverPhoto(
                itemId = "pending-crop",
                expectedSourceHash = "e".repeat(64),
                newHash = "b".repeat(64),
                newPhotoPath = null,
            ),
        )
        assertFalse(
            controller.replaceCoverPhoto(
                itemId = "gone",
                expectedSourceHash = "a".repeat(64),
                newHash = "b".repeat(64),
                newPhotoPath = null,
            ),
        )
        assertEquals("a".repeat(64), controller.queue.single().photoHash)
    }

    @Test fun mergeKeepsNewerCropCover() {
        val latest = pendingItem().copy(
            coverSource = ParamSource.USER, coverEditedAt = 100L,
        )
        val edited = pendingItem("b".repeat(64)).copy(
            coverSource = ParamSource.USER, coverEditedAt = 200L,
        )
        val merged = mergePendingQueue(
            latest = listOf(latest),
            edited = listOf(edited),
            confirmedIds = emptySet(),
        )
        assertEquals("b".repeat(64), merged.single().photoHash)
    }

    // ---------- 界面 ----------

    private fun photoFiles(hash: String): File {
        val dir = Files.createTempDirectory("crop338").toFile()
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(200, 160, 140))
        val bytes = pngBytes(bitmap)
        bitmap.recycle()
        File(dir, "$hash-main.webp").writeBytes(bytes)
        val list = File(dir, "$hash-list.webp")
        list.writeBytes(bytes)
        return list
    }

    @Test fun editorFailureKeepsOriginalThenRetryUpdatesDraft() {
        val hash = "a".repeat(64)
        val listFile = photoFiles(hash)
        val item = pendingItem(hash).copy(photoPath = listFile.absolutePath)
        var attempts = 0
        val queueChanges = mutableListOf<List<PendingItem>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    initialDetailItemId = item.id,
                    onCropRotateRequest = { _, _, done ->
                        attempts++
                        if (attempts == 1) {
                            done(null)
                        } else {
                            done(
                                CropRotateResult(
                                    newHash = "b".repeat(64),
                                    photoPath = listFile.absolutePath,
                                ),
                            )
                        }
                    },
                    onQueueChange = { queueChanges += it },
                )
            }
        }
        composeRule.onNodeWithText("裁剪旋转").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("拖动移动位置，双指缩放，框里看到的就是保存的样子")
            .assertIsDisplayed()
        composeRule.waitUntil(5_000) {
            composeRule.onNodeWithText("用这张").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Disabled) == null
        }
        composeRule.onNodeWithText("旋转90°").performClick()
        composeRule.onNodeWithText("用这张").performClick()
        // 失败留在编辑器，原图和已填选择保留，队列没有被写新哈希。
        composeRule.onNodeWithText(
            "这张照片没处理成，原来的照片和已填的都保留，可以再试一次，或取消后重拍。",
        ).assertIsDisplayed()
        assertTrue(queueChanges.isEmpty())
        composeRule.onNodeWithText("再试一次").performClick()
        composeRule.onNodeWithText("照片已更新到草稿，确认入库后衣橱里就显示这张")
            .assertIsDisplayed()
        val updated = queueChanges.last().single()
        assertEquals("b".repeat(64), updated.photoHash)
        assertEquals("米白针织开衫", updated.name)
        assertEquals(Category.TOP, updated.category)
    }

    @Test fun cancelKeepsDraftUnchanged() {
        val hash = "a".repeat(64)
        val listFile = photoFiles(hash)
        val item = pendingItem(hash).copy(photoPath = listFile.absolutePath)
        val queueChanges = mutableListOf<List<PendingItem>>()
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    initialDetailItemId = item.id,
                    onCropRotateRequest = { _, _, done -> done(null) },
                    onQueueChange = { queueChanges += it },
                )
            }
        }
        composeRule.onNodeWithText("裁剪旋转").performClick()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onNodeWithText("裁剪旋转").assertIsDisplayed()
        assertTrue(queueChanges.isEmpty())
    }

    @Test fun previewCenterMatchesExportCrop() {
        // 横图 800x600 进 3:4 竖框：导出裁 x=175..625，圆心在框中心，
        // 左右边缘是米色底。预览压扁或偏移叠加时像素断言先红。
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        paint.color = Color.rgb(232, 216, 200)
        canvas.drawRect(0f, 0f, 800f, 600f, paint)
        paint.color = Color.rgb(214, 150, 160)
        canvas.drawRect(250f, 80f, 550f, 520f, paint)
        paint.color = Color.rgb(120, 90, 70)
        canvas.drawCircle(400f, 240f, 90f, paint)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    PhotoCropRotateContent(
                        itemName = "米白针织开衫",
                        editorKey = "preview-test",
                        bitmap = bitmap.asImageBitmap(),
                        processing = false,
                        errorText = null,
                        onCancel = {},
                        onConfirm = {},
                    )
                }
            }
        }
        val frame = composeRule
            .onNodeWithContentDescription("米白针织开衫的照片裁剪取景框，拖动移动，双指缩放")
            .captureToImage().asAndroidBitmap()
        val center = frame.getPixel(frame.width / 2, frame.height * 2 / 5)
        assertTrue(
            "center should be brown circle, was $center",
            Color.red(center) in 90..150 && Color.blue(center) < 110,
        )
        val left = frame.getPixel(frame.width / 20, frame.height / 2)
        val right = frame.getPixel(frame.width * 19 / 20, frame.height / 2)
        assertTrue("left edge beige, was $left", Color.red(left) > 200)
        assertTrue("right edge beige, was $right", Color.red(right) > 200)
    }

    @Test fun noEntryWithoutHostOrPhoto() {
        val hash = "a".repeat(64)
        val item = pendingItem(hash)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = PendingUiState.Content(listOf(item)),
                    initialDetailItemId = item.id,
                )
            }
        }
        assertTrue(
            composeRule.onAllNodesWithText("裁剪旋转")
                .fetchSemanticsNodes().isEmpty(),
        )
    }
}
