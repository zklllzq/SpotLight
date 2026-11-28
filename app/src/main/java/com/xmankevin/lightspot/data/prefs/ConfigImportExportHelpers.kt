package com.xmankevin.lightspot.data.prefs

import android.util.Base64
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionDetail
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.inference.stripExecutionDetailFields
import com.xmankevin.lightspot.data.llm.inference.toExecutionDetail
import com.xmankevin.lightspot.data.llm.inference.withExecutionDetail
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import kotlin.text.Charsets.UTF_8
import okhttp3.OkHttpClient

internal data class FavoriteArticleMediaCacheExport(
    val blockCache: Map<String, ExportedArticleBlockCacheEntry>,
    val sidecarBase64: Map<String, String>,
    val rasterBase64: Map<String, String>,
    val videoCoverCache: Map<String, ExportedVideoCoverCacheEntry>,
    val videoCoverImageBase64: Map<String, String>,
)

internal suspend fun collectFavoriteArticleMediaCaches(
    feedRepository: FeedRepository,
    favoriteLinks: Collection<String>,
    httpClient: OkHttpClient? = null,
): FavoriteArticleMediaCacheExport {
    if (favoriteLinks.isEmpty()) {
        return FavoriteArticleMediaCacheExport(
            blockCache = emptyMap(),
            sidecarBase64 = emptyMap(),
            rasterBase64 = emptyMap(),
            videoCoverCache = emptyMap(),
            videoCoverImageBase64 = emptyMap(),
        )
    }
    val blockCache = LinkedHashMap<String, ExportedArticleBlockCacheEntry>()
    val sidecarKeys = LinkedHashSet<String>()
    val rasterKeys = LinkedHashSet<String>()
    val videoCoverCache = LinkedHashMap<String, ExportedVideoCoverCacheEntry>()
    val videoCoverImageBase64 = LinkedHashMap<String, String>()
    val sidecarStore = feedRepository.svgMarkupSidecarStore()
    val rasterCache = feedRepository.svgRasterCache()
    favoriteLinks.forEach { link ->
        val entry = feedRepository.getArticleBlockCache(link)
        if (entry != null) {
            blockCache[link] = ExportedArticleBlockCacheEntry.from(entry)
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
        videoCoverCache[link] = ExportedVideoCoverCacheEntry.from(videoEntry)
        videoEntry.covers.forEach { cover ->
            val diskKey = ArticleVideoCoverCacheKeys.diskKey(link, cover.blockKey, cover.coverUrl)
            if (videoCoverImageBase64.containsKey(diskKey)) return@forEach
            downloadUrlToBase64(httpClient, cover.coverUrl, referer = link)?.let { b64 ->
                videoCoverImageBase64[diskKey] = b64
            }
        }
    }
    val sidecarBase64 = sidecarStore.exportAll(sidecarKeys).mapValues { (_, markup) ->
        Base64.encodeToString(markup.toByteArray(UTF_8), Base64.NO_WRAP)
    }
    val rasterBase64 = rasterCache.exportAll(rasterKeys).mapValues { (_, bytes) ->
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
    return FavoriteArticleMediaCacheExport(
        blockCache = blockCache,
        sidecarBase64 = sidecarBase64,
        rasterBase64 = rasterBase64,
        videoCoverCache = videoCoverCache,
        videoCoverImageBase64 = videoCoverImageBase64,
    )
}

internal fun downloadUrlToBase64(
    httpClient: OkHttpClient?,
    url: String,
    referer: String? = null,
): String? {
    if (httpClient == null || !url.startsWith("http", ignoreCase = true)) return null
    val temp = downloadUrlToTempFile(httpClient, url, referer) ?: return null
    return try {
        val sb = StringBuilder(temp.length().toInt().coerceAtLeast(16) * 2)
        java.util.Base64.getEncoder().wrap(
            object : java.io.OutputStream() {
                override fun write(b: Int) {
                    sb.append(b.toChar())
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (len > 0) {
                        sb.append(String(b, off, len, java.nio.charset.StandardCharsets.US_ASCII))
                    }
                }
            },
        ).use { encodedOut ->
            temp.inputStream().use { input ->
                input.copyTo(encodedOut, bufferSize = 8192)
            }
        }
        sb.toString().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    } finally {
        temp.delete()
    }
}

/** 配置导入：本地 ∪ 导入搜索历史，keyword 忽略大小写去重，保留较新 timestamp。 */
internal fun mergeSearchHistoryForImport(
    existing: List<SearchHistoryEntry>,
    imported: List<SearchHistoryEntry>,
    nowMs: Long = System.currentTimeMillis(),
    maxAgeDays: Int = Int.MAX_VALUE,
): List<SearchHistoryEntry> {
    val maxAgeMs = maxAgeDays.coerceAtLeast(1).toLong() * 24L * 60 * 60 * 1000L
    val byKey = LinkedHashMap<String, SearchHistoryEntry>()
    fun consider(entry: SearchHistoryEntry) {
        val k = entry.keyword.trim()
        if (k.isBlank()) return
        if (nowMs - entry.timestamp >= maxAgeMs) return
        val key = k.lowercase()
        val prev = byKey[key]
        if (prev == null || entry.timestamp > prev.timestamp) {
            byKey[key] = entry.copy(keyword = k)
        }
    }
    existing.forEach(::consider)
    imported.forEach(::consider)
    return byKey.values.sortedByDescending { it.timestamp }
}

/** 配置导出：保留概况详情字段，剥离执行日志。 */
internal fun List<InferenceTaskRecord>.forConfigExport(): List<InferenceTaskRecord> = map { record ->
    val detail = record.toExecutionDetail()
    if (detail != null) {
        record.stripExecutionDetailFields()
            .withExecutionDetail(detail.copy(executionLogLines = null))
    } else {
        record.copy(executionLogLines = null)
    }
}

/** 配置导入：强制丢弃旧包中的 executionLogLines。 */
internal fun List<InferenceTaskRecord>.sanitizeImportedInferenceHistory(): List<InferenceTaskRecord> =
    forConfigExport()

/** 收藏文章涉及的图片 URL（封面、imageUrls、正文 img）。 */
internal fun collectFavoriteImageUrls(articles: List<ExportedFavoriteArticle>): List<String> {
    val allUrls = mutableSetOf<String>()
    for (art in articles) {
        art.coverImageUrl?.let { allUrls.add(it) }
        art.imageUrls.forEach { allUrls.add(it) }
        art.descriptionHtml?.let { html ->
            collectImageUrlsFromHtml(html, art.link, allUrls)
        }
    }
    return allUrls.filter { it.startsWith("http", ignoreCase = true) }
}

internal fun collectFavoriteImageUrlsFromFeedItems(items: List<FeedItem>): List<String> {
    val allUrls = mutableSetOf<String>()
    for (item in items) {
        item.imageUrl?.takeIf { it.isNotBlank() }?.let { allUrls.add(it) }
        item.imageUrls.filter { it.isNotBlank() }.forEach { allUrls.add(it) }
        item.descriptionHtml?.takeIf { it.isNotBlank() }?.let { html ->
            collectImageUrlsFromHtml(html, item.link, allUrls)
        }
    }
    return allUrls.filter { it.startsWith("http", ignoreCase = true) }
}

/** 流式导入收尾：收藏 + 不感兴趣快照封面 URL 白名单（合并去重）。 */
internal fun buildImageCacheImportAllowedUrls(
    favoriteArticleImageUrls: Set<String>,
    notInterestedFeedImageUrls: Set<String>,
    notInterestedFeedSnapshots: Map<String, FeedItem>,
): Set<String> {
    val fromSnapshots = collectFavoriteImageUrlsFromFeedItems(notInterestedFeedSnapshots.values.toList())
    return (favoriteArticleImageUrls + notInterestedFeedImageUrls + fromSnapshots).toSet()
}

/** 导出不感兴趣列表：从 NI 快照 store 或 feed 缓存收集非占位 [FeedItem]。 */
internal suspend fun buildNotInterestedFeedSnapshotsForExport(
    notInterestedLinks: Set<String>,
    snapshotStore: NotInterestedFeedItemSnapshotStore?,
    feedRepository: FeedRepository,
): Map<String, FeedItem>? {
    if (notInterestedLinks.isEmpty()) return null
    val fromStore = snapshotStore?.getAll().orEmpty()
    val cachedByLink = feedRepository.getCachedOnly().associateBy { it.link }
    val result = mutableMapOf<String, FeedItem>()
    val needRecover = mutableSetOf<String>()
    val picked = notInterestedLinks.mapNotNull { link ->
        fromStore[link]?.takeUnless { NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
            ?.let { link to it }
            ?: cachedByLink[link]?.takeUnless { NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
                ?.let { link to it }
            ?: null.also { needRecover.add(link) }
    }
    // 资讯列表条目不带 RSS 正文 HTML，导出前按 link 补回（快照自带的不动）。
    val fromFeedCache = picked.filter { (link, item) -> fromStore[link] !== item }.map { it.second }
    val hydrated = feedRepository.withDescriptionHtml(fromFeedCache).associateBy { it.link }
    picked.forEach { (link, item) -> result[link] = hydrated[link] ?: item }
    if (needRecover.isNotEmpty()) {
        val recovered = feedRepository.recoverNotInterestedFeedItemsForPreVectorization(
            needRecover,
            allowLinkOnlyFallback = false,
        )
        recovered.forEach { item ->
            if (!NotInterestedFeedItemRecovery.isPlaceholderFeedItem(item)) {
                result[item.link] = item
            }
        }
    }
    return result.takeIf { it.isNotEmpty() }
}

/** 导入后恢复 NI 快照与 feed 缓存；仍缺的链接走 backfill（侧缓存 → link-only）。 */
internal suspend fun applyImportedNotInterestedFeedSnapshots(
    feedRepository: FeedRepository,
    snapshotStore: NotInterestedFeedItemSnapshotStore?,
    notInterestedDataStore: NotInterestedDataStore?,
    importedSnapshots: Map<String, FeedItem>,
) {
    val realImported = importedSnapshots.filterValues { !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
    if (snapshotStore != null && realImported.isNotEmpty()) {
        snapshotStore.saveAll(realImported)
        feedRepository.mergeFeedItemsToCache(realImported.values.toList())
    }
    notInterestedDataStore?.let { ds ->
        val stillMissing = ds.getNotInterestedLinks() - realImported.keys
        if (stillMissing.isNotEmpty()) {
            feedRepository.backfillNotInterestedFeedItemSnapshots(stillMissing)
        }
    }
}

private fun collectImageUrlsFromHtml(html: String, baseUri: String, out: MutableSet<String>) {
    try {
        val doc = org.jsoup.Jsoup.parse(html, baseUri)
        doc.select("img").forEach { el ->
            listOf("src", "data-src", "data-original", "data-lazy-src").forEach { attr ->
                el.attr("abs:$attr").takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
    } catch (_: Exception) {
    }
}