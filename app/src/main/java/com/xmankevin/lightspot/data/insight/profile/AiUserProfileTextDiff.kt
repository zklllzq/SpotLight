package com.xmankevin.lightspot.data.insight.profile
object AiUserProfileTextDiff {

    /** 字符级 LCS diff 上限；超出则降级为整段展示，避免主线程 O(n×m) 卡死。 */
    const val MAX_CHAR_DIFF_LENGTH = 2_500

    enum class Op {
        Equal,
        Delete,
        Insert,
    }

    data class Segment(val op: Op, val text: String)

    /**
     * 带长度保护的 diff：过长文本不做字符级 LCS，直接展示更新后全文（标记为 Equal）。
     */
    fun safeDiffOperations(oldText: String, newText: String): List<Segment> {
        if (oldText.length > MAX_CHAR_DIFF_LENGTH || newText.length > MAX_CHAR_DIFF_LENGTH) {
            return when {
                newText.isEmpty() && oldText.isNotEmpty() -> listOf(Segment(Op.Delete, oldText))
                newText.isNotEmpty() -> listOf(Segment(Op.Equal, newText))
                else -> listOf(Segment(Op.Equal, "（无内容）"))
            }
        }
        return diffOperations(oldText, newText)
    }

    fun diffOperations(oldText: String, newText: String): List<Segment> {
        if (oldText == newText) {
            return if (oldText.isEmpty()) emptyList() else listOf(Segment(Op.Equal, oldText))
        }
        if (oldText.isEmpty()) return listOf(Segment(Op.Insert, newText))
        if (newText.isEmpty()) return listOf(Segment(Op.Delete, oldText))

        val a = oldText.toList()
        val b = newText.toList()
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) {
            for (j in 1..m) {
                dp[i][j] = if (a[i - 1] == b[j - 1]) {
                    dp[i - 1][j - 1] + 1
                } else {
                    maxOf(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }

        val raw = mutableListOf<Pair<Op, Char>>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1] == b[j - 1] -> {
                    raw.add(Op.Equal to a[i - 1])
                    i--
                    j--
                }
                j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j]) -> {
                    raw.add(Op.Insert to b[j - 1])
                    j--
                }
                else -> {
                    raw.add(Op.Delete to a[i - 1])
                    i--
                }
            }
        }
        raw.reverse()
        return mergeAdjacent(raw)
    }

    private fun mergeAdjacent(raw: List<Pair<Op, Char>>): List<Segment> {
        if (raw.isEmpty()) return emptyList()
        val merged = mutableListOf<Segment>()
        var currentOp = raw.first().first
        val sb = StringBuilder()
        for ((op, ch) in raw) {
            if (op != currentOp) {
                merged.add(Segment(currentOp, sb.toString()))
                sb.clear()
                currentOp = op
            }
            sb.append(ch)
        }
        merged.add(Segment(currentOp, sb.toString()))
        return merged
    }
}
