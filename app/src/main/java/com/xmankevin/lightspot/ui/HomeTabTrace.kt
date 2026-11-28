package com.xmankevin.lightspot.ui

import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.BuildConfig

/** 首次切 TAB / 空闲预热 / 消散错峰的对账 log。拉 log 搜 [TAG]。 */
internal object HomeTabTrace {
    const val TAG = "LS.Home.Tab"

    fun i(event: String) {
        if (!BuildConfig.DEBUG) return
        runCatching { Log.i(TAG, event) }
    }

    fun nowMs(): Long = SystemClock.uptimeMillis()
}
