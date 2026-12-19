package com.wenwen.wardrobe.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import java.io.File

/**
 * 真实照片按哈希在 IO 线程采样解码，文件缺失或解码失败返回空走占位，
 * 不阻塞列表滚动，也不拿演示图顶替（Issue #164 衣橱、#165 搭配共用）。
 * 默认采样目标 360x450 与衣橱网格口径一致；列表迁移页显式传档位（Issue #191），其余页面不传保持原口径。
 *
 * Issue #189 起内部收口到共享 AsyncPhoto 缓存：同图二次出现命中缓存
 * 不重解码，页面迁移（#190/#191）前现有页面行为与视觉不变。
 */
@Composable
fun rememberItemPhoto(
    photoHash: String?,
    photoFileFor: (String) -> File?,
    variant: PhotoVariant = PhotoVariant.ListItem360x450,
): ImageBitmap? = rememberAsyncItemPhoto(photoHash, photoFileFor, variant)
