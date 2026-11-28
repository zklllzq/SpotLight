package com.xmankevin.lightspot.util.platform
import android.content.Context
import android.util.Log

/**
 * 覆盖安装维护标记：[PackageReplacedReceiver] 收到 `ACTION_MY_PACKAGE_REPLACED` 后写标记，
 * 下次冷启动由 [LightSpotApp] 消费标记触发一次「强制」filesDir 裁剪（更激进的保留天数），
 * 覆盖安装后立即降负载，不必等常规 7 天 mtime。
 *
 * 标记走同步 [Context.getSharedPreferences] + `commit()`：BroadcastReceiver.onReceive 后进程随时可能被杀，
 * 异步写（如 DataStore）可能丢失；SharedPreferences.commit() 同步落盘最稳。
 */
object OverlayInstallMaintenance {
    private const val TAG = "OverlayInstallMaint"
    private const val PREFS = "lightspot_overlay_install"
    private const val KEY_PENDING_FORCED_PRUNE = "pending_forced_prune"

    /** 覆盖安装广播：同步落盘「待强制裁剪」标记。commit() 失败（磁盘满/IO 异常）记日志，避免强制裁剪静默丢失。 */
    fun markPackageReplaced(context: Context) {
        val ok = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PENDING_FORCED_PRUNE, true)
            .commit()
        if (!ok) Log.w(TAG, "markPackageReplaced: commit() returned false, forced prune flag may be lost")
    }

    /**
     * 冷启动消费标记：有标记则同步清除并返回 true（调用方据此触发一次强制裁剪）。幂等。
     * 清除失败时记日志：下次冷启动会再消费一次（多跑一次强制裁剪无害，幂等）。
     */
    fun consumePendingForcedPrune(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_PENDING_FORCED_PRUNE, false)) return false
        val cleared = sp.edit().putBoolean(KEY_PENDING_FORCED_PRUNE, false).commit()
        if (!cleared) Log.w(TAG, "consumePendingForcedPrune: failed to clear flag, will re-run forced prune next cold start")
        return true
    }
}
