package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.util.video.VideoUrlParser
import com.xmankevin.lightspot.util.video.VideoSource
import com.xmankevin.lightspot.util.video.VideoSourceResolver

/**
 * 「只有一张图的链接」是否升级为 [com.xmankevin.lightspot.data.model.ArticleBlock.VideoBlock]。
 *
 * 严策略（与站点无关）：
 * 1. href 已是已知可播 / 嵌入视频页 → Video
 * 2. 封面不可用，且 href / class / id / rel 带通用 `video` / `player` 词元 → Video
 * 3. 封面不可用且无信号 → Skip（不产出坏图）
 * 4. 其余 → Image
 */
object ArticleLinkedVideoPromotion {

    enum class Decision { Video, Image, Skip }

    fun decide(href: String, posterUrl: String?, hintText: String): Decision {
        val link = href.trim()
        val posterOk = ArticleMediaUrlUsability.isUsableRemotePoster(posterUrl)
        if (link.isNotBlank() && isKnownVideoPage(link)) return Decision.Video
        val playerHint = hasToken(hintText, "player") || hasToken(link, "player")
        val videoHint = hasToken(hintText, "video") || hasToken(link, "video")
        // 播放器外壳（class/href 带 player）：图只是封面，一律升 Video，避免桩图冒充正文图
        if (link.isNotBlank() && playerHint) return Decision.Video
        if (!posterOk && videoHint && link.isNotBlank()) return Decision.Video
        if (!posterOk) return Decision.Skip
        return Decision.Image
    }

    fun isKnownVideoPage(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        if (VideoUrlParser.isVideoUrl(trimmed)) return true
        if (VideoUrlParser.isLikelyVideoUrl(trimmed)) return true
        return VideoSourceResolver.resolve(trimmed) !is VideoSource.Unsupported
    }

    fun hasPlayerOrVideoHint(text: String): Boolean =
        hasToken(text, "player") || hasToken(text, "video")

    private fun hasToken(text: String, token: String): Boolean {
        if (text.isBlank()) return false
        return text.lowercase().split(Regex("[^a-z0-9]+")).any { it == token }
    }

    fun providerHint(url: String): String? {
        val lower = url.lowercase()
        return when {
            lower.contains("youtube") || lower.contains("youtu.be") -> "youtube"
            lower.contains("vimeo") -> "vimeo"
            lower.contains("bilibili") -> "bilibili"
            lower.contains("youku") -> "youku"
            lower.contains("iqiyi") -> "iqiyi"
            lower.contains("qq.com") -> "qq"
            lower.contains("diantv.tmtpost.com") -> "diantv"
            else -> null
        }
    }
}
