package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy

/**
 * 可收起内容区（资讯摘要卡 [SummaryCard]、推理详情硬件元数据区等）共用的展开动效与按钮布局 token。
 * 避免多处复制 duration/inset 导致漂移。
 */
internal object ExpandableContentMotion {
    const val expandDurationMillis = 500
    const val expandButtonFadeDurationMillis = 200
    val heightSpec: FiniteAnimationSpec<Int> = spring(
        dampingRatio = FluxFrameMotionPolicy.EXPAND_SPRING_DAMPING,
        stiffness = FluxFrameMotionPolicy.EXPAND_SPRING_STIFFNESS,
    )
    val expandEasing = androidx.compose.animation.core.FastOutSlowInEasing
    val expandButtonInset = 4.dp
    /** 摘要卡展开后的描边：比收起时更粗、更亮。 */
    val expandedBorderWidth = 1.5.dp
    const val expandedBorderAlpha = 0.85f
    val collapsedBorderWidth = 1.dp
    const val collapsedBorderAlpha = 0.3f
    /** 摘要正文视口：渐变卡上的白色半透明底、圆角与内边距。 */
    val viewportCornerRadius = 16.dp
    val viewportContentPadding = 8.dp
    const val viewportFillAlpha = 0.15f
    /** 收起态预览的裁切圆角与摘要行文字透明度。 */
    val previewCornerRadius = 12.dp
    const val summaryTextAlpha = 0.95f
    /** 摘要行间距、主题引言与总结前后的分组间距、全文末尾留白。 */
    val summaryLineSpacing = 6.dp
    val summaryGroupGap = 8.dp
    val summaryBodyEndSpacing = 4.dp
    /** 可视圆钮 40.dp + [expandButtonInset]（摘要正文区文字避让，与 [UnifiedCircleButton] 绘制尺寸一致）。 */
    val summaryTextExpandButtonAvoidEndPadding = 40.dp + expandButtonInset
    /** [UnifiedCircleButton] 热区 48.dp + 与内容右缘 [expandButtonInset] + 与标题/副标题间距 8.dp */
    val expandButtonAvoidEndPadding = 48.dp + expandButtonInset + 8.dp

    /** 暗色卡片本身就是 surfaceVariant，半透明同色铺上去分不开，暗色改用更高一档的表面色。 */
    @Composable
    fun expandButtonContainerColor(): Color = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    @Composable
    fun expandButtonBorderColor(): Color = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }
}

/**
 * 框的绘制和父布局都使用此 Layout 的实时高度。全文仅测一次，收起时仍在原位，
 * 由调用方的圆角框裁出可见部分；预览与全文仅在靠近收起端时交接，不另起动画。
 * 操作钮只有一个，收起态叠在预览右上角，展开态在正文后占一行。
 */
@Composable
internal fun UnifiedExpandableViewport(
    expanded: Boolean,
    collapsedHeight: Dp,
    contentPadding: Dp,
    instantCollapse: Boolean,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
    body: @Composable () -> Unit,
    action: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val collapsedPx = with(density) { (collapsedHeight.roundToPx() - 2 * contentPadding.roundToPx()).coerceAtLeast(0) }
    var bodyPx by remember { mutableIntStateOf(collapsedPx) }
    var actionPx by remember { mutableIntStateOf(0) }
    val fullPx = bodyPx + actionPx
    val immediate = LocalHomeFeedSkipInitialListAnimations.current || (!expanded && instantCollapse)
    val height by animateIntAsState(
        targetValue = if (expanded) fullPx.coerceAtLeast(collapsedPx) else collapsedPx,
        animationSpec = if (immediate) snap() else ExpandableContentMotion.heightSpec,
        label = "expandableViewportHeight",
    )
    Layout(
        modifier = modifier.padding(contentPadding),
        content = {
            Box { preview() }
            Box(Modifier.onSizeChanged { bodyPx = it.height }) { body() }
            Box(Modifier.onSizeChanged { actionPx = it.height }) { action() }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val compact = measurables[0].measure(loose.copy(maxHeight = collapsedPx))
        val full = measurables[1].measure(loose)
        val button = measurables[2].measure(loose)
        val measured = full.height + button.height
        // 全文高度经 onSizeChanged 在布局后回写，测量阶段只读动画值；全文不随每帧的视口高度重新排版。
        val viewport = constraints.constrainHeight(if (immediate && !expanded) collapsedPx else height)
        val reveal = expandableBodyReveal(viewport, collapsedPx, measured, expanded)
        layout(constraints.maxWidth, viewport) {
            if (reveal > 0f) full.placeRelativeWithLayer(0, 0) {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = reveal
            }
            if (reveal < 1f) compact.placeRelativeWithLayer(0, 0) {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = 1f - reveal
            }
            if (expanded || reveal < 1f) {
                button.placeRelativeWithLayer(constraints.maxWidth - button.width, if (expanded) full.height else 0) {
                    alpha = if (expanded) reveal else 1f - reveal
                }
            }
        }
    }
}

/** 最多在一个预览高度内交接，长正文收起时不会在大块空白上提前露出预览。 */
internal fun expandableBodyReveal(height: Int, collapsed: Int, full: Int, expanded: Boolean): Float {
    val distance = minOf(collapsed, full - collapsed)
    if (distance <= 0) return if (expanded) 1f else 0f
    return ((height - collapsed).toFloat() / distance).coerceIn(0f, 1f)
}

@Composable
fun Modifier.fluxExpandStagger(index: Int, active: Boolean): Modifier {
    val shift = remember { Animatable(0f) }
    LaunchedEffect(active, index) {
        if (!active) {
            shift.snapTo(0f)
            return@LaunchedEffect
        }
        shift.snapTo(1f)
        kotlinx.coroutines.delay((index.coerceAtMost(8) * FluxFrameMotionPolicy.EXPAND_STAGGER_MS).toLong())
        shift.animateTo(
            0f,
            spring(
                dampingRatio = FluxFrameMotionPolicy.EXPAND_SPRING_DAMPING,
                stiffness = FluxFrameMotionPolicy.EXPAND_SPRING_STIFFNESS,
            ),
        )
    }
    return graphicsLayer {
        translationY = shift.value * 10f * density
        alpha = 1f - shift.value * 0.45f
    }
}
