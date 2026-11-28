package com.xmankevin.lightspot.ui.unified.glass
/**
 * 独立 VRI（Dialog / Panel）背板 blur 后端。
 *
 * **ANR 回归铁律（写死，禁止再破）**：
 * 1. 液态玻璃背板 blur **禁止** Haze，只允许 [Backdrop]；无 Backdrop 时 [TintOnly]。
 * 2. 有页 Backdrop 时禁止改成纯 tint 冒充有 blur（禁止为 ANR 去掉 Backdrop）。
 * 3. 不得把「关掉 blur / tint-only」当成修复。
 */
internal enum class IndependentOverlayBlurBackend {
    /** Kyant Backdrop 液态玻璃 */
    Backdrop,
    /** 无可用采样源时的半透明 tint（非「去掉 blur 顶 ANR」） */
    TintOnly,
}

/**
 * 解析独立浮层背板应走的 blur 后端（纯函数，供生产 + 单测死断言）。
 *
 * @param pageOrExplicitBackdrop 已解析到页/显式 Backdrop
 */
internal fun resolveIndependentOverlayBlurBackend(
    pageOrExplicitBackdrop: Boolean,
): IndependentOverlayBlurBackend =
    if (pageOrExplicitBackdrop) {
        IndependentOverlayBlurBackend.Backdrop
    } else {
        IndependentOverlayBlurBackend.TintOnly
    }

/**
 * 传给绘制层的 Backdrop；无源时为 null（绘制层走 tint）。
 */
internal fun resolveOverlayGlassBackdropInput(resolvedBackdrop: Any?): Any? = resolvedBackdrop

/**
 * 运行时死断言：分派结果不得违反液态玻璃铁律。
 * 违反即 crash（比静默「去掉 Backdrop 顶 ANR」更好暴露回归）。
 */
internal fun checkIndependentOverlayBlurBackendLegal(
    backend: IndependentOverlayBlurBackend,
    pageOrExplicitBackdrop: Boolean,
) {
    if (pageOrExplicitBackdrop) {
        check(backend == IndependentOverlayBlurBackend.Backdrop) {
            "ANR回归铁律：有 Backdrop 时必须 Backdrop，不得 TintOnly（backend=$backend）"
        }
    }
}

/**
 * 纵滑渐隐：禁止选用 Haze 后端（仅 Backdrop / 无则跳过）。
 */
internal fun checkFadeMustNotUseHazeBackend(fadeUsesHazeEffect: Boolean) {
    check(!fadeUsesHazeEffect) {
        "ANR回归铁律：液态玻璃纵滑渐隐 blur 禁止 hazeEffect"
    }
}
