package com.xmankevin.lightspot.ui.unified

import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 圆角覆盖率 AA 只往**内侧**收（px）。
 *
 * 可见边不得靠 `clipToOutline`，也不得靠「内缩一圈硬圆 + DstIn」：后者外沿仍是硬切，台阶还在。
 * 必须用 SDF `1 - smoothstep(-aa, 0, sdf)`，轮廓上 alpha=0，硬 clip 只切到透明像素。
 */
internal const val UnifiedShapeAaFeatherPx = 3.5f

/**
 * Kyant `placeWithLayer` 用 [createOutline] 做 clipToOutline。
 * 圆角 Outline 会被 tessellate 成折线，真圆弧像素被切掉，再盖 SDF / 加弧都救不回来。
 * clip 轮廓改成 AABB，圆角半径仍留给 lens；可见圆边只由 SDF 覆盖率决定。
 */
internal class SdfVisibleRoundedShape(
    private val rounded: CornerBasedShape,
) : CornerBasedShape(
    topStart = rounded.topStart,
    topEnd = rounded.topEnd,
    bottomEnd = rounded.bottomEnd,
    bottomStart = rounded.bottomStart,
) {
    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline = Outline.Rectangle(Rect(Offset.Zero, size))

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = SdfVisibleRoundedShape(
        rounded.copy(topStart, topEnd, bottomEnd, bottomStart),
    )
}

internal fun isCornerBasedShapeAsymmetric(shape: CornerBasedShape): Boolean =
    shape.topStart != shape.bottomStart ||
        shape.topEnd != shape.bottomEnd ||
        shape.topStart != shape.topEnd ||
        shape.bottomStart != shape.bottomEnd

internal fun roundedOutlineHasUniformCorners(outline: Outline.Rounded): Boolean {
    val rr = outline.roundRect
    val tl = rr.topLeftCornerRadius
    val tr = rr.topRightCornerRadius
    val bl = rr.bottomLeftCornerRadius
    val br = rr.bottomRightCornerRadius
    return tl == tr && tl == bl && tl == br
}

internal fun insetRoundRect(r: RoundRect, inset: Float): RoundRect {
    val i = inset.coerceAtLeast(0f)
    fun cr(c: CornerRadius) = CornerRadius((c.x - i).coerceAtLeast(0f), (c.y - i).coerceAtLeast(0f))
    return RoundRect(
        left = r.left + i,
        top = r.top + i,
        right = (r.right - i).coerceAtLeast(r.left + i),
        bottom = (r.bottom - i).coerceAtLeast(r.top + i),
        topLeftCornerRadius = cr(r.topLeftCornerRadius),
        topRightCornerRadius = cr(r.topRightCornerRadius),
        bottomRightCornerRadius = cr(r.bottomRightCornerRadius),
        bottomLeftCornerRadius = cr(r.bottomLeftCornerRadius),
    )
}

internal fun Shape.asSdfVisibleClipShape(): Shape = when (this) {
    RectangleShape -> this
    is SdfVisibleRoundedShape -> this
    is CornerBasedShape -> SdfVisibleRoundedShape(this)
    else -> this
}

internal const val UnifiedRoundedAaMaskAgsl = """
uniform float2 uSize;
uniform float uCorner;
uniform float uAa;
uniform float uKeepout;

float sdRoundBox(float2 p, float2 b, float r) {
    float rad = clamp(r, 0.0, min(b.x, b.y));
    float2 q = abs(p) - b + float2(rad);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rad;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float sdf = sdRoundBox(fragCoord - halfSize, halfSize, uCorner);
    float keepout = max(uKeepout, 0.0);
    float mask = 1.0 - smoothstep(-(uAa + keepout), -keepout, sdf);
    return half4(mask, mask, mask, mask);
}
"""

/**
 * 统一组件圆角：API 33+ 在 Offscreen 层上 SDF 覆盖率 DstIn（含 Haze 的 drawLayer）；
 * 低版本回落内侧 DstIn。光晕覆盖率 AA 须贴近本值；HDR 刺边走峰值软收，见 [com.xmankevin.lightspot.ui.unified.hdr.GlowShapeHdrPeakSoftPx]。
 */
fun Modifier.unifiedAntiAliasedClip(shape: Shape): Modifier {
    if (shape == RectangleShape) return this.clip(shape)
    // 非对称圆角（如窄宽面板顶圆底直角）不可走单半径 SDF，否则底角被统一圆角裁缺一块。
    if (shape is CornerBasedShape) {
        val asymmetric = shape.topStart != shape.bottomStart ||
            shape.topEnd != shape.bottomEnd ||
            shape.topStart != shape.topEnd ||
            shape.bottomStart != shape.bottomEnd
        if (asymmetric) return this.unifiedInwardDstInClip(shape)
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        unifiedSdfCoverageClip(shape)
    } else {
        unifiedInwardDstInClip(shape)
    }
}

/**
 * 圆角描边：Skia 抗锯齿 stroke，**禁止** [androidx.compose.foundation.border]（会按 shape 硬切）。
 * 须画在 SDF 覆盖率**外侧**（先本 Modifier，再 [unifiedAntiAliasedClip]），否则描边被 mask 乘出台阶。
 */
fun Modifier.unifiedAntiAliasedBorder(width: Dp, color: Color, shape: Shape): Modifier {
    if (width <= 0.dp || color.alpha <= 0f) return this
    return this.drawWithCache {
        val strokePx = width.toPx().coerceAtLeast(0f)
        onDrawWithContent {
            drawContent()
            if (strokePx > 0f) {
                drawUnifiedShapeStroke(color, shape, strokePx)
            }
        }
    }
}

/** 描边在外、覆盖率在内，顺序写死。 */
fun Modifier.unifiedAntiAliasedClipAndBorder(
    shape: Shape,
    borderWidth: Dp,
    borderColor: Color,
): Modifier = this
    .unifiedAntiAliasedBorder(borderWidth, borderColor, shape)
    .unifiedAntiAliasedClip(shape)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun Modifier.unifiedSdfCoverageClip(roundedShape: Shape): Modifier = composed {
    val shader = remember { UnifiedRuntimeShaderCache.get(UnifiedRoundedAaMaskAgsl) }
    graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        // 只切矩形盒；圆角可见边交给 SDF DstIn，禁止 clipToOutline(圆角)。
        clip = true
        this.shape = RectangleShape
    }.drawWithCache {
        val outline = roundedShape.createOutline(size, layoutDirection, this)
        onDrawWithContent {
            drawContent()
            if (outline is Outline.Rounded) {
                drawUnifiedSdfCoverageDstIn(shader, outline.roundRect.topLeftCornerRadius.x)
            }
        }
    }
}

private fun Modifier.unifiedInwardDstInClip(shape: Shape): Modifier =
    this
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val layerPaint = Paint()
            onDrawWithContent {
                val canvas = drawContext.canvas
                canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
                try {
                    drawContent()
                    drawInwardAaDstInMask(outline, UnifiedShapeAaFeatherPx)
                } finally {
                    canvas.restore()
                }
            }
        }

/** API 33+：整幅 SDF 覆盖率 DstIn，轮廓上为 0，不是内缩硬圆。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun DrawScope.drawUnifiedSdfCoverageDstIn(
    shader: RuntimeShader,
    cornerPx: Float,
    featherPx: Float = UnifiedShapeAaFeatherPx,
    keepoutPx: Float = 0f,
) {
    shader.setFloatUniform("uSize", size.width, size.height)
    shader.setFloatUniform("uCorner", cornerPx.coerceAtLeast(0f))
    shader.setFloatUniform("uAa", featherPx)
    shader.setFloatUniform("uKeepout", keepoutPx.coerceAtLeast(0f))
    drawRect(
        brush = ShaderBrush(shader),
        blendMode = BlendMode.DstIn,
    )
}

/**
 * 低版本 / 无 RuntimeShader 时的弱回落。API 33+ 背板禁止再走这条。
 */
internal fun DrawScope.drawUnifiedInwardAaCoverageMask(
    shape: Shape,
    featherPx: Float = UnifiedShapeAaFeatherPx,
) {
    if (shape == RectangleShape) return
    val inset = featherPx.coerceAtLeast(0f) * 0.5f
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rectangle -> drawRect(
            color = Color.Black,
            topLeft = Offset(inset, inset),
            size = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
            blendMode = BlendMode.DstIn,
        )
        is Outline.Rounded -> {
            val r = outline.roundRect
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(r.left + inset, r.top + inset),
                size = Size((r.width - inset * 2f).coerceAtLeast(0f), (r.height - inset * 2f).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(
                    (r.topLeftCornerRadius.x - inset).coerceAtLeast(0f),
                    (r.topLeftCornerRadius.y - inset).coerceAtLeast(0f),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
        is Outline.Generic -> drawPath(outline.path, Color.Black, blendMode = BlendMode.DstIn)
    }
}

/** 按 [shape] 抗锯齿描边（内侧对齐轮廓，与 Compose inner border 同几何）。 */
internal fun DrawScope.drawUnifiedShapeStroke(
    color: Color,
    shape: Shape,
    strokePx: Float,
) {
    val half = strokePx / 2f
    val style = Stroke(width = strokePx)
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = Offset(half, half),
            size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
            style = style,
        )
        is Outline.Rounded -> {
            val r = outline.roundRect
            if (roundedOutlineHasUniformCorners(outline)) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(r.left + half, r.top + half),
                    size = Size((r.width - strokePx).coerceAtLeast(0f), (r.height - strokePx).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(
                        (r.topLeftCornerRadius.x - half).coerceAtLeast(0f),
                        (r.topLeftCornerRadius.y - half).coerceAtLeast(0f),
                    ),
                    style = style,
                )
            } else {
                val path = Path().apply { addRoundRect(insetRoundRect(r, half)) }
                drawPath(path, color, style = style)
            }
        }
        is Outline.Generic -> drawPath(outline.path, color, style = style)
    }
}

/** 按 [shape] 抗锯齿填充（tint / 实色），避免 `drawRect` 在圆角组件上画出方块。 */
internal fun DrawScope.drawUnifiedShapeFill(color: Color, shape: Shape) {
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rectangle -> drawRect(color)
        is Outline.Rounded -> {
            val rr = outline.roundRect
            if (roundedOutlineHasUniformCorners(outline)) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(rr.left, rr.top),
                    size = Size(rr.width, rr.height),
                    cornerRadius = CornerRadius(
                        rr.topLeftCornerRadius.x,
                        rr.topLeftCornerRadius.y,
                    ),
                )
            } else {
                val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(rr) }
                drawPath(path, color)
            }
        }
        is Outline.Generic -> drawPath(outline.path, color)
    }
}

private fun DrawScope.drawInwardAaDstInMask(outline: Outline, featherPx: Float) {
    val inset = featherPx.coerceAtLeast(0f) * 0.5f
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    val native = drawContext.canvas.nativeCanvas
    when (outline) {
        is Outline.Rectangle -> native.drawRect(
            inset,
            inset,
            size.width - inset,
            size.height - inset,
            paint,
        )
        is Outline.Rounded -> {
            val r = outline.roundRect
            if (roundedOutlineHasUniformCorners(outline)) {
                val rx = (r.topLeftCornerRadius.x - inset).coerceAtLeast(0f)
                val ry = (r.topLeftCornerRadius.y - inset).coerceAtLeast(0f)
                native.drawRoundRect(
                    r.left + inset,
                    r.top + inset,
                    r.right - inset,
                    r.bottom - inset,
                    rx,
                    ry,
                    paint,
                )
            } else {
                val composePath = Path().apply { addRoundRect(insetRoundRect(r, inset)) }
                native.drawPath(composePath.asAndroidPath(), paint)
            }
        }
        is Outline.Generic -> {
            val androidPath = Path().apply { addPath(outline.path) }.asAndroidPath()
            native.drawPath(androidPath, paint)
        }
    }
}
