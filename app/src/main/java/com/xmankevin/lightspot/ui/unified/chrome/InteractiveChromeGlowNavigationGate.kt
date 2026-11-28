package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.xmankevin.lightspot.core.motion.ArticleTransitionTiming
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayActiveRegistry
import kotlinx.coroutines.launch

/**
 * 下级导航：立即进页，加速源 chrome 消散，并把 HDR Surface 沉到 Compose 下，
 * 让 L2/L3 盖住未散完的上级光晕（而非瞬间抹掉）。
 * 普通点击仍走 [UnifiedInteractiveChromeGlowReleaseMs]。
 */
object InteractiveChromeGlowNavigationGate {
    const val TypicalEnterAnimationMs: Int = ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS
    const val SafetyTimeoutExtraMs: Int = 120

    fun releaseUsuallyFinishesBeforeEnter(): Boolean =
        UnifiedInteractiveChromeGlowNavigationReleaseMs < TypicalEnterAnimationMs

    fun safetyTimeoutMs(): Int =
        UnifiedInteractiveChromeGlowNavigationReleaseMs + SafetyTimeoutExtraMs

    /** 进页后保留消散可见的时长：取进场与导航消散的较大者 + 余量。 */
    fun composeCoverClearAfterMs(): Long =
        maxOf(
            UnifiedInteractiveChromeGlowNavigationReleaseMs,
            TypicalEnterAnimationMs,
        ).toLong() + SafetyTimeoutExtraMs.toLong()

    /**
     * 立即 [navigate]；并行加速源消散，Surface 沉层由下级页盖住（进页前不再硬等）。
     */
    fun navigateCoveringGlow(navigate: () -> Unit) {
        accelerateDismissGlow()
        HdrGlowOverlayActiveRegistry.beginNavigationCover(
            clearAfterMs = composeCoverClearAfterMs(),
            suppressMs = 0L,
        )
        navigate()
    }

    /**
     * 子页收回：高动态表面沉到父栏下面，返回按钮的光晕按普通 640ms 消散。
     * 不把消散压到 240ms。日志里返回会把刚开始的 640ms 立刻改成约 220ms，看起来一闪就没。
     */
    fun coverReturnGlow() {
        HdrGlowOverlayActiveRegistry.beginNavigationCover(
            clearAfterMs = UnifiedInteractiveChromeGlowReleaseMs.toLong() + SafetyTimeoutExtraMs,
            suppressMs = 0L,
        )
    }

    /** 返回、关弹窗、收面板：把刚按下的那颗按钮的光晕收到离开时的更快一档。 */
    fun accelerateDismissGlow() {
        UnifiedInteractiveChromeState.lastReleasing
            ?.get()
            ?.accelerateReleaseForNavigation()
    }
}

@Composable
fun rememberGlowGatedAction(onAction: () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onAction)
    return remember(scope) {
        {
            scope.launch {
                InteractiveChromeGlowNavigationGate.navigateCoveringGlow { latest() }
            }
        }
    }
}
