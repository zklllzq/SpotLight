package com.xmankevin.lightspot.ui.unified.chrome
/**
 * [UnifiedInteractiveChrome] 拖出液态形变几何：形变类型、弹性饱和应变、双轴 scale / 位移解算。
 * 按压缩放、松手 spring 与 [UnifiedInteractiveChromeState] 见 [UnifiedInteractiveChromePhysics.kt]。
 */

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.tanh

/** 拖出时非等比形变类型（圆→椭圆，胶囊→更长/更宽胶囊）。 */
enum class UnifiedInteractiveChromeDeformKind {
    Circle,
    Capsule,
    TextAction,
}

/** 拖出形变结果：双轴 scale + 拖出方向位移（px）；[glowCenterNormalized] 供光晕跟手。 */
internal data class LiquidGlassDeform(
    val scaleX: Float,
    val scaleY: Float,
    val translationPx: Offset,
    val glowCenterNormalized: Offset,
)

/** 正交轴压缩相对主轴拉伸的比例；略降以增强拖出方向倾向（少「两边同时鼓」）。 */
private const val DeformOrthogonalSquashRatio = 0.32f

/**
 * 组件向特征长度 = 短边 × 此系数（小组件跟手主要靠它；越大越软）。
 * 与 [ScreenDeformReachFactor] 取 min：大面板被屏幕向 reach 封顶，避免过硬。
 */
private const val ContentDeformReachOfShortEdge = 1.75f

/**
 * 屏幕向满形变 = 宽/高（按拖出方向加权）× 此系数；作大面板/长拖出的软上限。
 */
private const val ScreenDeformReachFactor = 0.34f

/** 位移饱和特征长度相对形变 reach 的比例（略短 → 位移更早趋缓，像被橡皮筋拉住）。 */
private const val TranslationReachScale = 0.90f

/** 满形变距离：按拖出方向在屏幕宽/高上的加权距离。 */
private fun screenDeformReachPx(direction: Offset, screenSizePx: IntSize): Float {
    val screenW = screenSizePx.width.toFloat().coerceAtLeast(1f)
    val screenH = screenSizePx.height.toFloat().coerceAtLeast(1f)
    val absX = abs(direction.x)
    val absY = abs(direction.y)
    val sum = absX + absY
    val directionalScreen = if (sum > 0f) {
        (absX / sum) * screenW + (absY / sum) * screenH
    } else {
        min(screenW, screenH)
    }
    return directionalScreen * ScreenDeformReachFactor
}

/**
 * 单段曲线特征长度：小组件用短边向 reach（跟手更明显），大面板用屏幕向封顶（避免过硬）。
 */
private fun deformReachPx(
    direction: Offset,
    contentSize: IntSize,
    screenSizePx: IntSize,
): Float {
    val shortEdge = min(contentSize.width, contentSize.height).toFloat().coerceAtLeast(1f)
    val contentReach = (shortEdge * ContentDeformReachOfShortEdge).coerceAtLeast(48f)
    val screenReach = screenDeformReachPx(direction, screenSizePx).coerceAtLeast(48f)
    return min(contentReach, screenReach)
}

/**
 * 弹性体饱和应变：小位移近线性（胡克区），大位移渐近上限（tanh 物理模型）。
 * x = 相对按压原点的行程 / 特征长度。
 */
private fun elasticStrain(travelPx: Float, reachPx: Float): Float {
    if (travelPx <= 0f || reachPx <= 0f) return 0f
    return tanh(travelPx / reachPx)
}

private fun maxStretchFor(kind: UnifiedInteractiveChromeDeformKind): Float = when (kind) {
    UnifiedInteractiveChromeDeformKind.Circle -> 0.065f
    UnifiedInteractiveChromeDeformKind.Capsule -> 0.085f
    UnifiedInteractiveChromeDeformKind.TextAction -> 0.055f
}

private fun maxSquashFor(kind: UnifiedInteractiveChromeDeformKind): Float = when (kind) {
    UnifiedInteractiveChromeDeformKind.Circle -> 0.04f
    UnifiedInteractiveChromeDeformKind.Capsule -> 0.05f
    UnifiedInteractiveChromeDeformKind.TextAction -> 0.032f
}

/** 拖出方向最大位移（px）。 */
private fun maxTranslationPx(kind: UnifiedInteractiveChromeDeformKind, contentSize: IntSize): Float {
    val shortEdge = min(contentSize.width, contentSize.height).toFloat().coerceAtLeast(1f)
    return when (kind) {
        UnifiedInteractiveChromeDeformKind.Circle -> shortEdge * 0.22f
        UnifiedInteractiveChromeDeformKind.Capsule -> shortEdge * 0.26f
        UnifiedInteractiveChromeDeformKind.TextAction -> shortEdge * 0.18f
    }
}

/** 手指在组件本地坐标（可超出 0..width / 0..height）。 */
internal fun localPositionInContent(
    positionInGesture: Offset,
    contentSize: IntSize,
    contentOriginInGesture: Offset = Offset.Zero,
): Offset = positionInGesture - contentOriginInGesture

/**
 * 以 [pressOriginLocalPx] 为原点的**单段**跟手形变：
 * 行程 = 手指相对按压原点的欧氏距离（组件内/外同一条曲线），经屏幕向 reach 的 tanh 饱和；
 * 出界不另开第二段应变，避免边界处斜率突变与组件内过早顶满。
 * 双轴 scale 由方向分量共同决定（无 rotation）；松手 spring 回弹由动画层负责。
 */
internal fun computeLiquidGlassDeform(
    fingerLocalPx: Offset,
    contentSize: IntSize,
    screenSizePx: IntSize,
    kind: UnifiedInteractiveChromeDeformKind,
    pressOriginLocalPx: Offset? = null,
    /** 为 true 时禁用水平位移与水平形变（横屏 NavigationRail 等竖条面板）。 */
    suppressHorizontalDeform: Boolean = false,
    /**
     * 为 true 时 translationY 恒为 0（竖向 scaleY 仍可跟手）。
     * 横屏左侧边栏长按拖拽时避免整轨上下跳动。
     */
    suppressVerticalTranslation: Boolean = false,
): LiquidGlassDeform {
    val w = contentSize.width.toFloat()
    val h = contentSize.height.toFloat()
    if (w <= 0f || h <= 0f) {
        return LiquidGlassDeform(1f, 1f, Offset.Zero, Offset(0.5f, 0.5f))
    }

    val origin = Offset(
        x = (pressOriginLocalPx?.x ?: fingerLocalPx.x).coerceIn(0f, w),
        y = (pressOriginLocalPx?.y ?: fingerLocalPx.y).coerceIn(0f, h),
    )
    val clamped = Offset(
        x = fingerLocalPx.x.coerceIn(0f, w),
        y = fingerLocalPx.y.coerceIn(0f, h),
    )
    val outward = fingerLocalPx - clamped
    val rawFromOrigin = fingerLocalPx - origin
    // 竖条面板：只保留垂直行程，水平位移/拉伸一律为 0。
    val fromOrigin = if (suppressHorizontalDeform) {
        Offset(0f, rawFromOrigin.y)
    } else {
        rawFromOrigin
    }
    val travel = fromOrigin.getDistance()

    val glowInside = Offset(
        x = if (suppressHorizontalDeform) 0.5f else (fingerLocalPx.x / w).coerceIn(0f, 1f),
        y = (fingerLocalPx.y / h).coerceIn(0f, 1f),
    )

    if (travel <= 0.5f) {
        return LiquidGlassDeform(1f, 1f, Offset.Zero, glowInside)
    }

    val reach = deformReachPx(fromOrigin, contentSize, screenSizePx).coerceAtLeast(48f)
    val scaleStrain = elasticStrain(travel, reach)
    val translationStrain = elasticStrain(travel, reach * TranslationReachScale)
    if (scaleStrain <= 0.0005f && translationStrain <= 0.0005f) {
        return LiquidGlassDeform(1f, 1f, Offset.Zero, glowInside)
    }

    val maxStretch = maxStretchFor(kind)
    val maxSquash = maxSquashFor(kind) * DeformOrthogonalSquashRatio
    val stretchAmt = maxStretch * scaleStrain
    val squashAmt = maxSquash * scaleStrain

    val ux = fromOrigin.x / travel
    val uy = fromOrigin.y / travel
    val ux2 = ux * ux
    val uy2 = uy * uy

    val scaleX = if (suppressHorizontalDeform) {
        1f
    } else {
        (1f + stretchAmt * ux2 - squashAmt * uy2)
            .coerceIn(1f - maxSquash, 1f + maxStretch)
    }
    val scaleY = (1f + stretchAmt * uy2 - squashAmt * ux2)
        .coerceIn(1f - maxSquash, 1f + maxStretch)

    val maxTranslation = maxTranslationPx(kind, contentSize)
    val translationPx = Offset(
        x = if (suppressHorizontalDeform) 0f else ux * maxTranslation * translationStrain,
        y = if (suppressVerticalTranslation) 0f else uy * maxTranslation * translationStrain,
    )

    val glowFollow = 0.42f * scaleStrain
    val glowCenter = Offset(
        x = if (suppressHorizontalDeform) {
            0.5f
        } else {
            ((clamped.x + outward.x * glowFollow) / w).coerceIn(0f, 1f)
        },
        y = ((clamped.y + outward.y * glowFollow) / h).coerceIn(0f, 1f),
    )

    return LiquidGlassDeform(
        scaleX = scaleX,
        scaleY = scaleY,
        translationPx = translationPx,
        glowCenterNormalized = glowCenter,
    )
}
