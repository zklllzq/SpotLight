package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.data.image.ImageCachePersistPolicy

// ---------------------------------------------------------------------------
// Coil fetch URL（P0：CDN 降质参数洗净，与 normalizer 同源策略）
// ---------------------------------------------------------------------------

internal fun articleImageFetchUrl(
    url: String,
    preferredReferer: String?,
    sidecarFetchUrl: String? = null,
): String =
    sidecarFetchUrl?.takeIf { it.isNotBlank() }
        ?: ArticleImageUrls.rewriteForFetch(url, preferredReferer)

// ---------------------------------------------------------------------------
// Coil 展示 model：正文禁止 Repository data URI
// ---------------------------------------------------------------------------

internal fun resolveArticleImageBlockDataModel(
    url: String,
    @Suppress("UNUSED_PARAMETER") cachedBase64: String? = null,
): String {
    if (!ImageCachePersistPolicy.shouldResolveRepositoryForArticlePreviewDisplay(url)) {
        return url
    }
    return url
}
