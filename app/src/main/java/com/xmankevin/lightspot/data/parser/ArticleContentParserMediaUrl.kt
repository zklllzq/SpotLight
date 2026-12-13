package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.media.ArticleLinkedVideoPromotion
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.media.ArticleMediaUrlUsability
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import org.jsoup.nodes.Element
import java.net.URI
import java.util.Locale

/** 必须先检查原值，再解析相对路径。Jsoup 会把显式空属性的 abs: 值解析成当前页。 */
private inline fun Element?.mediaCandidate(raw: String, absolute: () -> String): String {
    val value = raw.trim()
    if (value.isEmpty() || value.startsWith("data:", ignoreCase = true) ||
        !ArticleMediaUrlUsability.isUsableMediaCandidate(value)
    ) return ""
    val url = absolute().trim().ifBlank { value }
    val base = this?.baseUri()
    val page = this?.ownerDocument()?.location()
    if (!ArticleMediaUrlUsability.isUsableMediaCandidate(url) ||
        ArticleMediaUrlUsability.isDocumentReference(url, base) ||
        (base != page && ArticleMediaUrlUsability.isDocumentReference(url, page))
    ) return ""
    return url
}

private fun Element.mediaAttribute(name: String): String =
    mediaCandidate(attr(name)) { absUrl(name) }

internal fun ArticleContentParser.resolveImageSource(el: Element, container: Element?): String =
    resolveMediaUrl(el).ifBlank { resolveMediaUrl(container) }.ifBlank { resolveImageUrlFromParentAnchor(el) }

internal fun ArticleContentParser.resolvePlayableSource(el: Element): String =
    resolveMediaUrl(el)
        .ifBlank { el.select("source").firstNotNullOfOrNull { resolveMediaUrl(it).ifBlank { null } }.orEmpty() }

/** 图片 URL 属性优先级：懒加载常用 data-src/data-original 在前，避免取到 placeholder 的 src。ifanr 等站常用 data-src 存真实地址。 */
internal fun ArticleContentParser.resolveMediaUrl(el: Element?, primaryAttr: String = "src"): String {
        if (el == null) return ""
        val candidates = if (primaryAttr == "poster") listOf("data-poster", "poster") else listOf(
            "data-src",
            "data-original",
            "data-lazy-src",
            "data-lazyload-src",
            "data-echo",
            "data-origin-src",
            "data-actual-src",
            "data-url",
            "data-image",
            "src",
            "srcset",
            "data-srcset",
        )
        var fallbackFromPrimary = ""
        for (attr in candidates) {
            val picked = if (attr.endsWith("srcset")) pickBestRasterFromSrcSet(el.attr(attr), el)
                else el.mediaAttribute(attr)
            if (picked.isBlank()) continue
            if (attr == primaryAttr || attr == "data-$primaryAttr") {
                if (!ArticleMediaUrlUsability.isLikelyLazyPlaceholder(picked)) return largerSrcSetCandidate(el, picked) ?: picked
                fallbackFromPrimary = picked
                continue
            }
            if (ArticleMediaUrlUsability.isLikelyLazyPlaceholder(picked)) continue
            if (attr.endsWith("srcset")) return picked
            return largerSrcSetCandidate(el, picked) ?: picked
        }
        return fallbackFromPrimary.takeIf { ArticleMediaUrlUsability.isUsableMediaCandidate(it) }.orEmpty()
    }

/** 单地址属性只是默认图；同一元素的 srcset 给出更宽或更高倍率的候选时用它。 */
private fun ArticleContentParser.largerSrcSetCandidate(el: Element, single: String): String? {
    val best = bestSrcSetCandidate(el.attr("srcset"), el) ?: bestSrcSetCandidate(el.attr("data-srcset"), el) ?: return null
    if (best.url == single || ArticleMediaUrlUsability.isLikelyLazyPlaceholder(best.url)) return null
    if (ArticleImageUrls.isRemoteSvgUrl(best.url) && !ArticleImageUrls.isRemoteSvgUrl(single)) return null
    val larger = if (best.width > 0) best.width > urlWidthHint(single) else best.density > 1f
    return best.url.takeIf { larger }
}

internal fun ArticleContentParser.resolveBestPictureUrl(picture: Element, img: Element?): String {
        var bestUrl = ""
        var bestWidth = -1
        fun consider(url: String) {
            if (url.isBlank() || !ArticleMediaUrlUsability.isUsableRemotePoster(url)) return
            if (ArticleImageUrls.isRemoteSvgUrl(url)) return
            val width = urlWidthHint(url)
            if (width > bestWidth || (width == bestWidth && url.length > bestUrl.length)) {
                bestUrl = url
                bestWidth = width
            }
        }
        picture.select("source[srcset], source[data-srcset]").forEach { source ->
            consider(pickBestRasterFromSrcSet(source.attr("srcset"), source))
            consider(pickBestRasterFromSrcSet(source.attr("data-srcset"), source))
        }
        img?.let { image ->
            consider(pickBestRasterFromSrcSet(image.attr("srcset"), image))
            consider(pickBestRasterFromSrcSet(image.attr("data-srcset"), image))
            consider(resolveMediaUrl(image))
        }
        if (bestUrl.isNotBlank()) return bestUrl
        val source = picture.select("source").firstOrNull()
        return resolveMediaUrl(img).ifBlank { resolveMediaUrl(source) }
    }

internal fun ArticleContentParser.urlWidthHint(url: String): Int {
        val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        Regex("""-(\d+)x(\d+)""").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        Regex("""!(\d+)""").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return 0
    }

internal fun ArticleContentParser.recordMediaHint(displayUrl: String, img: Element?, container: Element?) {
        if (displayUrl.isBlank()) return
        val collector = mediaHintCollector.get() ?: return
        val fetchFromParent = img?.let { resolveHeicFetchUrlFromParentChain(it) }
        val pairedVideo = findPairedVideoUrl(container, displayUrl, fetchFromParent ?: displayUrl)
        val heicHint = ArticleImageUrls.isLikelyHeicUrl(displayUrl) ||
            (fetchFromParent != null && ArticleImageUrls.isLikelyHeicUrl(fetchFromParent))
        if (fetchFromParent == null && pairedVideo == null && !heicHint) return
        collector[displayUrl] = ArticleMediaSidecarStore.Entry(
            imageUrl = displayUrl,
            fetchUrl = fetchFromParent?.takeIf { it != displayUrl },
            pairedVideoUrl = pairedVideo,
            heicHint = heicHint,
        )
    }

internal fun ArticleContentParser.resolveHeicFetchUrlFromParentChain(img: Element): String? {
        var node: Element? = img.parent()
        while (node != null) {
            if (node.tagName().equals("a", ignoreCase = true)) {
                val href = node.mediaAttribute("href")
                if (href.isNotBlank() && ArticleImageUrls.isLikelyHeicUrl(href)) return href
            }
            node = node.parent()
        }
        return null
    }

internal fun ArticleContentParser.findPairedVideoUrl(container: Element?, displayImageUrl: String, fetchUrl: String): String? {
        if (container == null) return null
        val stem = displayImageUrl.substringBeforeLast('.').substringAfterLast('/')
            .ifBlank { fetchUrl.substringBeforeLast('.').substringAfterLast('/') }
        container.select("video source, video[src], a[href]").forEach { el ->
            val url = when (el.tagName().lowercase()) {
                "a" -> el.mediaAttribute("href")
                else -> resolveMediaUrl(el)
            }
            if (url.isBlank()) return@forEach
            val lower = url.lowercase()
            val isVideo = lower.endsWith(".mov") || lower.endsWith(".mp4") || lower.endsWith(".m4v")
            if (!isVideo) return@forEach
            val videoStem = url.substringBeforeLast('.').substringAfterLast('/')
            if (stem.isBlank() || videoStem.contains(stem) || stem.contains(videoStem)) return url
        }
        return null
    }

    /** 当 img 自身无可用 URL 时，尝试从父级 <a href="图片地址"> 获取（常见于正文插图链接）。 */
internal fun ArticleContentParser.resolveImageUrlFromParentAnchor(img: Element): String {
        val parent = img.parent() ?: return ""
        if (parent.tagName().lowercase() != "a") return ""
        val href = parent.mediaAttribute("href")
        if (href.isBlank()) return ""
        if (ArticleLinkedVideoPromotion.isKnownVideoPage(href)) return ""
        val lower = href.lowercase()
        if (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") ||
            lower.contains(".webp") || lower.contains(".gif") || lower.contains("wp-content/uploads") ||
            lower.contains("s3.ifanr.com") || lower.contains("image") || lower.contains("img"))
            return href
        return ""
    }

/** srcset 的一个候选：宽度描述符 `640w` 记在 [width]，倍率描述符 `2x` 记在 [density]（无描述符按 1x）。 */
internal data class SrcSetCandidate(val url: String, val width: Int, val density: Float)

/** srcset 按候选逐个解析、校验再比宽度或倍率，不能把整串当相对 URL。 */
internal fun ArticleContentParser.pickBestRasterFromSrcSet(srcset: String, element: Element? = null): String =
    bestSrcSetCandidate(srcset, element)?.url.orEmpty()

internal fun ArticleContentParser.bestSrcSetCandidate(srcset: String, element: Element? = null): SrcSetCandidate? {
    if (srcset.isBlank()) return null
    val base = element?.baseUri()?.takeIf { it.isNotBlank() }?.let { runCatching { URI(it) }.getOrNull() }
    val parsed = buildList {
        var i = 0
        while (i < srcset.length) {
            // URL 内的逗号属于地址（data:、CDN 裁切参数），只有末尾或描述符后的逗号才分隔候选。
            while (i < srcset.length && (srcset[i].isWhitespace() || srcset[i] == ',')) i++
            val start = i
            while (i < srcset.length && !srcset[i].isWhitespace()) i++
            val token = srcset.substring(start, i)
            val raw = token.trimEnd(',')
            val descriptor = if (token.endsWith(',')) "" else {
                val from = i
                while (i < srcset.length && srcset[i] != ',') i++
                srcset.substring(from, i).trim()
            }
            val url = element.mediaCandidate(raw) {
                when {
                    base == null -> raw
                    raw.startsWith('?') -> base.toString().substringBefore('#').substringBefore('?') + raw
                    else -> runCatching { base.resolve(raw).toString() }.getOrDefault(raw)
                }
            }
            if (url.isBlank()) continue
            val width = descriptor.takeIf { it.endsWith("w") }?.removeSuffix("w")?.toIntOrNull() ?: 0
            val density = descriptor.takeIf { it.endsWith("x") }?.removeSuffix("x")?.toFloatOrNull() ?: 1f
            add(SrcSetCandidate(url, width, density))
        }
    }
    return parsed.maxWithOrNull(
        compareBy<SrcSetCandidate> { !ArticleImageUrls.isRemoteSvgUrl(it.url) }
            .thenBy { it.width }.thenBy { it.density }.thenBy { it.url.length },
    )
}

internal fun ArticleContentParser.preferRasterOverRemoteSvg(el: Element?, container: Element?, src: String): String {
        if (!ArticleImageUrls.isRemoteSvgUrl(src)) return src
        el?.let {
            pickBestRasterFromSrcSet(it.attr("srcset"), it).takeIf { u -> u.isNotBlank() }?.let { return it }
            pickBestRasterFromSrcSet(it.attr("data-srcset"), it).takeIf { u -> u.isNotBlank() }?.let { return it }
        }
        container?.select("source[srcset], source[data-srcset]")?.forEach { source ->
            pickBestRasterFromSrcSet(source.attr("srcset"), source)
                .ifBlank { pickBestRasterFromSrcSet(source.attr("data-srcset"), source) }
                .takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return src
    }

internal fun ArticleContentParser.resolveUrl(el: Element?, attr: String): String {
        if (el == null) return ""
        if (attr == "src" || attr == "data") return el.mediaAttribute(attr)
        if (el.attr(attr).isBlank()) return ""
        return el.attr("abs:$attr").ifBlank { el.attr(attr) }.trim()
    }

    /** 是否为微信小程序/微信相关链接（weixin:// 协议或 mp.weixin 等）。 */
internal fun ArticleContentParser.isWeixinMiniProgramUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase()
        return lower.startsWith("weixin://") ||
            lower.startsWith("https://mp.weixin.qq.com/") ||
            lower.startsWith("https://mp.weixin.qq.com/mp/waerrpage")
    }

    /** 1.5：还原 HTML 文本，保留换行与分段（不把换行符替换为空格），仅统一行尾、制表符与多余空行。 */
internal fun ArticleContentParser.normalizeText(raw: String): String {
        return raw
            .replace('\u00A0', ' ')
            .replace(Regex("\\r\\n?"), "\n")
            .replace(Regex("[\\t\\x0B\\f]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    /**
     * 行内文本节点：不 trim 首尾空格，避免 `The <a>claim</a>` 中 "The " 与链接被拼成 "Theclaim"。
     * 与 HTML 默认 white-space 一致：源码中的换行符折叠为空格，避免标签间换行被当成硬换行。
     */
internal fun ArticleContentParser.normalizeInlineText(raw: String): String {
        return raw
            .replace('\u00A0', ' ')
            .replace(Regex("\\r\\n?|\\n"), " ")
            .replace(Regex("[\\t\\x0B\\f]+"), " ")
    }

/** 标题里夹着的块级插图/表格。标题只保留短语，这些块按正文顺序单独成块，才能带说明并点开全屏。 */
internal fun Element.isHeadingEmbeddedBlock(): Boolean {
    val tag = tagName().lowercase()
    if (tag in setOf(
            "figure", "picture", "table", "video", "iframe", "svg",
            "blockquote", "pre", "ul", "ol", "aside", "section",
            "img", "amp-img",
        )
    ) {
        return true
    }
    if (tag == "div" && select("figure, picture, img, amp-img, svg, video, iframe, table").isNotEmpty()) {
        return true
    }
    return false
}

internal fun ArticleContentParser.isProbablyNonContentContainer(el: Element, isIfanrDomain: Boolean): Boolean {
        if (isEditorialRelatedReadingSection(el)) return false
        val attrs = listOf(el.className(), el.id(), el.attr("role"), el.attr("aria-label"), el.attr("data-testid"))
            .joinToString(" ")
            .lowercase()
        if (attrs.isBlank()) return false
        val defaultKeywords = listOf(
            "ad", "ads", "advert", "sponsor", "promo", "promotion",
            "recommend", "related", "hot", "trending", "share", "social",
            "comment", "reply", "footer", "header", "nav", "menu",
            "sidebar", "breadcrumb", "subscribe", "newsletter", "copyright"
        )
        val ifanrKeywords = listOf(
            "ad", "ads", "advert", "sponsor", "promo", "promotion",
            "comment", "reply", "footer", "header", "nav", "menu",
            "sidebar", "breadcrumb", "subscribe", "newsletter", "copyright"
        )
        val keywords = if (isIfanrDomain) ifanrKeywords else defaultKeywords
        val matched = keywords.filter { attributeStringMatchesKeyword(attrs, it) }
        if (matched.isEmpty()) return false
        return !ArticleDominantTextPolicy.overridesKeywordMatch(el, matched)
    }

    /** 「ad」须整词匹配，避免 `list-paddingleft` 等类名误伤正文列表。 */
internal fun ArticleContentParser.attributeStringMatchesKeyword(attrs: String, keyword: String): Boolean {
        if (keyword == "ad" || keyword == "ads") {
            val tokens = attrs.split(Regex("[\\s_-]+")).filter { it.isNotBlank() }
            return tokens.any { it == keyword || it.startsWith("$keyword-") || it.endsWith("-$keyword") }
        }
        return attrs.contains(keyword)
    }

    private val editorialRelatedReadingLabel = Regex(
        "^(相关阅读|延伸阅读|Related Reading)[:：]?$",
        RegexOption.IGNORE_CASE,
    )

internal fun ArticleContentParser.isInsideSidebarRecommendation(el: Element): Boolean {
        if (el.closest("aside, [role=complementary]") != null) return true
        val attrs = listOf(el.className(), el.id()).joinToString(" ").lowercase(Locale.ROOT)
        if ("sidebar" in attrs || "widget" in attrs || "recommend-list" in attrs) return true
        val label = normalizeText(elementLabelText(el)).take(24)
        if (label.contains("推荐文章") || label.contains("热门推荐") || label.contains("猜你喜欢")) {
            return el.closest(articleContentSelectors.joinToString(", ")) == null
        }
        return false
    }

internal fun ArticleContentParser.isEditorialRelatedReadingSection(el: Element): Boolean {
        if (isInsideSidebarRecommendation(el)) return false
        fun labelMatches(text: String): Boolean {
            val t = text.trim().take(20)
            if (t.isBlank()) return false
            return editorialRelatedReadingLabel.containsMatchIn(t) ||
                t.endsWith("相关阅读") ||
                t.endsWith("延伸阅读")
        }
        if (labelMatches(normalizeText(elementLabelText(el)))) return true
        val prev = el.previousElementSibling()
        return prev != null && labelMatches(normalizeText(elementLabelText(prev)))
    }

internal fun ArticleContentParser.elementLabelText(el: Element): String = el.text()

