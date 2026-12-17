package com.wenwen.wardrobe

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸铺满：状态栏和导航栏透明，页面底色延伸到系统栏后面。
        // 不开的话系统栏用主题默认底色，顶部是灰条、底栏下方是白色轨道条（test.4 真机反馈）。
        // 不用 enableEdgeToEdge 的自动样式：它会给导航栏加对比遮罩，
        // 亮色下遮罩压在悬浮胶囊上就是一条白色轨道。手动透明加关对比强制，
        // 图标亮暗由主题层按当前亮暗模式校准。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        setContent { WenwenWardrobeTheme { WenwenApp() } }
    }
}
