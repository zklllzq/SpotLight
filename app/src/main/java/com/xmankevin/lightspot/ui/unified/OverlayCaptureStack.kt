package com.xmankevin.lightspot.ui.unified

import com.kyant.backdrop.backdrops.LayerBackdrop
import java.util.ArrayDeque

/**
 * S2 — 嵌套浮层 OverlayCapture 栈。
 *
 * Dialog-in-Dialog / Panel-in-Dialog 时，内层浮层打开捕获外层背板作为「页 Backdrop」注入。
 *
 * - 深度 ≤2 → glass-on-glass-on-glass（内层 chrome 采最内层背板）
 * - 深度 3 → TintOnly 回落 + warning log（不崩溃，不硬采）
 *
 * 非线程安全；须在主线程 Compose 树使用。
 */
internal class OverlayCaptureStack {
    private val stack = ArrayDeque<LayerBackdrop>()
    private var warnedDepthExceeded = false

    /** 压入新层捕获的背板；返回新深度。 */
    fun push(backdrop: LayerBackdrop) {
        stack.push(backdrop)
    }

    /** 弹出最内层；返回新深度。 */
    fun pop() {
        if (stack.isNotEmpty()) stack.pop()
    }

    /** 当前栈深度。 */
    fun depth(): Int = stack.size

    /**
     * 当前层作为「页 Backdrop」注入内层的背板。
     * 栈顶 = 最内层捕获的背板。
     */
    fun currentPageBackdrop(): LayerBackdrop? = stack.peek()

    /**
     * 内层 chrome 应采的背板。
     *
     * @param innermostOverlayBackdrop 最内层 overlay 自己注册的背板（glass-on-glass）
     * @return 深度 ≤2 时返回 [innermostOverlayBackdrop]；深度 ≥3 时返回 null（TintOnly）
     */
    fun resolveChromeBackdrop(innermostOverlayBackdrop: LayerBackdrop?): LayerBackdrop? {
        if (stack.size >= 3) {
            warnedDepthExceeded = true
            return null
        }
        return innermostOverlayBackdrop
    }

    /** 深度超限 warning 是否已记录（供单测断言）。 */
    fun depthWarningLogged(): Boolean = warnedDepthExceeded
}
