package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrain
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 动画开始那一刻才决定走 [motion] 还是瞬时完成（[instant]）。
 * 让「滑动中跳过形变」这类判断不必在组合阶段读滑动状态，滑动起停不会触发调用方重组。
 */
internal fun <T> skippableMotionSpec(
    skip: () -> Boolean,
    motion: FiniteAnimationSpec<T>,
    instant: FiniteAnimationSpec<T> = tween(durationMillis = 0),
): FiniteAnimationSpec<T> = object : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(
        converter: TwoWayConverter<T, V>,
    ): VectorizedFiniteAnimationSpec<V> = (if (skip()) instant else motion).vectorize(converter)
}

internal enum class ContentSizeStep {
    /** 尺寸未变、无进行中形变：直接用实测尺寸。 */
    Settled,
    /** 需跳过形变：立即到实测尺寸并中止进行中的形变。 */
    Snap,
    /** 尺寸变了：从当前尺寸形变到新尺寸。 */
    Animate,
    /** 形变进行中且目标未变：沿用动画当前尺寸。 */
    Follow,
}

/** [skipMotion] 只在尺寸变化或形变进行中才求值，静止卡片不观察滑动状态。 */
internal fun resolveContentSizeStep(
    targetChanged: Boolean,
    running: Boolean,
    skipMotion: () -> Boolean,
): ContentSizeStep = when {
    !targetChanged && !running -> ContentSizeStep.Settled
    skipMotion() -> ContentSizeStep.Snap
    targetChanged -> ContentSizeStep.Animate
    else -> ContentSizeStep.Follow
}

/**
 * 与 [androidx.compose.animation.animateContentSize] 同效（左上对齐、形变期裁切到动画尺寸），
 * 但「是否跳过」在测量 / 绘制阶段按 [skipMotion] 实时判断：
 * 跳过时立即到终值、中止进行中的形变且不裁切，等同于移除 animateContentSize；
 * 不跳过时按 [animationSpec] 形变。滑动状态翻转只影响正在形变的卡片测量与各卡绘制，不触发重组。
 */
internal fun Modifier.unifiedSkippableContentSize(
    animationSpec: FiniteAnimationSpec<IntSize>,
    skipMotion: () -> Boolean,
): Modifier = this then SkippableContentSizeElement(animationSpec, skipMotion)

private data class SkippableContentSizeElement(
    val animationSpec: FiniteAnimationSpec<IntSize>,
    val skipMotion: () -> Boolean,
) : ModifierNodeElement<SkippableContentSizeEngine>() {
    override fun create() = SkippableContentSizeEngine(animationSpec, skipMotion)

    override fun update(node: SkippableContentSizeEngine) {
        node.animationSpec = animationSpec
        node.skipMotion = skipMotion
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "unifiedSkippableContentSize"
    }
}

private class SkippableContentSizeEngine(
    var animationSpec: FiniteAnimationSpec<IntSize>,
    var skipMotion: () -> Boolean,
) : Modifier.Node(), LayoutModifierNode, DrawModifierNode {
    private var animatable: Animatable<IntSize, AnimationVector2D>? = null
    private var lastTarget: IntSize? = null
    private var sizeJob: Job? = null

    override fun onDetach() {
        animatable = null
        lastTarget = null
        sizeJob = null
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        val measured = IntSize(placeable.width, placeable.height)
        val size = if (isLookingAhead) measured else constraints.constrain(animatedSize(measured))
        return layout(size.width, size.height) { placeable.place(0, 0) }
    }

    private fun animatedSize(target: IntSize): IntSize {
        val anim = animatable
        val previous = lastTarget
        lastTarget = target
        if (anim == null || previous == null) {
            animatable = Animatable(target, IntSize.VectorConverter, IntSize.VisibilityThreshold)
            return target
        }
        return when (resolveContentSizeStep(target != previous, anim.isRunning, skipMotion)) {
            ContentSizeStep.Settled -> target
            ContentSizeStep.Snap -> {
                sizeJob?.cancel()
                sizeJob = coroutineScope.launch { anim.snapTo(target) }
                target
            }
            ContentSizeStep.Animate -> {
                sizeJob = coroutineScope.launch { anim.animateTo(target, animationSpec) }
                anim.value
            }
            ContentSizeStep.Follow -> anim.value
        }
    }

    override fun ContentDrawScope.draw() {
        if (skipMotion()) {
            drawContent()
        } else {
            clipRect { this@draw.drawContent() }
        }
    }
}
