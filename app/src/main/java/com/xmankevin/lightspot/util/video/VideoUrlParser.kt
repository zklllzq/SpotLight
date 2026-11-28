package com.xmankevin.lightspot.util.video
import java.util.regex.Pattern

/**
 * 识别正文中的视频链接（B站、YouTube、腾讯、爱奇艺、优酷等），
 * 返回可展示/播放用的 URL 与可选封面。
 */
data class VideoUrlInfo(
    val originalUrl: String,
    val displayUrl: String,
    val coverUrl: String? = null,
    val siteName: String = "视频"
)

object VideoUrlParser {

    private val BILIBILI_PATTERN = Pattern.compile("(?i)https?://(?:www\\.)?bilibili\\.com/video/([^/?&#]+)")
    private val YOUTUBE_PATTERN = Pattern.compile("(?i)https?://(?:www\\.)?(?:youtube\\.com/watch\\?v=|youtu\\.be/)([^&?/\\s]+)")
    private val QQ_PATTERN = Pattern.compile("(?i)https?://v\\.qq\\.com/[^\\s]+")
    private val QQ_PAGE_PATTERN = Pattern.compile("(?i)https?://v\\.qq\\.com/(?:x/)?page/([A-Za-z0-9]+)\\.html")
    private val QQ_COVER_VIDEO_PATTERN = Pattern.compile("(?i)https?://v\\.qq\\.com/(?:x/)?cover/[^/?#]+/([A-Za-z0-9]+)\\.html")
    private val IQIYI_PATTERN = Pattern.compile("(?i)https?://(?:www\\.)?iqiyi\\.com/[^\\s]+")
    private val YOUKU_PATTERN = Pattern.compile("(?i)https?://v\\.youku\\.com/[^\\s]+")

    private val VIDEO_EXT_PATTERN = Pattern.compile("(?i)\\.(mp4|m3u8|webm)([?#]|$)")

    fun isVideoUrl(url: String): Boolean =
        parse(url) != null

    /**
     * 是否为已识别的专用视频页（微博视频页等，不含社交动态页）。
     * [com.xmankevin.lightspot.util.video.VideoSourceResolver] 将其升为通用 WebView 播放。
     */
    fun isLikelyVideoUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        if (u.isBlank()) return false
        return u.contains("video.weibo") || u.contains("weibo.com/tv") ||
            u.contains("h5.video.weibo") || u.contains("m.weibo.cn/s/video")
    }

    /**
     * 是否为可直接用 ExoPlayer 播放的媒体地址（直链），即无需解析网页。
     * 仅直链（如 .mp4/.m3u8/.webm）可在应用内播放；B站/YouTube 等页面链接需在浏览器中打开。
     */
    fun isDirectPlayableUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        return VIDEO_EXT_PATTERN.matcher(trimmed).find()
    }

    /**
     * 若 [url] 为支持的视频页或直链，返回 [VideoUrlInfo]；否则返回 null。
     */
    fun parse(url: String): VideoUrlInfo? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null

        // 直链
        if (VIDEO_EXT_PATTERN.matcher(trimmed).find()) {
            return VideoUrlInfo(originalUrl = trimmed, displayUrl = trimmed, siteName = "视频")
        }

        var matcher = BILIBILI_PATTERN.matcher(trimmed)
        if (matcher.find()) {
            val vid = matcher.group(1) ?: return null
            val cover = "https://archive.biliimg.com/bfs/archive/cover.png"
            return VideoUrlInfo(
                originalUrl = trimmed,
                displayUrl = trimmed,
                coverUrl = cover,
                siteName = "哔哩哔哩"
            )
        }
        matcher = YOUTUBE_PATTERN.matcher(trimmed)
        if (matcher.find()) {
            val vid = matcher.group(1) ?: return null
            val cover = "https://img.youtube.com/vi/$vid/maxresdefault.jpg"
            return VideoUrlInfo(
                originalUrl = trimmed,
                displayUrl = trimmed,
                coverUrl = cover,
                siteName = "YouTube"
            )
        }
        if (QQ_PATTERN.matcher(trimmed).find()) {
            val vid = extractTencentVid(trimmed)
            return VideoUrlInfo(
                originalUrl = trimmed,
                displayUrl = trimmed,
                coverUrl = vid?.let { "https://puui.qpic.cn/vpic_cover/$it/${it}_hz.jpg/1280" },
                siteName = "腾讯视频",
            )
        }
        if (IQIYI_PATTERN.matcher(trimmed).find()) {
            return VideoUrlInfo(originalUrl = trimmed, displayUrl = trimmed, siteName = "爱奇艺")
        }
        if (YOUKU_PATTERN.matcher(trimmed).find()) {
            return VideoUrlInfo(originalUrl = trimmed, displayUrl = trimmed, siteName = "优酷")
        }
        return null
    }

    private fun extractTencentVid(url: String): String? {
        QQ_COVER_VIDEO_PATTERN.matcher(url).let { if (it.find()) return it.group(1) }
        QQ_PAGE_PATTERN.matcher(url).let { if (it.find()) return it.group(1) }
        val query = url.substringAfter('?', missingDelimiterValue = "")
            .substringBefore('#')
            .split('&')
            .firstOrNull { it.startsWith("vid=", ignoreCase = true) }
            ?.substringAfter('=')
        return query?.takeIf { it.isNotBlank() }
    }
}
