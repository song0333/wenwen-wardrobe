package com.wenwen.wardrobe

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.data.photo.PhotoLoadCoordinator
import com.wenwen.wardrobe.data.photo.PhotoResolver
import com.wenwen.wardrobe.data.photo.PhotoVariant
import com.wenwen.wardrobe.ui.components.AsyncPhoto
import com.wenwen.wardrobe.ui.components.LocalPhotoLoadCoordinator
import com.wenwen.wardrobe.ui.components.LocalPhotoResolver
import com.wenwen.wardrobe.ui.components.rememberItemPhoto
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #189 AsyncPhoto 组件测试：三态占位、同图二次命中缓存、
 * 换图不串旧图、ItemPhoto 兼容转发行为不变。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class AsyncPhotoScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val hashA = "a".repeat(64)
    private val hashB = "b".repeat(64)

    private fun pngFile(dir: File, name: String): File {
        val file = File(dir, name)
        val bitmap = Bitmap.createBitmap(120, 150, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFFD8B4A6.toInt())
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun freshCoordinator() = PhotoLoadCoordinator<ImageBitmap>(
        maxBytes = 8L * 1024 * 1024,
        sizeOf = { it.width.toLong() * it.height * 4 },
    )

    @Test
    fun nullHashAndMissingFileShowStableFallback() {
        val resolver = PhotoResolver { _, _ -> null }
        var hash by mutableStateOf<String?>(null)
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalPhotoResolver provides resolver,
                    LocalPhotoLoadCoordinator provides freshCoordinator(),
                ) {
                    AsyncPhoto(
                        photoHash = hash,
                        variant = PhotoVariant.List600,
                        contentDescription = "单品照片",
                        modifier = Modifier.size(120.dp, 150.dp),
                    ) {
                        Box(Modifier.fillMaxSize()) { Text("暂无照片") }
                    }
                }
            }
        }
        composeRule.onNodeWithText("暂无照片").assertIsDisplayed()
        composeRule.runOnIdle { hash = hashA }
        // 文件缺失有限重试后仍稳定占位，文字不受影响。
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTextForTest("暂无照片")
        }
        composeRule.onNodeWithText("暂无照片").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("单品照片").assertDoesNotExist()
    }

    @Test
    fun secondAppearanceHitsCacheAndHashChangeDoesNotShowOldPhoto() {
        val dir = Files.createTempDirectory("async-photo-test").toFile()
        try {
            val file = pngFile(dir, "a.png")
            val resolves = AtomicInteger(0)
            val resolver = PhotoResolver { hash, _ ->
                resolves.incrementAndGet()
                if (hash == hashA) file else null
            }
            val coordinator = freshCoordinator()
            var visible by mutableStateOf(true)
            var hash by mutableStateOf(hashA)
            composeRule.setContent {
                WenwenWardrobeTheme(darkTheme = false) {
                    CompositionLocalProvider(
                        LocalPhotoResolver provides resolver,
                        LocalPhotoLoadCoordinator provides coordinator,
                    ) {
                        if (visible) {
                            AsyncPhoto(
                                photoHash = hash,
                                variant = PhotoVariant.List600,
                                contentDescription = "单品照片",
                                modifier = Modifier.size(120.dp, 150.dp),
                            ) {
                                Box(Modifier.fillMaxSize()) { Text("暂无照片") }
                            }
                        }
                    }
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithContentDescriptionForTest("单品照片")
            }
            composeRule.onNodeWithContentDescription("单品照片").assertIsDisplayed()
            val resolvesAfterFirst = resolves.get()
            // 离开再回来：命中缓存，不再解析和解码，第一帧就是图。
            composeRule.runOnIdle { visible = false }
            composeRule.runOnIdle { visible = true }
            composeRule.onNodeWithContentDescription("单品照片").assertIsDisplayed()
            assertEquals(resolvesAfterFirst, resolves.get())
            // 同位置换成缺失的图：不显示旧图，稳定占位。
            composeRule.runOnIdle { hash = hashB }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTextForTest("暂无照片")
            }
            composeRule.onNodeWithContentDescription("单品照片").assertDoesNotExist()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rememberItemPhotoCompatLoadsAndFallsBack() {
        val dir = Files.createTempDirectory("item-photo-test").toFile()
        try {
            val file = pngFile(dir, "item.png")
            var hash by mutableStateOf<String?>(hashA)
            composeRule.setContent {
                WenwenWardrobeTheme(darkTheme = false) {
                    CompositionLocalProvider(
                        LocalPhotoLoadCoordinator provides freshCoordinator(),
                    ) {
                        val bitmap = rememberItemPhoto(hash, { h ->
                            if (h == hashA) file else null
                        })
                        Text(if (bitmap != null) "有照片" else "暂无照片")
                    }
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTextForTest("有照片")
            }
            composeRule.runOnIdle { hash = hashB }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithTextForTest("暂无照片")
            }
            composeRule.runOnIdle { hash = null }
            composeRule.onNodeWithText("暂无照片").assertIsDisplayed()
        } finally {
            dir.deleteRecursively()
        }
    }
}

// waitUntil 的条件里查节点存在性，避免抛断言错误中断等待。
private fun androidx.compose.ui.test.junit4.ComposeContentTestRule
    .onAllNodesWithTextForTest(text: String): Boolean =
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule
    .onAllNodesWithContentDescriptionForTest(description: String): Boolean =
    onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
