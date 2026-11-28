package com.xmankevin.lightspot.ui.unified
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextLayoutResult
import com.xmankevin.lightspot.ui.unified.observe.registerDisplay
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
@Composable
fun DisplayText(
    text: String,
    modifier: Modifier = Modifier,
    kind: DisplayTextKind = DisplayTextKind.Body,
    precomputed: Boolean = false,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val display = remember(text, kind, precomputed) {
        when {
            precomputed || kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code -> text
            else -> DisplayCopyGateway.formatForDisplay(text, kind)
        }
    }
    val resolvedStyle = if (fontWeight != null || textAlign != null) {
        style.copy(
            fontWeight = fontWeight ?: style.fontWeight,
            textAlign = textAlign ?: style.textAlign,
        )
    } else {
        style
    }
    Text(
        text = display,
        modifier = modifier.registerDisplay(display, kind.name),
        style = resolvedStyle,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout ?: {},
    )
}
