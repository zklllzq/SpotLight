package com.xmankevin.lightspot.ui.unified

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 延迟揭晓：结果来得很快就不展示加载态；加载态一旦出现，就至少停留一段时间。
 * 纯判定，不含界面。
 */
internal object UnifiedDeferredRevealPolicy {
    const val SkipIfReadyWithinMs = 200L
    const val MinimumLoadingPresentationMs = 500L

    enum class Phase {
        /** 还没到展示加载态的时间，结果也还没好。 */
        Hidden,
        Loading,
        Revealed,
    }

    fun phase(elapsedMs: Long, ready: Boolean, loadingShownAtMs: Long?): Phase {
        val shownAt = loadingShownAtMs
        if (shownAt == null) {
            if (elapsedMs < SkipIfReadyWithinMs) {
                return if (ready) Phase.Revealed else Phase.Hidden
            }
            return Phase.Loading
        }
        val visibleFor = elapsedMs - shownAt
        if (ready && visibleFor >= MinimumLoadingPresentationMs) return Phase.Revealed
        return Phase.Loading
    }
}

/** 延迟揭晓的当前阶段。 [showedLoading] 在加载态出现过后保持为真，用来决定要不要做逐标签过渡。 */
internal data class DeferredRevealSnapshot(
    val phase: UnifiedDeferredRevealPolicy.Phase,
    val showedLoading: Boolean,
)

@Composable
internal fun rememberUnifiedDeferredReveal(ready: Boolean): DeferredRevealSnapshot {
    val startMs = remember { SystemClock.uptimeMillis() }
    var phase by remember { mutableStateOf(UnifiedDeferredRevealPolicy.Phase.Hidden) }
    var loadingShownAtMs by remember { mutableStateOf<Long?>(null) }
    var showedLoading by remember { mutableStateOf(false) }
    LaunchedEffect(ready) {
        while (isActive) {
            val elapsed = SystemClock.uptimeMillis() - startMs
            var shownAt = loadingShownAtMs
            var next = UnifiedDeferredRevealPolicy.phase(elapsed, ready, shownAt)
            if (next == UnifiedDeferredRevealPolicy.Phase.Loading && shownAt == null) {
                loadingShownAtMs = elapsed
                shownAt = elapsed
                next = UnifiedDeferredRevealPolicy.Phase.Loading
            }
            if (next == UnifiedDeferredRevealPolicy.Phase.Loading) showedLoading = true
            phase = next
            if (next == UnifiedDeferredRevealPolicy.Phase.Revealed) break
            val wait = if (next == UnifiedDeferredRevealPolicy.Phase.Hidden) {
                UnifiedDeferredRevealPolicy.SkipIfReadyWithinMs - elapsed
            } else {
                if (!ready) return@LaunchedEffect
                val shown = shownAt ?: return@LaunchedEffect
                UnifiedDeferredRevealPolicy.MinimumLoadingPresentationMs - (elapsed - shown)
            }
            delay(wait.coerceAtLeast(1L))
        }
    }
    return DeferredRevealSnapshot(phase, showedLoading)
}
