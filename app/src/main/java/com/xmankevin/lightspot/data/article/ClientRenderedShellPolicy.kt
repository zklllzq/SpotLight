package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.parser.EmbeddedArticleDataPolicy
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeFilter
import org.jsoup.select.NodeTraversor

/**
 * 一次抓取到的「客户端渲染空壳页」：OkHttp 只拿到壳，文章在 JS 里。
 * [embeddedBodyHtml] 非空表示壳里已带现成正文（JSON-LD / 状态块），已包好 `<base>`，可直接走规范化。
 */
data class ClientRenderedPage(
    val embeddedBodyHtml: String?,
)

/**
 * 怎么认「客户端渲染空壳」：只看这次响应本身，不记 host、不看域名。
 *
 * 判定（全部满足）：有 `<script>`；去掉 script/style/noscript/template 后，body 可见文字不足 [ShellVisibleTextMaxChars]。
 * 人机验证 / WAF 插页在此之前已被拦下，不会进到这里。
 * 认成空壳只代表「OkHttp 这条路取不到正文」；真能不能出文章由内嵌数据或浏览器渲染决定，
 * 渲染失败走 [ClientRenderFailureCache] 冷却，不靠认错 host 的记忆。
 */
object ClientRenderedShellPolicy {

    const val ShellVisibleTextMaxChars = 200

    private val BrowserOnlyHttpStatuses = setOf(403, 429, 503)

    /**
     * OkHttp 拿到这些状态码、又没被认成 WAF 质询：源站多半只拒非浏览器客户端，
     * 用户打开时值得让真浏览器试一次。其它 4xx/5xx（404、410、500 等）是真失败，不试。
     */
    fun isBrowserOnlyHttpStatus(status: Int): Boolean = status in BrowserOnlyHttpStatuses

    /**
     * @param doc 整页 Document（含 head；此函数不修改它）。
     * @param wrapEmbedded 把内嵌正文片段包成 Engine 可直接规范化的 body HTML（带 `<base>`）。
     */
    fun inspect(doc: Document, wrapEmbedded: (String) -> String): ClientRenderedPage? {
        if (doc.select("script").isEmpty()) return null
        if (visibleTextLength(doc) >= ShellVisibleTextMaxChars) return null
        val embedded = EmbeddedArticleDataPolicy.extractHtml(doc)
        return ClientRenderedPage(embeddedBodyHtml = embedded?.let { wrapEmbedded("<article>$it</article>") })
    }

    private val HiddenTags = setOf("script", "style", "noscript", "template")

    /** 每次正文抓取都要过一遍：原地数、不克隆整页，数够阈值就停。 */
    internal fun visibleTextLength(doc: Document): Int {
        var length = 0
        NodeTraversor.filter(
            object : NodeFilter {
                override fun head(node: Node, depth: Int): NodeFilter.FilterResult = when {
                    node is Element && node.normalName() in HiddenTags -> NodeFilter.FilterResult.SKIP_ENTIRELY
                    node is TextNode -> {
                        length += node.text().trim().length
                        if (length >= ShellVisibleTextMaxChars) NodeFilter.FilterResult.STOP else NodeFilter.FilterResult.CONTINUE
                    }
                    else -> NodeFilter.FilterResult.CONTINUE
                }
            },
            doc.body(),
        )
        return length
    }
}
