package com.xmankevin.lightspot.data.cache

import android.content.Context
import com.xmankevin.lightspot.data.image.ImageCacheMime
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 视频封面像素落盘：Coil `video_cover_v1_*` → [ImageCacheRepository] 稳定键
 * [ArticleVideoCoverCacheKeys.repositoryUrl]。
 *
 * 与正文图同一套 Repository / 7 天 prune / 收藏保留；不把 mp4 URL 当图键。
 */
object VideoCoverDiskPersist {
    private val rt get() = ArticleContentAutoCacheGraph.require()


    fun resolveDataUriSync(articleLink: String, blockKey: String): String? {
        if (articleLink.isBlank() || blockKey.isBlank()) return null
        val repoUrl = ArticleVideoCoverCacheKeys.repositoryUrl(articleLink, blockKey)
        val b64 = rt.imageCacheRepository.getSync(repoUrl) ?: return null
        return ImageCacheMime.dataUriFromBase64(b64)
    }

    fun schedulePersistFromCoil(
        context: Context,
        articleLink: String,
        blockKey: String,
        coverUrl: String,
    ) {
        if (articleLink.isBlank() || blockKey.isBlank() || coverUrl.isBlank()) return
        val appCtx = context.applicationContext
        val repoUrl = ArticleVideoCoverCacheKeys.repositoryUrl(articleLink, blockKey)
        val coilKey = ArticleVideoCoverCacheKeys.diskKey(articleLink, blockKey, coverUrl)
        rt.appScope.launch(Dispatchers.IO) {
            persistFromCoilDisk(appCtx, repoUrl, coilKey)
        }
    }

    suspend fun persistFromCoilDisk(
        context: Context,
        repositoryUrl: String,
        coilDiskKey: String,
    ): Boolean = withContext(Dispatchers.IO) {
        rt.imageCacheCoordinator.persistFromCoilDisk(
            context.applicationContext,
            repositoryUrl,
            coilDiskKey,
        )
    }

    /** 清理指定文章视频封面的 Repository 像素（reload / prune 前调用）。 */
    suspend fun deleteRepositoryEntries(
        articleLink: String,
        blockKeys: Collection<String>,
    ) = withContext(Dispatchers.IO) {
        if (articleLink.isBlank() || blockKeys.isEmpty()) return@withContext
        val urls = blockKeys.map { ArticleVideoCoverCacheKeys.repositoryUrl(articleLink, it) }.toSet()
        rt.imageCacheCoordinator.deleteUrls(urls)
    }
}
