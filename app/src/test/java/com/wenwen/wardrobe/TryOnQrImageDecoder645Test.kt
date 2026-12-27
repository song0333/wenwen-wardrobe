package com.wenwen.wardrobe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.ui.tryon.TryOnQrImageDecoder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 扫码图片加载链路（Issue #645 片 3，终审 P1/P2 补测）：采样
 * 长边上限纯函数、EXIF 方向变换、Uri 读取成功与失败路径。
 * Robolectric 原生图形真解码 PNG/JPEG；真机相册与拍照解码率、
 * 微信压缩截图仍归 #467。全程假码，不真联网。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TryOnQrImageDecoder645Test {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    // 22 位假长码，只作测试夹具，不是真码。
    private val fakeLongCode = "ABCDEFGHIJ-KLMNOPQRSTU"
    private val payload = "wenwen-tryon://config-code?v=1&c=$fakeLongCode"

    @Test fun sampleSizeKeepsDecodedLongEdgeWithinCap() {
        // 长边、期望采样倍数、期望采样后长边。5000 与 10000 是
        // 终审 P1 点名的反例：旧条件分别给出 1 与 2，解码长边
        // 5000 超过 4096 上限。
        val cases = listOf(
            Triple(1, 1, 1),
            Triple(4095, 1, 4095),
            Triple(4096, 1, 4096),
            Triple(4097, 2, 2049),
            Triple(5000, 2, 2500),
            Triple(8191, 2, 4096),
            Triple(8192, 2, 4096),
            Triple(8193, 4, 2049),
            Triple(10000, 4, 2500),
            Triple(16384, 4, 4096),
            Triple(16385, 8, 2049),
            Triple(32768, 8, 4096),
            Triple(100000, 32, 3125),
        )
        for ((longEdge, expectedSample, expectedEdge) in cases) {
            val sample = TryOnQrImageDecoder.sampleSizeFor(longEdge)
            assertEquals("longEdge=$longEdge sample", expectedSample, sample)
            val decoded = TryOnQrImageDecoder.sampledEdge(longEdge, sample)
            assertEquals("longEdge=$longEdge decoded", expectedEdge, decoded)
            assertTrue(
                "longEdge=$longEdge decoded=$decoded 超上限",
                decoded <= TryOnQrImageDecoder.MAX_FIRST_EDGE,
            )
            // 最小倍数：再小一档必然超上限（保分辨率不多采）。
            if (sample > 1) {
                assertTrue(
                    TryOnQrImageDecoder.sampledEdge(longEdge, sample / 2) >
                        TryOnQrImageDecoder.MAX_FIRST_EDGE,
                )
            }
        }
        // 像素数组上限与长边上限同口径。
        assertEquals(
            TryOnQrImageDecoder.MAX_FIRST_EDGE *
                TryOnQrImageDecoder.MAX_FIRST_EDGE,
            TryOnQrImageDecoder.MAX_PIXELS,
        )
    }

    @Test fun orientationTransformMapsEveryExifValue() {
        fun transform(orientation: Int) =
            TryOnQrImageDecoder.orientationTransform(orientation)

        assertTrue(transform(ExifInterface.ORIENTATION_NORMAL).isIdentity)
        assertTrue(transform(ExifInterface.ORIENTATION_UNDEFINED).isIdentity)
        assertTrue(transform(99).isIdentity)

        assertEquals(
            90f, transform(ExifInterface.ORIENTATION_ROTATE_90).rotateDegrees,
        )
        assertEquals(
            180f, transform(ExifInterface.ORIENTATION_ROTATE_180).rotateDegrees,
        )
        assertEquals(
            270f, transform(ExifInterface.ORIENTATION_ROTATE_270).rotateDegrees,
        )

        val flipH = transform(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        assertEquals(-1f, flipH.scaleX)
        assertEquals(1f, flipH.scaleY)
        assertFalse(flipH.swapsDimensions)
        val flipV = transform(ExifInterface.ORIENTATION_FLIP_VERTICAL)
        assertEquals(1f, flipV.scaleX)
        assertEquals(-1f, flipV.scaleY)
        assertFalse(flipV.swapsDimensions)

        // 转置类：旋转加水平翻转，宽高互换。
        val transpose = transform(ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(90f, transpose.rotateDegrees)
        assertEquals(-1f, transpose.scaleX)
        assertTrue(transpose.swapsDimensions)
        val transverse = transform(ExifInterface.ORIENTATION_TRANSVERSE)
        assertEquals(270f, transverse.rotateDegrees)
        assertEquals(-1f, transverse.scaleX)
        assertTrue(transverse.swapsDimensions)

        assertTrue(transform(ExifInterface.ORIENTATION_ROTATE_90).swapsDimensions)
        assertTrue(transform(ExifInterface.ORIENTATION_ROTATE_270).swapsDimensions)
        assertFalse(transform(ExifInterface.ORIENTATION_ROTATE_180).swapsDimensions)
    }

    @Test fun applyOrientationRotatesAndFlipsRealBitmap() {
        // 左红右蓝 400x200：顺时针转 90 度后 200x400，红在上蓝在下。
        val source = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        for (x in 0 until 400) {
            for (y in 0 until 200) {
                source.setPixel(
                    x, y,
                    if (x < 200) Color.rgb(220, 30, 30)
                    else Color.rgb(30, 30, 220),
                )
            }
        }
        val rotated = TryOnQrImageDecoder.applyOrientation(
            source, ExifInterface.ORIENTATION_ROTATE_90,
        )
        assertEquals(200, rotated.width)
        assertEquals(400, rotated.height)
        assertTrue(Color.red(rotated.getPixel(100, 50)) > 150)
        assertTrue(Color.blue(rotated.getPixel(100, 350)) > 150)
        rotated.recycle()

        // 水平翻转：尺寸不变，左右互换。
        val flipSource =
            Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        flipSource.eraseColor(Color.rgb(30, 30, 220))
        for (x in 0 until 200) {
            for (y in 0 until 200) {
                flipSource.setPixel(x, y, Color.rgb(220, 30, 30))
            }
        }
        val flipped = TryOnQrImageDecoder.applyOrientation(
            flipSource, ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
        )
        assertEquals(400, flipped.width)
        assertEquals(200, flipped.height)
        assertTrue(Color.blue(flipped.getPixel(50, 100)) > 150)
        assertTrue(Color.red(flipped.getPixel(350, 100)) > 150)
        flipped.recycle()

        // 正常方向原样返回同一位图，不复制。
        val plain = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        assertSame(
            plain,
            TryOnQrImageDecoder.applyOrientation(
                plain, ExifInterface.ORIENTATION_NORMAL,
            ),
        )
        plain.recycle()
    }

    private fun qrBitmap(text: String, size: Int): Bitmap {
        val matrix =
            QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] =
                    if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        return bitmap
    }

    private fun imageBytes(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(format, 95, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    /**
     * 生产路径是 Photo Picker 的 content Uri，经 ContentResolver
     * 多次打开流（bounds、解码、EXIF 各一次）；注册流供应商
     * 每次给新流，和真机行为一致。Robolectric 不处理 file Uri
     * 的 openInputStream，不拿它冒充成功路径。
     */
    private fun contentUriFor(bytes: ByteArray): Uri {
        val uri = Uri.parse(
            "content://com.wenwen.wardrobe.test/qr-${System.nanoTime()}",
        )
        shadowOf(context.contentResolver)
            .registerInputStreamSupplier(uri) {
                ByteArrayInputStream(bytes)
            }
        return uri
    }

    @Test fun decodeFromUriReadsQrImage() {
        val uri = contentUriFor(
            imageBytes(qrBitmap(payload, 800), Bitmap.CompressFormat.PNG),
        )
        val result = TryOnQrImageDecoder.decode(context, uri)
        assertTrue(result is TryOnQrImageDecoder.Result.Code)
        assertEquals(
            fakeLongCode,
            (result as TryOnQrImageDecoder.Result.Code).code,
        )
    }

    @Test fun decodeFromUriWithExifRotationStillReadsCode() {
        // JPEG 带 EXIF 旋转标记走完整链路：读方向、摆正、解码。
        val file = File.createTempFile("qr645", ".jpg")
        try {
            file.writeBytes(
                imageBytes(
                    qrBitmap(payload, 800), Bitmap.CompressFormat.JPEG,
                ),
            )
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString(),
            )
            exif.saveAttributes()
            val result = TryOnQrImageDecoder.decode(
                context, contentUriFor(file.readBytes()),
            )
            assertTrue(result is TryOnQrImageDecoder.Result.Code)
            assertEquals(
                fakeLongCode,
                (result as TryOnQrImageDecoder.Result.Code).code,
            )
        } finally {
            file.delete()
        }
    }

    @Test fun decodeFromUriRejectsNonConfigQrAndBlankImage() {
        val otherUri = contentUriFor(
            imageBytes(
                qrBitmap("https://example.com", 400),
                Bitmap.CompressFormat.PNG,
            ),
        )
        val blankBitmap =
            Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        blankBitmap.eraseColor(Color.WHITE)
        val blankUri = contentUriFor(
            imageBytes(blankBitmap, Bitmap.CompressFormat.PNG),
        )
        val otherResult = TryOnQrImageDecoder.decode(context, otherUri)
        assertEquals(
            TryOnConfigImport.Failure.QR_NOT_CONFIG,
            (otherResult as TryOnQrImageDecoder.Result.Failed).failure,
        )
        val blankResult = TryOnQrImageDecoder.decode(context, blankUri)
        assertEquals(
            TryOnConfigImport.Failure.QR_NOT_FOUND,
            (blankResult as TryOnQrImageDecoder.Result.Failed).failure,
        )
    }

    @Test fun decodeFromUriFailsCleanlyOnUnreadableInput() {
        // 文件不存在：openInputStream 抛错，收口为没找到二维码。
        val missing = File(
            context.cacheDir, "qr645-missing-${System.nanoTime()}.png",
        )
        val missingResult = TryOnQrImageDecoder.decode(
            context, Uri.fromFile(missing),
        )
        assertEquals(
            TryOnConfigImport.Failure.QR_NOT_FOUND,
            (missingResult as TryOnQrImageDecoder.Result.Failed).failure,
        )

        // 不是图片的字节：流能打开但 bounds 解不出尺寸，同样收口。
        val garbageResult = TryOnQrImageDecoder.decode(
            context, contentUriFor("not an image".toByteArray()),
        )
        assertEquals(
            TryOnConfigImport.Failure.QR_NOT_FOUND,
            (garbageResult as TryOnQrImageDecoder.Result.Failed).failure,
        )

        // content Uri 指向不存在的 provider：抛错或回空都不崩。
        val contentResult = TryOnQrImageDecoder.decode(
            context,
            Uri.parse("content://com.wenwen.wardrobe.nonexistent/qr.png"),
        )
        assertEquals(
            TryOnConfigImport.Failure.QR_NOT_FOUND,
            (contentResult as TryOnQrImageDecoder.Result.Failed).failure,
        )
    }
}
