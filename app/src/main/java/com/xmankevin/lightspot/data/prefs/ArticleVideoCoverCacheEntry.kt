package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.Serializable

import kotlinx.serialization.SerialName

/**
 * 单篇文章的视频封面元数据侧车。
 * 像素：Coil `video_cover_v1_*` + [ImageCacheRepository] 稳定键
 * [com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys.repositoryUrl]
 *（与正文图同一套 7 天 / 收藏清理）。
 * 仅当至少有一个视频块成功解析封面时才落盘对应 JSON。
 */
@Serializable
data class ArticleVideoCoverCacheEntry(
    val link: String,
    val covers: List<VideoCoverCachedItem>,
    val savedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class VideoCoverCachedItem(
    val blockKey: String,
    val videoUrl: String,
    val coverUrl: String,
)

/** 配置导入/导出：收藏文章视频封面侧车（纯加法字段，旧包缺失时为 null）。 */
@Serializable
data class ExportedVideoCoverCacheEntry(
    @SerialName("link") val link: String,
    @SerialName("covers") val covers: List<ExportedVideoCoverCachedItem> = emptyList(),
    @SerialName("saved_at") val savedAt: Long = 0L,
) {
    fun toEntry(): ArticleVideoCoverCacheEntry = ArticleVideoCoverCacheEntry(
        link = link,
        covers = covers.map { it.toItem() },
        savedAt = savedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
    )

    companion object {
        fun from(entry: ArticleVideoCoverCacheEntry): ExportedVideoCoverCacheEntry = ExportedVideoCoverCacheEntry(
            link = entry.link,
            covers = entry.covers.map { ExportedVideoCoverCachedItem.from(it) },
            savedAt = entry.savedAt,
        )
    }
}

@Serializable
data class ExportedVideoCoverCachedItem(
    @SerialName("block_key") val blockKey: String,
    @SerialName("video_url") val videoUrl: String,
    @SerialName("cover_url") val coverUrl: String,
) {
    fun toItem(): VideoCoverCachedItem = VideoCoverCachedItem(
        blockKey = blockKey,
        videoUrl = videoUrl,
        coverUrl = coverUrl,
    )

    companion object {
        fun from(item: VideoCoverCachedItem): ExportedVideoCoverCachedItem = ExportedVideoCoverCachedItem(
            blockKey = item.blockKey,
            videoUrl = item.videoUrl,
            coverUrl = item.coverUrl,
        )
    }
}
