package com.wenwen.wardrobe.update

import org.json.JSONObject

/** 更新说明只随签名清单到达，不再单独请求。 */
object UpdateNotes {
    fun summary(notes: String, maxLength: Int = 72): String {
        val first = notes.lineSequence()
            .map { it.trim().removePrefix("-").trim() }
            .firstOrNull { it.isNotBlank() && !it.endsWith("：") && !it.endsWith(":") }
            .orEmpty()
        return if (first.length <= maxLength) first else first.take(maxLength).trimEnd() + "…"
    }

    fun hasMore(notes: String): Boolean =
        notes.isNotBlank() && notes.trim() != summary(notes, Int.MAX_VALUE)
}

/** 上次成功校验的清单摘要。网络失败时只展示说明，不拿缓存清单触发安装。 */
data class CachedUpdateNotes(
    val channel: String,
    val versionName: String,
    val releaseNotes: String,
) {
    fun encode(): String = JSONObject()
        .put("channel", channel)
        .put("versionName", versionName)
        .put("releaseNotes", releaseNotes)
        .toString()

    companion object {
        fun fromManifest(manifest: UpdateManifest): CachedUpdateNotes = CachedUpdateNotes(
            channel = manifest.channel,
            versionName = manifest.versionName,
            releaseNotes = manifest.releaseNotes,
        )

        fun decode(raw: String?, channel: UpdateChannel): CachedUpdateNotes? = runCatching {
            val json = JSONObject(raw ?: return null)
            CachedUpdateNotes(
                channel = json.getString("channel"),
                versionName = json.getString("versionName"),
                releaseNotes = json.optString("releaseNotes"),
            ).takeIf { it.channel == channel.id && it.versionName.isNotBlank() }
        }.getOrNull()
    }
}
