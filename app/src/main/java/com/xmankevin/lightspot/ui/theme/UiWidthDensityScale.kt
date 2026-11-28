package com.xmankevin.lightspot.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.abs

/**
 * 当前页面的 sw 缩放系数（[uiWidthDensityScale]）。由 [LightSpotTheme] 注入；
 * [ProvideUiWidthDensity] 在独立 Dialog VRI 内按平台 density 再乘一次。
 */
val LocalUiWidthDensityScale = staticCompositionLocalOf<Float?> { null }

/** 未缩放的平台 [LocalDensity]；[LightSpotTheme] 注入，供 Dialog VRI 内对照是否已缩放。 */
internal val LocalPlatformUiDensity = staticCompositionLocalOf<Density?> { null }

/**
 * 按开发者选项「最小宽度」([Configuration.smallestScreenWidthDp]) 对 Compose
 * [androidx.compose.ui.unit.Density] 做全局缩放。
 *
 * 与系统/其它应用一致：**sw 越大 → 界面越小**（同物理屏上逻辑 dp 更多）。
 * 公式：`scale = 设计 sw / 当前 sw`（窄/中屏）。
 *
 * - 设计基准 sw=360 → scale=1（窄屏地板，保持当前控件绝对视觉）
 * - sw=411 → ≈0.876（相对 360 略缩小，避免「老人机」放大）
 * - **sw > [UiWidthDensityLargeSwThresholdDp]**：不再随 sw 继续缩小，钉在
 *   [UiWidthDensityLargeSwFrozenScale]（A≈0.876 与 B=1.0 的中点 ≈0.938）
 * - 更低 sw 不超过 [UiWidthDensityScaleMax]；中屏 raw 不低于 [UiWidthDensityScaleMin]
 */
const val UiWidthDensityDesignSwDp: Float = 360f
/** 方案 A 参考手机 sw；大屏冻结 scale 取 A 与 B 中点时用。 */
const val UiWidthDensityPhoneReferenceSwDp: Float = 411f
/** 超过此 sw 时冻结为 [UiWidthDensityLargeSwFrozenScale]。 */
const val UiWidthDensityLargeSwThresholdDp: Int = 600
const val UiWidthDensityScaleMin: Float = 0.75f
const val UiWidthDensityScaleMax: Float = 1.0f
/**
 * 大屏冻结 scale：A（360/411）与 B（[UiWidthDensityScaleMax]）算术中点。
 */
val UiWidthDensityLargeSwFrozenScale: Float =
    (UiWidthDensityDesignSwDp / UiWidthDensityPhoneReferenceSwDp + UiWidthDensityScaleMax) / 2f

/**
 * @param smallestScreenWidthDp [Configuration.smallestScreenWidthDp]；≤0 时回退 1。
 */
fun uiWidthDensityScale(smallestScreenWidthDp: Int): Float {
    if (smallestScreenWidthDp <= 0) return 1f
    if (smallestScreenWidthDp > UiWidthDensityLargeSwThresholdDp) {
        return UiWidthDensityLargeSwFrozenScale
    }
    val raw = UiWidthDensityDesignSwDp / smallestScreenWidthDp.toFloat()
    return raw.coerceIn(UiWidthDensityScaleMin, UiWidthDensityScaleMax)
}

internal fun scaledUiWidthDensity(base: Density, uiScale: Float): Density =
    Density(
        density = base.density * uiScale,
        fontScale = base.fontScale,
    )

internal fun densityMatchesScale(current: Density, platform: Density, uiScale: Float): Boolean {
    if (abs(uiScale - 1f) < 1e-4f) return true
    val expected = platform.density * uiScale
    return abs(current.density - expected) < 1e-4f
}

/**
 * 注入 sw 缩放后的 [LocalDensity]。
 *
 * - [LightSpotTheme] 根：写入 [LocalUiWidthDensityScale] 并缩放 density。
 * - [UnifiedPanel] / [UnifiedDialogOverlayLayer] 等独立 Dialog window：VRI 回落系统 density，
 *   须再包一层；若当前 density 已是 `platform * uiScale` 则 no-op。
 */
@Composable
fun ProvideUiWidthDensity(content: @Composable () -> Unit) {
    val uiScale = LocalUiWidthDensityScale.current
        ?: uiWidthDensityScale(LocalConfiguration.current.smallestScreenWidthDp)
    val currentDensity = LocalDensity.current
    val platformDensity = LocalPlatformUiDensity.current ?: currentDensity
    if (densityMatchesScale(currentDensity, platformDensity, uiScale)) {
        content()
        return
    }
    val scaledDensity = remember(platformDensity.density, platformDensity.fontScale, uiScale) {
        scaledUiWidthDensity(platformDensity, uiScale)
    }
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        content()
    }
}
