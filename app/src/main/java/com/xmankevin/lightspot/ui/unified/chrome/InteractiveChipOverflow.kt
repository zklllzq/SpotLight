package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import com.xmankevin.lightspot.ui.unified.TopBarFilterChipSpacing
import com.xmankevin.lightspot.ui.unified.UnifiedAnimateTagRowHeight
import com.xmankevin.lightspot.ui.unified.TopBarHomeSearchRowHeight
import com.xmankevin.lightspot.ui.unified.fade.LazyRowWithFadeEdge
import com.xmankevin.lightspot.ui.unified.glass.topBarChipEdgeFadeBackgroundColor
/**
 * 横滑筛选 / 标签区域布局约束（与 `.cursor/rules/unified-components.mdc`「边距铁律」同步）：
 *
 * **冻结默认值（无用户本轮书面授权禁止修改）：**
 * - [TopBarChipRowContentPaddingHorizontal] = 16.dp
 * - chip 间距见 [TopBarFilterChipSpacing] = 8.dp
 * - 行高估算见 [TopBarHomeSearchRowHeight] = 40.dp
 *
 * **修复按压缩放裁切时禁止：** 增大 padding、contentPadding、行高、Spacer 或任何「gutter」类留白。
 * **有效手段：** [UnifiedTag] 与按钮同源 [unifiedInteractiveChromeOuterTransform] + [UnifiedInteractiveChromeElevateHost]；
 * 父级 `graphicsLayer { clip = false }`；上层渐隐遮罩；`shadow(..., clip = false)`。
 * **禁止**默认可交互 Tag 再挂 [InteractiveChipPressPopup]；**禁止**顶栏 Tag 行改 pressOverflow。
 */
/** 横滑 chip 行首尾水平 contentPadding（铁律 16.dp）。 */
val TopBarChipRowContentPaddingHorizontal = 16.dp

/** 可交互 chip 按下时的统一缩放比例（[UnifiedTag]、[UnifiedCapsuleButton] 等）。 */
const val InteractiveChipPressedScale = 1.15f

/** 轻点松手后仍保持放大态的时长（与 [UnifiedCard] 一致，保证快速点击可见缩放+回弹）。 */
const val InteractiveChipScaleHoldAfterReleaseMs = 28L

/** 按下放大动画时长（ms）。 */
const val InteractiveChipScalePressInMs = 72

/** 松手回弹动画时长（ms）。 */
const val InteractiveChipScaleReleaseMs = 120

private const val InteractiveChipPressStuckTimeoutMs = 2_000L

/**
 * 可交互 chip / 按钮按压缩放状态：由 [detectTapGestures] 驱动（非 [clickable] + InteractionSource），
 * 轻点也能可靠触发放大与松手回弹，行为对齐 [UnifiedCard]。
 */
@Stable
class InteractiveChipPressScaleState internal constructor(
    internal val scope: CoroutineScope,
) {
    var isPressed by mutableStateOf(false)
        internal set
    var justClicked by mutableStateOf(false)
        internal set
    var pressStuck by mutableStateOf(false)
        internal set
    internal var wasPressed by mutableStateOf(false)

    val pressing: Boolean get() = (isPressed || justClicked) && !pressStuck
}

@Composable
fun rememberInteractiveChipPressScaleState(): InteractiveChipPressScaleState {
    val scope = rememberCoroutineScope()
    val state = remember(scope) { InteractiveChipPressScaleState(scope) }
    LaunchedEffect(state.isPressed) {
        if (!state.isPressed) state.pressStuck = false
        try {
            if (state.isPressed) {
                delay(InteractiveChipPressStuckTimeoutMs)
                state.pressStuck = true
            }
            if (state.wasPressed && !state.isPressed) {
                state.justClicked = true
                delay(InteractiveChipScaleHoldAfterReleaseMs)
                state.justClicked = false
            }
        } catch (e: CancellationException) {
            state.justClicked = false
            throw e
        } finally {
            state.wasPressed = state.isPressed
        }
    }
    return state
}

@Composable
fun InteractiveChipPressScaleState.animateScale(
    enabled: Boolean = true,
    pressedScale: Float = InteractiveChipPressedScale,
    label: String = "interactiveChipPressScale",
): Float {
    val isPressing = enabled && pressing
    val scale by animateFloatAsState(
        targetValue = if (isPressing) pressedScale else 1f,
        animationSpec = if (isPressing) {
            tween(InteractiveChipScalePressInMs, easing = FastOutSlowInEasing)
        } else {
            tween(InteractiveChipScaleReleaseMs, easing = FastOutSlowInEasing)
        },
        label = label,
    )
    return scale
}

/**
 * 轻点/长按手势层：onPress 驱动缩放，onTap 延迟一帧后回调（与资讯卡片一致）。
 */
fun Modifier.interactiveChipTapGestures(
    state: InteractiveChipPressScaleState,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPressEnd: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    return pointerInput(onClick, onLongClick, onPressEnd, state) {
        detectTapGestures(
            onPress = {
                state.isPressed = true
                try {
                    awaitRelease()
                } finally {
                    state.isPressed = false
                    onPressEnd?.invoke()
                }
            },
            onTap = {
                state.scope.launch {
                    delay(InteractiveChipScaleHoldAfterReleaseMs)
                    withFrameNanos { }
                    onClick()
                }
            },
            onLongPress = if (onLongClick != null) {
                { onLongClick() }
            } else {
                null
            },
        )
    }
}

/**
 * 顶栏横滑 chip 行：渐隐由 [LazyRowWithFadeEdge] 上层遮罩实现。
 *
 * **禁止**修改 [TopBarChipRowContentPaddingHorizontal]、行高或外边距来「腾出」按压缩放空间。
 */
@Composable
fun UnifiedHorizontalChipScrollRow(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(
        start = TopBarChipRowContentPaddingHorizontal,
        end = TopBarChipRowContentPaddingHorizontal,
    ),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(TopBarFilterChipSpacing),
    @Suppress("UNUSED_PARAMETER") rowHeight: Dp = TopBarHomeSearchRowHeight,
    edgeFadeBackgroundColor: Color = topBarChipEdgeFadeBackgroundColor(),
    enableContentSizeAnimation: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    LazyRowWithFadeEdge(
        backgroundColor = edgeFadeBackgroundColor,
        modifier = modifier.fillMaxWidth(),
        fadeHeight = TopBarHomeSearchRowHeight,
        listState = listState,
    ) {
        UnifiedAnimateTagRowHeight(
            enabled = enableContentSizeAnimation,
            modifier = Modifier.fillMaxWidth(),
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = horizontalArrangement,
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = contentPadding,
                content = content,
            )
        }
    }
}
