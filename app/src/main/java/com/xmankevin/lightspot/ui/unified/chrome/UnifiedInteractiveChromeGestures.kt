package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardChildLongPressSuppressPaddingMs
import com.xmankevin.lightspot.ui.unified.glass.UnifiedCardClickGate
@Composable
fun Modifier.unifiedInteractiveChromePanelHitZone(
    key: Any,
    enabled: Boolean = true,
    onActivate: () -> Unit,
): Modifier {
    val registry = LocalUnifiedInteractiveChromePanelHitRegistry.current ?: return this
    val panelRoot = LocalUnifiedInteractiveChromePanelRootCoordinates.current
    val activateLatest = rememberUpdatedState(onActivate)
    val enabledLatest = rememberUpdatedState(enabled)
    var zoneCoords by remember(key) { mutableStateOf<LayoutCoordinates?>(null) }

    fun syncZone() {
        val coords = zoneCoords
        val root = panelRoot
        val rect = if (enabledLatest.value) {
            coords?.toRectInRootOrNull(root)
        } else {
            null
        }
        if (rect != null) {
            registry.updateZone(key, rect) { activateLatest.value() }
        } else {
            registry.removeZone(key)
        }
    }

    // enabled / panelRoot / 坐标任一就绪或变化时重同步（不依赖 positioned 再次回调）
    SideEffect { syncZone() }

    DisposableEffect(key, registry) {
        onDispose { registry.removeZone(key) }
    }

    // 始终挂定位：与 enabled 无关，避免「先 disabled 再 enabled」采不到坐标
    return this.onGloballyPositioned { coords ->
        zoneCoords = coords
        syncZone()
    }
}

/**
 * 稳定点击回调：避免播放进度等高频重组导致 [pointerInput] 因 onClick 引用变化而重启、按压态泄漏。
 */
@Composable
internal fun rememberStableInteractionHandlers(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Pair<() -> Unit, (() -> Unit)?> {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val stableOnClick = remember { { currentOnClick() } }
    val stableOnLongClick: () -> Unit = remember { { currentOnLongClick?.invoke() } }
    return stableOnClick to if (onLongClick != null) stableOnLongClick else null
}

/**
 * 统一 chrome 手势层：按压/拖拽期间更新触点归一化坐标与 [UnifiedInteractiveChromeState.glowCenterNormalized]，
 * 拖出时联动形变；松手触发光晕消散。接入 [UnifiedInteractiveChromeHost] 或自行配对 [UnifiedInteractiveChromePressGlow] 即可跟手。
 */
fun Modifier.unifiedInteractiveChromeTapGestures(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    enabled: Boolean,
    onClick: () -> Unit,
    layout: UnifiedInteractiveChromeLayoutHandle,
    contentOriginInGesture: () -> Offset = { Offset.Zero },
    onLongClick: (() -> Unit)? = null,
    cardClickGate: UnifiedCardClickGate? = null,
): Modifier = unifiedInteractiveChromeTapGestures(
    state = state,
    enabled = enabled,
    onClick = onClick,
    onLongClick = onLongClick,
    contentSize = layout::contentSize,
    screenSizePx = { layout.screenSizePx },
    contentOriginInGesture = contentOriginInGesture,
    deformKind = spec.deformKind,
    suppressHorizontalDeform = spec.suppressHorizontalOverflowDeform,
    suppressVerticalTranslation = spec.suppressVerticalTranslation,
    cardClickGate = cardClickGate,
)

fun Modifier.unifiedInteractiveChromeTapGestures(
    state: UnifiedInteractiveChromeState,
    enabled: Boolean,
    onClick: () -> Unit,
    contentSize: () -> IntSize,
    screenSizePx: () -> IntSize,
    deformKind: UnifiedInteractiveChromeDeformKind,
    contentOriginInGesture: () -> Offset = { Offset.Zero },
    onLongClick: (() -> Unit)? = null,
    /** 位于 [UnifiedCard] 内时传入，消费点击后抑制卡片 onClick。 */
    cardClickGate: UnifiedCardClickGate? = null,
    suppressHorizontalDeform: Boolean = false,
    suppressVerticalTranslation: Boolean = false,
): Modifier {
    if (!enabled) return this
    return pointerInput(
        state,
        deformKind,
        cardClickGate,
        suppressHorizontalDeform,
        suppressVerticalTranslation,
    ) {
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            // 不 consume down：LazyRow / scrollable 才能接手横滑；仅在位移时 consume。
            val down = awaitFirstDown(requireUnconsumed = false)
            // 盖住系统长按超时：避免卡片 onLongPress 在子按钮按压期误触发
            cardClickGate?.suppress(
                durationMs = longPressTimeout + UnifiedCardChildLongPressSuppressPaddingMs,
            )
            val downPos = down.position
            var lastPos = downPos
            var completedGesture = false
            var longPressFired = false
            // 按住达到系统长按阈值即触发（不必等抬手），并立刻松手形变回弹；逾界横滑取消长按。
            val longPressJob = if (onLongClick != null) {
                state.scaleState.scope.launch {
                    delay(longPressTimeout)
                    if (!longPressFired) {
                        longPressFired = true
                        state.scaleState.isPressed = false
                        state.triggerReleaseRipple()
                        onLongClick()
                    }
                }
            } else {
                null
            }
            try {
                state.resetGlowMotionTrail()
                state.resetDeformScale()
                state.scaleState.isPressed = true
                val size = state.contentSizePx.takeIf { it.width > 0 } ?: contentSize()
                val screen = screenSizePx()
                val origin = contentOriginInGesture()
                state.updateContentSize(size)
                state.updateTouchNormalized(
                    normalizeTouchInContent(downPos, size, origin),
                )
                state.updateDeformFromFinger(
                    fingerLocalPx = localPositionInContent(downPos, size, origin),
                    contentSize = size,
                    screenSizePx = screen,
                    kind = deformKind,
                    suppressHorizontalDeform = suppressHorizontalDeform,
                    suppressVerticalTranslation = suppressVerticalTranslation,
                )

                var released = false
                while (!released) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.pressed) {
                        if (change.positionChange() != Offset.Zero) {
                            change.consume()
                        }
                        lastPos = change.position
                        if ((lastPos - downPos).getDistance() > touchSlop) {
                            longPressJob?.cancel()
                            state.enableGlowMotionTrail()
                        }
                        if (longPressFired) {
                            // 菜单已弹出：不再跟手形变，等抬手结束手势
                            continue
                        }
                        val currentSize = state.contentSizePx.takeIf { it.width > 0 } ?: contentSize()
                        val currentScreen = screenSizePx()
                        val currentOrigin = contentOriginInGesture()
                        state.updateContentSize(currentSize)
                        state.updateTouchNormalized(
                            normalizeTouchInContent(lastPos, currentSize, currentOrigin),
                        )
                        state.updateDeformFromFinger(
                            fingerLocalPx = localPositionInContent(lastPos, currentSize, currentOrigin),
                            contentSize = currentSize,
                            screenSizePx = currentScreen,
                            kind = deformKind,
                            suppressHorizontalDeform = suppressHorizontalDeform,
                            suppressVerticalTranslation = suppressVerticalTranslation,
                        )
                    } else {
                        // 须在本次分发内消费：否则祖先 clickable（首页「点空白清焦点」）会把点按钮当点空白，清掉输入框焦点。
                        if (unifiedChromeTapConsumesRelease(longPressFired, (lastPos - downPos).getDistance(), touchSlop)) {
                            change.consume()
                        }
                        released = true
                    }
                }
                completedGesture = true
            } finally {
                longPressJob?.cancel()
                if (!longPressFired) {
                    state.scaleState.isPressed = false
                }
            }

            if (!completedGesture) {
                state.releaseAnimProgress = -1f
                return@awaitEachGesture
            }

            if (longPressFired) {
                cardClickGate?.suppress()
                return@awaitEachGesture
            }

            state.triggerReleaseRipple()

            val moved = (lastPos - downPos).getDistance()
            if (moved < touchSlop) {
                cardClickGate?.suppress()
                state.scaleState.scope.launch {
                    delay(InteractiveChipScaleHoldAfterReleaseMs)
                    withFrameNanos { }
                    onClick()
                }
            }
        }
    }
}

/** 松手时本手势是否认领（点击或长按）：认领即消费抬起，祖先 clickable 不再触发；滑动松手不消费，交还滚动容器。 */
internal fun unifiedChromeTapConsumesRelease(longPressFired: Boolean, movedPx: Float, touchSlop: Float): Boolean =
    longPressFired || movedPx < touchSlop

/**
 * 松手是否触发选中（v14810 优化9）：
 * 底栏/Rail 的拖动选择是特性（suppressAfterScroll=false 不抑制）；
 * 菜单等滚动容器（suppressAfterScroll=true）位移超 touchSlop 视为滚动翻找，松手不选中。
 */
internal fun shouldActivateOnRelease(
    displacementPx: Float,
    touchSlopPx: Float,
    suppressAfterScroll: Boolean,
): Boolean {
    if (!suppressAfterScroll) return true
    return displacementPx <= touchSlopPx
}

/**
 * 底板级跟手：Initial pass 采样手指位置并更新光晕/形变（不消费事件、不挡滚动）；
 * 跟踪热区预选中并在跨热区时触发质感振动；松手时在 [hitRegistry] 内命中并触发对应选项。
 */
fun Modifier.unifiedInteractiveChromePanelPointerTracker(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    layout: UnifiedInteractiveChromeLayoutHandle,
    enabled: Boolean,
    hitRegistry: UnifiedInteractiveChromePanelHitRegistry?,
    onPreviewedHitKeyChanged: ((Any?) -> Unit)? = null,
    /** 菜单等滚动容器置 true：主手势为滚动（位移超 touchSlop）时松手不触发选中。 */
    suppressActivateAfterScroll: Boolean = false,
): Modifier {
    if (!enabled) return this
    return pointerInput(state, spec, layout, hitRegistry, onPreviewedHitKeyChanged, suppressActivateAfterScroll) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val downPos = down.position
            state.resetGlowMotionTrail()
            state.resetDeformScale()
            state.scaleState.isPressed = true
            updateInteractiveChromePanelFingerState(state, spec, layout, downPos)
            var lastPreviewKey: Any? = hitRegistry?.hitTestKey(downPos)
            hitRegistry?.previewedKey = lastPreviewKey
            onPreviewedHitKeyChanged?.invoke(lastPreviewKey)

            var released = false
            var lastPos = downPos
            var lastDeformUptimeMs = 0L
            while (!released) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.pressed) {
                    lastPos = change.position
                    val uptime = change.uptimeMillis
                    if (uptime - lastDeformUptimeMs >= InteractiveChromeDeformMinFrameIntervalMs) {
                        lastDeformUptimeMs = uptime
                        updateInteractiveChromePanelFingerState(state, spec, layout, lastPos)
                    }
                    val nextKey = hitRegistry?.hitTestKey(lastPos)
                    if ((lastPos - downPos).getDistance() > viewConfiguration.touchSlop) {
                        state.enableGlowMotionTrail()
                    }
                    if (nextKey != lastPreviewKey) {
                        lastPreviewKey = nextKey
                        hitRegistry?.previewedKey = nextKey
                        onPreviewedHitKeyChanged?.invoke(nextKey)
                    }
                } else {
                    updateInteractiveChromePanelFingerState(state, spec, layout, lastPos)
                    released = true
                }
            }

            state.scaleState.isPressed = false
            state.triggerReleaseRipple()
            // 须先 activate（如 Rail/底栏 pendingIndex→选中）再清预选：
            // 若先 clearPreview，非当前 TAB 会经历 预选→未选中闪一下→选中，与松手光晕叠成「抖两下」。
            val activate = hitRegistry?.hitTest(lastPos)
            val mayActivate = shouldActivateOnRelease(
                displacementPx = (lastPos - downPos).getDistance(),
                touchSlopPx = viewConfiguration.touchSlop,
                suppressAfterScroll = suppressActivateAfterScroll,
            )
            if (!mayActivate) {
                android.util.Log.i("ChromePanelHit", "suppress activate after scroll pos=$lastPos")
            } else if (activate == null) {
                android.util.Log.w(
                    "ChromePanelHit",
                    "miss pos=$lastPos previewWas=$lastPreviewKey (panel glow≠hitZone)",
                )
            } else {
                android.util.Log.i("ChromePanelHit", "hit pos=$lastPos key=$lastPreviewKey")
            }
            if (mayActivate) activate?.invoke()
            hitRegistry?.clearPreview()
            onPreviewedHitKeyChanged?.invoke(null)
        }
    }
}

internal fun updateInteractiveChromePanelFingerState(
    state: UnifiedInteractiveChromeState,
    spec: UnifiedInteractiveChromeSpec,
    layout: UnifiedInteractiveChromeLayoutHandle,
    position: Offset,
) {
    val size = layout.contentSize()
    // 禁形变时仍更新触点，供按压光晕跟手
    state.updateContentSize(size)
    state.updateTouchNormalized(normalizeTouchInContent(position, size, Offset.Zero))
    if (spec.suppressPressTransform) {
        state.syncGlowCenterToTouch()
        return
    }
    val screen = layout.screenSizePx
    var fingerLocal = localPositionInContent(position, size, Offset.Zero)
    if (spec.suppressHorizontalOverflowDeform && size.width > 0) {
        fingerLocal = fingerLocal.copy(
            x = fingerLocal.x.coerceIn(0f, size.width.toFloat()),
        )
    }
    state.updateDeformFromFinger(
        fingerLocalPx = fingerLocal,
        contentSize = size,
        screenSizePx = screen,
        kind = spec.deformKind,
        suppressHorizontalDeform = spec.suppressHorizontalOverflowDeform,
        suppressVerticalTranslation = spec.suppressVerticalTranslation,
    )
}

/**
 * 多选项热区切换的质感短振：API 30+ 用 Composition（Click + Tick），否则预定义 / 短脉冲。
 * 仅在预选中 key 变为非 null（进入新热区）时由 [UnifiedInteractiveChromePanelHost] 调用。
 */
internal fun performUnifiedInteractiveChromePreviewHaptic(context: Context) {
    val vibrator = resolveVibrator(context) ?: return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        @Suppress("DEPRECATION")
        vibrator.vibrate(18)
        return
    }
    val effect = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK,
            ) -> {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.52f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.38f, 10)
                .compose()
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        }
        else -> {
            VibrationEffect.createOneShot(18, 120)
        }
    }
    vibrator.vibrate(effect)
}

/**
 * 统一开关切换的微震动：开/关同一套轻 Tick，方案 B/C 共用。
 * 优先 Composition TICK；Q–R 用预定义 TICK；更低 API 短脉冲。
 */
internal fun performUnifiedSwitchToggleHaptic(context: Context) {
    val vibrator = resolveVibrator(context) ?: return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        @Suppress("DEPRECATION")
        vibrator.vibrate(12)
        return
    }
    val effect = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) -> {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                .compose()
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
        else -> {
            VibrationEffect.createOneShot(12, 80)
        }
    }
    vibrator.vibrate(effect)
}

/**
 * 长按弹出统一菜单时的高质量微震动：Click + 短延迟 Tick（与预选中同档质感）。
 * 标签回弹由手势层在触发 [onLongClick] 前先清 isPressed 完成。
 */
internal fun performUnifiedMenuOpenHaptic(context: Context) {
    performUnifiedInteractiveChromePreviewHaptic(context)
}

private fun resolveVibrator(context: Context): Vibrator? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(VibratorManager::class.java) ?: return null
        manager.defaultVibrator.takeIf { it.hasVibrator() }
    } else {
        @Suppress("DEPRECATION")
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrator?.takeIf { it.hasVibrator() }
    }
}

/** 外层 graphicsLayer：按压缩放 + 拖出形变 + 位移，并在形变期间抬升绘制层级。
 * 形变枢轴取按压原点（归一化），使拉伸沿拖出方向偏置，避免中心缩放导致「两边同时鼓」。
 */
