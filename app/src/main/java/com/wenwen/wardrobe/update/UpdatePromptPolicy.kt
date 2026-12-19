package com.wenwen.wardrobe.update

/**
 * 应用内升级弹窗的判定（Issue #157）。
 *
 * 打开 App 自动检查到新版时弹窗，标题是版本号，正文是清单里的升级详情。
 * 点「稍后」或点弹窗外关闭后，本机记下已忽略的 versionCode，
 * 同一版本不再自动弹，免得每次启动反复打扰；更新的版本出现时重新弹。
 * 设置页手动检查不受这个记录影响，随时可以更新。
 */
object UpdatePromptPolicy {
    /**
     * 已忽略版本的 versionCode 存在 update-channel 偏好里的键名。
     * 按渠道分开记：测试版忽略过某版，不挡稳定版同号版本提醒。
     */
    fun dismissedVersionCodeKey(channel: UpdateChannel): String =
        "prompt-dismissed-${channel.id}-version-code"

    /** 弹窗标题：版本号，口径与 CHANGELOG 标题一致，如 v0.1.0-test.21。 */
    fun title(versionName: String): String {
        val trimmed = versionName.trim()
        return if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed
        } else {
            "v$trimmed"
        }
    }

    /**
     * 要不要自动弹：清单版本比当前版本新，且比已忽略的版本还新。
     * 检查失败、无新版、已忽略同一版本都不弹。
     */
    fun shouldPrompt(
        manifestVersionCode: Long,
        currentVersionCode: Long,
        dismissedVersionCode: Long,
    ): Boolean =
        manifestVersionCode > currentVersionCode &&
            manifestVersionCode > dismissedVersionCode
}
