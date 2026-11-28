package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

internal object ConfigExportImages {
    suspend fun downloadAndStageExportImage(stagingDir: File, url: String): Boolean {
        val temp = downloadUrlToTempFile(imageHttpClient, url) ?: return false
        return try {
            stageExportImageFromBinaryFile(stagingDir, url, temp)
            true
        } catch (_: Exception) {
            false
        } finally {
            temp.delete()
        }
    }

    suspend fun downloadAndCacheToImageStore(
        url: String,
        imageCacheDataStore: ImageCacheDataStore,
    ): Boolean {
        val temp = downloadUrlToTempFile(imageHttpClient, url) ?: return false
        return try {
            imageCacheDataStore.setFromBinaryFile(url, temp)
            true
        } catch (_: Exception) {
            false
        } finally {
            temp.delete()
        }
    }

    /** 拉取文章页 HTML 并解析 og:image，用于无封面收藏的回填。 */
    suspend fun fetchOgImageUrl(articleUrl: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(articleUrl).build()
            val html = imageHttpClient.newCall(request).execute().body.string()
            val doc = org.jsoup.Jsoup.parse(html, articleUrl)
            val ogImage = doc.selectFirst("meta[property=og:image]")?.attr("abs:content")
                ?: doc.selectFirst("meta[name=og:image]")?.attr("abs:content")
            ogImage?.takeIf { it.startsWith("http", ignoreCase = true) }
        } catch (_: Exception) { null }
    }

    /**
     * 为收藏项回填封面：有封面 URL 但 ImageCacheDataStore 未命中则联网下载并落盘；
     * 无封面 URL 则尝试从文章页 og:image 拉取，更新缓存并落盘。导入后或启动后调用。
     */
    suspend fun backfillCoverImagesForFavorites(
        feedRepository: FeedRepository,
        imageCacheDataStore: ImageCacheDataStore,
        favoritesDataStore: FavoritesDataStore
    ) = withContext(Dispatchers.IO) {
        val links = favoritesDataStore.getFavoriteLinks()
        if (links.isEmpty()) return@withContext
        val cached = feedRepository.getCachedOnly()
        val byLink = cached.associateBy { it.link }
        for (link in links) {
            kotlinx.coroutines.yield()
            val item = byLink[link] ?: continue
            val urlsToFill = mutableListOf<String>()
            item.imageUrl?.takeIf { it.isNotBlank() }?.let { urlsToFill.add(it) }
            item.imageUrls.filter { it.isNotBlank() }.forEach { urlsToFill.add(it) }
            if (urlsToFill.isEmpty()) {
                val ogUrl = fetchOgImageUrl(item.link)
                if (ogUrl != null) {
                    urlsToFill.add(ogUrl)
                    val updated = item.copy(imageUrl = ogUrl, imageUrls = listOf(ogUrl))
                    feedRepository.mergeFeedItemsToCache(listOf(updated))
                }
            }
            for (url in urlsToFill.distinct().filter { it.startsWith("http", ignoreCase = true) }) {
                if (!imageCacheDataStore.exists(url)) {
                    downloadAndCacheToImageStore(url, imageCacheDataStore)
                }
            }
        }
    }

    /** 成功且本地存在文件的收藏播客音频数量，用于导出进度 total。 */
    fun countExportablePodcastAudioFiles(context: Context, list: List<PodcastEntry>?): Int {
        if (list.isNullOrEmpty()) return 0
        var n = 0
        for (p in list) {
            val path = p.audioFilePath ?: continue
            if (p.status != PodcastStatus.SUCCESS) continue
            val f = File(context.filesDir, path)
            if (f.isFile && f.length() > 0L) n++
        }
        return n
    }

    /** 可导出播客本地音频总字节，用于大包前台保活判定。 */
    fun sumExportablePodcastAudioBytes(context: Context, list: List<PodcastEntry>?): Long {
        if (list.isNullOrEmpty()) return 0L
        var sum = 0L
        for (p in list) {
            val path = p.audioFilePath ?: continue
            if (p.status != PodcastStatus.SUCCESS) continue
            val f = File(context.filesDir, path)
            if (f.isFile && f.length() > 0L) sum += f.length()
        }
        return sum
    }

    /**
     * 播客音频 ≥3MB、图片 URL ≥30 或收藏 ≥80 时启用导出前台 Service（与导入大包策略对齐）。
     */
    fun shouldUseForegroundGuardForExport(context: Context, config: ExportedConfig): Boolean {
        if (
            sumExportablePodcastAudioBytes(context, config.favoritePodcasts) >=
            com.xmankevin.lightspot.service.ConfigExportForegroundService.LARGE_EXPORT_MIN_BYTES
        ) {
            return true
        }
        if (allImageUrlsFromConfig(config).size >= 30) return true
        if (config.favoriteLinks.size >= 80) return true
        return false
    }

    /** 收藏文章涉及的图片 URL，供导出时写入 image_cache_data。 */
    fun allImageUrlsFromConfig(config: ExportedConfig): List<String> {
        val fromFavorites = collectFavoriteImageUrls(config.favoriteArticles.orEmpty())
        val fromNi = collectFavoriteImageUrlsFromFeedItems(config.notInterestedFeedSnapshots.orEmpty().values.toList())
        return (fromFavorites + fromNi).distinct()
    }

}
