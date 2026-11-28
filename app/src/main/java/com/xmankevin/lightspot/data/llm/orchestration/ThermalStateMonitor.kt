package com.xmankevin.lightspot.data.llm.orchestration
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log

/**
 * 监听系统热状态；API 29+ 使用 [PowerManager.addThermalStatusChangedListener]，低版本无回调则视为不节流。
 *
 * 热状态 log 走 [Log.i] tag [PowerThermalTelemetry.TAG]（"LightSpot/Power"），release/debug 均可见。
 */
object ThermalStateMonitor {
    private const val TAG = "LightSpot/Power"

    fun register(context: Context, onStatus: (status: Int, throttled: Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Log.i(TAG, "evt=thermal status=0 throttled=false reason=preQ")
            onStatus(PowerManager.THERMAL_STATUS_NONE, false)
            return
        }
        val pm = context.applicationContext.getSystemService(PowerManager::class.java) ?: run {
            Log.i(TAG, "evt=thermal status=0 throttled=false reason=noPm")
            onStatus(PowerManager.THERMAL_STATUS_NONE, false)
            return
        }
        try {
            pm.addThermalStatusListener(
                context.mainExecutor,
            ) { status ->
                val throttled = status >= PowerManager.THERMAL_STATUS_MODERATE
                Log.i(TAG, "evt=thermal status=$status throttled=$throttled")
                onStatus(status, throttled)
            }
        } catch (e: Exception) {
            Log.w(TAG, "addThermalStatusListener failed", e)
            onStatus(PowerManager.THERMAL_STATUS_NONE, false)
        }
    }
}
