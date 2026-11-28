package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 被盖住那层，与统一弹窗 / 面板打开时背后页面同一套（不模糊）：
 * 以中心缩到 0.97，整块区域盖一层 0.52 黑遮罩；盖上与退回时遮罩都和缩放同一条 460ms 强调曲线渐变
 *（进入随子页长出慢慢变暗，返回和上层收回同时结束），缩小后四周露出的是页面底色，遮罩一并盖住；
 * 再上一层按层数相乘。栈顶层跟手返回时按进度退回原样，松手过线后从手势退到的位置接着退回。
 */
@Composable
fun Modifier.fluxCovered(
    covered: Boolean,
    pad: Boolean,
    depth: Int = 1,
    animateOnFirstCover: Boolean = false,
    /** 本层就是外壳：四周那圈底色按它跟着变暗。 */
    ring: FluxCoverCoordinator? = null,
    /** 本层套在外壳里：外壳被盖住时，本层的压暗跟着外壳缩小的进度交给外壳。 */
    reportTo: FluxCoverCoordinator? = null,
): Modifier {
    // 上层松手过线后它的路由可能晚几帧才撤（正文收尾等）：这段时间本层已算露出来，不再跟着收回中的进度回到盖住态。
    var released by remember { mutableStateOf(false) }
    val committing = FluxBackGestureCoordinator.committing
    LaunchedEffect(covered, committing) {
        if (!covered) released = false else if (committing && depth <= 1) released = true
    }
    val shown = covered && !released
    val targetScale = if (shown) FluxFrameMotionPolicy.coveredScale(depth) else 1f
    val targetDim = if (shown) 1f - FluxFrameMotionPolicy.coveredBrightness(depth) else 0f
    val fromUncovered = animateOnFirstCover
    val scale = remember { Animatable(if (fromUncovered) 1f else targetScale) }
    val dim = remember { Animatable(if (fromUncovered) 0f else targetDim) }
    val followsGesture = shown && depth <= 1
    val followedGesture = remember { FluxCoverGestureStore() }
    val orientation = LocalConfiguration.current.orientation
    FluxGrowOriginStore.onOrientation(orientation)
    EntryAnchorStore.onOrientation(orientation)
    var laidOutOrientation by remember { mutableIntStateOf(orientation) }
    // 冷启动没盖页时为静止。盖上和收回的整段动画保持为假，收回落到原位才回到静止。
    var coverSettled by remember { mutableStateOf(true) }
    LaunchedEffect(targetScale, targetDim, orientation) {
        if (laidOutOrientation != orientation) {
            // 转屏不是一次盖上或揭开，直接落到新状态，不要播父栏+子栏的缩放和遮罩渐隐。
            laidOutOrientation = orientation
            scale.snapTo(targetScale)
            dim.snapTo(targetDim)
            coverSettled = coverSettledAtRest(shown, scale.value, dim.value)
            return@LaunchedEffect
        }
        // 跟手返回松手的那一帧本层已不再盖住：从手势退到的位置接着放大，不跳回盖住态重播。
        val p = FluxBackGestureCoordinator.progress.coerceIn(0f, 1f)
        if (!shown && followedGesture.value && p > 0f) {
            scale.snapTo(scale.value + (1f - scale.value) * p)
            dim.snapTo(dim.value * (1f - p))
        }
        followedGesture.value = followsGesture
        if (coverMotionLeavesRest(shown, scale.value, dim.value)) coverSettled = false
        val spec = tween<Float>(FluxFrameMotionPolicy.COVER_SCALE_MS, easing = FluxEasingEmphasized)
        coroutineScope {
            launch { scale.animateTo(targetScale, spec) }
            launch { dim.animateTo(targetDim, spec) }
        }
        coverSettled = coverSettledAtRest(shown, scale.value, dim.value)
    }
    val back = { if (followsGesture) FluxBackGestureCoordinator.progress.coerceIn(0f, 1f) else 0f }
    val latestBack = androidx.compose.runtime.rememberUpdatedState(back)
    // 静止且没盖住：不读页面底色，不上报压暗，不把圆环坐标挂到外壳上。
    val coverActive = coverShellAttached(shown, coverSettled)
    val shell = if (coverActive) reportTo else null
    val ringHost = if (coverActive) ring else null
    val currentDim = remember(dim, shell) {
        {
            dim.value * (1f - latestBack.value()) * (1f - (shell?.shellRecede() ?: 0f))
        }
    }
    if (shell != null) {
        DisposableEffect(shell, currentDim) {
            shell.innerDim = currentDim
            onDispose { if (shell.innerDim === currentDim) shell.innerDim = null }
        }
    }
    val shownScale = remember(scale) { { scale.value + (1f - scale.value) * latestBack.value() } }
    if (ringHost != null) {
        DisposableEffect(ringHost, shownScale) {
            ringHost.shellScale = shownScale
            onDispose { if (ringHost.shellScale === shownScale) ringHost.shellScale = null }
        }
    }
    val stage = if (coverActive) {
        com.xmankevin.lightspot.ui.theme.contentAreaBackground()
    } else {
        Color.Unspecified
    }
    return fluxCoverLayer(
        scale = shownScale,
        dim = currentDim,
        stage = stage,
        ring = ringHost,
    )
}

/** 盖着，或收回还没落到原位：圆环和压暗交接要留着。 */
internal fun coverShellAttached(shown: Boolean, settled: Boolean): Boolean = shown || !settled

/** 这一轮会离开静止。已经停在原位的冷启动不算。 */
internal fun coverMotionLeavesRest(shown: Boolean, scale: Float, dim: Float): Boolean =
    shown || scale < 0.9999f || dim > 0.005f

/** 没盖住，并且缩放和压暗都回到原位。 */
internal fun coverSettledAtRest(shown: Boolean, scale: Float, dim: Float): Boolean =
    !shown && scale >= 0.9999f && dim <= 0.005f

/**
 * 盖住效果的绘制：[stage] 底色与 [dim] 遮罩画在缩放层外（盖满本层区域），内容以中心按 [scale] 缩放。
 * 进度只在绘制里读。
 */
internal fun Modifier.fluxCoverLayer(
    scale: () -> Float,
    dim: () -> Float,
    stage: Color,
    ring: FluxCoverCoordinator? = null,
): Modifier = this
    .drawWithContent {
        val s = scale()
        if (s < 0.9999f) drawRect(stage)
        drawContent()
        val d = dim()
        if (d > 0.005f) drawRect(Color.Black.copy(alpha = d.coerceAtMost(1f)))
        if (s < 0.9999f && ring != null) {
            val inner = ring.innerDim?.invoke() ?: 0f
            val page = if (inner > 0.005f) ring.currentPage() else null
            if (page != null) {
                for (strip in coveredParentRingStrips(page, s, size.width, size.height)) {
                    val a = inner * strip.weight
                    if (a > 0.002f) drawRect(Color.Black.copy(alpha = a.coerceAtMost(1f)), topLeft = strip.rect.topLeft, size = strip.rect.size)
                }
            }
        }
    }
    .graphicsLayer {
        val s = scale()
        if (s >= 0.9999f) return@graphicsLayer
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin.Center
    }
    .then(
        if (ring != null) {
            Modifier.onGloballyPositioned { ring.shellCoordinates = it }
        } else {
            Modifier
        },
    )

/**
 * 外壳被盖住时四周露出的那圈底色。外壳里套着被盖住的栏目、盖在栏目上的页面又没长满时，栏目从页面周围露出来，
 * 它比这圈多压一层暗：这圈挨着栏目的部分跟着压到和栏目一样暗，挨着页面的部分按缝宽补暗，贴上时正好不补，
 * 外圈不比旁边亮。栏目身上那层暗同时按 [shellRecede] 交给外壳，外壳缩到位时栏目、页面、外圈一样暗。
 */
class FluxCoverCoordinator {
    /** 套在外壳里被盖住的栏目此刻画出来的压暗。 */
    internal var innerDim by mutableStateOf<(() -> Float)?>(null)

    /** 每个盖在栏目上的页面：给外壳缩放层里面的坐标，返回页面此刻占的矩形；没量到或看不见时为 null。 */
    internal val growPages = androidx.compose.runtime.mutableStateListOf<(LayoutCoordinates) -> Rect?>()

    /** 长满后整屏不透明的页面：都返回 true 时被它盖住的栏目看不见。 */
    internal val settledCovers = androidx.compose.runtime.mutableStateListOf<() -> Boolean>()

    /** 有页面已经长满、不透明地盖住整个外壳。绘制阶段读，打开 / 收回的每一帧跟着变。 */
    internal fun hiddenBySettledPage(): Boolean {
        for (i in settledCovers.indices) if (settledCovers[i]()) return true
        return false
    }

    /** 外壳缩放层里面的坐标（量页面位置用，不含外壳缩放）。 */
    internal var shellCoordinates: LayoutCoordinates? = null

    /** 外壳此刻的缩放。 */
    internal var shellScale by mutableStateOf<(() -> Float)?>(null)

    /**
     * 页面收尾时的屏幕圆角要乘的比例。外壳没缩时页面贴在屏幕角上，用屏幕圆角；
     * 外壳缩到被盖住的尺寸时页面的角已离开屏幕角，长满后是直角，收尾就收成直角。
     */
    internal fun endCornerScale(): Float {
        val s = shellScale?.invoke() ?: return 1f
        val covered = FluxFrameMotionPolicy.coveredScale(1)
        if (covered >= 0.9999f) return 1f
        return ((s - covered) / (1f - covered)).coerceIn(0f, 1f)
    }

    /** 外壳缩到被盖住尺寸的进度：没缩为 0，缩到位为 1。 */
    internal fun shellRecede(): Float = 1f - endCornerScale()

    /** 面积最大的那个页面此刻的矩形。 */
    internal fun currentPage(): Rect? {
        val shell = shellCoordinates ?: return null
        var page: Rect? = null
        for (entry in growPages) {
            val r = entry(shell) ?: continue
            if (page == null || r.width * r.height > page.width * page.height) page = r
        }
        return page
    }
}

/** 外圈里的一块：[weight] 为这块要补的栏目暗占整层的比例。 */
internal data class CoveredParentRingStrip(val rect: Rect, val weight: Float)

/**
 * 外圈要补的栏目暗。[page] 为外壳里的页面矩形，按 [shellScale] 换到本层。
 * 挨着露出来的栏目的外圈全暗；挨着页面的那段整条按「露出来的缝 / 外圈宽」补暗，
 * 缝收窄时整条一起变浅，贴上时正好不暗，圈里不出现一深一浅的内框。四角取相邻两边里更暗的。
 */
internal fun coveredParentRingStrips(page: Rect, shellScale: Float, width: Float, height: Float): List<CoveredParentRingStrip> {
    val cl = (width - width * shellScale) / 2f
    val ct = (height - height * shellScale) / 2f
    val cr = width - cl
    val cb = height - ct
    val cx = width / 2f
    val cy = height / 2f
    val hl = (cx + (page.left - cx) * shellScale).coerceIn(cl, cr)
    val hr = (cx + (page.right - cx) * shellScale).coerceIn(hl, cr)
    val ht = (cy + (page.top - cy) * shellScale).coerceIn(ct, cb)
    val hb = (cy + (page.bottom - cy) * shellScale).coerceIn(ht, cb)
    fun exposure(gap: Float, ring: Float) = if (ring <= 0.01f) 0f else (gap / ring).coerceIn(0f, 1f)
    val wl = exposure(hl - cl, cl)
    val wr = exposure(cr - hr, cl)
    val wt = exposure(ht - ct, ct)
    val wb = exposure(cb - hb, ct)
    val out = ArrayList<CoveredParentRingStrip>(16)
    fun add(l: Float, t: Float, r: Float, b: Float, w: Float) {
        if (r - l > 0.01f && b - t > 0.01f && w > 0f) out += CoveredParentRingStrip(Rect(l, t, r, b), w)
    }
    add(0f, ct, cl, ht, 1f)
    add(0f, ht, cl, hb, wl)
    add(0f, hb, cl, cb, 1f)
    add(cr, ct, width, ht, 1f)
    add(cr, ht, width, hb, wr)
    add(cr, hb, width, cb, 1f)
    add(cl, 0f, hl, ct, 1f)
    add(hl, 0f, hr, ct, wt)
    add(hr, 0f, cr, ct, 1f)
    add(cl, cb, hl, height, 1f)
    add(hl, cb, hr, height, wb)
    add(hr, cb, cr, height, 1f)
    add(0f, 0f, cl, ct, maxOf(wl, wt))
    add(cr, 0f, width, ct, maxOf(wr, wt))
    add(0f, cb, cl, height, maxOf(wl, wb))
    add(cr, cb, width, height, maxOf(wr, wb))
    return out
}

val LocalFluxCoverCoordinator = androidx.compose.runtime.compositionLocalOf<FluxCoverCoordinator?> { null }

private class FluxCoverGestureStore {
    var value = false
}
