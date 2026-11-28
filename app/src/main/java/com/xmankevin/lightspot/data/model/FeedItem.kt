package com.xmankevin.lightspot.data.model

import kotlinx.serialization.Serializable

import kotlinx.serialization.SerialName

@Serializable
data class FeedItem(
    val title: String,
    val link: String,
    val description: String,
    @SerialName("pub_date") val pubDate: String,
    val source: String,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("image_urls") val imageUrls: List<String> = emptyList(),
    /** 原始 HTML 内容，用于内联插图展示 */
    @SerialName("description_html") val descriptionHtml: String? = null,
    /** RSS 订阅源 URL，用于 logo 缓存按 rssId 绑定；固定源为 null */
    @SerialName("source_url") val sourceUrl: String? = null,
    /** LightSpot 首次见到该资讯的收录时间（毫秒）；0 表示旧缓存未填充，回退 pubDate。用于 AI 速览 24h 窗口与排序口径。 */
    @SerialName("first_seen_at") val firstSeenAt: Long = 0L,
)
