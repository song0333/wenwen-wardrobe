package com.wenwen.wardrobe

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸铺满：状态栏和导航栏透明，页面底色延伸到系统栏后面。
        // 不开的话系统栏用主题默认底色，顶部是灰条、底栏下方是白色轨道条（test.4 真机反馈）。
        // 图标亮暗先按系统深浅色，主题层再按当前亮暗模式校准一次。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent { WenwenWardrobeTheme { WenwenApp() } }
    }
}
