package com.xmankevin.lightspot.data.remote.websearch

/**
 * 统一联网搜索结果条目，供 prompt 拼接与 UI 展示。
 */
data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    /** 搜索服务返回的网页发布时间（RFC 3339），未知时为空。 */
    val publishedAt: String? = null,
    /** 长摘要供模型使用，原始短摘要可能另含日期。 */
    val shortSnippet: String = "",
)
