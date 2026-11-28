package com.xmankevin.lightspot.data.llm.inference

import kotlinx.serialization.Serializable
import android.content.Context
import android.os.PowerManager
import com.xmankevin.lightspot.BuildConfig

/**
 * 任务完成瞬间的系统/硬件环境快照，写入 [InferenceExecutionDetail.runtimeSnapshot]。
 * 详情页展开区与「复制完整日志」均优先读此快照，避免事后打开页时内存/热状态已变化。
 */
@Serializable
data class InferenceExecutionRuntimeSnapshot(
    val deviceModel: String,
    val osVersion: String,
    val appVersionName: String,
    val appVersionCode: String,
    val cpuCores: Int,
    val availMemGb: String,
    val totalMemGb: String,
    val lowMemory: Boolean,
    /** 与 [InferenceExecutionReport] 展开区「热状态」长文案一致。 */
    val thermalStatus: String,
    /** 摘要行用短文案（如「发热正常」）。 */
    val thermalStatusShort: String,
    /** v14810 bug3：机身（电池）温度 ℃，热控 Governor 同源；不可用时 null。 */
    val battTempC: Double? = null,
    /** v14810 bug3：CPU 限频比（相对自适应基线，[com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe]）；不可用时 null。 */
    val cpuCapRatio: Double? = null,
    /** v14810 bug3：热档（[InferenceThermalGovernor.Tier] 名）；不可用时空串。 */
    val thermalTier: String = "",
)

internal fun captureInferenceExecutionRuntimeSnapshot(context: Context): InferenceExecutionRuntimeSnapshot {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
    val memoryInfo = android.app.ActivityManager.MemoryInfo()
    activityManager?.getMemoryInfo(memoryInfo)
    val thermalLong = thermalStatusLongAtCapture(context)
    // v14810 bug3：热控真实口径（电池温度/限频比/热档）与 Governor 同源同时机
    val battTempC = runCatching {
        com.xmankevin.lightspot.util.power.PowerThermalTelemetry.currentBodyTempC()
    }.getOrNull()
    val capRatio = runCatching {
        com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe.current()?.worstRatio
    }.getOrNull()
    val tier = runCatching { InferenceThermalGovernor.currentTier().name }.getOrDefault("")
    return InferenceExecutionRuntimeSnapshot(
        deviceModel = android.os.Build.MODEL,
        osVersion = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
        appVersionName = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE.toString(),
        cpuCores = Runtime.getRuntime().availableProcessors(),
        availMemGb = String.format(
            java.util.Locale.US,
            "%.2f",
            memoryInfo.availMem.toDouble() / (1024 * 1024 * 1024),
        ),
        totalMemGb = String.format(
            java.util.Locale.US,
            "%.2f",
            memoryInfo.totalMem.toDouble() / (1024 * 1024 * 1024),
        ),
        lowMemory = memoryInfo.lowMemory,
        thermalStatus = thermalLong,
        thermalStatusShort = thermalShortFromLong(thermalLong),
        battTempC = battTempC,
        cpuCapRatio = capRatio,
        thermalTier = tier,
    )
}

private fun thermalShortFromLong(long: String): String = when {
    long.startsWith("正常") -> "发热正常"
    long.startsWith("轻微") -> "轻微发热"
    long.startsWith("中度") -> "中度发热"
    long.startsWith("严重") -> "严重发热"
    long.contains("Critical") || long.contains("Emergency") -> "极度发热"
    long.contains("Shutdown") -> "过热保护"
    long.startsWith("N/A") -> "发热 N/A"
    long == "无法获取" -> "发热未知"
    else -> "发热未知"
}

private fun thermalStatusLongAtCapture(context: Context): String {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
        return "N/A (仅支持 Android 10+)"
    }
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return when (powerManager?.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "正常 (Nominal/Cool)"
        PowerManager.THERMAL_STATUS_LIGHT -> "轻微发热 (Light)"
        PowerManager.THERMAL_STATUS_MODERATE -> "中度发热 (Moderate)"
        PowerManager.THERMAL_STATUS_SEVERE -> "严重发热/降频 (Severe)"
        PowerManager.THERMAL_STATUS_CRITICAL -> "极度发热 (Critical)"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "紧急状态 (Emergency)"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "即将关机 (Shutdown)"
        else -> "无法获取"
    }
}
