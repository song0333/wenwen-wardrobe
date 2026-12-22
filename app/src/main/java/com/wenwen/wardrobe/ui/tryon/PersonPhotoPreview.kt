package com.wenwen.wardrobe.ui.tryon

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.rememberAsyncPhotoByFile
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import java.io.File

/** 疑似截图文件名特征（Issue #437）：只提示不拦截，不记录文件名。 */
fun isSuspectedScreenshotName(name: String?): Boolean {
    val lower = name?.lowercase().orEmpty()
    return "screenshot" in lower || "截图" in lower || "截屏" in lower
}

/**
 * 内容 URI 的真实显示名（Issue #437 终审 P2）：lastPathSegment 对
 * 相册/文件提供器常是数字 id，疑似截图判断先查 DISPLAY_NAME，
 * 查不到回退 lastPathSegment。只在本机判断，不记录文件名。
 */
fun displayNameOf(resolver: ContentResolver, uri: Uri): String? {
    val fromProvider = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
    }.getOrNull()
    return fromProvider ?: uri.lastPathSegment
}

/** 人物照缩略图（Issue #437）：读不到显示占位，不空白不崩。 */
@Composable
fun PersonPhotoThumbnail(
    file: File?,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44,
) {
    val colors = LocalWenwenColors.current
    val bitmap = rememberAsyncPhotoByFile(
        photoHash = null, file = file, variant = PhotoVariant.Thumbnail200,
    )
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(WenwenTokens.Radius.cardSmall)
            .background(colors.surface),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(sizeDp.dp),
            )
        } else {
            Text(
                "人物",
                style = WenwenTokens.Typography.caption.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 试穿页人物照行（Issue #437）：缩略图常驻确认区，点按进预览；
 * 没有人物照时明示添加入口，不埋设置里。
 */
@Composable
fun PersonPhotoRow(
    file: File?,
    hasPhoto: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalWenwenColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WenwenTokens.Spacing.minTouchTarget)
            .clip(WenwenTokens.Radius.cardSmall)
            .clickable { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = if (hasPhoto) {
                    "人物照已选，点按预览或更换"
                } else {
                    "还没有人物照，点按添加"
                }
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonPhotoThumbnail(file = if (hasPhoto) file else null)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "人物照",
                style = WenwenTokens.Typography.body.copy(
                    lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                ),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                if (hasPhoto) "生成时用这张，点按预览或更换"
                else "还没选，生成前先选一张",
                style = WenwenTokens.Typography.caption.copy(
                    fontSize = 13.sp, lineHeight = 18.sp,
                ),
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Text(
            if (hasPhoto) "更换" else "添加",
            style = WenwenTokens.Typography.body.copy(
                lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
            ),
            color = colors.accentCamel,
            maxLines = 1,
        )
    }
}

/**
 * 人物照预览确认（Issue #437）：选新照先看大图，点「使用这张」
 * 才落槽；取消保留旧照，确认过程不上传不建单。pendingBytes
 * 非空为待确认新照，为空预览当前人物照。
 */
@Composable
fun PersonPhotoPreviewDialog(
    currentFile: File?,
    pendingBytes: ByteArray?,
    suspectedScreenshot: Boolean,
    onReselect: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pendingBitmap = remember(pendingBytes) {
        pendingBytes?.let {
            runCatching {
                BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    val currentBitmap = rememberAsyncPhotoByFile(
        photoHash = null,
        file = if (pendingBytes == null) currentFile else null,
        variant = PhotoVariant.Main1600,
    )
    val bitmap = pendingBitmap ?: currentBitmap
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pendingBytes != null) "用这张人物照？" else "人物照") },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(WenwenTokens.Radius.cardSmall)
                        .background(LocalWenwenColors.current.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "人物照大图预览",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(320.dp),
                        )
                    } else {
                        Text("这张图读不出来，换一张再试。")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        suspectedScreenshot ->
                            "这可能是截图，请确认人物照清晰且为本人照片。"
                        pendingBytes != null ->
                            "确认后只存本机，生成时才上传。取消不会换掉现在的人物照。"
                        else -> "生成时用这张。换照先预览确认，不会直接替换。"
                    },
                )
            }
        },
        confirmButton = {
            if (pendingBytes != null) {
                TextButton(onClick = onConfirm, enabled = bitmap != null) {
                    Text("使用这张")
                }
            } else {
                TextButton(onClick = onReselect) { Text("重新选择") }
            }
        },
        dismissButton = {
            Row {
                if (pendingBytes != null) {
                    TextButton(onClick = onReselect) { Text("重新选择") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
