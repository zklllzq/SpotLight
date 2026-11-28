package com.xmankevin.lightspot.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipUnifiedCardSolutionCBackdrop
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import kotlinx.coroutines.delay

/** 冷启第二帧不得预挂；空闲后再预组。 */
internal const val HomeTabLiteIdleWarmupDeferFrames = 8

internal const val HomeTabLiteIdleWarmupDelayMs = 400L

internal const val HomeTabLiteIdleWarmupCardCount = 4

/**
 * 首页空闲后，在 0 尺寸层预组设置行同类 UnifiedCard（跳过方案 C 采样）。
 * 不可见，不进播客/设置整树，不 connect MediaController。
 * 把首次切 TAB 的 JIT / 测高从点击当帧挪到空闲期。
 */
@Composable
fun HomeTabLiteIdleWarmup(enabled: Boolean) {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            ready = false
            return@LaunchedEffect
        }
        HomeTabTrace.i(
            "lite_warmup arm frames=$HomeTabLiteIdleWarmupDeferFrames delayMs=$HomeTabLiteIdleWarmupDelayMs",
        )
        repeat(HomeTabLiteIdleWarmupDeferFrames) { withFrameNanos { } }
        delay(HomeTabLiteIdleWarmupDelayMs)
        ready = true
        HomeTabTrace.i("lite_warmup ready cards=$HomeTabLiteIdleWarmupCardCount skipC=1")
    }
    if (!ready) return
    CompositionLocalProvider(LocalSkipUnifiedCardSolutionCBackdrop provides true) {
        Box(
            modifier = Modifier
                .size(0.dp)
                .graphicsLayer {
                    alpha = 0f
                    clip = true
                },
        ) {
            Column {
                UnifiedSectionLabel(
                    text = "warmup",
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    isFirstSection = true,
                )
                repeat(HomeTabLiteIdleWarmupCardCount) { i ->
                    UnifiedCard(
                        onClick = {},
                        groupPosition = when (i) {
                            0 -> UnifiedCardGroupPosition.First
                            HomeTabLiteIdleWarmupCardCount - 1 -> UnifiedCardGroupPosition.Last
                            else -> UnifiedCardGroupPosition.Middle
                        },
                    ) {
                        UnifiedCardRow(
                            modifier = Modifier.padding(16.dp),
                            leading = {
                                DisplayText(text = "warmup")
                            },
                            trailing = {},
                        )
                    }
                }
            }
        }
    }
}
