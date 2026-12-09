package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import kotlin.math.ln
import kotlin.math.min

/**
 * 译文段与原文块对齐。
 *
 * 模型常把原文几块用 `<br>` 并进一个 `<p>`（标题 + 图注 + 署名 + 首段、小标题 + 正文），又把一块拆成几个 `<p>`。
 * 展示层按原文块逐位合并（[com.xmankevin.lightspot.data.article.ArticleTranslatedBlocksMerge]），段数一错，
 * 其后整篇错位：标题位上是一长段、图注里装着别段译文。
 *
 * 只在模型已给出的段界（顶层块之间、`<br>`）上重新分组，不在文字中间切：全局动态规划让每个原文块对应
 * 一组连续译文片段；代价是按全篇译文/原文长度比折算后的长度偏差，两侧共有数字或拉丁词时减分。
 * 对不上的原文块放原文本身，与合并层「失败段显示原文」一致。
 */
internal object TranslatedSegmentAlignmentPolicy {

    /** 对齐结果进译文展示块 sidecar 指纹；算法改动须 +1，旧缓存按篇懒重算。 */
    const val VERSION = 1

    private const val MAX_GROUP = 6
    private const val MAX_CELLS = 2_000_000L
    private const val LENGTH_SMOOTHING = 10.0
    private const val SKIP_COST = 3.0
    /** 译文用尽后的原文块：截断译文的常态，代价远低于中途跳块。 */
    private const val TAIL_SKIP_COST = 0.2
    /** 截断译文会把全篇长度比压低；限在常见译出比例内。 */
    private const val MIN_RATIO = 0.25
    private const val MAX_RATIO = 4.0
    private const val JOIN_ACROSS_BREAK_COST = 0.8
    private const val JOIN_ACROSS_BLOCK_COST = 0.25
    private const val ANCHOR_BONUS = 0.6
    private const val MAX_ANCHOR_HITS = 3
    private const val PARAGRAPH_STYLE = "margin: 1.2em 0;"

    private val INLINE_HOSTS = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6")
    private val ANCHOR = Regex("""\d{2,}|[A-Za-z][A-Za-z0-9]{2,}""")

    private class Piece(
        val nodes: List<Node>,
        val container: Element?,
        val top: Int,
        val text: String,
    )

    private class Segment(val element: Element, val text: String)

    fun alignToSourceSegments(translatedHtml: String, sourceBlocksHtml: String?): String {
        if (sourceBlocksHtml.isNullOrBlank() || translatedHtml.isBlank()) return translatedHtml
        val segments = Jsoup.parseBodyFragment(sourceBlocksHtml).body().children()
            .map { Segment(it, plain(it)) }
            .filter { it.text.isNotEmpty() }
        if (segments.size < 2) return translatedHtml

        val divIdx = translatedHtml.indexOf("<div")
        val stylePrefix = if (divIdx > 0) translatedHtml.substring(0, divIdx) else ""
        val fragment = if (divIdx >= 0) translatedHtml.substring(divIdx) else translatedHtml
        val doc = Jsoup.parseBodyFragment(fragment)
        val host = doc.body().selectFirst("div.ls-translated-html") ?: doc.body()
        if (host.textNodes().any { it.text().isNotBlank() }) return translatedHtml
        val tops = host.children().filter { plain(it).isNotEmpty() }
        if (tops.size == segments.size) return translatedHtml

        val pieces = tops.flatMapIndexed { index, el -> piecesOf(el, index) }
        if (pieces.isEmpty()) return translatedHtml
        if (segments.size.toLong() * pieces.size > MAX_CELLS) return translatedHtml
        val groups = solve(segments, pieces) ?: return translatedHtml

        host.empty()
        segments.forEachIndexed { i, seg ->
            val range = groups[i]
            if (range == null) {
                host.appendChild(seg.element.clone())
            } else {
                appendGroup(host, seg.element.tagName().lowercase(), pieces.subList(range.first, range.last + 1))
            }
        }
        val rebuilt = if (host === doc.body()) host.html() else host.outerHtml()
        return stylePrefix + rebuilt
    }

    private fun piecesOf(el: Element, top: Int): List<Piece> {
        if (el.tagName().lowercase() !in INLINE_HOSTS) return listOf(Piece(emptyList(), el, top, plain(el)))
        val out = ArrayList<Piece>()
        var run = ArrayList<Node>()
        fun flush() {
            val text = plainOf(run)
            if (text.isNotEmpty()) out.add(Piece(run, null, top, text))
            run = ArrayList()
        }
        for (node in el.childNodes()) {
            if (node is Element && node.tagName().equals("br", ignoreCase = true)) flush() else run.add(node)
        }
        flush()
        return out
    }

    /** 每个原文块对应的译文片段下标区间；null = 该块无译文。整篇无解时返回 null。 */
    private fun solve(segments: List<Segment>, pieces: List<Piece>): List<IntRange?>? {
        val n = segments.size
        val m = pieces.size
        val ratio = (pieces.sumOf { it.text.length }.toDouble() / segments.sumOf { it.text.length }.coerceAtLeast(1))
            .coerceIn(MIN_RATIO, MAX_RATIO)
        val segAnchors = segments.map { anchorsOf(it.text) }
        val pieceAnchors = pieces.map { anchorsOf(it.text) }
        val cost = Array(n + 1) { DoubleArray(m + 1) { Double.POSITIVE_INFINITY } }
        val take = Array(n + 1) { IntArray(m + 1) { -1 } }
        cost[0][0] = 0.0
        for (i in 0 until n) {
            val expected = ratio * segments[i].text.length
            for (j in 0..m) {
                val base = cost[i][j]
                if (base == Double.POSITIVE_INFINITY) continue
                val skip = base + if (j == m) TAIL_SKIP_COST else SKIP_COST
                if (skip < cost[i + 1][j]) {
                    cost[i + 1][j] = skip
                    take[i + 1][j] = 0
                }
                var length = 0
                var join = 0.0
                val anchors = HashSet<String>()
                for (k in 1..min(MAX_GROUP, m - j)) {
                    val piece = pieces[j + k - 1]
                    length += piece.text.length
                    if (k > 1) {
                        join += if (pieces[j + k - 2].top == piece.top) JOIN_ACROSS_BREAK_COST else JOIN_ACROSS_BLOCK_COST
                    }
                    anchors += pieceAnchors[j + k - 1]
                    val hits = anchors.count { it in segAnchors[i] }
                    val drift = ln((length + LENGTH_SMOOTHING) / (expected + LENGTH_SMOOTHING))
                    val total = base + drift * drift + join - ANCHOR_BONUS * min(hits, MAX_ANCHOR_HITS)
                    if (total < cost[i + 1][j + k]) {
                        cost[i + 1][j + k] = total
                        take[i + 1][j + k] = k
                    }
                }
            }
        }
        if (cost[n][m] == Double.POSITIVE_INFINITY) return null
        val groups = arrayOfNulls<IntRange>(n)
        var j = m
        for (i in n downTo 1) {
            val k = take[i][j]
            if (k > 0) groups[i - 1] = (j - k) until j
            j -= k
        }
        return groups.toList()
    }

    private fun appendGroup(host: Element, sourceTag: String, group: List<Piece>) {
        val single = group.singleOrNull()?.container
        if (single != null) {
            host.appendChild(single)
            return
        }
        when (sourceTag) {
            in INLINE_HOSTS -> host.appendChild(inlineHost(sourceTag, group))
            "ul", "ol" -> {
                val list = Element(sourceTag)
                group.forEach { list.appendChild(inlineHost("li", listOf(it))) }
                host.appendChild(list)
            }
            "blockquote" -> {
                val quote = Element("blockquote")
                group.forEach { quote.appendChild(inlineHost("p", listOf(it))) }
                host.appendChild(quote)
            }
            else -> host.appendChild(inlineHost("p", group))
        }
    }

    private fun inlineHost(tag: String, group: List<Piece>): Element {
        val el = Element(tag)
        if (tag == "p") el.attr("style", PARAGRAPH_STYLE)
        group.forEachIndexed { index, piece ->
            if (index > 0) {
                val prev = group[index - 1]
                when {
                    prev.top == piece.top -> el.appendElement("br")
                    needsSpace(prev.text, piece.text) -> el.appendText(" ")
                }
            }
            val container = piece.container
            if (container != null) {
                el.appendText(container.text())
            } else {
                piece.nodes.forEach { el.appendChild(it.clone()) }
            }
        }
        return el
    }

    private fun needsSpace(prev: String, next: String): Boolean {
        val a = prev.lastOrNull() ?: return false
        val b = next.firstOrNull() ?: return false
        return a.isLetterOrDigit() && a.code < 0x2E80 && b.isLetterOrDigit() && b.code < 0x2E80
    }

    private fun anchorsOf(text: String): Set<String> =
        ANCHOR.findAll(text).map { it.value.lowercase() }.toSet()

    private fun plain(el: Element): String = el.text().replace('\u00A0', ' ').trim()

    private fun plainOf(nodes: List<Node>): String = nodes.joinToString("") { node ->
        when (node) {
            is TextNode -> node.text()
            is Element -> node.text()
            else -> ""
        }
    }.replace('\u00A0', ' ').trim()
}
