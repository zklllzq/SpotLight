package com.xmankevin.lightspot.util.display

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** Feed 搜索关键词高亮（在 Gateway 格式化后的文本上应用）。 */
object DisplayCopyHighlight {

    fun annotatedWithKeyword(
        text: String,
        keyword: String,
        highlightColor: Color,
    ): AnnotatedString {
        if (keyword.isBlank()) return AnnotatedString(text)
        val needle = keyword.trim()
        if (needle.isBlank()) return AnnotatedString(text)
        val lower = text.lowercase()
        val k = needle.lowercase()
        return buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val idx = lower.indexOf(k, i)
                if (idx < 0) {
                    append(text.substring(i))
                    break
                }
                if (idx > i) append(text.substring(i, idx))
                withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                    append(text.substring(idx, idx + needle.length))
                }
                i = idx + needle.length
            }
        }
    }
}
