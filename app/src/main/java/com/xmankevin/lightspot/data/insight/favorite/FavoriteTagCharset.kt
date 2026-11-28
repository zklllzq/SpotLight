package com.xmankevin.lightspot.data.insight.favorite
/**
 * 收藏标签只保留字、数字、间隔号与连字符。
 * 斜杠、反斜杠、句读与其它结构符一律非法。
 */
object FavoriteTagCharset {
    fun isAllowedChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '-' || c == '·'

    fun containsIllegal(tag: String): Boolean =
        tag.any { !isAllowedChar(it) }

    fun stripIllegal(tag: String): String =
        tag.filter(::isAllowedChar)

    fun sanitizeStoredTags(tags: List<String>): List<String> =
        tags.map { stripIllegal(it.trim()) }
            .filter { it.length in 2..24 }
            .distinct()
}
