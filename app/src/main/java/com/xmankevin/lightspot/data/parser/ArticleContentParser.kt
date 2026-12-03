package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextCharCount
import com.xmankevin.lightspot.data.media.ArticleLinkedVideoPromotion
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.media.ArticleMediaUrlUsability
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.DefinitionItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.data.article.svg.SvgDrawableContentPolicy
import com.xmankevin.lightspot.data.article.svg.SvgEmbeddedImageUrls
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * WordPress / TinyMCE 等在编辑区插入的不可见「书签」节点（光标/选区恢复用），
 * 正文中应剔除，避免误入段落或损坏 HTML 时以标签串形式露出。
 */
internal fun stripTinyMceEditorArtifacts(doc: Document) {
    doc.body().select(
        "span[data-mce-type=bookmark], span[data-mce-type=Bookmark], " +
            "span[data-mce-type*=bookmark], " +
            "span.mce_SELRES_start, span.mce_SELRES_end, " +
            "span[class*=mce_SELRES], " +
            "span[data-mce-bogus]"
    ).remove()
}

/** 常见链接装饰符号的 Unicode 码点（🔗、▲、↗ 等），用于在解析时单独标记为 [SpanSegment.LinkDecorationSpan]。 */
private val LINK_DECORATION_CODE_POINTS = setOf(
    0x1F517, // 🔗 link
    0x25B2, 0x25BC, 0x25C6, 0x25CF, // ▲ ▼ ◆ ●
    0x2190, 0x2192, 0x2196, 0x2197, 0x21A9, 0x21AA, // ← → ↖ ↗ ↩ ↪
    0x2303, 0x21B3, 0x2B08, 0x2B09   // ⌃ ↳ ⬈ ⬉
)

internal fun isOnlyLinkDecoration(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty()) return false
    var i = 0
    while (i < t.length) {
        val cp = Character.codePointAt(t, i)
        if (!Character.isWhitespace(cp) && cp !in LINK_DECORATION_CODE_POINTS) return false
        i += Character.charCount(cp)
    }
    return true
}

/** 若文本以装饰符号（及前导空白）开头，返回 (装饰部分, 剩余部分)；否则返回 null。 */
internal fun splitLeadingLinkDecoration(text: String): Pair<String, String>? {
    var i = 0
    while (i < text.length && Character.isWhitespace(text.codePointAt(i))) i += Character.charCount(text.codePointAt(i))
    val start = i
    while (i < text.length) {
        val cp = Character.codePointAt(text, i)
        if (cp !in LINK_DECORATION_CODE_POINTS) break
        i += Character.charCount(cp)
    }
    if (i == start) return null
    return text.substring(0, i).trimEnd() to text.substring(i).trimStart()
}

/**
 * 页面声明了 `<base href>` 时，相对图片按这个基准解析，而不是按文章路径。
 * `<base href="/">` 配上 `https://host/article/` 应收成 `https://host/`。
 */
internal fun htmlDocumentBase(html: String, pageUrl: String?): String? {
    val declared = Regex("""<base\b[^>]*href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .find(html)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
    if (declared.isNullOrEmpty()) return pageUrl
    if (declared.startsWith("http://", ignoreCase = true) || declared.startsWith("https://", ignoreCase = true)) {
        return declared
    }
    if (pageUrl.isNullOrBlank()) return null
    return runCatching { URI(pageUrl).resolve(declared).toString() }.getOrNull() ?: pageUrl
}

/**
 * 将 HTML 解析为 [ArticleBlock] 列表，供原生渲染使用。
 * 复用 Jsoup 的实体解码与结构解析。
 */
data class ArticleParseResult(
    val blocks: List<ArticleBlock>,
    val mediaHints: Map<String, ArticleMediaSidecarStore.Entry>,
)

object ArticleContentParser {

    internal val mediaHintCollector = ThreadLocal<MutableMap<String, ArticleMediaSidecarStore.Entry>?>()

    /**
     * @param baseUri 可选的文章页面 URL，用于将 HTML 中的相对图片/媒体地址解析为绝对 URL（如 36kr 等站点的 data-src 相对路径）。
     * HTML 自带 `<base href>` 时由 Jsoup 相对它解析一次；不得传已按 `<base>` 算好的基址，否则相对 base 会被叠两次。
     */
    fun parse(html: String, baseUri: String? = null): List<ArticleBlock> =
        parseWithMediaHints(html, baseUri).blocks

    fun parseWithMediaHints(html: String, baseUri: String? = null): ArticleParseResult {
        if (html.isBlank()) return ArticleParseResult(emptyList(), emptyMap())
        val hints = LinkedHashMap<String, ArticleMediaSidecarStore.Entry>()
        mediaHintCollector.set(hints)
        return try {
            val blocks = parseInternal(html, baseUri)
            ArticleParseResult(blocks, hints.toMap())
        } finally {
            mediaHintCollector.remove()
        }
    }

    internal fun parseInternal(html: String, baseUri: String? = null): List<ArticleBlock> {
        if (html.isBlank()) return emptyList()
        return runCatching {
            val doc = Jsoup.parse(html, baseUri.orEmpty())
            stripTinyMceEditorArtifacts(doc)
            val isIfanrDomain = runCatching { doc.location().contains("ifanr.com", ignoreCase = true) }.getOrDefault(false)
            postProcessBlocks(parseDocument(doc, isIfanrDomain), isIfanrDomain)
        }.getOrElse { emptyList() }
    }

    fun fallbackBlocksFromHtml(html: String?): List<ArticleBlock> {
        if (html.isNullOrBlank()) return emptyList()
        return runCatching {
            val doc = Jsoup.parse(html)
            stripTinyMceEditorArtifacts(doc)
            val body = doc.body()
            val pBlocks = body.select("p").mapNotNull { p ->
                val text = normalizeText(p.text())
                if (text.isNotBlank()) ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))) else null
            }
            if (pBlocks.isNotEmpty()) return@runCatching pBlocks
            val text = normalizeText(body.text())
            when {
                text.isNotBlank() -> listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))))
                else -> listOf(
                    ArticleBlock.UnsupportedBlock(
                        raw = html.take(500),
                        reason = "FALLBACK_EMPTY_TEXT"
                    )
                )
            }
        }.getOrElse { emptyList() }
    }

    /** 常见正文容器选择器：与 [ArticleBodyContentSelectors] / WAF 探针同源。 */
    internal val articleContentSelectors = ArticleBodyContentSelectors.cssSelectors

    /** 作者/社交容器选择器（与 isInsideAuthorOrSocialContainer 一致），用于在正文解析后单独提取作者区并在文末以统一卡片展示。 */
    private val authorContainerSelectors = ".author, .profile, .social, .author-card, .user-card, .byline, .author-box, .entry-author, .post-author, .author-bio, .article-author, .author-info, .author-meta, .writer-info, .co-author, .single-author, .meta-author"

    /** 排除位于作者/社交卡片等非正文容器内的节点，避免误用「头像+两行文字」覆盖正文。ifanr 等站点可能使用 .author-box、.entry-author、.post-author 等类名。 */
    internal fun Element.isInsideAuthorOrSocialContainer(): Boolean =
        closest(authorContainerSelectors) != null

    /** 若解析结果明显只是作者区（头像+名称+一句简介），则跳过该容器继续尝试，避免 ifanr 等站「推荐文章」作者块覆盖正文。 */
    internal fun looksLikeAuthorOnly(blocks: List<ArticleBlock>, container: Element): Boolean {
        if (blocks.any {
                it is ArticleBlock.ListBlock ||
                    it is ArticleBlock.HeadingBlock ||
                    it is ArticleBlock.ImageBlock ||
                    it is ArticleBlock.VideoBlock ||
                    it is ArticleBlock.TableBlock
            }
        ) {
            return false
        }
        val totalText = blocks.joinToString("") { block ->
            when (block) {
                is ArticleBlock.ParagraphBlock -> block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
                is ArticleBlock.HeadingBlock -> block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
                else -> ""
            }
        }.replace("\u00A0", " ").trim()
        val hasAuthorLink = container.select("a[href*='/author/']").isNotEmpty()
        val hasAuthorPattern = totalText.contains("发邮件") || totalText.contains("累计已发布") || totalText.contains("最近文章")
        if (hasAuthorLink && blocks.size <= 5 && totalText.length < 400) return true
        if (hasAuthorPattern && totalText.length < 500) return true
        if (blocks.size <= 2 && totalText.length < 150) return true
        return false
    }

    private fun parseDocument(doc: Document, isIfanrDomain: Boolean): List<ArticleBlock> {
        // 被换掉的候选解析也写过媒体提示；换结果前撤回，侧车只留最终正文里的图。
        val hints = mediaHintCollector.get()
        val hintsBefore = hints?.keys?.toSet()
        val dropCandidateHints = { if (hints != null && hintsBefore != null) hints.keys.retainAll(hintsBefore) }
        val byContainers = parseDocumentByContainers(doc, isIfanrDomain)
        val declared = EmbeddedArticleDataPolicy.declaredBody(doc) ?: return byContainers
        if (!DeclaredArticleBodyPolicy.isUnderCovering(articleBlocksPlainTextCharCount(byContainers), declared.plainText)) {
            return byContainers
        }
        dropCandidateHints()
        val body = doc.body()
        val anchored = mutableListOf<ArticleBlock>()
        DeclaredArticleBodyPolicy.anchorContainer(body, declared.plainText)?.let { parseNodes(it.childNodes(), anchored, isIfanrDomain) }
        val calibrated = if (anchored.isNotEmpty() &&
            !DeclaredArticleBodyPolicy.isUnderCovering(articleBlocksPlainTextCharCount(anchored), declared.plainText)
        ) {
            anchored
        } else {
            dropCandidateHints()
            mutableListOf<ArticleBlock>().also {
                parseNodes(Jsoup.parseBodyFragment(declared.html).body().childNodes(), it, isIfanrDomain)
            }
        }
        tryAppendAuthorBlock(body, calibrated)
        return calibrated
    }

    private fun parseDocumentByContainers(doc: Document, isIfanrDomain: Boolean): List<ArticleBlock> {
        val blocks = mutableListOf<ArticleBlock>()
        val body = doc.body()
        val shells = ArticleShellCandidatePolicy()
        // 优先从常见正文容器解析；同一选择器命中多段时全部接上（Ars 等站把正文拆成多个 post-content）。
        for (selector in articleContentSelectors) {
            val candidates = body.select(selector)
            val blocks = mutableListOf<ArticleBlock>()
            var anchorArticle: Element? = null
            var sawContainer = false
            for (container in candidates) {
                if (container.isInsideAuthorOrSocialContainer()) continue
                if (candidates.any { other -> other != container && container.hasAncestor(other) }) continue
                val article = container.closest("article")
                if (sawContainer && (anchorArticle == null || article != anchorArticle)) continue
                val before = blocks.size
                parseNodes(container.childNodes(), blocks, isIfanrDomain)
                if (blocks.size == before) continue
                if (!sawContainer && looksLikeAuthorOnly(blocks, container)) {
                    blocks.clear()
                    continue
                }
                sawContainer = true
                anchorArticle = article
            }
            if (blocks.isNotEmpty()) {
                tryAppendAuthorBlock(body, blocks)
                if (shells.accept(blocks)) return blocks
            }
        }
        ArticleDominantTextPolicy.dominantArticleElement(body)?.let { article ->
            parseNodes(article.childNodes(), blocks, isIfanrDomain)
            if (blocks.isNotEmpty()) {
                tryAppendAuthorBlock(body, blocks)
                return shells.longerOf(blocks)
            }
        }
        parseNodes(body.childNodes(), blocks, isIfanrDomain)
        if (blocks.isEmpty()) {
            val fallbackText = normalizeText(body.text())
            if (fallbackText.isNotEmpty()) {
                blocks.add(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = fallbackText))))
            }
        }
        tryAppendAuthorBlock(body, blocks)
        return shells.longerOf(blocks)
    }

    private fun Element.hasAncestor(ancestor: Element): Boolean {
        var node = parent()
        while (node != null) {
            if (node == ancestor) return true
            node = node.parent()
        }
        return false
    }

    /** 从页面中提取第一个作者区，解析为 AuthorCardBlock 并追加到 blocks 末尾，供资讯内容页在正文后以统一卡片展示。 */
    internal fun tryAppendAuthorBlock(body: Element, blocks: MutableList<ArticleBlock>) {
        val authorEl = body.select(authorContainerSelectors).firstOrNull() ?: return
        val avatarUrl = authorEl.select("img").firstOrNull()?.let { img ->
            img.attr("abs:src").ifBlank { resolveUrl(img, "data-src") }.ifBlank { resolveUrl(img, "src") }.takeIf { it.isNotBlank() }
        }
        val fullText = normalizeText(authorEl.text())
        val name = authorEl.select("h1, h2, h3, h4, .author-name, .name, [class*='author-name'], strong").firstOrNull()?.text()?.trim()
            ?: fullText.lines().firstOrNull()?.trim().orEmpty()
        val bio = if (name.isNotBlank() && fullText.isNotBlank()) {
            fullText.removePrefix(name).trim().takeIf { it.isNotBlank() }
                ?: fullText.lines().drop(1).joinToString(" ").trim().takeIf { it.isNotBlank() }
        } else fullText.takeIf { it.isNotBlank() }
        if (name.isNotBlank() || avatarUrl != null) {
            blocks.add(ArticleBlock.AuthorCardBlock(avatarUrl = avatarUrl, name = name.ifBlank { "作者" }, bio = bio))
        }
    }

    internal fun parseNodes(
        nodes: List<Node>,
        out: MutableList<ArticleBlock>,
        isIfanrDomain: Boolean = false,
        tableContextDepth: Int = 0,
    ) {
        var index = 0
        while (index < nodes.size) {
            val node = nodes[index]
            when (node) {
                is TextNode -> {
                    if (tableContextDepth > 0) {
                        index++
                        continue
                    }
                    val text = normalizeText(node.text())
                    if (text.isNotEmpty()) {
                        out.add(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))))
                    }
                }
                is Element -> {
                    if (node.tagName().lowercase(Locale.ROOT) == "tr" && !node.isInsideTableStructure()) {
                        val tableBlock = parseOrphanTableBlockFromRow(node)
                        if (tableBlock != null) {
                            out.add(tableBlock)
                            index++
                            while (index < nodes.size && nodes[index] is Element &&
                                (nodes[index] as Element).tagName().lowercase(Locale.ROOT) == "tr"
                            ) {
                                index++
                            }
                            continue
                        }
                    }
                    parseElement(node, out, isIfanrDomain, tableContextDepth)
                }
                else -> Unit
            }
            index++
        }
    }

    /**
     * 子树内是否出现典型块级/表格结构标签。
     * 用于将「仅含行内与 [a] 等」的 [div]/[span] 等容器整段走 [parseInlineContent]，避免 [parseNodes] 把每个顶层 [a] 拆成独立段落（如 IT 之家 `tougao-user`）。
     */
    internal fun hasStructuralBlockDescendant(el: Element): Boolean {
        val blockTags = setOf(
            "address", "article", "aside", "blockquote", "canvas",
            "dd", "div", "dl", "dt", "fieldset", "figcaption", "figure", "footer", "form",
            "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li", "main", "nav", "ol", "p", "pre", "section",
            "table", "tbody", "td", "tfoot", "th", "thead", "tr", "ul",
            "iframe", "video", "audio",
        )
        val stack = ArrayDeque<Element>()
        for (c in el.children()) stack.add(c)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            if (n.tagName().lowercase(Locale.ROOT) in blockTags) return true
            for (cc in n.children()) stack.add(cc)
        }
        return false
    }

    /**
     * 与 [p]/[li] 等一致：图片/视频提升、行内解析、小程序与段落样式。
     * @param forcedTextAlign 非 null 时覆盖由 style/align 解析出的对齐（如 [center]）。
     */
    internal fun addPhrasingFlowBlocks(el: Element, out: MutableList<ArticleBlock>, forcedTextAlign: Int? = null) {
        if (appendStandaloneImagesIfAny(el, out)) return
        if (tryAppendParagraphEmbeddedVideoBlocks(el, out)) return
        val preserveWs = parseInlineStyle(el.attr("style")).whiteSpace in listOf("pre", "pre-wrap", "pre-line")
        val spans = parseInlineContent(el, preserveWhitespace = preserveWs, linkifyBareUrls = true)
        val imgEl = el.select("img, amp-img").firstOrNull()
        if (imgEl != null) {
            when {
                spans.size == 1 && spans.single() is SpanSegment.InlineImageSpan ->
                    parseImageElement(imgEl)?.let { out.add(it); return }
                spans.size == 2 && spans[0] is SpanSegment.InlineImageSpan && spans[1] is SpanSegment.TextSpan -> {
                    val cap = (spans[1] as SpanSegment.TextSpan).text.trim().takeIf { it.isNotBlank() }
                    parseImageElement(imgEl, captionOverride = cap)?.let { out.add(it); return }
                }
                spans.size == 2 && spans[0] is SpanSegment.TextSpan && spans[1] is SpanSegment.InlineImageSpan -> {
                    val styleAttrsP = parseInlineStyle(el.attr("style"))
                    val ta = forcedTextAlign ?: parseTextAlignToInt(styleAttrsP.textAlign ?: el.attr("align"))
                    out.add(
                        ArticleBlock.ParagraphBlock(
                            spans = listOf(spans[0]),
                            textAlign = ta,
                            textIndent = styleAttrsP.textIndent,
                            direction = styleAttrsP.direction ?: el.attr("dir").takeIf { it.isNotBlank() },
                            writingMode = styleAttrsP.writingMode,
                        )
                    )
                    parseImageElement(imgEl)?.let(out::add)
                    return
                }
                else -> { }
            }
        }
        if (imgEl != null && tryPromoteHeroImageBlock(el, spans, imgEl, out)) return
        if (spans.size == 1) {
            val seg = spans.single()
            if (seg is SpanSegment.TextSpan && seg.link != null && isWeixinMiniProgramUrl(seg.link)) {
                out.add(ArticleBlock.MiniProgramBlock(url = seg.link, title = seg.text.takeIf { it.isNotBlank() }))
                return
            }
        }
        val styleAttrs = parseInlineStyle(el.attr("style"))
        val textAlign = forcedTextAlign ?: parseTextAlignToInt(styleAttrs.textAlign ?: el.attr("align"))
        val textIndent = styleAttrs.textIndent
        val direction = styleAttrs.direction ?: el.attr("dir").takeIf { it.isNotBlank() }
        val writingMode = styleAttrs.writingMode
        if (spans.isNotEmpty()) {
            out.add(
                ArticleBlock.ParagraphBlock(
                    spans = spans,
                    textAlign = textAlign,
                    textIndent = textIndent,
                    direction = direction,
                    writingMode = writingMode,
                )
            )
        }
    }

    internal fun meaningfulImageCaption(raw: String?): String? {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val forCompare = s.trimEnd('：', ':', '.', '。', '！', '!', '…').trim()
        val asciiKey = forCompare.lowercase(Locale.ROOT)
        val genericAscii = setOf(
            "image", "photo", "picture", "figure", "diagram", "img", "icon",
            "photograph", "illustration", "graphic", "pic",
        )
        if (asciiKey in genericAscii) return null
        val genericCjk = setOf(
            "图片", "图像", "插图", "配图", "相片", "照片", "截图",
            "点击查看大图", "查看大图", "点图放大",
        )
        if (forCompare in genericCjk) return null
        return s
    }

    /** 图说里的超链接。没有链接时返回空列表，便于和旧缓存的 null 区分。 */
    internal fun ArticleContentParser.linkedCaptionSpans(el: Element): List<SpanSegment> {
        val spans = parseInlineContent(el, linkifyBareUrls = true)
        val hasLink = spans.any { seg ->
            (seg is SpanSegment.TextSpan && !seg.link.isNullOrBlank()) ||
                seg is SpanSegment.LinkDecorationSpan
        }
        return if (hasLink) spans else emptyList()
    }

    /** WordPress / Twemoji 等用 PNG/SVG 替换 emoji；当作块图/行内图会显示为超大插图。 */
    internal fun isEmojiRasterImageUrl(url: String): Boolean {
        val u = url.lowercase(Locale.ROOT)
        if (u.contains("twemoji")) return true
        if (u.contains("s.w.org/images/core/emoji")) return true
        if (u.contains("cdn.jsdelivr.net/gh/twitter/twemoji")) return true
        if (u.contains("/emoji/") && (u.endsWith(".png") || u.endsWith(".svg") || u.endsWith(".gif"))) return true
        return false
    }

    internal fun isEmojiRasterImageElement(el: Element): Boolean {
        val cls = el.className().lowercase(Locale.ROOT)
        if ("emoji" in cls || "wp-smiley" in cls || "smiley" in cls) return true
        val src = resolveMediaUrl(el).lowercase(Locale.ROOT)
        return src.isNotBlank() && isEmojiRasterImageUrl(src)
    }

    internal fun hexCodepointSegmentsToString(fileBase: String): String? {
        if (fileBase.isBlank()) return null
        val parts = fileBase.split('-').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        return runCatching {
            buildString {
                for (p in parts) {
                    if (!p.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) return@runCatching null
                    val cp = p.toInt(16)
                    if (!Character.isValidCodePoint(cp)) return@runCatching null
                    appendCodePoint(cp)
                }
            }
        }.getOrNull()
    }

    internal fun emojiRasterReplacementText(el: Element, src: String): String? {
        el.attr("alt").trim().takeIf { it.isNotEmpty() }?.let { return it }
        el.attr("title").trim().takeIf { it.isNotEmpty() }?.let { return it }
        val base = src.substringAfterLast('/').substringBeforeLast('.').substringBeforeLast('@')
        return hexCodepointSegmentsToString(base)
    }

    internal fun paragraphFromEmojiRasterIfAny(imgEl: Element, container: Element? = null): ArticleBlock.ParagraphBlock? {
        if (!isEmojiRasterImageElement(imgEl)) return null
        var src = resolveMediaUrl(imgEl)
        if (src.isBlank() && container != null) src = resolveMediaUrl(container)
        if (src.isBlank()) src = resolveImageUrlFromParentAnchor(imgEl)
        if (src.isBlank()) return null
        val t = emojiRasterReplacementText(imgEl, src)?.trim().orEmpty()
        if (t.isEmpty()) return null
        return ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = t)))
    }

    internal fun parseSvgElement(el: Element, captionOverride: String? = null): ArticleBlock? {
        if (SvgEmbeddedImageUrls.isDecorativeMarkup(el.outerHtml())) return null
        if (!SvgDrawableContentPolicy.hasDrawableContent(el)) return null
        val svgHtml = el.outerHtml()
        val w = el.attr("width").toIntOrNull()
        val h = el.attr("height").toIntOrNull()
        val caption = meaningfulImageCaption(captionOverride)
        SvgEmbeddedImageUrls.preferredRasterUrl(svgHtml)?.let { rasterUrl ->
            return ArticleBlock.ImageBlock(
                url = rasterUrl,
                caption = caption,
                width = w,
                height = h,
                captionSpans = emptyList(),
            )
        }
        return when {
            svgHtml.length > com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence.MAX_INLINE_SVG_MARKUP_CHARS ->
                ArticleBlock.UnsupportedBlock(
                    raw = svgHtml.take(200),
                    reason = "SVG 过大无法显示",
                )
            else -> ArticleBlock.SvgBlock(svgContent = svgHtml, width = w, height = h)
        }
    }

    /**
     * 独立图：先走链接包图升级（严），再 [parseImageElement]。
     * 废封面且无视频信号时返回 null，避免产出坏 ImageBlock。
     */
    internal fun parseStandaloneVisual(
        imgEl: Element,
        container: Element?,
        captionOverride: String? = null,
        captionSpans: List<SpanSegment> = emptyList(),
    ): ArticleBlock? {
        paragraphFromEmojiRasterIfAny(imgEl, container)?.let { return it }
        val anchor = imgEl.parent()?.takeIf { it.tagName().equals("a", ignoreCase = true) }
            ?: imgEl.closest("a")
        val href = resolveUrl(anchor, "href")
        val poster = resolveMediaUrl(imgEl).takeIf { ArticleMediaUrlUsability.isUsableRemotePoster(it) }
        val hints = buildString {
            if (anchor != null) {
                append(anchor.className())
                append(' ')
                append(anchor.id())
                append(' ')
                append(anchor.attr("rel"))
            }
            append(' ')
            append(imgEl.className())
            append(' ')
            append(container?.className().orEmpty())
        }
        return when (ArticleLinkedVideoPromotion.decide(href, poster, hints)) {
            ArticleLinkedVideoPromotion.Decision.Video -> {
                if (href.isBlank()) null
                else ArticleBlock.VideoBlock(
                    url = href,
                    poster = poster,
                    provider = ArticleLinkedVideoPromotion.providerHint(href),
                )
            }
            ArticleLinkedVideoPromotion.Decision.Skip -> null
            ArticleLinkedVideoPromotion.Decision.Image ->
                parseImageElement(
                    imgEl,
                    captionOverride = captionOverride,
                    captionSpans = captionSpans,
                    container = container,
                )
        }
    }

    internal fun parseImageElement(
        el: Element,
        captionOverride: String? = null,
        captionSpans: List<SpanSegment> = emptyList(),
        container: Element? = null,
    ): ArticleBlock.ImageBlock? {
        var src = resolveMediaUrl(el)
        if (src.isBlank() && container != null) src = resolveMediaUrl(container)
        if (src.isBlank()) src = resolveImageUrlFromParentAnchor(el)
        src = preferRasterOverRemoteSvg(el, container, src)
        if (src.isBlank() || !ArticleMediaUrlUsability.isUsableMediaCandidate(src)) return null
        if (isEmojiRasterImageElement(el)) return null
        val captionRaw = captionOverride
            ?: el.attr("alt").takeIf { it.isNotBlank() }
            ?: el.attr("title").takeIf { it.isNotBlank() }
        val caption = meaningfulImageCaption(captionRaw)
        val width = el.attr("width").toIntOrNull()
            ?: el.attr("w").toIntOrNull()
        val height = el.attr("height").toIntOrNull()
            ?: el.attr("h").toIntOrNull()
        recordMediaHint(displayUrl = src, img = el, container = container ?: el.parent())
        return ArticleBlock.ImageBlock(
            url = src,
            caption = caption,
            width = width,
            height = height,
            captionSpans = if (caption != null && captionOverride != null) captionSpans else emptyList(),
        )
    }

    internal fun parsePictureElement(el: Element): ArticleBlock.ImageBlock? {
        val img = el.select("img, amp-img").firstOrNull()
        var src = resolveBestPictureUrl(el, img)
        src = preferRasterOverRemoteSvg(img, el, src)
        if (src.isBlank()) return null
        if (img != null && isEmojiRasterImageElement(img)) return null
        val captionRaw = img?.attr("alt")?.takeIf { it.isNotBlank() }
            ?: img?.attr("title")?.takeIf { it.isNotBlank() }
        val caption = meaningfulImageCaption(captionRaw)
        val width = img?.attr("width")?.toIntOrNull()
            ?: img?.attr("w")?.toIntOrNull()
        val height = img?.attr("height")?.toIntOrNull()
            ?: img?.attr("h")?.toIntOrNull()
        recordMediaHint(displayUrl = src, img = img ?: el, container = el.closest("figure") ?: el.parent())
        return ArticleBlock.ImageBlock(
            url = src,
            caption = caption,
            width = width,
            height = height,
            captionSpans = emptyList(),
        )
    }

    internal fun parseVideoElement(el: Element): ArticleBlock.VideoBlock? {
        val src = resolveMediaUrl(el)
            .ifBlank { resolveMediaUrl(el.select("source").firstOrNull()) }
        if (src.isBlank()) return null
        val poster = resolveMediaUrl(el, "poster").takeIf { it.isNotBlank() }
        return ArticleBlock.VideoBlock(url = src, poster = poster, provider = null)
    }

    /**
     * 段落内嵌 iframe/video/embed（常见于 IT 之家居中 B 站）：[parseInlineContent] 无法生成块级视频，在此提升。
     * - 无可见正文时：按文档顺序输出全部嵌入（含包在 span 内的 iframe）。
     * - 有正文且存在**直接子节点**为嵌入时：按子节点顺序交替输出段落与 [ArticleBlock.VideoBlock]。
     */
    internal fun tryAppendParagraphEmbeddedVideoBlocks(el: Element, out: MutableList<ArticleBlock>): Boolean {
        val media = el.select("iframe, video, embed")
        if (media.isEmpty()) return false
        val textBlank = normalizeText(el.text()).isBlank()
        if (textBlank) {
            for (node in media) {
                when (node.tagName().lowercase()) {
                    "iframe", "amp-iframe" -> {
                        val blocks = resolveIframeBlocks(node)
                        if (blocks.isNotEmpty()) out.addAll(blocks)
                        else addIframeOrEmbedSrcAsClickableLink(node, out)
                    }
                    "video", "amp-video" -> parseVideoElement(node)?.let { out.add(it) }
                    "embed" -> {
                        val blocks = resolveIframeBlocks(node)
                        if (blocks.isNotEmpty()) out.addAll(blocks)
                        else addIframeOrEmbedSrcAsClickableLink(node, out)
                    }
                    else -> Unit
                }
            }
            return true
        }
        val hasDirectEmbed = el.children().any {
            val t = it.tagName().lowercase()
            t == "iframe" || t == "amp-iframe" || t == "video" || t == "amp-video" || t == "embed"
        }
        if (!hasDirectEmbed) return false
        val styleAttrs = parseInlineStyle(el.attr("style"))
        val textAlign = parseTextAlignToInt(styleAttrs.textAlign ?: el.attr("align"))
        val textIndent = styleAttrs.textIndent
        val direction = styleAttrs.direction ?: el.attr("dir").takeIf { it.isNotBlank() }
        val writingMode = styleAttrs.writingMode
        val preserveWs = styleAttrs.whiteSpace in listOf("pre", "pre-wrap", "pre-line")
        val buf = mutableListOf<SpanSegment>()
        fun flushPara() {
            if (buf.isNotEmpty()) {
                out.add(
                    ArticleBlock.ParagraphBlock(
                        spans = mergeTextSpans(buf),
                        textAlign = textAlign,
                        textIndent = textIndent,
                        direction = direction,
                        writingMode = writingMode,
                    )
                )
                buf.clear()
            }
        }
        for (node in el.childNodes()) {
            when (node) {
                is TextNode -> {
                    val text = if (preserveWs) node.text() else normalizeInlineText(node.text())
                    if (text.isNotEmpty()) buf.add(SpanSegment.TextSpan(text = text, preserveWhitespace = preserveWs))
                }
                is Element -> {
                    when (node.tagName().lowercase()) {
                        "iframe", "amp-iframe" -> {
                            val blocks = resolveIframeBlocks(node)
                            if (blocks.isNotEmpty()) {
                                flushPara()
                                out.addAll(blocks)
                            } else {
                                flushPara()
                                addIframeOrEmbedSrcAsClickableLink(node, out)
                            }
                        }
                        "video", "amp-video" -> parseVideoElement(node)?.let {
                            flushPara()
                            out.add(it)
                        }
                        "embed" -> {
                            val blocks = resolveIframeBlocks(node)
                            if (blocks.isNotEmpty()) {
                                flushPara()
                                out.addAll(blocks)
                            } else {
                                flushPara()
                                addIframeOrEmbedSrcAsClickableLink(node, out)
                            }
                        }
                        else -> buf.addAll(parseInlineContent(node, preserveWhitespace = preserveWs, linkifyBareUrls = true))
                    }
                }
                else -> Unit
            }
        }
        flushPara()
        return true
    }

    internal fun addIframeOrEmbedSrcAsClickableLink(el: Element, out: MutableList<ArticleBlock>) {
        val src = resolveUrl(el, "src").ifBlank { resolveUrl(el, "data") }
        if (src.isBlank()) return
        out.add(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = src, link = src))))
    }

    internal fun parseIframeAsVideo(el: Element): ArticleBlock.VideoBlock? {
        val src = resolveUrl(el, "src")
        if (src.isBlank()) return null
        val lower = src.lowercase()
        val isVideoEmbed = lower.contains("youtube.com") ||
            lower.contains("youtu.be") ||
            lower.contains("vimeo.com") ||
            lower.contains("bilibili.com") ||
            lower.contains("youku.com") ||
            lower.contains("iqiyi.com") ||
            lower.contains("qq.com") ||
            lower.contains("diantv.tmtpost.com")
        if (!isVideoEmbed) return null
        val provider = when {
            lower.contains("youtube") || lower.contains("youtu.be") -> "youtube"
            lower.contains("vimeo") -> "vimeo"
            lower.contains("bilibili") -> "bilibili"
            lower.contains("youku") -> "youku"
            lower.contains("iqiyi") -> "iqiyi"
            lower.contains("qq.com") -> "qq"
            lower.contains("diantv.tmtpost.com") -> "diantv"
            else -> null
        }
        return ArticleBlock.VideoBlock(url = src, poster = null, provider = provider)
    }

    /** 白名单 URL 判断：只有名单内的 iframe 用原生/嵌入渲染，其他保持链接回退行为。 */
    internal fun isInteractiveEmbed(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("img.ithome.com/app/calendar/event_card.html")
    }

    internal fun eventCardBlocksFromUrl(url: String, title: String?): List<ArticleBlock.EventCardBlock> {
        val ids = com.xmankevin.lightspot.data.migration.ArticleBlockEmbedMigration.parseEventIds(url)
        if (ids.isEmpty()) return emptyList()
        val iframeTitle = title?.takeIf { it.isNotBlank() }
        return ids.map { ArticleBlock.EventCardBlock(eventId = it, iframeTitle = iframeTitle) }
    }

    /**
     * 统一 iframe/embed 决策链：
     * 1. parseIframeAsVideo → VideoBlock
     * 2. isInteractiveEmbed → EventCardBlock（可多 id 拆卡）
     * 3. return emptyList（调用方按需 fallback 为可点击链接）
     */
    internal fun resolveIframeBlocks(el: Element): List<ArticleBlock> {
        parseIframeAsVideo(el)?.let { return listOf(it) }
        val src = resolveUrl(el, "src").ifBlank { resolveUrl(el, "data") }
        if (src.isNotBlank() && isInteractiveEmbed(src)) {
            val cards = eventCardBlocksFromUrl(src, el.attr("title"))
            if (cards.isNotEmpty()) return cards
        }
        return emptyList()
    }

    internal fun appendStandaloneImagesIfAny(el: Element, out: MutableList<ArticleBlock>): Boolean {
        val directImageChildren = el.children().flatMap { child ->
            when (child.tagName().lowercase()) {
                "img", "amp-img" -> listOf(child)
                // 常见结构：<p><a><img .../></a></p>
                "a" -> child.children().filter {
                    val t = it.tagName().lowercase()
                    t == "img" || t == "amp-img"
                }
                else -> emptyList()
            }
        }
        if (directImageChildren.isEmpty()) return false
        val hasOnlyImageLikeChildren = el.childNodes().all { node ->
            when (node) {
                is TextNode -> normalizeText(node.text()).isEmpty()
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag == "img" || tag == "amp-img" || tag == "br") {
                        true
                    } else if (tag == "a") {
                        val anchorTextEmpty = normalizeText(node.text()).isEmpty()
                        val anchorOnlyImages = node.children().all { c ->
                            val ct = c.tagName().lowercase()
                            ct == "img" || ct == "amp-img" || ct == "br"
                        }
                        anchorTextEmpty || anchorOnlyImages
                    } else {
                        false
                    }
                }
                else -> true
            }
        }
        if (!hasOnlyImageLikeChildren) return false
        for (imgEl in directImageChildren) {
            parseStandaloneVisual(imgEl, container = el)?.let(out::add)
        }
        return true
    }

    internal fun mapOlTypeToStyleType(type: String): String = when (type) {
        "1" -> "decimal"
        "a" -> "lower-alpha"
        "A" -> "upper-alpha"
        "i" -> "lower-roman"
        "I" -> "upper-roman"
        else -> "decimal"
    }

    internal fun parseListBlock(el: Element): ArticleBlock.ListBlock? {
        val ordered = el.tagName().lowercase() == "ol"
        val startIndex = el.attr("start").toIntOrNull() ?: 1
        val typeAttr = el.attr("type").takeIf { it.isNotBlank() }
        val styleAttrs = parseInlineStyle(el.attr("style"))
        val listStyleType = styleAttrs.listStyleType ?: typeAttr?.let { mapOlTypeToStyleType(it) }
        val reversed = el.hasAttr("reversed")
        val items = el.children()
            .filter { it.tagName().equals("li", ignoreCase = true) }
            .mapNotNull { parseListItem(it) }
        if (items.isEmpty()) return null
        return ArticleBlock.ListBlock(
            ordered = ordered,
            items = items,
            startIndex = startIndex,
            listStyleType = listStyleType,
            reversed = reversed
        )
    }

    internal fun parseListItem(li: Element): ListItem? {
        val directSpans = mutableListOf<SpanSegment>()
        val childLists = mutableListOf<ListItem>()
        for (node in li.childNodes()) {
            when (node) {
                is TextNode -> {
                    val text = normalizeText(node.text())
                    if (text.isNotEmpty()) directSpans.add(SpanSegment.TextSpan(text = text))
                }
                is Element -> {
                    when (node.tagName().lowercase()) {
                        "ul", "ol", "menu" -> parseListBlock(node)?.items?.let { childLists.addAll(it) }
                        else -> directSpans.addAll(parseInlineContent(node, preserveWhitespace = false, linkifyBareUrls = true))
                    }
                }
                else -> Unit
            }
        }
        if (directSpans.isEmpty() && childLists.isEmpty()) return null
        val spans = mergeTextSpans(if (directSpans.isNotEmpty()) directSpans else listOf(SpanSegment.TextSpan(text = "")))
        val children = if (childLists.isEmpty()) null else childLists
        return ListItem(spans = spans, children = children)
    }

    internal fun simplifyMathEl(el: Element): String {
        val sb = StringBuilder()
        for (child in el.childNodes()) {
            when (child) {
                is TextNode -> sb.append(child.text())
                is Element -> {
                    when (child.tagName().lowercase()) {
                        "msup" -> {
                            val ch = child.children()
                            if (ch.size >= 2) {
                                sb.append(simplifyMathEl(ch[0])).append("^").append(simplifyMathEl(ch[1]))
                            } else sb.append(child.text())
                        }
                        "msub" -> {
                            val ch = child.children()
                            if (ch.size >= 2) {
                                sb.append(simplifyMathEl(ch[0])).append("_").append(simplifyMathEl(ch[1]))
                            } else sb.append(child.text())
                        }
                        "mfrac" -> {
                            val ch = child.children()
                            if (ch.size >= 2) {
                                sb.append(simplifyMathEl(ch[0])).append("/").append(simplifyMathEl(ch[1]))
                            } else sb.append(child.text())
                        }
                        else -> sb.append(simplifyMathEl(child))
                    }
                }
                else -> Unit
            }
        }
        return sb.toString()
    }

    internal fun parseDefinitionList(el: Element): List<DefinitionItem> {
        val items = mutableListOf<DefinitionItem>()
        var currentTermSpans = mutableListOf<SpanSegment>()
        var currentDefs = mutableListOf<List<SpanSegment>>()
        for (node in el.children()) {
            when (node.tagName().lowercase()) {
                "dt" -> {
                    if (currentTermSpans.isNotEmpty() || currentDefs.isNotEmpty()) {
                        items.add(DefinitionItem(term = mergeTextSpans(currentTermSpans), definitions = currentDefs))
                        currentTermSpans = mutableListOf()
                        currentDefs = mutableListOf()
                    }
                    currentTermSpans.addAll(parseInlineContent(node, preserveWhitespace = false, linkifyBareUrls = true))
                }
                "dd" -> {
                    val defSpans = parseInlineContent(node, preserveWhitespace = false, linkifyBareUrls = true)
                    if (defSpans.isNotEmpty()) currentDefs.add(defSpans)
                }
                else -> Unit
            }
        }
        if (currentTermSpans.isNotEmpty() || currentDefs.isNotEmpty()) {
            items.add(DefinitionItem(term = mergeTextSpans(currentTermSpans), definitions = currentDefs))
        }
        return items
    }


    /** IT 之家等站点用无 [a] 的 span 承载外链（class 含 link-text-start-with-http），需补 link 供点击跳转。 */
    internal fun linkifyBareUrlSpans(spans: List<SpanSegment>): List<SpanSegment> =
        spans.map { seg ->
            if (seg !is SpanSegment.TextSpan || seg.link != null) return@map seg
            normalizeBareUrl(seg.text)?.let { url -> seg.copy(link = url) } ?: seg
        }

    internal fun normalizeBareUrl(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val candidate = trimmed.trimEnd('.', ',', ';', ':', ')', ']', '>', '"', '\'', '…')
        return candidate.takeIf { BARE_URL_PATTERN.matches(it) }
    }

    private val BARE_URL_PATTERN = Regex("""^https?://\S+$""", RegexOption.IGNORE_CASE)

    internal fun textSpanHasSameStyle(a: SpanSegment.TextSpan, b: SpanSegment.TextSpan): Boolean =
        a.bold == b.bold && a.italic == b.italic && a.underline == b.underline &&
        a.strikethrough == b.strikethrough && a.code == b.code &&
        a.superscript == b.superscript && a.subscript == b.subscript &&
        a.highlight == b.highlight && a.small == b.small &&
        a.color == b.color && a.backgroundColor == b.backgroundColor &&
        a.link == b.link && a.fontSize == b.fontSize && a.preserveWhitespace == b.preserveWhitespace &&
        a.textTransform == b.textTransform && a.letterSpacing == b.letterSpacing

    internal fun mergeTextSpans(spans: List<SpanSegment>): List<SpanSegment> {
        if (spans.isEmpty()) return spans
        val merged = mutableListOf<SpanSegment>()
        for (seg in spans) {
            val last = merged.lastOrNull()
            if (seg is SpanSegment.TextSpan && last is SpanSegment.TextSpan && textSpanHasSameStyle(last, seg)) {
                merged[merged.lastIndex] = last.copy(text = last.text + seg.text)
            } else {
                merged.add(seg)
            }
        }
        return merged
    }
}
