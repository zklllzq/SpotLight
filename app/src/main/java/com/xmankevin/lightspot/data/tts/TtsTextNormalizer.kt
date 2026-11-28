package com.xmankevin.lightspot.data.tts

/**
 * 部分离线中文 TTS 对纯阿拉伯数字、拉丁字母常无法正确出音；系统 TTS 路径同样受益。
 * 流水线：词典前向最大匹配（含「GPT-4」等带数字整词）→ 规则化数字读法 → 剩余拉丁字母拼读。
 *
 * Android TextToSpeech 等系统引擎能直接读英文单词，勿对拉丁串做拼字母，
 * 否则听起来像逐个字母念（中文腔的「诶、比、西…」）。系统路径用 [normalizeForSystemTts]。
 */
object TtsTextNormalizer {

    /** 词连接符：插在中文数字与紧跟的单位词之间，减轻系统 TTS 在两段间的停顿感。 */
    private const val TTS_WORD_JOINER = "\u2060"

    /**
     * 常见物理/存储单位（长词优先匹配），与 [TtsLexicon] 中单位念法对齐。
     */
    private val CN_NUMBER_TO_UNIT_BIND = listOf(
        "毫安时", "千瓦时", "兆瓦时", "吉比特每秒", "兆比特每秒", "千比特每秒",
        "吉比特", "兆比特", "太比特", "千比特",
        "吉赫", "兆赫", "千赫", "赫兹",
        "吉字节", "兆字节", "千字节", "太字节", "拍字节", "比特率", "比特",
        "纳米", "毫米", "厘米", "分米", "千米", "千克", "毫克", "毫升", "分贝", "瓦时",
    ).sortedByDescending { it.length }

    private val latinLetterReading: Map<Char, String> = mapOf(
        'a' to "诶", 'b' to "比", 'c' to "西", 'd' to "弟", 'e' to "伊", 'f' to "爱弗",
        'g' to "记", 'h' to "艾尺", 'i' to "艾", 'j' to "捷", 'k' to "开", 'l' to "艾勒",
        'm' to "艾姆", 'n' to "恩", 'o' to "欧", 'p' to "批", 'q' to "丘", 'r' to "艾耳",
        's' to "艾斯", 't' to "提", 'u' to "优", 'v' to "维", 'w' to "达布留",
        'x' to "艾克斯", 'y' to "歪", 'z' to "贼"
    )

    /**
     * 将文本规范为更适合中文离线 TTS 的字符串。
     */
    fun normalizeForChineseOfflineTts(text: String): String {
        if (text.isEmpty()) return text
        val afterLex = TtsLexicon.applyLexicon(text)
        val afterNumbers = replaceNumberSequences(afterLex)
        return spellLatinLetterRuns(afterNumbers)
    }

    /**
     * 系统 TTS：词典与数字规则化与离线一致，但**不**将剩余拉丁字母拼成中文单字读音，
     * 以便引擎按英文词/短语自然朗读。
     */
    fun normalizeForSystemTts(text: String): String {
        if (text.isEmpty()) return text
        val afterLex = TtsLexicon.applyLexicon(text, skipKeys = TtsLexicon.lexiconKeysSkippedForSystemTts)
        val afterNumbers = replaceNumberSequences(afterLex)
        return insertWordJoinerCnNumberBeforeUnits(afterNumbers)
    }

    /**
     * 在「中文数字读法」与「紧跟的单位词」之间插入词连接符，使如「七千毫安时」「一百二十赫兹」更顺滑。
     */
    private fun insertWordJoinerCnNumberBeforeUnits(text: String): String {
        if (text.isEmpty()) return text
        var t = text
        for (unit in CN_NUMBER_TO_UNIT_BIND) {
            val escaped = Regex.escape(unit)
            t = Regex("([零一二三四五六七八九十百千万亿]+)$escaped").replace(t) { m ->
                val n = m.groupValues[1]
                if (n.isEmpty()) m.value
                else n + TTS_WORD_JOINER + unit
            }
        }
        return t
    }

    /**
     * 端侧播客专用：在 [normalizeForSystemTts] 基础上做英文标点兼容（逗号/分号全角化），
     * 便于后续按中文标点切 PCM 并插入分级静音。
     */
    fun normalizeForPodcastSystemTts(text: String): String {
        val base = normalizeForSystemTts(text)
        return TtsPodcastProsody.applyAsciiPunctuationForPodcast(base)
    }

    private fun replaceNumberSequences(text: String): String {
        val sb = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val atNegNumber = text[i] == '-' && i + 1 < text.length && text[i + 1].isDigit()
            val atDigit = text[i].isDigit()
            if (atNegNumber || atDigit) {
                val (rep, end) = TtsNumberReader.convertNumberRun(text, i)
                if (rep.isNotEmpty()) {
                    sb.append(rep)
                    i = end
                } else {
                    sb.append(text[i])
                    i++
                }
            } else {
                sb.append(text[i])
                i++
            }
        }
        return sb.toString()
    }

    /** 连续拉丁字母按字母表念读（词典未覆盖的剩余片段）。 */
    private fun spellLatinLetterRuns(text: String): String {
        val sb = StringBuilder(text.length * 2)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isLetter() && c.code < 128) {
                var j = i
                while (j < text.length) {
                    val ch = text[j]
                    if (ch.isLetter() && ch.code < 128) j++ else break
                }
                appendLatinBlock(sb, text.substring(i, j))
                i = j
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun appendLatinBlock(out: StringBuilder, block: String) {
        if (block.isEmpty()) return
        val lower = block.lowercase()
        var first = true
        for (ch in lower) {
            if (!ch.isLetter()) continue
            val reading = latinLetterReading[ch] ?: continue
            if (!first) out.append(' ')
            out.append(reading)
            first = false
        }
    }
}
