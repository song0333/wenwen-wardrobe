package com.wenwen.wardrobe.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.wenwen.wardrobe.data.photo.PhotoSizing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 真实照片按哈希在 IO 线程采样解码，文件缺失或解码失败返回空走占位，
 * 不阻塞列表滚动，也不拿演示图顶替（Issue #164 衣橱、#165 搭配共用）。
 * 采样目标 360x450 与衣橱网格口径一致，搭配小图复用同一解码不另开参数。
 */
@Composable
fun rememberItemPhoto(
    photoHash: String?,
    photoFileFor: (String) -> File?,
): ImageBitmap? {
    // 每次重组都按哈希解析文件：照片仓库晚到时文件从空变有，
    // produceState 以文件路径为 key 重新解码，不停留在旧占位图。
    val photoFile = photoHash?.takeIf { it.isNotBlank() }
        ?.let { hash -> runCatching { photoFileFor(hash) }.getOrNull() }
        ?.takeIf { it.isFile }
    val bitmap by produceState<ImageBitmap?>(null, photoFile?.absolutePath) {
        value = null
        val file = photoFile ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = android.graphics.BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    android.graphics.BitmapFactory.decodeFile(
                        file.absolutePath,
                        android.graphics.BitmapFactory.Options().apply {
                            inSampleSize = PhotoSizing.sampleSize(
                                bounds.outWidth, bounds.outHeight, 360, 450,
                            )
                        },
                    )?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    return bitmap
}
