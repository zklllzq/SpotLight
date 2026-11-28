package com.xmankevin.lightspot.util.platform
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log

/**
 * ColorOS Hans 息屏冻结的用户出口。
 *
 * 自启动 / 关联启动 / 耗电列表页受 ColorOS 系统签名权限保护，
 * 第三方无法 `startActivity`（[resolveActivity] 仍可能非空，启动会 SecurityException）。
 * 自启动、关联启动打开系统设置搜索；耗电走应用详情里的「耗电管理」。
 */
object ColorOsHansExemptionHelper {
    private const val TAG = "LightSpot/HansExemption"

    const val StartupSearchQuery = "自启动"
    const val AssociateSearchQuery = "关联启动"

    fun openStartupManager(context: Context) {
        openSettingsSearch(context, StartupSearchQuery)
    }

    fun openAssociateStartManager(context: Context) {
        openSettingsSearch(context, AssociateSearchQuery)
    }

    fun openBatteryUnrestricted(context: Context) {
        openAppDetails(context)
    }

    private fun openSettingsSearch(context: Context, query: String) {
        copySearchQueryToClipboard(context, query)
        val intents = listOf(
            Intent("com.android.settings.action.SETTINGS_SEARCH").apply {
                setPackage("com.android.settings.intelligence")
                addCategory(Intent.CATEGORY_DEFAULT)
                putExtra("query", query)
                putExtra(SearchManager.QUERY, query)
            },
            Intent(Settings.ACTION_APP_SEARCH_SETTINGS).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                putExtra("query", query)
                putExtra(SearchManager.QUERY, query)
            },
            Intent(Settings.ACTION_SETTINGS),
        )
        if (!launchFirst(context, intents)) {
            Log.w(TAG, "settings search launch failed query=$query")
        }
    }

    private fun copySearchQueryToClipboard(context: Context, query: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            Log.w(TAG, "clipboard unavailable query=$query")
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("coloros_settings_search", query))
    }

    private fun launchFirst(context: Context, intents: List<Intent>): Boolean {
        for (template in intents) {
            val intent = Intent(template).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            if (launched) return true
            Log.w(TAG, "start failed action=${intent.action} component=${intent.component}")
        }
        return false
    }

    private fun openAppDetails(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w(TAG, "app details failed: ${it.message}") }
    }
}
