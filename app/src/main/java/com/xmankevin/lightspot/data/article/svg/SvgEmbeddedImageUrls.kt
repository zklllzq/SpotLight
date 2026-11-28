package com.xmankevin.lightspot.data.article.svg
import com.xmankevin.lightspot.data.image.ArticleImageUrls

/** 从 inline / 远程 SVG markup 中提取 `<image href>` 引用的光栅图 URL。 */
object SvgEmbeddedImageUrls {
    private val imageHrefPattern = Regex(
        """<image\b[^>]*\b(?:href|xlink:href)\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )

    private val rasterExt = setOf("jpg", "jpeg", "png", "webp", "gif", "avif")

    fun extractHttpUrls(markup: String): List<String> {
        if (markup.isBlank()) return emptyList()
        return imageHrefPattern.findAll(markup)
            .mapNotNull { match ->
                val raw = match.groupValues.getOrNull(1)?.trim().orEmpty()
                if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                    raw
                } else {
                    null
                }
            }
            .distinct()
            .toList()
    }

    /** 优先返回更像正文插图的光栅 URL（扩展名 / wp-content/uploads）。 */
    fun preferredRasterUrl(markup: String): String? {
        val urls = extractHttpUrls(markup)
        if (urls.isEmpty()) return null
        return urls.firstOrNull { isLikelyArticleRaster(it) }
            ?: urls.firstOrNull { !ArticleImageUrls.isRemoteSvgUrl(it) }
            ?: urls.first()
    }

    fun isLikelyArticleRaster(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("wp-content/uploads")) return true
        val ext = ArticleImageUrls.pathExtension(url)
        return ext != null && ext in rasterExt
    }

    /** 图库箭头、小图标：没有内嵌照片，放大后是白底上的几个方块。 */
    fun isDecorativeMarkup(markup: String): Boolean {
        if (markup.isBlank()) return false
        if (preferredRasterUrl(markup) != null) return false
        val lower = markup.lowercase()
        val cls = Regex("""class\s*=\s*["']([^"']*)["']""").find(lower)?.groupValues?.getOrNull(1).orEmpty()
        val tokens = cls.split(Regex("[\\s_-]+")).filter { it.isNotBlank() }
        if (tokens.any { it == "arrow" || it == "icon" || it == "logo" || it == "chevron" || it == "sprite" || it == "caret" }) {
            return true
        }
        val box = Regex("""viewbox\s*=\s*["']([^"']+)["']""").find(lower)?.groupValues?.getOrNull(1).orEmpty()
        val parts = box.trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
        if (parts.size == 4 && parts[2] <= 64f && parts[3] <= 64f) return true
        return false
    }
}
