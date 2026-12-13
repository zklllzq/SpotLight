package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.LATIN_STOPWORDS
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.allIndexOfLooseLatin
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.cjkCount
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.closestIndex
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.distinctiveLatinWords
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.distinctiveNumbers
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.fullCjkRunAt
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.indexOfWholeNumber
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.isAttributionAnchor
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.isAttributionDestClause
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.isCjk
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.matchLatinLen
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.phraseAround
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.splitClauses
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.splitClausesWithStarts
import com.xmankevin.lightspot.data.llm.translate.TranslatedLinkAnchorTokens.statisticNumbers

/**
 * 解析 HTML 中的链接：翻译输入保留可见锚点文字（让模型译出链上用语），
 * 生成后再按段落相对位置把 href 套回译文。
 *
 * 叙述锚点走 [TranslationLinkLexicon] 词核，套在已对齐从句内；
 * 套链前的段结构由调用方定：模型多段先 [TranslatedHtmlOverSplit]，过粗单段再 Realign。
 */
object HtmlLinkParser {

    private const val PLACEHOLDER_PREFIX = "\u200B[LINK:"
    private const val PLACEHOLDER_SUFFIX = "]\u200B"

    data class ParseResult(
        val textWithPlaceholders: String,
        val links: List<Pair<String, String>>,
    )

    /**
     * 抽出 (锚点文字, href)，正文转为按块 `\n\n` 分隔的纯文本，**锚点可见文字留在句中**。
     * 不再把链替换成 `[LINK:n]`：端侧模型会漏译链上用语，并按提示词胡写 `[LINK：数字]`。
     */
    fun extractLinksAndReplaceWithPlaceholders(html: String): ParseResult {
        val doc = Jsoup.parse(html)
        doc.select("script, style").remove()
        val links = doc.select("a[href]").mapNotNull { a ->
            val href = a.attr("abs:href").ifBlank { a.attr("href") }.trim()
            if (href.isBlank()) {
                null
            } else {
                val anchorText = a.ownText().trim().ifBlank { a.text().trim() }
                anchorText to href
            }
        }
        val text = bodyToParagraphPlain(doc.body())
        return ParseResult(text, links)
    }

    internal fun bodyToParagraphPlain(body: Element): String {
        // RSS 也会直接给出「文本 <a>链接</a> 文本」，只枚举 children() 会丢失两侧文本。
        val raw = buildString {
            for (node in body.childNodes()) {
                when {
                    node is TextNode -> append(node.wholeText)
                    node is Element && node.isBlock -> append("\n\n").append(node.wholeText().trim()).append("\n\n")
                    node is Element && node.tagName() == "br" -> append('\n')
                    node is Element -> append(node.wholeText())
                }
            }
        }
        return raw.replace('\u00a0', ' ').replace(Regex("""\n(?:[ \t]*\n)+"""), "\n\n").trim()
    }

    fun replacePlaceholdersWithLinks(
        translatedBodyWithPlaceholders: String,
        links: List<Pair<String, String>>,
        translatedAnchors: List<String>,
    ): String {
        var result = translatedBodyWithPlaceholders
        links.forEachIndexed { i, (_, href) ->
            val anchor = translatedAnchors.getOrNull(i)?.takeIf { it.isNotBlank() } ?: links.getOrNull(i)?.first ?: href
            val escapedHref = href.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val escapedAnchor = anchor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val linkTag = """<a href="$escapedHref">$escapedAnchor</a>"""
            result = result.replace("$PLACEHOLDER_PREFIX$i$PLACEHOLDER_SUFFIX", linkTag)
            result = result.replace("[LINK:$i]", linkTag)
        }
        return result
    }

    fun applyLinksToTranslatedBody(
        translatedBody: String,
        links: List<Pair<String, String>>,
        translatedAnchors: List<String>? = null,
    ): String {
        if (links.isEmpty() || translatedBody.isBlank()) return translatedBody
        val anchors = if (translatedAnchors != null && translatedAnchors.size == links.size) {
            translatedAnchors
        } else {
            links.map { it.first }
        }
        var result = replacePlaceholdersWithLinks(translatedBody, links, anchors)
        links.forEachIndexed { i, (origAnchor, href) ->
            if (href.isNotBlank() && result.contains(href)) {
                return@forEachIndexed
            }
            val preferred = translatedAnchors?.getOrNull(i)?.takeIf { it.length >= 2 }
            if (preferred != null) {
                wrapFirstUnlinkedOccurrence(result, preferred, href)?.let { result = it }
                if (href.isNotBlank() && result.contains(href)) {
                    result = stripUnlinkedSourceAnchor(result, origAnchor)
                    return@forEachIndexed
                }
            }
            result = attachLinkInParagraph(result, origAnchor, href, origAnchor)
        }
        return result
    }

    private fun parseInnerHtml(html: String): org.jsoup.nodes.Document {
        val doc = Jsoup.parseBodyFragment(html)
        doc.outputSettings().prettyPrint(false)
        return doc
    }

    private fun isInsideAnchor(node: org.jsoup.nodes.Node): Boolean {
        var p = node.parent()
        while (p != null) {
            if (p is Element && p.tagName().equals("a", ignoreCase = true)) return true
            p = p.parent()
        }
        return false
    }

    private fun firstUnlinkedTextNodeContaining(root: Element, needle: String): Pair<TextNode, Int>? {
        fun walk(el: Element): Pair<TextNode, Int>? {
            for (n in el.childNodes().toList()) {
                when (n) {
                    is TextNode -> {
                        if (!isInsideAnchor(n)) {
                            val idx = n.wholeText.indexOf(needle, ignoreCase = true)
                            if (idx >= 0) return n to idx
                        }
                    }
                    is Element -> walk(n)?.let { return it }
                }
            }
            return null
        }
        return walk(root)
    }

    internal fun wrapFirstUnlinkedOccurrence(text: String, needle: String, href: String): String? {
        if (needle.isBlank() || needle.length < 2) return null
        val doc = parseInnerHtml(text)
        val hit = firstUnlinkedTextNodeContaining(doc.body(), needle) ?: return null
        val (node, idx) = hit
        val t = node.wholeText
        val matched = t.substring(idx, idx + needle.length)
        val before = t.substring(0, idx)
        val after = t.substring(idx + needle.length)
        val a = Element("a").attr("href", href)
        a.appendChild(TextNode(matched))
        when {
            before.isEmpty() && after.isEmpty() -> node.replaceWith(a)
            before.isEmpty() -> {
                node.replaceWith(a)
                a.after(TextNode(after))
            }
            else -> {
                node.text(before)
                node.after(a)
                if (after.isNotEmpty()) a.after(TextNode(after))
            }
        }
        return doc.body().html()
    }

    private fun deleteFirstUnlinkedOccurrence(text: String, needle: String): String? {
        if (needle.isBlank() || needle.length < 2) return null
        val doc = parseInnerHtml(text)
        val hit = firstUnlinkedTextNodeContaining(doc.body(), needle) ?: return null
        val (node, idx) = hit
        val t = node.wholeText
        var start = idx
        var end = idx + needle.length
        if (start > 0 && t[start - 1] in "$€£¥") start--
        while (start > 0 && t[start - 1].isWhitespace()) start--
        while (end < t.length && t[end].isWhitespace()) end++
        node.text((t.substring(0, start) + t.substring(end)).replace(Regex(" {2,}"), " "))
        return doc.body().html()
    }

    internal fun stripUnlinkedSourceAnchor(html: String, anchor: String): String {
        if (anchor.isBlank()) return html
        val candidates = buildList {
            add(anchor)
            add("a $anchor")
            add("the $anchor")
            add("A $anchor")
            add("The $anchor")
            val last = anchor.trim().substringAfterLast(' ')
            if (last.length >= 4 && !last.equals(anchor, ignoreCase = true)) add(last)
        }
        var result = html
        for (c in candidates) {
            deleteFirstUnlinkedOccurrence(result, c)?.let { result = it }
        }
        return result.replace(Regex(" {2,}"), " ")
    }

    fun applySourceBlockLinksToTranslatedHtml(
        translatedHtml: String,
        sourceHtml: String?,
        translatedAnchors: List<String>? = null,
    ): String {
        if (sourceHtml.isNullOrBlank() || translatedHtml.isBlank()) return translatedHtml
        val sourceBlocks = Jsoup.parseBodyFragment(sourceHtml).body().children()
        val linksPerBlock = sourceBlocks.map { block ->
            block.select("a[href]").mapNotNull { a ->
                val href = a.attr("abs:href").ifBlank { a.attr("href") }.trim()
                if (href.isBlank()) {
                    null
                } else {
                    val text = a.ownText().trim().ifBlank { a.text().trim() }
                    text to href
                }
            }
        }
        val allLinks = linksPerBlock.flatten()
        if (allLinks.isEmpty()) return translatedHtml
        val groundedAnchors = sanitizeTranslatedAnchors(
            translatedAnchors,
            allLinks.map { it.first },
        )
        var working = translatedHtml
        if (working.contains("[LINK", ignoreCase = true)) {
            working = applyLinksToTranslatedBody(working, allLinks, groundedAnchors)
            working = TranslationPostProcessor.sanitizePlain(working)
        }
        val divIdx = working.indexOf("<div")
        val stylePrefix = if (divIdx > 0) working.substring(0, divIdx) else ""
        val divFragment = if (divIdx >= 0) working.substring(divIdx) else working
        val doc = Jsoup.parseBodyFragment(divFragment)
        val div = doc.body().selectFirst("div.ls-translated-html")
        val transPs = (div?.children() ?: doc.body().children()).filter { it.tagName() == "p" }
        if (transPs.isEmpty()) {
            return applyLinksToTranslatedBody(working, allLinks, groundedAnchors)
        }
        val aligned = alignDestParagraphsToSource(transPs, sourceBlocks)
        var globalIndex = 0
        sourceBlocks.forEachIndexed { i, src ->
            val links = linksPerBlock[i]
            if (links.isEmpty()) return@forEachIndexed
            val sourcePlain = src.text()
            val destEl = aligned.getOrNull(i)
                ?: bestDestParagraphForLinks(transPs, sourcePlain, links.map { it.first })
                ?: transPs.getOrNull(
                    ((i + 0.5) / sourceBlocks.size.coerceAtLeast(1) * transPs.size)
                        .toInt()
                        .coerceIn(0, transPs.lastIndex),
                )
            if (destEl == null) {
                globalIndex += links.size
                return@forEachIndexed
            }
            var inner = destEl.html()
            links.forEach { (anchor, href) ->
                val preferred = groundedAnchors?.getOrNull(globalIndex)
                inner = attachLinkInParagraph(inner, anchor, href, sourcePlain, preferred)
                globalIndex++
            }
            destEl.html(inner)
        }
        val rebuilt = if (div != null) {
            div.outerHtml()
        } else {
            // 无展示壳时按全部子元素重建：只挑 <p> 会把 h3/ul 等块级元素整段丢掉
            doc.body().children().joinToString("") { it.outerHtml() }
        }
        val htmlOut = if (stylePrefix.isNotEmpty()) stylePrefix + rebuilt else rebuilt
        return htmlOut
    }

    /**
     * 1:1 段对齐失败时（译文多插段/段数漂移）：按专名/数字/锚点残留在全文 `<p>` 里找最可能承载链接的段。
     */
    private fun bestDestParagraphForLinks(
        transPs: List<Element>,
        sourcePlain: String,
        anchors: List<String>,
    ): Element? {
        if (transPs.isEmpty()) return null
        var best: Element? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (dest in transPs) {
            val destText = dest.text()
            if (destText.length < 4) continue
            var score = paragraphAlignScore(sourcePlain, destText)
            for (anchor in anchors) {
                if (anchor.length >= 4 && destText.contains(anchor, ignoreCase = true)) {
                    score += 0.85
                }
                for (w in distinctiveLatinWords(anchor)) {
                    if (destText.contains(w, ignoreCase = true) ||
                        destText.contains(w.replace("-", " "), ignoreCase = true)
                    ) {
                        score += 0.35
                    }
                }
                for (n in distinctiveNumbers(anchor)) {
                    if (destText.contains(n)) score += 0.25
                }
            }
            if (score > bestScore) {
                bestScore = score
                best = dest
            }
        }
        return best.takeIf { bestScore >= 0.28 }
    }

    private fun paragraphAlignScore(sourcePlain: String, destPlain: String): Double {
        if (sourcePlain.isBlank() || destPlain.isBlank()) return 0.0
        val numsS = distinctiveNumbers(sourcePlain).toSet()
        val numsD = distinctiveNumbers(destPlain).toSet()
        val numScore = when {
            numsS.isEmpty() -> 0.0
            else -> numsS.intersect(numsD).size.toDouble() / numsS.size.toDouble()
        }
        val wordsS = distinctiveLatinWords(sourcePlain).map { it.lowercase() }.toSet()
        val destLower = destPlain.lowercase()
        val latinScore = when {
            wordsS.isEmpty() -> 0.0
            else -> wordsS.count { destLower.contains(it) }.toDouble() / wordsS.size.toDouble()
        }
        return numScore * 0.72 + latinScore * 0.28
    }

    private fun alignDestParagraphsToSource(
        transPs: List<Element>,
        sourceBlocks: List<Element>,
    ): List<Element?> {
        val used = BooleanArray(transPs.size)
        val out = MutableList<Element?>(sourceBlocks.size) { null }
        sourceBlocks.forEachIndexed { si, src ->
            val srcPlain = src.text()
            var bestJ = -1
            var best = Double.NEGATIVE_INFINITY
            transPs.forEachIndexed { dj, dest ->
                if (used.getOrNull(dj) == true) return@forEachIndexed
                val destText = dest.text()
                val leftoverBonus = src.select("a").map { a ->
                    a.ownText().trim().ifBlank { a.text().trim() }
                }.any { it.length >= 2 && destText.contains(it, ignoreCase = true) }
                val score = paragraphAlignScore(srcPlain, destText) -
                    0.05 * kotlin.math.abs(si - dj) +
                    if (leftoverBonus) 0.55 else 0.0
                if (score > best) {
                    best = score
                    bestJ = dj
                }
            }
            if (bestJ >= 0 && best >= 0.22) {
                used[bestJ] = true
                out[si] = transPs[bestJ]
            } else if (transPs.size == sourceBlocks.size && si < transPs.size && !used[si]) {
                used[si] = true
                out[si] = transPs[si]
            }
        }
        return out
    }

    private val LEFT_MEASURE_CHARS = setOf('约', '近', '逾', '超', '达')

    /**
     * 有数字/专名的锚点：只套从数字到专名的最短跨度（左侧最多带「约/近」），
     * 避免把整句「仅在某某平台…」都做成链接文字。
     */
    private fun distinctiveTokenSpan(destPlain: String, anchor: String, hint: Int): String? {
        val nums = distinctiveNumbers(anchor)
        val words = distinctiveLatinWords(anchor)
        if (nums.isEmpty() && words.isEmpty()) return null
        val starts = mutableListOf<Int>()
        val ends = mutableListOf<Int>()
        for (n in nums) {
            val i = closestIndex(indexOfWholeNumber(destPlain, n), hint) ?: continue
            starts.add(i)
            ends.add(i + n.length)
        }
        for (w in words) {
            val i = closestIndex(allIndexOfLooseLatin(destPlain, w), hint) ?: continue
            starts.add(i)
            ends.add(i + matchLatinLen(destPlain, i, w))
        }
        if (starts.isEmpty()) return null
        var i = starts.min()
        var j = ends.max()
        while (i > 0 && destPlain[i - 1].isWhitespace()) i--
        if (i > 0 && destPlain[i - 1] in LEFT_MEASURE_CHARS) i--
        // 拉丁专名后最多带「组别/类别」等短范畴词，禁止吞到「统治地位」整句
        val rest = destPlain.substring(j)
        val gloss = Regex("""^[ \u00a0]*[组别类别级]{1,3}""").find(rest)
        j = if (gloss != null) {
            j + gloss.value.length
        } else {
            var k = j
            while (k < destPlain.length && destPlain[k].isWhitespace()) k++
            k
        }
        val s = destPlain.substring(i, j).trim()
        return s.takeIf { it.length in 2..28 }
    }

    private fun destHintIndex(sourcePlain: String, destPlain: String, anchor: String): Int {
        val clause = mappedDestClause(sourcePlain, destPlain, anchor) ?: return 0
        val at = destPlain.indexOf(clause)
        return if (at >= 0) at else 0
    }

    /**
     * 中文译文逗号往往比英文多，按从句序号比例会把短锚点套到后面的营收句。
     * 锚点本身无数字时：不得套到含原文统计数字（50、70、1.89…）的从句。
     */
    private fun mappedDestClause(sourcePlain: String, destPlain: String, anchor: String): String? {
        val dst = splitClausesWithStarts(destPlain)
        if (dst.isEmpty()) return null
        val srcIdx = sourcePlain.indexOf(anchor, ignoreCase = true).coerceAtLeast(0)
        val destAt = (
            (srcIdx + anchor.length / 2.0) /
                sourcePlain.length.coerceAtLeast(1) * destPlain.length
            ).toInt().coerceIn(0, destPlain.lastIndex.coerceAtLeast(0))
        val numbered = distinctiveNumbers(anchor)
        if (numbered.isNotEmpty()) {
            dst.firstOrNull { (clause, _) -> numbered.any { clause.contains(it) } }?.let { return it.first }
        }
        val verbalHits = dst.filter { (clause, _) ->
            TranslationLinkLexicon.destCoresForAnchor(anchor).any { needle -> clause.contains(needle) }
        }
        if (verbalHits.isNotEmpty()) {
            return verbalHits.minByOrNull { (clause, start) ->
                val mid = start + clause.length / 2.0
                kotlin.math.abs(mid - destAt) + clause.length
            }?.first
        }
        val stats = statisticNumbers(sourcePlain)
        val withoutStats = dst.filter { (clause, _) -> stats.none { clause.contains(it) } }
        if (isAttributionAnchor(anchor)) {
            val attr = withoutStats.filter { isAttributionDestClause(it.first) }
            if (attr.isNotEmpty()) {
                return attr.minByOrNull { (clause, start) ->
                    val mid = start + clause.length / 2.0
                    kotlin.math.abs(mid - destAt) + clause.length * 3.0
                }?.first
            }
        }
        val shortPreferred = withoutStats.filter { it.first.length in 6..24 }
        val pool = when {
            shortPreferred.isNotEmpty() -> shortPreferred
            withoutStats.isNotEmpty() -> withoutStats
            else -> dst.filter { it.first.length in 6..24 }.ifEmpty { dst }
        }
        return pool.minByOrNull { (clause, start) ->
            val mid = start + clause.length / 2.0
            kotlin.math.abs(mid - destAt) + clause.length * 3.0
        }?.first
    }

    /**
     * 丢弃未接地或串台的短译：纯数字、以及夹带了其它链接专名/数字的合并行。
     */
    internal fun sanitizeTranslatedAnchors(
        preferred: List<String>?,
        sourceAnchors: List<String>,
    ): List<String>? {
        if (preferred == null) return null
        val tokens = sourceAnchors.map { a ->
            (
                distinctiveLatinWords(a).map { it.lowercase() } +
                    distinctiveNumbers(a).filter { it.length >= 2 }
                ).toSet()
        }
        return preferred.mapIndexed { i, raw ->
            val p = raw.trim()
            if (p.length < 2 || p.matches(Regex("""^\d{1,3}$"""))) {
                ""
            } else {
                val lower = p.lowercase()
                val stolen = tokens.indices.any { j ->
                    j != i && tokens.getOrNull(j).orEmpty().any { tok ->
                        tok.length >= 3 && lower.contains(tok)
                    }
                }
                if (stolen) "" else p
            }
        }
    }

    private fun wrapUnlinkedOccurrenceNearestTo(
        text: String,
        needle: String,
        href: String,
        hintInPlain: Int,
    ): String? {
        if (needle.isBlank() || needle.length < 2) return null
        val doc = parseInnerHtml(text)
        data class Hit(val node: TextNode, val idxInNode: Int, val idxInPlain: Int)
        val hits = mutableListOf<Hit>()
        var plainAt = 0
        fun walk(el: Element) {
            for (n in el.childNodes()) {
                when (n) {
                    is TextNode -> {
                        val t = n.wholeText
                        if (!isInsideAnchor(n)) {
                            var from = 0
                            while (from <= t.length - needle.length) {
                                val i = t.indexOf(needle, from, ignoreCase = true)
                                if (i < 0) break
                                hits.add(Hit(n, i, plainAt + i))
                                from = i + 1
                            }
                        }
                        plainAt += t.length
                    }
                    is Element -> walk(n)
                }
            }
        }
        walk(doc.body())
        val hit = hits.minByOrNull { kotlin.math.abs(it.idxInPlain - hintInPlain) } ?: return null
        val t = hit.node.wholeText
        val idx = hit.idxInNode
        val matched = t.substring(idx, idx + needle.length)
        val before = t.substring(0, idx)
        val after = t.substring(idx + needle.length)
        val a = Element("a").attr("href", href)
        a.appendChild(TextNode(matched))
        when {
            before.isEmpty() && after.isEmpty() -> hit.node.replaceWith(a)
            before.isEmpty() -> {
                hit.node.replaceWith(a)
                a.after(TextNode(after))
            }
            else -> {
                hit.node.text(before)
                hit.node.after(a)
                if (after.isNotEmpty()) a.after(TextNode(after))
            }
        }
        return doc.body().html()
    }

    private fun tryWrapLabel(
        innerHtml: String,
        label: String?,
        href: String,
        hint: Int,
        origAnchor: String,
        destPlain: String,
    ): String? {
        val needle = label?.trim()?.takeIf { it.length >= 2 } ?: return null
        if (!labelCompatibleWithAnchor(needle, origAnchor, destPlain)) return null
        val wrapped = wrapUnlinkedOccurrenceNearestTo(innerHtml, needle, href, hint)
            ?: wrapFirstUnlinkedOccurrence(innerHtml, needle, href)
            ?: return null
        return stripUnlinkedSourceAnchor(wrapped, origAnchor)
    }

    private fun resolvePreferredNeedle(preferred: String, destPlain: String): String? {
        val t = preferred.trim()
        if (t.length >= 2 && destPlain.contains(t, ignoreCase = true)) {
            return destClauseContaining(destPlain, t) ?: t
        }
        val runs = Regex("[\u4E00-\u9FFF]{2,}").findAll(t).map { it.value }.sortedByDescending { it.length }
        runs.firstOrNull { destPlain.contains(it) }?.let { run ->
            return destClauseContaining(destPlain, run) ?: run
        }
        val lcs = longestCommonCjkSubstring(t, destPlain) ?: return null
        return destClauseContaining(destPlain, lcs) ?: lcs
    }

    private fun destClauseContaining(destPlain: String, needle: String): String? =
        splitClauses(destPlain).firstOrNull { it.contains(needle, ignoreCase = true) && it.length in 2..40 }

    private fun longestCommonCjkSubstring(a: String, b: String, minLen: Int = 2): String? {
        val ca = a.filter { isCjk(it) }
        val cb = b.filter { isCjk(it) }
        if (ca.length < minLen || cb.length < minLen) return null
        var best = ""
        for (i in ca.indices) {
            val maxJ = ca.length
            for (j in (i + minLen)..maxJ) {
                val sub = ca.substring(i, j)
                if (sub.length > best.length && cb.contains(sub)) best = sub
            }
        }
        return best.takeIf { it.length >= minLen }
    }


    /**
     * 专名/数字锚点才要求译文里留得住 token。
     * 「passed a stopgap measure」这类叙述短语译成纯中文后必须仍能按位置套链。
     */
    private fun anchorRequiresDestToken(anchor: String): Boolean {
        if (distinctiveNumbers(anchor).isNotEmpty()) return true
        val words = Regex("""[A-Za-z]{2,}""").findAll(anchor).map { it.value }.toList()
        if (words.size == 1) {
            val w = words[0]
            return w[0].isUpperCase() || w.all { it.isUpperCase() }
        }
        return words.withIndex().any { (index, w) ->
            if (w.lowercase() in TranslationEnglishMonths.ENGLISH_NAMES ||
                w.lowercase() in LATIN_STOPWORDS
            ) {
                return@any false
            }
            if (w.length >= 2 && w.all { it.isUpperCase() }) return@any true
            index > 0 && w[0].isUpperCase() && w.drop(1).any { it.isLowerCase() }
        }
    }

    private fun labelCompatibleWithAnchor(label: String, anchor: String, destPlain: String): Boolean {
        val nums = distinctiveNumbers(anchor)
        val words = distinctiveLatinWords(anchor)
        val destHasToken = nums.any { destPlain.contains(it) } ||
            words.any { w ->
                destPlain.contains(w, ignoreCase = true) ||
                    destPlain.contains(w.replace('-', ' '), ignoreCase = true) ||
                    destPlain.contains(w.replace("-", ""), ignoreCase = true)
            }
        // 出处类锚点（transcript）允许纯中文「记录/纪要」
        if (isAttributionAnchor(anchor) && !destHasToken) return true
        // 专名/数字锚点：译文完全没有对应 token 时禁止套「五十年间」这类无关从句
        if (anchorRequiresDestToken(anchor) && !destHasToken) return false
        if (!destHasToken) return true
        return nums.any { label.contains(it) } ||
            words.any { w ->
                label.contains(w, ignoreCase = true) ||
                    label.contains(w.replace('-', ' '), ignoreCase = true) ||
                    label.contains(w.replace("-", ""), ignoreCase = true)
            }
    }

    private fun attachLinkInParagraph(
        innerHtml: String,
        anchor: String,
        href: String,
        sourcePlain: String,
        preferredLabel: String? = null,
    ): String {
        if (href.isNotBlank() && innerHtml.contains(href)) return innerHtml
        val destPlain = Jsoup.parseBodyFragment(innerHtml).text()
        if (destPlain.length < 2) return innerHtml
        val hint = destHintIndex(sourcePlain, destPlain, anchor)
        preferredLabel?.takeIf { it.length >= 2 }?.let { label ->
            val needle = resolvePreferredNeedle(label, destPlain) ?: return@let
            tryWrapLabel(innerHtml, needle, href, hint, origAnchor = anchor, destPlain = destPlain)?.let { return it }
        }
        val leftoverIdx = destPlain.indexOf(anchor, ignoreCase = true)
        if (leftoverIdx >= 0 && cjkCount(destPlain) >= 2) {
            val stripped = stripUnlinkedSourceAnchor(innerHtml, anchor)
            val dest2 = Jsoup.parseBodyFragment(stripped).text()
            val hint2 = (leftoverIdx - 1).coerceIn(0, dest2.lastIndex.coerceAtLeast(0))
            val label = fullCjkRunAt(dest2, hint2)
                ?: phraseAround(dest2, hint2, (hint2 + 1).coerceAtMost(dest2.length))
            val wrapped = label.trim().takeIf { it.length >= 2 }?.let { needle ->
                wrapUnlinkedOccurrenceNearestTo(stripped, needle, href, hint2)
                    ?: wrapFirstUnlinkedOccurrence(stripped, needle, href)
            }
            if (wrapped != null && href.isNotBlank() && wrapped.contains(href)) return wrapped
            if (href.isNotBlank() && stripped.contains(href)) return stripped
        }
        if (cjkCount(destPlain) >= 2) {
            distinctiveTokenSpan(destPlain, anchor, hint)?.let { span ->
                tryWrapLabel(innerHtml, span, href, hint, origAnchor = anchor, destPlain = destPlain)?.let { wrapped ->
                    if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                }
            }
            for (number in distinctiveNumbers(anchor)) {
                val idx = closestIndex(indexOfWholeNumber(destPlain, number), hint) ?: continue
                val label = phraseAround(destPlain, idx, idx + number.length)
                tryWrapLabel(innerHtml, label, href, idx, anchor, destPlain)?.let { wrapped ->
                    if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                }
            }
            for (word in distinctiveLatinWords(anchor)) {
                val idx = closestIndex(allIndexOfLooseLatin(destPlain, word), hint) ?: continue
                val matchedLen = matchLatinLen(destPlain, idx, word)
                val label = phraseAround(destPlain, idx, idx + matchedLen)
                tryWrapLabel(innerHtml, label, href, idx, anchor, destPlain)?.let { wrapped ->
                    if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                }
            }
            val cores = TranslationLinkLexicon.destCoresForAnchor(anchor)
            val clause = mappedDestClause(sourcePlain, destPlain, anchor)
            val searchPlain = clause?.takeIf { it.length >= 2 } ?: destPlain
            val searchBase = if (clause != null) destPlain.indexOf(clause).coerceAtLeast(0) else 0
            for (needle in cores) {
                val rel = searchPlain.indexOf(needle)
                if (rel < 0) continue
                val idx = searchBase + rel
                tryWrapLabel(innerHtml, needle, href, idx, anchor, destPlain)?.let { wrapped ->
                    if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                }
            }
            mappedDestClause(sourcePlain, destPlain, anchor)?.let { clause ->
                if (clause.length in 2..40) {
                    tryWrapLabel(innerHtml, clause, href, hint, anchor, destPlain)?.let { wrapped ->
                        if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                    }
                }
                val localHint = destPlain.indexOf(clause).takeIf { it >= 0 } ?: hint
                val run = fullCjkRunAt(destPlain, localHint + clause.length / 2)
                    ?.takeIf { it.length in 2..16 }
                tryWrapLabel(innerHtml, run, href, localHint, anchor, destPlain)?.let { wrapped ->
                    if (href.isNotBlank() && wrapped.contains(href)) return wrapped
                }
            }
            return innerHtml
        }
        wrapFirstUnlinkedOccurrence(innerHtml, anchor, href)?.let { return it }
        val lastWord = anchor.trim().substringAfterLast(' ')
        if (lastWord.length >= 4 && !lastWord.equals(anchor, ignoreCase = true)) {
            wrapFirstUnlinkedOccurrence(innerHtml, lastWord, href)?.let { return it }
        }
        return innerHtml
    }

    fun htmlToPlainText(html: String): String {
        val doc = Jsoup.parse(html)
        doc.select("script, style").remove()
        return doc.body().text().replace("\u00a0", " ").trim()
    }
}
