package com.xmankevin.lightspot.util.image
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * 资讯封面加载的全局协调器。
 *
 * - **缓存层**（Coil / [com.xmankevin.lightspot.data.prefs.ImageCacheDataStore]）按 URL 全应用共用；
 * - **UI 层**通过本协调器按 URL 同步失败/可用代际，实现「一处拿到图 → 处处适用；一处重试成功 → 处处更新」。
 *
 * 所有 [com.xmankevin.lightspot.ui.business.feed.FeedCard] 及复用其封面逻辑的入口均应订阅 [snapshot]，
 * 而非维护独立的永久失败状态或各页面各自的 refresh token。
 */
object FeedCoverLoadCoordinator {

    const val INITIAL_BACKOFF_MS = 30_000L
    const val MAX_BACKOFF_MS = 300_000L
    const val MAX_NETWORK_FAILURES = 5
    const val COVER_CROSSFADE_MS = 280

    data class FailedState(
        val lastAttemptAtMs: Long,
        val attemptCount: Int,
    )

    data class Snapshot(
        val refreshEpoch: Long = 0L,
        val importGeneration: Long = 0L,
        val urlRevisions: Map<String, Long> = emptyMap(),
        val failedStates: Map<String, FailedState> = emptyMap(),
        val permanentlyFailedUrls: Set<String> = emptySet(),
        /** 本会话已成功展示的封面 URL；用于跳过重复 crossfade（列表回收/多卡同步）。 */
        val availableUrls: Set<String> = emptySet(),
        /** 异步确认 Repository 已命中（data URI）；composition 禁止 sync 读盘判定。 */
        val repositoryCachedUrls: Set<String> = emptySet(),
    )

    /** 单 URL 封面 UI 所需字段；避免各卡片订阅全量 [snapshot] 导致「一处加载 → 列表全量重组」。 */
    data class CoverUrlUiState(
        val loadEpoch: Long = 0L,
        val coverLoadFailed: Boolean = false,
        val permanentlyFailed: Boolean = false,
        val coverAvailable: Boolean = false,
        val repositoryCached: Boolean = false,
    ) {
        fun skipCoverCrossfade(useLogoAsPrimary: Boolean): Boolean =
            useLogoAsPrimary || coverAvailable || repositoryCached
    }

    private val emptyCoverUrlUiState = CoverUrlUiState()

    /** 按 URL 投影 [snapshot]；仅当该 URL 相关字段变化时发射。 */
    fun coverUrlUiStateFlow(url: String?) = snapshot
        .map { snap -> coverUrlUiState(url, snap) }
        .distinctUntilChanged()

    fun coverUrlUiState(url: String?, snapshot: Snapshot = _snapshot.value): CoverUrlUiState {
        val normalized = normalizeUrl(url) ?: return emptyCoverUrlUiState
        return CoverUrlUiState(
            loadEpoch = loadEpoch(url, snapshot),
            coverLoadFailed = isFailed(url, snapshot),
            permanentlyFailed = isPermanentlyFailed(url, snapshot),
            coverAvailable = normalized in snapshot.availableUrls,
            repositoryCached = normalized in snapshot.repositoryCachedUrls,
        )
    }

    /** 进程内 L1：只缓存 http(s) URL（禁止 data URI）；composition 禁止 sync 读盘。 */
    private val l1ResolvedModels = ConcurrentHashMap<String, Any>()

    /** 读取 L1 命中（无 IO）；未命中时 Composable 应使用 http(s) URL 占位并走 [resolveCoverModelAsync]。 */
    fun peekL1ResolvedModel(url: String?): Any? {
        val normalized = normalizeUrl(url) ?: return null
        val model = l1ResolvedModels[normalized] ?: return null
        if (isDataUriModel(model)) {
            l1ResolvedModels[normalized] = normalized
            return normalized
        }
        return model
    }

    /**
     * 列表首帧只给 http(s) URL（或非 data 的 L1）。
     * 禁止把 Repository data URI 种进 L1 / Compose：主线程读盘 + 原图 base64 会直接掉帧。
     */
    fun resolveInitialCoverModel(url: String, repositoryModel: Any? = null): Any {
        val normalized = normalizeUrl(url) ?: return url
        val l1 = l1ResolvedModels[normalized]
        if (l1 != null) {
            if (isDataUriModel(l1)) {
                l1ResolvedModels[normalized] = normalized
                return normalized
            }
            return l1
        }
        return normalized
    }

    internal fun seedL1ResolvedModel(url: String, model: Any) {
        val normalized = normalizeUrl(url) ?: return
        if (isDataUriModel(model)) {
            l1ResolvedModels[normalized] = normalized
            markRepositoryCached(normalized)
            return
        }
        l1ResolvedModels[normalized] = model
    }

    /**
     * 在 LaunchedEffect / IO 协程中解析封面。
     * Repository data URI 只用于标记已缓存，L1 与返回值一律是 http(s) URL，禁止把原图 data URI 交给 Compose。
     */
    suspend fun resolveCoverModelAsync(
        url: String,
        resolve: suspend (String) -> Any?,
    ): Any {
        val normalized = normalizeUrl(url) ?: return url
        l1ResolvedModels[normalized]?.let { existing ->
            if (!isDataUriModel(existing)) return existing
            l1ResolvedModels[normalized] = normalized
            return normalized
        }
        val resolved = resolve(normalized) ?: normalized
        if (isDataUriModel(resolved)) {
            l1ResolvedModels[normalized] = normalized
            markRepositoryCached(normalized)
            return normalized
        }
        if (resolved is String && (resolved.startsWith("http://") || resolved.startsWith("https://"))) {
            l1ResolvedModels[normalized] = resolved
        }
        return resolved
    }

    /** IO 预热 Coil 成功（Repository 命中）后：L1 记 http URL，标 repositoryCached，跳过封面 crossfade。 */
    fun notifyRepositoryCoverWarmed(url: String) {
        val normalized = normalizeUrl(url) ?: return
        l1ResolvedModels[normalized] = normalized
        markRepositoryCached(normalized)
    }

    /**
     * v14810 bug5 双语义拆分：Coil **网络**加载成功 ≠ Repository 命中。
     * 仅标记可用（恢复封面展示）与 L1；repositoryCached 须等 persist 落盘完成（[notifyRepositoryPersisted]）。
     */
    fun notifyCoverNetworkLoadSucceeded(url: String) {
        val normalized = normalizeUrl(url) ?: return
        l1ResolvedModels[normalized] = normalized
        notifyCoverAvailable(normalized)
    }

    /**
     * 列表前方预热完成一批后合并通知：只写一次 [snapshot]，避免滑动中逐张触发卡片重组。
     * L1 须由预热方逐张即时写入（[seedL1ResolvedModel]），保证随后组合的卡片首帧即命中。
     */
    fun notifyCoversPrefetched(repositoryWarmed: Set<String>, networkLoaded: Set<String>) {
        val warmed = repositoryWarmed.mapNotNullTo(HashSet()) { normalizeUrl(it) }
        val loaded = networkLoaded.mapNotNullTo(HashSet()) { normalizeUrl(it) }
        if (warmed.isEmpty() && loaded.isEmpty()) return
        _snapshot.update { s ->
            val nextCached = s.repositoryCachedUrls + warmed
            val nextAvailable = s.availableUrls + loaded
            if (nextCached.size == s.repositoryCachedUrls.size && nextAvailable.size == s.availableUrls.size) {
                s
            } else {
                s.copy(repositoryCachedUrls = nextCached, availableUrls = nextAvailable)
            }
        }
    }

    /** Coil 磁盘字节 persist 到 Repository 完成后调用：此后展示侧可禁网。 */
    fun notifyRepositoryPersisted(url: String) {
        markRepositoryCached(url)
    }

    internal fun markRepositoryCached(url: String) {
        val normalized = normalizeUrl(url) ?: return
        _snapshot.update { s ->
            if (normalized in s.repositoryCachedUrls) s
            else s.copy(repositoryCachedUrls = s.repositoryCachedUrls + normalized)
        }
    }

    private val _snapshot = MutableStateFlow(Snapshot())
    val snapshot: StateFlow<Snapshot> = _snapshot.asStateFlow()

    /** 供 Compose 订阅后计算加载代际；变化时触发封面 resolve / 重试。 */
    fun loadEpoch(url: String?, snapshot: Snapshot): Long {
        val normalized = normalizeUrl(url) ?: return snapshot.refreshEpoch + snapshot.importGeneration
        return snapshot.refreshEpoch + snapshot.importGeneration +
            (snapshot.urlRevisions[normalized] ?: 0L)
    }

    /** 该 URL 是否在全局失败集中（暂时或永久降级为来源 logo）。 */
    fun isFailed(url: String?, snapshot: Snapshot): Boolean {
        val normalized = normalizeUrl(url) ?: return false
        return normalized in snapshot.permanentlyFailedUrls || normalized in snapshot.failedStates
    }

    fun isPermanentlyFailed(url: String?, snapshot: Snapshot): Boolean {
        val normalized = normalizeUrl(url) ?: return false
        return normalized in snapshot.permanentlyFailedUrls
    }

    fun isCoverAvailable(url: String?, snapshot: Snapshot): Boolean {
        val normalized = normalizeUrl(url) ?: return false
        return normalized in snapshot.availableUrls
    }

    /** 已缓存/已展示/logo 降级时跳过封面 alpha 过渡，避免列表复用或代际 bump 反复淡入。 */
    fun shouldSkipCoverCrossfade(
        url: String?,
        useLogoAsPrimary: Boolean,
        snapshot: Snapshot,
    ): Boolean {
        if (useLogoAsPrimary) return true
        val normalized = normalizeUrl(url) ?: return false
        return normalized in snapshot.availableUrls || normalized in snapshot.repositoryCachedUrls
    }

    fun backoffDelayMs(attemptCount: Int): Long {
        if (attemptCount <= 0) return INITIAL_BACKOFF_MS
        val exponent = (attemptCount - 1).coerceAtMost(10)
        return (INITIAL_BACKOFF_MS * (1L shl exponent)).coerceAtMost(MAX_BACKOFF_MS)
    }

    /**
     * 卡片可见且退避间隔已到时 bump per-URL 代际以触发后台重试；返回 true 表示已 bump。
     */
    fun onCoverVisible(url: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        val normalized = normalizeUrl(url) ?: return false
        var bumped = false
        _snapshot.update { s ->
            if (normalized in s.permanentlyFailedUrls) return@update s
            val state = s.failedStates[normalized] ?: return@update s
            val elapsed = nowMs - state.lastAttemptAtMs
            if (elapsed < backoffDelayMs(state.attemptCount)) return@update s
            bumped = true
            s.copy(
                urlRevisions = s.urlRevisions + (normalized to (s.urlRevisions[normalized] ?: 0L) + 1L),
            )
        }
        return bumped
    }

    /**
     * Coil 成功或 [com.xmankevin.lightspot.data.prefs.ImageCacheDataStore] 写入后调用；
     * 所有展示该 URL 的卡片应恢复封面展示。
     */
    fun notifyCoverAvailable(url: String) {
        val normalized = normalizeUrl(url) ?: return
        _snapshot.update { s ->
            val wasBlocked = normalized in s.failedStates || normalized in s.permanentlyFailedUrls
            s.copy(
                failedStates = s.failedStates - normalized,
                permanentlyFailedUrls = s.permanentlyFailedUrls - normalized,
                availableUrls = s.availableUrls + normalized,
                urlRevisions = if (wasBlocked) {
                    s.urlRevisions + (normalized to (s.urlRevisions[normalized] ?: 0L) + 1L)
                } else {
                    s.urlRevisions
                },
            )
        }
    }

    /**
     * 单卡片在无 Referer 重试仍失败后调用；暂时降级为 logo，
     * 连续 [MAX_NETWORK_FAILURES] 次后永久 logo，直至 feed 刷新或 import 完成。
     */
    fun notifyCoverFailed(url: String, nowMs: Long = System.currentTimeMillis()) {
        val normalized = normalizeUrl(url) ?: return
        _snapshot.update { s ->
            if (normalized in s.permanentlyFailedUrls) return@update s
            val prev = s.failedStates[normalized]
            val nextCount = (prev?.attemptCount ?: 0) + 1
            if (nextCount >= MAX_NETWORK_FAILURES) {
                s.copy(
                    failedStates = s.failedStates - normalized,
                    permanentlyFailedUrls = s.permanentlyFailedUrls + normalized,
                )
            } else {
                s.copy(
                    failedStates = s.failedStates + (normalized to FailedState(nowMs, nextCount)),
                )
            }
        }
    }

    /**
     * 资讯列表刷新完成后调用：清空全局失败集合；
     * 仅对失败 URL 与 [newCoverUrls] 递增 per-URL 代际，不全局 [Snapshot.refreshEpoch]++。
     */
    fun notifyFeedRefreshCompleted(newCoverUrls: Set<String> = emptySet()) {
        var urlsToEvict = emptySet<String>()
        _snapshot.update { s ->
            val urlsToBump = buildSet {
                addAll(s.failedStates.keys)
                addAll(s.permanentlyFailedUrls)
                newCoverUrls.forEach { url -> normalizeUrl(url)?.let { add(it) } }
            }
            urlsToEvict = urlsToBump
            val nextRevisions = bumpUrlRevisions(s.urlRevisions, urlsToBump)
            s.copy(
                failedStates = emptyMap(),
                permanentlyFailedUrls = emptySet(),
                urlRevisions = nextRevisions,
                availableUrls = s.availableUrls - urlsToBump,
                repositoryCachedUrls = s.repositoryCachedUrls - urlsToBump,
            )
        }
        evictL1(urlsToEvict)
    }

    /** 配置 import 成功完成后调用：清空失败态并 bump 曾失败 URL 的代际，允许 Coil 重新 resolve。 */
    fun notifyImportCompleted() {
        var urlsToEvict = emptySet<String>()
        _snapshot.update { s ->
            val urlsToBump = s.failedStates.keys + s.permanentlyFailedUrls
            urlsToEvict = urlsToBump
            s.copy(
                importGeneration = s.importGeneration + 1,
                failedStates = emptyMap(),
                permanentlyFailedUrls = emptySet(),
                urlRevisions = bumpUrlRevisions(s.urlRevisions, urlsToBump),
                availableUrls = s.availableUrls - urlsToBump,
                repositoryCachedUrls = s.repositoryCachedUrls - urlsToBump,
            )
        }
        evictL1(urlsToEvict)
    }

    internal fun resetForTest() {
        _snapshot.value = Snapshot()
        l1ResolvedModels.clear()
    }

    private fun evictL1(urls: Set<String>) {
        for (url in urls) {
            l1ResolvedModels.remove(url)
        }
    }

    private fun bumpUrlRevisions(
        current: Map<String, Long>,
        urls: Set<String>,
    ): Map<String, Long> {
        if (urls.isEmpty()) return current
        val mutable = current.toMutableMap()
        for (url in urls) {
            mutable[url] = (mutable[url] ?: 0L) + 1L
        }
        return mutable
    }

    private fun normalizeUrl(url: String?): String? =
        url?.trim()?.takeIf { it.isNotBlank() }
    private fun isDataUriModel(model: Any?): Boolean =
        model is String && model.startsWith("data:", ignoreCase = true)


}
