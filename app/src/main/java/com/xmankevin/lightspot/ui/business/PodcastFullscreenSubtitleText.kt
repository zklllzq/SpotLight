package com.xmankevin.lightspot.ui.business

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.display.DisplayAnnotatedText
import com.xmankevin.lightspot.util.display.DisplayTextKind

@Composable
fun PodcastFullscreenSubtitleText(
    text: String,
    isCurrent: Boolean,
    color: Color,
    style: TextStyle,
    charEndTimesMs: List<Long>?,
    positionInLineMs: Long,
    modifier: Modifier = Modifier,
) {
    val spoken = if (isCurrent) podcastSpokenCharCount(charEndTimesMs, positionInLineMs) else null
    if (spoken == null || spoken <= 0 || spoken >= text.length) {
        DisplayText(
            text = text,
            kind = DisplayTextKind.Body,
            precomputed = true,
            style = style,
            color = if (spoken != null && spoken >= text.length) MaterialTheme.colorScheme.primary else color,
            modifier = modifier,
            textAlign = TextAlign.Start,
        )
        return
    }
    val theme = MaterialTheme.colorScheme.primary
    val annotated = AnnotatedString.Builder().apply {
        withStyle(SpanStyle(color = theme)) { append(text.take(spoken)) }
        withStyle(SpanStyle(color = color)) { append(text.drop(spoken)) }
    }.toAnnotatedString()
    DisplayAnnotatedText(
        text = annotated,
        modifier = modifier,
        style = style,
        maxLines = Int.MAX_VALUE,
    )
}
