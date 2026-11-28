package com.xmankevin.lightspot.util.power
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import java.util.Locale

import com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe
/**
 * 前台电量·温度·关键节点遥测。release/debug 均可见（[Log.i]，tag [TAG]）。
 *
 * 字段：thermal / battPct / battTempC / powerMw / powerSave / interactive /
 * residency / prevecMode / sustainedBoost / hdrGlowMounted / liquidGlass。
 *
 * 前台 30s 心跳 + 变更即时事件；后台停心跳。瞬时功率复用 [readInstantDevicePowerMw]；
 * 推理/PreVec/Boost/HDR/玻璃状态由各模块主动 push（chrome 禁订推理状态，mem-101）。
 */
object PowerThermalTelemetry {

    const val TAG = "LightSpot/Power"
    private const val HEARTBEAT_INTERVAL_MS = 30_000L

    @Volatile private var battPct: Int? = null
    @Volatile private var battTempC: Int? = null
    @Volatile private var thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE
    @Volatile private var powerSave: Boolean = false
    @Volatile private var interactive: Boolean = false

    @Volatile private var residency: String = "unknown"
    @Volatile private var prevecMode: String = "unknown"
    @Volatile private var sustainedBoost: Boolean = false
    @Volatile private var hdrGlowMounted: Boolean = false
    @Volatile private var liquidGlass: Boolean = false

    private lateinit var appContext: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    private var batteryReceiver: BroadcastReceiver? = null
    private var registered = false
    private var heartbeatRunning = false

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (!heartbeatRunning) return
            emitHeartbeat()
            mainHandler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    fun init(context: Context) {
        if (registered) return
        appContext = context.applicationContext
        val pm = appContext.getSystemService(PowerManager::class.java)
        powerSave = pm?.isPowerSaveMode == true
        batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    val pct = intent.batteryPercent()
                    val temp = intent.batteryTempC()
                    battPct = pct
                    battTempC = temp
                    emitEvent("battery")
                }
            }
        }
        appContext.registerReceiver(
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        registered = true
    }

    fun start() {
        if (!registered) return
        if (heartbeatRunning) return
        interactive = true
        heartbeatRunning = true
        emitEvent("foreground")
        mainHandler.postDelayed(heartbeatRunnable, HEARTBEAT_INTERVAL_MS)
    }

    fun stop() {
        if (!heartbeatRunning) return
        heartbeatRunning = false
        mainHandler.removeCallbacks(heartbeatRunnable)
        interactive = false
        emitEvent("background")
    }

    fun updateResidency(value: String) {
        if (value == residency) return
        residency = value
        emitEvent("residency")
    }

    fun updatePrevecMode(value: String) {
        if (value == prevecMode) return
        prevecMode = value
        emitEvent("prevecMode")
    }

    fun updateSustainedBoost(value: Boolean) {
        if (value == sustainedBoost) return
        sustainedBoost = value
        emitEvent("sustainedBoost")
    }

    fun updateHdrGlowMounted(value: Boolean) {
        if (value == hdrGlowMounted) return
        hdrGlowMounted = value
        emitEvent("hdrGlowMounted")
    }

    fun updateLiquidGlass(value: Boolean) {
        if (value == liquidGlass) return
        liquidGlass = value
        emitEvent("liquidGlass")
    }

    fun emitPreloadSkip(reason: String) {
        Log.i(TAG, "evt=preloadSkip reason=$reason residency=$residency prevecMode=$prevecMode")
    }

    /**
     * 机身温度（摄氏度），取自 [Intent.ACTION_BATTERY_CHANGED]；尚未收到广播时为 null。
     *
     * 部分 ROM（如 ColorOS）的私有热控按机身温度分档限频，而 [PowerManager.getCurrentThermalStatus]
     * 全程返回 0，应用侧感知不到该降频，故用此值作代理指标。
     */
    fun currentBodyTempC(): Double? = battTempC?.let { it / 10.0 }

    /** Android 标准热状态；本机 OEM 私有限频不会反映到这里，仅作叠加判据。 */
    fun currentThermalStatus(): Int = thermalStatus

    fun onThermalStatusChanged(status: Int) {
        if (status == thermalStatus) return
        thermalStatus = status
        emitEvent("thermal")
    }

    /** 单测隔离：清空 push 字段，保留 appContext/receiver 注册状态。 */
    internal fun resetForTest() {
        battPct = null
        battTempC = null
        thermalStatus = PowerManager.THERMAL_STATUS_NONE
        powerSave = false
        interactive = false
        residency = "unknown"
        prevecMode = "unknown"
        sustainedBoost = false
        hdrGlowMounted = false
        liquidGlass = false
        heartbeatRunning = false
        mainHandler.removeCallbacks(heartbeatRunnable)
    }

    private fun emitHeartbeat() {
        Log.i(TAG, formatLine("heartbeat"))
    }

    private fun emitEvent(reason: String) {
        Log.i(TAG, formatLine(reason))
    }

    private fun formatLine(reason: String): String {
        val ctx = if (::appContext.isInitialized) appContext else null
        val pm = ctx?.getSystemService(PowerManager::class.java)
        if (pm != null) powerSave = pm.isPowerSaveMode
        val powerMw = ctx?.let { readInstantDevicePowerMw(it) }
        // cpuCap 是 OEM 私有热控压制的直接结果；thermal 恒为 0 时只有它能反映降频（见 CpuFrequencyCapProbe）。
        // capHw 是同一读数相对硬件峰值的比例，两者差距即「机型常态离峰值多远」，用于核对阈值是否跑偏。
        val cpuCap = CpuFrequencyCapProbe.current()
        return String.format(
            Locale.US,
            "evt=%s thermal=%d cpuCap=%s capHw=%s battPct=%s battTempC=%s powerMw=%s powerSave=%b interactive=%b " +
                "residency=%s prevecMode=%s sustainedBoost=%b hdrGlowMounted=%b liquidGlass=%b",
            reason,
            thermalStatus,
            cpuCap?.let { "%.1f%%".format(it.worstRatio * 100.0) } ?: "na",
            cpuCap?.let { "%.1f%%".format(it.worstHardwareRatio * 100.0) } ?: "na",
            battPct?.toString() ?: "na",
            battTempC?.let { "%.1f".format(it / 10.0) } ?: "na",
            powerMw?.let { "%.0f".format(it) } ?: "na",
            powerSave,
            interactive,
            residency,
            prevecMode,
            sustainedBoost,
            hdrGlowMounted,
            liquidGlass,
        )
    }

    private fun Intent.batteryPercent(): Int? {
        val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return (level * 100 / scale)
    }

    private fun Intent.batteryTempC(): Int? {
        val raw = getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return if (raw == Int.MIN_VALUE) null else raw
    }
}
