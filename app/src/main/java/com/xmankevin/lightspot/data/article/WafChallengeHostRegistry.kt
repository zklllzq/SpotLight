package com.xmankevin.lightspot.data.article

import java.net.URI
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface WafChallengeRegistryPersistence {
    suspend fun readEntries(): Map<String, Long>
    suspend fun writeEntries(entries: Map<String, Long>)
    suspend fun readHumanCaptchaHosts(): Set<String> = emptySet()
    suspend fun writeHumanCaptchaHosts(hosts: Set<String>) {}
}

/**
 * 命中 WAF challenge 的域名登记表。
 *
 * OkHttp 全文抓取被源站 challenge 拦截的 host 记入本表。精确 host 独立登记，不同 RSS 源
 * 及子域不合并。命中缓存 **不** 续期，源站撤下 WAF 后到期即回落 OkHttp 直取。
 *
 * 本表只回答「近 24h 是否被拦过」。skip OkHttp 必须再加人人机门控且无 token，
 * 见 [ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost]；禁止把浏览器门控
 * 单独当成 skip。有可复用 token 时带着 cookie 再打，不在这里短路。
 *
 * 纯 JVM 核心，无 Android 依赖；持久化由 [WafChallengeRegistryPersistence] 注入。
 * 人机验证 host 与「需要浏览器解锁」同表持久化，冷启动后回灌 [WafHumanCaptchaHostStore]，
 * 禁止只记 WAF-gated 却丢掉「要人手点」导致弹窗不再升起。
 */
object WafChallengeHostRegistry {

    /**
     * “该 host 需要 WAF 解锁”比单张 token 生命周期更长。保留 24 小时可覆盖冷启动，
     * 同时每天至少允许一次无 token 的 OkHttp 真探测，避免源站撤下 WAF 后长期误判。
     */
    private const val ENTRY_TTL_MS = 24 * 60 * 60 * 1000L

    private val mutex = Mutex()
    private val challengedHostsAtMs = mutableMapOf<String, Long>()
    private val humanCaptchaHosts = mutableSetOf<String>()
    private var persistence: WafChallengeRegistryPersistence? = null
    private var loaded = true

    fun configure(persistence: WafChallengeRegistryPersistence) {
        this.persistence = persistence
        loaded = false
    }

    /** OkHttp 实测被 challenge 拦截时登记；仅真实网络结果可调用，缓存命中路径不得续期。 */
    suspend fun markBrowserResolutionRequired(link: String, nowMs: Long = System.currentTimeMillis()) {
        val host = hostOf(link) ?: return
        mutateAfterLoad { it[host] = nowMs }
    }

    /** 该精确 host 需要人手点验证。同时记入浏览器门控，并回灌进程内 Store。 */
    suspend fun markHumanCaptcha(link: String, nowMs: Long = System.currentTimeMillis()) {
        val host = hostOf(link) ?: return
        WafHumanCaptchaHostStore.mark(link)
        mutateAfterLoad {
            it.putIfAbsent(host, nowMs)
            humanCaptchaHosts.add(host)
        }
    }

    /** 已取得浏览器 token 或 OkHttp 直取成功时，撤销该精确 host 的浏览器门控。 */
    suspend fun clearBrowserResolutionRequired(link: String) {
        val host = hostOf(link) ?: return
        WafHumanCaptchaHostStore.unmark(link)
        mutateAfterLoad {
            it.remove(host)
            humanCaptchaHosts.remove(host)
        }
    }

    suspend fun requiresBrowserResolution(link: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val host = hostOf(link) ?: return false
        return mutex.withLock {
            ensureLoadedLocked()
            val markedAt = challengedHostsAtMs[host] ?: return@withLock false
            if (nowMs - markedAt in 0..ENTRY_TTL_MS) return@withLock true
            challengedHostsAtMs.remove(host)
            humanCaptchaHosts.remove(host)
            WafHumanCaptchaHostStore.unmarkHost(host)
            persistLocked()
            false
        }
    }

    /** 仍在 TTL 内的精确 host 快照，供自动缓存候选加权。 */
    suspend fun activeHosts(nowMs: Long = System.currentTimeMillis()): Set<String> =
        mutex.withLock {
            ensureLoadedLocked()
            val expired = challengedHostsAtMs.filterValues { nowMs - it !in 0..ENTRY_TTL_MS }.keys
            if (expired.isNotEmpty()) {
                expired.forEach { host ->
                    challengedHostsAtMs.remove(host)
                    humanCaptchaHosts.remove(host)
                    WafHumanCaptchaHostStore.unmarkHost(host)
                }
                persistLocked()
            }
            challengedHostsAtMs.keys.toSet()
        }

    internal suspend fun clearForTests() {
        mutex.withLock {
            challengedHostsAtMs.clear()
            humanCaptchaHosts.clear()
            persistence = null
            loaded = true
        }
        WafHumanCaptchaHostStore.clearForTests()
    }

    private suspend fun mutateAfterLoad(block: (MutableMap<String, Long>) -> Unit) {
        mutex.withLock {
            ensureLoadedLocked()
            block(challengedHostsAtMs)
            persistLocked()
        }
    }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        challengedHostsAtMs.clear()
        challengedHostsAtMs.putAll(persistence?.readEntries().orEmpty())
        humanCaptchaHosts.clear()
        humanCaptchaHosts.addAll(persistence?.readHumanCaptchaHosts().orEmpty())
        WafHumanCaptchaHostStore.replaceAll(humanCaptchaHosts)
        loaded = true
    }

    private suspend fun persistLocked() {
        persistence?.writeEntries(challengedHostsAtMs.toMap())
        persistence?.writeHumanCaptchaHosts(humanCaptchaHosts.toSet())
    }

    private fun hostOf(link: String?): String? {
        val trimmed = link?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { URI(trimmed).host?.lowercase()?.takeIf { it.isNotEmpty() } }.getOrNull()
    }
}
