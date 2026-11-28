package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.article.LocalArticlePaneTransition
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.unified.FluxPaneRole
import com.xmankevin.lightspot.ui.unified.fluxBoundsGrow
import com.xmankevin.lightspot.ui.unified.fluxPaneRole
import com.xmankevin.lightspot.ui.unified.rememberFluxBackLayerKey

/**
 * 大屏右栏 / 竖屏子页的层切换（方案稿 `.a-lay`）：
 * - Push：新层从被点的那一块长出来，旧层缩到 .94 压暗（`.back`）。
 * - Pop：上层缩回原来那一块（找不到就 160ms 淡掉），下层从压暗态退回。
 * - Replace（左栏换了一页）：新层长出来，旧层 160ms 淡掉。
 * 空页面（target 为 null）是透明槽位、不做任何动效：真正的空页面常驻在下面，由调用方按上层层数
 * 缩小压暗（否则空槽位回来时会把底色 + 遮罩叠在空页面上再淡掉，返回收尾多闪一次暗）。
 * [onBackCommit] 非空时当前层登记为跟手返回的栈顶。
 */
@Composable
fun AdaptivePaneAnimatedContent(
    targetState: Any?,
    direction: PaneNavDirection,
    modifier: Modifier = Modifier,
    label: String = "adaptivePaneTransition",
    pad: Boolean = true,
    backEnabled: Boolean = true,
    onBackCommit: (() -> Unit)? = null,
    sourceRefreshKey: Any? = null,
    /** 同级再点另一张卡：子栏按卡片上下平移，不再从新卡片长出、旧页淡掉。 */
    replaceTravels: Boolean = false,
    entersFromBelow: () -> Boolean = { true },
    /** 每一层的入口键。设置子页的键和父栏入口卡同名，收回直接回那张卡。 */
    anchorKeyOf: (Any?) -> String? = { null },
    content: @Composable (Any?) -> Unit,
) {
    val currentDirection by rememberUpdatedState(direction)
    val travel by rememberUpdatedState(replaceTravels)
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            ContentTransform(
                targetContentEnter = EnterTransition.None,
                initialContentExit = ExitTransition.None,
                targetContentZIndex = if (direction == PaneNavDirection.Pop) -1f else 1f,
                sizeTransform = null,
            )
        },
        label = label,
        content = { target ->
            val isEmpty = target == null || target == false
            val enterRole = {
                when {
                    currentDirection == PaneNavDirection.Pop -> FluxPaneRole.Reveal
                    currentDirection == PaneNavDirection.Replace && travel -> FluxPaneRole.Travel
                    else -> FluxPaneRole.Grow
                }
            }
            val exitRole = {
                when {
                    currentDirection == PaneNavDirection.Push -> FluxPaneRole.Cover
                    currentDirection == PaneNavDirection.Pop -> FluxPaneRole.Shrink
                    currentDirection == PaneNavDirection.Replace && travel -> FluxPaneRole.Travel
                    else -> FluxPaneRole.Drop
                }
            }
            val isTop = transition.targetState == EnterExitState.Visible
            val backKey = rememberFluxBackLayerKey(onBackCommit != null && backEnabled && !isEmpty && isTop)
            CompositionLocalProvider(LocalArticlePaneTransition provides transition) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (isEmpty) Modifier else Modifier.fluxPaneRole(
                            transition = transition,
                            enterRole = enterRole,
                            exitRole = exitRole,
                            pad = pad,
                            backKey = backKey,
                            onBackCommit = onBackCommit,
                            edgeSwipeEnabled = onBackCommit != null && backEnabled && !isEmpty && isTop,
                            sourceRefreshKey = sourceRefreshKey,
                            entersFromBelow = entersFromBelow,
                            anchorKey = anchorKeyOf(target),
                        )),
                ) {
                    content(target)
                }
            }
        },
    )
}

/**
 * 兼容旧版的重载，默认使用 Replace (仅 alpha 渐变)。
 */
@Composable
fun AdaptivePaneAnimatedContent(
    targetState: Any?,
    modifier: Modifier = Modifier,
    label: String = "adaptivePaneTransition",
    content: @Composable (Any?) -> Unit,
) {
    AdaptivePaneAnimatedContent(
        targetState = targetState,
        direction = PaneNavDirection.Replace,
        modifier = modifier,
        label = label,
        content = content
    )
}

@Composable
fun AdaptivePaneAnimatedVisibility(
    visible: Boolean,
    direction: PaneNavDirection,
    modifier: Modifier = Modifier,
    label: String = "adaptivePaneVisibility",
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = when (direction) {
            PaneNavDirection.Push -> NavTransitions.detailEnter()
            PaneNavDirection.Pop -> androidx.compose.animation.EnterTransition.None
            PaneNavDirection.Replace -> androidx.compose.animation.fadeIn(
                animationSpec = tween(NavTransitions.DETAIL_TRANSITION_DURATION_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            )
        },
        exit = when (direction) {
            PaneNavDirection.Push -> androidx.compose.animation.ExitTransition.None
            PaneNavDirection.Pop -> NavTransitions.detailPopExit()
            PaneNavDirection.Replace -> androidx.compose.animation.fadeOut(
                animationSpec = tween(NavTransitions.DETAIL_TRANSITION_DURATION_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            )
        },
        label = label,
        content = {
            CompositionLocalProvider(LocalArticlePaneTransition provides transition) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (direction == PaneNavDirection.Replace) {
                                Modifier
                            } else {
                                Modifier.fluxBoundsGrow(opening = transition.targetState == EnterExitState.Visible)
                            },
                        ),
                ) {
                    content()
                }
            }
        },
    )
}

@Composable
fun AdaptivePaneAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    label: String = "adaptivePaneVisibility",
    content: @Composable () -> Unit,
) {
    AdaptivePaneAnimatedVisibility(
        visible = visible,
        direction = PaneNavDirection.Replace,
        modifier = modifier,
        label = label,
        content = content,
    )
}

@Composable
fun AdaptivePaneSlideUpVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    durationMs: Int = 260,
    label: String = "adaptivePaneSlideUp",
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = androidx.compose.animation.slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(durationMs),
        ) + androidx.compose.animation.fadeIn(tween(durationMs)),
        exit = androidx.compose.animation.slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(durationMs),
        ) + androidx.compose.animation.fadeOut(tween(durationMs)),
        label = label,
        content = { content() },
    )
}
