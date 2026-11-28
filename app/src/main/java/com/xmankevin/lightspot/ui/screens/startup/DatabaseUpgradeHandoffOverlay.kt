package com.xmankevin.lightspot.ui.screens.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.core.migration.MigrationPublicUi
import com.xmankevin.lightspot.core.migration.UpgradeHomeHandoffPolicy

/**
 * 盖在已组好的首页上：先不透明等首帧，再收文案，最后揭开纯色背板。
 */
@Composable
fun DatabaseUpgradeHandoffOverlay(
    ui: MigrationPublicUi,
    homeFirstFrameReady: Boolean,
    reduceMotion: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = remember { Animatable(1f) }
    val scrimAlpha = remember { Animatable(1f) }
    LaunchedEffect(homeFirstFrameReady, reduceMotion) {
        if (!homeFirstFrameReady) return@LaunchedEffect
        if (!UpgradeHomeHandoffPolicy.shouldAnimate(reduceMotion)) {
            onFinished()
            return@LaunchedEffect
        }
        repeat(UpgradeHomeHandoffPolicy.HOME_SETTLE_FRAMES) {
            withFrameNanos { }
        }
        contentAlpha.animateTo(
            0f,
            tween(UpgradeHomeHandoffPolicy.CONTENT_FADE_MS, easing = FastOutSlowInEasing),
        )
        scrimAlpha.animateTo(
            0f,
            tween(UpgradeHomeHandoffPolicy.SCRIM_FADE_MS, easing = FastOutSlowInEasing),
        )
        onFinished()
    }
    DatabaseUpgradeScreen(
        ui = ui,
        onRetry = {},
        onExit = {},
        modifier = modifier.zIndex(1f),
        contentAlpha = contentAlpha.value,
        scrimAlpha = scrimAlpha.value,
    )
}
