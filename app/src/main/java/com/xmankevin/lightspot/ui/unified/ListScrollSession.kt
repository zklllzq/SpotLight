package com.xmankevin.lightspot.ui.unified

import java.util.concurrent.atomic.AtomicInteger

/**
 * 列表滑动会话（对齐 [com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession]）。
 *
 * [LocalListScrollInProgress] 只在 Compose 树内可读；HDR [SurfaceView] 推迟
 * [android.view.SurfaceHolder.setFixedSize] 须读本会话（**禁止**对列表滑动做 layout scale 冻结，
 * 否则回到顶部/滑动时实况图会形变位移）。
 *
 * **引用计数（仅会话）**：横屏左/右栏可同时挂 [ProvideFastScrolling]。布尔
 * `setInProgress` 会被父级 idle 覆盖子级滑动 → 子级 HDR 滚动期仍 setFixedSize → 掉帧。
 * 本对象**只**表达「是否有列表在滑」，**禁止**借此关掉 / 节流 glass 采样上报。
 *
 * 由 [ProvideFastScrolling] acquire/release；禁止业务侧直接当 UI 状态用。
 */
object ListScrollSession {
    private val activeCount = AtomicInteger(0)

    fun inProgress(): Boolean = activeCount.get() > 0

    fun acquire() {
        activeCount.incrementAndGet()
    }

    fun release() {
        activeCount.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
    }
}
