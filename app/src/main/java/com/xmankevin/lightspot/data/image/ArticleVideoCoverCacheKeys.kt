package com.xmankevin.lightspot.data.image

import java.security.MessageDigest

/** 正文视频封面 Coil 键：按文章 link + 稳定 blockKey + coverUrl 分片，与正文图策略独立。 */
object ArticleVideoCoverCacheKeys {
    private const val NO_REFERER_RETRY_SUFFIX = "_noref"
    private const val DISK_KEY_PREFIX = "video_cover_v1_"
    /** ImageCacheRepository 稳定键：不依赖 coverUrl（避免 DirectStream 用 mp4 URL 当图键）。 */
    private const val REPOSITORY_SCHEME = "lightspot-video-cover://"

    fun diskKey(articleLink: String, blockKey: String, coverUrl: String): String =
        "${DISK_KEY_PREFIX}${sha256(articleLink)}_${blockKey}_${sha256(coverUrl)}"

    fun memoryKey(articleLink: String, blockKey: String, coverUrl: String): String =
        diskKey(articleLink, blockKey, coverUrl)

    /**
     * Repository / 配置导出用的稳定 URL 键。同一文章同一视频块恒定，
     * 换 coverUrl（poster ↔ 抽帧）仍命中同一落盘像素。
     */
    fun repositoryUrl(articleLink: String, blockKey: String): String =
        "$REPOSITORY_SCHEME${sha256(articleLink)}/$blockKey"

    fun isRepositoryUrl(url: String): Boolean =
        url.startsWith(REPOSITORY_SCHEME)

    fun isVideoCoverDiskCacheKey(diskCacheKey: String): Boolean =
        diskCacheKey.startsWith(DISK_KEY_PREFIX)

    /** [CoilCacheCleaner] 保留列表：含 Referer 重试变体。 */
    fun keysToKeep(articleLink: String, blockKey: String, coverUrl: String): List<String> {
        val base = diskKey(articleLink, blockKey, coverUrl)
        return listOf(base, base + NO_REFERER_RETRY_SUFFIX)
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }
}
