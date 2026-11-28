package com.xmankevin.lightspot.ui.article

import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.data.article.RectPx

/** Compose [IntRect] ↔ data 层 [RectPx]（全屏画廊锚点 / 会话边界）。 */
fun IntRect.toRectPx(): RectPx = RectPx(left, top, right, bottom)

fun RectPx.toIntRect(): IntRect = IntRect(left, top, right, bottom)
