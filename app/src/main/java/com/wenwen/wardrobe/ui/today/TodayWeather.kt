package com.wenwen.wardrobe.ui.today

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * 查看天气跳转（Issue #232）：不显示写死的假温度，点入口跳
 * 本地天气应用。先按系统天气类别解析，解析不到再按启动器里
 * 名字带「天气」的应用找；都找不到返回 false，界面明说
 * 没找到天气应用，不假装能看。包可见性查询在 Manifest 声明。
 */

/** 从启动器应用名里挑天气应用：名字恰好「天气」优先，其次含「天气」。 */
fun pickWeatherPackage(labelsByPackage: Map<String, String>): String? =
    labelsByPackage.entries.firstOrNull { it.value.trim() == "天气" }?.key
        ?: labelsByPackage.entries.firstOrNull { "天气" in it.value }?.key

/** 打开本地天气应用，成功返回 true；没有可打开的应用返回 false。 */
fun openWeatherApp(context: Context): Boolean {
    val packageManager = context.packageManager
    val weatherIntent = Intent.makeMainSelectorActivity(
        Intent.ACTION_MAIN,
        Intent.CATEGORY_APP_WEATHER,
    )
    if (weatherIntent.resolveActivity(packageManager) != null) {
        return runCatching { context.startActivity(weatherIntent) }.isSuccess
    }
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val labelsByPackage = runCatching {
        packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .associate { info ->
                info.activityInfo.packageName to
                    info.loadLabel(packageManager).toString()
            }
    }.getOrDefault(emptyMap())
    val weatherPackage = pickWeatherPackage(labelsByPackage) ?: return false
    val launchIntent = packageManager.getLaunchIntentForPackage(weatherPackage)
        ?: return false
    return try {
        context.startActivity(launchIntent)
        true
    } catch (error: ActivityNotFoundException) {
        false
    } catch (error: SecurityException) {
        false
    }
}
