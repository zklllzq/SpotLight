package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * 玻璃背板上加强选中前景对比。只改 token 混合与 icon 尺寸，不改 Menu/BottomBar glass。
 */
object GlassReadableForeground {
    const val MenuSelectionIconSizeDp = 18f

    const val OnSurfaceMix = 0.35f

    const val LockedMenuScrimFactor = 0.72f
    const val LockedBottomBarScrimFactor = 0.38f

    fun boost(token: Color, onSurface: Color): Color = lerp(token, onSurface, OnSurfaceMix)
}
