package com.xmankevin.lightspot.data.source

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress

/** 优先使用 IPv4，避免部分环境下 IPv6 连接超时（如 Engadget 等）。供 [FeedRepository] 的 RSS 抓取客户端使用。 */
internal object IPv4PreferringDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val all = Dns.SYSTEM.lookup(hostname)
        val v4 = all.filterIsInstance<Inet4Address>()
        return if (v4.isNotEmpty()) v4 else all
    }
}
