package com.xmankevin.lightspot.data.llm.aisearch

enum class AiSearchResultMode {
    ON_DEVICE_SEMANTIC,
    ON_DEVICE_ENHANCED,
    CLOUD,
    KEYWORD,
    ;

    fun toSectionLabel(): String = when (this) {
        ON_DEVICE_SEMANTIC -> "端侧语义搜索结果"
        ON_DEVICE_ENHANCED -> "端侧增强语义搜索结果"
        CLOUD -> "云侧搜索结果"
        KEYWORD -> "关键词匹配搜索结果"
    }
}

fun isAiSearchSectionLabel(label: String): Boolean =
    AiSearchResultMode.entries.any { it.toSectionLabel() == label }
