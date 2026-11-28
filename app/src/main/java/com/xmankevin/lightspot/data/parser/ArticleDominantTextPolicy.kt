package com.xmankevin.lightspot.data.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.lang.ref.WeakReference

/**
 * 「这个节点装着整页大部分正文段落」的判定，给容器启发式兜底用。
 *
 * 类名关键词是按子串猜的：Substack 的正文 `<article class="newsletter-post">` 会被当成订阅框。
 * 广告、推荐、分享、订阅、导航这类挂件不可能装下整页大部分段落；真装下了，说明关键词误伤，应当保留。
 * 评论 / 回复区例外：长讨论本来就可能比正文长，不能靠字数豁免。
 */
object ArticleDominantTextPolicy {

    /** 节点段落字数占整页段落字数的最低比例。 */
    const val MinShare = 0.6

    /** 节点段落字数下限，避免短页面里任意小节点都算「大部分」。 */
    const val MinChars = 500

    /** 节点文字里链接文字的最高占比；推荐 / 相关列表主要是标题链接，正文不是。 */
    const val MaxLinkShare = 0.5

    private val DiscussionKeywords = setOf("comment", "reply")

    /** 同一次解析里整页段落字数只算一次；弱引用，解析完不挂住整页 DOM。 */
    private class BodyTotal(doc: Document, val total: Int) {
        val doc = WeakReference(doc)
    }

    private val bodyTotal = ThreadLocal<BodyTotal?>()

    /** 关键词命中后是否仍应保留：命中评论 / 回复类一律不保留；其余须装着整页大部分段落，且不是链接列表。 */
    fun overridesKeywordMatch(el: Element, matchedKeywords: Collection<String>): Boolean {
        if (matchedKeywords.any { it in DiscussionKeywords }) return false
        return holdsDominantText(el) && linkShare(el) <= MaxLinkShare
    }

    fun holdsDominantText(el: Element): Boolean {
        val own = paragraphChars(el)
        if (own < MinChars) return false
        val total = documentParagraphChars(el.ownerDocument() ?: return false)
        return total > 0 && own >= total * MinShare
    }

    /** 选择器都没命中时，装着整页大部分段落的最外层 `<article>`（HTML5 语义正文）；没有返回 null。 */
    fun dominantArticleElement(body: Element): Element? =
        body.select("article").firstOrNull { article ->
            article.parents().none { it.normalName() == "article" } &&
                !isDiscussion(article) &&
                holdsDominantText(article)
        }

    private fun isDiscussion(el: Element): Boolean {
        val names = "${el.className()} ${el.id()}".lowercase()
        return DiscussionKeywords.any { it in names }
    }

    private fun linkShare(el: Element): Double {
        val text = el.text().length
        if (text == 0) return 0.0
        return el.select("a").sumOf { it.text().length }.toDouble() / text
    }

    private fun documentParagraphChars(doc: Document): Int {
        bodyTotal.get()?.takeIf { it.doc.get() === doc }?.let { return it.total }
        val total = paragraphChars(doc.body())
        bodyTotal.set(BodyTotal(doc, total))
        return total
    }

    private fun paragraphChars(el: Element): Int = el.select("p").sumOf { it.text().length }
}
