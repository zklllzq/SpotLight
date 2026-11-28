package com.xmankevin.lightspot.data.tts

/**
 * 播客端侧系统 TTS：在规范化文本上按中文标点切句，并在 PCM 层插入分级静音，
 * 使逗号/顿号、分号、句末的停顿区分度优于单次整段合成。
 *
 * 不插入换行符，避免与字幕、字节对齐逻辑冲突。
 */
object TtsPodcastProsody {

    /** 顿号「、」后（略短于逗号） */
    const val PAUSE_AFTER_COMMA_ALT_MS = 75L

    /** 逗号后 */
    const val PAUSE_AFTER_COMMA_MS = 95L

    /** 分号后 */
    const val PAUSE_AFTER_SEMICOLON_MS = 135L

    /** 句末「。！？」后 */
    const val PAUSE_AFTER_SENTENCE_MS = 290L

    private val asciiCommaNotThousands = Regex("""(?<![0-9]),(?![0-9])""")
    private val asciiSemicolonSafe = Regex("""(?<![0-9]);(?![0-9])""")

    /**
     * 在 [TtsTextNormalizer.normalizeForSystemTts] 之后调用：
     * 将非千分位英文逗号/分号转为全角，便于引擎按中文标点断气口。
     */
    fun applyAsciiPunctuationForPodcast(text: String): String {
        if (text.isEmpty()) return text
        var t = asciiCommaNotThousands.replace(text, "，")
        t = asciiSemicolonSafe.replace(t, "；")
        return t
    }

    /**
     * 按标点切分为若干朗读子句；[Pair.second] 为本句合成结束后、下一句之前的静音毫秒数（末句为 0）。
     */
    fun splitForPcmClauses(normalizedParagraph: String): List<Pair<String, Long>> {
        if (normalizedParagraph.isEmpty()) return emptyList()
        val out = ArrayList<Pair<String, Long>>()
        val sb = StringBuilder()
        var i = 0
        fun flush(silenceAfterMs: Long) {
            if (sb.isEmpty()) return
            val chunk = sb.toString()
            sb.clear()
            out.add(chunk to silenceAfterMs)
        }
        while (i < normalizedParagraph.length) {
            val c = normalizedParagraph[i]
            sb.append(c)
            when (c) {
                '、' -> flush(PAUSE_AFTER_COMMA_ALT_MS)
                '，' -> flush(PAUSE_AFTER_COMMA_MS)
                '；' -> flush(PAUSE_AFTER_SEMICOLON_MS)
                '。', '！', '？' -> flush(PAUSE_AFTER_SENTENCE_MS)
            }
            i++
        }
        if (sb.isNotEmpty()) {
            out.add(sb.toString() to 0L)
        }
        if (out.isEmpty()) return emptyList()
        // 段末不再有「句间」静音，段间由外层 \n\n 插入更长 PCM 静音
        val last = out.removeAt(out.lastIndex)
        out.add(last.first to 0L)
        return out
    }
}
