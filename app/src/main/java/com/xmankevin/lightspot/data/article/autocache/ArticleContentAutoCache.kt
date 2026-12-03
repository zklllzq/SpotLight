package com.xmankevin.lightspot.data.article.autocache

import android.content.Context
import android.util.Log
import coil3.ImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.article.ArticleBlockCachePolicy
import com.xmankevin.lightspot.data.article.ArticleWafUnlockCoordinator
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy
import com.xmankevin.lightspot.data.article.WafChallengeHostRegistry
import com.xmankevin.lightspot.data.article.WafHumanCaptchaHostStore
import com.xmankevin.lightspot.data.cache.ArticleVideoCoverCacheHelper
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheMode
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import com.xmankevin.lightspot.data.article.WebScraper
import com.xmankevin.lightspot.data.article.ArticleHtmlFetchOutcome
/**
 * 在 [ArticleAutoCacheMode] 允许的网络条件下，对近 7 天内资讯按发布时间倒序（新优先）批量预缓存正文块与正文内网络图片（原图尺寸，不限制 Coil size）。
 */
object ArticleContentAutoCache {
    private val rt get() = ArticleContentAutoCacheGraph.require()
    private const val TAG = "ArticleAutoCache"
    /** 与 [ARTICLE_BLOCK_CACHE_VERSION] 对齐；写低版本会导致 Engine/文章页读缓存判 miss 再慢拉。 */
    private const val BLOCK_VERSION_MIN = ARTICLE_BLOCK_CACHE_VERSION
    private const val WINDOW_MS = 7L * 24L * 60L * 60L * 1000L
    private const val MAX_ITEMS_PER_RUN = 50
    /** 已知 WAF host 在候选中的保底名额（仍受近 7 天窗口约束）。 */
    private const val WAF_PRIORITY_SLOTS = 15
    private const val ARTICLE_PROCESS_CONCURRENCY = 2
    private const val IMAGE_PREFETCH_CONCURRENCY = 3
    private const val MIN_SCHEDULE_INTERVAL_MS = 30_000L
    private const val FEED_COVER_TARGET_PX = 160
    private const val UI_PROTECTION_POLL_MS = 250L
    /** 运行被跳过的原因：当前网络条件不允许（如冷启动撞上 OEM 后台联网防火墙窗口）。 */
    internal const val SKIPPED_NETWORK_NOT_ALLOWED = "network_not_allowed"
    /** 网络受限跳过的补偿重试：延迟与连续上限（超限后等下一个自然触发，避免无网空转）。 */
    internal const val NETWORK_BLOCKED_RETRY_DELAY_MS = 15_000L
    internal const val NETWORK_BLOCKED_MAX_RETRIES = 2
    /** 自动缓存全文抓取策略：无 token 的已登记 WAF host 只入队解锁；有 token 走 Engine OkHttp。 */
    internal enum class FullFetchStrategy {
        SkipEnqueueUnlock,
        EngineOkHttp,
        ScraperProbe,
    }
    internal fun resolveFullFetchStrategy(
        requiresBrowserResolution: Boolean,
        hasReusableWafToken: Boolean,
    ): FullFetchStrategy = when {
        requiresBrowserResolution && !hasReusableWafToken -> FullFetchStrategy.SkipEnqueueUnlock
        hasReusableWafToken -> FullFetchStrategy.EngineOkHttp
        else -> FullFetchStrategy.ScraperProbe
    }

    private fun enqueueUnlockSeedIfSilentChallenge(
        link: String,
        title: String,
        humanCaptcha: Boolean,
    ) {
        if (!ArticleWafUnlockPolicy.shouldEnqueueHostUnlockSeed(
                humanCaptcha || WafHumanCaptchaHostStore.isMarked(link),
            )
        ) {
            Log.i(TAG, "processOne: skip seed, host needs human captcha link=$link")
            return
        }
        ArticleWafUnlockCoordinator.enqueueHostUnlockSeed(link, title)
    }

    private val runMutex = Mutex()
    private val scheduleMutex = Mutex()
    private var scheduleWorkerActive = false
    private var pendingItems: List<FeedItem>? = null
    private var pendingReason: String = "unknown"
    private var pendingForce: Boolean = false
    private var lastRunStartedAtMs: Long = 0L
    private val networkBlockedRetryCount = AtomicInteger(0)
    private suspend fun awaitUiPerformanceWindowClear() {
        while (rt.uiPerformanceProtected.value || rt.isArticleOpenForPreVectorization()) {
            delay(UI_PROTECTION_POLL_MS)
        }
    }

    private data class ScheduleTask(
        val items: List<FeedItem>,
        val reason: String,
        val delayMs: Long,
        val force: Boolean = false,
    )

    data class RunReport(
        val reason: String,
        val mode: ArticleAutoCacheMode?,
        val inputCount: Int,
        val eligibleCount: Int,
        val processedCount: Int,
        val skippedReason: String? = null,
        /** 本轮新落盘「全文正文」的条目（isFullText 由 false→true 的 full_fetch 命中），用于驱动 AI 速览 ArticleBodyCached 重判。 */
        val cachedFullBodyItems: List<FeedItem> = emptyList(),
    )

    /** [processOneArticle] 的产出：是否做了网络工作 + 是否新落盘全文正文。 */
    data class ProcessOutcome(val didNetwork: Boolean, val newlyCachedFullBodyItem: FeedItem?)

    fun schedule(context: Context, items: List<FeedItem>, reason: String, force: Boolean = false) {
        if (items.isEmpty()) return
        rt.appScope.launch(Dispatchers.IO) {
            enqueueScheduledRun(context.applicationContext, items, reason, force)
        }
    }

    internal fun nextScheduleDelayMs(
        nowMs: Long,
        lastRunStartedAtMs: Long,
        minIntervalMs: Long,
        force: Boolean = false,
    ): Long {
        if (force) return 0L
        if (lastRunStartedAtMs <= 0L) return 0L
        val elapsed = nowMs - lastRunStartedAtMs
        return if (elapsed >= minIntervalMs) 0L else (minIntervalMs - elapsed)
    }

    /**
     * 已缓存全文的文章是否继续离线预取媒体（v14810 bug6，用户决策）：
     * 预取，但机身热/低内存/端侧推理或模型加载活跃时跳过——不得影响滑动、跳转与推理任务。
     */
    internal fun shouldPrefetchMediaForCachedArticle(
        thermalThrottled: Boolean,
        lowMemory: Boolean,
        onDeviceWorkActive: Boolean,
    ): Boolean = !thermalThrottled && !lowMemory && !onDeviceWorkActive

    private suspend fun enqueueScheduledRun(context: Context, items: List<FeedItem>, reason: String, force: Boolean = false) {
        var needLaunchWorker = false
        scheduleMutex.withLock {
            pendingItems = items
            pendingReason = reason
            pendingForce = pendingForce || force
            if (!scheduleWorkerActive) {
                scheduleWorkerActive = true
                needLaunchWorker = true
            }
        }
        if (needLaunchWorker) {
            rt.appScope.launch(Dispatchers.IO) {
                drainScheduledRuns(context)
            }
        }
    }

    private suspend fun drainScheduledRuns(context: Context) {
        while (true) {
            val task = scheduleMutex.withLock {
                val items = pendingItems
                if (items == null) {
                    scheduleWorkerActive = false
                    return
                }
                val now = System.currentTimeMillis()
                val force = pendingForce
                val waitMs = nextScheduleDelayMs(now, lastRunStartedAtMs, MIN_SCHEDULE_INTERVAL_MS, force)
                if (waitMs > 0L) {
                    ScheduleTask(items = items, reason = pendingReason, delayMs = waitMs, force = force)
                } else {
                    pendingItems = null
                    pendingForce = false
                    lastRunStartedAtMs = now
                    ScheduleTask(items = items, reason = pendingReason, delayMs = 0L, force = force)
                }
            }
            if (task.delayMs > 0L) {
                delay(task.delayMs)
                continue
            }
            runCatching {
                runNow(context, task.items, task.reason)
            }.onFailure { e ->
                Log.e(TAG, "run failed reason=${task.reason}", e)
            }
        }
    }

    suspend fun runNow(context: Context, items: List<FeedItem>, reason: String): RunReport {
        if (items.isEmpty()) {
            return RunReport(
                reason = reason,
                mode = null,
                inputCount = 0,
                eligibleCount = 0,
                processedCount = 0,
                skippedReason = "empty_input"
            )
        }
        return runMutex.withLock {
            val report = runLocked(context.applicationContext, items, reason)
            handlePostRun(context.applicationContext, report)
            report
        }
    }

    /**
     * 运行后统一收口（两个入口 schedule/triggerNow 行为一致）：
     * 1. 新落盘全文 → 驱动 AI 速览 ArticleBodyCached 重判；
     * 2. 网络受限跳过 → 前台状态下延迟补偿一轮最新快照（冷启动常撞上 OEM 后台联网防火墙
     *    解除前的 ~1s 窗口，无补偿则该次触发永久丢失）。
     */
    private fun handlePostRun(context: Context, report: RunReport) {
        if (report.cachedFullBodyItems.isNotEmpty()) {
            runCatching {
                rt.aiInsightBatchScheduler
                    .scheduleForArticleBodyCached(report.cachedFullBodyItems)
            }.onFailure { e ->
                Log.w(TAG, "scheduleForArticleBodyCached failed newlyCached=${report.cachedFullBodyItems.size}", e)
            }
        }
        val retries = networkBlockedRetryCount.get()
        if (shouldScheduleNetworkBlockedRetry(report.skippedReason, rt.appForeground.value, retries)) {
            networkBlockedRetryCount.incrementAndGet()
            Log.i(TAG, "network blocked, schedule retry ${retries + 1}/$NETWORK_BLOCKED_MAX_RETRIES reason=${report.reason}")
            rt.appScope.launch(Dispatchers.IO) {
                delay(NETWORK_BLOCKED_RETRY_DELAY_MS)
                val items = runCatching { rt.feedRepository.getCachedOnly() }.getOrDefault(emptyList())
                if (items.isEmpty()) return@launch
                enqueueScheduledRun(context, items, reason = "${report.reason}:network-retry", force = true)
            }
        } else if (report.skippedReason != SKIPPED_NETWORK_NOT_ALLOWED) {
            networkBlockedRetryCount.set(0)
        }
    }

    internal fun shouldScheduleNetworkBlockedRetry(
        skippedReason: String?,
        isForeground: Boolean,
        consecutiveRetries: Int,
    ): Boolean = skippedReason == SKIPPED_NETWORK_NOT_ALLOWED &&
        isForeground &&
        consecutiveRetries < NETWORK_BLOCKED_MAX_RETRIES

    /**
     * @param priorityHosts 精确 host 小写集合；这些源站文章在近 7 天窗口内优先占 [WAF_PRIORITY_SLOTS] 名额，
     * 避免全站最新 50 条挤掉 Ars 等 WAF 站，导致自动缓存永远碰不到解锁链路。
     */
    internal fun selectEligibleItemsForRun(
        items: List<FeedItem>,
        nowMs: Long = System.currentTimeMillis(),
        priorityHosts: Set<String> = emptySet(),
        prioritySlots: Int = WAF_PRIORITY_SLOTS,
    ): List<FeedItem> {
        val cutoff = nowMs - WINDOW_MS
        val inWindow = items
            .asSequence()
            .filter { parsePubDateForLabelWithFallback(it.pubDate) >= cutoff }
            .sortedByDescending { parsePubDateForLabelWithFallback(it.pubDate) }
            .toList()
        if (priorityHosts.isEmpty() || prioritySlots <= 0) {
            return inWindow.take(MAX_ITEMS_PER_RUN)
        }
        val priority = inWindow.filter { hostOf(it.link) in priorityHosts }
        val selected = LinkedHashSet<FeedItem>(MAX_ITEMS_PER_RUN)
        selected.addAll(priority.take(prioritySlots.coerceAtMost(MAX_ITEMS_PER_RUN)))
        for (item in inWindow) {
            if (selected.size >= MAX_ITEMS_PER_RUN) break
            selected.add(item)
        }
        return selected.toList()
    }

    private fun hostOf(link: String?): String? {
        val trimmed = link?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { URI(trimmed).host?.lowercase()?.takeIf { it.isNotEmpty() } }.getOrNull()
    }

    private suspend fun runLocked(context: Context, items: List<FeedItem>, reason: String): RunReport {
        val settings = rt.articleAutoCacheSettingsDataStore
        val mode = settings.articleAutoCacheMode.first()
        if (mode == ArticleAutoCacheMode.OFF) {
            Log.i(TAG, "stats reason=$reason mode=$mode input=${items.size} eligible=0 processed=0 skippedReason=mode_off")
            return RunReport(reason, mode, items.size, 0, 0, skippedReason = "mode_off")
        }
        if (!ArticleAutoCacheNetworkPolicy.shouldAllowNetworking(context, mode)) {
            Log.d(TAG, "skip: network not allowed for mode=$mode reason=$reason")
            Log.i(TAG, "stats reason=$reason mode=$mode input=${items.size} eligible=0 processed=0 skippedReason=$SKIPPED_NETWORK_NOT_ALLOWED")
            return RunReport(reason, mode, items.size, 0, 0, skippedReason = SKIPPED_NETWORK_NOT_ALLOWED)
        }
        val repo = rt.feedRepository
        val priorityHosts = buildSet {
            addAll(WafChallengeHostRegistry.activeHosts())
            for (item in items) {
                val h = hostOf(item.link) ?: continue
                if (WafTokenCookieStore.cookieHeaderFor(item.link) != null) add(h)
            }
        }
        val eligible = selectEligibleItemsForRun(items, priorityHosts = priorityHosts)
        if (eligible.isEmpty()) {
            Log.d(TAG, "no items in 7d window reason=$reason")
            Log.i(TAG, "stats reason=$reason mode=$mode input=${items.size} eligible=0 processed=0 skippedReason=no_items_in_window")
            return RunReport(reason, mode, items.size, 0, 0, skippedReason = "no_items_in_window")
        }
        val loader = ImageLoader(context)
        Log.i(TAG, "start reason=$reason candidates=${eligible.size} (cap $MAX_ITEMS_PER_RUN)")
        val processedCounter = AtomicInteger(0)
        val newlyCachedFullBodyItems = mutableListOf<FeedItem>()
        val articleSemaphore = kotlinx.coroutines.sync.Semaphore(ARTICLE_PROCESS_CONCURRENCY)
        coroutineScope {
            eligible.map { item ->
                async(Dispatchers.IO) {
                    articleSemaphore.withPermit {
                        awaitUiPerformanceWindowClear()
                        val currentMode = settings.articleAutoCacheMode.first()
                        if (currentMode == ArticleAutoCacheMode.OFF) return@withPermit ProcessOutcome(false, null)
                        if (!ArticleAutoCacheNetworkPolicy.shouldAllowNetworking(context, currentMode)) return@withPermit ProcessOutcome(false, null)
                        processOneArticle(context, repo, loader, item, currentMode)
                    }
                }
            }.awaitAll().forEach { outcome ->
                if (outcome.didNetwork) processedCounter.incrementAndGet()
                outcome.newlyCachedFullBodyItem?.let { newlyCachedFullBodyItems.add(it) }
            }
        }
        val processed = processedCounter.get()
        Log.i(
            TAG,
            "stats reason=$reason mode=$mode input=${items.size} eligible=${eligible.size} " +
                "processed=$processed newlyCachedFullBody=${newlyCachedFullBodyItems.size} skippedReason=none"
        )
        return RunReport(
            reason = reason,
            mode = mode,
            inputCount = items.size,
            eligibleCount = eligible.size,
            processedCount = processed,
            skippedReason = null,
            cachedFullBodyItems = newlyCachedFullBodyItems.toList(),
        )
    }

    /** @return [ProcessOutcome]：是否做了网络工作 + 是否新落盘全文正文。 */
    private suspend fun processOneArticle(
        context: Context,
        repo: FeedRepository,
        loader: ImageLoader,
        item: FeedItem,
        mode: ArticleAutoCacheMode
    ): ProcessOutcome = withContext(Dispatchers.IO) {
        val link = item.link
        val cachedEntry = repo.getArticleBlockCache(link)
        val cachedBlocks = if (cachedEntry != null && ArticleBlockCachePolicy.isReadable(cachedEntry.blockVersion, cachedEntry.blockJson)) {
            ArticleBlockJson.fromJson(cachedEntry.blockJson)
        } else null
        // 旧解析器存下的全文读不了也不能拿摘要盖掉：重抓失败时它还留着，与打开文章同一口径。
        val keepStaleFullText = cachedEntry?.isFullTextVersion == true

        var blocks: List<ArticleBlock> = when {
            !cachedBlocks.isNullOrEmpty() -> ArticleContentNormalizer.resolveBlockMediaUrls(cachedBlocks, link)
            else -> emptyList()
        }
        var isFullText = cachedEntry?.isFullTextVersion == true && blocks.isNotEmpty()
        // v14810 bug6（用户决策）：已缓存全文的文章仍离线预取媒体（封面/正文图/视频封面），
        // 但机身热/低内存/端侧推理活跃时整篇跳过——不得影响滑动、跳转与推理任务。
        // 媒体预取为后台 IO，不等待 UI 性能保护窗（只让路主线程合成，不阻塞 IO）。
        if (isFullText) {
            val pressure = rt.resourcePressureState.value
            val onDeviceBusy = runCatching {
                com.xmankevin.lightspot.data.llm.prevec.PreVecWorkBlockers.isBlockedByOnDeviceWork(
                    includeAiSummary = true,
                )
            }.getOrDefault(false)
            if (!shouldPrefetchMediaForCachedArticle(
                    thermalThrottled = pressure.thermalThrottled,
                    lowMemory = pressure.lowMemory,
                    onDeviceWorkActive = onDeviceBusy,
                )
            ) {
                return@withContext ProcessOutcome(false, null)
            }
            val didMedia = prefetchArticleMedia(
                context, repo, loader, item, blocks, mode,
                respectUiWindow = false,
            )
            return@withContext ProcessOutcome(didMedia, null)
        }
        var newlyCachedFullBody = false
        val feedHtml = repo.descriptionHtmlOf(item)
        val htmlToUse = feedHtml ?: cachedEntry?.rawContentBackup?.takeIf { it.isNotBlank() }

        var didNetwork = false

        if (htmlToUse != null && blocks.isEmpty()) {
            val result = ArticleContentNormalizer.normalizeFromHtml(htmlToUse, link)
            if (result.blocks.isNotEmpty()) {
                blocks = ArticleContentNormalizer.resolveBlockMediaUrls(result.blocks, link)
                if (!keepStaleFullText) repo.saveArticleBlockCache(
                    link,
                    ArticleBlockCacheEntry(
                        blockJson = ArticleBlockJson.toJson(blocks),
                        blockVersion = BLOCK_VERSION_MIN,
                        normalizeStatus = result.status.name,
                        normalizeErrorCode = result.errorCode,
                        migratedAt = System.currentTimeMillis(),
                        rawContentBackup = (feedHtml ?: cachedEntry?.rawContentBackup)
                            ?.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                        isFullTextVersion = false,
                        contentSource = "rss_summary",
                        qualityScore = ArticleContentQualityGate.evaluate(blocks, item.title).score
                    )
                )
                didNetwork = true
            }
        }

        if (!isFullText) {
            awaitUiPerformanceWindowClear()
            val hasToken = WafTokenCookieStore.cookieHeaderFor(link) != null
            val requiresBrowser = WafChallengeHostRegistry.requiresBrowserResolution(link)
            when (resolveFullFetchStrategy(requiresBrowser, hasToken)) {
                FullFetchStrategy.SkipEnqueueUnlock -> {
                    Log.i(TAG, "processOne: skip OkHttp, WAF host pending unlock link=$link")
                    enqueueUnlockSeedIfSilentChallenge(link, item.title, humanCaptcha = false)
                }
                FullFetchStrategy.EngineOkHttp -> {
                    // 有 token：走 Engine OkHttp 预热，与文章页同源（含 cookie 回灌 / registry）。
                    val attempt = rt.articleContentEngine.mergeAndPersistFullTextIfBetter(
                        link = link,
                        title = item.title,
                        currentBlocks = blocks,
                    )
                    when {
                        attempt.outcome != null -> {
                            blocks = attempt.outcome.blocks
                            isFullText = attempt.outcome.isFullTextVersion
                            newlyCachedFullBody = attempt.outcome.savedToCache && isFullText
                            didNetwork = true
                        }
                        attempt.blockedByWaf -> {
                            Log.w(TAG, "processOne: Engine OkHttp still WAF-blocked link=$link")
                            WafChallengeHostRegistry.markBrowserResolutionRequired(link)
                            enqueueUnlockSeedIfSilentChallenge(
                                link,
                                item.title,
                                humanCaptcha = attempt.humanCaptcha,
                            )
                            didNetwork = true
                        }
                        attempt.networkContentReady -> {
                            // 已拉到正文但未覆盖落盘：刷新本地块视图，仍计网络工作
                            val refreshed = repo.getArticleBlockCache(link)
                            if (refreshed?.isFullTextVersion == true &&
                                ArticleBlockCachePolicy.isReadable(refreshed.blockVersion, refreshed.blockJson)
                            ) {
                                val parsed = ArticleBlockJson.fromJson(refreshed.blockJson)
                                if (parsed.isNotEmpty()) {
                                    blocks = ArticleContentNormalizer.resolveBlockMediaUrls(parsed, link)
                                    isFullText = true
                                }
                            }
                            didNetwork = true
                        }
                    }
                }
                FullFetchStrategy.ScraperProbe -> {
                    when (val htmlOutcome = WebScraper.fetchArticleHtmlOutcome(link)) {
                        is ArticleHtmlFetchOutcome.WafBlocked -> {
                            Log.w(TAG, "processOne: WAF blocked full fetch link=$link ${htmlOutcome.detail}")
                            WafChallengeHostRegistry.markBrowserResolutionRequired(link)
                            enqueueUnlockSeedIfSilentChallenge(
                                link,
                                item.title,
                                humanCaptcha = htmlOutcome.humanCaptcha,
                            )
                        }
                        ArticleHtmlFetchOutcome.Failed -> Unit
                        is ArticleHtmlFetchOutcome.HttpFailed -> Unit
                        is ArticleHtmlFetchOutcome.BrowserOnly -> Unit
                        is ArticleHtmlFetchOutcome.FileResource -> Unit
                        is ArticleHtmlFetchOutcome.Success -> {
                            // 与打开文章同一入口：`<base>` 基址、空壳页只认壳内现成正文；要浏览器渲染的留给打开文章时处理。
                            val fetched = rt.articleContentEngine.normalizeFetchedPage(link, htmlOutcome)
                            if (fetched != null && fetched.normalizeResult.blocks.isNotEmpty()) {
                                val fullHtml = fetched.html
                                val fullResult = fetched.normalizeResult
                                val resolved = fetched.blocks
                                if (resolved.isNotEmpty()) {
                                    val currentQuality = ArticleContentQualityGate.evaluate(blocks, item.title)
                                    val newQuality = ArticleContentQualityGate.evaluate(resolved, item.title)
                                    if (newQuality.rejectReason == null &&
                                        (newQuality.score > currentQuality.score || (newQuality.score == currentQuality.score && newQuality.textLength >= currentQuality.textLength))
                                    ) {
                                        blocks = resolved
                                        isFullText = true
                                        newlyCachedFullBody = true
                                    }
                                    if (isFullText || !keepStaleFullText) repo.saveArticleBlockCache(
                                        link,
                                        ArticleBlockCacheEntry(
                                            blockJson = ArticleBlockJson.toJson(blocks),
                                            blockVersion = BLOCK_VERSION_MIN,
                                            normalizeStatus = fullResult.status.name,
                                            normalizeErrorCode = fullResult.errorCode,
                                            migratedAt = System.currentTimeMillis(),
                                            rawContentBackup = fullHtml.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                                            isFullTextVersion = isFullText,
                                            contentSource = "full_fetch",
                                            qualityScore = newQuality.score,
                                            rejectReason = newQuality.rejectReason
                                        )
                                    )
                                    didNetwork = true
                                }
                            }
                        }
                    }
                }
            }
        }

        val didMedia = prefetchArticleMedia(
            context, repo, loader, item, blocks, mode,
            respectUiWindow = true,
        )

        val didNetworkFinal = didNetwork || didMedia
        ProcessOutcome(didNetworkFinal, if (newlyCachedFullBody) item else null)
    }

    /**
     * 媒体预取（封面/正文图/SVG/视频封面）。respectUiWindow=true（全文抓取路径）每步等 UI 性能窗；
     * false（已缓存文章的媒体补齐路径）为纯后台 IO，不等 UI 窗（v14810 bug6）。
     * @return 是否做了媒体预取工作
     */
    private suspend fun prefetchArticleMedia(
        context: Context,
        repo: FeedRepository,
        loader: ImageLoader,
        item: FeedItem,
        blocks: List<ArticleBlock>,
        mode: ArticleAutoCacheMode,
        respectUiWindow: Boolean,
    ): Boolean {
        val link = item.link
        val referer = UrlOriginUtil.urlOrigin(link)
        val primaryCoverUrl = item.imageUrl?.takeIf { it.isNotBlank() }
            ?: item.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }
        if (primaryCoverUrl != null && primaryCoverUrl.startsWith("http", ignoreCase = true)) {
            if (respectUiWindow) awaitUiPerformanceWindowClear()
            prefetchFeedCoverImage(loader, context, link, primaryCoverUrl)
        }
        val urls = LinkedHashSet<String>()
        item.imageUrl?.takeIf { it != primaryCoverUrl }?.let { ArticleBlockPrefetchImageUrls.appendHttpUrl(urls, it) }
        item.imageUrls.filter { it != primaryCoverUrl }.forEach { ArticleBlockPrefetchImageUrls.appendHttpUrl(urls, it) }
        ArticleBlockPrefetchImageUrls.collectPrefetchableImageUrls(blocks, urls)

        if (urls.isNotEmpty()) {
            val imageSemaphore = kotlinx.coroutines.sync.Semaphore(IMAGE_PREFETCH_CONCURRENCY)
            coroutineScope {
                urls.map { u ->
                    async(Dispatchers.IO) {
                        imageSemaphore.withPermit {
                            if (respectUiWindow) awaitUiPerformanceWindowClear()
                            if (ArticleAutoCacheNetworkPolicy.shouldAllowNetworking(context, mode)) {
                                prefetchImage(loader, context, u, referer)
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        blocks.forEachIndexed { index, block ->
            if (block is ArticleBlock.SvgBlock) {
                if (respectUiWindow) awaitUiPerformanceWindowClear()
                prefetchSvgBlock(context, link, index, block)
            }
        }

        if (blocks.any { it is ArticleBlock.VideoBlock }) {
            if (respectUiWindow) awaitUiPerformanceWindowClear()
            if (ArticleAutoCacheNetworkPolicy.shouldAllowNetworking(context, mode)) {
                ArticleVideoCoverCacheHelper.prefetchAndPersist(
                    context = context,
                    loader = loader,
                    repo = repo,
                    link = link,
                    blocks = blocks,
                    referer = referer,
                )
            }
        }
        return urls.isNotEmpty() || blocks.any { it is ArticleBlock.VideoBlock } ||
            primaryCoverUrl != null
    }

    private suspend fun prefetchSvgBlock(
        context: Context,
        link: String,
        blockIndex: Int,
        block: ArticleBlock.SvgBlock,
    ) {
        val sidecar = rt.feedRepository.svgMarkupSidecarStore()
        val raster = rt.feedRepository.svgRasterCache()
        val markup = ArticleBlockSidecarPersistence.resolveSvgMarkup(block, sidecar) ?: return
        val viewportWidthPx = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val targetWidthPx = ArticleSvgRenderer.articleSvgTargetWidthPx(viewportWidthPx)
        withContext(Dispatchers.IO) {
            ArticleSvgRenderer.loadRasterBitmap(
                link = link,
                blockIndex = blockIndex,
                block = block,
                markup = markup,
                targetWidthPx = targetWidthPx,
                rasterCache = raster,
                preferredReferer = link,
            )
        }
    }

    private suspend fun prefetchImage(loader: ImageLoader, context: Context, url: String, referer: String?) {
        val fullKey = ArticleImageCacheKeys.full(url)
        val req = ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(fullKey)
            .diskCacheKey(fullKey)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .apply {
                if (referer != null && url.startsWith("http", ignoreCase = true)) {
                    httpHeaders(
                        NetworkHeaders.Builder()
                            .set("Referer", referer)
                            .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 LightSpot/1.0")
                            .build()
                    )
                }
            }
            .build()
        runCatching { loader.execute(req) }
            .onSuccess { result ->
                if (result.image != null) {
                    rt.imageCacheCoordinator.persistFromCoilDisk(context, url, fullKey)
                }
            }
            .onFailure { e -> Log.d(TAG, "prefetch fail url=${url.take(80)} ${e.message}") }
    }

    private suspend fun prefetchFeedCoverImage(loader: ImageLoader, context: Context, articleLink: String, coverUrl: String) {
        val cacheKey = FeedCoverImageCacheKeys.forHttpCoverUrl(coverUrl)
        val baseBuilder = ImageRequest.Builder(context)
            .data(coverUrl)
            .size(coil3.size.Size(FEED_COVER_TARGET_PX, FEED_COVER_TARGET_PX))
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)

        val noRefResult = runCatching { loader.execute(baseBuilder.build()) }.getOrNull()
        if (noRefResult?.image != null) {
            rt.imageCacheCoordinator.persistFromCoilDisk(context, coverUrl, cacheKey)
            return
        }

        val referer = UrlOriginUtil.urlOrigin(articleLink) ?: return
        val refResult = runCatching {
            loader.execute(
                baseBuilder
                    .httpHeaders(
                        NetworkHeaders.Builder()
                            .set("Referer", referer)
                            .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                            .build()
                    )
                    .build()
            )
        }.getOrNull()
        if (refResult?.image != null) {
            rt.imageCacheCoordinator.persistFromCoilDisk(context, coverUrl, cacheKey)
        }
    }
}
