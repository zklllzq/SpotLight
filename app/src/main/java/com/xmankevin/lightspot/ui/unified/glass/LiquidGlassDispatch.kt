package com.xmankevin.lightspot.ui.unified.glass
/**
 * 液态玻璃渲染模式。方案 B（Haze 毛玻璃）已移除，全局仅 [SolutionC]
 *（Kyant Backdrop 真液态玻璃）。
 */
enum class LiquidGlassRenderMode {
    SolutionC,
}

object LiquidGlassDispatch {
    /** 始终液态玻璃（方案 C）。无总开关。 */
    fun resolveMode(): LiquidGlassRenderMode = LiquidGlassRenderMode.SolutionC
}
