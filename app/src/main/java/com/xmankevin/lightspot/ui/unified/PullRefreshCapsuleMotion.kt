package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State

private const val PullRefreshCapsuleFadeMs = 280
private const val PullRefreshSpinTurnMs = 800

/** 松手后列表弹回停留位或顶部。 */
val PullRefreshReboundSpec: AnimationSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMedium,
)

/** 下拉刷新胶囊结果停留后淡出。 */
val PullRefreshCapsuleFadeSpec: AnimationSpec<Float> = tween(PullRefreshCapsuleFadeMs)

/** 刷新进行中图标匀速转圈的角度（0–360）。只在绘制层读。 */
@Composable
fun rememberPullRefreshSpinDegrees(): State<Float> =
    rememberInfiniteTransition(label = "pullRefreshSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(PullRefreshSpinTurnMs, easing = LinearEasing), RepeatMode.Restart),
        label = "pullRefreshSpinDeg",
    )
