package com.xmankevin.lightspot.data.image

/**
 * 资讯卡片封面在 Coil 中的缓存键策略。
 * 网络封面 URL 使用与文章 link 无关的键，使首页、选择面板、文章页等同图共用磁盘/内存缓存。
 */
object FeedCoverImageCacheKeys {

    /** 列表封面解码边长（px），IO 预热与卡片请求对齐，避免把原图像素送进 Compose。 */
    const val LIST_DECODE_PX = 160


    /** 网络封面（http/https）：全应用共用单键；Referer 重试仅改请求头，不改 cache key。 */
    fun forHttpCoverUrl(imageUrl: String): String = "feed_cover_v1|${imageUrl.trim()}"

    /** 本地路径、来源 logo 等非 http 资源：仍与文章 link 绑定，避免误复用。 */
    fun forNonHttpDisplay(itemLink: String, displayUrlOrPath: String?): String =
        "cover_$itemLink|${displayUrlOrPath ?: "none"}"
}
