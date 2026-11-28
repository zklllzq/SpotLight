package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex

import com.xmankevin.lightspot.ui.unified.captureForDialog
import com.xmankevin.lightspot.ui.unified.glass.LocalUnifiedCardClickGate
import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardClickGate
import com.xmankevin.lightspot.ui.unified.rememberDialogTriggerCenterHolder
import com.xmankevin.lightspot.ui.unified.trackDialogTriggerCenter
internal fun shouldComposeInteractiveChromePressGlow(
    pressGlowEnabled: Boolean,
    fingerDown: Boolean,
    releaseAnimProgress: Float,
    awaitingFirstGlowPresentation: Boolean = false,
): Boolean = pressGlowEnabled &&
    (fingerDown || releaseAnimProgress >= 0f || awaitingFirstGlowPresentation)

/**
 * PressGlow 组合策略：出现时钟统一；密集页仍可按需挂载。
 */
enum class InteractiveChromePressGlowComposition {
    /** 常驻组合（底栏 / 菜单 / 左栏 / 默认 Host），与按钮一致。 */
    Resident,
    /** 仅按压/消散组合（密集 Tag）；[rememberInteractiveChromePressReveal] 仍保证挂上后从 0 播。 */
    WhenActive,
}

/**
 * 光晕「出现」唯一揭示进度：按下必 [snap] 0 再播到 1（[UnifiedInteractiveChromeGlowPressInMs]）。
 * [keepRevealing]：首次 HDR 帧尚未画出时松手，继续播起势，禁止把 reveal 瞬间打到 0 导致点击光晕空档。
 * 禁止依赖「晚挂载的 animateFloatAsState(target=1) 初始即 1」。
 */
@Composable
internal fun rememberInteractiveChromePressReveal(
    fingerDown: Boolean,
    keepRevealing: Boolean = false,
): Float {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fingerDown, keepRevealing) {
        when {
            fingerDown -> {
                anim.snapTo(0f)
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = UnifiedInteractiveChromeGlowPressInMs,
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
            keepRevealing -> {
                if (anim.value < 1f) {
                    val remainingMs = ((1f - anim.value) * UnifiedInteractiveChromeGlowPressInMs)
                        .toInt()
                        .coerceAtLeast(1)
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = remainingMs,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
            else -> anim.snapTo(0f)
        }
    }
    return anim.value
}

/** 顶/底缘打光 + 按压光晕（叠在 frosted / solid 底之上）。 */
@Composable
fun BoxScope.UnifiedInteractiveChromeOverlays(
    state: UnifiedInteractiveChromeState,
    shape: Shape,
    spec: UnifiedInteractiveChromeSpec,
    enabled: Boolean = true,
    onGradientChrome: Boolean = false,
    pivotEnabled: Boolean = true,
    pressGlowComposition: InteractiveChromePressGlowComposition =
        InteractiveChromePressGlowComposition.Resident,
) {
    if (!enabled) return
    @Composable
    fun BoxScope.layers() {
        if (spec.edgeLighting) {
            UnifiedButtonEdgeLightingOverlay(
                shape = shape,
                onGradientChrome = onGradientChrome,
                strength = spec.edgeLightingStrength,
            )
        }
        val composePressGlow = when (pressGlowComposition) {
            InteractiveChromePressGlowComposition.Resident -> spec.pressGlow
            InteractiveChromePressGlowComposition.WhenActive -> shouldComposeInteractiveChromePressGlow(
                pressGlowEnabled = spec.pressGlow,
                fingerDown = state.isFingerDown,
                releaseAnimProgress = state.releaseAnimProgress,
                awaitingFirstGlowPresentation = state.awaitingFirstGlowPresentation,
            )
        }
        if (composePressGlow) {
            UnifiedInteractiveChromePressGlow(
                state = state,
                shape = shape,
                onGradientChrome = onGradientChrome,
                spec = spec,
                pivotEnabled = pivotEnabled,
            )
        }
    }
    if (spec.confineGlowToHostShape) {
        Box(Modifier.matchParentSize().clip(shape)) {
            layers()
        }
    } else {
        layers()
    }
}

@Composable
fun BoxScope.UnifiedInteractiveChromeTouchOverlay(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    enabled: Boolean,
    onClick: () -> Unit,
    layout: UnifiedInteractiveChromeLayoutHandle,
    contentOriginInGesture: () -> Offset = { Offset.Zero },
    onLongClick: (() -> Unit)? = null,
    cardClickGate: UnifiedCardClickGate? = LocalUnifiedCardClickGate.current,
) {
    if (!enabled) return
    val triggerCenter = rememberDialogTriggerCenterHolder()
    val (stableOnClick, stableOnLongClick) = rememberStableInteractionHandlers(onClick, onLongClick)
    val anchoredClick = remember(stableOnClick, triggerCenter) {
        {
            triggerCenter.captureForDialog()
            stableOnClick()
        }
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .trackDialogTriggerCenter(triggerCenter)
            .zIndex(4f)
            .unifiedInteractiveChromeTapGestures(
                state = state,
                spec = spec,
                enabled = true,
                onClick = anchoredClick,
                layout = layout,
                contentOriginInGesture = contentOriginInGesture,
                onLongClick = stableOnLongClick,
                cardClickGate = cardClickGate,
            ),
    )
}

/** @see UnifiedInteractiveChromeTouchOverlay */
@Composable
fun BoxScope.UnifiedInteractiveChromeTouchOverlay(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    enabled: Boolean,
    onClick: () -> Unit,
    contentSize: () -> IntSize,
    screenSizePx: () -> IntSize,
    contentOriginInGesture: () -> Offset = { Offset.Zero },
    onLongClick: (() -> Unit)? = null,
    cardClickGate: UnifiedCardClickGate? = LocalUnifiedCardClickGate.current,
) {
    if (!enabled) return
    val triggerCenter = rememberDialogTriggerCenterHolder()
    val (stableOnClick, stableOnLongClick) = rememberStableInteractionHandlers(onClick, onLongClick)
    val anchoredClick = remember(stableOnClick, triggerCenter) {
        {
            triggerCenter.captureForDialog()
            stableOnClick()
        }
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .trackDialogTriggerCenter(triggerCenter)
            .zIndex(4f)
            .unifiedInteractiveChromeTapGestures(
                state = state,
                enabled = true,
                onClick = anchoredClick,
                onLongClick = stableOnLongClick,
                contentSize = contentSize,
                screenSizePx = screenSizePx,
                contentOriginInGesture = contentOriginInGesture,
                deformKind = spec.deformKind,
                suppressHorizontalDeform = spec.suppressHorizontalOverflowDeform,
                suppressVerticalTranslation = spec.suppressVerticalTranslation,
                cardClickGate = cardClickGate,
            ),
    )
}
