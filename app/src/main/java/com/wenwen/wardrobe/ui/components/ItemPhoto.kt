package com.wenwen.wardrobe.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.wenwen.wardrobe.data.photo.PhotoCacheKey
import com.wenwen.wardrobe.data.photo.PhotoVariant
import java.io.File

/**
 * 真实照片按哈希异步采样解码，文件缺失或解码失败返回空走占位，
 * 不阻塞列表滚动，也不拿演示图顶替（Issue #164 衣橱、#165 搭配共用）。
 * Issue #189 起收口到统一缓存：同图二次出现命中缓存不闪，
 * 离开页面取消独占解码，采样目标仍是旧口径 360x450，
 * 页面迁移到 AsyncPhoto 前现有视觉和行为不变。
 * [variant] 只作缓存键档位，文件仍由 [photoFileFor] 决定；
 * 同一哈希内容相同，列表档和主图档解出的图可共用一份缓存。
 */
@Composable
fun rememberItemPhoto(
    photoHash: String?,
    photoFileFor: (String) -> File?,
    variant: PhotoVariant = PhotoVariant.List600,
): ImageBitmap? {
    // 每次重组都按哈希解析文件：照片仓库晚到时文件从空变有，
    // 效果以文件路径为 key 重新加载，不停留在旧占位图。
    val photoFile = photoHash?.takeIf { it.isNotBlank() }
        ?.let { hash -> runCatching { photoFileFor(hash) }.getOrNull() }
        ?.takeIf { it.isFile }
    val hash = photoHash?.takeIf { it.isNotBlank() }
    val key = hash?.let {
        PhotoCacheKey(contentHash = it, variant = variant, decodeBucket = "360x450")
    }
    val coordinator = LocalPhotoLoadCoordinator.current
    val cached = remember(key) { key?.let { coordinator.peek(it) } }
    var loaded by remember(hash, variant) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key, photoFile?.absolutePath, coordinator) {
        if (key == null || photoFile == null || cached != null) return@LaunchedEffect
        loaded = coordinator.load(key) { decodePhotoFileLegacy(photoFile) }
    }
    // 文件没了就回占位，和旧实现一致；缓存里的图留着，文件回来直接命中。
    if (photoFile == null) return null
    return loaded ?: cached
}
