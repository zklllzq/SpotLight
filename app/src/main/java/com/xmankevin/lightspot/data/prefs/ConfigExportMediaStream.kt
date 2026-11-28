package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import com.xmankevin.lightspot.data.json.stream.encode
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import java.io.Writer
import okhttp3.OkHttpClient

/**
 * 导出时流式写出收藏文章媒体缓存（块缓存 / SVG sidecar / 光栅 / 视频封面），
 * 避免 [collectFavoriteArticleMediaCaches] 一次性把全部 Base64 装入 [ExportedConfig]。
 */
internal suspend fun writeFavoriteMediaCachesToJson(
    feedRepository: FeedRepository,
    favoriteLinks: List<String>,
    jsonWriter: JsonStreamWriteEngine,
    writer: Writer,
    httpClient: OkHttpClient,
) {
    if (favoriteLinks.isEmpty()) return
    val sidecarStore = feedRepository.svgMarkupSidecarStore()
    val rasterCache = feedRepository.svgRasterCache()

    val blockEntries = LinkedHashMap<String, ExportedArticleBlockCacheEntry>()
    val sidecarKeys = LinkedHashSet<String>()
    val rasterKeys = LinkedHashSet<String>()
    val videoCoverEntries = LinkedHashMap<String, ExportedVideoCoverCacheEntry>()
    val videoCoverTasks = mutableListOf<Triple<String, String, String>>()

    favoriteLinks.forEach { link ->
        val entry = feedRepository.getArticleBlockCache(link)
        if (entry != null) {
            blockEntries[link] = ExportedArticleBlockCacheEntry.from(entry)
            val blocks = runCatching { ArticleBlockJson.fromJson(entry.blockJson) }.getOrNull().orEmpty()
            sidecarKeys.addAll(ArticleBlockSidecarPersistence.collectSidecarKeys(blocks))
            blocks.forEachIndexed { index, block ->
                if (block is ArticleBlock.SvgBlock) {
                    listOf(1080, 2048, 4096).forEach { width ->
                        rasterKeys.add(rasterCache.cacheKey(link, index, width))
                    }
                }
            }
        }
        val videoEntry = feedRepository.getArticleVideoCoverCache(link) ?: return@forEach
        if (videoEntry.covers.isEmpty()) return@forEach
        videoCoverEntries[link] = ExportedVideoCoverCacheEntry.from(videoEntry)
        videoEntry.covers.forEach { cover ->
            val diskKey = ArticleVideoCoverCacheKeys.diskKey(link, cover.blockKey, cover.coverUrl)
            videoCoverTasks += Triple(diskKey, cover.coverUrl, link)
        }
    }

    if (blockEntries.isNotEmpty()) {
        jsonWriter.name("favorite_article_block_cache")
        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedArticleBlockCacheEntry>>(), blockEntries)
    }

    val sidecarFiles = sidecarKeys.mapNotNull { key -> sidecarStore.sidecarFile(key)?.let { key to it } }
    if (sidecarFiles.isNotEmpty()) {
        jsonWriter.name("favorite_svg_sidecar_data")
        jsonWriter.beginObject()
        for ((key, file) in sidecarFiles) {
            jsonWriter.name(key)
            writeJsonObjectStringValueFromBinaryFile(jsonWriter, writer, file)
        }
        jsonWriter.endObject()
    }

    val rasterFiles = rasterKeys.mapNotNull { key -> rasterCache.cacheFile(key)?.let { key to it } }
    if (rasterFiles.isNotEmpty()) {
        jsonWriter.name("svg_raster_cache_data")
        jsonWriter.beginObject()
        for ((key, file) in rasterFiles) {
            jsonWriter.name(key)
            writeJsonObjectStringValueFromBinaryFile(jsonWriter, writer, file)
        }
        jsonWriter.endObject()
    }

    if (videoCoverEntries.isNotEmpty()) {
        jsonWriter.name("favorite_video_cover_cache")
        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedVideoCoverCacheEntry>>(), videoCoverEntries)
    }

    val uniqueVideoTasks = videoCoverTasks.distinctBy { it.first }
    if (uniqueVideoTasks.isNotEmpty()) {
        jsonWriter.name("video_cover_image_cache_data")
        jsonWriter.beginObject()
        for ((diskKey, coverUrl, referer) in uniqueVideoTasks) {
            val temp = downloadUrlToTempFile(httpClient, coverUrl, referer) ?: continue
            try {
                jsonWriter.name(diskKey)
                writeJsonObjectStringValueFromBinaryFile(jsonWriter, writer, temp)
            } finally {
                temp.delete()
            }
        }
        jsonWriter.endObject()
    }
}
