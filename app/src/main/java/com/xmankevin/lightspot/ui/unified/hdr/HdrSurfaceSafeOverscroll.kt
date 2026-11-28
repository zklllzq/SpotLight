package com.xmankevin.lightspot.ui.unified.hdr

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 内联 HDR SurfaceView 挖洞跟不上平台 stretch overscroll（独立 RenderNode 拉伸，
 * SurfaceControl 不跟 → 回顶/触底变空）。
 *
 * 也**禁止**用 layout `place()` 做橡皮筋：横屏父子级里会改 AndroidView 窗口坐标，
 * 子级 HDR 挖洞盖住父级贴分割线的回顶（Host zIndex 也挡不住 Surface 层）。
 *
 * 本效果只按平台合同消费 leftover / 回弹张力，**不变换 layout、不 stretch**。
 * 必须作为稳定 [androidx.compose.foundation.LocalOverscrollFactory] 提供
 * （禁止按 HDR 有无 if/else 换子树，否则整 App 重挂回资讯 TAB）。
 */
internal const val HdrSurfaceOverscrollResistance = 0.35f
internal const val HdrSurfaceOverscrollMaxPx = 160f

internal fun hdrSurfaceOverscrollRelax(
    current: Float,
    delta: Float,
): Pair<Float, Float> {
    if (current == 0f || delta == 0f || current.sign == delta.sign) {
        return current to 0f
    }
    val consumed = if (abs(delta) >= abs(current)) -current else delta
    return (current + consumed) to consumed
}

internal fun hdrSurfaceOverscrollAbsorb(
    current: Float,
    leftover: Float,
    resistance: Float = HdrSurfaceOverscrollResistance,
    maxAbs: Float = HdrSurfaceOverscrollMaxPx,
): Float {
    if (leftover == 0f) return current
    return (current + leftover * resistance).coerceIn(-maxAbs, maxAbs)
}

@Stable
class HdrSurfaceSafeOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = HdrSurfaceSafeOverscrollEffect()

    override fun equals(other: Any?): Boolean = other is HdrSurfaceSafeOverscrollFactory

    override fun hashCode(): Int = 7
}

@Stable
internal class HdrSurfaceSafeOverscrollEffect : OverscrollEffect {
    internal var offsetX = 0f
        private set
    internal var offsetY = 0f
        private set

    private val offsetNode = HdrSurfaceOverscrollNode()

    override val isInProgress: Boolean
        get() = offsetX != 0f || offsetY != 0f

    override val node: DelegatableNode
        get() = offsetNode

    internal fun setOffset(x: Float, y: Float) {
        if (offsetX == x && offsetY == y) return
        offsetX = x
        offsetY = y
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        val (relaxedX, consumedRelaxX) = hdrSurfaceOverscrollRelax(offsetX, delta.x)
        val (relaxedY, consumedRelaxY) = hdrSurfaceOverscrollRelax(offsetY, delta.y)
        if (relaxedX != offsetX || relaxedY != offsetY) setOffset(relaxedX, relaxedY)
        val remaining = Offset(delta.x - consumedRelaxX, delta.y - consumedRelaxY)
        val scrolled = performScroll(remaining)
        val leftover = remaining - scrolled
        // 与平台 stretch 一致：忽略 <0.5px 浮点残差，避免锁滚（b/265363356）
        val absorbX = if (abs(leftover.x) > 0.5f) leftover.x else 0f
        val absorbY = if (abs(leftover.y) > 0.5f) leftover.y else 0f
        if (source == NestedScrollSource.UserInput && (absorbX != 0f || absorbY != 0f)) {
            setOffset(
                hdrSurfaceOverscrollAbsorb(offsetX, absorbX),
                hdrSurfaceOverscrollAbsorb(offsetY, absorbY),
            )
            return Offset(
                consumedRelaxX + scrolled.x + leftover.x,
                consumedRelaxY + scrolled.y + leftover.y,
            )
        }
        return Offset(consumedRelaxX + scrolled.x, consumedRelaxY + scrolled.y)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        performFling(velocity)
        if (offsetX == 0f && offsetY == 0f) return
        val spec = spring<Float>(stiffness = Spring.StiffnessMediumLow)
        coroutineScope {
            val animX = Animatable(offsetX)
            val animY = Animatable(offsetY)
            launch {
                animX.animateTo(0f, spec) { setOffset(value, animY.value) }
            }
            launch {
                animY.animateTo(0f, spec) { setOffset(animX.value, value) }
            }
        }
        setOffset(0f, 0f)
    }
}

private class HdrSurfaceOverscrollNode : Modifier.Node(), DrawModifierNode {
    override fun ContentDrawScope.draw() {
        drawContent()
    }
}
