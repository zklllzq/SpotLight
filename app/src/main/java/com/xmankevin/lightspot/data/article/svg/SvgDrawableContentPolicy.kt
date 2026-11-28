package com.xmankevin.lightspot.data.article.svg

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * SVG 里有没有能画出来的东西。
 * 靠脚本运行时填充的图（如 `<svg id="topology"></svg>`）在正文里只是一块空白，
 * 光栅化必然空白，交给 WebView 也画不出来，还白白拉起一个原生 WebView 抢焦点、卡主线程。
 */
object SvgDrawableContentPolicy {
    private val shapeTags = setOf(
        "path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "image", "use", "foreignobject",
    )
    private val textTags = setOf("text", "tspan", "textpath")

    /** 这些容器里的图形只被引用、不直接画。 */
    private val nonRenderedContainers = setOf(
        "defs", "symbol", "clippath", "mask", "marker", "pattern", "lineargradient", "radialgradient",
        "filter", "title", "desc", "metadata", "style", "script",
    )

    fun hasDrawableContent(svg: Element): Boolean =
        svg.getAllElements().any { el -> el !== svg && isDrawable(el) && !isInsideNonRendered(el, svg) }

    /** 认不出 `<svg>` 根节点时按「有内容」处理，保持原有渲染路径。 */
    fun hasDrawableContent(markup: String): Boolean {
        val svg = Jsoup.parseBodyFragment(markup).selectFirst("svg") ?: return true
        return hasDrawableContent(svg)
    }

    private fun isDrawable(el: Element): Boolean {
        val tag = el.normalName()
        return tag in shapeTags || (tag in textTags && el.text().isNotBlank())
    }

    private fun isInsideNonRendered(el: Element, root: Element): Boolean {
        var parent = el.parent()
        while (parent != null && parent !== root) {
            if (parent.normalName() in nonRenderedContainers) return true
            parent = parent.parent()
        }
        return false
    }
}
