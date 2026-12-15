package com.xmankevin.lightspot.ui.components

import android.annotation.SuppressLint
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.annotation.MainThread

/**
 * 统一面板窗口在**加入窗口管理器之前**即带 FLAG_NOT_FOCUSABLE。
 *
 * M3 ModalBottomSheet 的 Dialog 先 show（addView）、后组合内容，[applyUnifiedPanelNoTextInputPolicy] 只能事后补标志：
 * 窗口加入瞬间仍可取焦点，系统把焦点与输入法目标切给面板窗口、几十毫秒后再切回宿主，宿主正在播的键盘收起动画
 * 被收走又交回（CONTROLS_CHANGED），键盘跳回显示位置再滑走（闪一下）。
 *
 * [arm] 须在 M3 sheet 的 show 之前（同一次组合中位于 ModalBottomSheet 之前的 DisposableEffect）调用；
 * 下一次 TYPE_APPLICATION 窗口加入时消费。系统禁止反射时回落为事后补标志，并记日志。
 */
internal object UnifiedPanelNoFocusWindowGate {
    private val pending = ArrayDeque<Any>()
    private var installed: Boolean? = null

    /** 返回登记句柄；面板离开组合时交回 [disarm]（已被窗口消费则无操作）。 */
    @MainThread
    fun arm(): Any {
        val token = Any()
        if (ensureInstalled()) pending.addLast(token)
        return token
    }

    @MainThread
    fun disarm(token: Any) {
        pending.remove(token)
    }

    private fun onWindowViewAdding(view: View) {
        if (pending.isEmpty()) return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        if (!unifiedPanelGateClaimsWindowType(params.type)) return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.format = android.graphics.PixelFormat.TRANSLUCENT
        params.alpha = 0f
        view.alpha = 0f
        view.visibility = View.INVISIBLE
        view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        pending.removeFirst()
        Log.d(UNIFIED_PANEL_LOG_TAG, "panel window added non-focusable flags=0x${Integer.toHexString(params.flags)}")
    }

    /**
     * 窗口加入前改 flags 没有公开 API（M3 sheet / Compose Dialog 均不暴露）；只读写 WindowManagerGlobal 的 mViews / mLock，
     * 系统禁止反射时 [runCatching] 失败即回落为事后补标志，不影响面板本身。
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun ensureInstalled(): Boolean {
        installed?.let { return it }
        val ok = runCatching {
            val global = Class.forName("android.view.WindowManagerGlobal")
            val instance = global.getMethod("getInstance").invoke(null)
            val field = global.getDeclaredField("mViews").apply { isAccessible = true }
            val lock = global.getDeclaredField("mLock").apply { isAccessible = true }.get(instance) ?: instance
            synchronized(lock) {
                @Suppress("UNCHECKED_CAST")
                val current = field.get(instance) as ArrayList<View>
                if (current !is AddingWindowViews) field.set(instance, AddingWindowViews(current))
            }
        }.onFailure {
            Log.w(UNIFIED_PANEL_LOG_TAG, "WindowManagerGlobal 不可接入，回落为窗口加入后补 FLAG_NOT_FOCUSABLE", it)
        }.isSuccess
        installed = ok
        return ok
    }

    /** WindowManagerGlobal.addView 先 view.setLayoutParams(wparams) 再 mViews.add、后 root.setView：此处改 flags 即在加入前生效。 */
    private class AddingWindowViews(initial: ArrayList<View>) : ArrayList<View>(initial) {
        override fun add(element: View): Boolean {
            onWindowViewAdding(element)
            return super.add(element)
        }
    }
}

/** 只认 Dialog 窗口；Popup（TYPE_APPLICATION_PANEL 等子窗口）不消费。 */
internal fun unifiedPanelGateClaimsWindowType(type: Int): Boolean =
    type == WindowManager.LayoutParams.TYPE_APPLICATION
