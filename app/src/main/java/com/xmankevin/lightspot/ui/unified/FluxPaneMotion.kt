package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.hdr.ReturnContentFadeStore
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 展开用这条：前段快、后段几乎停住。收回贴回入口时用同一条，后段才不会陡。 */
val FluxEasingEmphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** 方案稿 `--sp2`：收回时略过一点再落稳。 */
val FluxEasingSettle: Easing = CubicBezierEasing(0.3f, 1.12f, 0.4f, 1f)

/** 方案稿 `--std`：透明度、换篇。 */
val FluxEasingStandard: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** 方案稿 `--sp`：栏目切换位移。 */
val FluxEasingOvershoot: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/**
 * 页面此刻在外壳里占的矩形（外壳自身坐标，不含外壳缩放）；还没量到或已看不见时为 null。
 * 长满后就是页面层本身的位置，它不一定盖满外壳（底下可能还露着一截栏目）。
 */
internal fun FluxGrowCoordinator.grownRectIn(shell: LayoutCoordinates): Rect? {
    val hostCoords = bounds.coordinates?.takeIf { it.isAttached } ?: return null
    if (!shell.isAttached) return null
    val host = bounds.rect
    if (host.width < 1f || host.height < 1f) return null
    if (alpha.value <= 0f) return null
    val hostInShell = shell.localBoundingBoxOf(hostCoords, clipBounds = false)
    val p = progress.value
    if (p >= 0.9999f) return hostInShell
    val src = currentSource()?.rectInHost(hostCoords) ?: return null
    val local = growVisualRect(src, host.width, host.height, p)
    val a = shell.localPositionOf(hostCoords, local.topLeft)
    val b = shell.localPositionOf(hostCoords, local.bottomRight)
    return Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
}

private data class FluxGrowClip(
    val w: Float,
    val h: Float,
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(
            RoundRect(
                0f, 0f, w, h,
                topLeftCornerRadius = CornerRadius(topLeft),
                topRightCornerRadius = CornerRadius(topRight),
                bottomRightCornerRadius = CornerRadius(bottomRight),
                bottomLeftCornerRadius = CornerRadius(bottomLeft),
            ),
        )
}

/** 整页层贴合的屏幕四角（不封顶）：长出 / 收回 / 跟手返回过程中裁成和屏幕一样的圆角。 */
@Composable
fun rememberFluxScreenCorners(): SystemDisplayCornerRadii =
    rememberSystemDisplayCornerRadii(max = androidx.compose.ui.unit.Dp.Infinity)

/** 大屏右栏只贴屏幕外侧两角；靠分割线一侧是直角。手机整屏四角都贴。 */
@Composable
fun rememberFluxPaneCorners(pad: Boolean): SystemDisplayCornerRadii {
    val screen = rememberFluxScreenCorners()
    return if (pad) screen.copy(topStart = 0.dp, bottomStart = 0.dp) else screen
}

/**
 * 整页层长满后的四角，[FluxGrowPage] 与 [fluxPaneRole] 共用：栏目平移时置零。圆角离开屏幕角跟着栏走，
 * 角外透明处露出底下的黑底；子栈页挂在子页层里面，外层还裁着圆角，里层置零也挡不住。
 */
@Composable
internal fun rememberFluxSettledCorners(pad: Boolean): SystemDisplayCornerRadii {
    val paneCorners = rememberFluxPaneCorners(pad = pad)
    return if (LocalFluxColumnTraveling.current) SystemDisplayCornerRadii(0.dp, 0.dp, 0.dp, 0.dp) else paneCorners
}

/**
 * 长满后此刻是否按圆角裁切，[FluxGrowPage] 与 [fluxPaneRole] 共用。弹窗 / 面板背后整页先被裁成屏幕圆角
 * 再缩小模糊，透明的角会被糊成一圈粗圆弧；会话期间按整块矩形缩小模糊。右栏圆角只在贴屏一侧，由屏幕本身的圆角盖住。
 */
@Composable
internal fun rememberFluxSettledCornerClip(): () -> Boolean {
    val host = com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost.current ?: return { true }
    return remember(host) { { !host.overlaySessionActive.value } }
}

/** 本层在窗口里的位置，供长出 / 收回换算。 */
@Stable
class FluxLayerBoundsStore {
    var rect: Rect = Rect.Zero
        internal set
    var coordinates: LayoutCoordinates? = null
        internal set
}

/** 长出到 [p] 时页面在本层里实际占的矩形。 */
internal fun growVisualRect(src: Rect, hostWidth: Float, hostHeight: Float, p: Float): Rect {
    val l = src.left * (1f - p)
    val t = src.top * (1f - p)
    val w = (src.width + (hostWidth - src.width) * p).coerceAtLeast(1f)
    val h = (src.height + (hostHeight - src.height) * p).coerceAtLeast(1f)
    return Rect(l, t, l + w, t + h)
}

/**
 * 方案稿 `.a-lay` + `.a-in`：层从源矩形长到本层位置（裁切揭开，不压扁），内容按全尺寸排版、
 * 从左上角以 is = clamp(源宽/层宽, .6, 1) 缩放到 1。[progress] 0 在源处，1 在本层；[alpha] 为层透明度。
 */
fun Modifier.fluxGrowGeometry(
    bounds: FluxLayerBoundsStore,
    source: () -> FluxGrowSource?,
    progress: () -> Float,
    alpha: () -> Float,
    /** 长到本层位置时的四角：整页层传屏幕圆角；null = 直角。 */
    endCorners: SystemDisplayCornerRadii? = null,
    /** [endCorners] 此刻要乘的比例（外壳缩小时页面的角离开屏幕角，收尾圆角跟着收）。 */
    endCornerScale: () -> Float = { 1f },
    /** 长满后此刻是否按 [endCorners] 裁切；只在图层阶段读。 */
    endCornerClip: () -> Boolean = { true },
    /** 只有收回时跟着卡片走。打开过程中父栏滚动不带动这层。 */
    followLiveAnchor: () -> Boolean = { false },
): Modifier = this
    .onGloballyPositioned {
        bounds.coordinates = it
        val p = it.positionInWindowByCoordinateChain()
        bounds.rect = Rect(p.x, p.y, p.x + it.size.width, p.y + it.size.height)
    }
    .graphicsLayer {
        val p = progress()
        val host = bounds.rect
        val ready = host.width >= 1f && host.height >= 1f
        this.alpha = childPageLayerAlpha(alpha(), ready)
        if (!ready) {
            clip = false
            return@graphicsLayer
        }
        val from = source()
        if (p >= 0.9999f) {
            shadowElevation = 0f
            val corners = endCorners
            if (corners != null && endCornerClip()) {
                clip = true
                val scale = endCornerScale().coerceIn(0f, 1f)
                shape = FluxGrowClip(
                    host.width,
                    host.height,
                    topLeft = corners.topStart.toPx() * scale,
                    topRight = corners.topEnd.toPx() * scale,
                    bottomRight = corners.bottomEnd.toPx() * scale,
                    bottomLeft = corners.bottomStart.toPx() * scale,
                )
            } else {
                clip = false
            }
            return@graphicsLayer
        }
        // 源矩形已是本层坐标：进度 1 贴在本层原点，进度 0 落在入口上（入口在左栏时是负数，要能画出本层）。
        val src = from?.rectInHost(bounds.coordinates, followLiveAnchor()) ?: run {
            val w = FluxFrameMotionPolicy.GROW_FALLBACK_W_DP.dp.toPx()
            val h = FluxFrameMotionPolicy.GROW_FALLBACK_H_DP.dp.toPx()
            Rect(host.width / 2f - w / 2f, host.height / 2f - h / 2f, host.width / 2f + w / 2f, host.height / 2f + h / 2f)
        }
        val grown = growVisualRect(src, host.width, host.height, p)
        val l = grown.left
        val t = grown.top
        val w = grown.width
        val h = grown.height
        val inner = FluxFrameMotionPolicy.growInnerScale(src.width, host.width)
        val s = (inner + (1f - inner) * p).coerceAtLeast(0.05f)
        val defaultR = FluxFrameMotionPolicy.GROW_RADIUS_DP.dp.toPx()
        val k = p.coerceIn(0f, 1f)
        val radiusScale = childPageCornerScale(src.width, from?.rect?.width ?: src.width)
        val endScale = endCornerScale().coerceIn(0f, 1f)
        fun corner(start: Float?, end: androidx.compose.ui.unit.Dp?): Float {
            val startR = (start?.takeIf { it >= 0f } ?: defaultR) * radiusScale
            val e = (end?.toPx() ?: 0f) * endScale
            return (startR + (e - startR) * k).coerceAtLeast(0f) / s
        }
        translationX = l
        translationY = t
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(0f, 0f)
        clip = true
        shape = FluxGrowClip(
            w / s,
            h / s,
            topLeft = corner(from?.topLeft, endCorners?.topStart),
            topRight = corner(from?.topRight, endCorners?.topEnd),
            bottomRight = corner(from?.bottomRight, endCorners?.bottomEnd),
            bottomLeft = corner(from?.bottomLeft, endCorners?.bottomStart),
        )
        val travel = FluxFrameMotionPolicy.GROW_SHADOW_DP.dp.toPx()
        val cardRest = (from?.shadowElevation ?: CardRestingShadowElevation).toPx()
        val visual = growShadowElevation(
            progress = p,
            gapToHost = maxOf(l, t, host.width - (l + w), host.height - (t + h)),
            travel = travel,
            cardRest = cardRest,
        )
        // 投影画在这一层上，层本身还有缩放。除掉缩放，贴回卡片时屏幕上的高度才等于卡片投影。
        shadowElevation = visual / s
        ambientShadowColor = from?.shadowAmbient ?: CardShadowAmbientColor
        spotShadowColor = from?.shadowSpot ?: CardShadowSpotColor
    }

/**
 * 长大中的页面投影。贴着卡片时等于卡片自己的投影，长出越远越深，收回越近越浅。
 * 快贴满屏幕时收到 0：投影落在外圈上，一下撤掉那圈会跳亮。
 * [progress] 0 在卡片上，1 长满。[gapToHost] 是离屏幕四边最远的那条缝。[travel] 是行程里最深的高度。
 */
internal fun growShadowElevation(
    progress: Float,
    gapToHost: Float,
    travel: Float,
    cardRest: Float,
): Float {
    if (travel <= 0f) return cardRest.coerceAtLeast(0f)
    val lifted = progress.coerceIn(0f, 1f)
    val deep = cardRest + (travel - cardRest) * lifted
    val seat = (gapToHost / travel).coerceIn(0f, 1f)
    return (deep * seat).coerceAtLeast(0f)
}

/**
 * 层的打开 / 收回进度。首次组合时已打开的层（冷启动、转屏重挂）直接在位，不重播；
 * 但首次组合就是打开且刚点过一块（[FluxGrowOriginStore.isFresh]）时，是外壳随打开一起挂上，照常从那一块长出。
 */
@Stable
class FluxGrowCoordinator internal constructor(open: Boolean) {
    internal val progress = Animatable(if (open) 1f else 0f)
    internal val alpha = Animatable(if (open) 1f else 0f)
    /** 除飞行标题外的页面内容。收回一开始就淡，不跟整层后段的淡出绑在一起。 */
    internal val contentAlpha = Animatable(if (open) 1f else 0f)
    internal var source: FluxGrowSource? = null
    /** 这一页打开时的入口。后面再点别的卡、迷你播放器，不能改这一页的收回落点。 */
    internal var boundKey: String? = null
    /** 层身份：转屏重挂后按它取回 [boundKey]。 */
    internal var anchorIdentity: Any? = null
    /** 收回时才跟着入口卡片；打开时用点下那一瞬间的位置。 */
    internal var trackLiveAnchor: Boolean = false
    /** 播客全页：收回和展开同一条时长和曲线。无迷你播放器时渐隐提前，收缩仍走完。 */
    internal var closeMatchesOpen: Boolean = false
    /** 播客全页收回贴回迷你播放器时才溶进玻璃。收回卡片时不要。 */
    internal var dissolveToMiniPlayer: Boolean = false
    /** 形状已经贴上迷你播放器，开始把平面色溶进真玻璃。 */
    internal var glassDissolve: Boolean = false
    internal var endFadeEarly: Boolean = false
    /** 这一页打开 / 收回的时长。播客全页用 [FluxFrameMotionPolicy.PODCAST_GROW_MS]。 */
    internal var motionMs: Int = FluxFrameMotionPolicy.GROW_OPEN_MS
    val bounds = FluxLayerBoundsStore()

    internal fun currentSource(): FluxGrowSource? = source

    /** 右栏整组换 L2 时新进来的层：落点照常登记（收回仍回被点的入口），本身在位，由行程带进来。 */
    internal suspend fun openInPlace() {
        trackLiveAnchor = false
        glassDissolve = false
        boundKey = FluxGrowOriginStore.openedAnchorKey
        FluxGrowOriginStore.bindLayerAnchor(anchorIdentity, boundKey)
        source = FluxGrowOriginStore.take() ?: openedAnchorSource(boundKey)
        progress.snapTo(1f)
        alpha.snapTo(1f)
        contentAlpha.snapTo(1f)
    }

    internal suspend fun open() = coroutineScope {
        trackLiveAnchor = false
        glassDissolve = false
        boundKey = FluxGrowOriginStore.openedAnchorKey
        FluxGrowOriginStore.bindLayerAnchor(anchorIdentity, boundKey)
        source = FluxGrowOriginStore.take() ?: openedAnchorSource(boundKey)
        // 转屏当帧视图尺寸还是上一方向的。点下记下的矩形会偏，等布局稳定后再读卡片现在的位置。
        val captured = source
        val node = captured?.attachedAnchor()
            ?: boundKey?.let { EntryAnchorStore.liveAnchor(it) }
        if (node != null) {
            var seen = EntryAnchorStore.windowRectForAnchor(node)
            if (seen != null && (captured == null || !EntryAnchorStore.sameAnchorPlace(captured.rect, seen))) {
                repeat(2) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (!node.isAttached) return@repeat
                    EntryAnchorStore.windowRectForAnchor(node)?.let { seen = it }
                }
            }
            if (seen != null) {
                source = captured?.copy(rect = seen)
                    ?: restingGrowSource(seen, null, boundKey, node)
            }
        }
        progress.snapTo(0f)
        alpha.snapTo(0f)
        contentAlpha.snapTo(0f)
        launch { progress.animateTo(1f, tween(motionMs, easing = FluxEasingEmphasized)) }
        launch { alpha.animateTo(1f, tween(FluxFrameMotionPolicy.GROW_ALPHA_IN_MS, easing = FluxEasingStandard)) }
        launch { contentAlpha.animateTo(1f, tween(FluxFrameMotionPolicy.GROW_ALPHA_IN_MS, easing = FluxEasingStandard)) }
    }

    internal suspend fun close() = coroutineScope {
        trackLiveAnchor = true
        // 转屏后点下时的矩形还是上一方向的。收回前按这张卡现在的位置重读，避免总飞到旧坐标。
        boundKey?.let { key ->
            val node = EntryAnchorStore.liveAnchor(key)
            val seen = node?.let { EntryAnchorStore.windowRectForAnchor(it) }
                ?: EntryAnchorStore.liveRect(key)
            if (seen != null && seen.width > 1f && seen.height > 1f) {
                source = restingGrowSource(seen, source, key, node)
            }
        }
        boundKey?.let { key ->
            EntryAnchorStore.fill(key)?.let { live ->
                source = source?.copy(fill = live)
            }
        }
        FluxGrowOriginStore.currentFillOrNull()?.let { live ->
            source = source?.copy(fill = live)
        }
        glassDissolve = false
        if (closeMatchesOpen && source?.rect.let { it == null || it.width < 1f || it.height < 1f }) {
            val host = bounds.rect
            if (host.width > 1f && host.height > 1f) {
                val edge = host.width.coerceAtMost(host.height) * 0.18f
                val left = host.center.x - edge / 2f
                val top = host.bottom - edge
                source = FluxGrowSource(
                    rect = Rect(left, top, left + edge, top + edge),
                    topLeft = edge / 2f,
                    topRight = edge / 2f,
                    bottomRight = edge / 2f,
                    bottomLeft = edge / 2f,
                )
            }
        }
        val canShrink = source?.rect.let { it != null && it.width > 1f && it.height > 1f }
        if (canShrink) {
            val durationMs = if (closeMatchesOpen) {
                motionMs
            } else {
                FluxFrameMotionPolicy.GROW_CLOSE_MS
            }
            val motionEasing = if (closeMatchesOpen) FluxEasingEmphasized else FluxEasingSettle
            if (closeMatchesOpen) {
                progress.animateTo(0f, tween(durationMs, easing = motionEasing))
                if (dissolveToMiniPlayer) {
                    glassDissolve = true
                    alpha.snapTo(1f)
                    alpha.animateTo(0f, tween(PodcastGlassDissolveMs, easing = FluxEasingStandard))
                }
            } else {
            launch { progress.animateTo(0f, tween(durationMs, easing = motionEasing)) }
            val fadeDelay = if (endFadeEarly) 40 else FluxFrameMotionPolicy.GROW_ALPHA_OUT_DELAY_MS
            val fadeMs = if (endFadeEarly) {
                (durationMs - fadeDelay).coerceAtLeast(160)
            } else {
                FluxFrameMotionPolicy.GROW_ALPHA_OUT_MS
            }
            launch {
                contentAlpha.animateTo(0f, tween(FluxFrameMotionPolicy.GROW_CLOSE_MS, easing = FluxEasingStandard))
            }
            launch {
                alpha.animateTo(
                    0f,
                    tween(fadeMs, delayMillis = fadeDelay, easing = FluxEasingStandard),
                )
            }
            }
        } else {
            alpha.animateTo(0f, tween(FluxFrameMotionPolicy.DROP_MS, easing = FluxEasingStandard))
            contentAlpha.snapTo(0f)
        }
    }
}

@Composable
fun rememberFluxGrowState(opening: Boolean): FluxGrowCoordinator {
    val state = remember {
        FluxGrowCoordinator(opening && !FluxGrowOriginStore.isFresh())
    }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(opening) {
        if (first) {
            first = false
            if (!opening || state.alpha.value >= 1f) return@LaunchedEffect
        }
        if (opening) state.open() else state.close()
    }
    return state
}

fun Modifier.fluxGrowLayer(
    state: FluxGrowCoordinator,
    endCorners: SystemDisplayCornerRadii? = null,
    endCornerScale: () -> Float = { 1f },
    endCornerClip: () -> Boolean = { true },
): Modifier = fluxGrowGeometry(
    bounds = state.bounds,
    source = { state.currentSource() },
    progress = { state.progress.value },
    alpha = {
        val dissolve = state.alpha.value
        val shrinkingToBead = state.closeMatchesOpen &&
            state.dissolveToMiniPlayer &&
            state.trackLiveAnchor &&
            state.currentSource()?.rect.let { it != null && it.width > 1f && it.height > 1f }
        if (shrinkingToBead) {
            podcastCloseLayerAlpha(state.glassDissolve, dissolve)
        } else {
            dissolve
        }
    },
    endCorners = endCorners,
    endCornerScale = endCornerScale,
    endCornerClip = endCornerClip,
    followLiveAnchor = { state.trackLiveAnchor },
)

/** [openProgress] 为 1 时是页面底色，为 0 时是入口卡片底色。底色保持不透明。 */
internal fun childPageShellColor(page: Color, entry: Color, openProgress: Float): Color =
    androidx.compose.ui.graphics.lerp(entry, page, openProgress.coerceIn(0f, 1f))

/** 长出层还没量到尺寸时不画，避免整屏无裁切的图层露出来。 */
internal fun childPageLayerAlpha(requested: Float, boundsReady: Boolean): Float =
    if (!boundsReady) 0f else requested.coerceIn(0f, 1f)

/** 收回贴回卡片时的底色。前段保持页面色，后段才溶成卡片底色。 */
internal fun podcastCloseCardShell(
    page: Color,
    card: Color,
    progress: Float,
): Color = androidx.compose.ui.graphics.lerp(page, card, podcastCloseStyleMix(progress))

/** 收回贴回迷你播放器时的样式溶解。前段仍是全页；形状收到播放器附近才从 0 溶到 1。 */
internal fun podcastCloseStyleMix(progress: Float): Float {
    val start = 0.18f
    val p = progress.coerceIn(0f, 1f)
    if (p >= start) return 0f
    val t = ((start - p) / start).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 形状还在收时层不透明。贴上之后才用 [dissolve] 把平面色溶进真玻璃。 */
internal const val PodcastGlassDissolveMs = 160

internal fun podcastCloseLayerAlpha(dissolvingGlass: Boolean, dissolve: Float): Float =
    if (!dissolvingGlass) 1f else dissolve.coerceIn(0f, 1f)

/** 后段溶进收缩形状中心的那一块，跟着形状走，不另放一颗。 */
internal data class PodcastCloseFacePose(
    val leftPx: Float,
    val topPx: Float,
    val sizePx: Float,
    val iconFraction: Float,
)

internal fun podcastCloseFacePose(
    src: Rect,
    hostWidth: Float,
    hostHeight: Float,
    progress: Float,
): PodcastCloseFacePose {
    val p = progress.coerceIn(0f, 1f)
    val grown = growVisualRect(src, hostWidth, hostHeight, p)
    val inner = FluxFrameMotionPolicy.growInnerScale(src.width, hostWidth)
    val s = (inner + (1f - inner) * p).coerceAtLeast(0.05f)
    val screen = minOf(grown.width, grown.height).coerceAtLeast(1f)
    val bead = minOf(src.width, src.height).coerceAtLeast(1f)
    val layout = screen / s
    return PodcastCloseFacePose(
        leftPx = (grown.width - screen) / (2f * s),
        topPx = (grown.height - screen) / (2f * s),
        sizePx = layout,
        iconFraction = (MiniPlayerIconFraction * bead / screen).coerceIn(0.12f, MiniPlayerIconFraction),
    )
}

/** 收回时内容透明度。只乘在已经裁切的内容层上。 */
internal fun childPageContentDrawAlpha(contentFade: Float): Float = contentFade.coerceIn(0f, 1f)

/** 内容透明度一旦小于 1，内容层必须裁切，子绘制层才会进同一张图。 */
internal fun childPageFadeUsesClip(contentFade: Float): Boolean = contentFade < 0.999f

/**
 * 入口卡片若正被上层缩放，目测宽度和布局宽度不一样。圆角按这个比例收到目测大小。
 * 差太远说明这块矩形不可靠，保持布局圆角。
 */
internal fun childPageCornerScale(visualWidth: Float, layoutWidth: Float): Float {
    if (layoutWidth <= 1f || visualWidth <= 1f) return 1f
    val scale = visualWidth / layoutWidth
    return if (scale in 0.5f..1.5f) scale else 1f
}

/** 长出未贴满时为 false。页面溢出的采样条在这段时间收进页面里，不伸到屏幕边上。 */
internal val LocalFluxGrowSettled = androidx.compose.runtime.compositionLocalOf<() -> Boolean> { { true } }

/**
 * 方案稿 `.a-lay` 整页层：没打开时整块不组合；打开时先在源矩形处（alpha=0）组合完整页面，
 * 再从被点的那一块长出来；关页收回那一块，收回播完才卸掉。[modifier] 只在页面存在时生效。
 * [skipEnter]：转屏重挂等已在屏上时直接在位。[backEnabled] 且 [onBack] 非空时登记为跟手返回的栈顶。
 */
@Composable
fun FluxGrowPage(
    visible: Boolean,
    modifier: Modifier = Modifier,
    skipEnter: Boolean = false,
    backEnabled: Boolean = visible,
    onBack: (() -> Unit)? = null,
    /** 大屏右栏里：靠分割线一侧两角为直角，跟手返回按右栏缩放。 */
    pad: Boolean = false,
    /** 开着时换了内容（右栏换篇）：换成新点的那一块当收回落点，层本身不重新长出。 */
    sourceRefreshKey: Any? = null,
    /** 收回播完、页面卸掉之前调用。 */
    onCloseFinished: (() -> Unit)? = null,
    /** 本页盖在外壳里被盖住的栏目上：没长满时栏目从四周露出来，报给外壳那圈底色。 */
    revealsCoveredParent: Boolean = false,
    /**
     * 长满后整屏不透明（播客全页）：长满且不透明时报给外壳，被盖住的栏目停画；
     * 还在长出、一开始收回或开始变透明，当帧就不算盖住。
     */
    hidesCoveredParentWhenSettled: Boolean = false,
    /** 收回和展开同一条时长、同一条曲线。播客全页用，避免收起比展开快。 */
    closeMatchesOpen: Boolean = false,
    /** 收回落点是迷你播放器时，后段才溶成播放器样式。落点是卡片时只做形状过渡。 */
    dissolveToMiniPlayer: Boolean = false,
    /** 没有迷你播放器：收缩照走，渐隐提前开始，和收缩一起结束。 */
    endFadeEarly: Boolean = false,
    /** 这次是点开，不是转屏重挂：即使点下记录已经过期，也从入口长出来，不要第一帧就铺满。 */
    startClosed: Boolean = false,
    /** 调用方已经算好的整页圆角。竖屏播客全页用来避免转屏后系统读数变成 0。 */
    forcedCorners: SystemDisplayCornerRadii? = null,
    /** 层身份（路由 / 子页 id）。转屏重挂时按它取回打开时的入口，收回不飞去后来打开的卡。 */
    anchorIdentity: Any? = null,
    /** 层身份没登记过（另一方向的宿主打开、走的不是本层）时用的入口键。 */
    fallbackAnchorKey: String? = null,
    /** 收回后段，画在收缩形状中心。参数是图标占这块的比例，结束时和真播放器一样大。 */
    closingGlyph: (@Composable (iconFraction: Float) -> Unit)? = null,
    /** 右栏整组换 L2 时这层是新进来的那层：不从入口长出，在位按 [fluxPaneGroupMember] 的行程进来。 */
    enterByTravel: Boolean = false,
    content: @Composable () -> Unit,
) {
    var rendered by remember { mutableStateOf(visible) }
    val latestEnterByTravel = androidx.compose.runtime.rememberUpdatedState(enterByTravel)
    val grow = remember {
        FluxGrowCoordinator(open = visible && !startClosed && (skipEnter || !FluxGrowOriginStore.isFresh())).also {
            it.anchorIdentity = anchorIdentity
            it.boundKey = FluxGrowOriginStore.layerAnchor(anchorIdentity) ?: fallbackAnchorKey
        }
    }
    grow.anchorIdentity = anchorIdentity
    grow.closeMatchesOpen = closeMatchesOpen
    grow.dissolveToMiniPlayer = dissolveToMiniPlayer
    grow.endFadeEarly = endFadeEarly
    grow.motionMs = if (closeMatchesOpen) {
        FluxFrameMotionPolicy.PODCAST_GROW_MS
    } else {
        FluxFrameMotionPolicy.GROW_OPEN_MS
    }
    val latestOnCloseFinished = androidx.compose.runtime.rememberUpdatedState(onCloseFinished)
    var lastRefreshKey by remember { mutableStateOf(sourceRefreshKey) }
    if (lastRefreshKey != sourceRefreshKey) {
        lastRefreshKey = sourceRefreshKey
        if (visible && grow.alpha.value >= 1f) {
            grow.boundKey = FluxGrowOriginStore.openedAnchorKey ?: grow.boundKey
            FluxGrowOriginStore.bindLayerAnchor(anchorIdentity, grow.boundKey)
            grow.source = FluxGrowOriginStore.take() ?: openedAnchorSource(grow.boundKey)
        }
    }
    val toPortrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_PORTRAIT
    val latestToPortrait = androidx.compose.runtime.rememberUpdatedState(toPortrait)
    LaunchedEffect(visible, skipEnter) {
        if (visible) {
            rendered = true
            if (skipEnter) {
                grow.progress.snapTo(1f)
                grow.alpha.snapTo(1f)
                grow.contentAlpha.snapTo(1f)
            } else if (latestEnterByTravel.value) {
                grow.openInPlace()
            } else if (
                grow.alpha.value < 0.999f ||
                grow.progress.value < 0.999f ||
                grow.contentAlpha.value < 0.999f
            ) {
                // 收回被下一次打开打断时，层透明度可能还是 1，内容透明度已经到 0。只看层透明度会停在空白页。
                grow.open()
            }
        } else if (rendered) {
            com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate.coverReturnGlow()
            revealReturnEntryAfterRotation(grow)
            retargetReturnSource(grow, latestToPortrait.value)
            coroutineScope {
                val follow = launch { followLateReturnAnchor(grow) { latestToPortrait.value } }
                grow.close()
                follow.cancel()
            }
            FluxGrowOriginStore.releaseLayerAnchor(grow.anchorIdentity)
            latestOnCloseFinished.value?.invoke()
            rendered = false
        }
    }
    val coverRing = if (revealsCoveredParent) LocalFluxCoverCoordinator.current else null
    if (coverRing != null && rendered) {
        DisposableEffect(coverRing, grow) {
            val gaps = { shell: LayoutCoordinates -> grow.grownRectIn(shell) }
            coverRing.growPages.add(gaps)
            onDispose { coverRing.growPages.remove(gaps) }
        }
    }
    val settledRing = if (hidesCoveredParentWhenSettled) LocalFluxCoverCoordinator.current else null
    if (settledRing != null && rendered) {
        val latestVisible = androidx.compose.runtime.rememberUpdatedState(visible)
        DisposableEffect(settledRing, grow) {
            val covers = {
                latestVisible.value &&
                    grow.progress.value >= 0.9999f &&
                    grow.alpha.value >= 0.9999f &&
                    grow.contentAlpha.value >= 0.9999f
            }
            settledRing.settledCovers.add(covers)
            onDispose { settledRing.settledCovers.remove(covers) }
        }
    }
    val backKey = rememberFluxBackLayerKey(visible && backEnabled && onBack != null)
    val commit = rememberStableCallback { onBack?.invoke() }
    val settledCorners = rememberFluxSettledCorners(pad = pad)
    val corners = forcedCorners ?: settledCorners
    val settledCornerClip = rememberFluxSettledCornerClip()
    val fading = !visible && rendered
    if (fading) {
        DisposableEffect(grow) { onDispose { ReturnContentFadeStore.release(grow) } }
    }
    if (!visible && !rendered) return
    val pageColor = com.xmankevin.lightspot.ui.theme.contentAreaBackground()
    val cardColor = com.xmankevin.lightspot.ui.theme.cardPanelBackground()
    val beadColor = com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor()
    val dissolveStyle = fading && grow.closeMatchesOpen
    val dissolveToBead = dissolveStyle && grow.dissolveToMiniPlayer
    val closeProgress = if (dissolveToBead) grow.progress.value else 0f
    val styleMix = if (dissolveToBead) podcastCloseStyleMix(closeProgress) else 0f
    val face = if (styleMix > 0.02f && closingGlyph != null) {
        val host = grow.bounds.rect
        val src = grow.currentSource()?.rectInHost(grow.bounds.coordinates, grow.trackLiveAnchor)
        if (src != null && host.width > 1f && host.height > 1f) {
            podcastCloseFacePose(src, host.width, host.height, closeProgress)
        } else {
            null
        }
    } else {
        null
    }
    CompositionLocalProvider(
        LocalFluxGrowSettled provides { grow.progress.value >= 0.9999f },
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (onBack != null) {
                            Modifier.fluxBackLayer(backKey, pad = pad, enableEdgeSwipe = visible && backEnabled, onCommit = commit, corners = corners)
                        } else {
                            Modifier
                        },
                    )
                    .fluxGrowLayer(
                        grow,
                        corners,
                        // 竖屏整页的圆角跟屏幕走。外壳还在缩小压暗时，不能把拉起过程中的圆角乘成 0。
                        endCornerScale = if (forcedCorners != null) {
                            { 1f }
                        } else {
                            coverRing?.let { ring -> { ring.endCornerScale() } } ?: { 1f }
                        },
                        endCornerClip = settledCornerClip,
                    )
                    .drawBehind {
                        val entry = grow.currentSource()?.fill?.takeUnless { it == Color.Unspecified } ?: cardColor
                        val entryFill = com.xmankevin.lightspot.ui.theme.opaqueEntryFill(entry, pageColor)
                        val pageShell = childPageShellColor(
                            pageColor,
                            entryFill,
                            grow.progress.value,
                        )
                        val shell = when {
                            dissolveToBead -> androidx.compose.ui.graphics.lerp(
                                pageShell,
                                beadColor,
                                podcastCloseStyleMix(grow.progress.value),
                            )
                            // 收回卡片：前段保持页面底色，后段才溶成这张卡的底色。
                            dissolveStyle -> podcastCloseCardShell(pageColor, entryFill, grow.progress.value)
                            else -> pageShell
                        }
                        if (entry == UnifiedAuroraTransitionFill &&
                            grow.progress.value < 0.98f
                        ) {
                            drawUnifiedAuroraTransitionFill()
                        } else {
                            drawRect(shell)
                        }
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (fading) {
                                Modifier.graphicsLayer {
                                    val fade = if (dissolveStyle) {
                                        1f - podcastCloseStyleMix(grow.progress.value)
                                    } else {
                                        childPageContentDrawAlpha(grow.contentAlpha.value)
                                    }
                                    ReturnContentFadeStore.publish(grow, fade)
                                    alpha = fade
                                    clip = childPageFadeUsesClip(fade)
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    content()
                }
                if (face != null && closingGlyph != null) {
                    val density = LocalDensity.current
                    Box(
                        Modifier
                            .offset {
                                IntOffset(face.leftPx.roundToInt(), face.topPx.roundToInt())
                            }
                            .requiredSize(with(density) { face.sizePx.toDp() })
                            .graphicsLayer { alpha = podcastCloseStyleMix(grow.progress.value) },
                    ) {
                        closingGlyph(face.iconFraction)
                    }
                }
            }
        }
    }
}

/** 长出层外壳的进出场：只用来把层留在树里直到长出 / 收回播完，本身不改透明度。 */
fun fluxGrowHoldEnter(): EnterTransition =
    fadeIn(tween(FluxFrameMotionPolicy.GROW_OPEN_MS), initialAlpha = 1f)

fun fluxGrowHoldExit(): ExitTransition =
    fadeOut(
        tween(FluxFrameMotionPolicy.GROW_ALPHA_OUT_DELAY_MS + FluxFrameMotionPolicy.GROW_ALPHA_OUT_MS),
        targetAlpha = 1f,
    )

/** 右栏里一层页的角色，按进出方向取（方案稿 push / pop / 左栏换页）。 */
enum class FluxPaneRole {
    /** 从源矩形长出来（push、左栏换页的新页）。 */
    Grow,
    /** 被新页盖住，缩到 .94 压暗。 */
    Cover,
    /** 收回源矩形。 */
    Shrink,
    /** 左栏换成别的页：旧页 160ms 淡掉。 */
    Drop,
    /** 上面那层收回后露出来，从盖住态退回原样。 */
    Reveal,
    /** 子栏已经开着，再点父栏另一张卡：按两张卡的上下，整页平移，不再从卡片长一次。 */
    Travel,
}

/**
 * AnimatedContent 子项的长出 / 盖住 / 收回。进度挂在子项自己的 [transition] 上，
 * AnimatedContent 会一直留住退场子项直到这些动画播完。
 */
@Composable
fun Modifier.fluxPaneRole(
    transition: Transition<EnterExitState>,
    enterRole: () -> FluxPaneRole,
    exitRole: () -> FluxPaneRole,
    pad: Boolean,
    backKey: Any?,
    onBackCommit: (() -> Unit)?,
    edgeSwipeEnabled: Boolean,
    sourceRefreshKey: Any? = null,
    entersFromBelow: () -> Boolean = { true },
    /** 这一层自己的入口键（设置子页就是父栏那张卡的键）。为 null 时取挂上那一刻最近打开的入口。 */
    anchorKey: String? = null,
): Modifier {
    // 这一层挂上时就定好入口。之后在它里面再开子页会改全局的最近入口，收回这一层时不能跟着飞去那里。
    val boundKey = remember(anchorKey) { anchorKey ?: FluxGrowOriginStore.openedAnchorKey }
    // 必须在 take() 之前读。take() 会把点击记录用掉，后面再问 isFresh() 永远是假，打开动画就被跳过。
    val growFromClick = remember { enterRole() == FluxPaneRole.Grow && FluxGrowOriginStore.isFresh() }
    var source by remember {
        mutableStateOf(
            if (growFromClick) FluxGrowOriginStore.take() else openedAnchorSource(boundKey),
        )
    }
    var lastRefreshKey by remember { mutableStateOf(sourceRefreshKey) }
    if (lastRefreshKey != sourceRefreshKey) {
        lastRefreshKey = sourceRefreshKey
        if (transition.targetState == EnterExitState.Visible) FluxGrowOriginStore.take()?.let { source = it }
    }
    val bounds = remember { FluxLayerBoundsStore() }
    val toPortrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_PORTRAIT
    if (
        transition.targetState == EnterExitState.PostExit &&
        exitRole() == FluxPaneRole.Shrink &&
        source == null
    ) {
        source = openedAnchorSource(boundKey)
    }
    if (
        transition.targetState == EnterExitState.PostExit &&
        exitRole() == FluxPaneRole.Shrink
    ) {
        val key = boundKey
        val place = openedReturnPlacement(bounds.rect, toPortrait, key)
        val live = key?.let { EntryAnchorStore.liveAnchor(it) }
        val liveBounds = key?.let { EntryAnchorStore.liveRect(it) }
        val liveHere = place?.onScreen == true && live != null && liveBounds != null &&
            liveBounds.overlaps(place.viewport)
        if (liveHere && source?.holds(live) != true) {
            source = restingGrowSource(place.rect, source, key, live)
        } else if (!liveHere) {
            val target = flightRectForOpenedAnchor(bounds.rect, toPortrait, key)
            if (target != null && source?.rect != target) {
                source = restingGrowSource(target, source, key, anchor = null)
            }
        }
    }
    val settledExitRole = {
        val r = exitRole()
        if (r == FluxPaneRole.Shrink && source == null) FluxPaneRole.Drop else r
    }
    val commit = rememberStableCallback { onBackCommit?.invoke() }
    val grow by transition.animateFloat(
        transitionSpec = {
            when {
                EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible ->
                    if (growFromClick) {
                        tween(FluxFrameMotionPolicy.GROW_OPEN_MS, easing = FluxEasingEmphasized)
                    } else {
                        snap()
                    }
                EnterExitState.Visible isTransitioningTo EnterExitState.PostExit ->
                    if (settledExitRole() == FluxPaneRole.Shrink) {
                        tween(FluxFrameMotionPolicy.GROW_CLOSE_MS, easing = FluxEasingSettle)
                    } else {
                        snap()
                    }
                else -> snap()
            }
        },
        label = "fluxPaneGrow",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (growFromClick) 0f else 1f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> if (settledExitRole() == FluxPaneRole.Shrink) 0f else 1f
        }
    }
    val alpha by transition.animateFloat(
        transitionSpec = {
            when {
                EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible ->
                    if (growFromClick) {
                        tween(FluxFrameMotionPolicy.GROW_ALPHA_IN_MS, easing = FluxEasingStandard)
                    } else {
                        snap()
                    }
                EnterExitState.Visible isTransitioningTo EnterExitState.PostExit -> when (settledExitRole()) {
                    FluxPaneRole.Shrink -> tween(
                        FluxFrameMotionPolicy.GROW_ALPHA_OUT_MS,
                        delayMillis = FluxFrameMotionPolicy.GROW_ALPHA_OUT_DELAY_MS,
                        easing = FluxEasingStandard,
                    )
                    FluxPaneRole.Drop -> tween(FluxFrameMotionPolicy.DROP_MS, easing = FluxEasingStandard)
                    else -> tween(FluxFrameMotionPolicy.COVER_MS)
                }
                else -> snap()
            }
        },
        label = "fluxPaneAlpha",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (growFromClick) 0f else 1f
            EnterExitState.Visible -> 1f
            EnterExitState.PostExit -> when (settledExitRole()) {
                FluxPaneRole.Shrink, FluxPaneRole.Drop -> 0f
                else -> 1f
            }
        }
    }
    val travelEnter = enterRole() == FluxPaneRole.Travel
    val travelExit = exitRole() == FluxPaneRole.Travel
    val travelFade = remember { Animatable(if (travelEnter) 0f else 1f) }
    LaunchedEffect(transition.targetState, travelEnter, travelExit) {
        if (!travelEnter && !travelExit) {
            if (travelFade.value != 1f) travelFade.snapTo(1f)
            return@LaunchedEffect
        }
        if (transition.targetState == EnterExitState.PostExit) {
            travelFade.animateTo(
                0f,
                tween(FluxFrameMotionPolicy.TAB_FADE_OUT_MS, easing = FluxEasingStandard),
            )
        } else if (travelEnter) {
            travelFade.animateTo(
                1f,
                tween(
                    FluxFrameMotionPolicy.TAB_FADE_IN_MS,
                    delayMillis = FluxFrameMotionPolicy.TAB_FADE_IN_DELAY_MS,
                    easing = FluxEasingStandard,
                ),
            )
        }
    }
    val travelShift by transition.animateFloat(
        transitionSpec = {
            tween(FluxFrameMotionPolicy.COLUMN_SWITCH_MS, easing = FluxEasingOvershoot)
        },
        label = "fluxPaneTravel",
    ) { state ->
        if (enterRole() != FluxPaneRole.Travel && exitRole() != FluxPaneRole.Travel) {
            0f
        } else {
            val fromBelow = entersFromBelow()
            when (state) {
                EnterExitState.PreEnter -> if (fromBelow) 1f else -1f
                EnterExitState.Visible -> 0f
                EnterExitState.PostExit -> if (fromBelow) -1f else 1f
            }
        }
    }
    val cover by transition.animateFloat(
        transitionSpec = { tween(FluxFrameMotionPolicy.COVER_SCALE_MS, easing = FluxEasingEmphasized) },
        label = "fluxPaneCover",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (enterRole() == FluxPaneRole.Reveal) 1f else 0f
            EnterExitState.Visible -> 0f
            EnterExitState.PostExit -> if (settledExitRole() == FluxPaneRole.Cover) 1f else 0f
        }
    }
    val coverScale = FluxFrameMotionPolicy.coveredScale()
    val coverDim = 1f - FluxFrameMotionPolicy.coveredBrightness()
    val corners = rememberFluxSettledCorners(pad)
    val settledCornerClip = rememberFluxSettledCornerClip()
    val coverProgress = {
        val back = if (transition.targetState == EnterExitState.Visible) FluxBackGestureCoordinator.progress.coerceIn(0f, 1f) else 0f
        cover * (1f - back)
    }
    return this
        .fluxCoverLayer(
            scale = { 1f - (1f - coverScale) * coverProgress() },
            dim = { coverDim * coverProgress() },
            stage = com.xmankevin.lightspot.ui.theme.contentAreaBackground(),
        )
        .then(
            if (backKey != null && onBackCommit != null) {
                Modifier.fluxBackLayer(backKey, pad, enableEdgeSwipe = edgeSwipeEnabled, onCommit = commit, corners = corners)
            } else {
                Modifier
            },
        )
        .then(
            if (enterRole() == FluxPaneRole.Travel || exitRole() == FluxPaneRole.Travel) {
                Modifier.fluxPadParentTravel(travelShift, fade = travelFade)
            } else {
                Modifier
            },
        )
        .fluxGrowGeometry(
            bounds = bounds,
            source = { source },
            progress = { grow },
            alpha = { alpha },
            endCorners = corners,
            endCornerClip = settledCornerClip,
            followLiveAnchor = { transition.targetState == EnterExitState.PostExit },
        )
}
