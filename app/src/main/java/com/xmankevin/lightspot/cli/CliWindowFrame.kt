package com.xmankevin.lightspot.cli

import android.view.View
import androidx.annotation.MainThread

/**
 * 窗口根 View 的一份几何快照（窗口坐标）。命令跑在套接字线程上，不得直接读 View 的位置、尺寸、焦点；
 * 命中判定、裁窗、手势区和「窗口能不能点」都只认这份在主线程拍下的快照。
 */
data class CliWindowFrame(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    /** 底部上滑回桌面的起始距离，见 [CliHitGeometry.systemGestureStartThresholdPx]。 */
    val gestureStartThresholdPx: Int,
    val attached: Boolean,
    val focused: Boolean,
) {
    companion object {
        /** 当前窗口；还没接上窗口根 View 时为 null。 */
        fun capture(): CliWindowFrame? {
            val view = CliHost.windowView ?: return null
            return CliMainThread.run { of(view) }
        }

        @MainThread
        fun of(view: View): CliWindowFrame {
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            return CliWindowFrame(
                left = loc[0],
                top = loc[1],
                width = view.width,
                height = view.height,
                gestureStartThresholdPx = CliHitGeometry.systemGestureStartThresholdPx(view),
                attached = view.isAttachedToWindow,
                focused = view.hasWindowFocus(),
            )
        }
    }
}
