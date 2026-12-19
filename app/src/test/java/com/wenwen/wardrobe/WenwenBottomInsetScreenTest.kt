package com.wenwen.wardrobe

import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.layout.wenwenBottomInsetDp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 输入页底部避让算法（Issue #193）：键盘收起几何与迁移前一致，
 * 打开只算 ime 一次，动画中间值不跳动，底栏占用不留空洞。
 */
class WenwenBottomInsetScreenTest {

    @Test fun keyboardClosedKeepsLegacyGeometry() {
        // 编辑页：导航栏 24 + 既有占用 16
        assertEquals(
            40.dp,
            wenwenBottomInsetDp(imeBottom = 0.dp, navigationBarBottom = 24.dp, bottomOccupied = 16.dp),
        )
        // 选择器：导航栏 24 + 48
        assertEquals(
            72.dp,
            wenwenBottomInsetDp(imeBottom = 0.dp, navigationBarBottom = 24.dp, bottomOccupied = 48.dp),
        )
        // 设置页壳：只垫导航栏，内层留白另算
        assertEquals(
            24.dp,
            wenwenBottomInsetDp(imeBottom = 0.dp, navigationBarBottom = 24.dp, bottomOccupied = 0.dp),
        )
        // 衣橱：底栏内容留白 92 + 导航栏 24
        assertEquals(
            116.dp,
            wenwenBottomInsetDp(
                imeBottom = 0.dp,
                navigationBarBottom = 24.dp,
                bottomOccupied = 92.dp,
                imeBottomSpacing = 16.dp,
            ),
        )
    }

    @Test fun keyboardOpenCountsImeOnce() {
        // ime 300 已含导航栏区域：只加键盘上方间距 16，不再叠导航栏
        assertEquals(
            316.dp,
            wenwenBottomInsetDp(imeBottom = 300.dp, navigationBarBottom = 24.dp, bottomOccupied = 16.dp),
        )
        // 衣橱键盘打开不保留 92 底栏空洞
        assertEquals(
            316.dp,
            wenwenBottomInsetDp(
                imeBottom = 300.dp,
                navigationBarBottom = 24.dp,
                bottomOccupied = 92.dp,
                imeBottomSpacing = 16.dp,
            ),
        )
    }

    @Test fun imeAnimationMidValueDoesNotJump() {
        // 动画中 ime 还小于收起占用时保持收起值，超过后跟随 ime
        assertEquals(
            116.dp,
            wenwenBottomInsetDp(
                imeBottom = 80.dp,
                navigationBarBottom = 24.dp,
                bottomOccupied = 92.dp,
                imeBottomSpacing = 16.dp,
            ),
        )
        assertEquals(
            166.dp,
            wenwenBottomInsetDp(
                imeBottom = 150.dp,
                navigationBarBottom = 24.dp,
                bottomOccupied = 92.dp,
                imeBottomSpacing = 16.dp,
            ),
        )
    }

    @Test fun zeroNavigationBarAndGestureBar() {
        // 无导航栏 inset 时收起只剩页面占用
        assertEquals(
            16.dp,
            wenwenBottomInsetDp(imeBottom = 0.dp, navigationBarBottom = 0.dp, bottomOccupied = 16.dp),
        )
        // 手势条导航栏较矮时同理
        assertEquals(
            28.dp,
            wenwenBottomInsetDp(imeBottom = 0.dp, navigationBarBottom = 12.dp, bottomOccupied = 16.dp),
        )
    }
}
