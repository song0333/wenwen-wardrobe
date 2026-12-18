package com.wenwen.wardrobe.ui.size

import android.content.Context
import com.wenwen.wardrobe.ui.flowedit.BodyInfo

/**
 * 身体信息本机存储（Issue #126 线C）。只存本机，不上传。
 * 键名定死在这里供 11 尺码页与 20 编辑页共用（20 宿主接线归线A，
 * 当前仅 11 读写）：
 * 页面不直接碰 SharedPreferences，宿主读一次注入、变更回调落盘。
 */
interface BodyInfoStore {
    fun load(): BodyInfo
    fun save(bodyInfo: BodyInfo)
}

class SharedPrefsBodyInfoStore(context: Context) : BodyInfoStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): BodyInfo = BodyInfo(
        heightCm = prefs.getInt(KEY_HEIGHT_CM, ABSENT).takeIf { it != ABSENT },
        weightKg = prefs.getInt(KEY_WEIGHT_KG, ABSENT).takeIf { it != ABSENT },
    )

    override fun save(bodyInfo: BodyInfo) {
        val editor = prefs.edit()
        if (bodyInfo.heightCm == null) {
            editor.remove(KEY_HEIGHT_CM)
        } else {
            editor.putInt(KEY_HEIGHT_CM, bodyInfo.heightCm)
        }
        if (bodyInfo.weightKg == null) {
            editor.remove(KEY_WEIGHT_KG)
        } else {
            editor.putInt(KEY_WEIGHT_KG, bodyInfo.weightKg)
        }
        editor.apply()
    }

    companion object {
        const val PREFS_NAME = "body-info"
        const val KEY_HEIGHT_CM = "height-cm"
        const val KEY_WEIGHT_KG = "weight-kg"
        private const val ABSENT = -1
    }
}
