package com.xmankevin.lightspot.ui.unified.display

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.ui.unified.observe.registerDisplay
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayCopyHighlight

/**
 * 带可选搜索关键词高亮的展示层 Text（Feed 标题/摘要等）。
 * 文案须先经 Gateway 格式化；[precomputed]=true 时跳过二次格式化。
 */
@Composable
fun DisplayAnnotatedText(
    text: String,
    modifier: Modifier = Modifier,
    kind: DisplayTextKind = DisplayTextKind.Body,
    precomputed: Boolean = false,
    highlightKeyword: String? = null,
    highlightColor: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val display = remember(text, kind, precomputed) {
        when {
            precomputed || kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code -> text
            else -> DisplayCopyGateway.formatForDisplay(text, kind)
        }
    }
    val kw = highlightKeyword?.takeIf { it.isNotBlank() }
    val annotated: AnnotatedString = remember(display, kw, highlightColor) {
        if (kw == null || highlightColor == Color.Unspecified) {
            AnnotatedString(display)
        } else {
            DisplayCopyHighlight.annotatedWithKeyword(display, kw, highlightColor)
        }
    }
    Text(
        text = annotated,
        modifier = modifier.registerDisplay(display, kind.name),
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * 已经按段格式化好的展示文案，可带行内图标（组标题旁的篇数、跳转箭头）。
 * 调用方须先经 [DisplayCopyGateway] / [displayCopyForUi] 格式化各段，本重载不再二次格式化。
 */
@Composable
fun DisplayAnnotatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text = text,
        modifier = modifier.registerDisplay(text.text, "annotated"),
        inlineContent = inlineContent,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
    )
}
