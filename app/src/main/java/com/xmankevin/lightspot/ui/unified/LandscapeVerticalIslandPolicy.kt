package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain

/**
 * 横屏竖向底岛与父栏顶板延伸的纯计算。
 * 顶板铺满左栏带，只在岛和播放器的形状上镂空；镂空在现有顶板这一层上做，不新建采样层。
 *
 * 一格高度不得低于迷你播放器（[MiniPlayerBeadSize]）。
 * 手机横屏用 80dp：64dp 和播放器齐平但仍显矮，100dp 又把上下边距挤没。
 * 可用高度到 600dp 收到 88dp，到 840dp 收到 96dp。上下边距下限 24dp。
 */
internal val LandscapeIslandPhoneSlotHeight = 80.dp
internal val LandscapeIslandTabletSlotHeight = 88.dp
internal val LandscapeIslandTallSlotHeight = 96.dp
internal val LandscapeIslandTabletHeightStart = 600.dp
internal val LandscapeIslandTallHeightStart = 840.dp
internal val LandscapeIslandMarginMin = 24.dp
internal val LandscapeIslandMarginMax = 96.dp

/** 横屏竖岛静止时，岛底板底边到屏幕底边的距离。按压缩放可以画进这段空白。 */
internal val LandscapeIslandBottomMargin = 32.dp

internal class LandscapeTopPlateOccluderStore {
    var island by mutableStateOf<TopPlateOccluder?>(null)
    var bead by mutableStateOf<TopPlateOccluder?>(null)
}

internal val LocalLandscapeTopPlateOccluder =
    staticCompositionLocalOf<LandscapeTopPlateOccluderStore?> { null }

/**
 * 一块遮挡：未形变的圆角矩形（[halfW]/[halfH]/[radius] 为组件自身像素），
 * 再按 [scaleX]/[scaleY] 放到窗口 [centerX]/[centerY]。
 * 按压拉伸时 X/Y 缩放不同，圆会变成椭圆、胶囊圆角变成椭圆角，镂空必须照这个形状挖。
 */
internal data class TopPlateOccluder(
    val centerX: Float,
    val centerY: Float,
    val halfW: Float,
    val halfH: Float,
    val radius: Float,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
)

/**
 * 从可见形变层取遮挡。必须挂在按压形变（缩放、拉伸、位移）**之内**的节点上，
 * 坐标链才带上这些图层变换；挂在外层只能拿到静止位置。
 */
internal fun LayoutCoordinates.toTopPlateOccluder(): TopPlateOccluder {
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val topLeft = localToWindowByCoordinateChain(Offset.Zero)
    val bottomRight = localToWindowByCoordinateChain(Offset(width, height))
    val halfW = width / 2f
    val halfH = height / 2f
    return TopPlateOccluder(
        centerX = (topLeft.x + bottomRight.x) / 2f,
        centerY = (topLeft.y + bottomRight.y) / 2f,
        halfW = halfW,
        halfH = halfH,
        radius = minOf(halfW, halfH),
        scaleX = if (width > 0f) kotlin.math.abs(bottomRight.x - topLeft.x) / width else 1f,
        scaleY = if (height > 0f) kotlin.math.abs(bottomRight.y - topLeft.y) / height else 1f,
    )
}

/**
 * 顶板强度：遮挡内为 0、外为 1，边上只留 1 像素抗锯齿，不做过渡带。
 * 距离按遮挡自身尺寸算，再按 X/Y 缩放映射回窗口，拉伸时圆变椭圆。
 */
internal const val TopPlateOccluderMaskAgsl = """
uniform float2 islandCenter;
uniform float2 islandHalf;
uniform float islandRadius;
uniform float2 islandScale;
uniform float islandOn;
uniform float2 beadCenter;
uniform float2 beadHalf;
uniform float beadRadius;
uniform float2 beadScale;
uniform float beadOn;

float sdRound(float2 p, float2 b, float r) {
    float rad = clamp(r, 0.0, min(b.x, b.y));
    float2 q = abs(p) - b + float2(rad);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - rad;
}

float sdScaled(float2 p, float2 b, float r, float2 s) {
    float2 sc = max(s, float2(0.0001));
    return sdRound(p / sc, b, r) * min(sc.x, sc.y);
}

half4 main(float2 coord) {
    float d = 1e6;
    if (islandOn > 0.5) {
        d = min(d, sdScaled(coord - islandCenter, islandHalf, islandRadius, islandScale));
    }
    if (beadOn > 0.5) {
        d = min(d, sdScaled(coord - beadCenter, beadHalf, beadRadius, beadScale));
    }
    float a = clamp(d + 0.5, 0.0, 1.0);
    return half4(0.0, 0.0, 0.0, a);
}
"""

/** 这一屏允许的最大一格高度。实际高度仍不低于迷你播放器，多出来的屏高变成上下边距。 */
internal fun landscapeSlotCap(available: Dp): Dp = when {
    available >= LandscapeIslandTallHeightStart -> LandscapeIslandTallSlotHeight
    available >= LandscapeIslandTabletHeightStart -> LandscapeIslandTabletSlotHeight
    else -> LandscapeIslandPhoneSlotHeight
}.coerceAtLeast(MiniPlayerBeadSize)

/** 低于此高度的横屏不再为摄像头挪选项。手机横屏大约 360dp，挪开就会和滑块拆成两套字。 */
internal val LandscapeCameraDodgeMinHeight = 480.dp

internal fun landscapeCameraDodgeEnabled(availableHeight: Dp): Boolean =
    availableHeight >= LandscapeCameraDodgeMinHeight

internal fun landscapeCapsuleLength(available: Dp, slotCount: Int): BottomToolbarCapsuleLayout =
    computeBottomToolbarCapsuleLayout(
        containerWidth = available,
        slotCount = slotCount,
        minTab = MiniPlayerBeadSize,
        maxTab = landscapeSlotCap(available),
        minMargin = LandscapeIslandMarginMin,
        maxMargin = LandscapeIslandMarginMax,
    )

/**
 * 只在自己这一格里挪图标和文字，让它离开挖孔，并且仍然落在这一格内。
 * 挪不出挖孔时保持原位。禁止把内容挪出格子：滑块采样的是格子里的那一份，挪出去就会变成两套字。
 */
internal fun tabGlyphDodgePx(
    slotTopPx: Float,
    slotHeightPx: Float,
    glyphHeightPx: Float,
    cutoutTopPx: Float?,
    cutoutBottomPx: Float?,
    dodgeEnabled: Boolean,
): Float {
    if (!dodgeEnabled) return 0f
    if (cutoutTopPx == null || cutoutBottomPx == null || cutoutBottomPx <= cutoutTopPx) return 0f
    if (slotHeightPx <= 0f || glyphHeightPx <= 0f || glyphHeightPx > slotHeightPx) return 0f
    val glyphTop = slotTopPx + (slotHeightPx - glyphHeightPx) / 2f
    val glyphBottom = glyphTop + glyphHeightPx
    val overlaps = glyphBottom > cutoutTopPx && glyphTop < cutoutBottomPx
    if (!overlaps) return 0f
    val up = cutoutTopPx - glyphBottom
    val down = cutoutBottomPx - glyphTop
    val preferred = if (kotlin.math.abs(up) <= kotlin.math.abs(down)) up else down
    val minShift = slotTopPx - glyphTop
    val maxShift = slotTopPx + slotHeightPx - glyphBottom
    val clamped = preferred.coerceIn(minShift, maxShift)
    val movedTop = glyphTop + clamped
    val movedBottom = glyphBottom + clamped
    val stillOverlaps = movedBottom > cutoutTopPx && movedTop < cutoutBottomPx
    return if (stillOverlaps) 0f else clamped
}
