package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.SolutionCMaterialBackdrop
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClipAndBorder
/** AI 摘要卡 / AI 分流卡渐变底上的 [UnifiedCircleButton] / [UnifiedCapsuleButton] 配色。 */
@Stable
data class GradientCardButtonChrome(
    val containerColor: Color?,
    val borderColor: Color?,
    val iconTint: Color,
    val textColor: Color,
    val useShadow: Boolean,
)

val GradientCardGlassBorder = Color.White.copy(alpha = 0.4f)

/** 渐变卡 frosted 轻 scrim（仅 blur + 低 alpha 白罩，须透出 primary→tertiary 渐变）。 */
@Composable
internal fun gradientCardFrostedScrimAlpha(): Float =
    if (isSystemInDarkTheme()) 0.18f else 0.22f

/** 未选 frosted 材质填色 alpha：禁止不透明白，只给 lens 一点白。 */
internal const val GradientCardFrostedMaterialFillAlpha = 0.08f

/**
 * 渐变摘要/分流卡按钮 chrome：与 [UnifiedTag] 未选 frosted 标签同链（白罩 + blur），禁止 solid 实色。
 */
@Composable
fun rememberGradientCardButtonChrome(
    iconTint: Color? = null,
    textColor: Color? = null,
    useShadow: Boolean = false,
): GradientCardButtonChrome {
    unifiedLiquidGlassPipelineActive()
    val onTag = Color.White
    return GradientCardButtonChrome(
        containerColor = null,
        borderColor = null,
        iconTint = iconTint ?: onTag,
        textColor = textColor ?: onTag,
        useShadow = useShadow,
    )
}

/**
 * 渐变卡内 frosted 底：方案 C 材质（lens/blur/色散），不采卡片/页源。
 */
@Composable
internal fun GradientCardChromeFrostedBackground(
    shape: Shape,
    modifier: Modifier = Modifier,
    borderColor: Color = GradientCardGlassBorder,
    borderWidth: Dp = 1.dp,
    /** 玻璃底色：未选中用白罩透渐变；选中用 primary 保留识别度。 */
    barColor: Color = Color.White,
    /** scrim 透明度：选中态传更高值使 primary 更实。 */
    scrimAlpha: Float = gradientCardFrostedScrimAlpha(),
) {
    unifiedLiquidGlassPipelineActive()
    val lightVeil = scrimAlpha <= NestedSkipGlassStrongThemeScrimAlpha
    val materialColor = if (lightVeil) {
        barColor.copy(alpha = GradientCardFrostedMaterialFillAlpha)
    } else {
        barColor
    }
    val material = remember(materialColor) { SolutionCMaterialBackdrop(materialColor) }
    Box(
        modifier = modifier
            .unifiedAntiAliasedClipAndBorder(shape, borderWidth, borderColor),
    ) {
        LiquidGlassBackgroundLayer(
            barColor = barColor,
            modifier = Modifier.matchParentSize(),
            scrimAlpha = scrimAlpha,
            useTint = false,
            shape = shape,
            backdrop = material,
            preferTopBarBackdrop = false,
            allowInsidePageSource = true,
            style = LiquidGlassSolutionCStyle.CompactChrome,
        )
        Box(
            Modifier
                .matchParentSize()
                .background(barColor.copy(alpha = scrimAlpha), shape),
        )
    }
}

/**
 * 渐变卡内输入框 / 关键词栏底：与卡片上 frosted 按钮同一方案 C 材质链。
 */
@Composable
internal fun GradientCardGlassFieldBackground(
    shape: Shape,
    modifier: Modifier = Modifier,
    borderColor: Color = GradientCardGlassBorder,
    borderWidth: Dp = 1.dp,
) {
    GradientCardChromeFrostedBackground(
        shape = shape,
        modifier = modifier,
        borderColor = borderColor,
        borderWidth = borderWidth,
    )
}
