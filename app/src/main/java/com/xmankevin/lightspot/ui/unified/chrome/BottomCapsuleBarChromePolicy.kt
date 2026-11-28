package com.xmankevin.lightspot.ui.unified.chrome

import com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandMode
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
/**
 * 底栏胶囊两套 chrome 的唯一入口。编辑栏即便误传 [BottomCapsuleIslandMode.PressOnly]
 * 也不得出 Catalog 岛。
 *
 * | 液态玻璃 | 岛模式 | 隐藏染色行 | 岛 | 外条按压 chrome | 外条缘光 |
 * |---|---|---|---|---|---|
 * | B / 关 | 任意 | 任意 | 无 | 整板光晕+形变（Main） | 开 |
 * | C | None / PressOnly | 任意 | 无 | 整板光晕+形变（Main） | 开 |
 * | C | Persistent | 无 | 无 | 整板光晕+形变（Main） | 开 |
 * | C | Persistent | 有 | Catalog 滑块 | 禁整板按压/光晕（形变在岛上，不进迷你播放器） | 开（与无选中背板一致） |
 */
data class BottomCapsuleBarChromePolicy(
    val showCatalogIsland: Boolean,
    val suppressPanelPressChrome: Boolean,
    val keepPanelEdgeLighting: Boolean,
)

fun resolveBottomCapsuleBarChromePolicy(
    liquidMode: LiquidGlassRenderMode,
    islandMode: BottomCapsuleIslandMode,
    hasHiddenTint: Boolean,
): BottomCapsuleBarChromePolicy {
    val showCatalogIsland =
        liquidMode == LiquidGlassRenderMode.SolutionC &&
            islandMode == BottomCapsuleIslandMode.Persistent &&
            hasHiddenTint
    return BottomCapsuleBarChromePolicy(
        showCatalogIsland = showCatalogIsland,
        suppressPanelPressChrome = showCatalogIsland,
        keepPanelEdgeLighting = true,
    )
}
