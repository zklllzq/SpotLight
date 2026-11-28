package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import kotlin.math.min

import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
/**
 * 底栏选中岛在外条缘光坐标系里的占地。
 * 有选中岛时（含静止）挖掉这块里的顶/底缘光，避免透进滑块成「岛内上下光」；
 * 整条背板其余段缘光仍开。按下放大时随 scale 扩大挖孔。
 */
internal data class BottomBarEdgeLightingIslandPunch(
    val leftPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val scaleX: Float,
    val scaleY: Float,
    val pressProgress: Float,
)

internal val LocalBottomBarEdgeLightingIslandPunch =
    compositionLocalOf<BottomBarEdgeLightingIslandPunch?> { null }

internal fun bottomBarEdgeLightingIslandPunchRect(
    canvasSize: Size,
    punch: BottomBarEdgeLightingIslandPunch,
): Rect? {
    if (punch.widthPx <= 0f || punch.heightPx <= 0f) return null
    if (canvasSize.width <= 0f || canvasSize.height <= 0f) return null
    val cx = punch.leftPx + punch.widthPx / 2f
    val cy = canvasSize.height / 2f
    val w = punch.widthPx * punch.scaleX + 2f
    val h = punch.heightPx * punch.scaleY + 2f
    return Rect(
        left = cx - w / 2f,
        top = cy - h / 2f,
        right = cx + w / 2f,
        bottom = cy + h / 2f,
    )
}

/**
 * 顶/底缘光渐变 stop：按 [bandReferenceHeight] 固定像素高度，避免全宽输入框与 40dp 胶囊 stop 比例漂移。
 */
internal fun unifiedTopBarEdgeLightingGradientStops(
    canvasHeightPx: Float,
    bandReferenceHeightPx: Float,
    topSpecular: Float,
    topFill: Float,
    bottomSpecular: Float,
    bottomFill: Float,
): Pair<Array<Pair<Float, Color>>, Array<Pair<Float, Color>>> {
    if (canvasHeightPx <= 0f || bandReferenceHeightPx <= 0f) {
        return emptyArray<Pair<Float, Color>>() to emptyArray()
    }
    val ref = bandReferenceHeightPx.coerceAtLeast(1f)
    val h = canvasHeightPx
    fun fromTop(fractionOfRef: Float): Float = (fractionOfRef * ref / h).coerceIn(0f, 1f)
    fun fromBottom(fractionOfRef: Float): Float = (1f - fractionOfRef * ref / h).coerceIn(0f, 1f)
    val topStops = arrayOf(
        0f to Color.White.copy(alpha = topSpecular),
        fromTop(0.07f) to Color.White.copy(alpha = topFill),
        fromTop(0.40f) to Color.Transparent,
        1f to Color.Transparent,
    )
    // 底缘光必须钉在画布底部。高背板若仍用 fromTop(0.58/0.86)，会从顶部 8% 起罩住整张卡。
    val bottomStops = arrayOf(
        0f to Color.Transparent,
        fromBottom(0.42f) to Color.Transparent,
        fromBottom(0.14f) to Color.White.copy(alpha = bottomFill),
        1f to Color.White.copy(alpha = bottomSpecular),
    )
    return topStops to bottomStops
}

/**
 * 统一按钮顶/底模拟光源（参考 iOS 27 Liquid Glass 双缘高光）。
 * 叠在 frosted 底之上，不改 blur / tint。
 *
 * @param bandReferenceHeight 缘光带高度基准（默认 [TopBarHomeSearchRowHeight] 40dp，与胶囊按钮同高）。
 * @param enabled 顶栏全宽输入框等仅走 lens 缘光时传 false，禁止叠第二层 overlay。
 */
@Composable
fun BoxScope.UnifiedButtonEdgeLightingOverlay(
    shape: Shape,
    modifier: Modifier = Modifier,
    onGradientChrome: Boolean = false,
    strength: Float = 1f,
    bandReferenceHeight: Dp = TopBarHomeSearchRowHeight,
    enabled: Boolean = true,
) {
    if (!enabled) return
    val isDark = isSystemInDarkTheme()
    val strengthFactor = strength.coerceIn(0f, UnifiedEdgeLightingStrengthMax)
    val topSpecular = when {
        onGradientChrome && !isDark -> 0.50f
        onGradientChrome && isDark -> 0.30f
        isDark -> 0.20f
        else -> 0.28f
    } * strengthFactor
    val topFill = topSpecular * 0.48f
    val bottomSpecular = when {
        onGradientChrome && !isDark -> 0.34f
        onGradientChrome && isDark -> 0.20f
        isDark -> 0.14f
        else -> 0.20f
    } * strengthFactor
    val bottomFill = bottomSpecular * 0.45f
    val islandPunch = LocalBottomBarEdgeLightingIslandPunch.current
    val punchActive = islandPunch != null
    val bandReferenceHeightPx = with(LocalDensity.current) { bandReferenceHeight.toPx() }

    Canvas(
        modifier = modifier
            .matchParentSize()
            .zIndex(0.5f)
            .then(
                if (punchActive) {
                    Modifier.graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                } else {
                    Modifier
                },
            )
            .unifiedAntiAliasedClip(shape),
    ) {
        val h = size.height
        if (h <= 0f) return@Canvas

        val (topStops, bottomStops) = unifiedTopBarEdgeLightingGradientStops(
            canvasHeightPx = h,
            bandReferenceHeightPx = bandReferenceHeightPx,
            topSpecular = topSpecular,
            topFill = topFill,
            bottomSpecular = bottomSpecular,
            bottomFill = bottomFill,
        )
        if (topStops.isEmpty()) return@Canvas

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = topStops,
                startY = 0f,
                endY = h,
            ),
        )

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = bottomStops,
                startY = 0f,
                endY = h,
            ),
        )

        islandPunch?.let { punch ->
            val hole = bottomBarEdgeLightingIslandPunchRect(
                canvasSize = Size(size.width, size.height),
                punch = punch,
            )
            if (hole != null) {
                drawRoundRect(
                    color = Color.Black,
                    topLeft = Offset(hole.left, hole.top),
                    size = Size(hole.width, hole.height),
                    cornerRadius = CornerRadius(min(hole.width, hole.height) / 2f),
                    blendMode = BlendMode.DstOut,
                )
            }
        }
    }
}

internal fun unifiedButtonUsesEdgeLightingOverlay(
    useGradientCardFrosted: Boolean,
    useFrostedChrome: Boolean,
    onHostSurface: Boolean,
    containerColor: Color?,
): Boolean = useGradientCardFrosted || useFrostedChrome || (onHostSurface && containerColor == null)
