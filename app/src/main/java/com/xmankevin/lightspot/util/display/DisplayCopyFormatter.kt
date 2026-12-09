package com.xmankevin.lightspot.util.display
/**
 * ColorOS 类界面文案展示格式化：单次扫描、幂等、无链式正则。
 *
 * 规则概要：
 * 1. 东亚文字与英文/数字相邻时插入半角空格
 * 2. 数字与单位、货币符号与数字之间不加空格
 * 3. 化学式 / 专有名词 token 内不拆；单词（≥2 字母）与数字之间插空格
 * 4. 标题/按钮/标签/Toast 去句末句号；正文类东亚语境末尾 `.` → `。`
 * 5. 东亚/序列省略号为 ⋯；英文语境为 …
 * 6. 标点旁空格：贴着东亚文字或全角标点时删；英文语境只删句末标点前、开括号后的，引号/连字符/`&` 两侧保留
 */
object DisplayCopyFormatter {

    private val TRIM_END_PERIOD_KINDS = setOf(
        DisplayTextKind.Title,
        DisplayTextKind.Button,
        DisplayTextKind.Tag,
        DisplayTextKind.Toast,
    )

    private val KEEP_END_PERIOD_KINDS = setOf(
        DisplayTextKind.Subtitle,
        DisplayTextKind.Description,
        DisplayTextKind.Body,
        DisplayTextKind.Paragraph,
    )

    /** 最长优先，大小写不敏感。不含独立 `K`（避免 4K）。 */
    private val LETTER_UNITS = listOf(
        "THz", "GHz", "MHz", "KHz", "Hz",
        "Tbps", "Gbps", "Mbps", "Kbps", "bps",
        "mAh", "kWh", "dpi", "ppi", "fps", "rpm",
        "min", "µm", "μm", "µg", "µl", "µA",
        "us", "um", "ug", "ul", "mL", "ml",
        "EB", "PB", "TB", "GB", "MB", "KB",
        "ns", "ms", "nm", "mm", "cm", "km",
        "kg", "mg", "Ah", "Wh", "MW", "mW", "kW",
        "kV", "mV", "µs",
        "px", "dp", "sp", "pt", "in", "ft", "yd", "mi",
        "dB",
        "B", "s", "h", "L", "m", "g", "t",
        "W", "V", "A", "Ω",
    ).sortedByDescending { it.length }

    private val SYMBOL_UNITS = setOf('%', '％', '‰', '°', '℃', '℉', '′', '″', 'Ω')

    private val CURRENCY_SYMBOLS = setOf('$', '€', '£', '¥', '￥', '₩', '₹', '₽', '¢', '＄', '￡', '￦')

    fun formatForDisplay(text: String, kind: DisplayTextKind): String {
        if (text.isEmpty()) return text
        if (kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code) return text
        if (!needsFormatting(text, kind)) return text
        return DisplayCopyCache.getOrCompute(kind, text)
    }

    /** 不经 L1 缓存，供缓存层与批量预计算使用。 */
    fun formatForDisplayUncached(text: String, kind: DisplayTextKind): String {
        if (text.isEmpty()) return text
        if (kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code) return text
        var s = normalizeEllipsis(text)
        s = normalizeDigitEmDash(s)
        s = insertSpacing(s)
        if (containsEastAsian(s)) {
            s = normalizePunctuation(s)
            s = applyEastAsianTrailingPeriod(s, kind)
        }
        s = applyKindTailRules(s, kind)
        return s
    }

    fun needsFormatting(text: String, kind: DisplayTextKind): Boolean {
        if (text.isEmpty()) return false
        if (kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code) return false
        if (containsEastAsian(text)) return true
        return needsLatinTransform(text, kind)
    }

    /** 兼容旧名：现为东亚文字（汉字 / 假名 / 韩文）。 */
    fun containsCjk(text: String): Boolean = containsEastAsian(text)

    fun containsEastAsian(text: String): Boolean {
        for (ch in text) {
            if (isEastAsian(ch)) return true
        }
        return false
    }

    private fun needsLatinTransform(text: String, kind: DisplayTextKind): Boolean {
        if (kind in TRIM_END_PERIOD_KINDS) {
            val t = text.trimEnd()
            if (t.endsWith('.') || t.endsWith('。')) return true
        }
        if (hasEllipsisRun(text)) return true
        if (hasDigitEmDash(text)) return true
        if (hasCurrencyDigitSpace(text)) return true
        if (hasDigitUnitSpace(text)) return true
        if (hasWordDigitBoundary(text)) return true
        return false
    }

    private fun isEastAsian(ch: Char): Boolean {
        val c = ch.code
        return c in 0x4E00..0x9FFF ||
            c in 0x3400..0x4DBF ||
            c in 0xF900..0xFAFF ||
            ch in '〇'..'龥' ||
            c in 0x3040..0x309F ||
            c in 0x30A0..0x30FF ||
            c in 0xFF66..0xFF9D ||
            c in 0xAC00..0xD7AF ||
            c in 0x1100..0x11FF ||
            c in 0x3130..0x318F
    }

    private fun isAsciiLetter(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z'

    private fun isAsciiDigit(ch: Char): Boolean = ch in '0'..'9'

    private fun isAsciiAlnum(ch: Char): Boolean = isAsciiLetter(ch) || isAsciiDigit(ch)

    private fun isCurrency(ch: Char): Boolean = ch in CURRENCY_SYMBOLS

    private const val HORIZONTAL_ELLIPSIS = '…'
    private const val MIDLINE_ELLIPSIS = '⋯'
    private const val EM_DASH = '—'

    private fun isEllipsisChar(ch: Char): Boolean =
        ch == HORIZONTAL_ELLIPSIS || ch == MIDLINE_ELLIPSIS

    private fun matchEllipsisRunEnd(text: String, start: Int): Int {
        if (start >= text.length) return -1
        val ch = text[start]
        when {
            ch == '.' -> {
                var i = start
                while (i < text.length && text[i] == '.') i++
                return if (i - start >= 3) i else -1
            }
            ch == '。' -> {
                var i = start
                while (i < text.length && text[i] == '。') i++
                return if (i - start >= 3) i else -1
            }
            isEllipsisChar(ch) -> {
                var i = start
                while (i < text.length && isEllipsisChar(text[i])) i++
                return i
            }
        }
        return -1
    }

    private fun isSequenceEllipsis(text: String, runStart: Int): Boolean {
        var i = runStart - 1
        while (i >= 0 && text[i] == ' ') i--
        if (i < 0) return false
        val ch = text[i]
        return isAsciiDigit(ch) || ch == ',' || ch == '，' || ch == ';' || ch == '；'
    }

    private fun hasEllipsisRun(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val end = matchEllipsisRunEnd(text, i)
            if (end > i) return true
            i++
        }
        return false
    }

    private fun normalizeEllipsis(text: String): String {
        val eastAsian = containsEastAsian(text)
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val end = matchEllipsisRunEnd(text, i)
            if (end > i) {
                val ideographic = text[i] == '。'
                val target =
                    if (eastAsian || ideographic || isSequenceEllipsis(text, i)) {
                        MIDLINE_ELLIPSIS
                    } else {
                        HORIZONTAL_ELLIPSIS
                    }
                out.append(target)
                i = end
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }

    private fun hasDigitEmDash(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            if (text[i] == EM_DASH) {
                var left = i - 1
                while (left >= 0 && text[left] == ' ') left--
                var right = i + 1
                while (right < text.length && text[right] == ' ') right++
                if (left >= 0 && right < text.length &&
                    isAsciiDigit(text[left]) && isAsciiDigit(text[right])
                ) {
                    return true
                }
            }
            i++
        }
        return false
    }

    private fun normalizeDigitEmDash(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == EM_DASH) {
                var left = i - 1
                while (left >= 0 && text[left] == ' ') left--
                var right = i + 1
                while (right < text.length && text[right] == ' ') right++
                if (left >= 0 && right < text.length &&
                    isAsciiDigit(text[left]) && isAsciiDigit(text[right])
                ) {
                    while (out.isNotEmpty() && out.last() == ' ') {
                        out.deleteCharAt(out.lastIndex)
                    }
                    out.append('-')
                    i = right
                    continue
                }
            }
            out.append(text[i])
            i++
        }
        return out.toString()
    }

    private fun letterUnitLenAt(text: String, start: Int): Int {
        if (start >= text.length) return 0
        for (unit in LETTER_UNITS) {
            if (DisplayCopyProtectedTokens.regionStartsWith(text, start, unit, ignoreCase = true) &&
                DisplayCopyProtectedTokens.isTokenBoundaryAfter(text, start + unit.length)
            ) {
                return unit.length
            }
        }
        return 0
    }

    private fun symbolUnitLenAt(text: String, start: Int): Int {
        if (start >= text.length) return 0
        if (start + 1 < text.length && text[start] == '°' &&
            (text[start + 1] == 'C' || text[start + 1] == 'F' ||
                text[start + 1] == 'c' || text[start + 1] == 'f')
        ) {
            return 2
        }
        if (text[start] in SYMBOL_UNITS) return 1
        return 0
    }

    private fun isDigitLikeBefore(text: String, index: Int): Boolean {
        if (index < 0) return false
        val ch = text[index]
        return isAsciiDigit(ch) || ch == '.'
    }

    private fun isDigitUnitBoundary(text: String, beforeIndex: Int, unitStart: Int): Boolean {
        if (!isDigitLikeBefore(text, beforeIndex) || unitStart >= text.length) return false
        return letterUnitLenAt(text, unitStart) > 0 || symbolUnitLenAt(text, unitStart) > 0
    }

    private fun isCurrencyDigitPair(a: Char, b: Char): Boolean =
        (isCurrency(a) && (isAsciiDigit(b) || b == '.')) ||
            (isCurrency(b) && (isAsciiDigit(a) || a == '.'))

    private fun asciiLetterRunLenBefore(text: String, digitIndex: Int): Int {
        var i = digitIndex - 1
        var n = 0
        while (i >= 0 && isAsciiLetter(text[i])) {
            n++
            i--
        }
        return n
    }

    private fun asciiLetterRunLenAfter(text: String, digitIndex: Int): Int {
        var i = digitIndex + 1
        var n = 0
        while (i < text.length && isAsciiLetter(text[i])) {
            n++
            i++
        }
        return n
    }

    private fun isWordDigitBoundary(text: String, aIndex: Int, bIndex: Int): Boolean {
        val a = text[aIndex]
        val b = text[bIndex]
        if (isAsciiLetter(a) && isAsciiDigit(b)) {
            return asciiLetterRunLenBefore(text, bIndex) >= 2
        }
        if (isAsciiDigit(a) && isAsciiLetter(b)) {
            return asciiLetterRunLenAfter(text, aIndex) >= 2
        }
        return false
    }

    /**
     * 引号、连字符、`&`、斜杠等两侧都可能是英文词间空格；只有贴着东亚文字或全角标点时才删。
     * 英文语境只删句末类标点前、开括号后的空格。
     */
    private fun shouldRemoveSpaceBetween(prev: Char, next: Char, text: String, nextIndex: Int): Boolean {
        if (isDigitUnitBoundary(text, nextIndex - 2, nextIndex)) return true
        if (isCurrencyDigitPair(prev, next)) return true
        val eastAsianSide = isEastAsianSide(prev) || isEastAsianSide(next)
        if (isPunctuationNoSpace(next) && !isSpaceAllowedBefore(next) &&
            (eastAsianSide || isClosingPunctuation(next))
        ) {
            return true
        }
        if (isPunctuationNoSpace(prev) && !isSpaceAllowedAfter(prev, next) &&
            (eastAsianSide || isOpeningPunctuation(prev))
        ) {
            return true
        }
        return false
    }

    private fun isEastAsianSide(ch: Char): Boolean = isEastAsian(ch) || isFullWidthPunctuation(ch)

    private fun isFullWidthPunctuation(ch: Char): Boolean = when (ch) {
        '，', '。', '；', '：', '！', '？', '、', '」', '』', '》', '）', '「', '『', '《', '（', '％', MIDLINE_ELLIPSIS -> true
        else -> false
    }

    private fun isClosingPunctuation(ch: Char): Boolean = when (ch) {
        '.', ',', ';', ':', '!', '?', HORIZONTAL_ELLIPSIS, '%', '‰', ')', ']', '}', '°', '℃', '℉', '′', '″' -> true
        else -> false
    }

    private fun isOpeningPunctuation(ch: Char): Boolean = ch == '(' || ch == '[' || ch == '{'

    /** 英文列表/句号后的空格保留；全角标点与开闭括号旁仍删。 */
    private fun isSpaceAllowedAfter(prev: Char, next: Char): Boolean =
        when (prev) {
            ',', ';', ':' -> isAsciiAlnum(next) || isCurrency(next)
            '.', '!', '?' -> isAsciiLetter(next)
            else -> false
        }

    private fun isSpaceAllowedBefore(next: Char): Boolean = false

    private fun shouldSpaceBetween(text: String, aIndex: Int, bIndex: Int): Boolean {
        val a = text[aIndex]
        val b = text[bIndex]
        if (a == ' ' || b == ' ') return false
        if (isPunctuationNoSpace(a) || isPunctuationNoSpace(b)) return false
        if (isDigitUnitBoundary(text, aIndex, bIndex)) return false
        if (isCurrencyDigitPair(a, b)) return false
        if (isEastAsian(a) && (isAsciiAlnum(b) || isCurrency(b))) return true
        if (isEastAsian(b) && (isAsciiAlnum(a) || isCurrency(a))) return true
        if (isWordDigitBoundary(text, aIndex, bIndex)) return true
        return false
    }

    private fun insertSpacing(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == ' ') {
                val prev = out.lastOrNull()
                val next = if (i + 1 < text.length) text[i + 1] else null
                if (prev != null && next != null &&
                    shouldRemoveSpaceBetween(prev, next, text, i + 1)
                ) {
                    i++
                    continue
                }
                out.append(ch)
                i++
                continue
            }
            val tokenEnd = DisplayCopyProtectedTokens.matchProtectedTokenEnd(text, i)
            if (tokenEnd > i) {
                out.append(text, i, tokenEnd)
                if (tokenEnd < text.length) {
                    val next = text[tokenEnd]
                    if (next != ' ' && shouldSpaceBetween(text, tokenEnd - 1, tokenEnd)) {
                        out.append(' ')
                    }
                }
                i = tokenEnd
                continue
            }
            out.append(ch)
            if (i + 1 < text.length) {
                val next = text[i + 1]
                if (next != ' ' && shouldSpaceBetween(text, i, i + 1)) {
                    out.append(' ')
                }
            }
            i++
        }
        return out.toString()
    }

    private fun hasWordDigitBoundary(text: String): Boolean {
        var i = 0
        while (i + 1 < text.length) {
            if (DisplayCopyProtectedTokens.matchProtectedTokenEnd(text, i) > i) {
                i++
                continue
            }
            if (isDigitUnitBoundary(text, i, i + 1)) {
                i++
                continue
            }
            if (isWordDigitBoundary(text, i, i + 1)) return true
            i++
        }
        return false
    }

    private fun hasCurrencyDigitSpace(text: String): Boolean {
        var i = 0
        while (i + 2 < text.length) {
            if (text[i + 1] == ' ' && isCurrencyDigitPair(text[i], text[i + 2])) return true
            i++
        }
        return false
    }

    private fun hasDigitUnitSpace(text: String): Boolean {
        var i = 0
        while (i + 2 < text.length) {
            if (text[i + 1] == ' ' && isDigitUnitBoundary(text, i, i + 2)) return true
            i++
        }
        return false
    }

    private fun isPunctuationNoSpace(ch: Char): Boolean = when (ch) {
        '.', ',', ';', ':', '!', '?', '，', '。', '；', '：', '！', '？',
        '、', HORIZONTAL_ELLIPSIS, MIDLINE_ELLIPSIS, '%', '％', '‰',
        ')', ']', '}', '」', '』', '》', '）', '”', '"', '\'',
        '(', '[', '{', '「', '『', '《', '（', '“', '/', '\\', '@', '#', '&', '*', '+', '-', '=', '<', '>',
        '°', '℃', '℉', '′', '″',
        -> true
        else -> false
    }

    private fun normalizePunctuation(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when (ch) {
                ',' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    val nextEa = (i + 1 < text.length && isEastAsian(text[i + 1]))
                    out.append(if (prevEa || nextEa) '，' else ',')
                }
                ';' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    val nextEa = (i + 1 < text.length && isEastAsian(text[i + 1]))
                    out.append(if (prevEa || nextEa) '；' else ';')
                }
                ':' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    val nextEa = (i + 1 < text.length && isEastAsian(text[i + 1]))
                    out.append(if (prevEa || nextEa) '：' else ':')
                }
                '!' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    out.append(if (prevEa) '！' else '!')
                }
                '?' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    out.append(if (prevEa) '？' else '?')
                }
                '(' -> {
                    val nextEa = (i + 1 < text.length && isEastAsian(text[i + 1]))
                    out.append(if (nextEa) '（' else '(')
                }
                ')' -> {
                    val prevEa = out.lastOrNull()?.let { isEastAsian(it) } == true
                    out.append(if (prevEa) '）' else ')')
                }
                else -> out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private fun applyEastAsianTrailingPeriod(text: String, kind: DisplayTextKind): String {
        if (kind !in KEEP_END_PERIOD_KINDS) return text
        val end = text.indexOfLast { it != ' ' }
        if (end < 0 || text[end] != '.') return text
        return text.substring(0, end) + '。' + text.substring(end + 1)
    }

    private fun applyKindTailRules(text: String, kind: DisplayTextKind): String {
        var s = text.trim()
        if (kind in TRIM_END_PERIOD_KINDS) {
            s = s.trimEnd('.', '。')
        }
        return s
    }
}

fun String.displayFormatted(kind: DisplayTextKind): String =
    DisplayCopyFormatter.formatForDisplay(this, kind)
