package com.xmankevin.lightspot.util.cleanup

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.source.FeedCachePrunePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private val rt: CacheCleanerRuntime get() = CacheCleanerGraph.require()

/**
 * 清理超过指定天数的应用缓存文件和DataStore数据。
 * 在冷启动时调用，避免本地缓存无限增长。
 * 收藏的文章及其关联数据不会被清理。
 */
object CacheCleaner {
    private const val TAG = "CacheCleaner"
    private const val DEFAULT_MAX_AGE_DAYS = FeedCachePrunePolicy.DEFAULT_RETENTION_DAYS

    /** 覆盖安装后冷启动「强制裁剪」的保留天数（A4）：与常规一致，只是不等 800ms 立即跑。 */
    const val FORCED_PRUNE_MAX_AGE_DAYS = DEFAULT_MAX_AGE_DAYS

    /** 子目录名包含以下任一则跳过清理（如 Coil 图片缓存、MNN 推理相关），避免误删封面等 */
    private val EXCLUDE_DIR_NAMES = setOf("image", "image-disk-cache", "image_disk_cache", "source_logos", "mmap", "prefixcache", "mnn_data")

    /**
     * 清理缓存目录中超过 [maxAgeDays] 天的文件，以及DataStore中超过指定天数的数据。
     * 收藏的文章及其关联数据不会被清理。
     * @param context Application context
     * @param maxAgeDays 保留最近多少天内的缓存，默认 7 天
     */
    suspend fun cleanOldCache(context: Context, maxAgeDays: Int = DEFAULT_MAX_AGE_DAYS) =
        withContext(Dispatchers.IO) {
            // 清理文件缓存
            val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
            listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
                cleanDirectory(dir, cutoff)
            }
            
            // 清理 DataStore 缓存（须先完成运行时装配）
            try {
                val favoriteLinks = rt.favoritesDataStore.getFavoriteLinks()

                // 稍后阅读：超龄条目从列表移除；非收藏条目联动清理 feed/正文块/详情快照
                val readLaterRemoved = rt.readLaterDataStore.pruneOlderThan(
                    maxAgeDays = maxAgeDays,
                    entryAgeMs = ReadLaterDataStore::entryRetentionAgeMs,
                )
                val readLaterCachePurgeLinks = readLaterRemoved - favoriteLinks
                if (readLaterCachePurgeLinks.isNotEmpty()) {
                    // 先 evict 图/视频封面像素，再删侧车（否则无法反查 video_cover 键）
                    runCatching {
                        CoilCacheCleaner.evictAllCachesForArticleLinks(
                            context = context,
                            links = readLaterCachePurgeLinks,
                            feedRepository = rt.feedRepository,
                        )
                    }
                    rt.feedRepository.purgeReadLaterArticleCaches(readLaterCachePurgeLinks)
                }

                // 7 天 feed prune：先按策略算出即将移除的 link，evict 图片/视频封面，再 pruneOldCache 删侧车
                val cachedForAge = rt.feedRepository.getCachedOnly()
                val cutoffMs = System.currentTimeMillis() - maxAgeDays * 24L * 60 * 60 * 1000
                val ageDoomedLinks = cachedForAge.mapNotNull { item ->
                    if (FeedCachePrunePolicy.shouldRemoveForAgePrune(
                            item,
                            favoriteLinks,
                            cutoffMs,
                            rt.feedRepository::parsePubDate,
                        )
                    ) {
                        item.link
                    } else {
                        null
                    }
                }.toSet()
                if (ageDoomedLinks.isNotEmpty()) {
                    runCatching {
                        CoilCacheCleaner.evictAllCachesForArticleLinks(
                            context = context,
                            links = ageDoomedLinks,
                            feedRepository = rt.feedRepository,
                        )
                    }
                }

                // 清理 7 天前的非收藏文章内容缓存（资讯列表），并同步清理对应预向量化数据与推理历史
                val removedLinks = rt.feedRepository.pruneOldCache(maxAgeDays) + readLaterRemoved +
                    rt.feedRepository.purgeNotInterestedPlaceholderFeedItemsFromCache()
                if (removedLinks.isNotEmpty()) {
                    runCatching { rt.semanticSearchHelper.removeIds(removedLinks) }
                    runCatching { rt.vectorizedLinksDataStore.removeVectorized(removedLinks) }
                    runCatching { rt.inferenceTaskHistoryDataStore.removeRecordsWithArticleLinks(removedLinks) }
                }
                runCatching { rt.inferenceTaskHistoryDataStore.pruneToMaxRecords() }

                // 清理文章摘要与非收藏译文；译文保留天数不超过 5 天（与 maxAgeDays 取小）
                rt.feedRepository.pruneDatastoreArticleSideCaches(favoriteLinks, maxAgeDays)

                // 裁剪 filesDir/article_detail_snapshots：超龄/超量（非收藏）+ 残留临时文件（A3）
                runCatching {
                    rt.articleDetailSnapshotRepository.prune(favoriteLinks, maxAgeDays = maxAgeDays)
                }.onFailure { Log.w(TAG, "prune article_detail_snapshots failed", it) }

                val currentFeedLinks = runCatching { rt.feedRepository.getCachedOnly().mapTo(HashSet()) { it.link } }
                    .onFailure { Log.w(TAG, "read feed links for prune failed", it) }
                    .getOrNull()

                // filesDir/article_pdf：资讯移除时已按链接删过；这里清扫不在收藏、资讯列表、稍后读里的超龄孤儿（搜索等入口打开过的）
                if (currentFeedLinks != null) {
                    runCatching {
                        val pdfKeep = favoriteLinks + currentFeedLinks + rt.readLaterDataStore.getAll().keys
                        ArticlePdfDocumentStore.pruneUnreferenced(context, pdfKeep, cutoffMs)
                    }.onFailure { Log.w(TAG, "prune article_pdf failed", it) }
                }

                // 裁剪 inbox_triage doneLinks：只保留与当前 feed 交集（B3，避免只增不减无界膨胀）
                if (currentFeedLinks != null) {
                    runCatching {
                        rt.inboxTriageDataStore.pruneDoneLinks(currentFeedLinks)
                    }.onFailure { Log.w(TAG, "prune inbox_triage doneLinks failed", it) }
                }

                // AI 速览：超过 maxAgeDays 的非收藏条目清理；收藏链接对应速览永久保留（与 [ArticleInsightDataStore.pruneOldEntries] 一致）
                rt.articleInsightDataStore.pruneOldEntries(favoriteLinks, maxAgeDays)

                // 清理超过 7 天的非收藏播客及音频文件；收藏的播客（含仅播客收藏、无关联已收藏文章）不清理
                rt.podcastDataStore.pruneNonFavoritePodcastsOlderThan(maxAgeDays)

                // 清理ReadLinksDataStore中的已读记录
                rt.readLinksDataStore.pruneOldReads(favoriteLinks)
                
                // 清理FavoriteAutoSummaryDataStore中的摘要缓存
                rt.favoriteAutoSummaryDataStore.pruneEntriesNotInFavoritesOlderThan(favoriteLinks, maxAgeDays, isFavoriteListReady = true)
                
                // 与 feed age-prune 同一判定清图（解析失败的 pubDate 仍留在列表，图也保留）
                // 不清理RSS源logo图（source_logos目录）
                CoilCacheCleaner.cleanOldImageCache(
                    context = context,
                    feedRepository = rt.feedRepository,
                    favoriteLinks = favoriteLinks,
                    maxAgeDays = maxAgeDays
                )

                // Feed 卡展示副本：清掉已不在列表、收藏、稍后读里的（含早先删除漏掉的索引行）
                delay(ColdStartWorkPolicy.remainingDisplayCopyOrphanSweepDelayMs(ColdStartFeedGate.processUptimeMs()))
                val displayCopyKeep = rt.favoritesDataStore.getFavoriteLinks() + rt.readLaterDataStore.getAll().keys
                val orphans = rt.feedRepository.pruneFeedDisplayCopyOrphans(displayCopyKeep)
                Log.i(TAG, "cleanOldCache: display copy orphans rows=${orphans.rows} files=${orphans.files}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 不静默吞异常：记录后继续，避免影响启动（遵循「不偷懒不兜底」规范）
                Log.w(TAG, "cleanOldCache: datastore/filesDir cleanup failed, skipping", e)
            }
        }

    private fun cleanDirectory(dir: File, cutoffMs: Long) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            try {
                if (file.isDirectory) {
                    val skip = EXCLUDE_DIR_NAMES.any { file.name.contains(it, ignoreCase = true) }
                    if (!skip) {
                        cleanDirectory(file, cutoffMs)
                        if (file.list()?.isEmpty() == true) {
                            file.delete()
                        }
                    }
                } else if (file.lastModified() < cutoffMs) {
                    file.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "cleanDirectory: failed on ${file.name}", e)
            }
        }
    }
}
