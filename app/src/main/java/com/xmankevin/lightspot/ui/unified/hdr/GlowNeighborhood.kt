package com.xmankevin.lightspot.ui.unified.hdr

import androidx.compose.runtime.Immutable

/**
 * 光点的**可空**运动附加信息（design D19）。
 *
 * [GlowPointParams] 原有字段已多，且按压移动期每帧新建实例。静止按压（最常见路径）为 `null`，
 * 不构造对象；只有跟手拖尾时才构造本小对象。
 *
 * **不用对象池**：跟手更新走不可变 [GlowPointParams] + [HdrGlowOverlayCoordinator.onPointsChanged]，
 * 可变对象改字段不会通知 SurfaceView。
 *
 * @param motionDirX 运动方向**单位**向量 x（窗口坐标系；指向手指前进方向）
 * @param motionDirY 运动方向单位向量 y
 * @param motionStrength 拖尾强度 0..1，由 [glowMotionTrailStrength] 按滞后量比例化得出
 */
@Immutable
data class GlowNeighborhood(
    val motionDirX: Float = 0f,
    val motionDirY: Float = 0f,
    val motionStrength: Float = 0f,
)

/**
 * 组装可空邻域：无运动时返回 `null`（最常见路径不分配）。
 */
fun glowNeighborhoodOrNull(
    motionDirX: Float,
    motionDirY: Float,
    motionStrength: Float,
): GlowNeighborhood? {
    val hasMotion = motionStrength > 0f && (motionDirX != 0f || motionDirY != 0f)
    if (!hasMotion) return null
    return GlowNeighborhood(
        motionDirX = motionDirX,
        motionDirY = motionDirY,
        motionStrength = motionStrength,
    )
}
