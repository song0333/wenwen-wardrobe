package com.wenwen.wardrobe.ui.share

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.wenwen.wardrobe.R
import com.wenwen.wardrobe.ui.navigation.WenwenRoute
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 12 分享。今日搭配卡、单品列、保存图片与复制文案双按钮。
 * 右上「更多」菜单只有独有动作「分享到其他应用」（系统分享图片，
 * Issue #126 线C 接通原空点击）；保存与复制已是页面按钮，不在菜单重复。
 */
@Composable
fun ShareScreen(
    onBack: () -> Unit,
    onNavigate: (WenwenRoute) -> Unit,
    modifier: Modifier = Modifier,
    // 测试注入用；为空走真保存：渲染分享卡并写入系统相册
    saveShareImage: (suspend () -> Boolean)? = null,
    // 测试注入用；为空走真系统分享：渲染分享卡写缓存后经 FileProvider 发出
    shareToOtherApp: (suspend () -> Boolean)? = null,
) {
    val colors = LocalWenwenColors.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedback by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }

    // 保存与系统分享共用同一套渲染，不复制第二套画卡逻辑。
    fun renderCardBitmap(): android.graphics.Bitmap = ShareImageSaver.renderCard(
        context.applicationContext,
        colors.surface.toArgb(),
        colors.iconBackground.toArgb(),
        colors.textPrimary.toArgb(),
        colors.textSecondary.toArgb(),
        colors.accentPink.toArgb(),
        colors.productCardBackground.toArgb(),
    )

    fun saveImage() {
        if (saving) return
        saving = true
        feedback = ""
        scope.launch {
            val ok = try {
                saveShareImage?.invoke() ?: withContext(Dispatchers.IO) {
                    val bitmap = renderCardBitmap()
                    try {
                        ShareImageSaver.saveToAlbum(context.applicationContext, bitmap) != null
                    } finally {
                        bitmap.recycle()
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                saving = false
            }
            feedback = if (ok) "已保存到相册" else "保存失败，请重试"
        }
    }

    fun shareImage() {
        if (saving) return
        saving = true
        feedback = ""
        scope.launch {
            val result = try {
                if (shareToOtherApp != null) {
                    if (shareToOtherApp.invoke()) "已打开分享" else "分享失败，请重试"
                } else {
                    // 缓存文件固定一名、每次覆盖；chooser 目标异步读取，
                    // 发出后不删文件，下次分享覆盖同一文件即完成清理。
                    val uri = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "share").apply { mkdirs() }
                        val file = File(dir, "wenwen-wardrobe-today.png")
                        val bitmap = renderCardBitmap()
                        try {
                            FileOutputStream(file).use { out ->
                                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                            }
                        } finally {
                            bitmap.recycle()
                        }
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, "今日搭配：驼色大衣配奶白针织，温柔又利落。")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "分享今日搭配"))
                    "已打开分享"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ActivityNotFoundException) {
                "没有可用的分享应用"
            } catch (e: Exception) {
                "分享失败，请重试"
            } finally {
                saving = false
            }
            feedback = result
        }
    }
    Column(
        modifier = modifier.fillMaxSize().background(colors.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WenwenTokens.Spacing.pageMargin)
            .padding(top = 8.dp, bottom = WenwenTokens.Spacing.sectionGap),
    ) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Icon(painterResource(R.drawable.ic_chevron_left), "返回", tint = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterStart).size(44.dp).clickable { onBack() }.padding(10.dp))
            Text("分享", style = WenwenTokens.Typography.titleSmall.copy(fontSize = 17.sp),
                color = colors.textPrimary, modifier = Modifier.align(Alignment.Center))
            Box(Modifier.align(Alignment.CenterEnd)) {
                Icon(painterResource(R.drawable.ic_more), "更多", tint = colors.textPrimary,
                    modifier = Modifier.size(44.dp)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { showMore = true }
                        .padding(11.dp)
                        .semantics { contentDescription = "更多" })
                DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                    DropdownMenuItem(
                        text = { Text("分享到其他应用") },
                        onClick = {
                            showMore = false
                            shareImage()
                        },
                        modifier = Modifier.semantics { contentDescription = "分享到其他应用" },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .border(1.dp, colors.iconBackground, RoundedCornerShape(22.dp))
                .background(colors.surface).padding(16.dp),
        ) {
            Row {
                Image(painterResource(R.drawable.demo_tryon_hero), "今日搭配上身图",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1.6f).height(430.dp)
                        .clip(RoundedCornerShape(16.dp)).background(colors.productCardBackground))
                Column(
                    Modifier.weight(1f).padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(
                        R.drawable.demo_item_coat, R.drawable.demo_item_top,
                        R.drawable.demo_item_trousers, R.drawable.demo_item_loafers,
                        R.drawable.demo_item_tote,
                    ).forEach { res ->
                        Image(painterResource(res), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(78.dp)
                                .clip(RoundedCornerShape(10.dp)).background(colors.productCardBackground))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(1.dp).background(colors.iconBackground))
            Text("今 日 搭 配", style = WenwenTokens.Typography.caption, color = colors.textSecondary,
                modifier = Modifier.padding(top = 14.dp))
            Text("驼色大衣配奶白针织，温柔又利落。",
                style = WenwenTokens.Typography.titleSmall.copy(fontSize = 17.sp),
                color = colors.textPrimary, modifier = Modifier.padding(top = 7.dp))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_ai_sparkle), null, tint = colors.accentPink, modifier = Modifier.size(15.dp))
                Text(" 文文衣橱", style = WenwenTokens.Typography.caption, color = colors.textSecondary)
            }
        }
        if (feedback.isNotEmpty()) {
            Text(feedback, style = WenwenTokens.Typography.caption, color = colors.accentCamel,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.weight(1f).height(WenwenTokens.Size.primaryButtonHeight)
                    .clip(WenwenTokens.Radius.capsule).background(colors.primaryButton)
                    .clickable(enabled = !saving) { saveImage() }
                    .semantics { contentDescription = if (saving) "正在保存图片" else "保存图片" },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (saving) "保存中…" else "保存图片",
                    style = WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimaryButton)
            }
            Box(
                Modifier.weight(1f).height(48.dp)
                    .clip(WenwenTokens.Radius.capsule)
                    .border(1.dp, colors.iconBackground, WenwenTokens.Radius.capsule)
                    .background(colors.pageBackground)
                    .clickable {
                        clipboard.setText(AnnotatedString("今日搭配：驼色大衣配奶白针织，温柔又利落。"))
                        feedback = "文案已复制"
                    }
                    .semantics { contentDescription = "复制文案" },
                contentAlignment = Alignment.Center,
            ) {
                Text("复制文案", style = WenwenTokens.Typography.body, color = colors.textPrimary)
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun ShareLightPreview() { WenwenWardrobeTheme(false) { ShareScreen({}, {}) } }
@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable private fun ShareDarkPreview() { WenwenWardrobeTheme(true) { ShareScreen({}, {}) } }
