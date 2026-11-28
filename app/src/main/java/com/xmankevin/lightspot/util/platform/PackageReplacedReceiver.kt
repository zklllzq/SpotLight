package com.xmankevin.lightspot.util.platform
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 监听本应用被覆盖安装（`ACTION_MY_PACKAGE_REPLACED`，仅本包替换时投递）。
 * onReceive 仅做一件轻量事：同步落盘「待强制裁剪」标记（见 [OverlayInstallMaintenance]），
 * 真正的 filesDir 裁剪推迟到下次冷启动由 [com.xmankevin.lightspot.LightSpotApp] 消费标记触发，
 * 避免在 receiver 短生命周期内做重 IO。
 */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        OverlayInstallMaintenance.markPackageReplaced(context)
    }
}
