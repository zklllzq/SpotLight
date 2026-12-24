package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.ui.unified.observe.registerDisplay
import com.xmankevin.lightspot.util.display.DisplayTextKind

data class OdometerDurationPart(
    val text: String,
    val isDigit: Boolean,
)

fun splitOdometerDurationParts(text: String): List<OdometerDurationPart> {
    if (text.isEmpty()) return emptyList()
    val parts = mutableListOf<OdometerDurationPart>()
    val buf = StringBuilder()
    var digitRun: Boolean? = null
    fun flush() {
        if (buf.isEmpty()) return
        val run = digitRun ?: return
        parts += OdometerDurationPart(buf.toString(), run)
        buf.clear()
    }
    text.forEach { ch ->
        if (ch == ' ') {
            flush()
            digitRun = null
            return@forEach
        }
        val isDigit = ch.isDigit()
        if (digitRun == null) {
            digitRun = isDigit
            buf.append(ch)
        } else if (digitRun == isDigit) {
            buf.append(ch)
        } else {
            flush()
            digitRun = isDigit
            buf.append(ch)
        }
    }
    flush()
    return parts
}

@Composable
fun UnifiedOdometerDurationText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val formatted = displayCopyForUi(text, DisplayTextKind.Body)
    val parts = splitOdometerDurationParts(formatted)
    // 逐位拆开画，读屏登记仍是整句，命令观察能读到完整时长。
    Row(
        modifier = modifier.registerDisplay(formatted, DisplayTextKind.Body.name),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                DisplayText(text = " ", precomputed = true, style = style, color = color)
            }
            if (part.isDigit) {
                part.text.forEach { digit ->
                    AnimatedContent(
                        targetState = digit,
                        transitionSpec = {
                            val up = targetState > initialState
                            (
                                slideInVertically(animationSpec = UnifiedOdometerDigitMotion) { if (up) it else -it } +
                                    fadeIn(UnifiedOdometerFadeMotion)
                                ) togetherWith (
                                slideOutVertically(animationSpec = UnifiedOdometerDigitMotion) { if (up) -it else it } +
                                    fadeOut(UnifiedOdometerFadeMotion)
                                )
                        },
                        label = "odometerDigit",
                    ) { shown ->
                        DisplayText(
                            text = shown.toString(),
                            precomputed = true,
                            style = style.copy(fontFamily = FontFamily.Monospace),
                            color = color,
                        )
                    }
                }
            } else {
                AnimatedContent(
                    targetState = part.text,
                    transitionSpec = {
                        fadeIn(UnifiedOdometerFadeMotion) togetherWith fadeOut(UnifiedOdometerFadeMotion)
                    },
                    label = "odometerUnit",
                ) { shown ->
                    DisplayText(text = shown, precomputed = true, style = style, color = color)
                }
            }
        }
    }
}
