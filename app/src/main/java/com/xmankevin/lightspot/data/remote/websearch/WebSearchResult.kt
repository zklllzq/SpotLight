package com.xmankevin.lightspot.data.remote.websearch

/**
 * 统一联网搜索结果条目，供 prompt 拼接与 UI 展示。
 */
data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String
)
