/*
 * Copyright 2024 Kyant
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported from Kyant AndroidLiquidGlass catalog LiquidBottomTabs
 * InteractiveHighlight **draw** recipe only. Applied to Solution C bottom
 * capsule outer bar so the sliding island casts a soft halo onto the bar.
 * Must NOT replace UnifiedCapsuleButton / UnifiedCircleButton press chrome.
 */
package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.util.fastCoerceIn
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.max
import kotlin.math.min

/**
 * Catalog LiquidBottomTabs 外条 InteractiveHighlight（岛心径向）透明度。
 * Demo 毛玻璃更透；叠在我们更实的 BottomBar 霜上略抬。
 * **禁止**再对整条外条做均匀 Plus fill（拖岛会整根点亮）。
 */
internal const val CatalogBottomBarHighlightShaderAlpha = 0.42f
internal const val CatalogBottomBarHighlightFallbackAlpha = 0.40f

/** 胶囊外缘柔光外扩（相对岛圆角半径的倍率）。 */
internal const val CatalogBottomBarHighlightFeatherFactor = 0.42f

/** 横端（圆帽）略宽、竖向（平边）略窄，避免 64dp 裁切后只剩竖向亮带。 */
internal const val CatalogBottomBarHighlightFeatherStretchX = 1.38f
internal const val CatalogBottomBarHighlightFeatherStretchY = 0.52f

private const val CatalogBottomBarHighlightCapsuleSdfAgsl = """
uniform float2 size;
layout(color) uniform half4 color;
uniform float2 position;
uniform float2 halfExtents;
uniform float cornerRadius;
uniform float feather;
uniform float featherStretchX;
uniform float featherStretchY;

float roundedBoxSdf(float2 p, float2 halfSize, float r) {
    r = min(r, min(halfSize.x, halfSize.y));
    float2 d = abs(p) - halfSize + float2(r);
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}

float barSdf(float2 coord) {
    float2 barHalf = size * 0.5;
    float2 p = coord - barHalf;
    return roundedBoxSdf(p, barHalf, barHalf.y);
}

half4 main(float2 coord) {
    float2 p = coord - position;
    float islandSdf = roundedBoxSdf(p, halfExtents, cornerRadius);

    float eps = 1.0;
    float dx = roundedBoxSdf(p + float2(eps, 0.0), halfExtents, cornerRadius) -
               roundedBoxSdf(p - float2(eps, 0.0), halfExtents, cornerRadius);
    float dy = roundedBoxSdf(p + float2(0.0, eps), halfExtents, cornerRadius) -
               roundedBoxSdf(p - float2(0.0, eps), halfExtents, cornerRadius);
    float2 grad = float2(dx, dy);
    float gradLen = length(grad);
    float2 n = (gradLen > 0.0001) ? (grad / gradLen) : float2(0.0, 1.0);
    float fEff = feather * (abs(n.x) * featherStretchX + abs(n.y) * featherStretchY);

    float outside = max(islandSdf, 0.0);
    float outer = smoothstep(fEff, 0.0, outside);

    float insideBar = 1.0 - smoothstep(-1.0, 0.0, barSdf(coord));
    float intensity = outer * insideBar;
    return color * intensity;
}
"""

/**
 * Catalog LiquidBottomTabs：外条上的 InteractiveHighlight（跟滑块中心的**局部**胶囊柔光）。
 * [pressProgress] 来自岛 [DampedDragAnimation.pressProgress]；半轴与圆角跟岛 footprint + 形变对齐。
 *
 * 光晕**仅**可出现在外条 64dp 胶囊内：父级 [unifiedAntiAliasedClip] + shader [barSdf] 双裁切。
 * 禁止整条 `drawRect(Plus)` 均匀提亮；禁止把光晕画到条外。
 */
internal fun Modifier.catalogLiquidBottomBarInteractiveHighlight(
    pressProgress: Float,
    highlightCenterInBar: (Size) -> Offset,
    islandWidthPx: Float,
    islandHeightPx: Float,
    islandScaleX: Float = 1f,
    islandScaleY: Float = 1f,
): Modifier {
    if (pressProgress <= 0.001f) return this
    return if (isRuntimeShaderSupported()) {
        composed {
            val shader = remember { RuntimeShader(CatalogBottomBarHighlightCapsuleSdfAgsl) }
            Modifier.drawWithContent {
                drawContent()
                val progress = pressProgress
                val position = highlightCenterInBar(size)
                val (halfW, halfHIsland) = catalogLiquidBottomBarHighlightHalfExtents(
                    islandWidthPx = islandWidthPx,
                    islandHeightPx = islandHeightPx,
                    islandScaleX = islandScaleX,
                    islandScaleY = islandScaleY,
                    pressProgress = progress,
                )
                val cornerRadius = catalogLiquidBottomBarHighlightCornerRadiusPx(
                    halfW = halfW,
                    halfHIsland = halfHIsland,
                )
                val feather = catalogLiquidBottomBarHighlightFeatherPx(
                    halfW = halfW,
                    halfHIsland = halfHIsland,
                )
                shader.setFloatUniform("size", size.width, size.height)
                shader.setColorUniform(
                    "color",
                    Color.White.copy(alpha = CatalogBottomBarHighlightShaderAlpha * progress),
                )
                // 岛 SDF 用完整形变半轴；外条 [barSdf] + 父级 clip 把光晕限制在 64dp 条内。
                shader.setFloatUniform("halfExtents", halfW, halfHIsland)
                shader.setFloatUniform("cornerRadius", cornerRadius)
                shader.setFloatUniform("feather", feather)
                shader.setFloatUniform(
                    "featherStretchX",
                    CatalogBottomBarHighlightFeatherStretchX,
                )
                shader.setFloatUniform(
                    "featherStretchY",
                    CatalogBottomBarHighlightFeatherStretchY,
                )
                shader.setFloatUniform(
                    "position",
                    position.x.fastCoerceIn(0f, size.width),
                    position.y.fastCoerceIn(0f, size.height),
                )
                drawRect(
                    ShaderBrush(shader.asComposeShader()),
                    blendMode = BlendMode.Plus,
                )
            }
        }
    } else {
        Modifier.drawWithContent {
            drawContent()
            val position = highlightCenterInBar(size)
            val (halfW, halfHIsland) = catalogLiquidBottomBarHighlightHalfExtents(
                islandWidthPx = islandWidthPx,
                islandHeightPx = islandHeightPx,
                islandScaleX = islandScaleX,
                islandScaleY = islandScaleY,
                pressProgress = pressProgress,
            )
            val cornerRadius = catalogLiquidBottomBarHighlightCornerRadiusPx(
                halfW = halfW,
                halfHIsland = halfHIsland,
            )
            val feather = catalogLiquidBottomBarHighlightFeatherPx(
                halfW = halfW,
                halfHIsland = halfHIsland,
            )
            val barHalfH = (size.height * 0.5f - 0.5f).coerceAtLeast(0.5f)
            val glowW = halfW + feather * CatalogBottomBarHighlightFeatherStretchX
            val glowH = min(halfHIsland, barHalfH) + feather * CatalogBottomBarHighlightFeatherStretchY
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = CatalogBottomBarHighlightFallbackAlpha * pressProgress),
                        Color.Transparent,
                    ),
                    center = position,
                    radius = max(glowW, glowH).coerceAtLeast(1f),
                ),
                topLeft = Offset(position.x - glowW, position.y - glowH),
                size = Size(glowW * 2f, glowH * 2f),
                cornerRadius = CornerRadius(cornerRadius + feather * 0.5f),
                blendMode = BlendMode.Plus,
            )
        }
    }
}

internal fun catalogLiquidBottomBarHighlightCenter(
    barSize: Size,
    islandLeftPx: Float,
    islandWidthPx: Float,
): Offset = Offset(
    x = (islandLeftPx + islandWidthPx * 0.5f).fastCoerceIn(0f, barSize.width),
    y = barSize.height * 0.5f,
)

/**
 * 柔光半轴：跟岛 footprint × [islandScaleX]/[islandScaleY]（与 [catalogBottomIslandVisualScale] 一致，已含 78/56 与速度拉伸）。
 */
internal fun catalogLiquidBottomBarHighlightHalfExtents(
    islandWidthPx: Float,
    islandHeightPx: Float,
    islandScaleX: Float,
    islandScaleY: Float,
    pressProgress: Float,
): Pair<Float, Float> {
    val halfW = islandWidthPx.coerceAtLeast(0f) * islandScaleX.coerceAtLeast(0.01f) * 0.5f
    val halfH = islandHeightPx.coerceAtLeast(0f) * islandScaleY.coerceAtLeast(0.01f) * 0.5f
    return halfW.coerceAtLeast(0.5f) to halfH.coerceAtLeast(0.5f)
}

/** 岛圆角（帽半径），与滑块形变一致；外条裁切由 [barSdf] + 父级 clip 完成。 */
internal fun catalogLiquidBottomBarHighlightCornerRadiusPx(
    halfW: Float,
    halfHIsland: Float,
): Float = min(halfW, halfHIsland).coerceAtLeast(0.5f)

/**
 * 外条绘制用半高（仅 fallback / 测试）：条内上限，完整岛形变由 shader [barSdf] 裁到条内。
 */
internal fun catalogLiquidBottomBarHighlightBarClampedHalfH(
    halfHIsland: Float,
    barHeightPx: Float,
): Float {
    if (barHeightPx <= 1f) return halfHIsland.coerceAtLeast(0.5f)
    return min(halfHIsland, barHeightPx * 0.5f - 0.5f).coerceAtLeast(0.5f)
}

internal fun catalogLiquidBottomBarHighlightFeatherPx(
    halfW: Float,
    halfHIsland: Float,
): Float =
    (catalogLiquidBottomBarHighlightCornerRadiusPx(halfW, halfHIsland) * CatalogBottomBarHighlightFeatherFactor)
        .coerceAtLeast(1f)

