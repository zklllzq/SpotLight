package com.xmankevin.lightspot.data.insight.anomaly

/**
 * 异常组名里的成对标点（引号、书名号、括号）必须成对出现。
 * 断句只在成对标点外面断；去首尾标点时，一对只有整段被它包住才一起去掉；截断后留下的半边删掉。
 * 说法、事情、组名三处共用，组名里不会再出现「200亿欠款”消息」这种半边引号。
 */
internal object AnomalyTitlePunctuationPolicy {
    private val CLOSER_OF = mapOf(
        '“' to '”',
        '‘' to '’',
        '「' to '」',
        '『' to '』',
        '《' to '》',
        '〈' to '〉',
        '（' to '）',
        '(' to ')',
        '【' to '】',
        '〔' to '〕',
        '[' to ']',
    )
    private val CLOSERS = CLOSER_OF.values.toSet()

    /** 英文直引号左右同形，按出现次序配对。英文单引号常作撇号（Apple's），不参与配对。 */
    private const val STRAIGHT_QUOTE = '"'

    private fun isPairMark(ch: Char): Boolean = ch in CLOSER_OF || ch in CLOSERS || ch == STRAIGHT_QUOTE

    /** 按 [breaks] 断句，成对标点里面的断句符不算。 */
    fun splitOutside(text: String, breaks: CharArray): List<String> {
        val depth = depthBefore(text)
        val parts = mutableListOf<String>()
        var start = 0
        for ((index, ch) in text.withIndex()) {
            if (depth[index] == 0 && ch in breaks) {
                parts += text.substring(start, index)
                start = index + 1
            }
        }
        parts += text.substring(start)
        return parts
    }

    /** 成对标点外面的第一个断句符下标；没有就是 -1。 */
    fun firstBreakOutside(text: String, breaks: CharArray): Int {
        val depth = depthBefore(text)
        return text.indices.firstOrNull { depth[it] == 0 && text[it] in breaks } ?: -1
    }

    /**
     * 去掉首尾的 [edge] 字符与落单的半边标点。成对标点只在整段被同一对包住时一起去掉：
     * 「“200亿欠款”消息」保持原样，「“200亿欠款”」变成「200亿欠款」。
     */
    fun trimEdges(text: String, edge: (Char) -> Boolean): String {
        var current = dropUnpaired(text).trim()
        while (true) {
            val before = current
            current = current.trim { it.isWhitespace() || (edge(it) && !isPairMark(it)) }
            if (isWrapped(current)) current = current.substring(1, current.length - 1).trim()
            if (current == before) return current
        }
    }

    /** 最多留 [maxCodePoints] 个字；截断处落在一对标点中间时，删掉留下的半边。 */
    fun takeBalanced(text: String, maxCodePoints: Int): String {
        if (text.codePointCount(0, text.length) <= maxCodePoints) return text
        val end = text.offsetByCodePoints(0, maxCodePoints)
        return dropUnpaired(text.substring(0, end)).trim()
    }

    /** 删掉没有另一半的开、闭标点，其余字符不动。 */
    fun dropUnpaired(text: String): String {
        val partner = partners(text)
        if (text.indices.none { isPairMark(text[it]) && partner[it] < 0 }) return text
        return buildString(text.length) {
            for ((index, ch) in text.withIndex()) {
                if (!isPairMark(ch) || partner[index] >= 0) append(ch)
            }
        }
    }

    /** 整段是否恰好被同一对标点包住（首字的另一半就是末字）。 */
    private fun isWrapped(text: String): Boolean =
        text.length >= 2 && isPairMark(text.first()) && partners(text)[0] == text.length - 1

    /** 每个字符前面有几层还没合上的成对标点；标点自身算在外层。落单的半边不计层。 */
    private fun depthBefore(text: String): IntArray {
        val partner = partners(text)
        val depth = IntArray(text.length)
        var level = 0
        for (index in text.indices) {
            val other = partner[index]
            if (other >= 0 && other < index) level--
            depth[index] = level
            if (other > index) level++
        }
        return depth
    }

    /** 每个成对标点的另一半下标；落单的、或不是成对标点的为 -1。 */
    private fun partners(text: String): IntArray {
        val partner = IntArray(text.length) { -1 }
        val open = ArrayList<Int>()
        for ((index, ch) in text.withIndex()) {
            when {
                ch == STRAIGHT_QUOTE && open.lastOrNull()?.let { text[it] } == STRAIGHT_QUOTE -> {
                    val at = open.removeAt(open.lastIndex)
                    partner[at] = index
                    partner[index] = at
                }
                ch == STRAIGHT_QUOTE || ch in CLOSER_OF -> open += index
                ch in CLOSERS -> {
                    val match = open.indexOfLast { CLOSER_OF[text[it]] == ch }
                    if (match >= 0) {
                        val at = open[match]
                        while (open.size > match) open.removeAt(open.lastIndex)
                        partner[at] = index
                        partner[index] = at
                    }
                }
            }
        }
        return partner
    }
}
