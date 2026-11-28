package com.xmankevin.lightspot.data.llm.inference
import java.util.Locale
import kotlin.math.roundToLong

/** UI 毫秒展示专用 formatter（≥1000ms 换算为秒，两位小数）。 */
object InferenceDurationFormat {

    fun formatMsLabel(ms: Long): String {
        if (ms < 1000L) return "${ms}ms"
        val seconds = ms / 1000.0
        return String.format(Locale.US, "%.2fs", seconds)
    }

    fun formatMsLabelFromText(valueText: String): String? {
        val ms = valueText.trim().toLongOrNull() ?: return null
        return formatMsLabel(ms)
    }
}
