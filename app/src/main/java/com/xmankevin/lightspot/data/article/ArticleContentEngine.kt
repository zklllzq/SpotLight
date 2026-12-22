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
        /** 5xx 且没有可读正文：用户打开时直接渲染原网页，不先给提示。 */
        val openOriginalPage: Boolean = false,
        /** 链接是文件：进文件正文面，不入浏览器通道。 */
        val fileKind: ArticleFileKind? = null,
        /** 请求失败和请求成功但没有正文是不同的结束原因。 */
        val fetchFailed: Boolean = false,
    )

    private val networkFetchMutexByLink = ConcurrentHashMap<String, Mutex>()

    /** 打开文章时会话预加载与页面补全文前后脚各抓一次；排在后面的直接用前一次的确定结果。 */
    private val recentNetworkAttempts = RecentNetworkAttemptCache<NetworkFetchAttempt>(RECENT_NETWORK_ATTEMPT_REUSE_MS)

    private sealed class NetworkFetchAttempt {
        data class Ready(val result: NetworkFullTextResult) : NetworkFetchAttempt()
        data class WafBlocked(
            val detail: String,
            val humanCaptcha: Boolean = false,
            val interstitialHtml: String? = null,
        ) : NetworkFetchAttempt()
        /** 客户端渲染空壳（壳里没有可用的现成正文），或 OkHttp 被拒但真浏览器可能放行。 */
        data object NeedsBrowserRender : NetworkFetchAttempt()
        /** 文件而非网页：禁止 WebView tip→失败。 */
        data class FileResource(val kind: ArticleFileKind) : NetworkFetchAttempt()
        data class HttpFailed(val httpStatus: Int) : NetworkFetchAttempt()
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
            recentNetworkAttempts.get(link)?.let { reused ->
                Log.i(TAG, "fetchFullTextFromNetwork: reuse recent ${reused::class.simpleName} link=$link")
                return@withLock reused
            }
            fetchFullTextFromNetworkUncached(link).also { attempt ->
                // 拦截 / 要浏览器渲染 / 失败不复用：解锁或换通道后的重试必须重新联网。
                if (attempt is NetworkFetchAttempt.Ready || attempt is NetworkFetchAttempt.FileResource) {
                    recentNetworkAttempts.put(link, attempt)
                }
            }
        }

    private suspend fun fetchFullTextFromNetworkUncached(link: String): NetworkFetchAttempt =
        withContext(Dispatchers.IO) {
            // 用户打开路径禁止 skip OkHttp：必须再打一次才能拿到人机插页 HTML。
            // 自动缓存对已知人机 host 在上游就禁入队，不会走到这里。
            // 有可复用 token 时仍走 OkHttp（带 cookie）；无人机插页的「空弹窗」是此前 skip 的根因。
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
                is ArticleHtmlFetchOutcome.FileResource -> {
                    Log.i(TAG, "fetchFullTextFromNetwork: file ${htmlOutcome.kind} link=$link")
                    NetworkFetchAttempt.FileResource(htmlOutcome.kind)
                }
                is ArticleHtmlFetchOutcome.HttpFailed -> NetworkFetchAttempt.HttpFailed(htmlOutcome.httpStatus)
                ArticleHtmlFetchOutcome.Failed -> NetworkFetchAttempt.Failed
                is ArticleHtmlFetchOutcome.Success ->
                    normalizeFetchedPage(link, htmlOutcome)
                        ?.let { NetworkFetchAttempt.Ready(it) }
                        ?: NetworkFetchAttempt.NeedsBrowserRender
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
        if (shell == null) {
            if (JavaScriptShellBodyPolicy.blocksAreOnlyShell(result.blocks)) return null
            return result
        }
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
        if (isFullTextAlready && ArticleWafUnlockPolicy.isCompleteDisplayedBody(currentBlocks, title)) {
            return@ioSection FullTextFetchAttempt(outcome = null)
        }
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
            if (ArticleBodyReadabilityPolicy.hasContent(resolved, title) &&
                !JavaScriptShellBodyPolicy.blocksAreOnlyShell(resolved) &&
                ArticleWafUnlockPolicy.isCompleteDisplayedBody(resolved, title)
            ) {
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
            is NetworkFetchAttempt.HttpFailed -> FullTextFetchAttempt(outcome = null, openOriginalPage = true)
            NetworkFetchAttempt.Failed -> FullTextFetchAttempt(outcome = null, fetchFailed = true)
            NetworkFetchAttempt.NeedsBrowserRender -> FullTextFetchAttempt(outcome = null, needsBrowserRender = true)
            is NetworkFetchAttempt.FileResource -> FullTextFetchAttempt(outcome = null, fileKind = network.kind)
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
            is NetworkFetchAttempt.HttpFailed -> FullTextFetchAttempt(outcome = null, openOriginalPage = true)
            NetworkFetchAttempt.Failed -> FullTextFetchAttempt(outcome = null, fetchFailed = true)
            NetworkFetchAttempt.NeedsBrowserRender -> FullTextFetchAttempt(outcome = null, needsBrowserRender = true)
            is NetworkFetchAttempt.FileResource -> FullTextFetchAttempt(outcome = null, fileKind = network.kind)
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
        if (html.isBlank() ||
            ArticleWafUnlockPolicy.isWafInterstitialDocument(html) ||
            ArticleWafUnlockPolicy.isClientRenderDiagnosticShell(html) ||
            ArticleWafUnlockPolicy.isOriginErrorDocument(html)
        ) {
            val reason = when {
                html.isBlank() || ArticleWafUnlockPolicy.isWafInterstitialDocument(html) -> "challenge_blank"
                ArticleWafUnlockPolicy.isOriginErrorDocument(html) -> "origin_error"
                else -> "diagnostic_shell"
            }
            Log.w(TAG, "browserResolvedFullText: rejected $reason html link=$link len=${html.length}")
            ArticleWafObservability.recordBrowserDomInadequate(link, reason = reason)
            return@ioSection null
        }
        val resolved = normalizeHtml(link, html)
        if (resolved.blocks.isNotEmpty() && !ArticleProsePolicy.isArticleBody(resolved.blocks)) {
            Log.i(
                TAG,
                "browserResolvedFullText: not article prose link=$link blocks=${resolved.blocks.size}",
            )
            ArticleWafObservability.recordBrowserDomInadequate(link, reason = "not_prose")
            return@ioSection null
        }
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
        ) ?: if (
            JavaScriptShellBodyPolicy.blocksAreOnlyShell(currentBlocks) &&
            !JavaScriptShellBodyPolicy.blocksAreOnlyShell(resolved.blocks)
        ) {
            mergeAndPersistFullText(link, title, emptyList(), resolved)
        } else {
            null
        }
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
        if (JavaScriptShellBodyPolicy.blocksAreOnlyShell(chosen)) return null
        val blocks = chosen
        val isFullText = ArticleWafUnlockPolicy.isCompleteDisplayedBody(blocks, title)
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
        private const val RECENT_NETWORK_ATTEMPT_REUSE_MS = 5_000L
    }
}

/** 按链接留最近一次结果，超过 [windowMs] 即作废；写入时顺手清掉过期项，避免整页正文常驻内存。 */
internal class RecentNetworkAttemptCache<T : Any>(
    private val windowMs: Long,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private class Entry<T>(val value: T, val atMs: Long)

    private val entries = ConcurrentHashMap<String, Entry<T>>()

    fun get(link: String): T? {
        val entry = entries[link] ?: return null
        if (nowMs() - entry.atMs <= windowMs) return entry.value
        entries.remove(link, entry)
        return null
    }

    fun put(link: String, value: T) {
        val now = nowMs()
        entries.entries.removeIf { now - it.value.atMs > windowMs }
        entries[link] = Entry(value, now)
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
