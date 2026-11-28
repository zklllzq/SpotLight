package com.xmankevin.lightspot.data.media

import java.net.URI

/**
 * 正文图片 URL 洗净策略（RSS P0）：在绝对路径解析后、持久化 blocks / Coil 请求前调用。
 *
 * 未知域名 no-op；预置源（ithome / sspai / leiphone / ifanr / WordPress）移除已知 CDN 降质参数。
 */
object ArticleMediaUrlPolicy {

    private val IFANR_BANG_SUFFIX =
        Regex("""\.(jpe?g|png|webp|gif|heic|heif)!(\d+)(?=$|[?#])""", RegexOption.IGNORE_CASE)

    private val WORDPRESS_SCALED_SUFFIX =
        Regex("""(-\d+x\d+)(?=\.(jpe?g|png|webp|gif)$)""", RegexOption.IGNORE_CASE)

    private val SSPAI_PATH_SCALED =
        Regex("""(-\d+x\d+)(?=\.(jpe?g|png|webp|gif)$)""", RegexOption.IGNORE_CASE)

    private val LEIPHONE_OSS_SUFFIX =
        Regex("""@!(?:thumb|small|medium|large|webp)(?=$|[?#])""", RegexOption.IGNORE_CASE)

    /**
     * @param url 已解析为绝对 URL 的图片地址
     * @param host 文章页 host（可选；用于 WordPress 通用规则门控）
     */
    fun rewrite(url: String, host: String? = null): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return trimmed
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val lower = trimmed.lowercase()
        var out = trimmed
        when {
            isIthomeImage(lower) -> out = rewriteIthome(out)
            isIfanrImage(lower) -> out = rewriteIfanr(out)
            isSspaiImage(lower) -> out = rewriteSspai(out)
            isLeiphoneImage(lower) -> out = rewriteLeiphone(out)
            isWordPressUpload(lower) -> out = rewriteWordPress(out)
        }
        return out
    }

    fun isIthomeImage(urlLower: String): Boolean =
        urlLower.contains("img.ithome.com") || urlLower.contains("ithome.com/newsuploadfiles")

    fun isIfanrImage(urlLower: String): Boolean =
        urlLower.contains("ifanr.com") || urlLower.contains("s3.ifanr.com") ||
            urlLower.contains("images.ifanr.com")

    fun isSspaiImage(urlLower: String): Boolean =
        urlLower.contains("sspai.com") || urlLower.contains("cdn.sspai.com")

    fun isLeiphoneImage(urlLower: String): Boolean =
        urlLower.contains("leiphone.com")

    fun isWordPressUpload(urlLower: String): Boolean =
        urlLower.contains("wp-content/uploads")

    private fun rewriteIthome(url: String): String {
        if (!url.contains("x-bce-process", ignoreCase = true)) return url
        return stripQueryAndFragment(url)
    }

    private fun rewriteIfanr(url: String): String =
        IFANR_BANG_SUFFIX.replace(url) { ".${it.groupValues[1]}" }

    private fun rewriteSspai(url: String): String {
        var out = url
        if (out.contains("imageView2", ignoreCase = true) ||
            out.contains("imageMogr2", ignoreCase = true)
        ) {
            out = stripQueryAndFragment(out)
        }
        if (out.lowercase().contains("cdn.sspai.com")) {
            out = SSPAI_PATH_SCALED.replace(out, "")
        }
        return out
    }

    private fun rewriteLeiphone(url: String): String {
        var out = url
        if (out.contains("x-oss-process", ignoreCase = true)) {
            out = stripQueryAndFragment(out)
        }
        out = LEIPHONE_OSS_SUFFIX.replace(out, "")
        return out
    }

    private fun rewriteWordPress(url: String): String {
        var out = url
        if (out.contains("resize=", ignoreCase = true) || out.contains("fit=", ignoreCase = true)) {
            out = stripQueryAndFragment(out)
        }
        if (isWordPressUpload(out.lowercase())) {
            out = WORDPRESS_SCALED_SUFFIX.replace(out, "")
        }
        return out
    }

    private fun stripQueryAndFragment(url: String): String {
        val noFragment = url.substringBefore('#')
        return noFragment.substringBefore('?')
    }

    /** 从文章 link 提取 host，供 [rewrite] 使用。 */
    fun hostFromArticleLink(articleLink: String?): String? {
        if (articleLink.isNullOrBlank()) return null
        return runCatching { URI(articleLink.trim()).host }.getOrNull()
    }
}
