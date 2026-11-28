package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 回到顶部程序化滚动标记。
 *
 * - [isInProgress] / Atomic：供 [com.xmankevin.lightspot.MainActivity] 等非 Compose 路径读取
 * - [inProgressState]：Compose 可观察，驱动 [LocalProgrammaticScrollInProgress]，抑制 Lazy
 *   [androidx.compose.foundation.lazy.LazyItemScope.animateItem]（实况/HDR 不得跟着回顶形变）
 */
object BackToTopScrollGuard {
    private val inProgress = AtomicBoolean(false)
    private val snapshot: MutableState<Boolean> = mutableStateOf(false)

    fun setInProgress(value: Boolean) {
        inProgress.set(value)
        if (snapshot.value != value) snapshot.value = value
    }

    fun isInProgress(): Boolean = inProgress.get()

    /** Compose 读此 State 以订阅回顶忙闲。 */
    val inProgressState: MutableState<Boolean>
        get() = snapshot
}
