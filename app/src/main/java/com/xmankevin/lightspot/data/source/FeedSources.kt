package com.xmankevin.lightspot.data.source

/**
 * 数据源配置：URL 与显示名称。
 * IT之家及多源资讯聚合。
 */
data class FeedSource(val url: String, val name: String)

object FeedSources {
    /** 固定 RSS 数据源 */
    val FIXED_SOURCES: List<FeedSource> = listOf(
        FeedSource("https://www.ithome.com/rss/", "IT之家"),
        FeedSource("https://arstechnica.com/feed/", "Ars Technica"),
        FeedSource("https://blog.cloudflare.com/zh-cn/rss", "Cloudflare 博客"),
        FeedSource("https://sspai.com/feed", "少数派"),
        FeedSource("https://36kr.com/feed", "36氪"),
        FeedSource("https://www.ifanr.com/feed", "爱范儿"),
        FeedSource("https://www.leiphone.com/feed/", "雷峰网"),
        FeedSource("https://www.tmtpost.com/rss", "钛媒体"),
        FeedSource("https://cn.technode.com/feed/", "动点科技"),
    )

}
