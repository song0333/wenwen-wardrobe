package com.wenwen.wardrobe

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.wenwen.wardrobe.data.photo.AndroidPhotoEncoder
import com.wenwen.wardrobe.data.photo.PhotoImportException
import com.wenwen.wardrobe.data.photo.PhotoStore
import com.wenwen.wardrobe.data.photo.importFromUriWithQuality
import com.wenwen.wardrobe.ui.flowimport.CapturedShot
import com.wenwen.wardrobe.ui.flowimport.FlowImportController
import com.wenwen.wardrobe.ui.flowimport.IntakeCodec
import com.wenwen.wardrobe.ui.flowimport.PendingConfirmScreen
import com.wenwen.wardrobe.ui.flowimport.ShotStatus
import com.wenwen.wardrobe.ui.flowimport.demoPendingState
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 照片质检接线测试（Issue #336 第二片）：硬拦截不落盘、
 * 软提示带警告照常落盘、草稿 codec 兼容旧格式、
 * 硬拦截件不进重试集合。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class PhotoQualityUi336Test {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private fun pngFile(name: String, width: Int, height: Int, dark: Boolean): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val light = ((x / 8) + (y / 8)) % 2 == 0
            when {
                dark && light -> Color.rgb(45, 45, 45)
                dark -> Color.rgb(5, 5, 5)
                light -> Color.rgb(190, 190, 190)
                else -> Color.rgb(70, 70, 70)
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        val file = temp.newFile(name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun store(): PhotoStore =
        PhotoStore(temp.newFolder("photos"), AndroidPhotoEncoder())

    @Test
    fun `太小的图硬拦截且不落盘`() {
        val store = store()
        val file = pngFile("small.png", 120, 160, dark = false)
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val error = assertThrows(PhotoImportException.QualityRejected::class.java) {
            store.importFromUriWithQuality(resolver, Uri.fromFile(file))
        }
        assertTrue(error.message!!.contains("太小"))
        val root = File(temp.root, "photos")
        assertTrue(root.listFiles().isNullOrEmpty())
    }

    @Test
    fun `过暗的图软提示带警告照常落盘`() {
        val store = store()
        val file = pngFile("dark.png", 600, 800, dark = true)
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val result = store.importFromUriWithQuality(resolver, Uri.fromFile(file))
        assertTrue(result.warning!!.contains("有点暗"))
        assertTrue(store.isStored(result.imported.photoHash))
    }

    @Test
    fun `清楚的图无警告落盘`() {
        val store = store()
        val file = pngFile("clear.png", 600, 800, dark = false)
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val result = store.importFromUriWithQuality(resolver, Uri.fromFile(file))
        assertNull(result.warning)
        assertTrue(store.isStored(result.imported.photoHash))
    }

    @Test
    fun `草稿codec往返保留质检字段`() {
        val shot = CapturedShot(
            id = "shot-1",
            label = "第1件",
            status = ShotStatus.FAILED,
            failureReason = "这张照片太小了",
            sourceUri = "content://album/1",
            qualityWarning = "有点暗",
            qualityHardFailure = true,
        )
        val decoded = IntakeCodec.decodeShot(IntakeCodec.encodeShot(shot))
        assertEquals(shot, decoded)
    }

    @Test
    fun `旧草稿十字段照常恢复质检字段取默认`() {
        val shot = CapturedShot(
            id = "shot-1",
            label = "第1件",
            status = ShotStatus.READY,
            confidence = 0.9f,
            sourceUri = "content://album/1",
        )
        val encoded = IntakeCodec.encodeShot(shot)
        val oldFormat = encoded.split(".").take(10).joinToString(".")
        val decoded = IntakeCodec.decodeShot(oldFormat)
        assertEquals(shot, decoded)
        assertNull(decoded.qualityWarning)
        assertFalse(decoded.qualityHardFailure)
    }

    @Test
    fun `硬拦截件不进重试集合普通失败照常重试`() {
        val controller = FlowImportController(
            initialShots = listOf(
                CapturedShot(id = "a", label = "第1件", status = ShotStatus.FAILED),
                CapturedShot(
                    id = "b",
                    label = "第2件",
                    status = ShotStatus.FAILED,
                    qualityHardFailure = true,
                ),
            ),
        )
        val retried = controller.retryFailed()
        assertEquals(1, retried)
        val byId = controller.shots.associateBy { it.id }
        assertEquals(ShotStatus.RECOGNIZING, byId.getValue("a").status)
        assertEquals(ShotStatus.FAILED, byId.getValue("b").status)
    }

    @Test
    fun `质检提示只在绑定单品详情显示`() {
        val notice = "这张照片有点暗，可以继续，也可以换一张"
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    qualityNotice = notice,
                    qualityNoticeItemId = "pending-1",
                )
            }
        }
        composeRule.onNodeWithText(notice).assertIsDisplayed()
    }

    @Test
    fun `质检提示绑定的不是当前单品时不显示`() {
        val notice = "这张照片有点暗，可以继续，也可以换一张"
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                PendingConfirmScreen(
                    onBack = {},
                    initialState = demoPendingState,
                    qualityNotice = notice,
                    qualityNoticeItemId = "pending-other",
                )
            }
        }
        composeRule.onNodeWithText(notice).assertDoesNotExist()
    }
}
