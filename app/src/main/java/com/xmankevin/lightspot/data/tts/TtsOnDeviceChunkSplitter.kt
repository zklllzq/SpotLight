package com.xmankevin.lightspot.data.tts

/**
 * 端侧/端云协同播客系统 TTS：长文本按标点切分为多段，避免单次过长导致 native 返回空 PCM。
 * 切分边界须避开版本号与小数（如 `6.0`、`HarmonyOS 6.1.0.125SP52`），否则会拆成无意义字幕段。
 */
object TtsOnDeviceChunkSplitter {
    private const val MIN_SPLIT_CHARS = 12
    private val strongBoundaries = charArrayOf('。', '！', '？', '\n', '；', '.', '!', '?', ';')
    private val weakBoundaries = charArrayOf('，', ',')

    /**
     * 在 [index] 处的字符是否可作为 TTS 外层 chunk 切分点。
     * 英文句点若处于数字/版本号中间（前后为数字，或前为数字后为字母如 build 号）则不可切。
     */
    fun isSafeSplitBoundary(text: String, index: Int): Boolean {
        if (index !in text.indices) return false
        return when (text[index]) {
            '.', '．' -> {
                val prev = text.getOrNull(index - 1)
                val next = text.getOrNull(index + 1)
                when {
                    prev?.isDigit() == true && next?.isDigit() == true -> false
                    prev?.isDigit() == true && next?.isLetter() == true -> false
                    else -> true
                }
            }
            ',', '，' -> {
                val prev = text.getOrNull(index - 1)
                val nextImmediate = text.getOrNull(index + 1)
                val nextNonWhitespace = text.substring(index + 1).firstOrNull { !it.isWhitespace() }
                when {
                    prev?.isDigit() == true && nextImmediate?.isDigit() == true -> false
                    // "1, 000" 这类数字分组也视作不可切分边界。
                    prev?.isDigit() == true && nextNonWhitespace?.isDigit() == true -> false
                    else -> true
                }
            }
            else -> true
        }
    }

    fun split(text: String, maxChunkChars: Int): List<String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyList()
        if (t.length <= maxChunkChars) return listOf(t)
        val out = ArrayList<String>()
        var start = 0
        while (start < t.length) {
            val endLimit = kotlin.math.min(start + maxChunkChars, t.length)
            if (endLimit >= t.length) {
                val last = t.substring(start).trim()
                if (last.isNotEmpty()) out.add(last)
                break
            }
            fun findBestCut(boundaries: CharArray): Int {
                var cut = -1
                for (b in boundaries) {
                    var idx = t.lastIndexOf(b, endLimit - 1)
                    while (idx >= start) {
                        if (isSafeSplitBoundary(t, idx) && idx - start + 1 >= MIN_SPLIT_CHARS) {
                            cut = kotlin.math.max(cut, idx)
                            break
                        }
                        idx = t.lastIndexOf(b, idx - 1)
                    }
                }
                return cut
            }
            // 逗号降级：优先句末/分号/换行；仅在找不到强边界时，才退回逗号切分。
            val strongCut = findBestCut(strongBoundaries)
            var cut = if (strongCut >= start) strongCut else findBestCut(weakBoundaries)
            if (cut < start) cut = endLimit - 1
            val chunk = t.substring(start, cut + 1).trim()
            if (chunk.isNotEmpty()) out.add(chunk)
            start = cut + 1
            while (start < t.length && t[start].isWhitespace()) start++
        }
        return if (out.isEmpty()) listOf(t) else out
    }
}
