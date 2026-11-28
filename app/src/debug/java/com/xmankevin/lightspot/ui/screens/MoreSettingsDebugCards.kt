package com.xmankevin.lightspot.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 调试页卡片组：按可见卡 key 列表算分组圆角位置。 */
internal fun moreSettingsDebugCardPosition(
    visibleKeys: List<String>,
    key: String,
): UnifiedCardGroupPosition {
    val index = visibleKeys.indexOf(key)
    return when {
        visibleKeys.size <= 1 -> UnifiedCardGroupPosition.Single
        index <= 0 -> UnifiedCardGroupPosition.First
        index == visibleKeys.lastIndex -> UnifiedCardGroupPosition.Last
        else -> UnifiedCardGroupPosition.Middle
    }
}

/**
 * Debug「OpenCL 分块冷编译」：在 IO 线程串行 warmup，前后各采一次电芯温度与可用内存写 logcat。
 * 返回 `warmup 摘要 to 遥测文案`。
 */
internal suspend fun debugExportRecentSession(context: Context) = onDebugIo {
    com.xmankevin.lightspot.debug.DebugSessionZipExporter.exportRecent24h(context)
}

private suspend fun <T> onDebugIo(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

internal suspend fun debugOpenClChunkWarmupWithTelemetry(
    context: Context,
    warmup: suspend () -> String,
): Pair<String, String> = onDebugIo {
    val tempBefore = readBatteryTempTenths(context)
    val availBefore = readAvailMemMb(context)
    Log.i(
        "LightSpot/OpenClChunkWarmup",
        "UI_BEGIN battTempTenths=$tempBefore availMemMb=$availBefore",
    )
    val summary = warmup()
    val tempAfter = readBatteryTempTenths(context)
    val availAfter = readAvailMemMb(context)
    Log.i(
        "LightSpot/OpenClChunkWarmup",
        "UI_END summary=$summary battTempTenths=$tempAfter availMemMb=$availAfter",
    )
    summary to "电芯温度 ${tempBefore ?: "未知"} 到 ${tempAfter ?: "未知"}，单位是 0.1℃。可用内存 ${availBefore} MB 到 ${availAfter} MB。"
}

/** 冷编译结果给设置页看的句子。机器码留在日志里。 */
internal fun debugWarmupUserCopy(raw: String): String = when {
    raw.startsWith("ok") -> "编译完成。"
    raw == "error:release_build" -> "正式包不能做这次编译。"
    raw == "error:main_not_deployed" -> "主模型还没部署。"
    raw == "error:main_lite_not_deployed" -> "轻量主模型还没部署。"
    raw == "error:file_missing" -> "主模型文件不在了。"
    raw.startsWith("error:load_failed") -> "主模型没有加载起来。"
    raw.startsWith("error:not_opencl") -> "这次没有跑在 OpenCL 上。"
    raw.startsWith("error:") -> "编译没有完成。"
    else -> raw
}

private fun readBatteryTempTenths(context: Context): Int? {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
}

private fun readAvailMemMb(context: Context): Long {
    val am = context.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mi)
    return mi.availMem / (1024 * 1024)
}
