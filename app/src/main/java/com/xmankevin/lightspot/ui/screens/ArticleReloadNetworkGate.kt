package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** 文章 reload 前网络可达性（与 SearchHelper 判定一致）。 */
internal object ArticleReloadNetworkGate {
    fun isAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
