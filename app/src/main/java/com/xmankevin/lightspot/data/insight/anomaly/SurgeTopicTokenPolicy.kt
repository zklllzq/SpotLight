package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.insight.triage.isEventPhraseTopic

/**
 * 骤增话题从标题里切片段。
 * 能当组标题的必须是事件短语；人名和单个词只留给检索，不上报成话题。
 * 不从长标题里硬切三个字；纯符号、单字、短外文碎片不上报。
 */
object SurgeTopicTokenPolicy {
    /** 已经落成骤增组标题的词。人名、单个词、口语起势都撤掉。 */
    fun isTopicToken(token: String): Boolean {
        val text = token.trim()
        if (text.isEmpty()) return false
        if (!isEventPhraseTopic(text)) return false
        if (text in CJK_LEAD_IN) return false
        return text.lowercase() !in ENGLISH_STOP
    }

    /** 标题里能当骤增组名的事件短语。检索仍用 [tokensInTitle]。 */
    fun eventPhrasesInTitle(title: String): List<String> =
        tokensInTitle(title).filter { isEventPhraseTopic(it) }

    fun tokensInTitle(title: String): List<String> {
        if (title.isBlank()) return emptyList()
        val out = ArrayList<String>()
        val buffer = StringBuilder()
        var kind = 0
        fun flush() {
            if (buffer.isEmpty()) return
            val token = buffer.toString()
            val tokenKind = kind
            buffer.clear()
            kind = 0
            if (isReportable(token, tokenKind)) {
                out.add(token)
                return
            }
            // 一整句中文超过 12 字时，整句会被丢掉，检索词只剩句尾短碎片（如「被严重误读了」）。
            // 留开头 8 字和结尾 6 字，搜索和命中都还能对上这篇的话题。
            if (tokenKind == 1 && token.length > 12) {
                val head = token.take(8)
                val tail = token.takeLast((token.length - 8).coerceIn(4, 8))
                if (isReportable(head, 1)) out.add(head)
                if (tail != head && !head.contains(tail) && isReportable(tail, 1)) out.add(tail)
            }
        }
        for (ch in title) {
            val next = when {
                isCjk(ch) -> 1
                ch.isLetter() -> 2
                else -> 0
            }
            if (next == 0) {
                flush()
                continue
            }
            if (kind != 0 && next != kind) flush()
            kind = next
            buffer.append(ch)
        }
        flush()
        return out
    }

    private fun isReportable(token: String, kind: Int): Boolean {
        if (token.length < 2) return false
        if (kind == 2 && token.length < 4) return false
        if (kind == 2 && token.lowercase() in ENGLISH_STOP) return false
        if (kind == 1 && token in CJK_LEAD_IN) return false
        if (token.length > 12) return false
        return true
    }

    /**
     * 标题里分开写的口语起势，不是话题。
     * 「读懂 OpenAI」里的「读懂」不能单独成骤增组；「芯片」「华为」不在这里。
     */
    private val CJK_LEAD_IN = setOf(
        "读懂", "看懂", "一文", "深度", "独家", "重磅", "刚刚", "突发", "快讯",
        "盘点", "解读", "观察", "评论", "观点", "揭秘", "起底", "对话", "专访",
        "回顾", "前瞻", "解析", "详解", "浅谈", "漫谈", "杂谈", "说说", "聊聊",
        "如何", "为何", "怎么", "怎样", "什么", "哪些", "今日", "昨天", "近日",
        "最新", "正式", "突然", "终于", "竟然", "原来", "其实", "到底", "究竟",
        "关于", "对于", "通过", "基于", "来自", "发布", "宣布", "推出", "上线",
        "曝光", "爆料", "传闻", "报道",
    )

    private val ENGLISH_STOP = setOf(
        "after", "before", "about", "above", "again", "against", "along", "among",
        "around", "because", "being", "below", "between", "during", "every", "first",
        "from", "have", "into", "just", "more", "most", "much", "only", "other",
        "over", "same", "some", "such", "than", "that", "their", "them", "then",
        "there", "these", "they", "this", "those", "through", "under", "until",
        "very", "what", "when", "where", "which", "while", "with", "would", "could",
        "should", "shall", "will", "were", "been", "also", "and", "but", "for",
        "not", "you", "your", "are", "was", "has", "had", "did", "can", "may",
        "the", "new", "says", "said", "year", "years", "time", "news", "today",
        "world", "within", "without", "across", "toward", "towards", "since",
        "using", "based", "here", "still", "already", "really", "onto", "upon",
    )

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }
}
