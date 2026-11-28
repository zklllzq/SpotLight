package com.xmankevin.lightspot.util.video

import com.xmankevin.lightspot.util.video.VideoUrlParser
import java.util.regex.Pattern

/**
 * 纯数据层工具：输入任意视频 URL（可为直链 / 站内页 / 嵌入 URL），输出分发用 [VideoSource]。
 *
 * 与历史 [com.xmankevin.lightspot.util.video.VideoUrlParser] 的区别：
 * - `VideoUrlParser`：为旧版"按钮打开浏览器"而生，只给 siteName + coverUrl 提示；
 * - `VideoSourceResolver`：为内嵌播放而生，给出**分发类型 + 结构化 ID**（bvid/videoId/cid 等），
 *   供后续的 ExoPlayer/WebView/CoverFetcher 消费。
 *
 * 约束：无 I/O、无上下文依赖、线程安全、纯函数。
 */
object VideoSourceResolver {

    // ---- 直链 ----
    private val DIRECT_STREAM_EXT = Pattern.compile("(?i)\\.(mp4|webm|m3u8|mpd)([?#]|$)")

    // ---- YouTube ----
    //   youtube.com/watch?v=ID
    //   youtu.be/ID
    //   youtube.com/embed/ID
    //   youtube.com/shorts/ID
    //   m.youtube.com/...
    //   music.youtube.com/watch?v=ID
    private val YOUTUBE_WATCH = Pattern.compile(
        "(?i)https?://(?:www\\.|m\\.|music\\.)?youtube\\.com/(?:watch\\?[^#]*?v=|embed/|shorts/|live/)([A-Za-z0-9_-]{6,20})"
    )
    private val YOUTUBE_SHORT = Pattern.compile(
        "(?i)https?://youtu\\.be/([A-Za-z0-9_-]{6,20})"
    )

    // ---- Vimeo ----
    //   vimeo.com/123456
    //   player.vimeo.com/video/123456
    //   vimeo.com/channels/xxx/123456
    //   vimeo.com/groups/xxx/videos/123456
    private val VIMEO_PLAYER = Pattern.compile(
        "(?i)https?://player\\.vimeo\\.com/video/(\\d+)"
    )
    private val VIMEO_PAGE = Pattern.compile(
        "(?i)https?://(?:www\\.)?vimeo\\.com/(?:channels/[^/]+/|groups/[^/]+/videos/)?(\\d+)"
    )

    // ---- Bilibili ----
    //   bilibili.com/video/BV...  (BV 号大小写敏感，通常 12 位字母+数字)
    //   bilibili.com/video/av12345  (老 AV 号)
    //   player.bilibili.com/player.html?bvid=...&aid=...&cid=...
    //   b23.tv/xxx  (短链，不做解析 → 当 Unsupported，由 fetcher 若需可扩展展开)
    private val BILIBILI_VIDEO = Pattern.compile(
        "(?i)https?://(?:www\\.|m\\.)?bilibili\\.com/video/(BV[A-Za-z0-9]+|av\\d+)"
    )
    private val BILIBILI_PLAYER = Pattern.compile(
        "(?i)https?://player\\.bilibili\\.com/player\\.html"
    )

    // ---- Tencent Video ----
    //   v.qq.com/x/page/{vid}.html
    //   v.qq.com/x/cover/{cid}/{vid}.html
    //   v.qq.com/x/cover/{cid}.html
    //   v.qq.com/txp/iframe/player.html?vid=...&cid=...
    //   m.v.qq.com/...?...vid=...&cid=...
    private val TENCENT_HOST = Pattern.compile(
        "(?i)https?://(?:v|m)\\.qq\\.com/"
    )
    private val TENCENT_PAGE = Pattern.compile(
        "(?i)https?://(?:v|m)\\.qq\\.com/(?:x/)?page/([A-Za-z0-9]+)\\.html"
    )
    private val TENCENT_COVER_WITH_VIDEO = Pattern.compile(
        "(?i)https?://(?:v|m)\\.qq\\.com/(?:x/)?cover/([^/?#]+)/([A-Za-z0-9]+)\\.html"
    )
    private val TENCENT_COVER_ONLY = Pattern.compile(
        "(?i)https?://(?:v|m)\\.qq\\.com/(?:x/)?cover/([^/?#]+)\\.html"
    )

    // ---- Youku ----
    private val YOUKU_EMBED = Pattern.compile(
        "(?i)https?://player\\.youku\\.com/embed/([A-Za-z0-9=+/\\-_]+)"
    )
    private val YOUKU_PAGE = Pattern.compile(
        "(?i)https?://(?:v\\.)?youku\\.com/v_show/id_([A-Za-z0-9=+/\\-_]+)\\.html"
    )

    // ---- iQiyi ----
    private val IQIYI_EMBED = Pattern.compile(
        "(?i)https?://(?:open\\.)?iqiyi\\.com/.+[?&]vid=([A-Za-z0-9_=\\-]+)"
    )
    private val IQIYI_PAGE = Pattern.compile(
        "(?i)https?://(?:www\\.)?iqiyi\\.com/(?:v_|w_)\\w*?([A-Za-z0-9_=\\-]{8,})\\.html"
    )

    // ---- diantv（钛媒体视频）----
    //   diantv.tmtpost.com 域名下的 player 页 URL（含 vid 等），直链 mp4 已被 [DIRECT_STREAM_EXT] 优先命中
    private val DIANTV_HOST = Pattern.compile("(?i)https?://(?:www\\.)?diantv\\.tmtpost\\.com/")
    //   www.tmtpost.com/get_post_video/{id}.html 也是钛媒体视频 player 页，enrich 时请求抽 diantv 直链
    private val TMTPOST_GET_POST_VIDEO = Pattern.compile("(?i)https?://(?:www\\.)?tmtpost\\.com/get_post_video/\\d+\\.html")

    /**
     * 从任意 URL 解析出 [VideoSource]。
     *
     * @param url  来源 URL（允许前后空白、允许 http/https）
     * @param providerHint  可选 provider 标签（HTML 解析时写入 `VideoBlock.provider`），
     *                      仅作为低优先级 tiebreaker（例如 URL 已是 iframe 但未命中正则时回退用）。
     */
    fun resolve(url: String, providerHint: String? = null): VideoSource {
        val raw = url.trim()
        if (raw.isBlank()) return VideoSource.Unsupported(url, VideoSource.Unsupported.Reason.Malformed)

        // 1) 直链（优先级最高 — 直链一定是可播媒体，不会被 provider 标签误导）
        detectDirectContainer(raw)?.let { container ->
            return VideoSource.DirectStream(
                url = raw,
                container = container,
                mimeHint = containerToMime(container)
            )
        }

        // 2) YouTube
        extractYoutubeId(raw)?.let { vid ->
            return VideoSource.YoutubeEmbed(videoId = vid, originalUrl = raw)
        }

        // 3) Vimeo
        extractVimeoId(raw)?.let { vid ->
            return VideoSource.VimeoEmbed(videoId = vid, originalUrl = raw)
        }

        // 4) Bilibili
        extractBilibili(raw)?.let { return it }

        // 5) 腾讯视频
        extractTencentVideo(raw)?.let { return it }

        // 6) 优酷
        extractYouku(raw)?.let { return it }

        // 7) 爱奇艺
        extractIqiyi(raw)?.let { return it }

        // 7.5) diantv（钛媒体视频）：player 页 URL → DiantvEmbed，VideoPlayerActivity 内 WebView 全屏加载播放
        extractDiantv(raw)?.let { return it }

        // 8) 通用 iframe（player.xxx.com / *.com/embed/*）
        if (looksLikeIframeEmbed(raw)) {
            return VideoSource.GenericIframe(embedUrl = raw, originalUrl = raw)
        }

        // 8.5) 已识别的专用视频页（与 [VideoUrlParser.isLikelyVideoUrl] 同源，如 weibo.com/tv）：
        // 走通用 WebView，不当未知平台。动态页（weibo.com/{uid}/{mid}）不在此列。
        if (VideoUrlParser.isLikelyVideoUrl(raw)) {
            return VideoSource.GenericIframe(embedUrl = raw, originalUrl = raw)
        }

        // 9) providerHint 兜底（仅当 URL 完全未命中任何正则时用）
        when (providerHint?.lowercase()) {
            "youtube" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
            "vimeo" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
            "bilibili", "b站" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
            "qq", "tencent", "腾讯视频" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
            "youku", "优酷" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
            "iqiyi", "爱奇艺" -> return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.Malformed)
        }

        // 10) cleartext 单独标识
        if (raw.startsWith("http://", ignoreCase = true)) {
            return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.CleartextBlocked)
        }

        return VideoSource.Unsupported(raw, VideoSource.Unsupported.Reason.UnknownProvider)
    }

    // ---- helpers ----

    private fun detectDirectContainer(url: String): VideoSource.DirectStream.Container? {
        val m = DIRECT_STREAM_EXT.matcher(url)
        if (!m.find()) return null
        return when (m.group(1)?.lowercase()) {
            "mp4" -> VideoSource.DirectStream.Container.Mp4
            "webm" -> VideoSource.DirectStream.Container.Webm
            "m3u8" -> VideoSource.DirectStream.Container.Hls
            "mpd" -> VideoSource.DirectStream.Container.Dash
            else -> VideoSource.DirectStream.Container.Unknown
        }
    }

    private fun containerToMime(c: VideoSource.DirectStream.Container): String? = when (c) {
        VideoSource.DirectStream.Container.Mp4 -> "video/mp4"
        VideoSource.DirectStream.Container.Webm -> "video/webm"
        VideoSource.DirectStream.Container.Hls -> "application/x-mpegURL"
        VideoSource.DirectStream.Container.Dash -> "application/dash+xml"
        VideoSource.DirectStream.Container.Unknown -> null
    }

    private fun extractYoutubeId(url: String): String? {
        YOUTUBE_WATCH.matcher(url).let { if (it.find()) return it.group(1) }
        YOUTUBE_SHORT.matcher(url).let { if (it.find()) return it.group(1) }
        return null
    }

    private fun extractVimeoId(url: String): String? {
        VIMEO_PLAYER.matcher(url).let { if (it.find()) return it.group(1) }
        VIMEO_PAGE.matcher(url).let { if (it.find()) return it.group(1) }
        return null
    }

    private fun extractBilibili(url: String): VideoSource.BilibiliEmbed? {
        BILIBILI_VIDEO.matcher(url).let { m ->
            if (m.find()) {
                val token = m.group(1) ?: return@let
                return if (token.startsWith("BV", ignoreCase = false)) {
                    VideoSource.BilibiliEmbed(bvid = token, aid = null, cid = null, originalUrl = url)
                } else {
                    VideoSource.BilibiliEmbed(
                        bvid = null,
                        aid = token.removePrefix("av").removePrefix("AV"),
                        cid = null,
                        originalUrl = url
                    )
                }
            }
        }
        if (BILIBILI_PLAYER.matcher(url).find()) {
            val query = parseQueryString(url) ?: return null
            val bvid = query["bvid"]?.takeIf { it.isNotBlank() }
            val aid = query["aid"]?.takeIf { it.isNotBlank() }
            val cid = query["cid"]?.takeIf { it.isNotBlank() }
            if (bvid == null && aid == null && cid == null) return null
            return VideoSource.BilibiliEmbed(bvid = bvid, aid = aid, cid = cid, originalUrl = url)
        }
        return null
    }

    private fun extractTencentVideo(url: String): VideoSource.TencentVideoEmbed? {
        if (!TENCENT_HOST.matcher(url).find()) return null
        val query = parseQueryString(url).orEmpty()
        val queryVid = query["vid"]?.takeIf { it.isNotBlank() }
        val queryCid = query["cid"]?.takeIf { it.isNotBlank() }
        if (queryVid != null || queryCid != null) {
            return VideoSource.TencentVideoEmbed(
                videoId = queryVid,
                coverId = queryCid,
                originalUrl = url,
            )
        }
        TENCENT_COVER_WITH_VIDEO.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.TencentVideoEmbed(
                    videoId = m.group(2)?.takeIf { it.isNotBlank() },
                    coverId = m.group(1)?.takeIf { it.isNotBlank() },
                    originalUrl = url,
                )
            }
        }
        TENCENT_PAGE.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.TencentVideoEmbed(
                    videoId = m.group(1)?.takeIf { it.isNotBlank() },
                    coverId = null,
                    originalUrl = url,
                )
            }
        }
        TENCENT_COVER_ONLY.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.TencentVideoEmbed(
                    videoId = null,
                    coverId = m.group(1)?.takeIf { it.isNotBlank() },
                    originalUrl = url,
                )
            }
        }
        return null
    }

    private fun extractYouku(url: String): VideoSource.YoukuEmbed? {
        YOUKU_EMBED.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.YoukuEmbed(videoId = m.group(1)?.takeIf { it.isNotBlank() }, originalUrl = url)
            }
        }
        YOUKU_PAGE.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.YoukuEmbed(videoId = m.group(1)?.takeIf { it.isNotBlank() }, originalUrl = url)
            }
        }
        if (url.lowercase().contains("youku.com")) {
            return VideoSource.YoukuEmbed(videoId = null, originalUrl = url)
        }
        return null
    }

    private fun extractIqiyi(url: String): VideoSource.IqiyiEmbed? {
        val query = parseQueryString(url).orEmpty()
        query["vid"]?.takeIf { it.isNotBlank() }?.let { vid ->
            return VideoSource.IqiyiEmbed(videoId = vid, originalUrl = url)
        }
        IQIYI_EMBED.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.IqiyiEmbed(videoId = m.group(1)?.takeIf { it.isNotBlank() }, originalUrl = url)
            }
        }
        IQIYI_PAGE.matcher(url).let { m ->
            if (m.find()) {
                return VideoSource.IqiyiEmbed(videoId = m.group(1)?.takeIf { it.isNotBlank() }, originalUrl = url)
            }
        }
        if (url.lowercase().contains("iqiyi.com")) {
            return VideoSource.IqiyiEmbed(videoId = null, originalUrl = url)
        }
        return null
    }

    /**
     * diantv.tmtpost.com 域名 player 页：直链 mp4 已被 [detectDirectContainer] 优先命中，
     * 此处仅处理 player 页 URL（含 vid 等），返回 [VideoSource.DiantvEmbed] 供播放前 enrich。
     */
    private fun extractDiantv(url: String): VideoSource.DiantvEmbed? {
        if (DIANTV_HOST.matcher(url).find() || TMTPOST_GET_POST_VIDEO.matcher(url).find()) {
            return VideoSource.DiantvEmbed(playerUrl = url, originalUrl = url)
        }
        return null
    }

    /**
     * 纯 JVM query string 解析（不依赖 `android.net.Uri`，便于单元测试）。
     * 取 url 中首个 `?` 与首个 `#` 之间的部分做 `&` 切分，支持标准百分号解码。
     * 同名键取**最后**出现值（贴近 Android `Uri.getQueryParameter` 行为）。
     */
    private fun parseQueryString(url: String): Map<String, String>? {
        val q = url.substringAfter('?', missingDelimiterValue = "").substringBefore('#')
        if (q.isEmpty()) return null
        val result = linkedMapOf<String, String>()
        q.split('&').forEach { segment ->
            if (segment.isEmpty()) return@forEach
            val eq = segment.indexOf('=')
            val rawKey: String
            val rawValue: String
            if (eq < 0) {
                rawKey = segment
                rawValue = ""
            } else {
                rawKey = segment.substring(0, eq)
                rawValue = segment.substring(eq + 1)
            }
            val key = runCatching { java.net.URLDecoder.decode(rawKey, "UTF-8") }.getOrElse { rawKey }
            val value = runCatching { java.net.URLDecoder.decode(rawValue, "UTF-8") }.getOrElse { rawValue }
            result[key] = value
        }
        return result
    }

    /**
     * 判定是否像"通用 iframe 嵌入 URL"：
     *   - host 以 `player.` 开头（常见嵌入子域）
     *   - 或 path 段落含 `/embed/` / `/v/` （dailymotion / streamable / etc.）
     */
    private fun looksLikeIframeEmbed(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return lower.contains("://player.") ||
            lower.contains("/embed/") ||
            lower.contains("/player.html") ||
            lower.contains("/v/")
    }
}
