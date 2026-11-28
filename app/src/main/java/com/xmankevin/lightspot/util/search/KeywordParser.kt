package com.xmankevin.lightspot.util.search
/**
 * 将输入框字符串按英文逗号、中文逗号分隔为关键词列表，去空、去重、trim。
 * 用于摘要卡多关键词输入。
 */
object KeywordParser {

    fun parseToKeywords(input: String?): List<String> {
        if (input.isNullOrBlank()) return emptyList()
        return input.split(',', '，')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /** 在已有关键词字符串后追加一个标签，去重，用逗号分隔 */
    fun appendKeywordDedupe(current: String, newTag: String): String {
        val list = parseToKeywords(current).toMutableList()
        if (newTag.trim().isBlank()) return current
        val tag = newTag.trim()
        if (tag in list) return current
        list.add(tag)
        return list.joinToString("，")
    }

    /** 在已有关键词字符串后追加多个标签，去重，用中文逗号分隔 */
    fun appendKeywordsDedupe(current: String, newTags: List<String>): String {
        var result = current
        for (tag in newTags) {
            result = appendKeywordDedupe(result, tag)
        }
        return result
    }
}
