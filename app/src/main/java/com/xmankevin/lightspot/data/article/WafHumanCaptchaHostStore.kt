package com.xmankevin.lightspot.data.article

import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * 「该精确 host 需要人机验证」的进程内快照。
 * 持久化所有者是 [WafChallengeHostRegistry]；本 Store 只做同步缓存，供 Policy / Coordinator / Engine 热路径读取。
 * 冷启动由登记表 [WafChallengeHostRegistry] hydrate，禁止再当成另一份真相源。
 */
object WafHumanCaptchaHostStore {
    private val hosts = ConcurrentHashMap<String, Boolean>()

    fun mark(link: String) {
        hostOf(link)?.let { hosts[it] = true }
    }

    fun unmark(link: String) {
        hostOf(link)?.let { hosts.remove(it) }
    }

    fun unmarkHost(host: String) {
        hosts.remove(host)
    }

    fun isMarked(link: String): Boolean {
        val host = hostOf(link) ?: return false
        return hosts[host] == true
    }

    fun replaceAll(exactHosts: Collection<String>) {
        hosts.clear()
        exactHosts.forEach { host ->
            if (host.isNotBlank()) hosts[host] = true
        }
    }

    internal fun clearForTests() {
        hosts.clear()
    }

    private fun hostOf(link: String): String? =
        runCatching { URI(link).host?.lowercase()?.takeIf { it.isNotEmpty() } }.getOrNull()
}
