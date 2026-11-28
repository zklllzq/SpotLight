package com.xmankevin.lightspot.ui.unified.fade

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset

/**
 * 统一面板 Lazy 测高探针的 DSL 包装：条目里的 `animateItem` 一律不挂。
 *
 * 探针只量终态高度、从不放置绘制。条目挂了 fadeOut 时，foundation 会按
 * `minSizeToFitDisappearingItems` 把 wrap 高度的 LazyColumn 撑在淡出项上，
 * 内容变少要等淡出播完才报新高度，面板收缩就比内容变多时晚一拍。
 */
internal fun LazyListScope.withoutItemMotionForMeasureProbe(): LazyListScope {
    val delegate = this
    return object : LazyListScope {
        override fun item(
            key: Any?,
            contentType: Any?,
            content: @Composable LazyItemScope.() -> Unit,
        ) {
            delegate.item(key, contentType) { rememberProbeItemScope(this).content() }
        }

        override fun items(
            count: Int,
            key: ((index: Int) -> Any)?,
            contentType: (index: Int) -> Any?,
            itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
        ) {
            delegate.items(count, key, contentType) { index ->
                rememberProbeItemScope(this).itemContent(index)
            }
        }

        override fun stickyHeader(
            key: Any?,
            contentType: Any?,
            content: @Composable LazyItemScope.(Int) -> Unit,
        ) {
            delegate.stickyHeader(key, contentType) { index ->
                rememberProbeItemScope(this).content(index)
            }
        }
    }
}

@Composable
private fun rememberProbeItemScope(scope: LazyItemScope): LazyItemScope =
    remember(scope) { lazyItemScopeWithoutItemMotion(scope) }

internal fun lazyItemScopeWithoutItemMotion(scope: LazyItemScope): LazyItemScope =
    object : LazyItemScope by scope {
        override fun Modifier.animateItem(
            fadeInSpec: FiniteAnimationSpec<Float>?,
            placementSpec: FiniteAnimationSpec<IntOffset>?,
            fadeOutSpec: FiniteAnimationSpec<Float>?,
        ): Modifier = this
    }
