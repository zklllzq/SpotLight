package com.xmankevin.lightspot.ui.unified
import androidx.compose.ui.unit.Dp

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.UnifiedOverlayBackdropBlurRadius
/** 统一面板拉起时，背景模糊的最大半径（deprecated alias；见 [UnifiedOverlayBackdropBlurRadius]）。 */
val UnifiedPanelMaxBackgroundBlurRadius: Dp = UnifiedOverlayBackdropBlurRadius

/** 统一面板拉起时，背景暗色遮罩的最大透明度规范（按面板展开比例线性插值；与 [UnifiedOverlayBackdropScrimAlpha] 同源）。 */
const val UnifiedPanelMaxScrimAlpha: Float = UnifiedOverlayBackdropScrimAlpha

/**
 * 统一面板暗色遮罩：按展开比例线性插值到最大透明度。
 * 拉起从 0 渐出，收起渐回 0。禁止慢启动曲线把前半段压没、中段再闪出来。
 */
fun unifiedPanelScrimAlpha(panelDisplayFraction: Float): Float {
    val clamped = panelDisplayFraction.coerceIn(0f, 1f)
    return (clamped * UnifiedPanelMaxScrimAlpha).coerceIn(0f, UnifiedPanelMaxScrimAlpha)
}

/**
 * 面板沉到已有背后糊之下的模糊半径（px）。
 * 进度与弹窗卡片进出同一条（0 清晰在遮罩上，1 与页内 [UnifiedOverlayBackdropBlurRadius] 对齐）。
 */
fun panelUnderBackdropBlurRadiusPx(progress: Float, density: Float): Float {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0f || density <= 0f) return 0f
    return clamped * UnifiedOverlayBackdropBlurRadius.value * density
}

/**
 * 面板沉到已有暗色遮罩之下时，对面板像素的 RGB 缩放。
 * 不透明像素上等价于叠一层 alpha = progress × [UnifiedOverlayBackdropScrimAlpha] 的黑遮罩；
 * 不改 alpha，避免把面板窗口的透明区再压暗一层。
 */
fun panelUnderBackdropDarkenScale(progress: Float): Float {
    val clamped = progress.coerceIn(0f, 1f)
    return (1f - clamped * UnifiedOverlayBackdropScrimAlpha).coerceIn(0f, 1f)
}
