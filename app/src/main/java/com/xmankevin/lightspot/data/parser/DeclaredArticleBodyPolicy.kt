package com.xmankevin.lightspot.data.parser

import java.util.IdentityHashMap
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeFilter
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * 用页面自己在 JSON-LD 里声明的正文（[EmbeddedArticleDataPolicy.declaredBody] 的纯文本）校准容器启发式。
 *
 * 启发式按选择器先到先得，论坛帖子这类「正文本身挂着 comment 类名」的页面会挑到外壳、
 * 再把帖子当评论滤掉，只剩回复按钮几个字。声明正文给出了「正文应该有多长、以什么开头」：
 * 启发式结果明显不到声明的一半时，在 DOM 里找以声明开头、长度相当的最小容器重新解析，
 * 保留原网页的段落、图片与格式；找不到再用声明文本本身分段。
 */
object DeclaredArticleBodyPolicy {

    /** 启发式正文字数低于声明正文的这个比例，视为挑错了容器。 */
    const val MinCoverageRatio = 0.5

    /** 锚定时比对的开头长度（只数字母与数字）。 */
    private const val AnchorPrefixChars = 80

    /** 候选容器字数相对声明正文的允许范围（只数字母与数字）。 */
    private const val MinContainerRatio = 0.7
    private const val MaxContainerRatio = 1.6

    private val ContainerTags = setOf("div", "article", "section", "td", "main", "blockquote")

    /** [extractedChars] 为解析出的正文块字数（含空格标点），与声明正文折叠空白后的字数同口径比较。 */
    fun isUnderCovering(extractedChars: Int, declaredText: String): Boolean =
        extractedChars < declaredText.replace(WhitespaceRun, " ").trim().length * MinCoverageRatio

    private val WhitespaceRun = Regex("[\\s\u00A0]+")

    /** 以声明正文开头、字数相当的最小（同字数取最深）容器；没有返回 null。 */
    fun anchorContainer(body: Element, declaredText: String): Element? {
        val declared = comparableText(declaredText)
        if (declared.isEmpty()) return null
        val prefix = declared.take(AnchorPrefixChars)
        val minLen = (declared.length * MinContainerRatio).toInt()
        val maxLen = (declared.length * MaxContainerRatio).toInt()
        val counts = comparableCounts(body)
        var best: Element? = null
        var bestLen = Int.MAX_VALUE
        for (el in body.getAllElements()) {
            if (el.normalName() !in ContainerTags) continue
            val len = counts[el] ?: 0
            // 先序遍历里后代排在祖先之后；字数相同时让更深的那层顶替，落到真正装正文的节点。
            if (len !in minLen..maxLen || len > bestLen) continue
            if (comparablePrefix(el, prefix.length) != prefix) continue
            best = el
            bestLen = len
        }
        return best
    }

    /** 一次后序遍历算出每个元素子树的 [comparableText] 字数；逐个取 `text()` 在深嵌套页上是平方级。 */
    private fun comparableCounts(root: Element): Map<Element, Int> {
        val counts = IdentityHashMap<Element, Int>()
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) = Unit
            override fun tail(node: Node, depth: Int) {
                if (node !is Element) return
                var n = 0
                for (child in node.childNodes()) {
                    n += when (child) {
                        is TextNode -> child.wholeText.count { it.isLetterOrDigit() }
                        is Element -> counts[child] ?: 0
                        else -> 0
                    }
                }
                counts[node] = n
            }
        }, root)
        return counts
    }

    /** [el] 的 [comparableText] 前 [limit] 个字符，读够即停。 */
    private fun comparablePrefix(el: Element, limit: Int): String {
        val sb = StringBuilder(limit)
        NodeTraversor.filter(object : NodeFilter {
            override fun head(node: Node, depth: Int): NodeFilter.FilterResult {
                if (node is TextNode) {
                    for (ch in node.wholeText) {
                        if (!ch.isLetterOrDigit()) continue
                        sb.append(ch.lowercaseChar())
                        if (sb.length >= limit) return NodeFilter.FilterResult.STOP
                    }
                }
                return NodeFilter.FilterResult.CONTINUE
            }
            override fun tail(node: Node, depth: Int) = NodeFilter.FilterResult.CONTINUE
        }, el)
        return sb.toString()
    }

    /** 只留字母与数字、统一小写：抹平 nbsp、换行、标点与标签间空白的差异。 */
    internal fun comparableText(text: String): String =
        buildString(text.length) {
            for (ch in text) if (ch.isLetterOrDigit()) append(ch.lowercaseChar())
        }
}
