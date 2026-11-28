package com.xmankevin.lightspot.util.source
/**
 * 各来源的品牌 logo/favicon URL，用于无封面图时的兜底展示。
 */
object SourceLogos {
    private val logoMap = mapOf(
        "IT之家" to "https://www.ithome.com/favicon.ico",
        "Hacker News" to "https://news.ycombinator.com/favicon.ico",
        "Ars Technica" to "https://arstechnica.com/favicon.ico",
        "Cloudflare 博客" to "https://blog.cloudflare.com/favicon.png",
        "少数派" to "https://sspai.com/favicon.ico",
        "科学网博客" to "https://www.sciencenet.cn/favicon.ico",
        "科技日报" to "https://www.stdaily.com/favicon.ico",
        "中国科学院" to "https://www.cas.cn/favicon.ico",
        "36氪" to "https://36kr.com/favicon.ico",
        "爱范儿" to "https://www.ifanr.com/favicon.ico",
        "CnBeta" to "https://www.cnbeta.com/favicon.ico",
        "雷峰网" to "https://www.leiphone.com/favicon.ico",
        "极客公园" to "https://www.geekpark.net/favicon.ico",
        "钛媒体" to "https://www.tmtpost.com/favicon.ico",
        "果壳网" to "https://www.guokr.com/favicon.ico",
        "科学松鼠会" to "https://songshuhui.net/favicon.ico",
        "Engadget 中国版" to "https://cn.engadget.com/favicon.ico",
        "动点科技" to "https://cn.technode.com/favicon.ico",
        "中国航天" to "https://www.spacechina.com/favicon.ico",
    )

    /** 覆盖 RSS 源名大小写/中英文别名，避免 36Kr 等来源在封面缺失时无法命中 logo 兜底。 */
    private val aliasToCanonical = mapOf(
        "36kr" to "36氪",
        "36氪" to "36氪",
    )

    /**
     * 根据来源名称返回品牌 logo URL，若无则返回 null。
     */
    fun getSourceLogoUrl(source: String): String? = getLogoUrl(source)

    private fun getLogoUrl(source: String): String? {
        val raw = source.trim()
        val canonical = aliasToCanonical[raw.lowercase()] ?: raw
        return logoMap[canonical]
    }
}
