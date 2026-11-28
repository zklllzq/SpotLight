package com.xmankevin.lightspot.ui.shell
import kotlin.math.abs



data class ToolbarScrollState(
    val visible: Boolean,
    val accumulatedDy: Float,
)

fun reduceToolbarVisibilityOnScroll(
    state: ToolbarScrollState,
    dy: Float,
    thresholdPx: Float,
    backToTopScrollInProgress: Boolean,
): ToolbarScrollState {
    if (backToTopScrollInProgress) {
        return state.copy(accumulatedDy = 0f)
    }
    if (dy == 0f || kotlin.math.abs(dy) <= 0.5f) return state
    val prevAccum = state.accumulatedDy
    val sameDirection = prevAccum == 0f || (prevAccum > 0f && dy > 0f) || (prevAccum < 0f && dy < 0f)
    val nextAccum = if (sameDirection) prevAccum + dy else dy
    return when {
        nextAccum <= -thresholdPx -> ToolbarScrollState(
            visible = false,
            accumulatedDy = 0f
        )
        nextAccum >= thresholdPx -> ToolbarScrollState(
            visible = true,
            accumulatedDy = 0f
        )
        else -> state.copy(accumulatedDy = nextAccum)
    }
}
