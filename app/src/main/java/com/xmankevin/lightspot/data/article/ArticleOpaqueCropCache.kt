package com.xmankevin.lightspot.data.article

import java.util.concurrent.ConcurrentHashMap

/** 正文 PNG 解码后的不透明区域。键用 Coil 实际请求的 URL，也回写文章块原 URL。 */
internal object ArticleOpaqueCropCache {
    private val map = ConcurrentHashMap<String, ArticleOpaqueCrop>()

    fun get(url: String): ArticleOpaqueCrop? = map[url]

    fun set(url: String, crop: ArticleOpaqueCrop) {
        if (url.isBlank()) return
        map[url] = crop
    }

    /** 用请求 URL 取到结果后回写文章块原 URL，投影判断和裁切用同一份。 */
    fun adopt(fetchUrl: String, blockUrl: String): ArticleOpaqueCrop? {
        val found = get(fetchUrl) ?: get(blockUrl) ?: return null
        if (blockUrl.isNotBlank()) set(blockUrl, found)
        return found
    }
}
