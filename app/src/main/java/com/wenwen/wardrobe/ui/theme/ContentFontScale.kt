package com.wenwen.wardrobe.ui.theme

import android.content.Context
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified
import kotlin.math.roundToInt

/** fluxdo 式内容字体缩放（Issue #122）：80%–140%，5% 步进，默认 100%。 */
object ContentFontScale {
    const val MIN_PERCENT = 80
    const val MAX_PERCENT = 140
    const val STEP_PERCENT = 5
    const val DEFAULT_PERCENT = 100

    fun normalizePercent(value: Int): Int {
        val clamped = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
        val steps = ((clamped - MIN_PERCENT).toFloat() / STEP_PERCENT).roundToInt()
        return MIN_PERCENT + steps * STEP_PERCENT
    }

    fun normalizePercent(value: Float): Int = normalizePercent(value.roundToInt())

    fun toScale(percent: Int): Float = normalizePercent(percent) / 100f
}

/**
 * 只缩放内容文字（单品名、标签、AI 理由、说明）：字号与已写明的行高同乘倍率。
 * 界面小字（底栏、按钮、角标、设置行）不调用本扩展，保持设计默认（fluxdo 口径）。
 * 内容正文基准 body 15sp、说明 caption 13sp，默认 100% 与设计令牌一致。
 */
fun TextStyle.scaledContent(scale: Float): TextStyle {
    if (scale == 1f) return this
    return copy(
        fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    )
}

object ContentFontScalePrefs {
    private const val PREFS = "settings-ui"
    private const val KEY = "content-font-scale-percent"

    fun load(context: Context): Int = ContentFontScale.normalizePercent(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY, ContentFontScale.DEFAULT_PERCENT),
    )

    fun save(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY, ContentFontScale.normalizePercent(percent)).apply()
    }
}
