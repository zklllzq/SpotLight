package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.prefs.ImageCacheMemory
import org.jsoup.Jsoup

/**
 * 检测译文是否含常见 HTML 标签（端侧模型常在首段中文后再输出 `<p>`，不能以首字符是否为 `<` 判断）。
 */
private val TRANSLATED_BODY_LIKELY_HTML =
    Regex("""</?(?:p|br|div|a|span|strong|b|em|i|u|h[1-6]|blockquote|ul|ol|li|code|pre|table|tr|td|th)\b[^>]*>""", RegexOption.IGNORE_CASE)

/** 译文内链保持行内，避免 WebView 将 a 块级化导致「阶梯断行」。 */
private const val TRANSLATED_BODY_LINK_INLINE_STYLE =
    """<style type="text/css">.ls-translated-html a{display:inline!important;text-decoration:underline}</style>"""

/**
 * 译文正文转 HTML：段落用 p{margin:1.2em 0} 与原文一致。
 *
 * - 含 HTML 片段：走 HTML 分支；未成 `<p>` 时 [wrapTranslatedHtmlFragmentIfNeeded] 处理行内链与 `<br><br>` 拆段。
 * - 纯文本：优先按 `\n\n` 切段；无 `\n\n` 时**不**按「每行一段」（易把模型句中软换行误当段界）。
 * - [sourceBlocksHtmlForAlignment]：与翻译时 [com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.toHtml] 同源时，
 *   按原文各块字符量比例在纯译文中注入 `\n\n`，使段落数与原文块级结构接近，避免整篇一坨。
 */
fun translatedBodyToHtml(
    plainOrHtml: String,
    sourceBlocksHtmlForAlignment: String? = null,
): String {
    val trimmed = plainOrHtml.trimStart()
    if (trimmed.startsWith("<!DOCTYPE", ignoreCase = true) || trimmed.startsWith("<html", ignoreCase = true)) {
        return trimmed
    }
    // 含 HTML 片段时禁止整段转义，否则 <br> 会变成实体，界面上像「未解析的标签」
    val result = if (trimmed.startsWith("<") || TRANSLATED_BODY_LIKELY_HTML.containsMatchIn(trimmed)) {
        val inner0 = if (trimmed.startsWith("<")) trimmed else "<div class=\"ls-translated-html\">$trimmed</div>"
        val inner = wrapTranslatedHtmlFragmentIfNeeded(inner0)
        TRANSLATED_BODY_LINK_INLINE_STYLE + inner
    } else {
        val plainForEscape = alignTranslatedPlainToSourceStructureIfNeeded(trimmed, sourceBlocksHtmlForAlignment)
        val escaped = plainForEscape
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val hasDoubleNewline = Regex("(\r?\n){2,}").containsMatchIn(escaped)
        val paragraphs = if (hasDoubleNewline) {
            escaped.split(Regex("(\r?\n){2,}"))
        } else {
            listOf(escaped.replace(Regex("\r?\n+"), " ").trim())
        }
        val parasHtml = paragraphs.joinToString("") { para ->
            val content = para.replace("\n", "<br>")
            "<p style=\"margin: 1.2em 0;\">$content</p>"
        }
        val body = if (parasHtml.isNotEmpty()) parasHtml else "<p style=\"margin: 1.2em 0;\"></p>"
        TRANSLATED_BODY_LINK_INLINE_STYLE + """<div class="ls-translated-html">$body</div>"""
    }
    // 模型多段 `<p>` 先按共享段界合并；再按原文块在合法段界切开过粗的单段。禁止反过来。
    val afterUntrustedBreaks = if (TranslatedHtmlOverSplit.hasMultipleTopParagraphs(trimmed)) {
        TranslatedHtmlOverSplit.mergeContinuationParagraphs(result)
    } else {
        result
    }
    return realignLightSpotTranslatedHtmlToSourceBlocksIfNeeded(
        afterUntrustedBreaks,
        sourceBlocksHtmlForAlignment,
    )
}

/**
 * 段级稿拼装出的译文正文：每段已在 [com.xmankevin.lightspot.data.llm.translate.OnDeviceTranslateUnitGate]
 * 过结构门，拼接即合法 HTML。此处**仅包展示壳**（行内链样式 + ls-translated-html 容器），
 * 禁止再 Jsoup 重解析/重切段——整篇重解析曾把未闭合假标签之后的内容整段吞掉。
 */
fun wrapAssembledTranslatedHtml(assembledBody: String): String =
    TRANSLATED_BODY_LINK_INLINE_STYLE + """<div class="ls-translated-html">$assembledBody</div>"""

/**
 * 展示已缓存译文。已有多段 `<p>` 时 **不得** 压成纯文本再按原文块数/句号重切
 * （会把截断译文切成「一句一段」，并丢掉已有结构）；只在模型已给出的段界上按原文块重新分组
 * （[TranslatedSegmentAlignmentPolicy]），再回填原文链接。
 */
fun reflowTranslatedBodyForDisplay(
    cachedPlainOrHtml: String,
    sourceBlocksHtmlForAlignment: String? = null,
): String {
    val trimmed = cachedPlainOrHtml.trimStart()
    val looksHtml = trimmed.startsWith("<") || TRANSLATED_BODY_LIKELY_HTML.containsMatchIn(trimmed)
    if (looksHtml) {
        val doc = Jsoup.parseBodyFragment(cachedPlainOrHtml)
        val host = doc.body().selectFirst("div.ls-translated-html") ?: doc.body()
        val ps = host.children().filter { it.tagName() == "p" }
        if (ps.size >= 2) {
            val stylePrefix = TRANSLATED_BODY_LINK_INLINE_STYLE
            val html = if (host.classNames().contains("ls-translated-html")) {
                stylePrefix + host.outerHtml()
            } else {
                stylePrefix + """<div class="ls-translated-html">${ps.joinToString("") { it.outerHtml() }}</div>"""
            }
            val aligned = TranslatedSegmentAlignmentPolicy.alignToSourceSegments(html, sourceBlocksHtmlForAlignment)
            return HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(aligned, sourceBlocksHtmlForAlignment)
        }
    }
    val visible = visibleTranslatedPlainForReflow(cachedPlainOrHtml)
    val aligned = translatedBodyToHtml(visible, sourceBlocksHtmlForAlignment = sourceBlocksHtmlForAlignment)
    return HtmlLinkParser.applySourceBlockLinksToTranslatedHtml(aligned, sourceBlocksHtmlForAlignment)
}

private fun visibleTranslatedPlainForReflow(cached: String): String {
    val trimmed = cached.trimStart()
    if (!(trimmed.startsWith("<") || TRANSLATED_BODY_LIKELY_HTML.containsMatchIn(trimmed))) {
        return cached.trim()
    }
    return Jsoup.parseBodyFragment(cached).body().text().replace('\u00A0', ' ').trim()
}

/**
 * 当根节点为 [ls-translated-html] 且内部尚无 `<p>` 时：
 * - 若含连续 `<br>`（段间空行），拆成多个 `<p>`，与原文多段结构对齐；
 * - 否则用单个 `<p>` 包裹内联混排，使 `<a>` 走段落内行内解析。
 */
private fun wrapTranslatedHtmlFragmentIfNeeded(html: String): String {
    val doc = Jsoup.parseBodyFragment(html)
    val body = doc.body()
    if (body.children().size != 1) return html
    val root = body.child(0)
    if (root.tagName() != "div") return html
    if (!root.classNames().contains("ls-translated-html")) return html
    if (root.select("p").isNotEmpty()) return html
    if (root.select("h1, h2, h3, h4, h5, h6, blockquote, ul, ol, table, pre, hr").isNotEmpty()) return html
    if (root.select("> div").isNotEmpty()) return html
    val inner = root.html()
    val brDouble = Regex("""(?i)(<br\s*/?>\s*){2,}""")
    if (brDouble.containsMatchIn(inner)) {
        val parts = inner.split(brDouble).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            root.empty()
            for (part in parts) {
                val p = root.appendElement("p")
                p.attr("style", "margin: 1.2em 0;")
                p.html(part)
            }
            return body.html()
        }
    }
    root.empty()
    val p = root.appendElement("p")
    p.attr("style", "margin: 1.2em 0;")
    p.html(inner)
    return body.html()
}

/**
 * 端侧/缓存译文常走 HTML 分支并落成**单个** `<p>`（[wrapTranslatedHtmlFragmentIfNeeded] 见 p 即返回），
 * 导致与原文多段 blocks 不对齐。[TranslatedHtmlParagraphRealign.buildTape] 对齐 Jsoup [.text]，
 * 在含 `<a>/<strong>/<br>` 等时按 [com.xmankevin.lightspot.data.llm.translate.TranslatedHtmlParagraphBoundary] 合法段界切开；
 * 找不到合法段界则保持单段，禁止在词中硬切。
 */
internal fun realignLightSpotTranslatedHtmlToSourceBlocksIfNeeded(
    fullHtml: String,
    sourceBlocksHtmlForAlignment: String?,
): String {
    val source = sourceBlocksHtmlForAlignment ?: return fullHtml
    val lengths = sourceSegmentLengthsFromBlockHtml(source)
    if (lengths.size <= 1) return fullHtml
    val divIdx = fullHtml.indexOf("<div")
    if (divIdx < 0) return fullHtml
    val stylePrefix = if (divIdx > 0) fullHtml.substring(0, divIdx).trimEnd() else ""
    val divFragment = fullHtml.substring(divIdx)
    val doc = Jsoup.parseBodyFragment(divFragment)
    val div = doc.body().selectFirst("div.ls-translated-html") ?: return fullHtml
    val topPs = div.children().filter { it.tagName().lowercase() == "p" }
    if (topPs.size != 1) return fullHtml
    val p = topPs.first()

    val tape = TranslatedHtmlParagraphRealign.buildTapeOrCoarseParagraphPlain(p)
    if (tape != null) {
        val ranges =
            TranslatedHtmlParagraphRealign.proportionalPlainHalfOpenRanges(tape.plain, lengths) ?: return fullHtml

        val parts = ranges.map { r ->
            TranslatedHtmlParagraphRealign.innerHtmlSliceForParagraph(
                p,
                tape,
                r.startInclusive,
                r.endExclusive,
            )
                ?: return fullHtml
        }
        if (parts.size <= 1) return fullHtml
        div.empty()
        for (part in parts) {
            val np = div.appendElement("p")
            np.attr("style", "margin: 1.2em 0;")
            np.html(part)
        }
        val rebuilt = div.outerHtml()
        return if (stylePrefix.isNotEmpty()) stylePrefix + rebuilt else rebuilt
    }

    val innerHtml = p.html()
    val withoutBr = innerHtml.replace(Regex("(?i)<br\\s*/?>"), "")
    if (withoutBr.contains('<')) return fullHtml
    val plain = p.text().replace('\u00A0', ' ').trim()
    if (plain.isEmpty()) return fullHtml
    if (Regex("(\r?\n){2,}").containsMatchIn(plain)) return fullHtml
    val aligned = alignTranslatedPlainToSourceLengths(plain, lengths)
    val parts = aligned.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size <= 1) return fullHtml
    div.empty()
    for (part in parts) {
        val np = div.appendElement("p")
        np.attr("style", "margin: 1.2em 0;")
        val esc = part
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        np.html(esc.replace("\n", "<br>"))
    }
    val rebuilt = div.outerHtml()
    return if (stylePrefix.isNotEmpty()) stylePrefix + rebuilt else rebuilt
}

/**
 * 从与 [com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource.toHtml] 同构的片段中，
 * 按顶层块级子节点顺序取每段纯文本字符数，用于译文按比例切段。
 */
internal fun sourceSegmentLengthsFromBlockHtml(sourceHtml: String): List<Int> {
    val doc = Jsoup.parseBodyFragment(sourceHtml)
    return doc.body().children().mapNotNull { el ->
        val len = el.text().length
        if (len > 0) len else null
    }
}

internal fun alignTranslatedPlainToSourceStructureIfNeeded(plain: String, sourceHtml: String?): String {
    if (sourceHtml.isNullOrBlank()) return plain
    val normalized = plain.replace('\u00A0', ' ').trim()
    if (normalized.isEmpty()) return plain
    if (Regex("(\r?\n){2,}").containsMatchIn(normalized)) return plain
    val lengths = sourceSegmentLengthsFromBlockHtml(sourceHtml)
    if (lengths.size <= 1) return plain
    return alignTranslatedPlainToSourceLengths(normalized, lengths)
}

internal fun alignTranslatedPlainToSourceLengths(plain: String, segmentLengths: List<Int>): String {
    val ranges = TranslatedHtmlParagraphRealign.proportionalPlainHalfOpenRanges(plain, segmentLengths)
        ?: return plain
    return ranges
        .map { plain.substring(it.startInclusive, it.endExclusive).trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
}

/** 将 HTML 中已导入缓存的图片 URL 替换为 data URI，供 WebView 离线显示。 */
suspend fun replaceCachedImagesInHtml(html: String, baseUrl: String?): String {
    return try {
        val doc = Jsoup.parse(html, baseUrl ?: "")
        doc.select("img[src]").forEach { img ->
            val src = img.attr("abs:src").takeIf { it.isNotBlank() } ?: return@forEach
            ImageCacheMemory.getDataUri(src)?.let { dataUri -> img.attr("src", dataUri) }
        }
        doc.outerHtml()
    } catch (_: Exception) {
        html
    }
}

