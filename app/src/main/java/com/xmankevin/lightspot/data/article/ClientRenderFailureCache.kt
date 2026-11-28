package com.xmankevin.lightspot.data.article

import java.util.concurrent.ConcurrentHashMap

/**
 * 客户端渲染空壳页「浏览器渲染没出正文」的进程内冷却，按精确 link 记，不按 host。
 *
 * 为什么只按 link：空壳是这次响应自己露出来的特征，换一篇可能就好了（host 级记忆会误伤）；
 * 同一篇渲染失败后，反复打开不该每次都拉起 WebView 空等。
 * 用户点「重新加载」是明确的重试意图，由 [clear] 解除冷却。
 * 不落盘：杀进程后重新给一次机会。
 */
object ClientRenderFailureCache {

    const val CooldownMs = 30 * 60 * 1000L
    private const val MaxEntries = 200

    private val failedAtMs = ConcurrentHashMap<String, Long>()

    fun record(link: String, nowMs: Long = System.currentTimeMillis()) {
        if (failedAtMs.size >= MaxEntries) {
            failedAtMs.entries.minByOrNull { it.value }?.let { failedAtMs.remove(it.key) }
        }
        failedAtMs[link] = nowMs
    }

    fun isCoolingDown(link: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val failedAt = failedAtMs[link] ?: return false
        if (nowMs - failedAt >= CooldownMs) {
            failedAtMs.remove(link)
            return false
        }
        return true
    }

    fun clear(link: String) {
        failedAtMs.remove(link)
    }

    internal fun clearAllForTests() {
        failedAtMs.clear()
    }
}
