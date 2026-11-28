package com.xmankevin.lightspot.data.article.autocache

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheMode

/**
 * 自动缓存联网档位判定：[ArticleAutoCacheMode] × 系统 [ConnectivityManager]（Wi‑Fi / 已校验互联网）。
 * 纯判定 [isAutoCacheNetworkingAllowed] 与系统探测分离，JVM 单测只覆盖前者。
 */
internal object ArticleAutoCacheNetworkPolicy {

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        }
        return true
    }

    /** 已连接并校验通过的互联网（WLAN / 蜂窝 / 以太网等），用于「始终」档位。 */
    fun hasValidatedInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        }
        return true
    }

    /**
     * 在给定网络探测结果下，当前 [ArticleAutoCacheMode] 是否允许自动缓存发起联网。
     * [shouldAllowNetworking] 委托本函数与系统 [ConnectivityManager] 结果；JVM 单测覆盖本函数以保证档位真实生效。
     */
    internal fun isAutoCacheNetworkingAllowed(
        mode: ArticleAutoCacheMode,
        isWifiConnected: Boolean,
        hasValidatedInternet: Boolean
    ): Boolean =
        when (mode) {
            ArticleAutoCacheMode.OFF -> false
            ArticleAutoCacheMode.WLAN_ONLY -> isWifiConnected
            ArticleAutoCacheMode.ALWAYS -> hasValidatedInternet
        }

    fun shouldAllowNetworking(context: Context, mode: ArticleAutoCacheMode): Boolean =
        isAutoCacheNetworkingAllowed(
            mode,
            isWifiConnected = isWifiConnected(context),
            hasValidatedInternet = hasValidatedInternet(context)
        )
}
