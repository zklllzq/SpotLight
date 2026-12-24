package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween

internal val UnifiedOdometerDigitMotion = tween<androidx.compose.ui.unit.IntOffset>(
    durationMillis = 280,
    easing = FastOutSlowInEasing,
)

internal val UnifiedOdometerFadeMotion = tween<Float>(
    durationMillis = 280,
    easing = FastOutSlowInEasing,
)
