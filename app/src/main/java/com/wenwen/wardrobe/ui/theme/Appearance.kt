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
