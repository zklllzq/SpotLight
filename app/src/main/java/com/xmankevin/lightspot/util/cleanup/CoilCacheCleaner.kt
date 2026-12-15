package com.xmankevin.lightspot.util.cleanup
import android.content.Context
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.source.FeedCachePrunePolicy
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.data.image.ImageNoRefererRetryPolicy

/**
 * 清理超过指定天数的非收藏文章的封面图和富媒体文件缓存。
 * 不清理 RSS 源 logo 图（source_logos 目录）。
 *
 * 架构（D 方案，1.4.7.04+）：正向逐文章删除。
 * - 遍历 cached feed，按 [FeedCachePrunePolicy]（与列表 age-prune 同一判定）+ 收藏状态判定每篇该删/该留
 * - 该删的：算单篇所有图 key（cover + 正文 + video cover）→ 精确 evict Coil + delete Repository
 * - 该留的：跳过（含 pubDate 解析失败、仍留在列表的条目）
 * - 不构建全量 keep-set，不遍历磁盘目录做 hash 匹配；内存峰值 = 单篇 key 数
 */
object CoilCacheCleaner {
    private const val DEFAULT_MAX_AGE_DAYS = 7

    private fun isHttpUrl(url: String): Boolean {
        val u = url.trim()
        return u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)
    }

    private fun appendHttpImageUrl(out: MutableSet<String>, url: String) {
        if (!isHttpUrl(url)) return
        out.add(url.trim())
    }

    private fun collectHttpUrlsFromSpans(spans: List<SpanSegment>, out: MutableSet<String>) {
        for (span in spans) {
            when (span) {
                is SpanSegment.InlineImageSpan -> appendHttpImageUrl(out, span.url)
                else -> Unit
            }
        }
    }

    private fun walkListItemsForHttpUrls(items: List<ListItem>, out: MutableSet<String>) {
        for (item in items) {
            collectHttpUrlsFromSpans(item.spans, out)
            item.children?.let { walkListItemsForHttpUrls(it, out) }
        }
    }

    private fun walkBlocksForHttpUrls(
        blocks: List<ArticleBlock>,
        out: MutableSet<String>,
    ) {
        blocks.forEach { block ->
            when (block) {
                is ArticleBlock.ImageBlock -> appendHttpImageUrl(out, block.url)
                is ArticleBlock.HeadingBlock -> collectHttpUrlsFromSpans(block.spans, out)
                is ArticleBlock.ParagraphBlock -> collectHttpUrlsFromSpans(block.spans, out)
                is ArticleBlock.QuoteBlock -> {
                    collectHttpUrlsFromSpans(block.spans, out)
                    if (block.children.isNotEmpty()) {
                        walkBlocksForHttpUrls(block.children, out)
                    }
                }
                is ArticleBlock.ListBlock -> walkListItemsForHttpUrls(block.items, out)
                is ArticleBlock.DefinitionListBlock -> {
                    for (item in block.items) {
                        collectHttpUrlsFromSpans(item.term, out)
                        for (def in item.definitions) collectHttpUrlsFromSpans(def, out)
                    }
                }
                is ArticleBlock.TableBlock -> {
                    block.caption?.let { collectHttpUrlsFromSpans(it, out) }
                    for (row in block.rows) {
                        for (cell in row.cells) collectHttpUrlsFromSpans(cell.spans, out)
                    }
                }
                is ArticleBlock.CollapsibleBlock -> walkBlocksForHttpUrls(block.children, out)
                is ArticleBlock.AuthorCardBlock -> block.avatarUrl?.let { appendHttpImageUrl(out, it) }
                else -> Unit
            }
        }
    }

    private fun appendHttpImageCacheKeys(out: MutableCollection<String>, url: String) {
        if (!isHttpUrl(url)) return
        out.addAll(ArticleImageCacheKeys.coilKeysForHttpImageUrl(url))
    }

    private fun collectUrlsFromSpans(spans: List<SpanSegment>, out: LinkedHashSet<String>) {
        for (span in spans) {
            when (span) {
                is SpanSegment.InlineImageSpan -> appendHttpImageCacheKeys(out, span.url)
                else -> Unit
            }
        }
    }

    private fun walkListItems(items: List<ListItem>, out: LinkedHashSet<String>) {
        for (item in items) {
            collectUrlsFromSpans(item.spans, out)
            item.children?.let { walkListItems(it, out) }
        }
    }

    private fun walkBlocksForImageKeys(
        link: String,
        blocks: List<ArticleBlock>,
        feedRepository: FeedRepository,
        out: LinkedHashSet<String>,
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is ArticleBlock.ImageBlock -> appendHttpImageCacheKeys(out, block.url)
                is ArticleBlock.HeadingBlock -> collectUrlsFromSpans(block.spans, out)
                is ArticleBlock.ParagraphBlock -> collectUrlsFromSpans(block.spans, out)
                is ArticleBlock.QuoteBlock -> {
                    collectUrlsFromSpans(block.spans, out)
                    if (block.children.isNotEmpty()) {
                        walkBlocksForImageKeys(link, block.children, feedRepository, out)
                    }
                }
                is ArticleBlock.ListBlock -> walkListItems(block.items, out)
                is ArticleBlock.DefinitionListBlock -> {
                    for (item in block.items) {
                        collectUrlsFromSpans(item.term, out)
                        for (def in item.definitions) collectUrlsFromSpans(def, out)
                    }
                }
                is ArticleBlock.TableBlock -> {
                    block.caption?.let { collectUrlsFromSpans(it, out) }
                    for (row in block.rows) {
                        for (cell in row.cells) collectUrlsFromSpans(cell.spans, out)
                    }
                }
                is ArticleBlock.CollapsibleBlock -> walkBlocksForImageKeys(link, block.children, feedRepository, out)
                is ArticleBlock.SvgBlock -> {
                    val raster = feedRepository.svgRasterCache()
                    out.add(raster.cacheKey(link, index, 1080))
                    out.add(raster.cacheKey(link, index, 2048))
                    out.add(raster.cacheKey(link, index, 4096))
                }
                is ArticleBlock.AuthorCardBlock -> block.avatarUrl?.let { appendHttpImageCacheKeys(out, it) }
                else -> Unit
            }
        }
    }

    /** 读取单篇文章正文 block（失败/无缓存返回空）。 */
    private suspend fun loadBlocksForArticle(
        feedRepository: FeedRepository,
        link: String,
    ): List<ArticleBlock> = runCatching {
        feedRepository.getArticleBlockCache(link)?.blockJson
    }.getOrNull()?.let { json ->
        runCatching { ArticleBlockJson.fromJson(json) }.getOrNull().orEmpty()
    }.orEmpty()

    /**
     * 收集单篇文章 reload 前应驱逐的 Coil 键（须在正文块侧缓存 purge 前调用）。
     */
    internal fun collectCoilCacheKeysForArticle(
        item: FeedItem,
        blocks: List<ArticleBlock>?,
        feedRepository: FeedRepository,
    ): Set<String> {
        val keys = LinkedHashSet<String>()
        item.imageUrl?.takeIf { isHttpUrl(it) }?.let { url ->
            keys.add(FeedCoverImageCacheKeys.forHttpCoverUrl(url))
        }
        item.imageUrls.forEach { url ->
            if (isHttpUrl(url)) {
                keys.add("media_${item.link}_$url")
                appendHttpImageCacheKeys(keys, url)
            }
        }
        blocks?.let { walkBlocksForImageKeys(item.link, it, feedRepository, keys) }
        return keys
    }

    /** 异步收集含视频封面缓存键；须在协程中调用。 */
    internal suspend fun collectCoilCacheKeysForArticleWithVideoCovers(
        item: FeedItem,
        blocks: List<ArticleBlock>?,
        feedRepository: FeedRepository,
    ): Set<String> {
        val keys = collectCoilCacheKeysForArticle(item, blocks, feedRepository).toMutableSet()
        runCatching {
            feedRepository.getArticleVideoCoverCache(item.link)?.covers?.forEach { cover ->
                ArticleVideoCoverCacheKeys.keysToKeep(item.link, cover.blockKey, cover.coverUrl)
                    .forEach { keys.add(it) }
            }
        }
        return keys
    }

    /** 收集单篇文章关联的所有 http URL（cover + imageUrls + 正文图 + video cover），用于 Repository 删除。 */
    internal suspend fun collectHttpUrlsForArticle(
        item: FeedItem,
        blocks: List<ArticleBlock>?,
        feedRepository: FeedRepository,
    ): Set<String> {
        val urls = LinkedHashSet<String>()
        item.imageUrl?.takeIf { isHttpUrl(it) }?.let { urls.add(it.trim()) }
        item.imageUrls.forEach { url -> if (isHttpUrl(url)) urls.add(url.trim()) }
        blocks?.let { walkBlocksForHttpUrls(it, urls) }
        runCatching {
            feedRepository.getArticleVideoCoverCache(item.link)?.covers?.forEach { cover ->
                cover.coverUrl.takeIf { isHttpUrl(it) }?.let { urls.add(it.trim()) }
                // 稳定像素键（DirectStream 抽帧落盘）
                urls.add(ArticleVideoCoverCacheKeys.repositoryUrl(item.link, cover.blockKey))
            }
        }
        return urls
    }

    /**
     * 在删侧车 / 移出 feed 之前，按 link 驱逐 Coil 视频封面键 + 删除 Repository 像素。
     * 供 [CacheCleaner] 在 [FeedRepository.pruneOldCache] **之前**调用，避免 sidecar 先删导致无法反查键。
     */
    suspend fun evictAllCachesForArticleLinks(
        context: Context,
        links: Set<String>,
        feedRepository: FeedRepository,
        deleteRepositoryUrls: suspend (Set<String>) -> Unit = { urls ->
            com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph.require()
                .imageCacheCoordinator.deleteUrls(urls)
        },
    ) = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext
        for (link in links) {
            if (link.isBlank()) continue
            val stub = FeedItem(
                title = "",
                link = link,
                description = "",
                pubDate = "",
                imageUrl = null,
                source = "",
            )
            val blocks = loadBlocksForArticle(feedRepository, link)
            val coilKeys = collectCoilCacheKeysForArticleWithVideoCovers(stub, blocks, feedRepository)
            val httpUrls = collectHttpUrlsForArticle(stub, blocks, feedRepository)
            evictCoilCachesForKeys(context, coilKeys)
            deleteRepositoryUrls(httpUrls)
        }
    }

    /** 按 cache key 驱逐 Coil 内存/磁盘缓存（文章 reload / prune 等场景）。 */
    suspend fun evictCoilCachesForKeys(context: Context, keys: Collection<String>) = withContext(Dispatchers.IO) {
        if (keys.isEmpty()) return@withContext
        val loader = SingletonImageLoader.get(context)
        val memoryCache = loader.memoryCache
        val diskCache = loader.diskCache
        // 不带 Referer 重试的像素记在变体键上，删原键必须连变体一起删，否则下次直接读到旧像素。
        for (key in keys.flatMapTo(LinkedHashSet()) { ImageNoRefererRetryPolicy.keyWithRetryVariant(it) }) {
            memoryCache?.remove(MemoryCache.Key(key))
            diskCache?.remove(key)
        }
    }

    /**
     * 正向逐文章清理：遍历 cached feed，对超龄非收藏文章精确驱逐其 Coil 缓存并删除 Repository 文件。
     * 收藏条目与 [maxAgeDays] 内的近期条目跳过（保留）。
     *
     * @param context Application context
     * @param feedRepository FeedRepository 实例，用于获取文章列表和解析日期
     * @param favoriteLinks 收藏的文章链接集合
     * @param maxAgeDays 保留最近多少天内的缓存，默认 7 天
     * @param deleteRepositoryUrls Repository 正向删除回调（单测可注入）；默认走 ImageCacheCoordinator
     */
    suspend fun cleanOldImageCache(
        context: Context,
        feedRepository: FeedRepository,
        favoriteLinks: Set<String>,
        maxAgeDays: Int = DEFAULT_MAX_AGE_DAYS,
        deleteRepositoryUrls: suspend (Set<String>) -> Unit = { urls ->
            com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph.require()
                .imageCacheCoordinator.deleteUrls(urls)
        },
    ) = withContext(Dispatchers.IO) {
        try {
            val cachedItems = feedRepository.getCachedOnly()
            if (cachedItems.isEmpty()) return@withContext
            val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
            for (item in cachedItems) {
                // 必须与 feed 列表 age-prune 同一判定：条目还在列表里，就不得清封面/正文图/视频封面。
                // 旧逻辑把 pubDate 解析失败（<=0）当成该删，覆盖安装强制裁剪后会出现
                // 「列表还在、图却重新联网」（Ars Technica 等源）。
                val shouldPrune = FeedCachePrunePolicy.shouldRemoveForAgePrune(
                    item = item,
                    retainLinks = favoriteLinks,
                    cutoffMs = cutoff,
                    parsePubDate = feedRepository::parsePubDate,
                )
                if (!shouldPrune) continue

                val blocks = loadBlocksForArticle(feedRepository, item.link)
                val coilKeys = collectCoilCacheKeysForArticleWithVideoCovers(item, blocks, feedRepository)
                val httpUrls = collectHttpUrlsForArticle(item, blocks, feedRepository)
                evictCoilCachesForKeys(context, coilKeys)
                deleteRepositoryUrls(httpUrls)
            }
        } catch (_: Exception) {
            // 忽略清理失败，避免影响应用启动
        }
    }
}
