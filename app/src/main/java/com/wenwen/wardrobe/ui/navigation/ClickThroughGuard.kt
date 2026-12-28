package com.wenwen.wardrobe.ui.navigation

/**
 * 连点穿透防护（Issue #657）：非共享转场的页面切换是无动画直切，
 * 旧页立即移除、新页同帧可点。详情「用它搭一套」全宽主按钮与
 * 搭配页底部「心动 / 试穿」同处屏幕下部（短屏或详情滚动后纵向
 * 重叠，类别页同名按钮与长按预览「围绕它搭配」同理），快速连点
 * 的第二次点按会落在新页同位置按钮上直达试穿或误触心动。
 *
 * 防护口径：只对预锁定入口直切搭配页这一次切换短暂屏蔽指针
 * 输入（详情、类别详情、衣橱长按预览三入口），窗口内点按只被
 * 吞掉不排队，窗口外操作不受影响。全局每次切换都屏蔽会拖慢
 * 正常导航且打断既有宿主交互（CI 实测 15 个宿主测试回归），
 * 故不做全局屏蔽。读屏语义动作不走指针通道，不受影响；
 * 系统返回不受影响。
 */
object ClickThroughGuard {
    /** 屏蔽窗口：盖住连点间隔（约 100-300ms），又不拖慢正常操作。 */
    const val WINDOW_MILLIS: Long = 350L

    /**
     * 预锁定成功直切搭配页或试穿页才屏蔽（Issue #669 类别
     * 二级页直达试穿同理）：宿主在 handlePreLock 成功时置
     * pending 标记，到达目标页消费。详情返回搭配等普通切换
     * 不置标记，不屏蔽。
     */
    fun shouldShield(pendingPreLockArrival: Boolean, currentRoute: WenwenRoute): Boolean =
        pendingPreLockArrival &&
            (currentRoute == WenwenRoute.Match ||
                currentRoute == WenwenRoute.TryOn)

    /** 距切换时刻是否仍在屏蔽窗口内（左闭右开，窗口外放行）。 */
    fun isWithinWindow(
        elapsedMillis: Long,
        windowMillis: Long = WINDOW_MILLIS,
    ): Boolean = elapsedMillis in 0 until windowMillis
}
