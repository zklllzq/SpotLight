package com.xmankevin.lightspot.data.source

import com.prof18.rssparser.RssParser
import com.prof18.rssparser.model.RssChannel
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.htmlDocumentBase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URI

internal fun rssEnclosureIsImage(type: String?): Boolean {
    val mime = type?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (mime.startsWith("audio/") || mime.startsWith("video/")) return false
    if (mime.isEmpty() || mime.startsWith("image/")) return true
    return false
}

/** RSS 正文里相对图片的基准：正文声明了 `<base href>` 按它，否则按文章链接；与打开文章后的解析同一口径。 */
internal fun rssDocumentBase(html: String?, articleLink: String): String? =
    htmlDocumentBase(html.orEmpty(), articleLink.takeIf { it.isNotBlank() })

internal fun resolveRssImageUrls(html: String?, articleLink: String, raw: List<String>): List<String> {
    val base = rssDocumentBase(html, articleLink)
    return raw.mapNotNull { resolveRssImageUrl(it, base, articleLink) }
        .distinct()
        .take(16)
}

internal fun resolveRssImageUrl(raw: String, baseHref: String?, articleLink: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.startsWith("data:", ignoreCase = true)) return null
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    val base = baseHref?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        ?: articleLink.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        ?: return null
    return try {
        val resolved = URI(base).resolve(trimmed).toString()
        resolved.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    } catch (_: Exception) {
        null
    }
}

internal fun rssRootLocalName(xml: String): String? {
    val withoutDecl = xml.replace(Regex("""<\?xml\b[^>]*\?>"""), "")
        .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
    val name = Regex("""<([A-Za-z0-9_.:-]+)""").find(withoutDecl.trimStart())?.groupValues?.getOrNull(1)
        ?: return null
    return name.substringAfter(':')
}

internal object RssJsonFeedEngine {
    /** JSON Feed 根对象的 `title`；不是 JSON Feed 时返回 null。 */
    fun title(text: String): String? {
        val root = rootOrNull(text) ?: return null
        return root["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun rootOrNull(text: String) =
        runCatching { LightSpotJsonEngine.lenient.parseToJsonElement(text).jsonObject }.getOrNull()
            ?.takeIf { it["version"]?.jsonPrimitive?.contentOrNull.orEmpty().contains("jsonfeed.org/version/1") }

    fun parse(text: String, source: String, feedUrl: String?): List<FeedItem> {
        val root = rootOrNull(text) ?: return emptyList()
        val items = root["items"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { element ->
            val item = element.jsonObject
            val link = item["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifEmpty { item["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty() }
            val title = item["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty() && link.isEmpty()) return@mapNotNull null
            val html = item["content_html"]?.jsonPrimitive?.contentOrNull
            val textBody = item["content_text"]?.jsonPrimitive?.contentOrNull
                ?: item["summary"]?.jsonPrimitive?.contentOrNull
                ?: html
            val rawImages = buildList {
                item["image"]?.jsonPrimitive?.contentOrNull?.let { add(it) }
                item["banner_image"]?.jsonPrimitive?.contentOrNull?.let { add(it) }
                html?.let { addAll(extractImageSrcs(it)) }
            }
            val resolved = resolveRssImageUrls(html, link, rawImages)
            FeedItem(
                title = title,
                link = link,
                description = textBody?.let { stripHtml(it) }.orEmpty(),
                pubDate = item["date_published"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                source = source,
                imageUrl = resolved.firstOrNull(),
                imageUrls = resolved,
                descriptionHtml = html?.takeIf { it.isNotBlank() },
                sourceUrl = feedUrl,
            )
        }
    }
}

internal fun extractImageSrcs(html: String): List<String> {
    return Regex("""<img\b[^>]*src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .findAll(html)
        .mapNotNull { it.groupValues.getOrNull(1)?.trim()?.takeIf { url -> url.isNotEmpty() && !url.startsWith("data:", true) } }
        .toList()
}

internal object RssLibrarySupplementEngine {
    suspend fun rdfItems(xml: String, source: String, feedUrl: String?): List<FeedItem> {
        val channel = parseOrNull(xml) ?: return emptyList()
        return channel.items.mapNotNull { item ->
            val link = item.link?.trim().orEmpty()
            val title = item.title?.trim().orEmpty()
            if (title.isEmpty() && link.isEmpty()) return@mapNotNull null
            val html = acceptableHtml(xml, item.content ?: item.description)
            val rawImages = buildList {
                item.image?.let { add(it) }
                html?.let { addAll(extractImageSrcs(it)) }
            }
            val resolved = resolveRssImageUrls(html, link, rawImages)
            FeedItem(
                title = title,
                link = link,
                description = html?.let { stripHtml(it) }.orEmpty(),
                pubDate = item.pubDate.orEmpty(),
                source = source,
                imageUrl = resolved.firstOrNull(),
                imageUrls = resolved,
                descriptionHtml = html,
                sourceUrl = feedUrl,
            )
        }
    }

    suspend fun fillMissingAtomCovers(xml: String, items: List<FeedItem>): List<FeedItem> {
        if (!rssRootLocalName(xml).equals("feed", true)) return items
        if (items.none { it.imageUrl.isNullOrBlank() }) return items
        val hasMedia = xml.contains("media:thumbnail") || xml.contains("yt:videoId") || xml.contains("itunes:image")
        if (!hasMedia) return items
        val channel = parseOrNull(xml) ?: return items
        val covers = channel.items.mapNotNull { item ->
            val link = item.link?.trim().orEmpty()
            val image = item.image?.trim().orEmpty()
            if (link.isEmpty() || image.isEmpty()) null else link to image
        }.toMap()
        return items.map { item ->
            if (!item.imageUrl.isNullOrBlank()) item
            else {
                val cover = covers[item.link]?.let { resolveRssImageUrl(it, null, item.link) }
                if (cover.isNullOrBlank()) item else item.copy(imageUrl = cover)
            }
        }
    }

    private suspend fun parseOrNull(xml: String): RssChannel? = try {
        RssParser().parse(xml)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun acceptableHtml(rawXml: String, html: String?): String? {
        if (html.isNullOrBlank()) return null
        val washed = rawXml.contains("<![CDATA[") && html.contains("&lt;") && !rawXml.contains(html)
        return if (washed) null else html
    }
}

internal object RssFeedDiscoveryPolicy {
    fun normalizeInput(raw: String): String {
        val trimmed = raw.trim()
        val rest = when {
            trimmed.startsWith("feeds://", ignoreCase = true) -> trimmed.substring("feeds://".length)
            trimmed.startsWith("feed://", ignoreCase = true) -> trimmed.substring("feed://".length)
            trimmed.startsWith("feeds:", ignoreCase = true) -> trimmed.substring("feeds:".length).removePrefix("//")
            trimmed.startsWith("feed:", ignoreCase = true) -> trimmed.substring("feed:".length).removePrefix("//")
            else -> return trimmed
        }
        return if (rest.startsWith("http://") || rest.startsWith("https://")) rest else "https://$rest"
    }

    fun looksLikeFeedDocument(body: String): Boolean {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("{")) return trimmed.contains("jsonfeed.org/version/1")
        val root = rssRootLocalName(trimmed) ?: return false
        return root.equals("rss", true) || root.equals("feed", true) || root.equals("RDF", true)
    }

    fun candidates(html: String, pageUrl: String): List<String> {
        val doc = Jsoup.parse(html, pageUrl)
        val found = linkedSetOf<String>()
        doc.select("link[rel]").forEach { element ->
            val rel = element.attr("rel").lowercase()
            if (!rel.split(Regex("\\s+")).contains("alternate")) return@forEach
            val type = element.attr("type").lowercase()
            if (isFeedMimeType(type, href = element.attr("href"))) {
                val href = element.absUrl("href").ifBlank { element.attr("href") }
                absoluteHttp(href)?.let { found += it }
            }
        }
        doc.select("a[href]").forEach { element ->
            val type = element.attr("type").lowercase()
            val href = element.absUrl("href").ifBlank { element.attr("href") }
            val typed = isFeedMimeType(type, href)
            val absolute = absoluteHttp(href)
            if ((typed || looksLikeFeedHref(href)) && absolute != null) {
                found += absolute
            }
        }
        return found.toList()
    }

    /** oEmbed、WP REST 也挂 `application/json`，只认 JSON Feed 自己的类型或明显是订阅地址的 json。 */
    private fun isFeedMimeType(type: String, href: String): Boolean {
        if (type.contains("rss") || type.contains("atom")) return true
        if (type.contains("feed+json")) return true
        return type.substringBefore(';').trim() == "application/json" && href.lowercase().contains("feed")
    }

    private fun looksLikeFeedHref(href: String): Boolean {
        val path = href.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith("/feed") || path.endsWith("/feed/") ||
            path.endsWith("/rss") || path.endsWith("/atom") ||
            path.endsWith(".xml") || path.endsWith(".rss") || path.endsWith(".atom")
    }

    private fun absoluteHttp(href: String): String? =
        href.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}
