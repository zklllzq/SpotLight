/*
 * Copyright 2024 Kyant
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Ported from Kyant AndroidLiquidGlass catalog (kmp) LiquidToggle / LiquidSlider /
 * LiquidBottomTabs drawBackdrop recipes. Bottom-bar InteractiveHighlight **draw**
 * is ported separately as [catalogLiquidBottomBarInteractiveHighlight]（仅方案 C 有选中岛外条）。
 * Button press MUST NOT use Catalog InteractiveHighlight（keep unified chrome）.
 */
package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

import com.xmankevin.lightspot.ui.unified.DampedDragAnimation
internal val CatalogLiquidCapsuleShape: Shape = RoundedCornerShape(percent = 50)

/** 底栏岛按下相对静止高度：Catalog LiquidBottomTabs `78/56`。 */
internal const val CatalogBottomIslandPressedScale = 78f / 56f

/** 选中岛静止态光描边透明度；按下再抬到 1。禁止静止透明导致只剩外条上下光透进岛内。 */
internal const val CatalogBottomIslandIdleHighlightAlpha = 0.72f

/**
 * 岛周缘细描边宽度（SDF 法向）。
 * 禁止 Kyant Highlight stroke；禁止靠关外条缘光 / 岛高贴满 / 挖上下亮缝取巧。
 */
internal val CatalogBottomIslandRimWidth: Dp = 0.5.dp

/** 对齐 HighlightStyle.Plain 默认色 alpha。 */
internal const val CatalogBottomIslandRimColorAlpha = 0.38f

/**
 * 胶囊 SDF 周缘带：法向宽度恒定，AA 用固定 px（与边朝向无关），避免 Path 填充在长边显粗。
 */
internal const val CatalogBottomIslandRimAgsl = """
uniform float2 size;
layout(color) uniform half4 color;
uniform float rimWidth;
uniform float aaPx;

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float cr = min(halfSize.x, halfSize.y);
    float2 p = coord - halfSize;
    float2 b = halfSize - float2(cr);
    float2 q = abs(p) - b;
    float sdf = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cr;
    float inward = -sdf;
    float aa = max(aaPx, 0.5);
    float band = rimWidth;
    float outerGate = smoothstep(-aa, aa, inward);
    float innerGate = 1.0 - smoothstep(band - aa, band + aa, inward);
    float cover = outerGate * innerGate;
    return color * cover;
}
"""

/**
 * 岛周缘匀宽描边。API33+ 走 SDF；禁止改外条缘光策略 / 岛高度来「消长边粗」。
 */
internal fun Modifier.catalogBottomIslandUniformRim(alpha: () -> Float): Modifier {
    return if (isRuntimeShaderSupported()) {
        composed {
            val shader = remember { RuntimeShader(CatalogBottomIslandRimAgsl) }
            Modifier.drawWithContent {
                drawContent()
                val a = alpha().coerceIn(0f, 1f)
                if (a <= 0.001f || size.minDimension <= 1f) return@drawWithContent
                val rim = CatalogBottomIslandRimWidth.toPx().coerceAtLeast(0.5f)
                if (size.minDimension <= rim * 2f) return@drawWithContent
                shader.setFloatUniform("size", size.width, size.height)
                shader.setColorUniform(
                    "color",
                    Color.White.copy(alpha = CatalogBottomIslandRimColorAlpha * a),
                )
                shader.setFloatUniform("rimWidth", rim)
                // 固定 AA，禁止依赖边朝向的覆盖率差导致长边更粗
                shader.setFloatUniform("aaPx", 0.6f)
                drawRect(
                    brush = ShaderBrush(shader.asComposeShader()),
                    blendMode = BlendMode.Plus,
                )
            }
        }
    } else {
        Modifier.drawWithContent {
            drawContent()
            drawCatalogBottomIslandUniformRimFallback(alpha = alpha())
        }
    }
}

/** 无 RuntimeShader 时的弱回落：中线 Stroke，SrcOver（避免 Plus 在长边叠亮）。 */
internal fun DrawScope.drawCatalogBottomIslandUniformRimFallback(alpha: Float) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.001f) return
    val rim = CatalogBottomIslandRimWidth.toPx().coerceAtLeast(0.5f)
    if (size.minDimension <= rim * 2f) return
    val inset = rim * 0.5f
    val cr = (size.minDimension / 2f - inset).coerceAtLeast(0f)
    drawRoundRect(
        color = Color.White.copy(alpha = CatalogBottomIslandRimColorAlpha * a),
        topLeft = Offset(inset, inset),
        size = Size(size.width - rim, size.height - rim),
        cornerRadius = CornerRadius(cr),
        style = Stroke(width = rim),
        blendMode = BlendMode.SrcOver,
    )
}

internal data class CatalogBottomIslandVisualScale(
    val scaleX: Float,
    val scaleY: Float,
)

/** 与 [catalogLiquidBottomIsland] `layerBlock` 同一套按压+速度形变，供缘光挖孔对齐可见岛。 */
internal fun catalogBottomIslandVisualScale(
    animation: DampedDragAnimation,
): CatalogBottomIslandVisualScale {
    val velocity = animation.velocity / 10f
    val scaleX = animation.scaleX / (1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f))
    val scaleY = animation.scaleY * (1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f))
    return CatalogBottomIslandVisualScale(scaleX = scaleX, scaleY = scaleY)
}

@Composable
internal fun catalogLiquidContainerColor(): Color {
    return if (!isSystemInDarkTheme()) {
        Color(0xFFFAFAFA).copy(alpha = 0.4f)
    } else {
        Color(0xFF121212).copy(alpha = 0.4f)
    }
}

@Composable
internal fun catalogLiquidTrackIdleColor(): Color {
    return if (!isSystemInDarkTheme()) {
        Color(0xFF787878).copy(alpha = 0.2f)
    } else {
        Color(0xFF787880).copy(alpha = 0.36f)
    }
}

@Composable
internal fun rememberCatalogScaledBackdrop(
    backdrop: Backdrop,
    animation: DampedDragAnimation,
    restScaleX: Float,
    pressedScaleX: Float,
    restScaleY: Float,
    pressedScaleY: Float,
): Backdrop {
    return remember(backdrop, animation, restScaleX, pressedScaleX, restScaleY, pressedScaleY) {
        object : Backdrop {
            override val isCoordinatesDependent: Boolean
                get() = backdrop.isCoordinatesDependent

            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                val progress = animation.pressProgress
                val scaleX = lerp(restScaleX, pressedScaleX, progress)
                val scaleY = lerp(restScaleY, pressedScaleY, progress)
                scale(scaleX, scaleY) {
                    with(backdrop) { drawBackdrop(density, coordinates, layerBlock) }
                }
            }
        }
    }
}

internal fun Modifier.catalogLiquidToggleThumb(
    backdrop: Backdrop,
    animation: DampedDragAnimation,
    shape: Shape = CatalogLiquidCapsuleShape,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        val progress = animation.pressProgress
        blur(8f.dp.toPx() * (1f - progress))
        lens(
            5f.dp.toPx() * progress,
            10f.dp.toPx() * progress,
            chromaticAberration = true,
        )
    },
    highlight = {
        val progress = animation.pressProgress
        Highlight.Ambient.copy(
            width = Highlight.Ambient.width / 1.5f,
            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
            alpha = progress,
        )
    },
    shadow = {
        Shadow(radius = 4f.dp, color = Color.Black.copy(alpha = 0.05f))
    },
    innerShadow = {
        val progress = animation.pressProgress
        InnerShadow(radius = 4f.dp * progress, alpha = progress)
    },
    layerBlock = {
        scaleX = animation.scaleX
        scaleY = animation.scaleY
        val velocity = animation.velocity / 50f
        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
    },
    onDrawSurface = {
        val progress = animation.pressProgress
        drawRect(Color.White.copy(alpha = 1f - progress))
    },
)

internal fun Modifier.catalogLiquidSliderThumb(
    backdrop: Backdrop,
    animation: DampedDragAnimation,
    shape: Shape = CatalogLiquidCapsuleShape,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        val progress = animation.pressProgress
        blur(8f.dp.toPx() * (1f - progress))
        lens(
            10f.dp.toPx() * progress,
            14f.dp.toPx() * progress,
            chromaticAberration = true,
        )
    },
    highlight = {
        val progress = animation.pressProgress
        Highlight.Ambient.copy(
            width = Highlight.Ambient.width / 1.5f,
            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
            alpha = progress,
        )
    },
    shadow = {
        Shadow(radius = 4f.dp, color = Color.Black.copy(alpha = 0.05f))
    },
    innerShadow = {
        val progress = animation.pressProgress
        InnerShadow(radius = 4f.dp * progress, alpha = progress)
    },
    layerBlock = {
        scaleX = animation.scaleX
        scaleY = animation.scaleY
        val velocity = animation.velocity / 10f
        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
    },
    onDrawSurface = {
        val progress = animation.pressProgress
        drawRect(Color.White.copy(alpha = 1f - progress))
    },
)

internal fun Modifier.catalogLiquidBottomTabsHiddenLayer(
    backdrop: Backdrop,
    @Suppress("UNUSED_PARAMETER") animation: DampedDragAnimation,
    shape: Shape,
    containerColor: Color,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(8f.dp.toPx())
        // 按下描边与透镜只画在可见岛上。隐藏行若跟手再描边，
        // Combined 会把 56dp 胶囊上下沿采进滑块，表现为外条背板多一条虚边。
    },
    onDrawSurface = { drawRect(containerColor) },
)

internal fun Modifier.catalogLiquidBottomIsland(
    backdrop: Backdrop,
    animation: DampedDragAnimation,
    shape: Shape,
    lightTheme: Boolean,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        val progress = animation.pressProgress
        lens(
            10f.dp.toPx() * progress,
            14f.dp.toPx() * progress,
            chromaticAberration = true,
        )
    },
    // 禁止 Kyant Highlight stroke（横边显粗）；匀宽描边见 catalogBottomIslandUniformRim。
    highlight = { null },
    shadow = {
        val progress = animation.pressProgress
        Shadow(alpha = progress)
    },
    innerShadow = {
        val progress = animation.pressProgress
        InnerShadow(radius = 8f.dp * progress, alpha = progress)
    },
    layerBlock = {
        val visual = catalogBottomIslandVisualScale(animation)
        scaleX = visual.scaleX
        scaleY = visual.scaleY
    },
    onDrawSurface = {
        val progress = animation.pressProgress
        drawRect(
            if (lightTheme) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f),
            alpha = 1f - progress,
        )
        drawRect(Color.Black.copy(alpha = 0.03f * progress))
    },
).catalogBottomIslandUniformRim {
    lerp(CatalogBottomIslandIdleHighlightAlpha, 1f, animation.pressProgress)
}
