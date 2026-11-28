package com.xmankevin.lightspot.util.video

/**
 * 视频源分发类型。由 [VideoSourceResolver] 从文章正文 `VideoBlock.url` 解析得到，
 * 下游（Inline 播放器 / Fullscreen Activity / Cover 渲染）依据类型走不同渲染链路。
 *
 * 设计决策：
 * - `DirectStream`：走 ExoPlayer/Media3；可在列表内 Inline 播放
 * - `*Embed`：走 WebView + Activity（YouTube/Vimeo/B 站），Inline 代价过高，直接弹到全屏
 * - `Unsupported`：回退为"跳外部浏览器 + 提示"，保底体验
 */
sealed class VideoSource {

    data class DirectStream(
        val url: String,
        val container: Container,
        val mimeHint: String? = null
    ) : VideoSource() {
        enum class Container { Mp4, Webm, Hls, Dash, Unknown }
    }

    data class YoutubeEmbed(
        val videoId: String,
        val originalUrl: String
    ) : VideoSource()

    data class VimeoEmbed(
        val videoId: String,
        val originalUrl: String
    ) : VideoSource()

    /**
     * B 站嵌入描述。三字段至少有一个为非空；
     * - 从 `bilibili.com/video/{bv}` 形式只得到 [bvid]
     * - 从 `player.bilibili.com/player.html?bvid=&aid=&cid=` 可一并拿到 [aid]、[cid]
     */
    data class BilibiliEmbed(
        val bvid: String?,
        val aid: String?,
        val cid: String?,
        val originalUrl: String
    ) : VideoSource() {
        init {
            require(!bvid.isNullOrBlank() || !aid.isNullOrBlank() || !cid.isNullOrBlank()) {
                "BilibiliEmbed 必须至少提供 bvid / aid / cid 之一"
            }
        }
    }

    /**
     * 腾讯视频嵌入描述。
     * - [videoId] 对应腾讯 vid，可直接用于 iframe 播放和 vpic_cover 封面。
     * - [coverId] 对应合集/剧集页 cid；只有 cid 时仍可作为页面兜底，但无法离线拼接精确封面。
     */
    data class TencentVideoEmbed(
        val videoId: String?,
        val coverId: String?,
        val originalUrl: String
    ) : VideoSource() {
        init {
            require(!videoId.isNullOrBlank() || !coverId.isNullOrBlank()) {
                "TencentVideoEmbed 必须至少提供 videoId / coverId 之一"
            }
        }
    }

    /** 优酷嵌入：至少提供 [videoId] 或可用的 [originalUrl]。 */
    data class YoukuEmbed(
        val videoId: String?,
        val originalUrl: String
    ) : VideoSource() {
        init {
            require(!videoId.isNullOrBlank() || originalUrl.isNotBlank()) {
                "YoukuEmbed 必须提供 videoId 或 originalUrl"
            }
        }
    }

    /** 爱奇艺嵌入：至少提供 [videoId] 或可用的 [originalUrl]。 */
    data class IqiyiEmbed(
        val videoId: String?,
        val originalUrl: String
    ) : VideoSource() {
        init {
            require(!videoId.isNullOrBlank() || originalUrl.isNotBlank()) {
                "IqiyiEmbed 必须提供 videoId 或 originalUrl"
            }
        }
    }

    /** 通用 iframe embed：已是 `player.xxx/embed/xxx` 形式但未命中具体 provider。 */
    data class GenericIframe(
        val embedUrl: String,
        val originalUrl: String
    ) : VideoSource()

    /**
     * 钛媒体 diantv.tmtpost.com 视频嵌入。
     * - [playerUrl]：player 页 URL（含 vid 等），用于请求 HTML 解析真实直链
     * - [directUrl]：enrich 后的真实 `.mp4?token=` 直链；未 enrich 时为 null
     * - [originalUrl]：文章正文原始 URL
     */
    data class DiantvEmbed(
        val playerUrl: String,
        val directUrl: String? = null,
        val originalUrl: String
    ) : VideoSource() {
        init {
            require(playerUrl.isNotBlank()) { "DiantvEmbed 必须提供 playerUrl" }
        }
    }

    data class Unsupported(
        val url: String,
        val reason: Reason
    ) : VideoSource() {
        enum class Reason {
            /** `usesCleartextTraffic=false` 下的明文 http 链接，且 https 替换后仍不可用。 */
            CleartextBlocked,
            Malformed,
            UnknownProvider,
            YoutubeRegionBlock
        }
    }
}
