package com.wenwen.wardrobe

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.wenwen.wardrobe.data.tryon.ConfigCodeRedeemTransport
import com.wenwen.wardrobe.data.tryon.PendingConfigCodeRedeem
import com.wenwen.wardrobe.data.tryon.PendingConfigCodeStore
import com.wenwen.wardrobe.data.tryon.TryOnConfigCode
import com.wenwen.wardrobe.data.tryon.TryOnConfigCodeClient
import com.wenwen.wardrobe.data.tryon.TryOnConfigImport
import com.wenwen.wardrobe.data.tryon.TryOnConfigQr
import com.wenwen.wardrobe.data.tryon.TryOnHttpResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * 配置二维码扫码导入（Issue #645 片 3）：载荷严格解析、ZXing
 * 本地解码（生成回读、旋转、缩放、反色、压缩噪声、无码失败）、
 * kind=qr 兑换契约与幂等口径。全程假码，不真联网，长码不进
 * 断言输出（失败消息不拼码原文）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TryOnConfigQr645Test {

    // 22 位假长码，只作测试夹具，不是真码。
    private val fakeLongCode = "ABCDEFGHIJ-KLMNOPQRSTU"
    private val payload = "wenwen-tryon://config-code?v=1&c=$fakeLongCode"

    @Test fun payloadAcceptsOnlyStrictShape() {
        val ok = TryOnConfigQr.parsePayload(payload)
        assertTrue(ok is TryOnConfigQr.PayloadResult.Ok)
        assertEquals(fakeLongCode, (ok as TryOnConfigQr.PayloadResult.Ok).code)
        // 参数顺序不限，集合与值严格。
        val swapped = TryOnConfigQr.parsePayload(
            "wenwen-tryon://config-code?c=$fakeLongCode&v=1",
        )
        assertTrue(swapped is TryOnConfigQr.PayloadResult.Ok)
        // toString 不带长码。
        assertFalse(ok.toString().contains(fakeLongCode))
    }

    @Test fun payloadRejectsEveryDeviation() {
        val invalid = listOf(
            // 缺 v / 缺 c / 空查询
            "wenwen-tryon://config-code?c=$fakeLongCode",
            "wenwen-tryon://config-code?v=1",
            "wenwen-tryon://config-code?",
            "wenwen-tryon://config-code",
            // v 不为 1
            "wenwen-tryon://config-code?v=2&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=01&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=&c=$fakeLongCode",
            // 未知参数与 u 参数（删 u 口径，评审第 2 节）
            "wenwen-tryon://config-code?v=1&c=$fakeLongCode&x=1",
            "wenwen-tryon://config-code?v=1&u=https://evil.example.com&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=1&c=$fakeLongCode&u=https://evil.example.com",
            // 重复参数
            "wenwen-tryon://config-code?v=1&v=1&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=1&c=$fakeLongCode&c=$fakeLongCode",
            // 长码格式错：短、长、非法字符、填充符
            "wenwen-tryon://config-code?v=1&c=ABC",
            "wenwen-tryon://config-code?v=1&c=${fakeLongCode}A",
            "wenwen-tryon://config-code?v=1&c=ABCDEFGHIJ+KLMNOPQRSTU",
            "wenwen-tryon://config-code?v=1&c=ABCDEFGHIJ/KLMNOPQRSTU",
            "wenwen-tryon://config-code?v=1&c=ABCDEFGHIJ-KLMNOPQRST=",
            "wenwen-tryon://config-code?v=1&c=",
            // 非本 scheme/host/path
            "https://config-code?v=1&c=$fakeLongCode",
            "wenwen-tryon://other?v=1&c=$fakeLongCode",
            "wenwen-tryon://config-code/extra?v=1&c=$fakeLongCode",
            "wenwen-tryon://config-code/?v=1&c=$fakeLongCode",
            "WENWEN-TRYON://config-code?v=1&c=$fakeLongCode",
            "wenwen-tryon://CONFIG-CODE?v=1&c=$fakeLongCode",
            "wenwen-tryon:config-code?v=1&c=$fakeLongCode",
            // URL 编码变体不解码放行
            "wenwen-tryon%3A%2F%2Fconfig-code?v=1&c=$fakeLongCode",
            "wenwen-tryon://config-code?%76=1&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=%31&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=1&c=ABCDEFGHIJ%2DKLMNOPQRSTU",
            "wenwen-tryon://config-code?v=1%26c%3D$fakeLongCode",
            // fragment、空白、空段、多等号、无等号
            "$payload#frag",
            " $payload",
            "$payload ",
            "wenwen-tryon://config-code?v=1&&c=$fakeLongCode",
            "wenwen-tryon://config-code?v=1&c=$fakeLongCode&",
            "wenwen-tryon://config-code?v==1&c=$fakeLongCode",
            "wenwen-tryon://config-code?v1&c=$fakeLongCode",
            // 普通网址与纯文本二维码
            "https://example.com",
            "hello",
            "",
        )
        for (raw in invalid) {
            assertEquals(
                "应拒绝：${raw.take(48)}",
                TryOnConfigQr.PayloadResult.Invalid,
                TryOnConfigQr.parsePayload(raw),
            )
        }
    }

    private fun renderQr(text: String, size: Int): TryOnConfigQr.PixelImage {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] =
                    if (matrix[x, y]) BLACK else WHITE
            }
        }
        return TryOnConfigQr.PixelImage(size, size, pixels)
    }

    private fun rotate90(image: TryOnConfigQr.PixelImage): TryOnConfigQr.PixelImage {
        val pixels = IntArray(image.width * image.height)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                // (x,y) -> (height-1-y, x)，宽高互换。
                pixels[x * image.height + (image.height - 1 - y)] =
                    image.pixels[y * image.width + x]
            }
        }
        return TryOnConfigQr.PixelImage(image.height, image.width, pixels)
    }

    private fun downscale(
        image: TryOnConfigQr.PixelImage,
        factor: Int,
    ): TryOnConfigQr.PixelImage {
        val width = image.width / factor
        val height = image.height / factor
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var sum = 0
                for (dy in 0 until factor) {
                    for (dx in 0 until factor) {
                        val p = image.pixels[
                            (y * factor + dy) * image.width + x * factor + dx
                        ]
                        sum += p and 0xFF
                    }
                }
                val gray = sum / (factor * factor)
                pixels[y * width + x] =
                    (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
            }
        }
        return TryOnConfigQr.PixelImage(width, height, pixels)
    }

    @Test fun decodeGeneratedQrRoundTripsToPayload() {
        val image = renderQr(payload, 400)
        val text = TryOnConfigQr.decodeText(image.width, image.height, image.pixels)
        assertEquals(payload, text)
        val parsed = TryOnConfigQr.parsePayload(text!!)
        assertEquals(
            fakeLongCode,
            (parsed as TryOnConfigQr.PayloadResult.Ok).code,
        )
    }

    @Test fun decodeRotatedScaledInvertedAndNoisyQr() {
        val base = renderQr(payload, 800)
        val rotated = rotate90(renderQr(payload, 400))
        assertEquals(
            payload,
            TryOnConfigQr.decodeText(rotated.width, rotated.height, rotated.pixels),
        )
        // 缩小（微信截图压缩近似：面积平均下采样加灰度噪声）。
        val small = downscale(base, 4)
        val random = Random(645)
        val noisy = IntArray(small.pixels.size) { index ->
            val gray = ((small.pixels[index] and 0xFF) +
                random.nextInt(-24, 25)).coerceIn(0, 255)
            (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }
        assertEquals(
            payload,
            TryOnConfigQr.decodeText(small.width, small.height, noisy),
        )
        // 反色（白码黑底）。
        val inverted = renderQr(payload, 400).let { image ->
            TryOnConfigQr.PixelImage(
                image.width,
                image.height,
                IntArray(image.pixels.size) { index ->
                    if (image.pixels[index] == BLACK) WHITE else BLACK
                },
            )
        }
        assertEquals(
            payload,
            TryOnConfigQr.decodeText(
                inverted.width, inverted.height, inverted.pixels,
            ),
        )
        // 缩放重试顺序：先给解不出的图，后给能解的图。
        val blank = TryOnConfigQr.PixelImage(200, 200, IntArray(200 * 200) { WHITE })
        assertEquals(payload, TryOnConfigQr.decodeFirst(listOf(blank, base)))
    }

    @Test fun decodeFailsWithoutQr() {
        val blank = TryOnConfigQr.PixelImage(300, 300, IntArray(300 * 300) { WHITE })
        assertNull(TryOnConfigQr.decodeText(blank.width, blank.height, blank.pixels))
        val random = Random(7)
        val noise = TryOnConfigQr.PixelImage(
            300,
            300,
            IntArray(300 * 300) {
                val gray = random.nextInt(256)
                (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
            },
        )
        assertNull(TryOnConfigQr.decodeText(noise.width, noise.height, noise.pixels))
        // 尺寸对不上不抛异常。
        assertNull(TryOnConfigQr.decodeText(10, 10, IntArray(3)))
        assertNull(TryOnConfigQr.decodeFirst(listOf(blank, noise)))
    }

    private class MemoryPendingStore : PendingConfigCodeStore {
        var pending: PendingConfigCodeRedeem? = null
        override fun loadPendingConfigCodeRedeem() = pending
        override fun savePendingConfigCodeRedeem(pending: PendingConfigCodeRedeem) {
            this.pending = pending
        }

        override fun clearPendingConfigCodeRedeem() {
            pending = null
        }
    }

    private class FakeRedeemTransport(
        var handler: (String, String) -> TryOnHttpResponse,
    ) : ConfigCodeRedeemTransport {
        var calls = 0
        var lastUrl: String? = null
        var lastBody: String? = null
        override fun postRedeem(url: String, jsonBody: String): TryOnHttpResponse {
            calls++
            lastUrl = url
            lastBody = jsonBody
            return handler(url, jsonBody)
        }
    }

    @Test fun redeemQrPostsKindQrAndReusesIdempotencyKeyOnRetry() {
        val pending = MemoryPendingStore()
        val keys = ArrayDeque(
            listOf("AAAAAAAAAAAAAAAAAAAAAA", "BBBBBBBBBBBBBBBBBBBBBB"),
        )
        var status = 503
        val transport = FakeRedeemTransport { _, _ ->
            if (status == 200) {
                TryOnHttpResponse(
                    200, JSONObject().put("config", "{}").toString(),
                )
            } else {
                TryOnHttpResponse(status, "{}")
            }
        }
        val client = TryOnConfigCodeClient(
            transport = transport,
            pendingStore = pending,
            keyGenerator = { keys.removeFirst() },
        )
        // 可重试失败保留同键；同码重试复用，幂等口径绑码哈希。
        val failed = client.redeemQrCode(fakeLongCode)
        assertTrue(failed is TryOnConfigCodeClient.RedeemResult.Failed)
        assertNotNull(pending.pending)
        assertEquals("qr", pending.pending!!.kind)
        assertEquals(
            TryOnConfigCode.codeHash("qr", fakeLongCode),
            pending.pending!!.codeHash,
        )
        status = 200
        val ok = client.redeemQrCode(fakeLongCode)
        assertTrue(ok is TryOnConfigCodeClient.RedeemResult.Ok)
        assertEquals(2, transport.calls)
        assertEquals(
            TryOnConfigCode.RENDEZVOUS_BASE_URL + "/v1/config-codes/redeem",
            transport.lastUrl,
        )
        val body = JSONObject(transport.lastBody!!)
        assertEquals("qr", body.getString("kind"))
        assertEquals(fakeLongCode, body.getString("code"))
        assertEquals(
            "AAAAAAAAAAAAAAAAAAAAAA", body.getString("idempotency_key"),
        )
    }

    @Test fun redeemQrInvalidMapsToQrFailureAndClearsPending() {
        val pending = MemoryPendingStore()
        val transport = FakeRedeemTransport { _, _ ->
            TryOnHttpResponse(404, "{}")
        }
        val client = TryOnConfigCodeClient(
            transport = transport,
            pendingStore = pending,
            keyGenerator = { "AAAAAAAAAAAAAAAAAAAAAA" },
        )
        val result = client.redeemQrCode(fakeLongCode)
        val failed = result as TryOnConfigCodeClient.RedeemResult.Failed
        assertEquals(TryOnConfigImport.Failure.QR_CODE_INVALID, failed.failure)
        assertTrue(failed.terminal)
        assertNull(pending.pending)
        // 本地格式错不联网。
        val bad = client.redeemQrCode("too-short")
        assertEquals(
            TryOnConfigImport.Failure.QR_CODE_INVALID,
            (bad as TryOnConfigCodeClient.RedeemResult.Failed).failure,
        )
        assertEquals(1, transport.calls)
    }

    private companion object {
        const val BLACK: Int = 0xFF000000.toInt()
        const val WHITE: Int = 0xFFFFFFFF.toInt()
    }
}
