package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** 横屏子栏布局左缘（父子级分割线）在窗口里的横坐标。竖屏或不在子栏时为空。 */
val LocalParentChildDividerWindowX = compositionLocalOf<Float?> { null }

/** 光晕中心已经到了分割线的父栏一侧。 */
internal fun glowCenterCrossedParentChildDivider(centerX: Float, dividerWindowX: Float?): Boolean =
    dividerWindowX != null && centerX < dividerWindowX

/**
 * 子栏容器。记下布局左缘当分割线，飞回时控件的窗口坐标越过这条线就不再送光晕。
 * 不新建采样层，也不新建高动态层。
 */
@Composable
fun ParentChildDividerGlowHost(
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    var left by remember { mutableFloatStateOf(Float.NaN) }
    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            val next = coords.boundsInWindow().left
            if (left != next) left = next
        },
    ) {
        Box(
            modifier = contentModifier.fillMaxSize(),
            contentAlignment = contentAlignment,
        ) {
            CompositionLocalProvider(
                LocalParentChildDividerWindowX provides left.takeUnless { it.isNaN() },
            ) {
                content()
            }
        }
    }
}
