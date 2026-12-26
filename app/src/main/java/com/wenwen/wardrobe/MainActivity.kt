package com.wenwen.wardrobe

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.wenwen.wardrobe.data.analytics.AnalyticsLogger
import com.wenwen.wardrobe.data.local.WardrobeDatabase
import com.wenwen.wardrobe.data.settings.ExternalOpenRouteRequest
import com.wenwen.wardrobe.data.settings.NotificationOpenRoute
import com.wenwen.wardrobe.data.photo.PhotoStores
import com.wenwen.wardrobe.data.repository.RoomItemRepository
import com.wenwen.wardrobe.data.repository.RoomOutfitRepository
import com.wenwen.wardrobe.data.repository.RoomWearRecordRepository
import com.wenwen.wardrobe.ui.navigation.WenwenApp
import com.wenwen.wardrobe.ui.theme.AppearanceMode
import com.wenwen.wardrobe.ui.theme.AppearancePrefs
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.BottomBarStylePrefs
import com.wenwen.wardrobe.ui.theme.ContentFontScalePrefs
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

class MainActivity : ComponentActivity() {
    companion object {
        /**
         * 启动自动检查升级的开关（Issue #157）。生产默认开；
         * 单元测试启动 MainActivity 时显式传 false，测试不访问网络。
         */
        const val EXTRA_AUTO_CHECK_UPDATE = "auto-check-update"
    }

    // 通知直达请求（Issue #238）：序号加路由，冷启读启动 Intent，
    // 热启 onNewIntent 递增序号；宿主消费后不重放。
    private var openRouteRequest by mutableStateOf<ExternalOpenRouteRequest?>(null)

    private fun captureOpenRoute(intent: Intent?) {
        val route = NotificationOpenRoute.parse(
            intent?.getStringExtra(NotificationOpenRoute.EXTRA_OPEN_ROUTE),
        ) ?: return
        // 序号取发通知时定死的请求标识：重建重读同一 Intent 不重放，
        // 新通知标识更新不被已消费序号丢弃；缺标识回退当前时间。
        val requestId = intent?.getLongExtra(
            NotificationOpenRoute.EXTRA_REQUEST_ID, 0L,
        )?.takeIf { it > 0L } ?: System.currentTimeMillis()
        openRouteRequest = ExternalOpenRouteRequest(
            requestId = requestId,
            route = route,
            tryOnRecordId = intent?.getStringExtra(
                NotificationOpenRoute.EXTRA_TRYON_RECORD_ID,
            ),
            tryOnOutfitId = intent?.getStringExtra(
                NotificationOpenRoute.EXTRA_TRYON_OUTFIT_ID,
            ),
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOpenRoute(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        captureOpenRoute(intent)
        super.onCreate(savedInstanceState)
        // 沉浸铺满：页面底色延伸到系统栏后面。
        // 不开的话系统栏用主题默认底色，顶部是灰条、底栏下方是白色轨道条（test.4 真机反馈）。
        // 不用 enableEdgeToEdge 的自动样式：它会给导航栏加对比遮罩，
        // 亮色下遮罩压在悬浮胶囊上就是一条白色轨道。这里先透明加关对比强制，
        // 主题层再把窗口底色和系统栏颜色同步到当前手动亮暗的页面底色，
        // 手动模式与系统不一致时胶囊外不留异色轨道（test.10 真机反馈）。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        setContent {
            var appearance by remember { mutableStateOf(AppearancePrefs.load(this)) }
            var contentFontScalePercent by remember {
                mutableStateOf(ContentFontScalePrefs.load(this))
            }
            var bottomBarStyle by remember {
                mutableStateOf(BottomBarStylePrefs.load(this))
            }
            // 20 编辑与 21 定版读本机 Room：同一数据库实例注入单品、搭配、
            // 穿着记录三仓储，定版记录器由宿主按会话创建，纠正撤销同一批记录。
            val database = remember { WardrobeDatabase.create(this) }
            val itemRepository = remember { RoomItemRepository(database) }
            val outfitRepository = remember { RoomOutfitRepository(database) }
            val wearRecordRepository = remember { RoomWearRecordRepository(database) }
            // 06/16/17 录入照片仓库：三档 WebP 复制进应用目录。
            val photoStore = remember { PhotoStores.create(this) }
            // 本地埋点（Issue #156）：默认关，开关在隐私页，纯本地不上报。
            val analyticsLogger = remember {
                AnalyticsLogger(
                    context = applicationContext,
                    appVersionCode = runCatching {
                        packageManager.getPackageInfo(packageName, 0)
                            .longVersionCode.toInt()
                    }.getOrDefault(0),
                )
            }
            WenwenWardrobeTheme(
                darkTheme = appearance.isDark(isSystemInDarkTheme()),
                contentFontScalePercent = contentFontScalePercent,
            ) {
                WenwenApp(
                    appearance = appearance,
                    onAppearanceChange = { mode: AppearanceMode ->
                        appearance = mode
                        AppearancePrefs.save(this, mode)
                    },
                    contentFontScalePercent = contentFontScalePercent,
                    onContentFontScaleChange = { percent: Int ->
                        contentFontScalePercent = percent
                        ContentFontScalePrefs.save(this, percent)
                    },
                    bottomBarStyle = bottomBarStyle,
                    onBottomBarStyleChange = { style: BottomBarStyle ->
                        bottomBarStyle = style
                        BottomBarStylePrefs.save(this, style)
                    },
                    // 23-29 备份/恢复/清空与三仓储共用同一数据库实例，
                    // 恢复后观察列表立刻刷新，不另开第二个 Room 实例。
                    database = database,
                    itemRepository = itemRepository,
                    outfitRepository = outfitRepository,
                    wearRecordRepository = wearRecordRepository,
                    photoStore = photoStore,
                    analyticsLogger = analyticsLogger,
                    // 启动自动检查升级，有新版弹窗（Issue #157）；
                    // 测试入口传 false 关闭，单元测试不访问网络。
                    externalOpenRouteRequest = openRouteRequest,
                    autoCheckUpdate = intent?.getBooleanExtra(
                        EXTRA_AUTO_CHECK_UPDATE,
                        true,
                    ) ?: true,
                )
            }
        }
    }
}
