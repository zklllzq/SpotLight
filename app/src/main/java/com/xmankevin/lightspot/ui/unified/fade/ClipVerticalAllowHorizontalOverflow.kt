package com.xmankevin.lightspot.ui.unified.fade
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect

/**
 * 只裁上下，左右仍可画出宿主。
 *
 * 首页 LazyColumn / 摘要 Pager 横滑穿 Rail 需要水平溢出；
 * 垂直不裁时，预取的摘要或邻页高卡会画进列表视野里闪一下。
 * [verticalOverflowPx]：上下各放宽的量，给子项阴影留出绘制余地；默认 0 即严格按宿主高度裁。
 */
fun Modifier.clipVerticalAllowHorizontalOverflow(
    horizontalOverflowPx: Float = ClipVerticalAllowHorizontalOverflowPx,
    verticalOverflowPx: Float = 0f,
): Modifier = drawWithContent {
    val overflow = horizontalOverflowPx.coerceAtLeast(0f)
    val vertical = verticalOverflowPx.coerceAtLeast(0f)
    clipRect(
        left = -overflow,
        top = -vertical,
        right = size.width + overflow,
        bottom = size.height + vertical,
    ) {
        this@drawWithContent.drawContent()
    }
}

const val ClipVerticalAllowHorizontalOverflowPx = 4096f
