package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * 全局 SharedTransitionScope — 通过 CompositionLocal 向下传递，
 * 让 FeedCard / ArticleScreen 等任意深度子组件拿到 scope 来标注 sharedElement。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * 全局 AnimatedVisibilityScope（文章 overlay 动画）— 让 sharedElement 绑定动画生命周期。
 */
val LocalArticleAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * 当前正在展示的文章 link（SharedTransition key），
 * 让 FeedCard 判断自己是否为共享元素源。
 */
val LocalSharedArticleKey = compositionLocalOf<String?> { null }

/**
 * 一镜到底动效根布局：包裹 SharedTransitionLayout 并将 scope 注入 CompositionLocal。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun UnifiedSharedTransitionLayout(
    modifier: Modifier = Modifier,
    content: @Composable SharedTransitionScope.() -> Unit
) {
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            content()
        }
    }
}
