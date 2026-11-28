package com.xmankevin.lightspot.ui.business.media

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
/**
 * 正文媒体依赖：Activity 经 [LocalArticleMedia] 提供。
 * 四判定（exists / warm / hdrCapable / sidecar）只走 [ArticleImagePipeline]。
 */
interface ArticleMediaFacade {
    fun existsSync(url: String): Boolean
    suspend fun warmArticleImageCoilFromRepository(context: Context, url: String): Boolean
    fun isHdrCapable(): Boolean
    fun peekArticleMediaSidecarEntry(articleLink: String, imageUrl: String): ArticleMediaSidecarStore.Entry?
    fun getSync(url: String): String?
    suspend fun get(url: String): String?
    fun svgMarkupSidecarStore(): SvgMarkupSidecarStore
    fun svgRasterCache(): SvgRasterCache
    fun ithomeEventRepository(): IthomeEventRepository
    suspend fun getVideoCoverUrlForBlock(link: String, blockKey: String): String?
    suspend fun upsertArticleVideoCoverItem(link: String, item: VideoCoverCachedItem)
    fun resolveNetworkModelSync(url: String): Any? = null
    suspend fun persistFromCoilDisk(context: Context, url: String, diskKey: String) = Unit
    suspend fun articleDisplayCopySidecar(link: String):
        com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore.StoredEntry? = null
    suspend fun saveArticleDisplayCopy(link: String, displayJson: String, rawFingerprint: String) = Unit
}

val LocalArticleMedia = staticCompositionLocalOf<ArticleMediaFacade> {
    error("LocalArticleMedia 必须由 Activity 提供")
}

/** 正文图 exists / warm / hdrCapable / sidecar 的唯一判定入口。nil、空、异常一律安全回落。 */
object ArticleImagePipeline {
    fun exists(media: ArticleMediaFacade, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return runCatching { media.existsSync(url) }.getOrDefault(false)
    }

    suspend fun warmIfCached(
        media: ArticleMediaFacade,
        context: Context,
        url: String?,
    ): Boolean {
        if (!exists(media, url) || url.isNullOrBlank()) return false
        return runCatching { media.warmArticleImageCoilFromRepository(context, url) }
            .getOrDefault(false)
    }

    fun isHdrCapable(media: ArticleMediaFacade): Boolean =
        runCatching { media.isHdrCapable() }.getOrDefault(false)

    fun sidecarEntry(
        media: ArticleMediaFacade,
        articleLink: String?,
        imageUrl: String?,
    ): ArticleMediaSidecarStore.Entry? {
        if (articleLink.isNullOrBlank() || imageUrl.isNullOrBlank()) return null
        return runCatching { media.peekArticleMediaSidecarEntry(articleLink, imageUrl) }.getOrNull()
    }

    fun sidecarFetchUrl(
        media: ArticleMediaFacade,
        articleLink: String?,
        imageUrl: String?,
    ): String? = sidecarEntry(media, articleLink, imageUrl)?.fetchUrl

    fun sidecarPairedVideoUrl(
        media: ArticleMediaFacade,
        articleLink: String?,
        imageUrl: String?,
    ): String? = sidecarEntry(media, articleLink, imageUrl)?.pairedVideoUrl
}
