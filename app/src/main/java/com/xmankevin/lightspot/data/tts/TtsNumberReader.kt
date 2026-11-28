package com.xmankevin.lightspot.data.tts

/**
 * 将阿拉伯数字转为中文读法（整数、小数、百分数），供端侧 TTS 使用。
 * 超长连续数字（如手机号）采用逐位读法，避免拗口的长串基数词。
 */
internal object TtsNumberReader {

    private val digitToCn = charArrayOf('零', '一', '二', '三', '四', '五', '六', '七', '八', '九')

    /**
     * 公历年份口播：仅当四位数字**后紧跟**「年」且数值在区间内时，读「二零二四」；
     * 同数字在「元」「个」等语境仍用基数词（二千零二十四）。
     */
    private const val YEAR_DIGIT_STYLE_MIN = 1900
    private const val YEAR_DIGIT_STYLE_MAX = 2199

    private fun isFourDigitYearDigitStyle(digits: String): Boolean {
        if (digits.length != 4) return false
        val v = digits.toIntOrNull() ?: return false
        return v in YEAR_DIGIT_STYLE_MIN..YEAR_DIGIT_STYLE_MAX
    }

    /** 0–9999 段（用于万/亿组合）。 */
    private fun sectionToChinese(n: Int): String {
        require(n in 1..9999)
        val cn = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
        if (n < 10) return cn[n]
        if (n < 20) return "十" + if (n == 10) "" else cn[n % 10]
        if (n < 100) {
            val t = n / 10
            val o = n % 10
            return cn[t] + "十" + if (o == 0) "" else cn[o]
        }
        if (n < 1000) {
            val h = n / 100
            val rest = n % 100
            return cn[h] + "百" + when {
                rest == 0 -> ""
                rest < 10 -> "零" + cn[rest]
                else -> sectionToChinese(rest)
            }
        }
        val th = n / 1000
        val rest = n % 1000
        return cn[th] + "千" + when {
            rest == 0 -> ""
            rest < 100 -> "零" + sectionToChinese(rest)
            else -> sectionToChinese(rest)
        }
    }

    private fun digitByDigitUnsigned(n: Long): String {
        val s = n.toString()
        return buildString(s.length) {
            for (ch in s) {
                if (ch in '0'..'9') append(digitToCn[ch - '0'])
            }
        }
    }

    /**
     * 非负整数转中文读法；[n] 过大时退化为逐位读法。
     */
    fun intToChinese(n: Long): String {
        if (n == 0L) return "零"
        if (n < 0L) return "负" + intToChinese(-n)
        if (n >= 1_0000_0000_0000L) return digitByDigitUnsigned(n)

        var rem = n
        val yi = rem / 100000000L
        rem %= 100000000L
        val wan = rem / 10000L
        val ge = rem % 10000L

        val sb = StringBuilder()
        if (yi > 0) {
            sb.append(sectionToChinese(yi.toInt())).append("亿")
            if (wan == 0L && ge == 0L) return sb.toString()
            if (wan != 0L && wan < 1000) sb.append("零")
            else if (wan == 0L && ge != 0L) sb.append("零")
        }
        if (wan > 0) {
            sb.append(sectionToChinese(wan.toInt())).append("万")
            if (ge != 0L && ge < 1000) sb.append("零")
        }
        if (ge > 0) {
            sb.append(sectionToChinese(ge.toInt()))
        }
        return sb.toString()
    }

    /**
     * 根据连续数字长度选择：短串用基数词，长串（如手机号）用逐位读法。
     * @param followedByNian 原文中该数字段是否**紧接着**「年」（口播年份时用逐位读法）。
     */
    fun digitsToChineseReading(digits: String, followedByNian: Boolean = false): String {
        if (digits.isEmpty()) return ""
        if (!digits.all { it in '0'..'9' }) return digits
        if (digits.length > 18) return digitByDigitDigits(digits)
        if (followedByNian && digits.length == 4 && isFourDigitYearDigitStyle(digits)) {
            return digitByDigitDigits(digits)
        }
        val v = digits.toLongOrNull() ?: return digitByDigitDigits(digits)
        if (digits.length >= 5) return digitByDigitDigits(digits)
        return intToChinese(v)
    }

    private fun digitByDigitDigits(digits: String): String = buildString {
        for (ch in digits) {
            if (ch in '0'..'9') append(digitToCn[ch - '0'])
        }
    }

    /**
     * 小数：整数部分与「点」后逐位数字；负号只出现一次（如 负十二点五）。
     */
    fun decimalToChineseUnsigned(intPart: Long, fracDigits: String): String {
        val sb = StringBuilder()
        sb.append(intToChinese(intPart)).append("点")
        for (ch in fracDigits) {
            if (ch in '0'..'9') sb.append(digitToCn[ch - '0'])
        }
        return sb.toString()
    }

    fun percentToChinese(whole: Long): String =
        if (whole == 0L) "百分之零" else "百分之" + intToChinese(whole)

    /**
     * 解析「整数」「小数」「百分数」片段并返回中文读法与结束下标。
     * 支持可选前导负号（作用于整个数值）。
     */
    fun convertNumberRun(text: String, start: Int): Pair<String, Int> {
        var i = start
        val neg = i < text.length && text[i] == '-'
        if (neg) i++
        val intStart = i
        while (i < text.length && text[i].isDigit()) i++
        if (i == intStart) return "" to start
        val intStr = text.substring(intStart, i)
        val intVal = intStr.toLongOrNull() ?: 0L

        if (i < text.length && text[i] == '.') {
            i++
            val fracStart = i
            while (i < text.length && text[i].isDigit()) i++
            val frac = if (fracStart < i) text.substring(fracStart, i) else ""
            val hasPercent = i < text.length && text[i] == '%'
            if (hasPercent) i++
            if (frac.isEmpty()) {
                val dec = decimalToChineseUnsigned(intVal, "")
                val s = if (hasPercent) {
                    if (neg) "负" + percentToChinese(intVal) else percentToChinese(intVal)
                } else {
                    if (neg) "负$dec" else dec
                }
                return s to i
            }
            if (hasPercent) {
                val inner = decimalToChineseUnsigned(intVal, frac)
                val s = (if (neg) "负" else "") + "百分之" + inner
                return s to i
            }
            val dec = decimalToChineseUnsigned(intVal, frac)
            val s = if (neg) "负$dec" else dec
            return s to i
        }
        if (i < text.length && text[i] == '%') {
            i++
            val s = if (neg) "负" + percentToChinese(intVal) else percentToChinese(intVal)
            return s to i
        }
        // 1–12 月：「4月」「12 月」→「四月」「十二月」，与「月」连读减少断气
        if (!neg && intVal in 1..12L && intStr.length <= 2) {
            var jm = i
            while (jm < text.length && text[jm].isWhitespace()) jm++
            if (jm < text.length && text[jm] == '月') {
                val reading = intToChinese(intVal) + "月"
                return reading to (jm + 1)
            }
        }
        var j = i
        while (j < text.length && text[j].isWhitespace()) j++
        val followedByNian = j < text.length && text[j] == '年'
        val s = if (neg) {
            "负" + digitsToChineseReading(intStr, followedByNian = followedByNian)
        } else {
            digitsToChineseReading(intStr, followedByNian = followedByNian)
        }
        return s to i
    }
}
