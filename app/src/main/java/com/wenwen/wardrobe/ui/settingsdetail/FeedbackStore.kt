package com.wenwen.wardrobe.ui.settingsdetail

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 反馈本机记录（Issue #239）：朋友本人使用、无服务器，反馈追加写进
 * app 私有目录文件，不假装发送。写失败抛错，调用方明示可重试，
 * 不报已记录。空白反馈不落盘。
 */
class FeedbackStore(private val dir: File) {
    fun record(text: String, versionName: String, nowMillis: Long): File {
        val body = text.trim()
        require(body.isNotEmpty()) { "反馈是空的" }
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, FILE_NAME)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
            .format(Date(nowMillis))
        file.appendText(
            "[$stamp] 版本 $versionName\n$body\n\n",
            Charsets.UTF_8,
        )
        return file
    }

    companion object {
        const val FILE_NAME = "feedback.txt"
    }
}
