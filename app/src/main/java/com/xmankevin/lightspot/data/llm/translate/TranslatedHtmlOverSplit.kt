package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * 译文 HTML 过碎合并：模型多写的 `<p>` 不可信。
 *
 * 与 [com.xmankevin.lightspot.ui.screens.TranslatedHtmlParagraphRealign] 共用
 * [TranslatedHtmlParagraphBoundary]：段界不合法就并回上一段。
 *
 * 只处理模型已输出的多段 `<p>`，且必须在 Realign **之前**调用。
 * Realign 之后禁止再跑（`\n\n` / `<br><br>` 切出的段不是模型过碎）。
 */
object TranslatedHtmlOverSplit {

    fun hasMultipleTopParagraphs(html: String): Boolean {
        if (html.isBlank()) return false
        val doc = Jsoup.parseBodyFragment(html)
        val div = doc.body().selectFirst("div.ls-translated-html")
        val host = div ?: doc.body()
        return host.children().count { it.tagName() == "p" } >= 2
    }

    fun mergeContinuationParagraphs(html: String): String {
        if (html.isBlank()) return html
        val divIdx = html.indexOf("<div")
        val stylePrefix = if (divIdx > 0) html.substring(0, divIdx) else ""
        val fragment = if (divIdx >= 0) html.substring(divIdx) else html
        val doc = Jsoup.parseBodyFragment(fragment)
        val div = doc.body().selectFirst("div.ls-translated-html")
        val host = div ?: doc.body()
        val ps = host.children().filter { it.tagName() == "p" }
        if (ps.size < 2) return html
        val keep = mutableListOf<Element>()
        for (p in ps) {
            val prev = keep.lastOrNull()
            if (prev != null && shouldMerge(prev, p)) {
                prev.html(prev.html().trimEnd() + p.html())
            } else {
                keep.add(p)
            }
        }
        if (keep.size == ps.size) return html
        for (p in ps) {
            if (p !in keep) p.remove()
        }
        val rebuilt = if (div != null) {
            div.outerHtml()
        } else {
            keep.joinToString("") { it.outerHtml() }
        }
        return if (stylePrefix.isNotEmpty()) stylePrefix + rebuilt else rebuilt
    }

    private fun shouldMerge(prev: Element, next: Element): Boolean {
        val a = destPlain(prev)
        val b = destPlain(next)
        if (a.isEmpty() || b.isEmpty()) return false
        return !TranslatedHtmlParagraphBoundary.isTrustedBreakBetween(a, b)
    }

    private fun destPlain(el: Element): String = el.text().replace('\u00A0', ' ').trim()
}
