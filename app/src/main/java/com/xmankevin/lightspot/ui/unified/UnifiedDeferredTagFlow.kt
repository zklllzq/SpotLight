package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 同一轮标签过渡只跑一次。弹窗把内容测了两遍，两遍共用这一份，避免两套动画抢高度。
 */
internal class TagMorphGate {
    var followMeasured by mutableStateOf(false)
    val move = Animatable(0f)
    val fade = Animatable(0f)
    var started = false
    var plan by mutableStateOf<TagMorphPlan?>(null)
}

internal val LocalTagMorphGate = compositionLocalOf<TagMorphGate?> { null }

@Composable
internal fun ProvideTagMorphGate(content: @Composable () -> Unit) {
    val gate = remember { TagMorphGate() }
    CompositionLocalProvider(LocalTagMorphGate provides gate, content = content)
}

internal data class TagSlotPose(val x: Int, val y: Int, val width: Int)

internal data class TagMorphPlan(
    val slots: List<TagMorphSlot>,
    val startHeight: Int,
    val endHeight: Int,
)

internal data class TagMorphSlot(
    val start: TagSlotPose,
    val end: TagSlotPose,
)

/**
 * 加载标签和结果标签按序号一一对应。
 * 宽度和位置过渡到最终排版；圆点和文字只做淡入淡出，文字不跟着中间宽度重排。
 * 快于 [UnifiedDeferredRevealPolicy.SkipIfReadyWithinMs] 的结果不经过加载态。
 */
@Composable
fun <T> UnifiedDeferredTagFlow(
    items: List<T>?,
    loadingCount: Int,
    modifier: Modifier = Modifier,
    bottomInset: Dp = DenseTagPagerShadowClipOverflow,
    item: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val reveal = rememberUnifiedDeferredReveal(items != null)
    val ambient = LocalTagMorphGate.current
    val owned = remember { TagMorphGate() }
    val gate = ambient ?: owned
    val ellipsis = remember { mutableFloatStateOf(0f) }
    val ellipsisPhase = remember { EllipsisPhaseStore(ellipsis) }
    val widths = remember { NaturalWidthStore() }
    var dotsOn by remember { mutableStateOf(false) }
    var flowWidth by remember { mutableIntStateOf(0) }
    LaunchedEffect(reveal.phase, reveal.showedLoading) {
        if (reveal.showedLoading && reveal.phase != UnifiedDeferredRevealPolicy.Phase.Hidden) {
            dotsOn = true
        }
    }
    LaunchedEffect(reveal.phase, reveal.showedLoading, widths.epoch, flowWidth, items) {
        val readyItems = items
        if (reveal.phase != UnifiedDeferredRevealPolicy.Phase.Revealed || !reveal.showedLoading) return@LaunchedEffect
        if (gate.plan != null || flowWidth == 0 || readyItems == null) return@LaunchedEffect
        if (!widths.ready(readyItems.size)) return@LaunchedEffect
        gate.plan = buildMorphPlan(
            loadingCount = loadingCount,
            itemCount = readyItems.size,
            naturalWidths = widths.values,
            flowWidth = flowWidth,
            loadingWidth = widths.loadingWidth,
            rowHeight = widths.rowHeight,
            gap = widths.gap,
        )
    }
    LaunchedEffect(gate.plan) {
        if (gate.plan == null || gate.started) return@LaunchedEffect
        gate.started = true
        gate.followMeasured = true
        gate.move.snapTo(0f)
        gate.fade.snapTo(0f)
        coroutineScope {
            launch { gate.move.animateTo(1f, UnifiedTagMoveSpec) }
            launch { gate.fade.animateTo(1f, UnifiedTagFadeSpec) }
        }
        gate.followMeasured = false
        dotsOn = false
    }
    LaunchedEffect(dotsOn) {
        if (!dotsOn) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val cycle = ((now - start) / UnifiedEllipsisCycleNs).toFloat()
            ellipsis.floatValue = cycle - floor(cycle)
        }
    }
    if (reveal.phase == UnifiedDeferredRevealPolicy.Phase.Hidden) return
    val readyItems = items
    Column(modifier.fillMaxWidth().graphicsLayer { clip = false }) {
        if (!reveal.showedLoading && readyItems != null) {
            UnifiedTagFlow {
                readyItems.forEach { value -> item(value, Modifier) }
            }
        } else if (reveal.showedLoading || readyItems == null) {
            val slotCount = when {
                readyItems == null -> loadingCount
                else -> max(loadingCount, readyItems.size)
            }
            MorphTagLayout(
                slotCount = slotCount,
                items = readyItems,
                gate = gate,
                phase = ellipsisPhase,
                widths = widths,
                onFlowWidth = { width -> if (flowWidth != width) flowWidth = width },
                itemContent = item,
            )
        }
        val showInset = readyItems == null || readyItems.isNotEmpty() || reveal.showedLoading
        if (showInset && bottomInset > 0.dp) {
            Spacer(Modifier.height(bottomInset))
        }
    }
}

private class EllipsisPhaseStore(
    private val clock: androidx.compose.runtime.MutableFloatState,
) : State<Float> {
    override val value: Float get() = clock.floatValue
}

private class NaturalWidthStore {
    val values = IntArray(32) { -1 }
    var epoch by mutableIntStateOf(0)
    var loadingWidth: Int = 0
    var rowHeight: Int = 0
    var gap: Int = 0

    fun report(index: Int, width: Int) {
        if (index !in values.indices || values[index] == width) return
        values[index] = width
        epoch++
    }

    fun setLoadingSize(width: Int, height: Int) {
        if (loadingWidth == width && rowHeight == height) return
        loadingWidth = width
        rowHeight = height
        epoch++
    }

    fun updateGap(value: Int) {
        if (gap == value) return
        gap = value
        epoch++
    }

    fun ready(itemCount: Int): Boolean {
        if (loadingWidth <= 0 || rowHeight <= 0 || gap <= 0) return false
        for (index in 0 until itemCount) {
            if (values[index] < 0) return false
        }
        return true
    }
}

@Composable
private fun <T> MorphTagLayout(
    slotCount: Int,
    items: List<T>?,
    gate: TagMorphGate,
    phase: State<Float>,
    widths: NaturalWidthStore,
    onFlowWidth: (Int) -> Unit,
    itemContent: @Composable (T, Modifier) -> Unit,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false },
        content = {
            repeat(slotCount) { index ->
                key(index) {
                    MorphTag(
                        index = index,
                        item = items?.getOrNull(index),
                        gate = gate,
                        phase = phase,
                        onNaturalWidth = { width -> widths.report(index, width) },
                        onLoadingSize = { width, height -> widths.setLoadingSize(width, height) },
                        itemContent = itemContent,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val gap = TopBarFilterChipSpacing.roundToPx()
        widths.updateGap(gap)
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        onFlowWidth(maxWidth)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val plan = gate.plan
        val move = if (plan == null) 0f else gate.move.value.coerceIn(0f, 1f)
        val loadingWidth = widths.loadingWidth.coerceAtLeast(1)
        val rowHeight = widths.rowHeight.coerceAtLeast(1)
        val height: Int
        val poses: List<TagSlotPose>
        if (plan == null) {
            val flow = tagFlowPlacement(
                widths = IntArray(slotCount) { loadingWidth },
                heights = IntArray(slotCount) { rowHeight },
                maxWidth = maxWidth,
                gap = gap,
            )
            poses = flow.offsets.map { TagSlotPose(it.x, it.y, loadingWidth) }
            height = flow.height
        } else {
            poses = plan.slots.map { slot ->
                TagSlotPose(
                    x = lerp(slot.start.x, slot.end.x, move),
                    y = lerp(slot.start.y, slot.end.y, move),
                    width = lerp(slot.start.width, slot.end.width, move).coerceAtLeast(0),
                )
            }
            height = lerp(plan.startHeight, plan.endHeight, move)
        }
        layout(maxWidth.coerceAtLeast(0), height.coerceAtLeast(0)) {
            placeables.forEachIndexed { index, placeable ->
                val pose = poses.getOrNull(index) ?: return@forEachIndexed
                placeable.place(pose.x, pose.y)
            }
        }
    }
}

@Composable
private fun <T> MorphTag(
    index: Int,
    item: T?,
    gate: TagMorphGate,
    phase: State<Float>,
    onNaturalWidth: (Int) -> Unit,
    onLoadingSize: (Int, Int) -> Unit,
    itemContent: @Composable (T, Modifier) -> Unit,
) {
    val value = item
    Layout(
        modifier = Modifier.graphicsLayer { clip = false },
        content = {
            Box(Modifier.graphicsLayer { alpha = 1f - gate.fade.value }) {
                UnifiedLoadingTag(
                    phase = phase,
                    modifier = Modifier.fillMaxWidth(),
                    width = null,
                )
            }
            if (value != null) {
                Box(Modifier.graphicsLayer { alpha = gate.fade.value }) {
                    itemContent(value, Modifier)
                }
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(
            minWidth = 0,
            minHeight = 0,
            maxWidth = Constraints.Infinity,
            maxHeight = Constraints.Infinity,
        )
        val content = if (value != null) measurables.getOrNull(1)?.measure(loose) else null
        if (content != null && content.width > 0) onNaturalWidth(content.width)
        val slot = gate.plan?.slots?.getOrNull(index)
        val fraction = if (slot == null) 0f else gate.move.value.coerceIn(0f, 1f)
        val loadingWidth = UnifiedLoadingTagWidth.roundToPx()
        val widthPx = if (slot == null) {
            loadingWidth
        } else {
            lerp(slot.start.width, slot.end.width, fraction).coerceAtLeast(0)
        }
        val loading = if (widthPx > 0) {
            measurables[0].measure(
                Constraints(
                    minWidth = widthPx,
                    maxWidth = widthPx,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                ),
            )
        } else {
            null
        }
        if (slot == null && loading != null) onLoadingSize(loading.width, loading.height)
        val height = max(loading?.height ?: 0, content?.height ?: 0)
        layout(widthPx, height) {
            loading?.place(0, 0)
            content?.place(0, 0)
        }
    }
}

private fun buildMorphPlan(
    loadingCount: Int,
    itemCount: Int,
    naturalWidths: IntArray,
    flowWidth: Int,
    loadingWidth: Int,
    rowHeight: Int,
    gap: Int,
): TagMorphPlan {
    val count = max(loadingCount, itemCount)
    val startFlow = tagFlowPlacement(
        widths = IntArray(count) { loadingWidth },
        heights = IntArray(count) { rowHeight },
        maxWidth = flowWidth,
        gap = gap,
    )
    val finalWidths = IntArray(count) { index ->
        if (index < itemCount) naturalWidths[index].coerceAtLeast(0) else 0
    }
    val finalHeights = IntArray(count) { rowHeight }
    val endFlow = tagFlowPlacement(
        widths = finalWidths,
        heights = finalHeights,
        maxWidth = flowWidth,
        gap = gap,
    )
    val slots = ArrayList<TagMorphSlot>(count)
    for (index in 0 until count) {
        val startOffset = startFlow.offsets.getOrElse(index) { IntOffset.Zero }
        val endOffset = endFlow.offsets.getOrElse(index) { startOffset }
        val endWidth = if (index < itemCount) naturalWidths[index].coerceAtLeast(0) else 0
        slots += TagMorphSlot(
            start = TagSlotPose(startOffset.x, startOffset.y, loadingWidth),
            end = TagSlotPose(endOffset.x, endOffset.y, endWidth),
        )
    }
    return TagMorphPlan(slots = slots, startHeight = startFlow.height, endHeight = endFlow.height)
}

private fun lerp(start: Int, end: Int, fraction: Float): Int =
    start + ((end - start) * fraction).toInt()

internal data class TagFlowPlacement(
    val height: Int,
    val offsets: List<IntOffset>,
)

/** 按给定宽度换行。宽度为 0 的槽位不占位。 */
internal fun tagFlowPlacement(
    widths: IntArray,
    heights: IntArray,
    maxWidth: Int,
    gap: Int,
): TagFlowPlacement {
    val offsets = ArrayList<IntOffset>(widths.size)
    var x = 0
    var y = 0
    var rowHeight = 0
    var bottom = 0
    for (index in widths.indices) {
        val width = widths[index]
        val height = heights.getOrElse(index) { 0 }
        if (width <= 0) {
            offsets += IntOffset(x, y)
            continue
        }
        if (x > 0 && x + width > maxWidth) {
            x = 0
            y += rowHeight + gap
            rowHeight = 0
        }
        offsets += IntOffset(x, y)
        x += width + gap
        rowHeight = max(rowHeight, height)
        bottom = max(bottom, y + height)
    }
    return TagFlowPlacement(bottom, offsets)
}

private val UnifiedTagMoveSpec = tween<Float>(
    durationMillis = TagFlowContentSizeAnimMs,
    easing = FastOutSlowInEasing,
)

private val UnifiedTagFadeSpec = tween<Float>(
    durationMillis = UnifiedContentFadeDurationMs,
    easing = FastOutSlowInEasing,
)

private const val UnifiedEllipsisCycleNs = 1_200_000_000L
