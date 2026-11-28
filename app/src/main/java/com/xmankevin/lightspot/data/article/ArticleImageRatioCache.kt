package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import java.util.concurrent.ConcurrentHashMap

/** 文章内图片 URL → 已解码宽高比；二次进入走 Cached 相位。画面包只订，不持有这份缓存。 */
internal object ArticleImageRatioCache {
    private val map = ConcurrentHashMap<String, Float>()

    fun get(url: String): Float? = map[url]

    fun set(url: String, ratio: Float) {
        map[url] = ratio
    }

    fun hasAnyIn(blocks: List<ArticleBlock>): Boolean =
        blocks.filterIsInstance<ArticleBlock.ImageBlock>().any { get(it.url) != null }
}
