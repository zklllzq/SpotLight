package com.xmankevin.lightspot.data.insight.article
/**
 * RSS 的 [FeedItem.description] 常为 HTML，含 iframe 视频整段、长图 URL、标签与属性等；
 * 与 [ArticleInsightLlmPolicy.INPUT_CHAR_THRESHOLD] 比较时只统计「可读文本」近似长度，避免与网页正文观感不一致。
 */
/**
 * 与 [estimateRssPlainTextLengthForInsightThreshold] 相同管线，返回去 HTML 后的可读纯文本，
 * 供英文/中文阈值判断等复用（与长度统计口径一致）。
 */
internal fun rssPlainTextForInsightThreshold(raw: String): String {
    if (raw.isBlank()) return ""
    var s = decodeHtmlEntitiesForInsightLength(raw)
    s = Regex("(?is)<!--.*?-->").replace(s, "")
    s = Regex("(?is)<script\\b[^>]*>.*?</script>").replace(s, "")
    s = Regex("(?is)<style\\b[^>]*>.*?</style>").replace(s, "")
    s = Regex("(?is)<iframe\\b[^>]*/>").replace(s, "")
    s = Regex("(?is)<iframe\\b[^>]*>.*?</iframe>").replace(s, "")
    s = Regex("(?is)<video\\b[^>]*/>").replace(s, "")
    s = Regex("(?is)<video\\b[^>]*>.*?</video>").replace(s, "")
    s = Regex("(?is)<audio\\b[^>]*/>").replace(s, "")
    s = Regex("(?is)<audio\\b[^>]*>.*?</audio>").replace(s, "")
    s = Regex("(?is)<embed\\b[^>]*\\s*/?>").replace(s, "")
    s = Regex("(?is)<embed\\b[^>]*>.*?</embed>").replace(s, "")
    s = Regex("(?is)<object\\b[^>]*>.*?</object>").replace(s, "")
    s = Regex("(?is)<picture\\b[^>]*>.*?</picture>").replace(s, "")
    s = Regex("(?is)<img\\b[^>]*\\s*/?>").replace(s, "")
    s = Regex("(?is)<source\\b[^>]*\\s*/?>").replace(s, "")
    s = Regex("(?is)<svg\\b[^>]*>.*?</svg>").replace(s, "")
    s = Regex("<[^>]+>").replace(s, "")
    s = Regex("\\s+").replace(s, " ").trim()
    s = stripBareUrlsForInsightThreshold(s)
    return s
}

/**
 * 从纯文本中移除裸 URL（http/https/www 开头），避免链接文本被计入 AI 速览字数阈值。
 * 仅剥离协议/ www 前缀的 URL 文本，保留正文与锚文本。
 */
internal fun stripBareUrlsForInsightThreshold(s: String): String {
    if (s.isBlank()) return s
    var t = Regex("(?i)https?://\\S+").replace(s, " ")
    t = Regex("(?i)\\bwww\\.[^\\s]+").replace(t, " ")
    return Regex("\\s+").replace(t, " ").trim()
}

internal fun estimateRssPlainTextLengthForInsightThreshold(raw: String): Int =
    rssPlainTextForInsightThreshold(raw).length

private fun decodeHtmlEntitiesForInsightLength(s: String): String {
    var t = Regex("&#(\\d+);").replace(s) { m ->
        val v = m.groupValues[1].toIntOrNull() ?: return@replace m.value
        codePointToString(v) ?: m.value
    }
    t = Regex("&#x([0-9a-fA-F]+);").replace(t) { m ->
        val v = m.groupValues[1].toIntOrNull(16) ?: return@replace m.value
        codePointToString(v) ?: m.value
    }
    t = t.replace("&amp;", "\uE000")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
    return t.replace("\uE000", "&")
}

private fun codePointToString(v: Int): String? {
    if (v < 0 || v > java.lang.Character.MAX_CODE_POINT) return null
    return if (v < 0x10000) v.toChar().toString() else String(java.lang.Character.toChars(v))
}
