package com.xmankevin.lightspot.ui.unified.glass
/**
 * 统一面板 sheet：顶/底圆角形状解析（系统 display 圆角 / 窄面板直角贴底）与 sheet 液态玻璃背板。
 * 玻璃表面公开入口与浮层背板见 [UnifiedGlassSurface.kt]。
 */

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.SystemDisplayCornerRadii
import com.xmankevin.lightspot.ui.unified.chrome.unifiedOverlaySurfaceScrimAlpha
import com.xmankevin.lightspot.ui.unified.rememberSystemDisplayCornerRadii
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip

/** 统一面板 sheet 顶圆角（对齐 M3 ModalBottomSheet 默认）。 */
val UnifiedPanelSheetTopCornerRadius: Dp = 28.dp

/** 面板宽与屏宽差小于此值时视为全宽，仍应用系统底圆角。 */
val UnifiedPanelFullWidthToleranceDp: Dp = 4.dp

internal data class UnifiedPanelSheetBottomCornersDp(
    val bottomStart: Dp,
    val bottomEnd: Dp,
)

/** API 31+ 底角取系统 RoundedCorner；API 30 及以下与读数失败时为 0dp。 */
internal fun resolveUnifiedPanelSheetBottomCornerRadiusDp(
    apiLevel: Int,
    cornerRadiusPx: Int?,
    density: Float,
): Dp {
    if (apiLevel < Build.VERSION_CODES.S) return 0.dp
    val px = cornerRadiusPx ?: return 0.dp
    if (px <= 0) return 0.dp
    return (px / density).dp
}

/** 面板宽 ≥ 屏宽 − [tolerancePx] 时跟随系统底圆角；窄于屏宽时底角 0dp 直角贴底。 */
internal fun unifiedPanelSheetShouldUseSystemBottomCorners(
    panelWidthPx: Int,
    screenWidthPx: Int,
    tolerancePx: Int,
): Boolean {
    if (panelWidthPx <= 0 || screenWidthPx <= 0) return true
    return panelWidthPx + tolerancePx >= screenWidthPx
}

internal fun resolveUnifiedPanelSheetBottomCornersDp(
    apiLevel: Int,
    bottomStartRadiusPx: Int?,
    bottomEndRadiusPx: Int?,
    density: Float,
    useSystemBottomCorners: Boolean = true,
): UnifiedPanelSheetBottomCornersDp {
    if (!useSystemBottomCorners) {
        return UnifiedPanelSheetBottomCornersDp(bottomStart = 0.dp, bottomEnd = 0.dp)
    }
    return UnifiedPanelSheetBottomCornersDp(
        bottomStart = resolveUnifiedPanelSheetBottomCornerRadiusDp(apiLevel, bottomStartRadiusPx, density),
        bottomEnd = resolveUnifiedPanelSheetBottomCornerRadiusDp(apiLevel, bottomEndRadiusPx, density),
    )
}

internal fun unifiedPanelSheetShapeFromBottomCorners(
    bottomCorners: UnifiedPanelSheetBottomCornersDp,
    topCorners: SystemDisplayCornerRadii? = null,
): RoundedCornerShape = RoundedCornerShape(
    topStart = topCorners?.topStart ?: UnifiedPanelSheetTopCornerRadius,
    topEnd = topCorners?.topEnd ?: UnifiedPanelSheetTopCornerRadius,
    bottomStart = bottomCorners.bottomStart,
    bottomEnd = bottomCorners.bottomEnd,
)

/**
 * 统一面板 sheet 形变（v14810 bug7）：顶角与底角均跟随系统 display 圆角（公共组件 [rememberSystemDisplayCornerRadii]）；
 * 窄面板底角 0dp 直角贴底（产品已决）；API 30- 与读数失败回落统一兜底 24dp。
 */
@Composable
fun rememberUnifiedPanelSheetShape(
    useSystemBottomCorners: Boolean = true,
): Shape {
    val systemCorners = rememberSystemDisplayCornerRadii()
    return remember(systemCorners, useSystemBottomCorners) {
        RoundedCornerShape(
            topStart = systemCorners.topStart,
            topEnd = systemCorners.topEnd,
            bottomStart = if (useSystemBottomCorners) systemCorners.bottomStart else 0.dp,
            bottomEnd = if (useSystemBottomCorners) systemCorners.bottomEnd else 0.dp,
        )
    }
}

/** 无 WindowInsets 时的静态回退（底角 0dp）；真机面板须用 [rememberUnifiedPanelSheetShape]。 */
internal val UnifiedPanelSheetShapeFallback: Shape = unifiedPanelSheetShapeFromBottomCorners(
    UnifiedPanelSheetBottomCornersDp(bottomStart = 0.dp, bottomEnd = 0.dp),
)

/** 统一面板 sheet 背板：走统一液态玻璃管线。 */
@Composable
internal fun unifiedPanelUsesGlassChrome(): Boolean = unifiedLiquidGlassPipelineActive()

/** 统一面板 sheet 背板：走统一液态玻璃管线。 */
@Composable
internal fun UnifiedPanelGlassBackground(
    modifier: Modifier = Modifier,
    shape: Shape = UnifiedPanelSheetShapeFallback,
) {
    unifiedPanelUsesGlassChrome()
    val barColor = unifiedOverlayContainerColor()
    val overlayBackdrop = resolveIndependentOverlayBackdrop(style = LiquidGlassSolutionCStyle.Panel)
    Box(
        modifier = modifier
            .unifiedAntiAliasedClip(shape),
    ) {
        LiquidGlassBackgroundLayer(
            barColor = barColor,
            scrimAlpha = unifiedOverlaySurfaceScrimAlpha(),
            modifier = Modifier.matchParentSize(),
            useTint = false,
            shape = shape,
            backdrop = overlayBackdrop,
            preferPageContentBackdrop = true,
            style = LiquidGlassSolutionCStyle.Panel,
        )
    }
}
