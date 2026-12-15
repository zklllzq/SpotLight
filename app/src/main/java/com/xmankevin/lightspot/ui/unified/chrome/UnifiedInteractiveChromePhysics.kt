package com.xmankevin.lightspot.ui.unified.chrome
/**
 * [UnifiedInteractiveChrome] 按压物理内核：缩放、液态形变/位移、触点归一化、松手回弹。
 * 对外编排 API（Profile / Host / Panel / 光晕绘制）见 [UnifiedInteractiveChrome.kt]。
 */

import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowGlPrepare
import java.lang.ref.WeakReference
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 轻点时的最小缩放。 */
const val UnifiedInteractiveChromePressedScaleMin = 1.058f

/** 长按渐达的最大缩放（液态玻璃 Q 弹）。 */
const val UnifiedInteractiveChromePressedScaleMax = 1.138f

/** 按压力度 ramp 时长（ms）。 */
const val UnifiedInteractiveChromePressForceRampMs = 200

/**
 * 按压光晕「点亮→照亮」时长（ms）：
 * 先出现触点小光核，再向外扩成光晕（非整坨淡入）。
 * 点击通常短于 320ms，过长起势会让点按几乎看不见光晕。
 */
const val UnifiedInteractiveChromeGlowPressInMs = 140

/**
 * 松手后光晕外扩并消散的时长（ms）。普通点击/按压一律用此值。
 * 起势由 [UnifiedInteractiveChromeState.triggerReleaseRipple] 同步启动（无空档）；
 * 时长只影响「散开可见」的窗口。
 *
 * 仅「源 chrome 即将随下级页卸载」才允许改用
 * [UnifiedInteractiveChromeGlowNavigationReleaseMs]，禁止把本常量改短。
 */
const val UnifiedInteractiveChromeGlowReleaseMs = 640

/**
 * 进下级页时，即将消失的按钮/菜单上的消散时长（ms）。
 * 必须短于典型进入动画，避免旧 chrome 光晕叠进下一页。
 */
const val UnifiedInteractiveChromeGlowNavigationReleaseMs = 240

/**
 * 消散时钟单帧最多推进这么多毫秒。切 TAB 首次进树卡 200–400ms 时，
 * 禁止按墙钟把 640ms 一口气吃掉（观感：顿一下然后瞬间散完）。
 * 16ms 对齐 [InteractiveChromeDeformMinFrameIntervalMs]，流畅帧下总时长仍是 640/240。
 */
internal const val UnifiedInteractiveChromeGlowReleaseMaxFrameDtMs = 16f

/** 松手消散：按封顶后的帧间隔推进，包络仍是线性 0→1。 */
internal fun glowReleaseProgressAfterElapsed(
    fromProgress: Float,
    durationMs: Int,
    elapsedMs: Float,
    maxFrameDtMs: Float = UnifiedInteractiveChromeGlowReleaseMaxFrameDtMs,
): Float {
    if (durationMs <= 0) return 1f
    val dt = elapsedMs.coerceIn(0f, maxFrameDtMs)
    return (fromProgress + dt / durationMs.toFloat()).coerceIn(0f, 1f)
}

/** 松手消散外扩相对「触点到边缘」半径的倍率（略大于 1，便于看清外扩再淡出）。 */
internal const val UnifiedInteractiveChromeGlowReleaseExpandOvershoot = 1.28f

/** 按压光晕满幅半径占「触点到组件边缘」距离的比例（为松手外扩留空间）。 */
private const val PressGlowSpreadStartFactor = 0.34f
private const val PressGlowSpreadGrowFactor = 0.14f

/** 按压起势：触点光核相对边缘半径的比例（先亮这一点，再扩成光晕）。 */
internal const val UnifiedInteractiveChromeGlowPressCoreSpreadFactor = 0.008f

/**
 * 大面板（底栏/菜单/左栏）上按分数核会偏大，观感不像「点」；
 * 起势半径封顶（px），与按钮共用同一 expandT 节奏，不改最终满幅体积（glowSpreadScale 等）。
 */
internal const val UnifiedInteractiveChromeGlowPressCoreMaxStartPx = 12f

/**
 * 按压「点→晕」尺寸揭示：相对 [pressReveal] 的延迟 + 指数，
 * 强度仍只走 [interactiveChromeGlowFadeIn]（曲线 2.2；出现时钟见 [UnifiedInteractiveChromeGlowPressInMs]）。
 */
internal const val UnifiedInteractiveChromeGlowPressSizeHoldFraction = 0.06f
internal const val UnifiedInteractiveChromeGlowPressExpandPow = 2.6f

/** 按压半径生长进度（与淡入强度解耦，便于「先点后晕」）。 */
internal fun interactiveChromeGlowPressExpandT(pressReveal: Float): Float {
    val reveal = pressReveal.coerceIn(0f, 1f)
    val hold = UnifiedInteractiveChromeGlowPressSizeHoldFraction.coerceIn(0f, 0.45f)
    val sizeReveal = if (hold <= 1e-5f) {
        reveal
    } else {
        ((reveal - hold) / (1f - hold)).coerceIn(0f, 1f)
    }
    return sizeReveal.pow(UnifiedInteractiveChromeGlowPressExpandPow)
}

/**
 * 按压期光晕半径：由点核线性插到满幅；大面板点核有 px 封顶，节奏与按钮一致。
 */
internal fun interactiveChromeGlowPressSpreadRadius(
    edgeRadius: Float,
    expandT: Float,
    fullSpreadFactor: Float,
): Float {
    if (edgeRadius <= 0f) return 0f
    val t = expandT.coerceIn(0f, 1f)
    val full = edgeRadius * fullSpreadFactor.coerceAtLeast(0f)
    val core = (edgeRadius * UnifiedInteractiveChromeGlowPressCoreSpreadFactor)
        .coerceAtMost(UnifiedInteractiveChromeGlowPressCoreMaxStartPx)
        .coerceAtMost(full)
    return lerp(core, full, t)
}

private val UnifiedInteractiveChromePressSpring = spring<Float>(
    dampingRatio = 0.46f,
    stiffness = 300f,
)

private val UnifiedInteractiveChromeReleaseSpring = spring<Float>(
    dampingRatio = 0.50f,
    stiffness = 210f,
)

private val UnifiedInteractiveChromeDeformReleaseSpring = spring<Float>(
    dampingRatio = 0.34f,
    stiffness = 220f,
)

private val UnifiedInteractiveChromeDragOffsetReleaseSpring = spring<Float>(
    dampingRatio = 0.32f,
    stiffness = 240f,
)

@Composable
fun rememberUnifiedInteractiveChromeScreenSizePx(): IntSize =
    LocalWindowInfo.current.containerSize

/** 触点 → 组件边界最远可达半径（圆形：触点到对侧圆边；胶囊：到四角最远）。 */
internal fun computeGlowEdgeRadius(
    touchPx: Offset,
    width: Float,
    height: Float,
    circular: Boolean,
): Float {
    if (width <= 0f || height <= 0f) return 0f
    if (circular) {
        val cx = width / 2f
        val cy = height / 2f
        val circleRadius = min(width, height) / 2f
        val distToCenter = hypot(touchPx.x - cx, touchPx.y - cy)
        // 触点到圆内最远边界点 = 圆心距 + 半径（对侧边缘）
        return (distToCenter + circleRadius).coerceAtLeast(circleRadius)
    }
    return maxOf(
        hypot(touchPx.x, touchPx.y),
        hypot(width - touchPx.x, touchPx.y),
        hypot(touchPx.x, height - touchPx.y),
        hypot(width - touchPx.x, height - touchPx.y),
    ).coerceAtLeast(min(width, height) / 2f)
}

/**
 * 统一交互 chrome 按压态：缩放 + 触点归一化坐标 + 松手消散。
 */
@Stable
class UnifiedInteractiveChromeState internal constructor(
    internal val scaleState: InteractiveChipPressScaleState,
) {
    var touchNormalized by mutableStateOf(Offset(0.5f, 0.5f))
        internal set

    /**
     * 归一化时使用的组件尺寸（来自 trackUnifiedInteractiveChromeLayout），与 [touchNormalized] 同源。
     * HDR per-layer 路径（SurfaceView 独立层）用它反归一化触点，避免与 Box(matchParentSize) 尺寸不一致导致偏离。
     */
    var contentSizePx by mutableStateOf(IntSize.Zero)
        internal set

    internal var releaseRippleOrigin by mutableStateOf(Offset(0.5f, 0.5f))
    internal var releaseRippleGeneration by mutableIntStateOf(0)
    /**
     * 松手消散进度：`<0` 未在消散；`0..1` 进行中。
     * [triggerReleaseRipple] 在松手同一调用栈内立刻置 `0`，避免等 [LaunchedEffect] 重组造成空档。
     */
    var releaseAnimProgress by mutableFloatStateOf(-1f)
        internal set
    /**
     * 冷启动首次 HDR：消散时钟未开时仍组合 PressGlow，好让第一帧可见光晕能画出来。
     * 横竖屏、单栏/父子级相同。不得按满光晕干等。
     */
    var awaitingFirstGlowPresentation by mutableStateOf(false)
        internal set
    /** 松手瞬间按压光晕半径比例（相对 [computeGlowEdgeRadius]）。 */
    internal var releaseStartSpreadFactor by mutableFloatStateOf(PressGlowSpreadStartFactor)

    /**
     * 运动拖尾仅在手势位移超过 touchSlop 后启用。
     * 静止点击时 spring 滞后仍会收敛到触点，会误开各向异性拖尾，左栏等大面板上像「扩散撞到相邻 TAB 再重试」。
     */
    internal var glowMotionTrailActive by mutableStateOf(false)

    val isFingerDown: Boolean get() = scaleState.isPressed

    var deformScale by mutableStateOf(Offset(1f, 1f))
        internal set

    var deformTranslationPx by mutableStateOf(Offset.Zero)
        internal set

    // 缩放与形变动画值挂在 state 上，同一组件只有一套。只许在 graphicsLayer / draw 里读：
    // 组合阶段读会让按压、拖动、回弹期间整块组件逐帧重组，内容越多（面积越大）越掉帧。
    internal val pressForceAnim = Animatable(0f)
    internal val pressScaleAnim = Animatable(1f)
    internal val deformScaleXAnim = Animatable(1f)
    internal val deformScaleYAnim = Animatable(1f)
    internal val deformTranslationXAnim = Animatable(0f)
    internal val deformTranslationYAnim = Animatable(0f)

    /** 当前帧按压缩放；只在图层 / 绘制阶段读。 */
    val currentAnimatedPressScale: Float get() = pressScaleAnim.value

    /** 当前帧形变；只在图层 / 绘制阶段读（光晕 overlay、阴影槽与 OuterTransform 同源）。 */
    val currentAnimatedDeform: UnifiedInteractiveChromeDeformAnim
        get() = UnifiedInteractiveChromeDeformAnim(
            scaleX = deformScaleXAnim.value,
            scaleY = deformScaleYAnim.value,
            translationX = deformTranslationXAnim.value,
            translationY = deformTranslationYAnim.value,
        )

    private val elevatedDerived = derivedStateOf {
        unifiedInteractiveChromeShouldElevate(
            isFingerDown = isFingerDown,
            scale = pressScaleAnim.value,
            translationX = deformTranslationXAnim.value,
            translationY = deformTranslationYAnim.value,
        )
    }

    /** 是否抬升层级。组合里读它只在真假翻转时重组，不跟每帧动画值。 */
    val shouldElevate: Boolean get() = elevatedDerived.value

    var glowCenterNormalized by mutableStateOf(Offset(0.5f, 0.5f))
        internal set

    /** 形变/缩放枢轴（归一化 0–1）；锁定为按压原点，使拖出方向一侧拉伸更明显。 */
    var deformPivotNormalized by mutableStateOf(Offset(0.5f, 0.5f))
        internal set

    /** 本轮按压起点（组件本地 px）；首次 [updateDeformFromFinger] 时锁定，松手 [resetDeformScale] 清除。 */
    internal var pressOriginLocalPx by mutableStateOf<Offset?>(null)

    internal fun updateDeformFromFinger(
        fingerLocalPx: Offset,
        contentSize: IntSize,
        screenSizePx: IntSize,
        kind: UnifiedInteractiveChromeDeformKind,
        suppressHorizontalDeform: Boolean = false,
        suppressVerticalTranslation: Boolean = false,
    ) {
        val w = contentSize.width.toFloat()
        val h = contentSize.height.toFloat()
        val origin = pressOriginLocalPx ?: Offset(
            x = if (w > 0f) fingerLocalPx.x.coerceIn(0f, w) else fingerLocalPx.x,
            y = if (h > 0f) fingerLocalPx.y.coerceIn(0f, h) else fingerLocalPx.y,
        ).also { pressOriginLocalPx = it }
        deformPivotNormalized = Offset(
            x = if (w > 0f) (origin.x / w).coerceIn(0f, 1f) else 0.5f,
            y = if (h > 0f) (origin.y / h).coerceIn(0f, 1f) else 0.5f,
        )
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = fingerLocalPx,
            contentSize = contentSize,
            screenSizePx = screenSizePx,
            kind = kind,
            pressOriginLocalPx = origin,
            suppressHorizontalDeform = suppressHorizontalDeform,
            suppressVerticalTranslation = suppressVerticalTranslation,
        )
        deformScale = Offset(deform.scaleX, deform.scaleY)
        deformTranslationPx = deform.translationPx
        glowCenterNormalized = deform.glowCenterNormalized
    }

    internal fun resetDeformScale() {
        deformScale = Offset(1f, 1f)
        deformTranslationPx = Offset.Zero
        pressOriginLocalPx = null
        deformPivotNormalized = Offset(0.5f, 0.5f)
    }

    internal fun resetGlowMotionTrail() {
        glowMotionTrailActive = false
    }

    internal fun enableGlowMotionTrail() {
        glowMotionTrailActive = true
    }

    internal fun updateTouchNormalized(normalized: Offset, clampToUnit: Boolean = true) {
        touchNormalized = if (clampToUnit) {
            Offset(
                x = normalized.x.coerceIn(0f, 1f),
                y = normalized.y.coerceIn(0f, 1f),
            )
        } else {
            normalized
        }
    }

    /** 记录归一化时使用的组件尺寸，供 HDR per-layer 路径反归一化触点。 */
    internal fun updateContentSize(size: IntSize) {
        if (size.width > 0 && size.height > 0) contentSizePx = size
    }

    /** 禁形变时仍把光晕中心绑到触点（[updateDeformFromFinger] 不会跑）。 */
    internal fun syncGlowCenterToTouch() {
        glowCenterNormalized = touchNormalized
    }

    internal fun rememberPressSpreadFactor(intensity: Float): Float =
        (PressGlowSpreadStartFactor + intensity.coerceIn(0f, 1f) * PressGlowSpreadGrowFactor)
            .coerceIn(PressGlowSpreadStartFactor, 0.52f)

    internal fun triggerReleaseRipple() {
        lastReleasing = WeakReference(this)
        if (releaseStartSpreadFactor < PressGlowSpreadStartFactor) {
            releaseStartSpreadFactor = PressGlowSpreadStartFactor
        }
        val deferReleaseClock = HdrGlowGlPrepare.shouldDeferReleaseClock()
        if (deferReleaseClock) {
            runCatching {
                Log.i(
                    HdrGlowGlPrepare.TAG,
                    "release_defer firstGlow=0 timeoutMs=${HdrGlowGlPrepare.DeferReleaseClockTimeoutMs}",
                )
            }
            awaitingFirstGlowPresentation = true
        } else {
            awaitingFirstGlowPresentation = false
        }
        // 松手同一帧即进入消散视觉（releaseAnimProgress=0），仅时钟可等首帧可见光晕；
        // 禁止 releaseAnimProgress=-1 继续走按压扩张分支，否则横屏左栏等场景会先抖再散。
        animateReleaseRipple(
            fromProgress = 0f,
            durationMs = UnifiedInteractiveChromeGlowReleaseMs,
            deferClockUntilFirstGlow = deferReleaseClock,
        )
    }

    /**
     * 仅导航离场：把当前（或刚启动的）消散压缩到
     * [UnifiedInteractiveChromeGlowNavigationReleaseMs]，普通点击不得调用。
     */
    internal fun accelerateReleaseForNavigation() {
        lastReleasing = WeakReference(this)
        awaitingFirstGlowPresentation = false
        val start = releaseAnimProgress.coerceAtLeast(0f)
        if (start >= 1f) return
        val remaining = (1f - start).coerceIn(0.05f, 1f)
        val durationMs = (UnifiedInteractiveChromeGlowNavigationReleaseMs * remaining)
            .toInt()
            .coerceAtLeast(16)
        animateReleaseRipple(fromProgress = start, durationMs = durationMs)
    }

    private fun animateReleaseRipple(
        fromProgress: Float,
        durationMs: Int,
        deferClockUntilFirstGlow: Boolean = false,
    ) {
        releaseRippleOrigin = glowCenterNormalized
        releaseRippleGeneration++
        val generation = releaseRippleGeneration
        releaseAnimProgress = fromProgress
        // 必须挂 Compose 的 rememberCoroutineScope（带 MonotonicFrameClock）。
        // 不得改到裸 Dispatchers.Main，否则松手即 IllegalStateException 闪退。
        // 不得用 Animatable+tween 墙钟：切 TAB 掉帧会把整段消散一次跳完。
        scaleState.scope.launch {
            if (deferClockUntilFirstGlow) {
                withTimeoutOrNull(HdrGlowGlPrepare.DeferReleaseClockTimeoutMs) {
                    while (
                        releaseRippleGeneration == generation &&
                        HdrGlowGlPrepare.shouldDeferReleaseClock()
                    ) {
                        delay(16L)
                    }
                }
                if (releaseRippleGeneration != generation) return@launch
                awaitingFirstGlowPresentation = false
                runCatching {
                    Log.i(
                        HdrGlowGlPrepare.TAG,
                        "release_defer_end firstGlow=${HdrGlowGlPrepare.firstGlowPresented}",
                    )
                }
            }
            var progress = fromProgress
            var completed = false
            val t0 = SystemClock.uptimeMillis()
            var hitchCount = 0
            var hitchMaxMs = 0f
            runCatching {
                Log.i(HdrGlowGlPrepare.TAG, "release_clock start from=$fromProgress durationMs=$durationMs")
            }
            try {
                var lastNs = withFrameNanos { it }
                while (progress < 1f) {
                    if (releaseRippleGeneration != generation) return@launch
                    val now = withFrameNanos { it }
                    val dtMs = (now - lastNs).toFloat() / 1_000_000f
                    lastNs = now
                    if (dtMs > UnifiedInteractiveChromeGlowReleaseMaxFrameDtMs + 0.5f) {
                        hitchCount++
                        if (dtMs > hitchMaxMs) hitchMaxMs = dtMs
                        runCatching {
                            Log.i(
                                HdrGlowGlPrepare.TAG,
                                "release_hitch dtMs=${dtMs.toInt()} capMs=${UnifiedInteractiveChromeGlowReleaseMaxFrameDtMs.toInt()} progress=$progress",
                            )
                        }
                    }
                    progress = glowReleaseProgressAfterElapsed(
                        fromProgress = progress,
                        durationMs = durationMs,
                        elapsedMs = dtMs,
                    )
                    if (releaseRippleGeneration == generation) {
                        releaseAnimProgress = progress
                    }
                }
                completed = true
            } finally {
                if (completed && releaseRippleGeneration == generation) {
                    runCatching {
                        Log.i(
                            HdrGlowGlPrepare.TAG,
                            "release_clock done wallMs=${SystemClock.uptimeMillis() - t0} " +
                                "hitchCount=$hitchCount hitchMaxMs=${hitchMaxMs.toInt()}",
                        )
                    }
                    releaseAnimProgress = -1f
                    if (lastReleasing?.get() === this@UnifiedInteractiveChromeState) {
                        lastReleasing = null
                    }
                }
            }
        }
    }

    companion object {
        internal var lastReleasing: WeakReference<UnifiedInteractiveChromeState>? = null
    }
}

@Composable
fun rememberUnifiedInteractiveChromeState(): UnifiedInteractiveChromeState {
    val scaleState = rememberInteractiveChipPressScaleState()
    return remember(scaleState) { UnifiedInteractiveChromeState(scaleState) }
}

/**
 * 驱动按压缩放：按下时缩放一段 spring 直奔 [pressedScaleMax]，蓄力 tween 并行只供光晕；松手两者同时 spring 回落。
 * 结果写进 [UnifiedInteractiveChromeState.currentAnimatedPressScale]，调用方不在组合里读。
 * 每个 state 只由一个 OuterTransform（或自绘形变的组件本身）调用一次。
 */
@Composable
fun UnifiedInteractiveChromeState.AnimateInteractiveChromePressScale(
    enabled: Boolean = true,
    pressedScaleMin: Float = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax: Float = UnifiedInteractiveChromePressedScaleMax,
) {
    val enabledState = rememberUpdatedState(enabled)
    val animatorDurationScale = rememberAnimatorDurationScale()
    LaunchedEffect(this, pressedScaleMin, pressedScaleMax, animatorDurationScale) {
        // 只在按下/松开时各开一段弹簧。蓄力值每帧都变，若拿它当 animateTo 的目标，
        // 每帧取消会把速度清零，缩放要等蓄力停住才看得见。
        snapshotFlow { enabledState.value && isFingerDown }.collectLatest { isPressing ->
            if (animatorDurationScale <= 0f) {
                pressForceAnim.snapTo(if (isPressing) 1f else 0f)
                pressScaleAnim.snapTo(if (isPressing) pressedScaleMax else 1f)
                return@collectLatest
            }
            if (!isPressing) {
                // 缩放回弹和蓄力回落同时开始。先等蓄力弹簧走完再缩，松手会空一拍。
                coroutineScope {
                    launch { pressForceAnim.animateTo(0f, UnifiedInteractiveChromeReleaseSpring) }
                    launch { pressScaleAnim.animateTo(1f, UnifiedInteractiveChromeReleaseSpring) }
                }
                return@collectLatest
            }
            coroutineScope {
                launch {
                    pressForceAnim.snapTo(0f)
                    pressForceAnim.animateTo(
                        1f,
                        tween(
                            durationMillis = UnifiedInteractiveChromePressForceRampMs,
                            easing = LinearOutSlowInEasing,
                        ),
                    )
                }
                pressScaleAnim.animateTo(
                    lerp(pressedScaleMin, pressedScaleMax, 1f),
                    UnifiedInteractiveChromePressSpring,
                )
            }
        }
    }
}

/** 拖出形变 + 位移：按压 snap 跟手，松手 spring 回弹。 */
data class UnifiedInteractiveChromeDeformAnim(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
)

/**
 * 驱动拖出形变 + 位移：按压 snap 跟手，松手 spring 回弹。
 * 结果写进 [UnifiedInteractiveChromeState.currentAnimatedDeform]；手指每次移动不触发组件重组。
 */
@Composable
fun UnifiedInteractiveChromeState.AnimateInteractiveChromeDeform(
    enabled: Boolean = true,
) {
    val enabledState = rememberUpdatedState(enabled)
    val animatorDurationScale = rememberAnimatorDurationScale()
    LaunchedEffect(this, animatorDurationScale) {
        snapshotFlow {
            val on = enabledState.value
            val pressing = on && isFingerDown
            val target = if (pressing) {
                UnifiedInteractiveChromeDeformAnim(
                    deformScale.x,
                    deformScale.y,
                    deformTranslationPx.x,
                    deformTranslationPx.y,
                )
            } else {
                UnifiedInteractiveChromeDeformAnim(1f, 1f, 0f, 0f)
            }
            Triple(on, pressing, target)
        }.collectLatest { (on, pressing, target) ->
            // 禁用，或无障碍 ANIMATOR_DURATION_SCALE == 0：直接落终态，去过渡、保留形变/位移视觉（D15 / 5.9）。
            if (!on || animatorDurationScale <= 0f) {
                deformScaleXAnim.snapTo(target.scaleX)
                deformScaleYAnim.snapTo(target.scaleY)
                deformTranslationXAnim.snapTo(target.translationX)
                deformTranslationYAnim.snapTo(target.translationY)
                return@collectLatest
            }
            val scaleSpec: AnimationSpec<Float> = if (pressing) snap() else UnifiedInteractiveChromeDeformReleaseSpring
            val offsetSpec: AnimationSpec<Float> = if (pressing) snap() else UnifiedInteractiveChromeDragOffsetReleaseSpring
            coroutineScope {
                launch { deformScaleXAnim.animateTo(target.scaleX, scaleSpec) }
                launch { deformScaleYAnim.animateTo(target.scaleY, scaleSpec) }
                launch { deformTranslationXAnim.animateTo(target.translationX, offsetSpec) }
                launch { deformTranslationYAnim.animateTo(target.translationY, offsetSpec) }
            }
        }
    }
}

@Composable
private fun rememberAnimatorDurationScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }
}

internal fun normalizeTouchInContent(
    positionInGesture: Offset,
    contentSize: IntSize,
    contentOriginInGesture: Offset = Offset.Zero,
): Offset {
    if (contentSize.width <= 0 || contentSize.height <= 0) {
        return Offset(0.5f, 0.5f)
    }
    val local = positionInGesture - contentOriginInGesture
    return Offset(
        x = (local.x / contentSize.width).coerceIn(0f, 1f),
        y = (local.y / contentSize.height).coerceIn(0f, 1f),
    )
}
