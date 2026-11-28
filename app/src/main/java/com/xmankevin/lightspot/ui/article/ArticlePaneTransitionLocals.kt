package com.xmankevin.lightspot.ui.article

import androidx.compose.animation.core.Transition
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 资讯详情窗格转场 [Transition]；由 [AnimatedVisibility] / [AnimatedContent] 包裹层注入。
 */
val LocalArticlePaneTransition = staticCompositionLocalOf<Transition<*>?> { null }
