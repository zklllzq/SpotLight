package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * HTML 译文后处理：宽容解析 + 序列化，用于闭合分段翻译拼接后常见的未闭合标签、理顺 DOM。
 * 若解析后可见文字相对输入明显减少，则回退原文，避免误删正文。
 */
object TranslatedHtmlRepair {

    /**
     * 模型或清洗链路偶发在 `<p>` 后留下字面量 `p` / `pp`（标签名泄漏），界面上像段首多一个字母。
     * 仅匹配 **小写** `p`/`pp` + 空白，避免误伤 `Paragraph` 等以英文大写开头的正文。
     */
    private val SPURIOUS_P_AFTER_OPEN_P =
        Regex("""((?i:<p\b[^>]*>))\s*(?:pp|p)\s+""")

    private fun stripSpuriousLeadingPAfterParagraphOpens(html: String): String {
        var s = html
        repeat(4) {
            val next = SPURIOUS_P_AFTER_OPEN_P.replace(s) { m -> m.groupValues[1] }
            if (next == s) return next
            s = next
        }
        return s
    }

    private fun visiblePlainLength(html: String): Int =
        runCatching {
            Jsoup.parseBodyFragment(html).body().text().replace('\u00A0', ' ').trim().length
        }.getOrDefault(0)

    /**
     * @param html 模型输出的 HTML 片段（可含多根节点、未闭合标签）
     */
    fun repairTranslatedHtml(html: String): String {
        val input = stripSpuriousLeadingPAfterParagraphOpens(html.trim())
        if (input.isEmpty()) return input
        val beforeLen = visiblePlainLength(input)
        return runCatching {
            val doc: Document = Jsoup.parseBodyFragment(input)
            doc.outputSettings().prettyPrint(false)
            var out = doc.body().html().trim()
            out = stripSpuriousLeadingPAfterParagraphOpens(out)
            if (out.isEmpty()) return@runCatching input
            val afterLen = visiblePlainLength(out)
            // 解析器异常吞字时回退（阈值偏保守，宁可少修也不误删大段正文）
            if (beforeLen > 48 && afterLen < beforeLen * 2 / 5) {
                input
            } else {
                out
            }
        }.getOrElse { input }
    }
}
