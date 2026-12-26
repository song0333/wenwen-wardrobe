package com.wenwen.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.wenwen.wardrobe.ui.components.AsyncPhoto
import com.wenwen.wardrobe.ui.components.PhotoCacheKey
import com.wenwen.wardrobe.ui.components.PhotoResolver
import com.wenwen.wardrobe.ui.components.PhotoVariant
import com.wenwen.wardrobe.ui.components.SharedPhotoLoader
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue #189 组件三态样张：缓存命中、文件缺失占位、空哈希占位，
 * 361x800 亮暗双份。非页面基础设施，不硬凑页面对比。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [ScreenshotBaselineEnvironment.SDK],
    qualifiers = ScreenshotBaselineEnvironment.QUALIFIERS,
    fontScale = ScreenshotBaselineEnvironment.FONT_SCALE,
)
class AsyncPhotoScreenshotTest {
    @get:Rule val composeRule = createComposeRule()

    // Issue #387：渲染前固定并断言冻结环境，漂移先红不静默改图。
    @Before fun pinScreenshotEnvironment() = ScreenshotBaselineEnvironment.pinAndAssert()

    @After fun restoreScreenshotEnvironment() = ScreenshotBaselineEnvironment.restore()

    private val missingResolver = object : PhotoResolver {
        override suspend fun resolve(hash: String, variant: PhotoVariant): File? = null
    }

    @Composable
    private fun Showcase() {
        val colors = LocalWenwenColors.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBackground)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("AsyncPhoto 三态", color = colors.textPrimary)
            // Issue #387：fallback 不吃 modifier，固定高度包在外层 Box，
            // 三态同屏可见，不被占位 fillMaxSize 撑出屏幕。
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                AsyncPhoto(
                    photoHash = LOADED_HASH,
                    variant = PhotoVariant.List600,
                    contentDescription = "缓存命中的衣服照片",
                    modifier = Modifier.fillMaxSize(),
                    resolver = missingResolver,
                ) { Fallback() }
            }
            Box(Modifier.fillMaxWidth().height(160.dp)) {
                AsyncPhoto(
                    photoHash = MISSING_HASH,
                    variant = PhotoVariant.List600,
                    contentDescription = "缺失的衣服照片",
                    modifier = Modifier.fillMaxSize(),
                    resolver = missingResolver,
                ) { Fallback() }
            }
            Box(Modifier.fillMaxWidth().height(110.dp)) {
                AsyncPhoto(
                    photoHash = null,
                    variant = PhotoVariant.Thumbnail200,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    resolver = missingResolver,
                ) { Fallback() }
            }
        }
    }

    @Composable
    private fun Fallback() {
        val colors = LocalWenwenColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.productCardBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_dress),
                contentDescription = "照片暂不可用",
                tint = WenwenTokens.IllustrationColors.camel,
                modifier = Modifier.size(40.dp),
            )
        }
    }

    private fun seedCache() {
        val bitmap = android.graphics.Bitmap.createBitmap(
            360, 450, android.graphics.Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(android.graphics.Color.rgb(0xE8, 0xB4, 0xC8))
        SharedPhotoLoader.cache.put(
            PhotoCacheKey(LOADED_HASH, PhotoVariant.List600),
            bitmap.asImageBitmap(),
        )
    }

    private fun capture(filePath: String) {
        composeRule.onRoot().captureRoboImage(
            filePath = filePath,
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
            ),
        )
    }

    @Test fun asyncPhotoStatesLight() {
        seedCache()
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = false) { Showcase() } }
        capture("src/test/screenshots/async-photo-states-light.png")
    }

    @Test fun asyncPhotoStatesDark() {
        seedCache()
        composeRule.setContent { WenwenWardrobeTheme(darkTheme = true) { Showcase() } }
        capture("src/test/screenshots/async-photo-states-dark.png")
    }

    private companion object {
        val LOADED_HASH: String = "a".repeat(64)
        val MISSING_HASH: String = "b".repeat(64)
    }
}
