package com.xmankevin.lightspot.data.article

/**
 * 像素矩形（窗口坐标），data 层替代 `androidx.compose.ui.unit.IntRect`。
 * ui 侧经 `ui/article/RectPxCompose.kt` 的 `toIntRect()` / `toRectPx()` 互转。
 */
data class RectPx(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    companion object {
        val Zero = RectPx(0, 0, 0, 0)
    }
}
