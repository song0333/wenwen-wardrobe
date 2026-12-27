package com.wenwen.wardrobe.data.tryon

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * 配置二维码载荷解析与本地解码（Issue #645 片 3）。
 *
 * 载荷严格定为 `wenwen-tryon://config-code?v=1&c=<22 位长码>`：
 * 不带地址参数（评审第 2 节删 u），兑换只向 App 内置 rendezvous
 * 地址发请求，二维码指定不了主机。解析是纯函数、逐字严格匹配：
 * scheme/host/path 大小写与拼写、参数集合、版本、长码字符集任一
 * 不符都拒绝，URL 编码变体（%76=1、长码里 %2D 等）同样拒绝，
 * 不做解码后放行。拒绝只回分类，界面明说「这不是文文衣橱的
 * 配置二维码」，不打开浏览器、不跳转。载荷与长码不进日志。
 *
 * 解码只用 ZXing core 本地解、只启用 QR 格式，不上传原图；
 * 调用方负责把图片读成像素（EXIF 旋转、大图采样），这里只管
 * 像素到文本：原图先试、失败由调用方缩放重试，每次都开
 * TRY_HARDER，并试反色（白码黑底截图）。
 */
object TryOnConfigQr {
    const val SCHEME: String = "wenwen-tryon"
    const val HOST: String = "config-code"
    const val PAYLOAD_PREFIX: String = "$SCHEME://$HOST?"

    sealed interface PayloadResult {
        /** 合法载荷的长码。toString 不带长码内容。 */
        data class Ok(val code: String) : PayloadResult {
            override fun toString(): String = "Ok(codeLength=${code.length})"
        }

        data object Invalid : PayloadResult
    }

    /**
     * 严格解析二维码文本。合法形态只有一种：固定前缀加 v 与 c
     * 两个参数（顺序不限），v 恰为 "1"，c 恰为 22 位 base64url。
     * 未知参数（含 u）、重复参数、缺参数、空段、fragment、空白、
     * 百分号编码一律 Invalid。
     */
    fun parsePayload(raw: String): PayloadResult {
        if (!raw.startsWith(PAYLOAD_PREFIX)) return PayloadResult.Invalid
        val query = raw.substring(PAYLOAD_PREFIX.length)
        if (query.isEmpty() || query.any { it.isWhitespace() || it == '#' }) {
            return PayloadResult.Invalid
        }
        val params = mutableMapOf<String, String>()
        for (part in query.split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0 || eq != part.lastIndexOf('=')) {
                return PayloadResult.Invalid
            }
            val key = part.substring(0, eq)
            val value = part.substring(eq + 1)
            if (key != "v" && key != "c") return PayloadResult.Invalid
            if (params.put(key, value) != null) return PayloadResult.Invalid
        }
        if (params.size != 2 || params["v"] != "1") {
            return PayloadResult.Invalid
        }
        val code = params["c"] ?: return PayloadResult.Invalid
        if (!TryOnConfigCode.isValidLongCode(code)) {
            return PayloadResult.Invalid
        }
        return PayloadResult.Ok(code)
    }

    /**
     * 一次解码尝试：ARGB 像素（行优先）到二维码文本，解不出回
     * null。只启用 QR 格式；先正常色、再反色，都开 TRY_HARDER，
     * 覆盖微信压缩截图与白码黑底。像素尺寸对不上直接回 null，
     * 不抛异常给界面。
     */
    fun decodeText(width: Int, height: Int, pixels: IntArray): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) {
            return null
        }
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        val reader = MultiFormatReader()
        val source = RGBLuminanceSource(width, height, pixels)
        for (candidate in listOf(source, source.invert())) {
            val bitmap = BinaryBitmap(HybridBinarizer(candidate))
            val text = runCatching {
                reader.decode(bitmap, hints).text
            }.getOrNull()
            reader.reset()
            if (!text.isNullOrEmpty()) return text
        }
        return null
    }

    /** 一张待解码图的像素与尺寸，缩放重试时成组传递。 */
    class PixelImage(val width: Int, val height: Int, val pixels: IntArray) {
        override fun toString(): String = "PixelImage(${width}x$height)"
    }

    /**
     * 按尝试顺序解码（原图在前、缩放图在后），首个解出的文本
     * 即返回；全失败回 null。缩放由调用方完成，保二维码分辨率
     * 的档位选择也在调用方。
     */
    fun decodeFirst(attempts: List<PixelImage>): String? {
        for (attempt in attempts) {
            decodeText(attempt.width, attempt.height, attempt.pixels)
                ?.let { return it }
        }
        return null
    }
}
