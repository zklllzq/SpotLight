package com.xmankevin.lightspot.ui.unified

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 应用内左缘拖动返回的进度（系统返回不跟手）。只有栈顶那一层按进度变形；它正下方那层按进度退回原样。
 * 松手提交后由 [settle] 把进度在 500ms / e1 内收回 0，和收回动画同时走，最后正好落在源矩形上。
 */
object FluxBackGestureCoordinator {
    var progress by mutableFloatStateOf(0f)
    private val layers = mutableStateListOf<Any>()
    private var settlingOwner by mutableStateOf<Any?>(null)

    /**
     * 收回动画自己的作用域：松手过线后发起返回的层（返回处理器、左缘拖动）会随返回被拆掉，
     * 动画挂在它们身上会被一并取消、进度当场清零，页面从头重播收回。
     */
    private val settleScope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)

    /**
     * 松手过线后、收回那层还没卸掉的这段为 true：被它盖住的页从手势退到的位置接着退回原样，
     * 不再跟着收回中的进度回到盖住态（否则返回快结束时又暗一下）。
     */
    var committing by mutableStateOf(false)
        private set

    internal fun register(key: Any) {
        layers.remove(key)
        layers.add(key)
    }

    /** 不再是可返回的栈顶，但层还在播收回：松手时的姿态和进度留给它自己收完。 */
    internal fun withdraw(key: Any) {
        layers.remove(key)
    }

    internal fun unregister(key: Any) {
        layers.remove(key)
        if (settlingOwner === key) {
            settlingOwner = null
            committing = false
            progress = 0f
        }
    }

    internal fun owns(key: Any): Boolean {
        val settling = settlingOwner
        return if (settling != null) settling === key else layers.lastOrNull() === key
    }

    fun hasLayer(): Boolean = layers.isNotEmpty() || settlingOwner != null

    fun settle(commit: Boolean, onCommit: () -> Unit) {
        val from = progress
        val owner = if (commit) layers.lastOrNull() else null
        if (commit) {
            settlingOwner = owner
            committing = owner != null
        }
        if (commit) onCommit()
        settleScope.launch {
            val self = coroutineContext[kotlinx.coroutines.Job]
            try {
                val anim = Animatable(from)
                anim.animateTo(0f, tween(FluxFrameMotionPolicy.COVER_MS, easing = FluxEasingEmphasized)) {
                    // 收回那层已经卸掉：剩下的进度不能交给新栈顶，否则下面那页会跟着做一次退出再弹回。
                    if (owner != null && settlingOwner !== owner) {
                        self?.cancel()
                        return@animateTo
                    }
                    progress = value
                }
            } finally {
                // 只收拾自己这一轮；卸掉时 [unregister] 已清零，新一轮手势的进度不能被这里抹掉。
                if (owner == null || settlingOwner === owner) {
                    progress = 0f
                    settlingOwner = null
                    committing = false
                }
            }
        }
    }
}

/**
 * 关整页的系统返回：不接系统预测性返回跟手（跟手进度会和父级遮罩退去、正文收回入口抢同一段画面），
 * 返回成立直接调用 [onBack]，走与点返回钮同一条退出动效。跟手只留应用内左缘拖动（[fluxEdgeSwipe]）。
 * 菜单、弹窗、面板等页内收起仍用 [UnifiedBackHandler]。
 */
@Composable
fun UnifiedPageBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

/** 按 [enabled] 把本层登记为可跟手返回的层；最后登记的在栈顶。 */
@Composable
fun rememberFluxBackLayerKey(enabled: Boolean): Any {
    val key = remember { Any() }
    DisposableEffect(key) {
        onDispose { FluxBackGestureCoordinator.unregister(key) }
    }
    DisposableEffect(key, enabled) {
        if (enabled) FluxBackGestureCoordinator.register(key)
        onDispose { if (enabled) FluxBackGestureCoordinator.withdraw(key) }
    }
    return key
}
