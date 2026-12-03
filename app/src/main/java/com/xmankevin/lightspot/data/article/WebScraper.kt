package com.xmankevin.lightspot.data.article
import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleWafObservability
import com.xmankevin.lightspot.data.article.WafChallengeDetector
import com.xmankevin.lightspot.data.article.WafChallengeHostRegistry
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

import com.xmankevin.lightspot.data.network.WafTokenCookieStore
/** OkHttp 抓取文章 HTML 的结果（含 WAF 识别）。 */
sealed class ArticleHtmlFetchOutcome {
    /** [clientRendered] 非空：这次拿到的是客户端渲染空壳（见 [ClientRenderedShellPolicy]），[bodyHtml] 里没有文章。 */
    data class Success(
        val bodyHtml: String,
        val clientRendered: ClientRenderedPage? = null,
    ) : ArticleHtmlFetchOutcome()
    data class WafBlocked(
        val httpStatus: Int?,
        val wafActionHeader: String?,
        val detail: String,
        val humanCaptcha: Boolean = false,
        val interstitialHtml: String? = null,
    ) : ArticleHtmlFetchOutcome()
    /**
     * 须交浏览器通道试一次：403/429/503（非 WAF 质询）。
     * 仅供用户打开的文章 escalate；自动缓存等后台路径当作失败。
     */
    data class BrowserOnly(val httpStatus: Int) : ArticleHtmlFetchOutcome()
    /**
     * 链接或成功响应的 Content-Type 标明是文件而非网页：禁止当 HTML/`body.string`，也禁止进浏览器通道；
     * 用户打开路径按 [kind] 进文件正文面（PDF 应用内阅读，其它给浏览器入口）。
     */
    data class FileResource(val kind: ArticleFileKind) : ArticleHtmlFetchOutcome()
    data class HttpFailed(val httpStatus: Int) : ArticleHtmlFetchOutcome()
    data object Failed : ArticleHtmlFetchOutcome()
}

internal const val ARTICLE_BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

/**
 * 只为调用方未设置的请求头补默认值。不能使用 addHeader：文章请求已有浏览器 UA 时，
 * 重复 User-Agent 会形成无效浏览器指纹，容易被 AWS WAF 判为自动化流量。
 */
internal fun withDefaultWebHeaders(request: Request): Request {
    val builder = request.newBuilder()
    if (request.header("User-Agent") == null) {
        builder.header("User-Agent", ARTICLE_BROWSER_USER_AGENT)
    }
    if (request.header("Accept") == null) {
        builder.header("Accept", "text/html,application/xhtml+xml")
    }
    if (request.header("Accept-Language") == null) {
        builder.header("Accept-Language", "en-US,en;q=0.9")
    }
    return builder.build()
}

/** 给文章请求附加同一精确 host 的 WAF token；不覆盖调用方已有 Cookie。 */
internal fun withWafTokenCookie(request: Request): Request {
    val wafCookie = WafTokenCookieStore.cookieHeaderFor(request.url.toString()) ?: return request
    val existing = request.header("Cookie")
    if (
        existing
            ?.split(';')
            ?.any { it.substringBefore('=').trim().equals("aws-waf-token", ignoreCase = true) } == true
    ) {
        return request
    }
    val merged = if (existing.isNullOrBlank()) wafCookie else "$existing; $wafCookie"
    return request.newBuilder().header("Cookie", merged).build()
}

object WebScraper {
    private const val TAG = "WebScraper"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(withWafTokenCookie(withDefaultWebHeaders(chain.request())))
        }
        .build()

    /** IT之家：爬取科技资讯列表（失败时回退 RSS） */
    suspend fun scrapeIthome(): List<FeedItem> = withContext(Dispatchers.IO) {
        try {
            val doc = fetchAndParse("https://www.ithome.com/")
            val items = mutableListOf<FeedItem>()
            doc.select("ul.newlist > li, #list ul li, #list .ulblock li, .block li").forEach { li ->
                val linkEl = li.selectFirst("a[href*='ithome.com']")
                val href = linkEl?.attr("abs:href") ?: return@forEach
                if (href.contains("/0/") && href.endsWith(".htm")) {
                    val title = linkEl.text().trim().ifBlank { linkEl.select("font").text().trim() }
                    if (title.isNotBlank()) {
                        val timeEl = li.selectFirst("i")
                        val pubDate = parseIthomeTime(timeEl?.text()?.trim() ?: "")
                        items.add(
                            FeedItem(
                                title = title,
                                link = href,
                                description = "",
                                pubDate = pubDate,
                                source = "IT之家",
                                imageUrl = li.selectFirst("img")?.attr("abs:src")
                            )
                        )
                    }
                }
            }
            // 备选：按日期列表页爬取
            if (items.isEmpty()) {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
                val listDoc = fetchAndParse("https://www.ithome.com/list/$today.html")
                listDoc.select("#list .ulblock li, .block li").forEach { li ->
                    val a = li.selectFirst("a[href*='.htm']")
                    val href = a?.attr("abs:href") ?: return@forEach
                    if (href.contains("/0/")) {
                        val title = (a.selectFirst("font") ?: a).text().trim().ifBlank { a.text().trim() }
                        if (title.isNotBlank()) {
                            val timeText = li.selectFirst("i")?.text()?.trim() ?: ""
                            items.add(
                                FeedItem(
                                    title = title,
                                    link = href,
                                    description = "",
                                    pubDate = parseIthomeTime(timeText),
                                    source = "IT之家",
                                    imageUrl = li.selectFirst("img")?.attr("abs:src")
                                )
                            )
                        }
                    }
                }
            }
            items.distinctBy { it.link }.take(80)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 腾讯新闻科技频道 */
    suspend fun scrapeTencent(): List<FeedItem> = withContext(Dispatchers.IO) {
        try {
            val doc = fetchAndParse("https://new.qq.com/ch/tech/")
            val items = mutableListOf<FeedItem>()
            doc.select("a[href*='qq.com']").forEach { a ->
                val href = a.attr("abs:href")
                if ((href.contains("/rain/") || href.contains("/omn/")) && href.contains("tech")) {
                    val title = a.text().trim()
                    if (title.length in 5..80 && !title.contains("首页") && !title.contains("更多")) {
                        items.add(
                            FeedItem(
                                title = title,
                                link = href,
                                description = "",
                                pubDate = formatNow(),
                                source = "腾讯新闻",
                                imageUrl = a.selectFirst("img")?.attr("abs:src")
                            )
                        )
                    }
                }
            }
            items.distinctBy { it.link }.take(50)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Google News 科技：使用 RSS（HTML 爬取需 JS，RSS 更稳定） */
    suspend fun fetchGoogleNews(): List<FeedItem> = withContext(Dispatchers.IO) {
        try {
            val url = "https://news.google.com/rss/search?q=technology+%E7%A7%91%E6%8A%80&hl=zh-CN&gl=CN&ceid=CN:zh-Hans"
            val body = client.newCall(
                Request.Builder().url(url)
                    .addHeader("User-Agent", "LightSpot/1.0")
                    .build()
            ).execute().body.string()
            parseGoogleRss(body)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchAndParse(url: String) =
        Jsoup.parse(client.newCall(Request.Builder().url(url).build()).execute().body.string(), url)

    /**
     * 抓取单篇文章正文 HTML（用于 RSS 无图或正文缺失时补全）。
     * 按文章 URL 解析 Origin 并附加 Referer/User-Agent，不绑定具体 RSS 源。
     * 区分 WAF 拦截、只能浏览器打开、客户端渲染空壳与其它失败；页面怎么变成正文块统一走
     * [ArticleContentEngine.normalizeFetchedPage]。
     */
    suspend fun fetchArticleHtmlOutcome(articleUrl: String): ArticleHtmlFetchOutcome =
        withContext(Dispatchers.IO) {
            var reusingWafToken = false
            runCatching {
                // 链接本身就是文件：不发请求，按类型进文件正文面
                if (ArticleWafUnlockPolicy.isPdfArticleUrl(articleUrl)) {
                    Log.i(TAG, "fetchArticleHtml: direct PDF url=$articleUrl → FileResource")
                    return@withContext ArticleHtmlFetchOutcome.FileResource(ArticleFileKind.PDF)
                }
                if (ArticleWafUnlockPolicy.isDirectNonHtmlArticleUrl(articleUrl)) {
                    Log.i(TAG, "fetchArticleHtml: direct non-HTML url=$articleUrl → FileResource")
                    return@withContext ArticleHtmlFetchOutcome.FileResource(ArticleFileKind.UNSUPPORTED)
                }
                val origin = UrlOriginUtil.urlOrigin(articleUrl)
                val request = withWafTokenCookie(
                    Request.Builder().url(articleUrl).apply {
                        if (origin != null) {
                            addHeader("Referer", origin)
                            header("User-Agent", ARTICLE_BROWSER_USER_AGENT)
                        }
                    }.build(),
                )
                reusingWafToken = request.header("Cookie")
                    ?.split(';')
                    ?.any { it.substringBefore('=').trim().equals("aws-waf-token", ignoreCase = true) } == true
                if (reusingWafToken) ArticleWafObservability.recordCookieReuseAttempt(articleUrl)
                client.newCall(request).execute().use { response ->
                    val status = response.code
                    val wafAction = response.header(WafChallengeDetector.HEADER_WAF_ACTION)
                        ?: response.header("X-Amzn-Waf-Action")
                        ?: response.header(WafChallengeDetector.HEADER_CF_MITIGATED)
                    val contentType = response.header("Content-Type")
                    // 成功响应才按 Content-Type 认文件；错误页即便不是 HTML 也走下面的状态码判定
                    if (response.isSuccessful && ArticleWafUnlockPolicy.isNonHtmlContentType(contentType)) {
                        val kind = if (ArticleWafUnlockPolicy.isPdfContentType(contentType)) {
                            ArticleFileKind.PDF
                        } else {
                            ArticleFileKind.UNSUPPORTED
                        }
                        Log.i(
                            TAG,
                            "fetchArticleHtml: file Content-Type=$contentType url=$articleUrl → FileResource($kind)",
                        )
                        // 不读 body：避免把 PDF / 音视频等二进制整段塞进字符串
                        return@withContext ArticleHtmlFetchOutcome.FileResource(kind)
                    }
                    val rawBody = response.body.string()
                    if (ArticleWafUnlockPolicy.isNetworkChallengeResponse(status, wafAction, rawBody)) {
                        ArticleWafObservability.recordChallengeDetected(articleUrl)
                        if (reusingWafToken) ArticleWafObservability.recordCookieReuseRejected(articleUrl)
                        // 已回灌 token 仍被拦截，说明它已过期或源站作废；清掉后由现有 WebView 通道重解。
                        WafTokenCookieStore.clear(articleUrl)
                        val detail =
                            "status=$status wafAction=${wafAction ?: "-"} bodyLen=${rawBody.length}"
                        Log.w(TAG, "fetchArticleHtml: WAF challenge blocked url=$articleUrl $detail")
                        val humanCaptcha = WafChallengeDetector.looksLikeHumanCaptchaResponse(
                            wafActionHeader = wafAction,
                            body = rawBody,
                        )
                        if (humanCaptcha) {
                            WafChallengeHostRegistry.markHumanCaptcha(articleUrl)
                        }
                        return@withContext ArticleHtmlFetchOutcome.WafBlocked(
                            httpStatus = status,
                            wafActionHeader = wafAction,
                            detail = detail,
                            humanCaptcha = humanCaptcha,
                            interstitialHtml = ArticleWafUnlockPolicy.interstitialHtmlForVisibleChallenge(
                                humanCaptcha = humanCaptcha,
                                rawBody = rawBody,
                            ),
                        )
                    }
                    if (!response.isSuccessful) {
                        if (reusingWafToken) ArticleWafObservability.recordCookieReuseOtherFailure(articleUrl)
                        Log.w(TAG, "fetchArticleHtml: HTTP $status url=$articleUrl")
                        if (ClientRenderedShellPolicy.isBrowserOnlyHttpStatus(status)) {
                            return@withContext ArticleHtmlFetchOutcome.BrowserOnly(status)
                        }
                        if (JavaScriptShellBodyPolicy.opensOriginalPageImmediately(status, hasReadableHtml = false)) {
                            return@withContext ArticleHtmlFetchOutcome.HttpFailed(status)
                        }
                        return@withContext ArticleHtmlFetchOutcome.Failed
                    }
                    if (rawBody.isBlank()) {
                        if (reusingWafToken) ArticleWafObservability.recordCookieReuseOtherFailure(articleUrl)
                        Log.w(TAG, "fetchArticleHtml: empty body url=$articleUrl")
                        return@withContext ArticleHtmlFetchOutcome.Failed
                    }
                    val documentBase = com.xmankevin.lightspot.data.parser.htmlDocumentBase(rawBody, articleUrl)
                        ?: articleUrl
                    val parsedDocument = Jsoup.parse(rawBody, articleUrl)
                    val parsedBody = parsedDocument.body().html()
                    fun withBaseTag(html: String) = "<base href=\"${documentBase.replace("\"", "")}\">$html"
                    val bodyHtml = withBaseTag(parsedBody)
                    if (ArticleWafUnlockPolicy.isWafInterstitialDocument(bodyHtml)) {
                        ArticleWafObservability.recordChallengeDetected(articleUrl)
                        if (reusingWafToken) ArticleWafObservability.recordCookieReuseRejected(articleUrl)
                        WafTokenCookieStore.clear(articleUrl)
                        Log.w(TAG, "fetchArticleHtml: challenge HTML after parse url=$articleUrl")
                        val humanCaptcha = WafChallengeDetector.looksLikeHumanCaptchaResponse(
                            wafActionHeader = wafAction,
                            body = bodyHtml,
                        )
                        if (humanCaptcha) {
                            WafChallengeHostRegistry.markHumanCaptcha(articleUrl)
                        }
                        return@withContext ArticleHtmlFetchOutcome.WafBlocked(
                            httpStatus = status,
                            wafActionHeader = wafAction,
                            detail = "parsed_body_challenge bodyLen=${bodyHtml.length}",
                            humanCaptcha = humanCaptcha,
                            interstitialHtml = ArticleWafUnlockPolicy.interstitialHtmlForVisibleChallenge(
                                humanCaptcha = humanCaptcha,
                                rawBody = rawBody,
                            ),
                        )
                    }
                    if (parsedBody.isBlank()) {
                        if (reusingWafToken) ArticleWafObservability.recordCookieReuseOtherFailure(articleUrl)
                        return@withContext ArticleHtmlFetchOutcome.Failed
                    }
                    if (reusingWafToken) {
                        ArticleWafObservability.recordCookieReuseSuccess(articleUrl)
                    } else {
                        // 无 token 也能直取，说明该精确 host 当前不再需要 WAF 门控。
                        WafChallengeHostRegistry.clearBrowserResolutionRequired(articleUrl)
                    }
                    ArticleHtmlFetchOutcome.Success(
                        bodyHtml = bodyHtml,
                        clientRendered = ClientRenderedShellPolicy.inspect(parsedDocument, ::withBaseTag),
                    )
                }
            }.getOrElse { e ->
                if (reusingWafToken) ArticleWafObservability.recordCookieReuseOtherFailure(articleUrl)
                Log.w(TAG, "fetchArticleHtml: failed url=$articleUrl", e)
                ArticleHtmlFetchOutcome.Failed
            }
        }

    private fun parseIthomeTime(s: String): String {
        if (s.isBlank()) return formatNow()
        return try {
            // 格式如 "01-29" 或 "09 : 56"
            val clean = s.replace(" ", "").replace("&hairsp;", "").replace("&thinsp;", "")
            val (month, day) = clean.split("-").take(2).map { it.toIntOrNull() ?: return@parseIthomeTime formatNow() }
            val (h, m) = clean.split(":").take(2).map { it.toIntOrNull() ?: 0 }
            val cal = Calendar.getInstance()
            cal.set(Calendar.MONTH, month - 1)
            cal.set(Calendar.DAY_OF_MONTH, day)
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(cal.time)
        } catch (_: Exception) {
            formatNow()
        }
    }

    private fun parseGoogleRss(xml: String): List<FeedItem> {
        val items = mutableListOf<FeedItem>()
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        doc.select("item").forEach { item ->
            val title = item.selectFirst("title")?.text() ?: return@forEach
            val link = item.selectFirst("link")?.text() ?: return@forEach
            val pubDate = item.selectFirst("pubDate")?.text() ?: formatNow()
            val desc = item.selectFirst("description")?.text() ?: ""
            val imgUrl = org.jsoup.Jsoup.parse(desc).selectFirst("img")?.attr("src")
            items.add(
                FeedItem(
                    title = title,
                    link = link,
                    description = org.jsoup.Jsoup.parse(desc).text(),
                    pubDate = pubDate,
                    source = "Google News",
                    imageUrl = imgUrl
                )
            )
        }
        return items.take(50)
    }

    private fun formatNow() =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Calendar.getInstance().time)
}
