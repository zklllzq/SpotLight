package com.xmankevin.lightspot.data.llm.aisearch

/**
 * 搜索高亮词。输入栏删空须清针（搜索模式可仍挂上次结果，但不得继续命中高亮）。
 * 仅空格不得改针；非空格输入（芯→芯片、数字）即使 link 集合不变也要跟新词。
 * 组字仅空白（仍有空格字符）不得清已有高亮。
 */
object SearchHighlightQueryPolicy {
    fun needleForHighlight(typed: String): String = typed.trim()

    fun shouldPublishNeedle(previous: String, typed: String): Boolean {
        if (typed.isEmpty()) return previous.isNotEmpty()
        val nextNeedle = needleForHighlight(typed)
        if (nextNeedle.isEmpty()) return false
        return nextNeedle != previous
    }
}
