package com.xmankevin.lightspot.ui.unified
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.abs

/**
 * 快速滚动降质标志：true 时图片加载降低优先级 / 使用小尺寸，停止后恢复。
 * 由 UnifiedScrollbar（拖动滚动条）和列表快速滚动检测设置。
 */
val LocalFastScrolling = compositionLocalOf { false }

/**
 * 横屏父子级分割线拖动：true 时跳过卡片高度形变/列表位移动画等，**不改变**实时改宽交互。
 */
val LocalAdaptivePaneDragging = compositionLocalOf { false }

/**
 * 横屏父子级分割线 X 坐标（px），左 pane 宽度。0 = 竖屏单 pane。
 * UnifiedMenu 二级菜单据此在 anchor 所在 pane 坐标系内定位，与一级菜单同 pane，不跨分割线。
 */
val LocalLeftPaneSplitPx = compositionLocalOf { 0 }

/**
 * 横屏分栏 [Row] 左缘在窗口中的 X（px）。与 [LocalLeftPaneSplitPx] 相加得分割线窗口坐标。
 * 须含 NavigationRail 等 Row 外偏移，禁止仅用左栏宽度与 anchor 窗口坐标比较。
 */
val LocalSplitPaneRowOriginWindowX = compositionLocalOf { 0 }

/** 快滑 / 回顶 / 拖分割线：图片降质、减少 prefetch、跳过 crossfade 等（不改变布局语义）。 */
@Composable
fun interactionScrollDegraded(): Boolean =
    LocalFastScrolling.current ||
        LocalListScrollInProgress.current ||
        LocalProgrammaticScrollInProgress.current ||
        LocalAdaptivePaneDragging.current

/**
 * 列表任意滑动中（含慢速上划）：用于暂停非缓存封面解码、延后 logo 预取等。
 * 与 [LocalFastScrolling]（高速阈值）互补，不替代 Haze 毛玻璃逻辑。
 */
val LocalListScrollInProgress = compositionLocalOf { false }

/**
 * 与 [LocalFastScrolling] / [LocalListScrollInProgress] / [LocalProgrammaticScrollInProgress] 同值的可观察读取口。
 *
 * 实例在所属列表内不变，取它本身不会因滑动起停而重组；只在副作用、`snapshotFlow`、测量、绘制或
 * 动画开始时读取属性。卡片这类「只在加载 / 动画时机才关心滑动状态」的组件必须读这里，
 * 否则滑动起停会让屏上整批卡片重组。
 */
@ConsistentCopyVisibility
@Stable
data class ListScrollSignals internal constructor(
    private val fastScrolling: () -> Boolean,
    private val listScrolling: () -> Boolean,
    private val programmaticScrolling: () -> Boolean,
) {
    val isFastScrolling: Boolean get() = fastScrolling()
    val isListScrollInProgress: Boolean get() = listScrolling()
    val isProgrammaticScrollInProgress: Boolean get() = programmaticScrolling()

    companion object {
        val Idle = ListScrollSignals({ false }, { false }, { false })
    }
}

val LocalListScrollSignals = staticCompositionLocalOf { ListScrollSignals.Idle }

/**
 * 下发列表滑动状态的唯一入口：同时下发三个布尔 Local 与 [LocalListScrollSignals]，两者永远同值。
 * 传 null 的项沿用上层。禁止在别处直接 `provides` 这三个布尔 Local（见 ListScrollSignalsGuardTest）。
 */
@Composable
fun ProvideListScrollFlags(
    fastScrolling: (() -> Boolean)? = null,
    listScrolling: (() -> Boolean)? = null,
    programmaticScrolling: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val parent = LocalListScrollSignals.current
    val fastState = rememberUpdatedState(fastScrolling)
    val listState = rememberUpdatedState(listScrolling)
    val programmaticState = rememberUpdatedState(programmaticScrolling)
    val signals = remember(parent) {
        ListScrollSignals(
            fastScrolling = { fastState.value?.invoke() ?: parent.isFastScrolling },
            listScrolling = { listState.value?.invoke() ?: parent.isListScrollInProgress },
            programmaticScrolling = { programmaticState.value?.invoke() ?: parent.isProgrammaticScrollInProgress },
        )
    }
    CompositionLocalProvider(
        LocalFastScrolling provides signals.isFastScrolling,
        LocalListScrollInProgress provides signals.isListScrollInProgress,
        LocalProgrammaticScrollInProgress provides signals.isProgrammaticScrollInProgress,
        LocalListScrollSignals provides signals,
        content = content,
    )
}

private const val FastScrollSampleMinIntervalMs = 32L
private const val FastScrollExitThresholdRatio = 0.6f

internal fun resolveFastScrollingState(
    previous: Boolean,
    speedPxPerMs: Float,
    thresholdPxPerMs: Float,
): Boolean {
    val exitThreshold = thresholdPxPerMs * FastScrollExitThresholdRatio
    return if (previous) {
        speedPxPerMs >= exitThreshold
    } else {
        speedPxPerMs >= thresholdPxPerMs
    }
}

internal fun shouldProcessFastScrollSample(
    lastSampleElapsedMs: Long,
    nowElapsedMs: Long,
): Boolean = lastSampleElapsedMs == 0L || nowElapsedMs - lastSampleElapsedMs >= FastScrollSampleMinIntervalMs

/**
 * 统一卡片列表快速滚动检测包装器：根据 [listState] 的滚动速度计算「快速滚动」标志，并通过 [LocalFastScrolling] 下发。
 * 所有使用统一卡片/图片的列表应通过本函数包裹，以便后续调整统一生效。
 *
 * @param speedThresholdPxPerMs 判定为快速滚动的速度阈值（px/ms），默认与首页一致 8f。
 */
@Composable
fun ProvideFastScrolling(
    listState: LazyListState,
    speedThresholdPxPerMs: Float = 8f,
    content: @Composable () -> Unit
) {
    var isFastScrolling by remember { mutableStateOf(false) }
    var isListScrollInProgress by remember { mutableStateOf(false) }
    LaunchedEffect(listState, speedThresholdPxPerMs) {
        var lastPos = 0f
        var lastTime = 0L
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress
            )
        }.collect { (idx, off, isScrolling) ->
                if (isListScrollInProgress != isScrolling) isListScrollInProgress = isScrolling
                if (!isScrolling) {
                    if (isFastScrolling) isFastScrolling = false
                    lastPos = idx * 1000f + off
                    lastTime = 0L
                    return@collect
                }
                val now = SystemClock.elapsedRealtime()
                if (!shouldProcessFastScrollSample(lastTime, now)) return@collect
                val curPos = idx * 1000f + off
                if (lastTime != 0L) {
                    val dt = (now - lastTime).coerceAtLeast(1L)
                    val dy = abs(curPos - lastPos)
                    val speed = dy / dt
                    val next = resolveFastScrollingState(
                        previous = isFastScrolling,
                        speedPxPerMs = speed,
                        thresholdPxPerMs = speedThresholdPxPerMs
                    )
                    if (next != isFastScrolling) isFastScrolling = next
                }
                lastPos = curPos
                lastTime = now
            }
    }
    DisposableEffect(isListScrollInProgress) {
        if (isListScrollInProgress) {
            ListScrollSession.acquire()
            onDispose { ListScrollSession.release() }
        } else {
            onDispose { }
        }
    }
    val parentSignals = LocalListScrollSignals.current
    ProvideListScrollFlags(
        fastScrolling = { isFastScrolling },
        listScrolling = { isListScrollInProgress },
        programmaticScrolling = {
            parentSignals.isProgrammaticScrollInProgress || BackToTopScrollGuard.inProgressState.value
        },
        content = content,
    )
}
