package com.xmankevin.lightspot.util.video

/**
 * B 站嵌入式播放器 URL 构造。
 *
 * 与 YouTube 不同：B 站 [player.bilibili.com/player.html] 在 Mobile UA 下会 JS 跳转到
 * [mbplayer.html]，且 iframe 场景会校验 [document.referrer] 白名单。
 * 全屏 [VideoPlayerActivity] 使用 directUrl + Referer + 桌面 UA；文章内嵌仍走 iframe + pageBaseUrl。
 */
object BilibiliEmbedHelper {

    private const val PLAYER_BASE = "https://player.bilibili.com/player.html"

    /**
     * 桌面 Chrome UA：避免 player.html 在 Mobile UA 下跳转 mbplayer，
     * mbplayer 在 Android WebView 内常拿不到 playurl（壳子在、时长 00:00）。
     */
    const val EMBED_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    fun buildPlayerPageUrl(source: VideoSource.BilibiliEmbed): String =
        "$PLAYER_BASE?${buildPlayerQuery(source)}"

    fun buildPlayerQuery(source: VideoSource.BilibiliEmbed): String = buildString {
        append("isOutside=true&")
        normalizeBvid(source.bvid)?.let { append("bvid=").append(it).append('&') }
        source.aid?.takeIf { it.isNotBlank() }?.let { append("aid=").append(it).append('&') }
        source.cid?.takeIf { it.isNotBlank() }?.let { append("cid=").append(it).append('&') }
        append("page=1&high_quality=1&autoplay=1&muted=0&danmaku=0")
    }

    /** IT 之家等源站 iframe 常为小写 `bv` 前缀，统一规范为 `BV`。 */
    internal fun normalizeBvid(bvid: String?): String? {
        val raw = bvid?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (raw.length >= 2 && raw.startsWith("bv", ignoreCase = true) && !raw.startsWith("BV")) {
            return "BV" + raw.substring(2)
        }
        return raw
    }
}
