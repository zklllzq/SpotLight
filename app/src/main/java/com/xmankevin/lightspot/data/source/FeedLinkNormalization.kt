package com.xmankevin.lightspot.data.source

/**
 * 正文内联链接与 [com.xmankevin.lightspot.data.model.FeedItem.link] 的宽松匹配键：
 * 去 scheme / query / fragment / 尾斜杠，host 小写并去 `www.`。
 */
internal fun normalizeArticleLinkForMatch(url: String): String {
    val s = url.trim()
    if (s.isEmpty()) return s
    val withoutScheme = s.substringAfter("://")
    val noFragment = withoutScheme.substringBefore('#')
    val noQuery = noFragment.substringBefore('?')
    val noTrailSlash = noQuery.trimEnd('/')
    val host = noTrailSlash.substringBefore('/').lowercase().removePrefix("www.")
    val path = noTrailSlash.substringAfter('/', "")
    return if (path.isEmpty()) host else "$host/$path"
}
