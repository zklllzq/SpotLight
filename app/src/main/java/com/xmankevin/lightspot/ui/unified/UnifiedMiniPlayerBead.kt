package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeFloatingShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeProfile
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedMiniPlayerBeadChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 从底岛移出 / 收回底岛。占位和圆一起走，底岛跟着滑，不跳。 */
internal const val MiniPlayerTravelMs = 560
private const val BeadFadeOutMs = 200
internal val MiniPlayerBeadSize = 64.dp
private val BeadSize = MiniPlayerBeadSize
private val BeadSlotWidth = 76.dp
private const val BeadTrackAlpha = 0.07f
internal const val MiniPlayerIconFraction = 28.8f / 64f

/** 播放节拍约 400ms。大于这一拍的进度跳变（拖进度、快进快退）才让圆环渐变。 */
internal const val MiniPlayerRingSnapMaxDeltaMs = 800f
private const val MiniPlayerRingSeekAnimMs = 420
private const val MiniPlayerRingCatchUpMs = 180

internal fun miniPlayerRingSeekAnimates(deltaMs: Float): Boolean =
    deltaMs > MiniPlayerRingSnapMaxDeltaMs

/**
 * 进度环显示值。正常播放逐拍跳到位；拖进度、快进快退时渐变过去；换一集直接到位。
 */
@Composable
fun rememberMiniPlayerRingProgress(target: Float, durationMs: Long, episodeKey: Any?): Float {
    val clamped = target.coerceIn(0f, 1f)
    val ring = remember { Animatable(clamped) }
    var episode by remember { mutableStateOf(episodeKey) }
    LaunchedEffect(episodeKey, durationMs, clamped) {
        if (episodeKey != episode) {
            episode = episodeKey
            ring.snapTo(clamped)
            return@LaunchedEffect
        }
        val deltaMs = if (durationMs > 0L) abs(ring.value - clamped) * durationMs else 0f
        when {
            miniPlayerRingSeekAnimates(deltaMs) ->
                ring.animateTo(clamped, tween(MiniPlayerRingSeekAnimMs, easing = FluxEasingStandard))
            ring.isRunning ->
                ring.animateTo(clamped, tween(MiniPlayerRingCatchUpMs, easing = FluxEasingStandard))
            else -> ring.snapTo(clamped)
        }
    }
    return ring.value
}

/**
 * 和底岛同一块玻璃的 64 圆。按压、光晕和上下缘光走统一按钮那一套，光晕比圆钮小一圈。
 * 进度环画在这一层里面，跟点击、按压、拖拽一起动，长按打开全页时跟着这一颗消失。
 * 底板形变时只按左缘间距左右平移，不跟滑块的缩放。
 * 单击在双击窗口结束后切换播放，双击停止，长按打开全页。
 */
@Composable
fun UnifiedMiniPlayerBead(
    progress: Float,
    isPlaying: Boolean,
    anchorKey: String,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    stopCountdown: Boolean = false,
    countdownProgress: Float = 1f,
    /** 竖屏在底岛左侧，留出和岛的间距；横屏在栏目胶囊上方。 */
    growFromBottom: Boolean = false,
    cliId: String? = null,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val slot = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val arbiter = remember { MiniPlayerTapGate() }
    val pressState = rememberUnifiedInteractiveChromeState()
    val miniReveal by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(MiniPlayerTravelMs, easing = FluxEasingStandard),
        label = "miniReveal",
    )
    val shownProgress = if (stopCountdown) countdownProgress else progress
    val revealed = visible || miniReveal > 0.001f
    val slotWidth = if (growFromBottom) BeadSize else lerp(0.dp, BeadSlotWidth, miniReveal)
    val slotHeight = if (growFromBottom) lerp(0.dp, BeadSlotWidth, miniReveal) else BeadSize
    val plate = LocalBottomCapsulePlateStore.current
    val circleShape = CircleShape
    val topPlateOccluder = LocalLandscapeTopPlateOccluder.current
    DisposableEffect(topPlateOccluder, growFromBottom) {
        onDispose {
            if (growFromBottom) topPlateOccluder?.bead = null
        }
    }
    if (!revealed) {
        SideEffect { if (growFromBottom) topPlateOccluder?.bead = null }
        return
    }
    Box(
        modifier
            .width(slotWidth)
            .height(slotHeight),
    ) {
        Box(
            Modifier
                .align(if (growFromBottom) Alignment.TopCenter else Alignment.CenterStart)
                .requiredSize(BeadSize)
                .graphicsLayer {
                    alpha = miniReveal
                    val emerge = 1f - miniReveal
                    val travel = BeadSize.toPx()
                    val width = plate.widthPx
                    val scale = bottomCapsuleShellPressScale(
                        width,
                        plate.pressProgress,
                        BottomCapsulePressExtraDp.dp.toPx(),
                    )
                    val plateShift = bottomCapsulePlateLeftEdgeDeltaPx(
                        widthPx = width,
                        pivotX = 0.5f,
                        scaleX = scale,
                        translationX = 0f,
                    )
                    // 竖屏从岛里往左移出，并跟左缘。横屏从岛里往上移出，并跟上缘。圆始终是整圆，自己不缩放。
                    translationX = if (growFromBottom) 0f else plateShift + emerge * travel
                    translationY = if (growFromBottom) plateShift + emerge * travel else 0f
                    clip = false
                },
        ) {
        UnifiedInteractiveChromeHost(
            profile = UnifiedInteractiveChromeProfile.CircleButton,
            enabled = revealed,
            onClick = {
                if (arbiter.onTap(SystemClock.uptimeMillis()) == MiniPlayerTapOutcome.Stop) {
                    onStop()
                } else {
                    scope.launch {
                        delay(MiniPlayerDoubleTapWindowMs)
                        if (arbiter.onWindowElapsed(SystemClock.uptimeMillis()) ==
                            MiniPlayerTapOutcome.TogglePlayback
                        ) {
                            onToggle()
                        }
                    }
                }
            },
            onLongClick = {
                arbiter.cancel()
                captureOrigin(slot.value, view, density, anchorKey)
                onOpen()
            },
            modifier = Modifier
                .unifiedHitIf(cliId)
                .onGloballyPositioned { coords ->
                    slot.value = coords
                    if (coords.isAttached) {
                        val p = coords.positionInWindowByCoordinateChain()
                        val radius = minOf(coords.size.width, coords.size.height) / 2f
                        EntryAnchorStore.report(
                            anchorKey,
                            Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height),
                            floatArrayOf(radius, radius, radius, radius),
                            coords,
                            listId = EntryAnchorStore.LIST_CHROME,
                        )
                    }
                },
            shape = circleShape,
            tuning = UnifiedMiniPlayerBeadChromeTuning,
            hitSize = BeadSize,
            visualSize = BeadSize,
            state = pressState,
            pivotEnabled = false,
            shadowModifier = Modifier.graphicsLayer {
                shadowElevation = UnifiedChromeFloatingShadowElevation.toPx()
                shape = circleShape
                clip = false
            },
        ) {
            val visualPx = with(density) { IntSize(BeadSize.roundToPx(), BeadSize.roundToPx()) }
            Box(
                Modifier
                    .requiredSize(BeadSize)
                    .then(
                        // 在按压缩放与形变层之内取形状，父栏顶板镂空才跟着播放器的拉伸和位移走。
                        if (growFromBottom && topPlateOccluder != null) {
                            Modifier.onGloballyPositioned {
                                topPlateOccluder.bead = it.toTopPlateOccluder()
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                FrostedBarBackgroundLayer(
                    barColor = frostedChromeBarColor(),
                    modifier = Modifier.matchParentSize(),
                    shape = circleShape,
                    preferPageContentBackdrop = true,
                    style = LiquidGlassSolutionCStyle.BottomBar,
                )
                UnifiedButtonEdgeLightingOverlay(shape = circleShape)
                MiniPlayerBeadGlyph(
                    progress = shownProgress,
                    isPlaying = isPlaying,
                    stopCountdown = stopCountdown,
                    modifier = Modifier.matchParentSize().zIndex(2f),
                )
            }
            pressState.updateContentSize(visualPx)
        }
        }
    }
}

/**
 * 播放钮和进度环。父级给多大就画多大的整圆，不跟着槽位从 0 长出来。
 * 收回全页时同一颗画在收缩形状里，和底下的迷你播放器重合。
 */
@Composable
internal fun MiniPlayerBeadGlyph(
    progress: Float,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    stopCountdown: Boolean = false,
    iconFraction: Float = MiniPlayerIconFraction,
) {
    val iconTint = MaterialTheme.colorScheme.onSurface
    val progressColor = if (stopCountdown) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = BeadTrackAlpha)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = Stroke(
                width = size.minDimension * BottomCapsuleIslandInset.value / BeadSize.value,
                cap = StrokeCap.Round,
            )
            val radius = (size.minDimension / 2f) - stroke.width / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = trackColor, radius = radius, center = center, style = stroke)
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                style = stroke,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
            )
        }
        Crossfade(
            targetState = when {
                stopCountdown -> 2
                isPlaying -> 1
                else -> 0
            },
            animationSpec = tween(BeadFadeOutMs, easing = FluxEasingStandard),
            modifier = Modifier.fillMaxSize(iconFraction.coerceIn(0.08f, MiniPlayerIconFraction)),
            label = "miniPlayPause",
        ) { iconState ->
            val playing = iconState == 1
            val stopping = iconState == 2
            Icon(
                imageVector = when {
                    stopping -> Icons.Default.Stop
                    playing -> Icons.Default.Pause
                    else -> Icons.Default.PlayArrow
                },
                contentDescription = when {
                    stopping -> "停止"
                    playing -> "暂停"
                    else -> "播放"
                },
                modifier = Modifier.fillMaxSize(),
                tint = iconTint,
            )
        }
    }
}

private fun captureOrigin(
    coords: LayoutCoordinates?,
    view: android.view.View,
    density: androidx.compose.ui.unit.Density,
    anchorKey: String,
) {
    val captured = coords != null && coords.isAttached
    if (!captured) return
    FluxGrowOriginStore.capture(
        coords,
        view.width.toFloat(),
        view.height.toFloat(),
        shape = CircleShape,
        density = density,
    )
    FluxGrowOriginStore.noteOpenedAnchor(anchorKey)
}
