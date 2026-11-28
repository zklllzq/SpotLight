package com.xmankevin.lightspot.data.llm.translate

/**
 * 译文 `<p>` 段界：切开（Realign）和合并（OverSplit）共用这一条。
 *
 * 合法段界只按这次序认：
 * 1. 句末（。！？!?，后面可跟收引号 / 收括号）
 * 2. 否则：空白，或汉字与拉丁字母交界（不许切在 `Collins`、`柯林斯` 中间）
 * 3. 再没有：不切 / 并回上一段
 */
object TranslatedHtmlParagraphBoundary {

    private val SENTENCE_STOPS = charArrayOf('。', '！', '？', '!', '?')
    private val AFTER_STOP_CLOSERS = charArrayOf('」', '』', '”', '"', '\'', '’', '）', ')')
    private const val SECONDARY_BREAK_WINDOW = 40

    fun endsWithSentenceStop(text: String): Boolean {
        val t = text.trimEnd()
        if (t.isEmpty()) return false
        var i = t.lastIndex
        while (i >= 0 && t[i] in AFTER_STOP_CLOSERS) i--
        return i >= 0 && t[i] in SENTENCE_STOPS
    }

    fun isSentenceStopBreak(plain: String, breakIndex: Int): Boolean {
        if (breakIndex <= 0 || breakIndex > plain.length) return false
        var j = breakIndex - 1
        while (j >= 0 && plain[j] in AFTER_STOP_CLOSERS) j--
        return j >= 0 && plain[j] in SENTENCE_STOPS
    }

    fun isTrustedParagraphBreak(plain: String, breakIndex: Int): Boolean {
        if (breakIndex <= 0 || breakIndex >= plain.length) return false
        if (isSentenceStopBreak(plain, breakIndex)) return true
        val a = plain[breakIndex - 1]
        val b = plain[breakIndex]
        if (a.isWhitespace() || b.isWhitespace()) return true
        if (isLatinLetter(a) && isLatinLetter(b)) return false
        if (isCjk(a) && isCjk(b)) return false
        if (a.isDigit() && b.isDigit()) return false
        return (isCjk(a) && isLatinLetter(b)) || (isLatinLetter(a) && isCjk(b))
    }

    fun isTrustedBreakBetween(prev: String, next: String): Boolean {
        val left = prev.replace('\u00A0', ' ').trimEnd()
        val right = next.replace('\u00A0', ' ').trimStart()
        if (left.isEmpty() || right.isEmpty()) return false
        if (endsWithSentenceStop(left)) return true
        return isTrustedParagraphBreak(left + right, left.length)
    }

    /**
     * 在 (from, endExclusive) 内找合法切点。先找最近的句末，再在比例点附近找空白/文种交界。
     * 找不到则 null，调用方不得硬切。
     */
    fun snapBreakIndex(
        plain: String,
        from: Int,
        preferEnd: Int,
        endExclusive: Int = plain.length,
    ): Int? {
        val lo = (from + 1).coerceAtMost(endExclusive)
        val hi = endExclusive
        if (lo >= hi) return null
        val prefer = preferEnd.coerceIn(lo, hi)
        nearest(lo, hi, prefer) { isSentenceStopBreak(plain, it) }?.let { return it }
        return nearest(lo, hi, prefer) { i ->
            kotlin.math.abs(i - prefer) <= SECONDARY_BREAK_WINDOW && isTrustedParagraphBreak(plain, i)
        }
    }

    private fun nearest(lo: Int, hi: Int, prefer: Int, pred: (Int) -> Boolean): Int? {
        var best: Int? = null
        var bestDist = Int.MAX_VALUE
        for (i in lo until hi) {
            if (!pred(i)) continue
            val d = kotlin.math.abs(i - prefer)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }

    private fun isCjk(c: Char): Boolean = c.code in 0x4E00..0x9FFF

    private fun isLatinLetter(c: Char): Boolean =
        c.code in 0x41..0x5A || c.code in 0x61..0x7A
}
