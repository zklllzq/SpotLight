package com.xmankevin.lightspot.data.article.svg

import android.graphics.Bitmap
import com.caverock.androidsvg.SVGExternalFileResolver

/** androidsvg 渲染 `<image href>` 时拉取外链位图（默认不加载外部资源会显示棋盘格占位）。 */
internal class ArticleSvgExternalImageResolver(
    private val preferredReferer: String?,
) : SVGExternalFileResolver() {
    override fun resolveImage(url: String): Bitmap? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        val absolute = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> return null
        }
        return ArticleSvgImageFetch.fetchBitmap(absolute, preferredReferer)
    }
}
