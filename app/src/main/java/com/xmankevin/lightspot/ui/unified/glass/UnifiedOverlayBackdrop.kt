package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedOverlayBackdropScrimAlpha
import com.xmankevin.lightspot.ui.unified.unifiedPanelScrimAlpha
/** 统一 Panel / Dialog 背后 dim 区域的内容模糊半径。 */
val UnifiedOverlayBackdropBlurRadius: Dp = 12.dp

/** RenderEffect 按模糊半径像素缓存，避免每帧 new BlurEffect；强度本身保持线性含 0。 */
private const val OverlayBackdropBlurPixelCacheCap = 64

/**
 * 背后糊进度 → 强度 0..1。
 * 进度用 **线性** sheet/遮罩进度，禁止再套 [unifiedPanelScrimAlpha]。
 * 打开必须从 0 起；收起必须回到 0。禁止 ceil 分档把小进度抬成 1/8、收起时从 1/8 跳 0。
 */
fun overlayBackdropBlurIntensityFromProgress(progress: Float): Float =
    progress.coerceIn(0f, 1f)

/**
 * 压暗 alpha → 糊强度。先除以 [UnifiedOverlayBackdropScrimAlpha] 得到线性进度，再走 [overlayBackdropBlurIntensityFromProgress]。
 */
fun overlayBackdropBlurIntensityFromScrimAlpha(scrimAlpha: Float): Float {
    if (UnifiedOverlayBackdropScrimAlpha <= 0f) return 0f
    return overlayBackdropBlurIntensityFromProgress(scrimAlpha / UnifiedOverlayBackdropScrimAlpha)
}

/** 由 panel **线性** fraction 换算 blur 强度（与 sheet 位移对齐，不跟压暗慢启动）。 */
fun overlayBackdropBlurIntensityMatchingDim(panelFraction: Float): Float =
    overlayBackdropBlurIntensityFromProgress(panelFraction)

/** Draw 阶段：按 blur 强度取 [RenderEffect]（按量化档位缓存，避免每帧 new BlurEffect）。 */
fun backdropBlurRenderEffect(intensity: Float, density: Density): RenderEffect? {
    val normalized = intensity.coerceIn(0f, 1f)
    if (normalized <= 0f) return null
    val radiusPx = with(density) { normalized * UnifiedOverlayBackdropBlurRadius.toPx() }
    val step = kotlin.math.round(radiusPx).toInt()
    if (step <= 0) return null
    val clamped = step.coerceAtMost(OverlayBackdropBlurPixelCacheCap)
    val densityScale = density.density
    if (kotlin.math.abs(cachedBlurDensity - densityScale) > 1e-4f) {
        cachedBlurDensity = densityScale
        cachedBlurEffects.fill(null)
    }
    cachedBlurEffects[clamped]?.let { return it }
    return try {
        BlurEffect(clamped.toFloat(), clamped.toFloat(), TileMode.Clamp).also {
            cachedBlurEffects[clamped] = it
        }
    } catch (_: Exception) {
        null
    }
}

/** 量化档位 → BlurEffect 缓存（随 density 变化清空）。 */
private var cachedBlurDensity: Float = -1f
private val cachedBlurEffects =
    arrayOfNulls<RenderEffect>(OverlayBackdropBlurPixelCacheCap + 1)

/** 在 [GraphicsLayer] 上施加与 dim 同源的 backdrop blur（draw 阶段跟手）。 */
fun GraphicsLayer.applyUnifiedOverlayBackdropBlur(intensity: Float, density: Density) {
    renderEffect = backdropBlurRenderEffect(intensity, density)
}

/**
 * 页内 dim 方案：在 draw 阶段读取 [intensityState]，避免 composition 批处理导致 blur 不跟手。
 */
fun Modifier.unifiedOverlayBackdropBlur(intensityState: State<Float>): Modifier = graphicsLayer {
    renderEffect = backdropBlurRenderEffect(intensityState.value, this)
}

/** @see unifiedOverlayBackdropBlur */
fun Modifier.unifiedPanelBackgroundBlur(intensityState: State<Float>): Modifier =
    unifiedOverlayBackdropBlur(intensityState)

/** 统一浮层 dim 暗色遮罩色（Compose 层；与 window dimAmount 最大 alpha 同源）。 */
fun unifiedOverlayBackdropDimColor(displayFraction: Float): Color =
    Color.Black.copy(alpha = unifiedPanelScrimAlpha(displayFraction))

/**
 * 页内 overlay backdrop：Panel/Dialog 背后用 Activity 快照 [RenderEffect] 模糊。
 * 糊进度跟 sheet/遮罩线性位移；冻结 Home 看 [overlaySessionActive]（一打开就灌快照），
 * 禁止等第一档糊才 record（那会在拖到一半时整页录一次，表现为拉起延迟）。
 * **禁止** `FLAG_BLUR_BEHIND`。
 */
class OverlayBackdropHost {
    private val _panelBlurIntensity = mutableFloatStateOf(0f)
    private val _dialogBlurIntensity = mutableFloatStateOf(0f)
    private val _dialogBehindPageProgress = mutableFloatStateOf(0f)
    private val _overlaySessionActive = mutableStateOf(false)
    private var panelSessionActive: Boolean = false
    private var dialogDepth: Int = 0

    val panelBlurIntensity: State<Float> get() = _panelBlurIntensity
    val dialogBlurIntensity: State<Float> get() = _dialogBlurIntensity
    /** 弹窗背后页面缩放进度 0..1。只在绘制阶段读，不要在组合里读 value。 */
    val dialogBehindPageProgress: State<Float> get() = _dialogBehindPageProgress
    /** 面板可见或弹窗深度 >0：Home 冻结/灌帧门闩。强度变化不得再进 composition。 */
    val overlaySessionActive: State<Boolean> get() = _overlaySessionActive

    private fun syncOverlaySession() {
        val next = panelSessionActive || dialogDepth > 0
        if (_overlaySessionActive.value != next) {
            _overlaySessionActive.value = next
        }
    }

    fun updatePanelBackdropFromProgress(progress: Float, panelVisible: Boolean) {
        val next = overlayBackdropBlurIntensityFromProgress(progress)
        if (_panelBlurIntensity.floatValue != next) {
            _panelBlurIntensity.floatValue = next
        }
        val session = panelVisible || next > 0f
        if (panelSessionActive != session) {
            panelSessionActive = session
            syncOverlaySession()
        }
    }

    /** @deprecated 压暗 alpha 入口；面板须走 [updatePanelBackdropFromProgress] 以免再套慢启动曲线。 */
    fun updatePanelBackdropFromScrimAlpha(
        sheetScrimAlpha: Float,
        displayScrimAlpha: Float,
        panelVisible: Boolean,
    ) {
        val scrimAlpha = max(sheetScrimAlpha, displayScrimAlpha)
        val progress = if (UnifiedOverlayBackdropScrimAlpha <= 0f) {
            0f
        } else {
            (scrimAlpha / UnifiedOverlayBackdropScrimAlpha).coerceIn(0f, 1f)
        }
        updatePanelBackdropFromProgress(progress, panelVisible = panelVisible)
    }

    /**
     * overlay 遮罩 / 窗口 [dimAmount] → 糊。须先 [onDialogShown]；
     * 深度为 0 时强制清零，避免卸层后动画回调把糊写回来。
     */
    fun updateDialogBackdropFromScrimAlpha(scrimAlpha: Float) {
        if (dialogDepth <= 0) {
            if (_dialogBlurIntensity.floatValue != 0f) {
                _dialogBlurIntensity.floatValue = 0f
            }
            return
        }
        val next = overlayBackdropBlurIntensityFromScrimAlpha(scrimAlpha)
        if (_dialogBlurIntensity.floatValue != next) {
            _dialogBlurIntensity.floatValue = next
        }
    }

    fun updateDialogBehindPageProgress(progress: Float) {
        val next = progress.coerceIn(0f, 1f)
        if (_dialogBehindPageProgress.floatValue != next) {
            _dialogBehindPageProgress.floatValue = next
        }
    }

    fun onDialogShown() {
        dialogDepth += 1
        syncOverlaySession()
    }

    fun onDialogHidden() {
        dialogDepth = (dialogDepth - 1).coerceAtLeast(0)
        if (dialogDepth == 0) {
            _dialogBlurIntensity.floatValue = 0f
        }
        syncOverlaySession()
    }

    fun combinedBlurIntensity(): Float =
        max(_panelBlurIntensity.floatValue, _dialogBlurIntensity.floatValue)
}

val LocalOverlayBackdropHost = staticCompositionLocalOf<OverlayBackdropHost?> { null }

@Composable
fun rememberOverlayBackdropHost(): OverlayBackdropHost = remember { OverlayBackdropHost() }

/**
 * 注册弹窗背后糊生命周期。传 [scrimAlpha] 时与压暗同进度（overlay 进出）；
 * 窗口回落可不传，改由 dim 动画回调 [OverlayBackdropHost.updateDialogBackdropFromScrimAlpha]。
 */
@Composable
fun UnifiedOverlayDialogBackdropEffect(scrimAlpha: Float? = null) {
    val host = LocalOverlayBackdropHost.current ?: return
    androidx.compose.runtime.DisposableEffect(host) {
        host.onDialogShown()
        onDispose { host.onDialogHidden() }
    }
    if (scrimAlpha != null) {
        host.updateDialogBackdropFromScrimAlpha(scrimAlpha)
    }
}
