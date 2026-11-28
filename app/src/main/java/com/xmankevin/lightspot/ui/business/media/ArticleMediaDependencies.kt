package com.xmankevin.lightspot.ui.business.media

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
/** Activity 提供 [LocalArticleMedia] 的 AppContainer 装配；ui/article 不得直读 AppContainer。 */
object ArticleMediaDependencies : ArticleMediaFacade {
    override fun existsSync(url: String): Boolean =
        AppContainer.imageCacheRepository.existsSync(url)

    override suspend fun warmArticleImageCoilFromRepository(context: Context, url: String): Boolean =
        AppContainer.imageCacheCoordinator.warmArticleImageCoilFromRepository(context, url)

    override fun isHdrCapable(): Boolean =
        AppContainer.hdrCapabilitiesRepository.isHdrCapable()

    override fun peekArticleMediaSidecarEntry(
        articleLink: String,
        imageUrl: String,
    ): ArticleMediaSidecarStore.Entry? =
        AppContainer.feedRepository.peekArticleMediaSidecarEntry(articleLink, imageUrl)

    override fun getSync(url: String): String? =
        AppContainer.imageCacheRepository.getSync(url)

    override suspend fun get(url: String): String? =
        AppContainer.imageCacheRepository.get(url)

    override fun svgMarkupSidecarStore(): SvgMarkupSidecarStore =
        AppContainer.feedRepository.svgMarkupSidecarStore()

    override fun svgRasterCache(): SvgRasterCache =
        AppContainer.feedRepository.svgRasterCache()

    override fun ithomeEventRepository(): IthomeEventRepository =
        AppContainer.ithomeEventRepository

    override suspend fun getVideoCoverUrlForBlock(link: String, blockKey: String): String? =
        AppContainer.feedRepository.getVideoCoverUrlForBlock(link, blockKey)

    override suspend fun upsertArticleVideoCoverItem(link: String, item: VideoCoverCachedItem) {
        AppContainer.feedRepository.upsertArticleVideoCoverItem(link, item)
    }

    override fun resolveNetworkModelSync(url: String): Any? =
        AppContainer.imageCacheCoordinator.resolveNetworkModelSync(url)

    override suspend fun persistFromCoilDisk(context: Context, url: String, diskKey: String) {
        AppContainer.imageCacheCoordinator.persistFromCoilDisk(context, url, diskKey)
    }

    override suspend fun articleDisplayCopySidecar(link: String) =
        AppContainer.feedRepository.getArticleDisplayCopySidecarEntry(link)

    override suspend fun saveArticleDisplayCopy(
        link: String,
        displayJson: String,
        rawFingerprint: String,
    ) {
        AppContainer.feedRepository.saveArticleDisplayCopyBlockJson(link, displayJson, rawFingerprint)
    }
}
