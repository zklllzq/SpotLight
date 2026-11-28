package com.xmankevin.lightspot.ui.article

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.ListItemPlacementDurationMs

/*
 * 文章页 LazyColumn 项动效：元信息槽（收藏 / 播客 / AI 速览）显隐的竖向进出场，
 * 以及标题槽 / 正文文档项的 animateItem 位移策略（滑动 / 回顶 / 全文 merge 期跳过）。
 */

internal val articleMetaVerticalEnter: EnterTransition =
    fadeIn(
        animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing)
    ) +
        expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing)
        ) +
        slideInVertically(
            animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing),
            initialOffsetY = { -it / 16 }
        )

internal val articleMetaVerticalExit: ExitTransition =
    fadeOut(
        animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing)
    ) +
        shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing)
        ) +
        slideOutVertically(
            animationSpec = tween(ListItemPlacementDurationMs, easing = LinearOutSlowInEasing),
            targetOffsetY = { -it / 16 }
        )

@Suppress("ModifierFactoryExtensionFunction")
internal fun LazyItemScope.articleListItemMotionModifier(
    skipMotion: Boolean,
    listMotion: ListItemMotionSpecs,
    base: Modifier = Modifier,
): Modifier = base.then(
    if (skipMotion) {
        Modifier.animateItem(placementSpec = null, fadeInSpec = null, fadeOutSpec = null)
    } else {
        Modifier.animateItem(
            placementSpec = listMotion.placementSpec,
            fadeInSpec = listMotion.fadeInSpec,
            fadeOutSpec = listMotion.fadeOutSpec,
        )
    },
)

@Suppress("ModifierFactoryExtensionFunction")
internal fun LazyItemScope.articleBodyItemMotionModifier(
    skipMotion: Boolean,
    listMotion: ListItemMotionSpecs,
    base: Modifier = Modifier,
): Modifier = base.then(
    if (skipMotion) {
        Modifier.animateItem(placementSpec = null, fadeInSpec = null, fadeOutSpec = null)
    } else {
        Modifier.animateItem(
            placementSpec = listMotion.placementSpec,
            fadeInSpec = null,
            fadeOutSpec = null,
        )
    },
)
