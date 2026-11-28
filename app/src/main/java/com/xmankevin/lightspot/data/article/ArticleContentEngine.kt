package com.xmankevin.lightspot.data.article

import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.parser.NormalizeResult
import com.xmankevin.lightspot.data.parser.NormalizeStatus
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.data.article.ArticleHtmlFetchOutcome
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import com.xmankevin.lightspot.data.article.WebScraper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** 与磁盘 [ArticleBlockCacheEntry.blockVersion] 对齐。 */
const val ARTICLE_BLOCK_CACHE_VERSION = 7

/**
 * 资讯正文单入口流水线：磁盘块缓存 → 网络全文（避免多处重复 [WebScraper.fetchArticleHtmlOutcome]）。
 */
class ArticleContentEngine(
    private val feedRepository: FeedRepository,
) {
    data class NetworkFullTextResult(
        val html: String,
        val normalizeResult: NormalizeResult,
        val blocks: List<ArticleBlock>,
    )

    data class FullTextMergeOutcome(
        val blocks: List<ArticleBlock>,
        val isFullTextVersion: Boolean,
        val savedToCache: Boolean,
    )

    /**
     * 全文合并尝试结果。[outcome] 非空表示已得到可用全文块；
     * [blockedByWaf] 表示 OkHttp 抓取被源站 WAF challenge 拦截（仅摘要可用）；
     * [networkContentReady] 表示 OkHttp 已拿到可解析正文（不论质量门是否覆盖落盘），供 WAF 解锁成功判定；
     * [needsBrowserRender] 表示原页是客户端渲染空壳且壳里没有可用的现成正文，须交浏览器渲染通道。
     */
    data class FullTextFetchAttempt(
        val outcome: FullTextMergeOutcome?,
        val blockedByWaf: Boolean = false,
        val networkContentReady: Boolean = false,
        val humanCaptcha: Boolean = false,
        val interstitialHtml: String? = null,
        val needsBrowserRender: Boolean = false,
    )

    private val networkFetchMutexByLink = ConcurrentHashMap<String, Mutex>()

    private sealed class NetworkFetchAttempt {
        data class Ready(val result: NetworkFullTextResult) : NetworkFetchAttempt()
        data class WafBlocked(
            val detail: String,
            val humanCaptcha: Boolean = false,
            val interstitialHtml: String? = null,
        ) : NetworkFetchAttempt()
        /** 客户端渲染空壳（壳里没有可用的现成正文），或 OkHttp 被拒但真浏览器可能放行。 */
        data object NeedsBrowserRender : NetworkFetchAttempt()
        data object Failed : NetworkFetchAttempt()
    }

    /** 跳过磁盘缓存，仅走网络全文抓取 + 规范化；同 link 并发单飞。 */
    suspend fun fetchFullTextFromNetwork(link: String): NetworkFullTextResult? =
        when (val attempt = fetchFullTextFromNetworkAttempt(link)) {
            is NetworkFetchAttempt.Ready -> attempt.result
            else -> null
        }

    private suspend fun fetchFullTextFromNetworkAttempt(link: String): NetworkFetchAttempt =
        networkFetchMutexByLink.getOrPut(link) { Mutex() }.withLock {
            withContext(Dispatchers.IO) {
                // 同站近期已被 challenge 拦截：跳过必然 202 的 OkHttp 往返，直接交浏览器通道。
                val hasReusableWafToken = WafTokenCookieStore.cookieHeaderFor(link) != null
                val humanCaptchaKnown = WafHumanCaptchaHostStore.isMarked(link)
                if (
                    ArticleWafUnlockPolicy.shouldBypassNetworkForKnownWafHost(
                        requiresBrowserResolution = WafChallengeHostRegistry.requiresBrowserResolution(link),
                        hasReusableWafToken = hasReusableWafToken,
                        humanCaptchaKnown = humanCaptchaKnown,
                    )
                ) {
                    Log.i(TAG, "fetchFullTextFromNetwork: skip OkHttp known captcha link=$link")
                    ArticleWafObservability.recordRegistryBypass(link)
                    return@withContext NetworkFetchAttempt.WafBlocked(
                        detail = "host-gated-captcha",
                        humanCaptcha = true,
                    )
                }
                when (val htmlOutcome = WebScraper.fetchArticleHtmlOutcome(link)) {
                    is ArticleHtmlFetchOutcome.WafBlocked -> {
                        Log.w(
                            TAG,
                            "fetchFullTextFromNetwork: WAF blocked link=$link ${htmlOutcome.detail}",
                        )
                        WafChallengeHostRegistry.markBrowserResolutionRequired(link)
                        NetworkFetchAttempt.WafBlocked(
                            detail = htmlOutcome.detail,
                            humanCaptcha = htmlOutcome.humanCaptcha,
                            interstitialHtml = htmlOutcome.interstitialHtml,
                        )
                    }
                    is ArticleHtmlFetchOutcome.BrowserOnly -> {
                        Log.i(TAG, "fetchFullTextFromNetwork: http=${htmlOutcome.httpStatus} browser only link=$link")
                        NetworkFetchAttempt.NeedsBrowserRender
                    }
                    ArticleHtmlFetchOutcome.Failed -> NetworkFetchAttempt.Failed
                    is ArticleHtmlFetchOutcome.Success ->
                        normalizeFetchedPage(link, htmlOutcome)
                            ?.let { NetworkFetchAttempt.Ready(it) }
                            ?: NetworkFetchAttempt.NeedsBrowserRender
                }
            }
        }

    /**
     * OkHttp 抓到的页面怎么变成正文块：打开文章与自动缓存共用这一处，基址与空壳处理不得分叉。
     * 普通页按 `<base>` 文档基址规范化（零块也照样返回，交合并判定走 Readability 兜底）。
     * 客户端渲染空壳只用壳里带的现成正文（JSON-LD / 状态块），过了规范化与质量门才返回；
     * 否则返回 null，表示要浏览器渲染。质量分只在 [mergeAndPersistFullText] 里按标题再比，这里只判能不能用。
     */
    fun normalizeFetchedPage(link: String, page: ArticleHtmlFetchOutcome.Success): NetworkFullTextResult? {
        val shell = page.clientRendered
        val html = if (shell == null) page.bodyHtml else shell.embeddedBodyHtml
        if (html == null) {
            Log.i(TAG, "clientRendered: needs browser render link=$link embedded=false")
            return null
        }
        val result = normalizeHtml(link, html)
        if (shell == null) return result
        if (result.blocks.isNotEmpty() && ArticleContentQualityGate.evaluate(result.blocks, null).rejectReason == null) {
            Log.i(TAG, "clientRendered: embedded article data link=$link blocks=${result.blocks.size}")
            return result
        }
        Log.i(TAG, "clientRendered: needs browser render link=$link embedded=true")
        return null
    }

    /** 网页变正文块只此一处：按 `<base>` 文档基址规范化并解析媒体地址。 */
    private fun normalizeHtml(link: String, html: String): NetworkFullTextResult {
        val documentBase = com.xmankevin.lightspot.data.parser.htmlDocumentBase(html, link)
        val normalizeResult = ArticleContentNormalizer.normalizeFromHtml(html, link)
        val blocks = ArticleContentNormalizer.resolveBlockMediaUrls(normalizeResult.blocks, documentBase)
        return NetworkFullTextResult(html, normalizeResult, blocks)
    }

    /**
     * 旧解析器存下的全文：原网页备份完整时，在本机按当前规则重解析，走与联网同一套质量门与落盘。
     * 备份截断、没有备份或重解析后质量过不了门，返回 null，由调用方照常联网。
     */
    private suspend fun reparseFromBackup(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
        entry: ArticleBlockCacheEntry?,
    ): FullTextMergeOutcome? {
        if (entry == null || !ArticleBlockCachePolicy.canReparseFromBackup(entry)) return null
        val backup = entry.rawContentBackup ?: return null
        val outcome = mergeAndPersistFullText(link, title, currentBlocks, normalizeHtml(link, backup))
        Log.i(
            TAG,
            "reparseFromBackup: link=$link fromVer=${entry.blockVersion} backupLen=${backup.length} " +
                "blocks=${outcome?.blocks?.size ?: 0} saved=${outcome?.savedToCache == true}",
        )
        return outcome
    }

    /**
     * 打开文章 heavyIO：先再读磁盘全文缓存，仍非全文则经 Engine 拉网并按质量门控落盘。
     */
    suspend fun fetchAndMergeFullTextIfNeeded(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
        isFullTextAlready: Boolean,
    ): FullTextFetchAttempt = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("ArticleContentEngine.fetchAndMergeFullTextIfNeeded") {
        if (isFullTextAlready) return@ioSection FullTextFetchAttempt(outcome = null)
        val freshEntry = feedRepository.getArticleBlockCache(link)
        // v14810 bug5：旧版本但全文内容完整 → 迁移升级重存后就地命中，不判 miss 联网
        val freshAction = freshEntry?.let { ArticleBlockCachePolicy.actionFor(it.blockVersion, it.blockJson) }
        if (
            freshEntry != null &&
            freshEntry.isFullTextVersion &&
            freshAction != ArticleBlockCachePolicy.CacheAction.Miss
        ) {
            val parsed = ArticleBlockJson.fromJson(freshEntry.blockJson)
            val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(parsed, link)
            if (resolved.isNotEmpty()) {
                if (freshAction == ArticleBlockCachePolicy.CacheAction.Migrate) {
                    feedRepository.saveArticleBlockCache(
                        link,
                        freshEntry.copy(blockVersion = ARTICLE_BLOCK_CACHE_VERSION),
                    )
                }
                return@ioSection FullTextFetchAttempt(
                    outcome = FullTextMergeOutcome(
                        blocks = resolved,
                        isFullTextVersion = true,
                        savedToCache = false,
                    ),
                )
            }
        }
        reparseFromBackup(link, title, currentBlocks, freshEntry)?.let {
            return@ioSection FullTextFetchAttempt(outcome = it)
        }
        when (val network = fetchFullTextFromNetworkAttempt(link)) {
            is NetworkFetchAttempt.WafBlocked -> FullTextFetchAttempt(
                outcome = null,
                blockedByWaf = true,
                humanCaptcha = network.humanCaptcha,
                interstitialHtml = network.interstitialHtml,
            )
            NetworkFetchAttempt.Failed -> FullTextFetchAttempt(outcome = null)
            NetworkFetchAttempt.NeedsBrowserRender -> FullTextFetchAttempt(outcome = null, needsBrowserRender = true)
            is NetworkFetchAttempt.Ready -> {
                // 原页规范化零块也要进合并判定：那正是 Readability 兜底的场景。
                val outcome = mergeAndPersistFullText(link, title, currentBlocks, network.result)
                FullTextFetchAttempt(
                    outcome = outcome,
                    networkContentReady = outcome != null || network.result.blocks.isNotEmpty(),
                )
            }
        }
    }

    /** 后台补全文：质量更优则落盘并返回新 blocks。 */
    suspend fun mergeAndPersistFullTextIfBetter(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
    ): FullTextFetchAttempt = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("ArticleContentEngine.mergeAndPersistFullTextIfBetter") {
        when (val network = fetchFullTextFromNetworkAttempt(link)) {
            is NetworkFetchAttempt.WafBlocked -> FullTextFetchAttempt(
                outcome = null,
                blockedByWaf = true,
                humanCaptcha = network.humanCaptcha,
                interstitialHtml = network.interstitialHtml,
            )
            NetworkFetchAttempt.Failed -> FullTextFetchAttempt(outcome = null)
            NetworkFetchAttempt.NeedsBrowserRender -> FullTextFetchAttempt(outcome = null, needsBrowserRender = true)
            is NetworkFetchAttempt.Ready -> {
                // 原页规范化零块也要进合并判定：那正是 Readability 兜底的场景。
                val outcome = mergeAndPersistFullText(link, title, currentBlocks, network.result)
                FullTextFetchAttempt(
                    outcome = outcome,
                    networkContentReady = outcome != null || network.result.blocks.isNotEmpty(),
                )
            }
        }
    }

    /**
     * AWS WAF challenge 由同窗 WebView 完成后，把浏览器已解锁的真实 DOM 接回统一规范化与缓存链路。
     */
    suspend fun mergeAndPersistBrowserResolvedFullText(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
        html: String,
    ): FullTextMergeOutcome? = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("ArticleContentEngine.mergeAndPersistBrowserResolvedFullText") {
        if (html.isBlank() || ArticleWafUnlockPolicy.isWafInterstitialDocument(html)) {
            Log.w(TAG, "browserResolvedFullText: rejected challenge/blank html link=$link len=${html.length}")
            ArticleWafObservability.recordBrowserDomInadequate(link, reason = "challenge_blank")
            return@ioSection null
        }
        val resolved = normalizeHtml(link, html)
        if (resolved.blocks.isEmpty()) {
            Log.w(TAG, "browserResolvedFullText: normalize produced no blocks link=$link len=${html.length}")
            ArticleWafObservability.recordBrowserDomInadequate(link, reason = "no_blocks")
            return@ioSection null
        }
        val outcome = mergeAndPersistFullText(
            link = link,
            title = title,
            currentBlocks = currentBlocks,
            network = resolved,
        )
        Log.i(
            TAG,
            "browserResolvedFullText: link=$link htmlLen=${html.length} blocks=${resolved.blocks.size} " +
                "merged=${outcome != null} saved=${outcome?.savedToCache == true}",
        )
        if (outcome == null) {
            ArticleWafObservability.recordBrowserDomInadequate(link, reason = "quality_rejected")
        }
        outcome
    }

    private suspend fun mergeAndPersistFullText(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
        network: NetworkFullTextResult,
    ): FullTextMergeOutcome? {
        val resolved = network.blocks
        val currentQuality = ArticleContentQualityGate.evaluate(currentBlocks, title)
        val pageQuality = ArticleContentQualityGate.evaluate(resolved, title)
        val extracted = readabilityBlocksIfBothFail(
            link = link,
            title = title,
            html = network.html,
            rssQuality = currentQuality,
            pageQuality = pageQuality,
        )
        val chosen = extracted ?: resolved
        val newQuality = if (extracted != null) {
            ArticleContentQualityGate.evaluate(chosen, title)
        } else {
            pageQuality
        }
        val shouldOverwrite = newQuality.rejectReason == null &&
            (
                newQuality.score > currentQuality.score ||
                    (newQuality.score == currentQuality.score && newQuality.textLength >= currentQuality.textLength) ||
                    (newQuality.textLength >= 200 && newQuality.textLength >= currentQuality.textLength * 3 / 2)
                )
        if (!shouldOverwrite) return null
        val blocks = chosen
        val isFullText = true
        feedRepository.saveArticleBlockCache(
            link,
            ArticleBlockCacheEntry(
                blockJson = ArticleBlockJson.toJson(blocks),
                blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                normalizeStatus = when (network.normalizeResult.status) {
                    NormalizeStatus.SUCCESS -> "SUCCESS"
                    NormalizeStatus.PARTIAL -> "PARTIAL"
                    else -> "FAILED"
                },
                normalizeErrorCode = network.normalizeResult.errorCode,
                migratedAt = System.currentTimeMillis(),
                rawContentBackup = network.html.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                isFullTextVersion = isFullText,
                contentSource = "full_fetch",
                qualityScore = newQuality.score,
                rejectReason = newQuality.rejectReason,
            ),
        )
        return FullTextMergeOutcome(
            blocks = blocks,
            isFullTextVersion = isFullText,
            savedToCache = true,
        )
    }

    companion object {
        private const val TAG = "ArticleContentEngine"
    }
}

internal fun readabilityBlocksIfBothFail(
    link: String,
    title: String,
    html: String,
    rssQuality: com.xmankevin.lightspot.data.parser.ArticleContentQualityReport,
    pageQuality: com.xmankevin.lightspot.data.parser.ArticleContentQualityReport,
): List<ArticleBlock>? {
    if (rssQuality.rejectReason == null || pageQuality.rejectReason == null) return null
    val documentBase = com.xmankevin.lightspot.data.parser.htmlDocumentBase(html, link)
    val content = runCatching {
        net.dankito.readability4j.Readability4J(documentBase ?: link, html).parse().content
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
    val normalized = ArticleContentNormalizer.normalizeFromHtml(content, documentBase)
    val blocks = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, documentBase)
    if (blocks.isEmpty()) return null
    val quality = ArticleContentQualityGate.evaluate(blocks, title)
    if (quality.rejectReason != null) return null
    if (quality.score <= rssQuality.score || quality.score <= pageQuality.score) return null
    return blocks
}
