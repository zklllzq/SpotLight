package com.xmankevin.lightspot.data.llm.residency
import android.util.Log
import com.xmankevin.lightspot.BuildConfig

import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
/**
 * 14717 Phase 6 临时验收埋点（仅 DEBUG）：固定 tag + 键值，写入 logcat 与 [InferenceDiskLog]。
 * 验收：`rg V14717Residency` 盘日志；达标后可删本文件与调用点。
 */
object V14717ResidencyDebugLog {
    const val TAG = "V14717Residency"

    fun emit(event: String, fields: Map<String, Any?>) {
        if (!BuildConfig.DEBUG) return
        val msg = buildString {
            append("event=").append(event)
            for ((k, v) in fields) {
                append(' ').append(k).append('=').append(v ?: "null")
            }
        }
        Log.i(TAG, msg)
        InferenceDiskLog.mirror(Log.INFO, TAG, msg)
    }
}
