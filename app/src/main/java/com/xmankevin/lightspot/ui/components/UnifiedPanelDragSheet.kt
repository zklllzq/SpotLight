package com.xmankevin.lightspot.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import com.xmankevin.lightspot.ui.unified.dialogBehindPageScale
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import com.xmankevin.lightspot.ui.unified.panelUnderBackdropBlurRadiusPx
import com.xmankevin.lightspot.ui.unified.panelUnderBackdropDarkenScale
import androidx.core.view.WindowInsetsCompat
import com.xmankevin.lightspot.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * [UnifiedPanel] sheet 拖拽层：offset→可见比例、window dim 直写、把手松手拉回展开判定、
 * 把手行与正文吸收 nested scroll。仅供 [UnifiedPanel] 壳消费；不含面板内容。
 */

private val DragHandleWidth: Dp = 40.dp
private val DragHandleHeight: Dp = 4.dp
private val DragHandleRowTopPadding: Dp = 8.dp
private val DragHandleRowBottomPadding: Dp = 6.dp

/** 把手行总高；面板 sheet 最大高度由它与内容上限相加得出。 */
internal val UnifiedPanelDragHandleRowHeight: Dp =
    DragHandleRowTopPadding + DragHandleHeight + DragHandleRowBottomPadding

/**
 * 面板 sheet 能达到的最大高度（px）：把手行 + 内容上限，且不低于最小高度。
 * 光晕 Surface 钉在这个高度，内容怎么伸缩都盖得住整张面板。
 */
internal fun unifiedPanelMaxSheetHeightPx(
    containerHeightPx: Float,
    maxHeightFraction: Float,
    handleRowHeightPx: Float,
    minSheetHeightPx: Float,
): Int = kotlin.math.ceil(
    maxOf(minSheetHeightPx, handleRowHeightPx + containerHeightPx * maxHeightFraction),
).toInt()

/** 把手向上 fling 视为「继续展开」的最小速率（px/s，Compose Y 轴向上为负）。 */
private const val UnifiedPanelHandleExpandMinVelocityPxPerSec = 250f

/** 把手向上慢拖段落累计位移阈值（px，向上为负）。 */
private const val UnifiedPanelHandleExpandMinUpwardSegmentDyPx = 8f

/** 未完全展开/未完全收起区间内，才允许把手向上松手拉回展开。 */
internal fun unifiedPanelOffsetToFraction(
    offsetPx: Float,
    minObservedOffsetPx: Float?,
    maxObservedOffsetPx: Float?,
    containerHeightPx: Float,
): Float {
    val minOffset = minObservedOffsetPx ?: offsetPx
    val maxOffset = maxObservedOffsetPx ?: containerHeightPx
    val range = maxOffset - minOffset
    if (range < (containerHeightPx * 0.05f).coerceAtLeast(8f)) {
        // 下沿附近是收起位，拉起必须从 0 起。只有已经贴近顶边才算满开。
        val hiddenLine = containerHeightPx * 0.75f
        return if (offsetPx >= hiddenLine) 0f else 1f
    }
    return ((maxOffset - offsetPx) / range).coerceIn(0f, 1f)
}

/**
 * 窗口第一帧经常还停在顶端（offset≈0），而收起锚点在屏幕底部。
 * 这一帧若按位移算比例会得到 1，暗色和模糊会先闪满再收回。
 * 必须先看到面板到达收起位（或从收起位往上走），之后才跟真实比例。
 * 跟手开始后不再藏：拉起后半段 offset 靠近展开位时比例应到 1，不能因为 currentValue 仍是 Hidden 就一直写 0。
 */
internal class UnifiedPanelOpenFractionGate {
    private var tracking = false
    private var previousOffset = Float.NaN

    fun contentAlpha(
        offsetPx: Float,
        expandedAnchorPx: Float,
        hiddenAnchorPx: Float,
        containerHeightPx: Float,
    ): Float {
        ensureTracking(offsetPx, expandedAnchorPx, hiddenAnchorPx, containerHeightPx)
        return if (tracking) 1f else 0f
    }

    fun displayed(
        offsetPx: Float,
        expandedAnchorPx: Float,
        hiddenAnchorPx: Float,
        containerHeightPx: Float,
        rawFraction: Float,
    ): Float {
        ensureTracking(offsetPx, expandedAnchorPx, hiddenAnchorPx, containerHeightPx)
        return if (tracking) rawFraction else 0f
    }

    private fun ensureTracking(
        offsetPx: Float,
        expandedAnchorPx: Float,
        hiddenAnchorPx: Float,
        containerHeightPx: Float,
    ) {
        if (!tracking) {
            val anchorsReady = expandedAnchorPx.isFinite() &&
                hiddenAnchorPx.isFinite() &&
                offsetPx.isFinite()
            val span = hiddenAnchorPx - expandedAnchorPx
            val nearClosed = anchorsReady &&
                span > containerHeightPx * 0.2f &&
                offsetPx >= hiddenAnchorPx - span * 0.35f
            val rising = anchorsReady &&
                previousOffset.isFinite() &&
                offsetPx < previousOffset - 0.5f &&
                offsetPx > expandedAnchorPx + 1f
            if (nearClosed || rising) tracking = true
        }
        if (offsetPx.isFinite()) previousOffset = offsetPx
    }
}

/**
 * 拉起/收起动画期 sheet offset 范围追踪。
 * **禁止**写入 Compose State：每帧改 State 会重组整棵 ModalBottomSheet（含 glass），导致掉帧。
 */
internal class UnifiedPanelOffsetRangeTracker {
    @Volatile
    var minPx: Float = Float.NaN
        private set

    @Volatile
    var maxPx: Float = Float.NaN
        private set

    fun reset() {
        minPx = Float.NaN
        maxPx = Float.NaN
    }

    fun observe(offsetPx: Float) {
        val curMin = minPx
        val curMax = maxPx
        minPx = if (curMin.isNaN()) offsetPx else minOf(curMin, offsetPx)
        maxPx = if (curMax.isNaN()) offsetPx else maxOf(curMax, offsetPx)
    }

    fun minOrNull(): Float? = minPx.takeUnless { it.isNaN() }
    fun maxOrNull(): Float? = maxPx.takeUnless { it.isNaN() }
}

/** 第一帧 smallestScreenWidthDp=0 仍会交出满屏缓冲。这帧不能算窗口已就绪。 */
internal fun unifiedPanelDecorReadyToShow(width: Int, height: Int, smallestScreenWidthDp: Int): Boolean =
    width > 0 && height > 0 && smallestScreenWidthDp > 0

/** 收起尾段必须继续写到 0。0.02 门槛会把最后一截暗色停住，卸窗口时再跳成 0。 */
internal fun shouldCommitWindowDim(lastApplied: Float, next: Float): Boolean {
    if (lastApplied.isNaN()) return true
    if (next <= 0.001f || lastApplied <= 0.001f) {
        return kotlin.math.abs(lastApplied - next) > 1e-4f
    }
    val risingFromQuiet = lastApplied < 0.08f && next > lastApplied
    val fallingTail = next < 0.08f && next < lastApplied
    val threshold = if (risingFromQuiet || fallingTail) 0.004f else 0.02f
    return kotlin.math.abs(lastApplied - next) > threshold
}

/** window dim 写入器：在 offset 回调线程直接更新，避免经 composition 参数驱动 glass 重组。 */
internal class UnifiedPanelWindowDimApplier {
    /** 面板窗口已经排出非 0 尺寸。拉起必须等它，避免 0×0 首帧先露出把手。 */
    var decorLaidOut by mutableStateOf(false)
        private set

    var window: Window? = null
        set(value) {
            field = value
            decorLaidOut = false
            // 空内容面板布局极轻：offset 动画常在 window 绑定前结束；绑定后须立刻回放末次 alpha，
            // 否则遮罩会在面板完全展开后过一会儿才突然出现。
            if (value != null) {
                value.decorView.alpha = 0f
                value.decorView.visibility = View.INVISIBLE
                value.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT),
                )
                value.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                if (value.attributes.alpha > 0f) {
                    value.attributes = value.attributes.apply { alpha = 0f }
                }
                watchDecorLayout(value)
            }
            if (value != null && decorLaidOut && !pendingAlpha.isNaN()) {
                applyToWindow(value, pendingAlpha, force = true)
            }
            if (value != null) {
                lastSinkProgress = Float.NaN
                applyUnderBackdrop(pendingSinkProgress)
            }
        }
    /** 末次目标 alpha（window 未就绪时也缓存）。 */
    private var pendingAlpha: Float = Float.NaN
    private var lastAppliedAlpha: Float = Float.NaN
    /** 弹窗把面板沉到已有模糊/暗色下的进度（window 未就绪时也缓存）。 */
    private var pendingSinkProgress: Float = 0f
    private var lastSinkProgress: Float = Float.NaN
    private var lastDimCommitUptimeMs: Long = 0L
    private var suppressFirstDraw: ViewTreeObserver.OnPreDrawListener? = null

    private fun watchDecorLayout(w: Window) {
        val decor = w.decorView
        decor.visibility = View.INVISIBLE
        installDrawGate(decor)
        if (revealWhenConfigured(w)) return
        val observer = decor.viewTreeObserver
        val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (!revealWhenConfigured(w)) {
                    decor.alpha = 0f
                    decor.visibility = View.INVISIBLE
                    return
                }
                if (observer.isAlive) observer.removeOnGlobalLayoutListener(this)
            }
        }
        observer.addOnGlobalLayoutListener(listener)
    }

    /** alpha=0 仍会把满屏首帧交出去。配置未就绪时直接取消这次绘制。 */
    private fun installDrawGate(decor: View) {
        clearDrawGate(decor)
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = decorLaidOut || unifiedPanelDecorReadyToShow(
                    decor.width,
                    decor.height,
                    decor.resources.configuration.smallestScreenWidthDp,
                )
                if (!ready) return false
                clearDrawGate(decor)
                return true
            }
        }
        suppressFirstDraw = listener
        decor.viewTreeObserver.addOnPreDrawListener(listener)
    }

    private fun clearDrawGate(decor: View) {
        val listener = suppressFirstDraw ?: return
        suppressFirstDraw = null
        val observer = decor.viewTreeObserver
        if (observer.isAlive) observer.removeOnPreDrawListener(listener)
    }

    /** 配置还是 0 的满屏首帧保持不显示。超时仍未就绪时由拉起路径强制露出，避免面板一直看不见。 */
    fun revealIfStillHidden() {
        val w = window ?: return
        if (decorLaidOut) return
        val decor = w.decorView
        if (decor.width <= 0 || decor.height <= 0) return
        showDecor(w)
        w.decorView.invalidate()
    }

    private fun revealWhenConfigured(w: Window): Boolean {
        if (decorLaidOut) return true
        val decor = w.decorView
        val ready = unifiedPanelDecorReadyToShow(
            decor.width,
            decor.height,
            decor.resources.configuration.smallestScreenWidthDp,
        )
        if (!ready) return false
        showDecor(w)
        return true
    }

    private fun showDecor(w: Window) {
        if (decorLaidOut) return
        decorLaidOut = true
        val decor = w.decorView
        clearDrawGate(decor)
        decor.visibility = View.VISIBLE
        decor.alpha = 1f
        if (w.attributes.alpha < 1f) {
            w.attributes = w.attributes.apply { alpha = 1f }
        }
        val pending = pendingAlpha
        if (!pending.isNaN()) applyToWindow(w, pending, force = true)
    }

    fun apply(alpha: Float) {
        val a = alpha.coerceIn(0f, 1f)
        pendingAlpha = a
        val w = window ?: return
        applyToWindow(w, a, force = false)
    }

    private fun applyToWindow(w: Window, a: Float, force: Boolean) {
        // 0×0 时写 dim 会把页面窗口按错误配置重排，出现闪一下。
        if (w.decorView.width <= 0 || w.decorView.height <= 0) return
        val edge = a <= 0.001f || a >= 0.999f
        val now = SystemClock.uptimeMillis()
        // 每一档遮罩都 setAttributes，ColorOS 会整窗 relayout。拉起中途密写就是把手顿一下。
        if (!force && !edge && now - lastDimCommitUptimeMs < 64L) return
        if (!force && !shouldCommitWindowDim(lastAppliedAlpha, a)) return
        lastAppliedAlpha = a
        lastDimCommitUptimeMs = now
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.attributes = w.attributes.apply { dimAmount = a }
    }

    /**
     * 面板开着再拉弹窗：不新铺遮罩。把已画好的面板像素做与页内同源的模糊和压暗，
     * 再按同一进度把窗口绘制缩到 0.97，原点在窗口正中（面板窗口铺满页面，即页面正中）。
     * 弹窗卡片在更上面的窗口，不进这道后处理。
     * 缩放和糊都在窗口合成之后，不改玻璃采样来源，也不改面板拖拽。
     */
    fun applyUnderBackdrop(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        pendingSinkProgress = p
        val w = window ?: return
        val unchanged = !lastSinkProgress.isNaN() &&
            kotlin.math.abs(lastSinkProgress - p) < 0.004f &&
            p != 0f &&
            p != 1f
        if (unchanged) return
        lastSinkProgress = p
        val decor = w.decorView
        decor.applyPanelDialogScale(p)
        if (p <= 0.001f) {
            decor.setRenderEffect(null)
            return
        }
        decor.setRenderEffect(
            panelUnderBackdropRenderEffect(p, decor.resources.displayMetrics.density),
        )
    }

    /** 面板窗口离树：清掉沉层效果和窗口引用，下次拉起绑新窗口时不带上一轮的进度。 */
    fun reset() {
        window?.decorView?.let { decor ->
            clearDrawGate(decor)
            decor.setRenderEffect(null)
            decor.applyPanelDialogScale(0f)
            decor.scaleX = 1f
            decor.scaleY = 1f
        }
        window = null
        pendingAlpha = Float.NaN
        lastAppliedAlpha = Float.NaN
        pendingSinkProgress = 0f
        lastSinkProgress = Float.NaN
    }
}

/** 弹窗叠在面板上时，面板窗口绘制缩放。进度 0 为 1，进度 1 为 0.97。 */
internal fun panelWindowScaleForDialog(progress: Float): Float = dialogBehindPageScale(progress)

private val panelDialogScales = java.util.WeakHashMap<View, Float>()
private val panelDialogScaleWaits = java.util.Collections.newSetFromMap(
    java.util.WeakHashMap<View, Boolean>(),
)

/**
 * 只改窗口绘制缩放。布局和玻璃采样仍按未缩放的窗口坐标。
 * 尺寸还没出来时等下一帧再设原点，避免原点停在左上角。
 * 等的那一帧读最新进度，不把打开时记下的旧缩放在关掉之后再写回去。
 */
internal fun View.applyPanelDialogScale(progress: Float) {
    panelDialogScales[this] = panelWindowScaleForDialog(progress)
    if (width > 0 && height > 0) {
        applyStoredPanelDialogScale()
        return
    }
    if (!panelDialogScaleWaits.add(this)) return
    post {
        panelDialogScaleWaits.remove(this)
        if (!isAttachedToWindow || width <= 0 || height <= 0) return@post
        applyStoredPanelDialogScale()
    }
}

private fun View.applyStoredPanelDialogScale() {
    val scale = panelDialogScales[this] ?: return
    pivotX = width / 2f
    pivotY = height / 2f
    scaleX = scale
    scaleY = scale
}

/**
 * 面板左右和下边贴着窗口。边缘钳制会把光描边的颜色向外重复，
 * 窗口缩进后这段亮边整段露出来，看起来比原来粗。
 * 窗口外按透明采样，贴边的光描边仍按原来的厚度淡出。上边不贴窗口，不受这道影响。
 */
internal fun panelUnderBackdropBlurTileMode(): Shader.TileMode = Shader.TileMode.DECAL

/** 面板沉层：先糊再压暗。进度为 0 时不挂效果。 */
internal fun panelUnderBackdropRenderEffect(progress: Float, density: Float): RenderEffect? {
    val radiusPx = panelUnderBackdropBlurRadiusPx(progress, density)
    val scale = panelUnderBackdropDarkenScale(progress)
    if (radiusPx < 0.5f && scale >= 0.999f) return null
    val darken = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, 0f,
                0f, scale, 0f, 0f, 0f,
                0f, 0f, scale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    val blur = if (radiusPx >= 0.5f) {
        RenderEffect.createBlurEffect(radiusPx, radiusPx, panelUnderBackdropBlurTileMode())
    } else {
        null
    }
    return if (blur != null) {
        RenderEffect.createColorFilterEffect(darken, blur)
    } else {
        RenderEffect.createColorFilterEffect(darken)
    }
}

/**
 * 统一面板窗口：全程不拿输入焦点、不与输入法交互、不跟随输入法让位（面板内不承载输入框）。
 *
 * - 焦点：面板窗口拿焦点会收走宿主正在播的输入法收起动画控制权，键盘跳回显示位置再滑走（闪一下）。
 *   主路径是 [UnifiedPanelNoFocusWindowGate] 在窗口加入前打标志；这里的 addFlags 是 Gate 不可用时的兜底。
 *   返回键由宿主经 [UnifiedPanel] 转交面板窗口自己的返回分发。
 *   FLAG_NOT_FOCUSABLE 单独设置即不可成为输入法目标；不得再叠 FLAG_ALT_FOCUSABLE_IM（两者同设反而可成为目标）。
 * - 让位：M3 弹出层整体 imePadding，输入法收起途中拉起会先按「键盘还在」停靠、收完再移一次（两次拉起）；
 *   屏蔽 IME 高度与 IME 动画回调。
 */
internal fun Window.applyUnifiedPanelNoTextInputPolicy() {
    addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    val decor = decorView
    ViewCompat.setOnApplyWindowInsetsListener(decor) { view, insets ->
        ViewCompat.onApplyWindowInsets(view, unifiedPanelInsetsWithoutIme(insets))
    }
    ViewCompat.setWindowInsetsAnimationCallback(
        decor,
        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
            override fun onProgress(
                insets: WindowInsetsCompat,
                runningAnimations: MutableList<WindowInsetsAnimationCompat>,
            ): WindowInsetsCompat = insets
        },
    )
    ViewCompat.requestApplyInsets(decor)
}

internal fun unifiedPanelInsetsWithoutIme(insets: WindowInsetsCompat): WindowInsetsCompat =
    WindowInsetsCompat.Builder(insets)
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)
        .setVisible(WindowInsetsCompat.Type.ime(), false)
        .build()

/**
 * 把手跟手收起途中向上松手：应拉回完全展开，而非继续收起。
 * @param visibleFraction 当前面板可见比例 0~1
 * @param releaseVelocityYPxPerSec 松手瞬时竖直速度（向上为负）
 * @param upwardSegmentDy 本次手势中连续向上段的累计位移（向上为负，遇向下拖则清零）
 */
internal fun unifiedPanelHandleReleaseShouldExpand(
    visibleFraction: Float,
    releaseVelocityYPxPerSec: Float,
    upwardSegmentDy: Float,
): Boolean {
    if (visibleFraction !in 0.02f..0.98f) return false
    val upwardFling = releaseVelocityYPxPerSec < -UnifiedPanelHandleExpandMinVelocityPxPerSec
    val upwardDragRelease = upwardSegmentDy < -UnifiedPanelHandleExpandMinUpwardSegmentDyPx
    return upwardFling || upwardDragRelease
}

/**
 * 宿主仍可见时是否需要再次 [SheetState.show]。
 *
 * 展开动画期间 [SheetState.isVisible] 仍为 false（currentValue 要等动画结束才离开 Hidden），
 * 若仅凭 `!isVisible` 在约 150ms 后二次 show，会打断 380ms 拉起动画（中途卡一下）。
 * 仅在「未在动画且目标仍为 Hidden」时才视为真正被重置。
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun unifiedPanelSheetNeedsReshowWhileHostVisible(
    isVisible: Boolean,
    isAnimationRunning: Boolean,
    targetValue: SheetValue,
): Boolean {
    if (isAnimationRunning) return false
    if (targetValue != SheetValue.Hidden) return false
    return !isVisible
}

/**
 * 面板 chrome 拖拽手势（把手 / 标题栏非按钮区）：不 consume 位移，让 Sheet 原生跟手；
 * 松手时若中途向上则拉回展开。标题栏按钮自身 clickable 会优先消费按下，不会误触拖拽。
 */
@OptIn(ExperimentalMaterial3Api::class)
internal fun Modifier.unifiedPanelSheetChromeGesture(
    sheetState: SheetState,
    scope: CoroutineScope,
    containerHeightPx: Float,
    minObservedOffsetPx: () -> Float?,
    maxObservedOffsetPx: () -> Float?,
    onSuppressHideForHandleExpand: () -> Unit,
    onFingerDraggingChange: (Boolean) -> Unit,
): Modifier = pointerInput(sheetState, scope, containerHeightPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onFingerDraggingChange(true)
        val pointerId = down.id
        val velocityTracker = VelocityTracker()
        var upwardSegmentDy = 0f
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.find { it.id == pointerId } ?: break
                if (!change.pressed) {
                    if (change.changedToUp()) {
                        velocityTracker.addPointerInputChange(change)
                    }
                    break
                }
                val dy = change.positionChange().y
                upwardSegmentDy = when {
                    dy < 0f -> upwardSegmentDy + dy
                    dy > 0f -> 0f
                    else -> upwardSegmentDy
                }
                velocityTracker.addPointerInputChange(change)
            }
        } finally {
            onFingerDraggingChange(false)
        }
        val velocityY = velocityTracker.calculateVelocity().y
        val offset = runCatching { sheetState.requireOffset() }
            .getOrElse { containerHeightPx }
        val fraction = unifiedPanelOffsetToFraction(
            offsetPx = offset,
            minObservedOffsetPx = minObservedOffsetPx(),
            maxObservedOffsetPx = maxObservedOffsetPx(),
            containerHeightPx = containerHeightPx,
        )
        if (unifiedPanelHandleReleaseShouldExpand(
                visibleFraction = fraction,
                releaseVelocityYPxPerSec = velocityY,
                upwardSegmentDy = upwardSegmentDy,
            )
        ) {
            if (BuildConfig.DEBUG) {
                Log.d(
                    UNIFIED_PANEL_LOG_TAG,
                    "chromeRelease: expand fraction=$fraction velocityY=$velocityY upwardSegmentDy=$upwardSegmentDy",
                )
            }
            onSuppressHideForHandleExpand()
            scope.launch {
                try {
                    if (sheetState.isVisible) sheetState.show()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }
}

/** 面板顶部拖拽把手行（跟手收起 / 中途向上松手拉回展开）；置于正文 Column 首行，与背板共用单层 glass。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnifiedPanelDragHandleRow(
    modifier: Modifier,
    isDraggingVisual: Boolean,
) {
    val handleColor by animateColorAsState(
        targetValue = if (isDraggingVisual) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "dragHandle",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = DragHandleRowTopPadding, bottom = DragHandleRowBottomPadding)
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DragHandleWidth, DragHandleHeight)
                .clip(RoundedCornerShape(2.dp))
                .background(handleColor),
        )
    }
}

/**
 * 面板正文区 nested scroll + 正文 vertical draggable 吸收：子级先消费滚动，剩余垂直位移被正文层吃掉，
 * 避免 Material3 BottomSheet 在正文区跟手收起/改变高度。把手区仍走 Sheet 原生跟手拖拽。
 */
internal fun unifiedPanelBodyBlockSheetDragConnection(): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset = Offset(0f, available.y)

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity = Velocity(0f, available.y)
    }
