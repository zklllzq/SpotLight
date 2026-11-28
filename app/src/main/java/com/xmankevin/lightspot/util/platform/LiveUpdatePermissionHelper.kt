package com.xmankevin.lightspot.util.platform
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 通知 + Android 16 Live Update（[POST_PROMOTED_NOTIFICATIONS]）授权查询。
 * 系统弹窗由 [MainActivity] 启动时请求一次；未授权不挡进页。权限页只展示状态与前往设置。
 */
object LiveUpdatePermissionHelper {

    const val POST_PROMOTED_NOTIFICATIONS = "android.permission.POST_PROMOTED_NOTIFICATIONS"

    const val PromotedMinSdk = 36

    private val startupPromptIssued = AtomicBoolean(false)

    /** 权限弹窗完成/状态变化信号：权限页收集后刷新（v14810 bug4 双刷之一）。 */
    private val _permissionStatesChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val permissionStatesChanged: kotlinx.coroutines.flow.StateFlow<Long> = _permissionStatesChanged

    /** 进程内只占一次启动请求名额；已问过或已授权则不再弹。 */
    fun takeStartupPromptSlot(): Boolean = startupPromptIssued.compareAndSet(false, true)

    /** 系统权限弹窗返回后调用：广播状态变化，权限页立即重读。 */
    fun notifyPermissionRequestFinished() {
        _permissionStatesChanged.value = System.currentTimeMillis()
    }

    fun supportsPromotedNotifications(): Boolean = Build.VERSION.SDK_INT >= PromotedMinSdk

    fun isPostNotificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 实时活动是否可用：以系统真实可提升能力为准（v14810 bug4）。
     * ColorOS 等 OEM 的运行时弹窗只授通知权限位，流体云开关未开时权限位即使授予也无法提升。
     */
    fun resolvePromotedGranted(canPost: Boolean, permGranted: Boolean): Boolean = canPost

    fun isPromotedNotificationsGranted(context: Context): Boolean {
        if (!supportsPromotedNotifications()) return true
        val nm = context.getSystemService(NotificationManager::class.java)
        val canPost = try {
            nm?.canPostPromotedNotifications() == true
        } catch (_: Throwable) {
            false
        }
        val permGranted = ContextCompat.checkSelfPermission(
            context,
            POST_PROMOTED_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        return resolvePromotedGranted(canPost = canPost, permGranted = permGranted)
    }

    /**
     * 实时活动引导 intent 候选表（先 OEM 直达、后回落）。
     * 目前没有公开稳定的 ColorOS 流体云直达 action；OEM 候选仅在设备上真实可解析时才生效，
     * 最后一项恒为应用通知设置页（ColorOS 在该页提供本应用的流体云/实时活动入口）。
     */
    fun buildPromotedSettingsIntents(packageName: String): List<android.content.Intent> {
        val fallback = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
        }
        return listOf(fallback)
    }

    /** 依次尝试候选 intent，第一个可解析的打开；全部不可解析返回 false（调用方再回落/提示）。 */
    fun openPromotedNotificationSettings(context: Context): Boolean {
        val pm = context.packageManager
        for (intent in buildPromotedSettingsIntents(context.packageName)) {
            try {
                if (intent.resolveActivity(pm) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Throwable) {
                // 尝试下一个候选
            }
        }
        return false
    }

    fun runtimePermissionsToRequest(context: Context): Array<String> {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !isPostNotificationsGranted(context)
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (supportsPromotedNotifications() && !isPromotedNotificationsGranted(context)) {
            needed += POST_PROMOTED_NOTIFICATIONS
        }
        return needed.toTypedArray()
    }
}
