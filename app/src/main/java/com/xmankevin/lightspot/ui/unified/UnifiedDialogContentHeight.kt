package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/**
 * 弹窗内容区高度。弹出当帧用实测高；之后内容变高变矮时延伸过渡，并且不超过滚动上限。
 * 标签逐个换行时由 [TagMorphGate] 要求这一帧直接用实测高，避免再套一层缓动。
 */
internal class DialogContentHeightPolicy(
    private val animatedPx: Int,
    private val useMeasured: Boolean,
    private val target: MutableIntState,
    private val settled: MutableState<Boolean>,
) {
    fun viewport(desiredPx: Int, maxPx: Int): Int {
        if (desiredPx != target.intValue) target.intValue = desiredPx
        if (!settled.value && desiredPx > 0 && animatedPx == desiredPx) settled.value = true
        val cap = maxPx.coerceAtLeast(0)
        val raw = if (useMeasured) desiredPx.coerceIn(0, cap) else animatedPx.coerceIn(0, cap)
        return raw
    }
}

@Composable
internal fun rememberDialogContentHeightPolicy(): DialogContentHeightPolicy {
    val target = remember { mutableIntStateOf(0) }
    val settled = remember { mutableStateOf(false) }
    val followMeasured = LocalTagMorphGate.current?.followMeasured == true
    val useMeasured = followMeasured || unclippedContentHeightUseMeasuredHeight(
        skipHomeInitialMotion = LocalHomeFeedSkipInitialListAnimations.current,
        heightSettled = settled.value,
        releaseSkipSnap = false,
        followImmediately = LocalPanelOpeningSnapsContentSize.current,
    )
    val animatedPx by animateIntAsState(
        targetValue = target.intValue,
        animationSpec = tween(
            durationMillis = if (useMeasured) 0 else UnifiedContentFadeDurationMs,
            easing = FastOutSlowInEasing,
        ),
        label = "dialogScrollHeight",
    )
    return DialogContentHeightPolicy(
        animatedPx = animatedPx,
        useMeasured = useMeasured,
        target = target,
        settled = settled,
    )
}
