package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import com.xmankevin.lightspot.ui.adaptive.extendStartUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.insetStartUnderNavigationRail
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy

/** 方案稿 `.a-pg` transform：500ms / `--sp`（cubic .34,1.56,.64,1）。 */
fun columnSwitchSpec(): AnimationSpec<Float> =
    tween(FluxFrameMotionPolicy.COLUMN_SWITCH_MS, easing = FluxEasingOvershoot)

/** 没参与这一跳的栏目直接到位，避免从中间那一栏穿过去。 */
fun columnSwitchSpec(participate: Boolean): AnimationSpec<Float> =
    if (participate) columnSwitchSpec() else snap()

/** 长出层外壳：透明度与几何由 [fluxBoundsGrow] / [fluxPaneRole] 驱动，这里只把层留到动画播完。 */
fun fluxDetailEnter(): EnterTransition = fluxGrowHoldEnter()

fun fluxDetailExit(): ExitTransition = fluxGrowHoldExit()

/** [fade] 非 null 时透明度按时间走（[rememberFluxTabFade]），不再跟位移挂钩。 */
fun Modifier.fluxColumnPose(
    offset: Float,
    vertical: Boolean,
    span: Float = 1f,
    shown: Boolean = true,
    fade: Animatable<Float, AnimationVector1D>? = null,
): Modifier = graphicsLayer {
    val pose = FluxFrameMotionPolicy.tabPose(offset, vertical, span, shown)
    if (vertical) {
        translationY = pose.travelDp * density
    } else {
        translationX = pose.travelDp * density
    }
    scaleX = pose.scale
    scaleY = pose.scale
    alpha = if (fade != null && shown) fade.value else pose.alpha
}

/**
 * 大屏左栏只在栏内上下移动。不缩放栏本身，避免栏的右缘离开分割线。
 */
fun Modifier.fluxPadParentTravel(
    offset: Float,
    span: Float = 1f,
    shown: Boolean = true,
    fade: Animatable<Float, AnimationVector1D>? = null,
    /** 子栏两页对切：页面保持不透明，避免淡出后露出空页和压暗。 */
    keepOpaque: Boolean = false,
    /**
     * 本栏内容伸进左栏带（横屏父栏的列表、筛选行、顶板）。
     * 换栏位移期间这一段要跟着走，不能被本栏边界裁掉。
     */
    underNavigationRail: Boolean = false,
): Modifier {
    fun GraphicsLayerScope.travel(applyScale: Boolean) {
        val pose = FluxFrameMotionPolicy.tabPose(offset, vertical = true, span, shown)
        translationY = pose.travelDp * density
        if (applyScale) {
            scaleX = pose.scale
            scaleY = pose.scale
        }
        alpha = when {
            keepOpaque -> 1f
            fade != null && shown -> fade.value
            else -> pose.alpha
        }
        // 静止时不裁：左栏卡片左滑露出的按钮、玻璃背板贴分割线的采样都要画出本层。
        clip = pose.travelDp != 0f
    }
    if (!underNavigationRail) return graphicsLayer { travel(applyScale = true) }
    // 半透明时渲染层按图层自身边界开离屏缓冲，边界外的内容在淡入淡出期间整段不画。
    // 位移/透明度/裁切这一层向 start 多占左栏宽，伸进左栏的部分才跟着换栏走；
    // 缩放留在内层，轴心仍是本栏中心。
    return this
        .extendStartUnderNavigationRail(true)
        .graphicsLayer { travel(applyScale = false) }
        .insetStartUnderNavigationRail(true)
        .graphicsLayer {
            val scale = FluxFrameMotionPolicy.tabPose(offset, vertical = true, span, shown).scale
            scaleX = scale
            scaleY = scale
        }
}

/** 父栏换栏透明度（方案稿 `.a-pg`）：换走 160ms，换来 60ms 后 220ms，std。 */
@Composable
fun rememberFluxTabFade(selected: Boolean): Animatable<Float, AnimationVector1D> {
    val fade = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) {
        if (selected) {
            fade.animateTo(
                1f,
                tween(FluxFrameMotionPolicy.TAB_FADE_IN_MS, FluxFrameMotionPolicy.TAB_FADE_IN_DELAY_MS, FluxEasingStandard),
            )
        } else {
            fade.animateTo(0f, tween(FluxFrameMotionPolicy.TAB_FADE_OUT_MS, easing = FluxEasingStandard))
        }
    }
    return fade
}

/**
 * 大屏右栏换栏透明度：有层时按方案稿 `.a-lay`（换走 200ms / 换回 80ms），
 * 空着只有灯时按 `.a-lamp`（300ms）。[empty] 由右栏内容在组合后写回。
 */
@Composable
fun rememberFluxPaneFade(
    selected: Boolean,
    empty: androidx.compose.runtime.State<Boolean>? = null,
): Animatable<Float, AnimationVector1D> {
    val fade = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) {
        val lamp = empty?.value == true
        val ms = when {
            lamp -> FluxFrameMotionPolicy.LAMP_FADE_MS
            selected -> FluxFrameMotionPolicy.PAD_RIGHT_FADE_IN_MS
            else -> FluxFrameMotionPolicy.PAD_RIGHT_FADE_MS
        }
        fade.animateTo(if (selected) 1f else 0f, tween(ms, easing = FluxEasingStandard))
    }
    return fade
}

/**
 * 大屏右栏跟父栏走同一段上下位移。不缩放，左缘保持贴着分割线。
 * 透明度仍交给 [fluxPadRightFade]，避免和父栏的淡入淡出乘两次。
 */
fun Modifier.fluxPadChildTravel(
    offset: Float,
    span: Float = 1f,
    shown: Boolean = true,
): Modifier = graphicsLayer {
    val pose = FluxFrameMotionPolicy.tabPose(offset, vertical = true, span, shown)
    translationY = pose.travelDp * density
    clip = pose.travelDp != 0f
}

/** 大屏右栏原地淡入淡出。进度只在绘制里读，不把右栏内容逐帧重组。 */
fun Modifier.fluxPadRightFade(fade: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    alpha = fade.value
}

class FluxLayoutSlotStore {
    var coordinates: LayoutCoordinates? = null
}

/** 从被点的那一块长出 / 缩回（方案稿 `.a-lay` + `.a-in`）。首次组合已打开时直接在位。 */
@Composable
fun Modifier.fluxBoundsGrow(opening: Boolean): Modifier = fluxGrowLayer(rememberFluxGrowState(opening))

/** 盖住父级：与统一弹窗 / 面板背后页面同一套，层数相乘；跟手返回时按进度退回去。 */
@Composable
fun Modifier.fluxParentRecede(
    depth: Int,
    ring: FluxCoverCoordinator? = null,
    reportTo: FluxCoverCoordinator? = null,
): Modifier =
    fluxCovered(
        covered = depth > 0,
        pad = false,
        depth = depth.coerceAtLeast(1),
        ring = ring,
        reportTo = reportTo,
    )
