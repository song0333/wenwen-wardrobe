package com.wenwen.wardrobe

import com.wenwen.wardrobe.ui.tryon.TryOnImageFormat
import com.wenwen.wardrobe.ui.tryon.TryOnMediaStoreGateway
import com.wenwen.wardrobe.ui.tryon.TryOnSaveOutcome
import com.wenwen.wardrobe.ui.tryon.TryOnZoomState
import com.wenwen.wardrobe.ui.tryon.applyTryOnTransform
import com.wenwen.wardrobe.ui.tryon.clampTryOnZoom
import com.wenwen.wardrobe.ui.tryon.saveTryOnResultToAlbum
import com.wenwen.wardrobe.ui.tryon.sniffTryOnImageFormat
import com.wenwen.wardrobe.ui.tryon.toggleTryOnDoubleTapZoom
import com.wenwen.wardrobe.ui.tryon.tryOnFitDisplaySize
import com.wenwen.wardrobe.ui.tryon.tryOnResultDisplayName
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #439：结果全屏保存分享。格式只认文件头，保存原字节
 * 不转码，失败删未完成记录；缩放 Fit 不裁切、钳制不丢图。
 */
class TryOnFullscreen439Test {

    private fun header(vararg bytes: Int): ByteArray =
        ByteArray(bytes.size) { bytes[it].toByte() }

    private fun ascii(text: String): ByteArray = text.toByteArray(Charsets.US_ASCII)

    @Test
    fun sniffRecognizesSupportedFormatsByHeaderNotExtension() {
        assertEquals(
            TryOnImageFormat.JPEG,
            sniffTryOnImageFormat(header(0xFF, 0xD8, 0xFF, 0xE0)),
        )
        assertEquals(
            TryOnImageFormat.PNG,
            sniffTryOnImageFormat(
                header(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            ),
        )
        assertEquals(
            TryOnImageFormat.WEBP,
            sniffTryOnImageFormat(ascii("RIFF") + header(0, 0, 0, 0) + ascii("WEBP")),
        )
        assertEquals(
            TryOnImageFormat.HEIC,
            sniffTryOnImageFormat(header(0, 0, 0, 24) + ascii("ftypheic")),
        )
        assertEquals(
            TryOnImageFormat.HEIF,
            sniffTryOnImageFormat(header(0, 0, 0, 24) + ascii("ftypmif1")),
        )
        assertNull(sniffTryOnImageFormat(ascii("GIF89a")))
        assertNull(sniffTryOnImageFormat(ByteArray(0)))
        assertNull(
            sniffTryOnImageFormat(header(0, 0, 0, 24) + ascii("ftypmp42")),
        )
    }

    @Test
    fun displayNameCarriesDateAndUniqueSuffix() {
        val name = tryOnResultDisplayName(
            nowMillis = 1_767_225_600_000L,
            format = TryOnImageFormat.WEBP,
            suffix = "123456",
        )
        assertTrue(name.startsWith("文文衣橱_试穿_"))
        assertTrue(name.endsWith("_123456.webp"))
        // 同一毫秒不同后缀不重名，重复保存不覆盖。
        val other = tryOnResultDisplayName(
            nowMillis = 1_767_225_600_000L,
            format = TryOnImageFormat.WEBP,
            suffix = "654321",
        )
        assertFalse(name == other)
    }

    private class FakeGateway(
        var insertResult: String? = "handle-1",
        var insertError: Exception? = null,
        var openError: Exception? = null,
        var publishResult: Boolean = true,
        var writeError: Boolean = false,
    ) : TryOnMediaStoreGateway {
        val events = mutableListOf<String>()
        val written = ByteArrayOutputStream()
        var insertedName: String? = null
        var insertedMime: String? = null
        var insertedPath: String? = null

        override fun insertPending(
            displayName: String,
            mimeType: String,
            relativePath: String,
        ): String? {
            events += "insert"
            insertedName = displayName
            insertedMime = mimeType
            insertedPath = relativePath
            insertError?.let { throw it }
            return insertResult
        }

        override fun openOutput(handle: String): OutputStream {
            events += "open"
            openError?.let { throw it }
            return object : OutputStream() {
                override fun write(b: Int) {
                    if (writeError) throw IOException("disk full")
                    written.write(b)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (writeError) throw IOException("disk full")
                    written.write(b, off, len)
                }
            }
        }

        override fun publish(handle: String): Boolean {
            events += "publish"
            return publishResult
        }

        override fun delete(handle: String) {
            events += "delete"
        }
    }

    private fun tempImage(bytes: ByteArray): File {
        val file = Files.createTempFile("tryon439", ".bin").toFile()
        file.writeBytes(bytes)
        file.deleteOnExit()
        return file
    }

    private val webpBytes: ByteArray =
        ascii("RIFF") + header(16, 0, 0, 0) + ascii("WEBP") +
            ByteArray(64) { it.toByte() }

    @Test
    fun saveCopiesOriginalBytesAndPublishesAfterWrite() {
        val gateway = FakeGateway()
        val outcome = saveTryOnResultToAlbum(
            file = tempImage(webpBytes),
            gateway = gateway,
            nowMillis = 1_767_225_600_000L,
            suffix = "000001",
        )
        assertTrue(outcome is TryOnSaveOutcome.Success)
        assertEquals(listOf("insert", "open", "publish"), gateway.events)
        assertTrue(webpBytes.contentEquals(gateway.written.toByteArray()))
        assertEquals("image/webp", gateway.insertedMime)
        assertEquals("Pictures/文文衣橱", gateway.insertedPath)
        assertTrue(gateway.insertedName!!.endsWith("_000001.webp"))
    }

    @Test
    fun saveFailureAtAnyStageDeletesPendingRecord() {
        val insertNull = FakeGateway(insertResult = null)
        val o1 = saveTryOnResultToAlbum(tempImage(webpBytes), insertNull)
        assertTrue(o1 is TryOnSaveOutcome.Failure)
        assertEquals(listOf("insert"), insertNull.events)

        val openFails = FakeGateway(openError = IOException("no stream"))
        val o2 = saveTryOnResultToAlbum(tempImage(webpBytes), openFails)
        assertTrue(o2 is TryOnSaveOutcome.Failure)
        assertEquals(listOf("insert", "open", "delete"), openFails.events)

        val writeFails = FakeGateway(writeError = true)
        val o3 = saveTryOnResultToAlbum(tempImage(webpBytes), writeFails)
        assertTrue(o3 is TryOnSaveOutcome.Failure)
        assertEquals(listOf("insert", "open", "delete"), writeFails.events)

        val publishFails = FakeGateway(publishResult = false)
        val o4 = saveTryOnResultToAlbum(tempImage(webpBytes), publishFails)
        assertTrue(o4 is TryOnSaveOutcome.Failure)
        assertEquals(
            listOf("insert", "open", "publish", "delete"),
            publishFails.events,
        )
    }

    @Test
    fun saveSecurityFailureOffersSettingsPath() {
        val gateway = FakeGateway(insertError = SecurityException("denied"))
        val outcome = saveTryOnResultToAlbum(tempImage(webpBytes), gateway)
        assertTrue(outcome is TryOnSaveOutcome.Failure)
        assertTrue((outcome as TryOnSaveOutcome.Failure).canOpenSettings)
    }

    @Test
    fun saveBlocksMissingEmptyAndUnknownFilesWithoutInsert() {
        val gateway = FakeGateway()
        assertTrue(
            saveTryOnResultToAlbum(null, gateway) is TryOnSaveOutcome.Failure,
        )
        assertTrue(
            saveTryOnResultToAlbum(
                File("/nonexistent/tryon439.webp"),
                gateway,
            ) is TryOnSaveOutcome.Failure,
        )
        assertTrue(
            saveTryOnResultToAlbum(tempImage(ByteArray(0)), gateway)
                is TryOnSaveOutcome.Failure,
        )
        assertTrue(
            saveTryOnResultToAlbum(tempImage(ascii("not an image")), gateway)
                is TryOnSaveOutcome.Failure,
        )
        assertTrue(gateway.events.isEmpty())
    }

    @Test
    fun fitKeepsWholeImageForLongAndWideImages() {
        // 长图：高贴满视口，宽留白，头脚完整。
        val (longW, longH) = tryOnFitDisplaySize(361f, 640f, 864f, 1728f)
        assertEquals(320f, longW, 0.01f)
        assertEquals(640f, longH, 0.01f)
        // 宽图：宽贴满视口，高留白。
        val (wideW, wideH) = tryOnFitDisplaySize(361f, 640f, 1728f, 864f)
        assertEquals(361f, wideW, 0.01f)
        assertEquals(180.5f, wideH, 0.01f)
    }

    @Test
    fun zoomClampsScaleAndOffsetSoImageCannotBeLost() {
        val clamped = clampTryOnZoom(
            TryOnZoomState(scale = 99f, offsetX = 9999f, offsetY = -9999f),
            viewportWidth = 361f,
            viewportHeight = 640f,
            imageWidth = 864f,
            imageHeight = 1152f,
        )
        assertEquals(4f, clamped.scale, 0.001f)
        // Fit 显示 361x481.3，4 倍后可平移上限为 (4*361-361)/2。
        assertEquals(541.5f, clamped.offsetX, 0.1f)
        assertTrue(clamped.offsetY < 0f)
        // Fit 档不许平移出视口。
        val fit = clampTryOnZoom(
            TryOnZoomState(scale = 1f, offsetX = 100f, offsetY = 100f),
            viewportWidth = 361f,
            viewportHeight = 640f,
            imageWidth = 864f,
            imageHeight = 1152f,
        )
        assertEquals(0f, fit.offsetX, 0.001f)
        assertEquals(0f, fit.offsetY, 0.001f)
    }

    @Test
    fun pinchZoomKeepsFocalPointAndDoubleTapToggles() {
        val zoomed = applyTryOnTransform(
            state = TryOnZoomState(),
            centroidX = 50f,
            centroidY = 0f,
            panX = 0f,
            panY = 0f,
            zoomChange = 2f,
            viewportWidth = 361f,
            viewportHeight = 640f,
            imageWidth = 864f,
            imageHeight = 1152f,
        )
        assertEquals(2f, zoomed.scale, 0.001f)
        // t = (1-2)*50 = -50，焦点处内容不动。
        assertEquals(-50f, zoomed.offsetX, 0.001f)

        val doubleTapped = toggleTryOnDoubleTapZoom(
            state = TryOnZoomState(),
            tapX = 0f,
            tapY = 0f,
            viewportWidth = 361f,
            viewportHeight = 640f,
            imageWidth = 864f,
            imageHeight = 1152f,
        )
        assertEquals(2.5f, doubleTapped.scale, 0.001f)
        val backToFit = toggleTryOnDoubleTapZoom(
            state = doubleTapped,
            tapX = 0f,
            tapY = 0f,
            viewportWidth = 361f,
            viewportHeight = 640f,
            imageWidth = 864f,
            imageHeight = 1152f,
        )
        assertEquals(TryOnZoomState(), backToFit)
    }
}
