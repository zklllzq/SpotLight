package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.EaseOut
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 底栏选中岛拖动几何（纯函数）：越界位移、窗口坐标跟手换算、岛内光晕归一化、槽位吸附。
 * 手势 / 动画 / 采样编排见 [UnifiedBottomCapsuleIsland.kt]。
 */

/** Catalog 越界位移上限。整栏 demo 是 4.dp EaseOut；岛上单独做，用 8.dp 才看得出。 */
internal val CatalogBottomIslandOverscrollMax = 8.dp

/**
 * Catalog 越界位移：`max * sign(fraction) * EaseOut(|fraction|)`。
 * 范围内为 0；只有超过左右槽位限位后才非 0。
 */
internal fun catalogBottomIslandOverscrollTranslationPx(
    overscrollPx: Float,
    rangePx: Float,
    maxTranslationPx: Float,
): Float {
    if (overscrollPx == 0f || rangePx <= 0f || maxTranslationPx <= 0f) return 0f
    val fraction = (overscrollPx / rangePx).fastCoerceIn(-1f, 1f)
    return maxTranslationPx * sign(fraction) * EaseOut.transform(abs(fraction))
}

/**
 * 静止坐标系里用手指绝对位移驱动滑块，避免 pointerInput 挂在已 translationX 的岛上时
 * [PointerInputChange.positionChange] 被自身位移抵消。
 * 限位内 1:1；超出部分记入 [BottomCapsuleIslandFollowFinger.overscrollPx]。
 */
internal data class BottomCapsuleIslandFollowFinger(
    val dragIndex: Float,
    val overscrollPx: Float,
)

internal fun bottomCapsuleIslandFollowFinger(
    startDragIndex: Float,
    startFingerX: Float,
    fingerX: Float,
    slotWidthPx: Float,
    maxIndex: Float,
): BottomCapsuleIslandFollowFinger {
    val ceiling = maxIndex.coerceAtLeast(0f)
    if (slotWidthPx <= 0f) {
        return BottomCapsuleIslandFollowFinger(startDragIndex.fastCoerceIn(0f, ceiling), 0f)
    }
    val unconstrained = startDragIndex + (fingerX - startFingerX) / slotWidthPx
    val dragIndex = unconstrained.fastCoerceIn(0f, ceiling)
    return BottomCapsuleIslandFollowFinger(
        dragIndex = dragIndex,
        overscrollPx = (unconstrained - dragIndex) * slotWidthPx,
    )
}

/**
 * 光晕画在岛局部坐标系；岛已用窗口位移 1:1 平移，须用手指在岛内的绝对位置，
 * 禁止再叠窗口 delta，否则光晕会冲到岛沿停住。
 */
internal fun bottomCapsuleIslandGlowNormalized(
    localPosition: Offset,
    contentSize: IntSize,
): Offset {
    val width = contentSize.width.toFloat()
    val height = contentSize.height.toFloat()
    if (width <= 0f || height <= 0f) return Offset(0.5f, 0.5f)
    return Offset(
        (localPosition.x / width).fastCoerceIn(-0.35f, 1.35f),
        (localPosition.y / height).fastCoerceIn(-0.35f, 1.35f),
    )
}

internal fun bottomCapsuleIslandSnappedSlotIndex(
    translationPx: Float,
    insetPx: Float,
    slotWidthPx: Float,
    slotCount: Int,
): Int {
    if (slotCount <= 1 || slotWidthPx <= 0f) return 0
    val raw = ((translationPx - insetPx) / slotWidthPx).roundToInt()
    return raw.coerceIn(0, slotCount - 1)
}
