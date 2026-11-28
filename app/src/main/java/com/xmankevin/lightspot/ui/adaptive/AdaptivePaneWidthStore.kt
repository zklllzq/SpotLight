package com.xmankevin.lightspot.ui.adaptive

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PREFS_NAME = "adaptive_layout_prefs"
private const val KEY_LEFT_PANE_WIDTH_DP = "left_pane_width_dp"

/** 拖动会话中，同一帧已提交过栏宽则后续 pointer 合并到下一 vsync。禁止再加 16ms/60Hz 地板——高刷屏会当成掉帧。 */
internal fun shouldCoalescePaneDragWidthWrite(
    sessionInProgress: Boolean,
    frameAlreadyScheduled: Boolean,
): Boolean = sessionInProgress && frameAlreadyScheduled

/** 栏宽越过 min/max 后的橡胶阻尼特征长度（dp）。限位外只剩这一点额外行程，禁止未阻尼跟手拉到屏边。 */
internal const val AdaptivePaneOvershootDampLimitDp = 120f

/**
 * 分割线与内容栏共用视觉宽：限位内 1:1；越过 min/max 后橡胶阻尼。
 * 光晕须裁在滑块手柄内，禁止用「滑块跟手到屏边」冒充跟手。
 */
internal fun dampedAdaptivePaneWidth(
    rawWidth: Dp,
    safeMin: Dp,
    maxPaneWidth: Dp,
): Dp {
    val totalRaw = rawWidth
    return if (totalRaw < safeMin) {
        val overshoot = (safeMin - totalRaw).value
        val damped = (overshoot * AdaptivePaneOvershootDampLimitDp) /
            (overshoot + AdaptivePaneOvershootDampLimitDp)
        safeMin - damped.dp
    } else if (totalRaw > maxPaneWidth) {
        val overshoot = (totalRaw - maxPaneWidth).value
        val damped = (overshoot * AdaptivePaneOvershootDampLimitDp) /
            (overshoot + AdaptivePaneOvershootDampLimitDp)
        maxPaneWidth + damped.dp
    } else {
        totalRaw
    }
}

/**
 * 自适应窗格布局分类，用于支撑不同设备形态下的独立宽度配置管理。
 */
enum class AdaptivePaneLayoutCategory {
    /** 平板的横屏状态 (Medium, isLandscape) */
    TABLET_LANDSCAPE,
    /** 折叠屏展开大屏后的四向 (Expanded) */
    FOLDABLE_EXPANDED,
    /** 默认/备用配置 */
    DEFAULT
}

/**
 * 大屏父子级左侧窗格宽度：全 Tab 共用，持久化到 SharedPreferences。
 * 拖拽过程仅更新内存；[persistWidth] 在 drag-end 时调用。
 *
 * 使用稳定对象引用，避免 [androidx.compose.ui.input.pointer.pointerInput] 捕获过期宽度导致无法拖动。
 */
class AdaptivePaneWidthHolder(
    private val store: AdaptivePaneWidthStore,
    initialWidthDp: Dp,
    private val category: AdaptivePaneLayoutCategory = AdaptivePaneLayoutCategory.DEFAULT,
    /** 分割线拖动会话（[AdaptivePaneDragSession.inProgress]）；由 [rememberAdaptivePaneWidthHolder] 从 [LocalAdaptivePaneDrag] 注入。 */
    private val isPaneDragInProgress: () -> Boolean = { false },
    private val defaultWidthDp: Dp = initialWidthDp,
) {
    private var userPreferredWidthDp: Dp = initialWidthDp

    var widthDp by mutableStateOf(initialWidthDp)
        private set

    /**
     * 相对 [widthDp] 的拖拽偏移。提交时已橡胶阻尼，滑块与内容栏共用 [visualWidthDp]。
     */
    var dragOffsetDp by mutableStateOf(0.dp)
        private set

    private var maxPaneWidth: Dp = initialWidthDp

    private fun safeMinWidth(): Dp =
        if (AdaptiveLayoutTokens.AdaptiveListPaneMinWidth > maxPaneWidth) {
            maxPaneWidth
        } else {
            AdaptiveLayoutTokens.AdaptiveListPaneMinWidth
        }

    /** 滑块 overlay 与左右栏共用的视觉宽（限位外仅为橡胶余量）。 */
    fun visualWidthDp(): Dp = widthDp + dragOffsetDp

    /**
     * 更新父栏可用最大宽度并裁剪 [widthDp]。
     *
     * 当 [max] 小于 [AdaptiveLayoutTokens.AdaptiveListPaneMinWidth] 时直接忽略（不更新 [maxPaneWidth]、不改 [widthDp]），
     * 避免旋转首帧 BoxWithConstraints 给出过窄约束时分割线闪到极小值；单测勿断言此路径会把 width 压到 max。
     */
    fun updateMaxPaneWidth(max: Dp) {
        // 旋转首帧 BoxWithConstraints 可能给出旧（竖屏窄）约束，max 过小会把 widthDp 压到最小，
        // 下一帧又恢复，造成分割线「最小值闪一下到记忆值」。仅当 max 合理（≥ 最小父宽）时才应用裁剪。
        if (max < AdaptiveLayoutTokens.AdaptiveListPaneMinWidth) return
        maxPaneWidth = max
        val safeMin = safeMinWidth()
        widthDp = userPreferredWidthDp.coerceIn(safeMin, maxPaneWidth)
    }

    private var isAtMinBoundary = false
    private var isAtMaxBoundary = false

    /** 拖拽中累加临时偏移量；限位外由 [commitAbsoluteDragWidth] 橡胶阻尼。 */
    fun addWidthDelta(delta: Dp, onBoundaryHit: () -> Unit = {}) {
        setAbsoluteDragWidth(widthDp + dragOffsetDp + delta, onBoundaryHit)
    }

    /**
     * 按**绝对目标宽度**设置拖拽偏移（相对当前已提交的 [widthDp]）。
     * 分割线跟手应走此路径：用「按下时视觉宽度 + 手指 root 位移」算目标，避免触控区随布局平移时增量 delta 失真。
     *
     * 拖动会话中同一 vsync 内多次 pointer 只提交一次 Snapshot，避免一帧多次整栏重测；
     * 每个 vsync 仍立即跟手（跟屏幕刷新，禁止 60Hz 地板）。
     */
    fun setAbsoluteDragWidth(absoluteWidth: Dp, onBoundaryHit: () -> Unit = {}) {
        notifyBoundaryHaptic(absoluteWidth, onBoundaryHit)
        val sessionInProgress = isPaneDragInProgress()
        if (shouldCoalescePaneDragWidthWrite(
                sessionInProgress = sessionInProgress,
                frameAlreadyScheduled = dragWidthFrameScheduled,
            )
        ) {
            pendingDragWidth = absoluteWidth
            return
        }
        commitAbsoluteDragWidth(absoluteWidth)
        if (sessionInProgress && !dragWidthFrameScheduled) {
            dragWidthFrameScheduled = true
            android.view.Choreographer.getInstance().postFrameCallback(dragWidthFrameCallback)
        }
    }

    private var pendingDragWidth: Dp? = null
    private var dragWidthFrameScheduled = false
    private val dragWidthFrameCallback = android.view.Choreographer.FrameCallback {
        dragWidthFrameScheduled = false
        val pending = pendingDragWidth
        pendingDragWidth = null
        if (pending != null) {
            commitAbsoluteDragWidth(pending)
        }
    }

    private fun notifyBoundaryHaptic(absoluteWidth: Dp, onBoundaryHit: () -> Unit) {
        val safeMin = safeMinWidth()
        val currentlyPastMin = absoluteWidth < safeMin
        val currentlyPastMax = absoluteWidth > maxPaneWidth
        if (currentlyPastMin && !isAtMinBoundary) {
            onBoundaryHit()
            isAtMinBoundary = true
        } else if (!currentlyPastMin) {
            isAtMinBoundary = false
        }
        if (currentlyPastMax && !isAtMaxBoundary) {
            onBoundaryHit()
            isAtMaxBoundary = true
        } else if (!currentlyPastMax) {
            isAtMaxBoundary = false
        }
    }

    private fun commitAbsoluteDragWidth(absoluteWidth: Dp) {
        val damped = dampedAdaptivePaneWidth(
            rawWidth = absoluteWidth,
            safeMin = safeMinWidth(),
            maxPaneWidth = maxPaneWidth,
        )
        dragOffsetDp = damped - widthDp
    }

    private fun flushPendingDragWidth() {
        android.view.Choreographer.getInstance().removeFrameCallback(dragWidthFrameCallback)
        dragWidthFrameScheduled = false
        val pending = pendingDragWidth
        pendingDragWidth = null
        if (pending != null) {
            commitAbsoluteDragWidth(pending)
        }
    }

    fun persistWidth(scope: CoroutineScope) {
        flushPendingDragWidth()
        isAtMinBoundary = false
        isAtMaxBoundary = false
        
        val safeMin = safeMinWidth()
        val finalWidth = visualWidthDp().coerceIn(safeMin, maxPaneWidth)
        val initialOvershoot = dragOffsetDp + (widthDp - finalWidth)
        
        userPreferredWidthDp = finalWidth
        store.saveWidthDp(category, userPreferredWidthDp.value)
        
        if (initialOvershoot == 0.dp) {
            widthDp = finalWidth
            dragOffsetDp = 0.dp
            return
        }
        
        // 分割线视觉位置保持，通过将 widthDp 设为 finalWidth 并让 dragOffsetDp 暂存 overshoot，
        // 然后通过协程平滑地将 dragOffsetDp 回弹减震至 0.dp。
        widthDp = finalWidth
        dragOffsetDp = initialOvershoot
        
        scope.launch {
            val startVal = initialOvershoot.value
            val animatable = androidx.compose.animation.core.Animatable(startVal)
            animatable.animateTo(
                targetValue = 0f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                )
            ) {
                dragOffsetDp = this.value.dp
            }
            dragOffsetDp = 0.dp
        }
    }

    fun seamAtLimit(): Boolean {
        val width = visualWidthDp().value
        return width < safeMinWidth().value - 0.5f || width > maxPaneWidth.value + 0.5f
    }

    fun resetToDefault(scope: CoroutineScope) {
        if (isPaneDragInProgress()) return
        flushPendingDragWidth()
        val target = defaultWidthDp.coerceIn(safeMinWidth(), maxPaneWidth)
        val start = visualWidthDp()
        userPreferredWidthDp = target
        store.saveWidthDp(category, target.value)
        widthDp = target
        dragOffsetDp = start - target
        scope.launch {
            val animatable = androidx.compose.animation.core.Animatable(dragOffsetDp.value)
            animatable.animateTo(
                targetValue = 0f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                ),
            ) {
                dragOffsetDp = this.value.dp
            }
            dragOffsetDp = 0.dp
        }
    }
}

/**
 * 大屏父子级左侧窗格宽度：全 Tab 共用，持久化到 SharedPreferences。
 * 支持协程防抖（Debounce），避免连续快速拖拽松手造成高频 IO。
 */
class AdaptivePaneWidthStore(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO),
    private val saveDelayMs: Long = 500L
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var saveJob: Job? = null

    private fun getCategoryKey(category: AdaptivePaneLayoutCategory): String = when (category) {
        AdaptivePaneLayoutCategory.TABLET_LANDSCAPE -> "tablet_landscape_width_dp"
        AdaptivePaneLayoutCategory.FOLDABLE_EXPANDED -> "foldable_expanded_width_dp"
        AdaptivePaneLayoutCategory.DEFAULT -> KEY_LEFT_PANE_WIDTH_DP
    }

    fun readWidthDp(category: AdaptivePaneLayoutCategory, defaultDp: Float): Float {
        val key = getCategoryKey(category)
        val saved = prefs.getFloat(key, -1f)
        return if (saved > 0f) saved else defaultDp
    }

    fun readWidthDp(defaultDp: Float): Float {
        return readWidthDp(AdaptivePaneLayoutCategory.DEFAULT, defaultDp)
    }

    fun saveWidthDp(category: AdaptivePaneLayoutCategory, widthDp: Float) {
        val key = getCategoryKey(category)
        // 取消上一次未执行的保存任务，实现防抖（Debounce）
        saveJob?.cancel()
        saveJob = scope.launch {
            if (saveDelayMs > 0) {
                delay(saveDelayMs)
            }
            prefs.edit().putFloat(key, widthDp).apply()
        }
    }

    fun saveWidthDp(widthDp: Float) {
        saveWidthDp(AdaptivePaneLayoutCategory.DEFAULT, widthDp)
    }
}

/**
 * 分割线宽度档：折叠屏展开 / 平板横屏 / 默认。
 * 直板机横屏宽边可达 Medium/Expanded，但短边 < [AdaptiveLayoutTokens.LargeScreenShortestWidthDp]，不得记入平板档。
 */
fun resolveAdaptivePaneLayoutCategory(
    adaptiveInfo: LightSpotAdaptiveInfo?,
): AdaptivePaneLayoutCategory {
    if (adaptiveInfo == null) return AdaptivePaneLayoutCategory.DEFAULT
    val isLargeScreenDevice =
        adaptiveInfo.foldingFeature != null ||
            adaptiveInfo.shortestWindowDp >= AdaptiveLayoutTokens.LargeScreenShortestWidthDp ||
            (adaptiveInfo.forceCandybarLandscapeUi && adaptiveInfo.isLandscape)
    return when {
        adaptiveInfo.foldingFeature != null &&
            adaptiveInfo.widthSizeClass != WindowWidthSizeClass.Compact ->
            AdaptivePaneLayoutCategory.FOLDABLE_EXPANDED
        isLargeScreenDevice &&
            adaptiveInfo.isLandscape &&
            adaptiveInfo.widthSizeClass != WindowWidthSizeClass.Compact ->
            AdaptivePaneLayoutCategory.TABLET_LANDSCAPE
        else -> AdaptivePaneLayoutCategory.DEFAULT
    }
}

@Composable
fun rememberAdaptivePaneWidthHolder(
    defaultWidth: Dp,
    maxPaneWidth: Dp,
): AdaptivePaneWidthHolder {
    val context = LocalContext.current
    val adaptiveInfo = LocalAdaptiveInfo.current
    val category = resolveAdaptivePaneLayoutCategory(adaptiveInfo)
    val store = remember { AdaptivePaneWidthStore(context) }
    val paneDrag = LocalAdaptivePaneDrag.current
    val holder = remember(store, category, paneDrag) {
        val saved = store.readWidthDp(category, defaultWidth.value)
        val initial = saved.dp
        AdaptivePaneWidthHolder(store, initial, category, paneDrag::inProgress, defaultWidth)
    }
    SideEffect {
        holder.updateMaxPaneWidth(maxPaneWidth)
    }
    return holder
}
