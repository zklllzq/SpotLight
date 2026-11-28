package com.xmankevin.lightspot.ui.unified

import android.os.SystemClock
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.backdropBlurRenderEffect

/**
 * 弹窗进场：方案稿 3.3 的弹簧。
 * CSS 是 460ms 的 `cubic-bezier(.34, 1.56, .64, 1)`（控制点超过 1，会过冲再回到终点）。
 * 缩放地板仍是 0.85。遮罩淡入淡出仍用 [DialogOverlayAnimMs]（280ms），不跟这根弹簧过冲。
 */
internal const val UnifiedDialogEnterMotionMs = 460

/** 进场位移 =（触发点中心 − 弹窗所在窗口中心）× 这个比例，再随进度收到 0。 */
internal const val UnifiedDialogTriggerOffsetFraction = 0.22f

/** 弹窗或面板打开时，背后页面缩到这个比例。原点在页面正中。 */
internal const val UnifiedDialogBehindPageScale = 0.97f

internal const val UnifiedDialogBehindPagePivotFractionX = 0.5f
internal const val UnifiedDialogBehindPagePivotFractionY = 0.5f

internal val UnifiedDialogEnterEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** 背后页面缩放：收到 0.97 后停住，不跟着卡片弹簧过冲。 */
internal val UnifiedDialogBehindPageEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

internal val UnifiedDialogEnterMotionSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = UnifiedDialogEnterMotionMs, easing = UnifiedDialogEnterEasing)

internal val UnifiedDialogBehindPageMotionSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = UnifiedDialogEnterMotionMs, easing = UnifiedDialogBehindPageEasing)

internal fun dialogCardScale(
    motion: Float,
    floor: Float = UnifiedDialogContentScaleFloor,
): Float = floor + (1f - floor) * motion

internal fun dialogBehindPageScale(progress: Float): Float {
    val settled = progress.coerceIn(0f, 1f)
    return 1f - (1f - UnifiedDialogBehindPageScale) * settled
}

/** 面板和弹窗各自把页面收到 0.97，两件事同时发生时倍率相乘。 */
internal fun stackedBehindPageScale(dialogProgress: Float, panelProgress: Float): Float =
    dialogBehindPageScale(dialogProgress) * dialogBehindPageScale(panelProgress)

/**
 * 进度 0：朝触发点偏 [UnifiedDialogTriggerOffsetFraction]。
 * 进度 1：回到窗口中心。进度超过 1（弹簧过冲）时略微越过中心。
 */
internal fun dialogEnterTranslationPx(
    triggerCenterInWindow: Offset?,
    overlayCenterInWindow: Offset,
    motion: Float,
): Offset {
    val trigger = triggerCenterInWindow ?: return Offset.Zero
    if (trigger == Offset.Unspecified || overlayCenterInWindow == Offset.Unspecified) {
        return Offset.Zero
    }
    val remain = 1f - motion
    return Offset(
        x = (trigger.x - overlayCenterInWindow.x) * UnifiedDialogTriggerOffsetFraction * remain,
        y = (trigger.y - overlayCenterInWindow.y) * UnifiedDialogTriggerOffsetFraction * remain,
    )
}

/**
 * 退场中的发布是否要丢掉。
 * - 同一张弹窗正在退场时，SideEffect 再把 scrimExpanded 写成 true 会把动画拉回去。
 * - 退场已经清掉 entry 之后，还挂着的 Host 会再塞一条 scrimExpanded=false，下一次打开就被这条堵住。
 * - 新弹窗已经展开时，上一张的退场发布不能把它盖掉。
 */
internal fun dialogRepublishBlocked(
    hasCurrent: Boolean,
    sameOwner: Boolean,
    currentExpanded: Boolean,
    nextExpanded: Boolean,
    exitSettled: Boolean,
): Boolean {
    if (!hasCurrent && exitSettled && !nextExpanded) return true
    if (hasCurrent && sameOwner && !currentExpanded && nextExpanded && !exitSettled) return true
    if (hasCurrent && !sameOwner && currentExpanded && !nextExpanded) return true
    return false
}

/** 最近一次成功点击的控件中心（窗口坐标）。弹窗进场读一次就清掉，避免下一张误用。 */
internal object DialogTriggerAnchorStore {
    private var centerX = Float.NaN
    private var centerY = Float.NaN
    private var atElapsedMs = 0L

    fun capture(center: Offset) {
        if (center == Offset.Unspecified || center.x.isNaN() || center.y.isNaN()) return
        centerX = center.x
        centerY = center.y
        atElapsedMs = SystemClock.elapsedRealtime()
    }

    fun takeIfRecent(maxAgeMs: Long = 400L): Offset? {
        val x = centerX
        val y = centerY
        val at = atElapsedMs
        centerX = Float.NaN
        centerY = Float.NaN
        if (x.isNaN() || y.isNaN()) return null
        if (SystemClock.elapsedRealtime() - at > maxAgeMs) return null
        return Offset(x, y)
    }
}

internal class DialogTriggerCenterStore {
    var center: Offset = Offset.Unspecified
    var coordinates: androidx.compose.ui.layout.LayoutCoordinates? = null
}

@Composable
internal fun rememberDialogTriggerCenterHolder(): DialogTriggerCenterStore =
    remember { DialogTriggerCenterStore() }

internal fun Modifier.trackDialogTriggerCenter(holder: DialogTriggerCenterStore): Modifier =
    onGloballyPositioned { coordinates ->
        holder.center = coordinates.boundsInWindow().center
        holder.coordinates = coordinates
    }

/** 记下弹窗触发点；同时把这个控件记为页的长出源（这次点击已被外层卡片记过时不覆盖）。 */
internal fun DialogTriggerCenterStore.captureForDialog() {
    DialogTriggerAnchorStore.capture(center)
    FluxGrowOriginStore.captureControl(coordinates)
}

/** 弹窗背后的页面缩放。进度为 0 时不套变换。只在绘制里读进度，避免每帧重组。 */
internal fun DrawScope.drawWithDialogBehindPageScale(
    dialogProgress: Float,
    panelProgress: Float,
    draw: DrawScope.() -> Unit,
) {
    val scale = stackedBehindPageScale(dialogProgress, panelProgress)
    if (scale >= 0.999f) {
        draw()
        return
    }
    scale(
        scaleX = scale,
        scaleY = scale,
        pivot = Offset(
            x = size.width * UnifiedDialogBehindPagePivotFractionX,
            y = size.height * UnifiedDialogBehindPagePivotFractionY,
        ),
    ) {
        draw()
    }
}

/**
 * 画在首页快照外面的整页（竖屏资讯等）。弹窗或面板打开时才挂图层：
 * 模糊跟弹窗遮罩，缩放跟面板拉起进度和弹窗进度的乘积。平时不挂图层，避免资讯滚动多一张离屏缓冲。
 */
@Composable
internal fun Modifier.behindOverlayPageBackdrop(): Modifier {
    val host = LocalOverlayBackdropHost.current ?: return this
    val sessionActive by host.overlaySessionActive
    if (!sessionActive) return this
    return graphicsLayer {
        val scale = stackedBehindPageScale(
            dialogProgress = host.dialogBehindPageProgress.value,
            panelProgress = host.panelBlurIntensity.value,
        )
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(
            pivotFractionX = UnifiedDialogBehindPagePivotFractionX,
            pivotFractionY = UnifiedDialogBehindPagePivotFractionY,
        )
        val blur = maxOf(host.dialogBlurIntensity.value, host.panelBlurIntensity.value)
        renderEffect = backdropBlurRenderEffect(blur, this)
    }
}
