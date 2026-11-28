package com.xmankevin.lightspot.util.platform
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * 电池优化豁免（电池白名单）辅助。
 *
 * 后台预向量化在息屏时需要 CPU 持续运行 encode；ColorOS 等 OEM 会把普通 PARTIAL_WAKE_LOCK
 * 丢进抑制区（实测 mHoldingWakeLockSuspendBlocker=false），导致息屏即冻结。只有把应用加入
 * 电池白名单（忽略电池优化）后，系统才会尊重应用持有的 wakelock，息屏才能持续推进。
 */
object BatteryOptimizationHelper {

    /** 应用是否已被加入电池白名单（忽略电池优化）。 */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * 拉起系统「忽略电池优化」授权弹窗；失败时回退到电池优化设置列表页，便于用户手动加入白名单。
     * 需在前台（Activity 可见）时调用。
     */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching { context.startActivity(direct) }.isSuccess
        if (!launched) {
            // 部分定制系统拦截直连弹窗，回退到电池优化设置列表，由用户手动选择本应用加入白名单。
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
