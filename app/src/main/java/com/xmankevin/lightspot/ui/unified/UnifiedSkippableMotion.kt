package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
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
    /** 尺寸变了，或动画被打断后还没到终值：从当前尺寸形变到新尺寸。 */
    Animate,
    /** 形变进行中且目标未变：沿用动画当前尺寸。 */
    Follow,
}

/** [skipMotion] 只在尺寸变化或形变进行中才求值，静止卡片不观察滑动状态。 */
internal fun resolveContentSizeStep(
    targetChanged: Boolean,
    running: Boolean,
    atTarget: Boolean = true,
    skipMotion: () -> Boolean,
): ContentSizeStep = when {
    !targetChanged && !running && atTarget -> ContentSizeStep.Settled
    skipMotion() -> ContentSizeStep.Snap
    targetChanged || !atTarget -> ContentSizeStep.Animate
    else -> ContentSizeStep.Follow
}

/**
 * 与 [androidx.compose.animation.animateContentSize] 同效（左上对齐、形变期裁切到动画尺寸），
 * 但「是否跳过」在测量 / 绘制阶段按 [skipMotion] 实时判断：
 * 跳过时立即到终值、中止进行中的形变且不裁切，等同于移除 animateContentSize；
 * 不跳过时按 [animationSpec] 形变。滑动状态翻转只影响正在形变的卡片测量与各卡绘制，不触发重组。
 *
 * 测量与官方 animateContentSize 同一口径：lookahead 报终值，approach 用 lookahead 约束测内容，
 * 再从当前动画尺寸形变到 lookahead 终值。动画数据走 Snapshot state，尺寸每帧变化才能推动列表重测。
 * [skipMotion] 换新实例时只在原节点上更新，不重建节点，进行中的高度动画不会被拆掉。
 */
internal fun Modifier.unifiedSkippableContentSize(
    animationSpec: FiniteAnimationSpec<IntSize>,
    skipMotion: () -> Boolean,
): Modifier = this then SkippableContentSizeElement(animationSpec, skipMotion)

private val InvalidContentSize = IntSize(Int.MIN_VALUE, Int.MIN_VALUE)

private val IntSize.isValidContentSize: Boolean
    get() = this != InvalidContentSize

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
    private var animatable by mutableStateOf<Animatable<IntSize, AnimationVector2D>?>(null)
    private var sizeJob: Job? = null
    private var lookaheadSize: IntSize = InvalidContentSize
    private var lookaheadConstraints: Constraints = Constraints()
    private var lookaheadConstraintsAvailable: Boolean = false

    override fun onAttach() {
        lookaheadSize = InvalidContentSize
        lookaheadConstraintsAvailable = false
    }

    override fun onDetach() {
        clearAnimationState()
    }

    override fun onReset() {
        clearAnimationState()
    }

    private fun clearAnimationState() {
        sizeJob?.cancel()
        sizeJob = null
        animatable = null
        lookaheadSize = InvalidContentSize
        lookaheadConstraintsAvailable = false
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ) = measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ) = measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ) = measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ) = measurable.maxIntrinsicHeight(width)

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = if (isLookingAhead) {
            lookaheadConstraints = constraints
            lookaheadConstraintsAvailable = true
            measurable.measure(constraints)
        } else {
            measurable.measure(
                if (lookaheadConstraintsAvailable) lookaheadConstraints else constraints,
            )
        }
        val measured = IntSize(placeable.width, placeable.height)
        val size = if (isLookingAhead) {
            lookaheadSize = measured
            measured
        } else {
            val target = if (lookaheadSize.isValidContentSize) lookaheadSize else measured
            constraints.constrain(animatedSize(target))
        }
        return layout(size.width, size.height) { placeable.place(0, 0) }
    }

    private fun animatedSize(target: IntSize): IntSize {
        val anim = animatable
        if (anim == null) {
            animatable = Animatable(target, IntSize.VectorConverter, IntSize(1, 1))
            return target
        }
        val step = resolveContentSizeStep(
            targetChanged = target != anim.targetValue,
            running = anim.isRunning,
            atTarget = target == anim.value,
            skipMotion = skipMotion,
        )
        return when (step) {
            ContentSizeStep.Settled -> target
            ContentSizeStep.Snap -> {
                sizeJob?.cancel()
                sizeJob = coroutineScope.launch { anim.snapTo(target) }
                target
            }
            ContentSizeStep.Animate -> {
                sizeJob?.cancel()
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
