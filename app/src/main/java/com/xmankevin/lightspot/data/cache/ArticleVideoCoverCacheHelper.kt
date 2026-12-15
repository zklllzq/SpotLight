package com.xmankevin.lightspot.data.cache

import android.content.Context
import android.util.Log
import java.io.File
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import com.xmankevin.lightspot.data.article.buildArticleBlockStableKeys
import com.xmankevin.lightspot.data.image.ImageNoRefererRetryPolicy
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.prefs.ArticleVideoCoverCacheEntry
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.util.video.VideoProviderCoverFetcher
import com.xmankevin.lightspot.util.video.VideoSource
import com.xmankevin.lightspot.util.video.VideoSourceResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 视频封面预取与 per-link JSON 侧车写入；像素写入 Coil + ImageCacheRepository
 *（稳定键 [ArticleVideoCoverCacheKeys.repositoryUrl]），策略与正文图一致（收藏永久 / 未收藏随 prune 7 天清理）。
 */
object ArticleVideoCoverCacheHelper {
    private const val TAG = "VideoCoverCache"

    suspend fun prefetchAndPersist(
        context: Context,
        loader: ImageLoader,
        repo: FeedRepository,
        link: String,
        blocks: List<ArticleBlock>,
        referer: String?,
    ) = withContext(Dispatchers.IO) {
        val videoBlocks = blocks.mapIndexedNotNull { index, block ->
            if (block is ArticleBlock.VideoBlock) index to block else null
        }
        if (videoBlocks.isEmpty()) return@withContext

        val blockKeys = buildArticleBlockStableKeys(blocks)
        val items = mutableListOf<VideoCoverCachedItem>()
        for ((index, block) in videoBlocks) {
            val blockKey = blockKeys.getOrNull(index) ?: continue
            val videoSource = VideoSourceResolver.resolve(block.url, providerHint = block.provider)
            val coverUrl = resolveCoverUrl(block, videoSource) ?: continue
            prefetchCoverImage(loader, context, link, blockKey, coverUrl, referer)
            items += VideoCoverCachedItem(
                blockKey = blockKey,
                videoUrl = block.url,
                coverUrl = coverUrl,
            )
        }
        if (items.isEmpty()) {
            repo.deleteArticleVideoCoverCache(link)
        } else {
            repo.saveArticleVideoCoverCache(
                link,
                ArticleVideoCoverCacheEntry(link = link, covers = items),
            )
        }
    }

    private suspend fun resolveCoverUrl(
        block: ArticleBlock.VideoBlock,
        videoSource: VideoSource,
    ): String? {
        val immediate = block.poster?.takeIf { it.isNotBlank() }
            ?: VideoProviderCoverFetcher.immediateGuessCoverUrl(videoSource)
            ?: directFrameFallback(videoSource)
        val fetched = runCatching {
            VideoProviderCoverFetcher.fetchCoverUrl(videoSource, posterHint = block.poster)
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return fetched ?: immediate?.takeIf { it.isNotBlank() }
    }

    private fun directFrameFallback(videoSource: VideoSource): String? =
        (videoSource as? VideoSource.DirectStream)
            ?.takeIf {
                it.container == VideoSource.DirectStream.Container.Mp4 ||
                    it.container == VideoSource.DirectStream.Container.Webm ||
                    it.container == VideoSource.DirectStream.Container.Unknown
            }
            ?.url

    private suspend fun prefetchCoverImage(
        loader: ImageLoader,
        context: Context,
        articleLink: String,
        blockKey: String,
        coverUrl: String,
        referer: String?,
    ) {
        val diskKey = ArticleVideoCoverCacheKeys.diskKey(articleLink, blockKey, coverUrl)
        val builder = ImageRequest.Builder(context)
            .data(coverUrl)
            .memoryCacheKey(diskKey)
            .diskCacheKey(diskKey)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
        val req = if (referer != null && coverUrl.startsWith("http", ignoreCase = true)) {
            builder.httpHeaders(
                NetworkHeaders.Builder()
                    .set("Referer", referer)
                    .set(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 LightSpot/1.0",
                    )
                    .build(),
            ).build()
        } else {
            builder.build()
        }
        runCatching { loader.execute(req) }
            .onSuccess {
                val repoUrl = ArticleVideoCoverCacheKeys.repositoryUrl(articleLink, blockKey)
                VideoCoverDiskPersist.persistFromCoilDisk(context, repoUrl, diskKey)
            }
            .onFailure { e -> Log.d(TAG, "prefetch fail block=$blockKey ${e.message}") }
    }

    /** 配置导入：将已解码的封面像素文件写入 Coil（含 `_noref` 重试键变体）。 */
    suspend fun importCoverImageFromFile(
        context: Context,
        diskKey: String,
        imageFile: File,
    ) = withContext(Dispatchers.IO) {
        if (diskKey.isBlank() || !imageFile.isFile || imageFile.length() <= 0L) return@withContext
        val loader = ImageLoader(context)
        ImageNoRefererRetryPolicy.keyWithRetryVariant(diskKey).forEach { key ->
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(imageFile)
                    .memoryCacheKey(key)
                    .diskCacheKey(key)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.execute(req)
            }.onFailure { e ->
                Log.d(TAG, "import cover fail key=${key.take(48)} ${e.message}")
            }
        }
    }
}
