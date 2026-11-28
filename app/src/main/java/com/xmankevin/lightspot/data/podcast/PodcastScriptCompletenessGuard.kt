package com.xmankevin.lightspot.data.podcast

/**
 * 播客单人成稿：在「字数上限」与「自然收尾」之间做软裁剪与完整性启发式，避免先 `.take(maxChars)` 再判健康导致半句截断。
 */
object PodcastScriptCompletenessGuard {

    private val ENDING_PUNCT = charArrayOf('。', '！', '？', '…', '」', '』', '"', '\'', '）', ')')

    /** 句末标点（含省略号起首），用于判断是否像完整收束。 */
    fun hasProbableNaturalEnding(text: String): Boolean {
        val t = text.trimEnd()
        if (t.isEmpty()) return false
        val last = t.last()
        if (last in ENDING_PUNCT) return true
        if (t.endsWith("……") || t.endsWith("...")) return true
        return false
    }

    /** 末尾像被硬切断：无收束标点且最后一个非空白字符像半句连接词或逗号。 */
    fun hasProbableAbruptCutoff(text: String): Boolean {
        val t = text.trimEnd()
        if (t.isEmpty()) return false
        if (hasProbableNaturalEnding(t)) return false
        val last = t.last()
        if (last in "，,、；;：:") return true
        if (t.length >= 2) {
            val tail = t.takeLast(4)
            if (tail.any { it in "其这那因所并以而及与为" } && last !in ENDING_PUNCT) return true
        }
        return false
    }

    /**
     * 将超长成稿压到 [maxChars] 以内：优先在不超过 [maxChars] 的范围内找最后一个句号/问号/叹号/换段；
     * 否则退化为最后一个空白；再否则硬截断（极少触发）。
     */
    fun softTrimToMaxChars(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val window = text.take(maxChars)
        val lastPara = window.lastIndexOf("\n\n")
        if (lastPara >= maxChars * 2 / 3) {
            val candidate = text.take(lastPara).trimEnd()
            if (candidate.length in (maxChars / 4)..maxChars) return candidate
        }
        for (sep in listOf('。', '！', '？', '…')) {
            val idx = window.lastIndexOf(sep)
            if (idx >= maxChars * 2 / 3) {
                return text.take(idx + 1).trimEnd()
            }
        }
        val sp = window.lastIndexOf(' ')
        val nl = window.lastIndexOf('\n')
        val cut = maxOf(sp, nl)
        if (cut >= maxChars / 2) return text.take(cut).trimEnd()
        return window.trimEnd()
    }

    /**
     * 云端/端侧压缩二稿的 user 段：要求保留完整结尾并收束在字数内（由模型执行，非本地硬截）。
     */
    fun buildCompressToMaxCharsUserMessage(originalScript: String, maxChars: Int): String =
        """以下是一篇播客口播成稿，可能略超字数或结尾不够干净。请在不丢失核心信息的前提下，改写成**严格不超过 $maxChars 字**的完整口播稿。
要求：
1. 必须有自然的开场与收尾，最后一句必须是完整收束（以 。 ！ ？ 或 … 结尾），禁止半句截断。
2. 禁止输出任何以【】或 [] 包裹的说明行；不要复述本要求；正文从第一句开场白开始。

成稿：
$originalScript"""
}
