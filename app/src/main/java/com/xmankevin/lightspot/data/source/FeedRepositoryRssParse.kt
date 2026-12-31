package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import android.util.Log
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.StringReader
import java.nio.charset.Charset
import kotlin.coroutines.cancellation.CancellationException

internal suspend fun FeedRepository.fetchFeedKotlin(
    url: String,
    source: String,
    feedUrlForRss: String? = null,
): FeedSourceFetchOutcome {
        val reqBuilder = Request.Builder().url(url)
            .addHeader("User-Agent", "LightSpot/1.0 (Android; Tech News Aggregator)")
        RssConditionalGetPolicy.applyTo(reqBuilder, rssConditionalGetStore.get(url))
        val req = reqBuilder.build()
        val payload = client.newCall(req).awaitRead { response ->
            RssHttpPayload(
                code = response.code,
                bytes = if (response.isSuccessful) response.body.bytes() else null,
                charset = response.body.contentType()?.charset(Charsets.UTF_8),
                validators = RssConditionalGetPolicy.validatorsFromResponse(
                    response.header("ETag"),
                    response.header("Last-Modified"),
                ),
            )
        }
        if (RssConditionalGetPolicy.isNotModified(payload.code)) {
            Log.i(FeedRepository.TAG, "fetchFeed not modified: source=$source, url=$url")
            return FeedSourceFetchOutcome.Ok(emptyList())
        }
        if (payload.bytes == null) {
            Log.w(FeedRepository.TAG, "fetchFeed HTTP ${payload.code}: source=$source, url=$url")
            return FeedSourceFetchOutcome.Failed
        }
        val xml = decodeRssBytes(payload.bytes, payload.charset)
            ?: return FeedSourceFetchOutcome.Failed
        // JSON Feed 里的裸 & 是合法字符，只有 XML 才清洗。
        val sanitized = if (xml.trimStart().startsWith("{")) xml else sanitizeRssXmlBareAmpersands(xml)
        if (sanitized != xml) {
            Log.w(FeedRepository.TAG, "fetchFeed: sanitized bare '&' in RSS XML, source=$source, url=$url")
        }
        val items = try {
            parseRss(sanitized, source, feedUrlForRss)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(FeedRepository.TAG, "parseRss failed: source=$source, url=$url, type=${e.javaClass.simpleName}, message=${e.message}", e)
            return FeedSourceFetchOutcome.Failed
        }
        payload.validators?.let { rssConditionalGetStore.put(url, it) }
        return FeedSourceFetchOutcome.Ok(items)
    }

/** 一次 RSS 响应里要用到的内容。HTTP 不成功时 [bytes] 为 null。 */
private data class RssHttpPayload(
    val code: Int,
    val bytes: ByteArray?,
    val charset: Charset?,
    val validators: RssConditionalValidators?,
)

/**
 * 发请求并在 OkHttp 回调线程里用 [read] 读完响应，读完即关。
 * 取消覆盖到响应体读取：等响应头或读正文途中被取消，都会立刻断开连接。
 */
internal suspend fun <T> Call.awaitRead(read: (Response) -> T): T =
    suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use(read) }
                    if (cont.isActive) cont.resumeWith(result)
                }
            },
        )
    }

    /** 按 Content-Type → XML 声明 encoding → UTF-8 → GBK 顺序解码 RSS 字节，兼容中文站 GBK/GB2312。 */
internal fun FeedRepository.decodeRssBytes(bytes: ByteArray, contentTypeCharset: Charset?): String? {
        if (contentTypeCharset != null) return String(bytes, contentTypeCharset)
        val headLen = minOf(256, bytes.size)
        val head = String(bytes, 0, headLen, Charsets.US_ASCII)
        val enc = Regex("""encoding\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)?.lowercase()
        val charset = when (enc) {
            "gbk", "gb2312" -> try { Charset.forName("GBK") } catch (_: Exception) { Charsets.UTF_8 }
            else -> Charsets.UTF_8
        }
        return try {
            String(bytes, charset)
        } catch (_: Exception) {
            try { String(bytes, Charsets.UTF_8) } catch (_: Exception) { null }
        }
    }

internal suspend fun parseRss(xml: String, source: String, feedUrl: String? = null): List<FeedItem> {
        val trimmed = xml.trimStart()
        if (trimmed.startsWith("{")) return RssJsonFeedEngine.parse(trimmed, source, feedUrl)
        if (rssRootLocalName(xml).equals("RDF", true)) {
            return RssLibrarySupplementEngine.rdfItems(xml, source, feedUrl)
        }
        val rootTag = rssRootLocalName(xml)
        if (rootTag == null || (!rootTag.equals("rss", true) && !rootTag.equals("feed", true))) {
            Log.w(FeedRepository.TAG, "parseRss: not RSS/Atom (no root tag), source=$source, head=${xml.take(200)}")
            return emptyList()
        }
        val items = if (rootTag.equals("feed", true)) {
            parseAtom(xml, source, feedUrl)
        } else {
            parseRss20(xml, source, feedUrl)
        }
        return if (rootTag.equals("feed", true)) {
            RssLibrarySupplementEngine.fillMissingAtomCovers(xml, items)
        } else {
            items
        }
    }

internal fun parseAtom(xml: String, source: String, feedUrl: String? = null): List<FeedItem> {
        val items = mutableListOf<FeedItem>()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var current = mutableMapOf<String, String>()
        var tag = ""
        var contentDepth = 0
        var contentBuffer: StringBuilder? = null
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    if (contentDepth > 0) {
                        contentDepth++
                        if (contentBuffer != null && name != "content" && name != "summary") {
                            contentBuffer.append("<").append(name)
                            for (i in 0 until parser.attributeCount) {
                                contentBuffer.append(" ").append(parser.getAttributeName(i))
                                    .append("=\"").append(parser.getAttributeValue(i)?.replace("\"", "&quot;") ?: "").append("\"")
                            }
                            contentBuffer.append(">")
                        }
                    } else if (name.equals("entry", true)) {
                        current.clear()
                        tag = name
                    } else if (name.equals("link", true)) {
                        tag = name
                        val href = parser.getAttributeValue(null, "href")
                        val rel = parser.getAttributeValue(null, "rel")
                        val type = parser.getAttributeValue(null, "type")
                        if (rel.equals("enclosure", true)) {
                            if (href != null && current["image_url"] == null && rssEnclosureIsImage(type)) {
                                current["image_url"] = href
                            }
                        } else if (href != null && current["link"].isNullOrBlank()) {
                            current["link"] = href
                        }
                    } else if (name.equals("content", true) || name.equals("summary", true)) {
                        tag = name
                        if (current["description"].isNullOrBlank()) {
                            contentDepth = 1
                            contentBuffer = StringBuilder()
                        }
                    } else {
                        tag = name
                    }
                    if (contentDepth == 0) {
                        val imgUrl = parser.getAttributeValue(null, "url")
                        if (imgUrl != null && current["image_url"] == null &&
                            (name.equals("content", true) || name.equals("thumbnail", true) ||
                             name.equals("media:content", true) || name.equals("media:thumbnail", true))
                        ) {
                            current["image_url"] = imgUrl
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.trim()
                    if (contentDepth > 0 && contentBuffer != null) {
                        contentBuffer.append(text)
                    } else if (text.isNotEmpty()) {
                        when {
                            tag.equals("title", true) -> current["title"] = decodeHtmlEntities(text)
                            tag.equals("link", true) && current["link"].isNullOrBlank() -> current["link"] = text
                            tag.equals("summary", true) || tag.equals("content", true) -> {
                                if (current["description"].isNullOrBlank()) {
                                    applyDescriptionToCurrent(current, text)
                                }
                            }
                            tag.equals("published", true) || tag.equals("updated", true) ->
                                if (current["pub_date"].isNullOrBlank()) current["pub_date"] = text
                        }
                    }
                }
                XmlPullParser.CDSECT -> {
                    val text = parser.text.trim()
                    if (contentDepth > 0 && contentBuffer != null) {
                        contentBuffer.append(text)
                    } else if (text.isNotEmpty() && (tag.equals("summary", true) || tag.equals("content", true))) {
                        if (current["description"].isNullOrBlank()) {
                            applyDescriptionToCurrent(current, text)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name
                    if (contentDepth > 0) {
                        if (contentDepth == 1 && (name.equals("content", true) || name.equals("summary", true))) {
                            val collected = contentBuffer?.toString()?.trim()
                            if (!collected.isNullOrBlank()) {
                                applyDescriptionToCurrent(current, collected)
                            }
                            contentDepth = 0
                            contentBuffer = null
                        } else {
                            contentDepth--
                            if (contentBuffer != null && contentDepth >= 1) {
                                contentBuffer.append("</").append(name).append(">")
                            }
                        }
                    }
                    if (contentDepth == 0 && name.equals("entry", true)) {
                        feedItemFromCurrent(current, source, feedUrl)?.let { items.add(it) }
                    }
                    if (contentDepth == 0) tag = ""
                }
                else -> {}
            }
            eventType = parser.next()
        }
        return items
    }

internal fun applyDescriptionToCurrent(current: MutableMap<String, String>, text: String) {
        current["description_raw"] = text
        current["description"] = stripHtml(text)
        current["description_html"] = text
        val allUrls = extractImageSrcs(text)
        if (current["image_url"] == null && allUrls.isNotEmpty()) {
            current["image_url"] = allUrls.first()
        }
        if (allUrls.isNotEmpty()) {
            current["image_urls"] = allUrls.joinToString("\u0001")
        }
    }

internal fun parseRss20HandleText(
        current: MutableMap<String, String>,
        tag: String,
        text: String,
    ) {
        when {
            tag.equals("title", true) -> current["title"] = decodeHtmlEntities(text)
            tag.equals("link", true) -> current["link"] = text
            tag.equals("description", true) || tag.endsWith("encoded", true) ||
                tag.equals("content", true) -> {
                if (current["description"].isNullOrBlank() || tag.endsWith("encoded", true)) {
                    applyDescriptionToCurrent(current, text)
                }
            }
            tag.equals("pubdate", true) || tag.equals("pubDate", true) ||
                tag.equals("dc:date", true) || tag.equals("published", true) ||
                tag.equals("updated", true) ->
                if (current["pub_date"].isNullOrBlank()) current["pub_date"] = text
        }
    }

internal fun parseRss20(xml: String, source: String, feedUrl: String? = null): List<FeedItem> {
        val items = mutableListOf<FeedItem>()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var current = mutableMapOf<String, String>()
        var tag = ""
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name
                    if (tag.equals("item", true)) current.clear()
                    if (tag.equals("enclosure", true)) {
                        val u = parser.getAttributeValue(null, "url")
                        val type = parser.getAttributeValue(null, "type")
                        if (u != null && rssEnclosureIsImage(type)) {
                            current["image_url"] = u
                        }
                    }
                    val imgUrl = parser.getAttributeValue(null, "url")
                    if (imgUrl != null && current["image_url"] == null &&
                        (tag.equals("content", true) || tag.equals("thumbnail", true) ||
                         tag.equals("media:content", true) || tag.equals("media:thumbnail", true))
                    ) {
                        current["image_url"] = imgUrl
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.trim()
                    if (text.isEmpty()) { eventType = parser.next(); continue }
                    parseRss20HandleText(current, tag, text)
                }
                XmlPullParser.CDSECT -> {
                    val text = parser.text.trim()
                    if (text.isNotEmpty()) parseRss20HandleText(current, tag, text)
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", true)) {
                        feedItemFromCurrent(current, source, feedUrl)?.let { items.add(it) }
                    }
                    tag = ""
                }
                else -> {}
            }
            eventType = parser.next()
        }
        return items
    }

internal fun decodeHtmlEntities(text: String): String =
        HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()

internal fun feedItemFromCurrent(
    current: Map<String, String>,
    source: String,
    feedUrl: String?,
): FeedItem? {
    val title = current["title"] ?: ""
    val link = current["link"] ?: ""
    if (title.isEmpty() && link.isEmpty()) return null
    val html = current["description_html"]
    val raw = current["image_urls"]
        ?.split('\u0001')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    val resolved = resolveRssImageUrls(html, link, raw)
    val base = rssDocumentBase(html, link)
    val cover = current["image_url"]?.let { resolveRssImageUrl(it, base, link) } ?: resolved.firstOrNull()
    return FeedItem(
        title = decodeHtmlEntities(title),
        link = link,
        description = current["description"] ?: "",
        pubDate = current["pub_date"] ?: "",
        source = source,
        imageUrl = cover,
        imageUrls = resolved,
        descriptionHtml = html,
        sourceUrl = feedUrl,
    )
}

internal fun stripHtml(html: String): String {
        var h = html
            .replace(Regex("</p>|</div>|</h[1-6]>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        h = h.replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ").replace("&amp;", "&")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return h
    }
