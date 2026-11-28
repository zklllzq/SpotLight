package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.media.ArticleMediaUrlPolicy

/** 正文远程图片 URL 工具（含 `<img src="*.svg">` 外部 SVG）。 */
object ArticleImageUrls {
    fun pathExtension(url: String): String? {
        val path = url
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('/')
            .lowercase()
        val dot = path.lastIndexOf('.')
        if (dot <= 0 || dot == path.length - 1) return null
        return path.substring(dot + 1)
    }

    /** 是否为 http(s) 且路径扩展名为 `.svg` 的远程 SVG（对应 ImageBlock + Coil 管线）。 */
    fun isRemoteSvgUrl(url: String): Boolean {
        val u = url.trim()
        if (u.isEmpty()) return false
        if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) {
            return false
        }
        return pathExtension(u) == "svg"
    }

    /** 路径扩展名为 `.gif`（用于正文/全屏 UI 分流；Coil 仍按文件头识别）。 */
    fun isLikelyGifUrl(url: String): Boolean = pathExtension(url.trim()) == "gif"

    /** HEIC/HEIF 扩展名启发式（Sidecar P1 预检）。 */
    fun isLikelyHeicUrl(url: String): Boolean {
        return when (pathExtension(url.trim())?.lowercase()) {
            "heic", "heif" -> true
            else -> false
        }
    }

    /** 是否含已知 CDN 降质 query（P0 预检 / 日志）。 */
    fun hasCdnDegradeParams(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("x-bce-process") ||
            u.contains("x-oss-process") ||
            u.contains("imageview2") ||
            u.contains("imagemogr2") ||
            IFANR_BANG_SUFFIX.containsMatchIn(u)
    }

    /** Coil / 持久化前统一 URL 改写。 */
    fun rewriteForFetch(url: String, articleLink: String? = null): String =
        ArticleMediaUrlPolicy.rewrite(url, ArticleMediaUrlPolicy.hostFromArticleLink(articleLink))

    private val IFANR_BANG_SUFFIX =
        Regex("""\.(jpe?g|png|webp|gif|heic|heif)!(\d+)""", RegexOption.IGNORE_CASE)
}
