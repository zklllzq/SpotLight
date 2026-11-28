package com.xmankevin.lightspot.data.media

import android.content.Context
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph

/**
 * 从 [ArticleMediaSidecarStore] 读取 pairedVideoUrl 并拉取配对 MOV/MP4 原字节（P2）。
 */
object LivePhotoPairedAssetResolver {

    suspend fun resolveVideoBytes(
        context: Context,
        articleLink: String?,
        displayImageUrl: String,
        preferredReferer: String? = articleLink,
    ): ByteArray? {
        if (articleLink.isNullOrBlank() || displayImageUrl.isBlank()) return null
        val pairedUrl = ArticleContentAutoCacheGraph.require().feedRepository
            .peekArticleMediaSidecarEntry(articleLink, displayImageUrl)
            ?.pairedVideoUrl
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return LivePhotoOriginalBytes.load(
            context,
            LivePhotoOriginalBytes.LoadRequest(
                displayUrl = pairedUrl,
                preferredReferer = preferredReferer,
            ),
        )
    }
}
