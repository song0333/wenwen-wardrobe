package com.wenwen.wardrobe.ui.theme

import android.content.Context

/** 设置页外观三档。存本机，默认跟随系统。 */
enum class AppearanceMode(val storageValue: String, val label: String) {
    System("system", "跟随系统"),
    Light("light", "亮色"),
    Dark("dark", "暗色"),
    ;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }

    companion object {
        fun fromStorage(value: String?): AppearanceMode = when (value) {
            "light", "亮色" -> Light
            "dark", "暗色" -> Dark
            else -> System
        }
    }
}

object AppearancePrefs {
    private const val PREFS = "settings-ui"
    private const val KEY = "appearance"

    fun load(context: Context): AppearanceMode =
        AppearanceMode.fromStorage(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null),
        )

    fun save(context: Context, mode: AppearanceMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, mode.storageValue).apply()
    }
}

/**
 * 底栏材质（Issue #605/#613）：实心贴底栏为默认（用户
 * 2026-12-27 确认），毛玻璃悬浮胶囊为可选。两种材质共用
 * 椭圆凸起轮廓与加号嵌鼓包几何，只换材质与摆位。
 */
enum class BottomBarStyle(val storageValue: String, val label: String) {
    Solid("solid", "贴底栏"),
    Glass("glass", "悬浮胶囊"),
    ;

    companion object {
        /** 未知值与缺失回退默认实心，不静默切到毛玻璃。 */
        fun fromStorage(value: String?): BottomBarStyle = when (value) {
            "glass" -> Glass
            else -> Solid
        }
    }
}

object BottomBarStylePrefs {
    private const val PREFS = "settings-ui"
    private const val KEY = "bottom_bar_style"

    fun load(context: Context): BottomBarStyle =
        BottomBarStyle.fromStorage(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null),
        )

    fun save(context: Context, style: BottomBarStyle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, style.storageValue).apply()
    }
}
