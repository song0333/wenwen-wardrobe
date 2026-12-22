package com.wenwen.wardrobe.ui.tryon

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * 试穿结果导出（Issue #439）：保存与分享都用结果文件原始字节，
 * 不二次压缩、裁切或转码；格式只认文件头，不认后缀。
 * 导出源与当前显示图绑定：显示导入结果就导出导入文件，
 * 显示已保存试穿照片就导出 MAIN 档文件，不跨来源静默回退。
 */
enum class TryOnImageFormat(val mimeType: String, val extension: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp"),
    HEIC("image/heic", "heic"),
    HEIF("image/heif", "heif"),
}

/** 按文件头识别图片格式；识别不出返回 null，调用方阻止导出。 */
fun sniffTryOnImageFormat(header: ByteArray): TryOnImageFormat? {
    fun bytesAt(offset: Int, vararg expected: Int): Boolean =
        header.size >= offset + expected.size &&
            expected.indices.all { header[offset + it] == expected[it].toByte() }

    fun asciiAt(offset: Int, text: String): Boolean =
        header.size >= offset + text.length &&
            text.indices.all { header[offset + it] == text[it].code.toByte() }

    return when {
        bytesAt(0, 0xFF, 0xD8, 0xFF) -> TryOnImageFormat.JPEG
        bytesAt(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) ->
            TryOnImageFormat.PNG
        asciiAt(0, "RIFF") && asciiAt(8, "WEBP") -> TryOnImageFormat.WEBP
        asciiAt(4, "ftyp") -> when {
            asciiAt(8, "heic") || asciiAt(8, "heix") ||
                asciiAt(8, "hevc") || asciiAt(8, "hevx") ->
                TryOnImageFormat.HEIC
            asciiAt(8, "mif1") || asciiAt(8, "msf1") ||
                asciiAt(8, "heis") || asciiAt(8, "hevm") ||
                asciiAt(8, "hevs") || asciiAt(8, "heim") ->
                TryOnImageFormat.HEIF
            else -> null
        }
        else -> null
    }
}

/** 读文件头识别格式；文件不存在、为空或读不出都返回 null。 */
fun sniffTryOnImageFormat(file: File): TryOnImageFormat? {
    if (!file.isFile || file.length() <= 0L) return null
    val header = ByteArray(16)
    val read = try {
        file.inputStream().use { it.read(header) }
    } catch (e: IOException) {
        return null
    } catch (e: SecurityException) {
        return null
    }
    if (read <= 0) return null
    return sniffTryOnImageFormat(header.copyOf(read))
}

/**
 * 保存到相册的文件名：带日期可辨认，毫秒加随机后缀防同名覆盖，
 * 不含请求编号等内部标识。
 */
fun tryOnResultDisplayName(
    nowMillis: Long,
    format: TryOnImageFormat,
    suffix: String,
): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
        .format(Date(nowMillis))
    val cleanSuffix = suffix.filter { it.isLetterOrDigit() }.take(6)
        .ifBlank { "000000" }
    return "文文衣橱_试穿_${stamp}_$cleanSuffix.${format.extension}"
}

/** 保存结果：成功带相册文件名，失败带人话原因与是否给设置入口。 */
sealed interface TryOnSaveOutcome {
    data class Success(val displayName: String) : TryOnSaveOutcome
    data class Failure(
        val message: String,
        val canOpenSettings: Boolean = false,
    ) : TryOnSaveOutcome
}

/**
 * MediaStore 写入薄适配：句柄用字符串隔离平台 Uri，
 * 单测可注入假实现逐阶段故障注入。生产实现见
 * [AndroidTryOnMediaStoreGateway]。
 */
interface TryOnMediaStoreGateway {
    /** 建 IS_PENDING 记录，成功返回句柄，失败返回 null 或抛异常。 */
    fun insertPending(
        displayName: String,
        mimeType: String,
        relativePath: String,
    ): String?

    fun openOutput(handle: String): OutputStream?

    /** IS_PENDING 置 0 发布，成功才算保存成功。 */
    fun publish(handle: String): Boolean

    /** 删除未完成记录，失败清理用。 */
    fun delete(handle: String)
}

const val TRYON_ALBUM_RELATIVE_PATH = "Pictures/文文衣橱"

/**
 * 保存原图到相册：校验源文件与格式，建 pending 记录，
 * 原字节复制，发布成功才报成功；任一步失败删除未完成记录，
 * 不留半成品、不覆盖旧图。调用方放 IO 线程，连点互斥在界面层。
 */
fun saveTryOnResultToAlbum(
    file: File?,
    gateway: TryOnMediaStoreGateway,
    nowMillis: Long = System.currentTimeMillis(),
    suffix: String = Random.nextInt(0, 1_000_000).toString().padStart(6, '0'),
): TryOnSaveOutcome {
    if (file == null || !file.isFile || file.length() <= 0L) {
        return TryOnSaveOutcome.Failure(
            "这张结果图的文件找不到了，先关掉全屏重新打开再试。",
        )
    }
    val format = sniffTryOnImageFormat(file)
        ?: return TryOnSaveOutcome.Failure(
            "这张结果图的格式认不出来，没保存。重新生成一张再试。",
        )
    val displayName = tryOnResultDisplayName(nowMillis, format, suffix)
    var handle: String? = null
    return try {
        handle = gateway.insertPending(
            displayName = displayName,
            mimeType = format.mimeType,
            relativePath = TRYON_ALBUM_RELATIVE_PATH,
        ) ?: return TryOnSaveOutcome.Failure(
            "相册没收下这张图，可以再试一次。",
        )
        val output = gateway.openOutput(handle)
            ?: throw IOException("openOutput returned null")
        output.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        }
        if (!gateway.publish(handle)) {
            throw IOException("publish failed")
        }
        TryOnSaveOutcome.Success(displayName)
    } catch (e: SecurityException) {
        handle?.let { runCatching { gateway.delete(it) } }
        TryOnSaveOutcome.Failure(
            message = "系统拦下了保存，可以去应用设置里检查后回来再试。",
            canOpenSettings = true,
        )
    } catch (e: IOException) {
        handle?.let { runCatching { gateway.delete(it) } }
        TryOnSaveOutcome.Failure(
            "保存没成功，可能是空间不够或相册暂时不可用，可以再试一次。",
        )
    } catch (e: RuntimeException) {
        handle?.let { runCatching { gateway.delete(it) } }
        TryOnSaveOutcome.Failure(
            "保存没成功，可以再试一次。",
        )
    }
}

/** 生产 MediaStore 网关（minSdk 33，新增自有图片不需媒体权限）。 */
class AndroidTryOnMediaStoreGateway(context: Context) : TryOnMediaStoreGateway {
    private val resolver = context.applicationContext.contentResolver
    private val handles = mutableMapOf<String, Uri>()

    override fun insertPending(
        displayName: String,
        mimeType: String,
        relativePath: String,
    ): String? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ) ?: return null
        val handle = uri.toString()
        handles[handle] = uri
        return handle
    }

    override fun openOutput(handle: String): OutputStream? =
        handles[handle]?.let { resolver.openOutputStream(it, "w") }

    override fun publish(handle: String): Boolean {
        val uri = handles[handle] ?: return false
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.IS_PENDING, 0)
        }
        return resolver.update(uri, values, null, null) > 0
    }

    override fun delete(handle: String) {
        handles.remove(handle)?.let { resolver.delete(it, null, null) }
    }
}

/**
 * 分享原图 Intent：FileProvider 给既有结果文件临时读授权，
 * 不另存副本；真实 MIME，ClipData 与授权标志齐全。
 * 格式认不出返回 null，调用方给人话反馈不拉面板。
 */
fun buildTryOnShareIntent(context: Context, file: File): Intent? {
    val format = sniffTryOnImageFormat(file) ?: return null
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file,
    )
    return Intent(Intent.ACTION_SEND).apply {
        type = format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "试穿结果图", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
