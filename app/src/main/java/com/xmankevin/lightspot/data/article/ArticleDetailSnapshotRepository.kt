package com.xmankevin.lightspot.data.article

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.concurrent.sortedByLastModifiedSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 文章详情快照：按 link SHA-256 单文件存储，写入采用临时文件 + rename 原子落盘。
 * 重建受 [ArticleDetailSnapshotRebuildDeps.isUiPerformanceProtected] 门控，由 [scheduleRebuild] 异步触发。
 */
class ArticleDetailSnapshotRepository(
    private val context: Context,
    private val json: Json,
    private val deps: ArticleDetailSnapshotRebuildDeps,
    private val appScope: CoroutineScope,
) {
    companion object {
        private const val TAG = "ArticleDetailSnapshot"
        private const val MAX_TRANSLATION_BODY_CHARS = 48_000
        private const val MAX_PREVIEW_SCRIPT_CHARS = 800
        /** 快照目录文件数上限（与 [com.xmankevin.lightspot.data.prefs.ArticleBlockCacheFileStore] 同量级，略低）。 */
        const val MAX_SNAPSHOT_FILES = 1200

        private const val UI_PROTECTED_RETRY_DELAY_MS = 500L
        private const val MAX_UI_PROTECTED_RETRIES = 12
    }

    private val baseDir: File = File(context.filesDir, "article_detail_snapshots").apply { mkdirs() }

    @Serializable
    private data class StoredEnvelope(
        val link: String,
        val snapshot: ArticleDetailSnapshot,
    )

    private fun fileNameForLink(link: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(link.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "$hex.json"
    }

    private fun fileFor(link: String): File = File(baseDir, fileNameForLink(link))

    suspend fun read(link: String): ArticleDetailSnapshot? = withContext(Dispatchers.IO) {
        val f = fileFor(link)
        if (!f.exists()) return@withContext null
        val text = runCatching { f.readText() }.getOrElse { ex ->
            Log.w(TAG, "read: failed to read file name=${f.name} msg=${ex.message}")
            runCatching { f.delete() }
            return@withContext null
        }
        val env = try {
            json.decodeFromString(StoredEnvelope.serializer(), text)
        } catch (e: SerializationException) {
            Log.w(TAG, "read: corrupt json, deleting link=$link", e)
            runCatching { f.delete() }
            return@withContext null
        } catch (e: Exception) {
            Log.w(TAG, "read: parse error, deleting link=$link", e)
            runCatching { f.delete() }
            return@withContext null
        }
        if (env.link != link) {
            Log.w(TAG, "read: link mismatch file=${f.name} expected=$link got=${env.link}")
            runCatching { f.delete() }
            return@withContext null
        }
        val s = env.snapshot
        val readable = runCatching {
            s.snapshotVersion >= 1 && ArticleBlockCachePolicy.isReadable(s.blockVersion, s.blockJson)
        }.getOrElse { e ->
            Log.w(TAG, "read: invalid snapshot payload, deleting link=$link", e)
            runCatching { f.delete() }
            return@withContext null
        }
        if (!readable) {
            Log.d(TAG, "read: reject stale snapshot link=$link snapVer=${s.snapshotVersion} blockVer=${s.blockVersion}")
            return@withContext null
        }
        s
    }

    /** 首页可见区预热：仅触发磁盘读与解析，不做 HTML normalize。 */
    suspend fun warmRead(link: String) {
        read(link)
    }

    /**
     * 即时删除指定 link 的快照文件（供 [FeedRepository.pruneOldCache] 列表裁剪后联动清孤儿）。
     * @return 实际删除的文件数。
     */
    suspend fun deleteForLinks(links: Collection<String>): Int = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext 0
        var deleted = 0
        for (link in links) {
            val f = fileFor(link)
            if (f.exists() && runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        deleted
    }

    /**
     * 快照目录边界裁剪：删除超龄（非收藏）与超量（按 mtime 最旧、非收藏）快照，外加清理残留的临时写文件。
     * 收藏 link 的快照始终保留。由冷启动 [com.xmankevin.lightspot.util.cleanup.CacheCleaner] 调用。
     * @return 实际删除的文件数。
     */
    suspend fun prune(
        favoriteLinks: Set<String>,
        maxEntries: Int = MAX_SNAPSHOT_FILES,
        maxAgeDays: Int = 7,
    ): Int = withContext(Dispatchers.IO) {
        val dir = baseDir
        if (!dir.exists() || !dir.isDirectory) return@withContext 0
        val all = dir.listFiles().orEmpty()
        if (all.isEmpty()) return@withContext 0
        val cutoff = System.currentTimeMillis() - maxAgeDays.coerceAtLeast(1) * 24L * 60 * 60 * 1000
        var deleted = 0
        // 0. 清理残留临时写文件（writeSnapshot rename 失败遗留的 *.tmp.<nanos>）
        all.filter { it.isFile && it.name.contains(".tmp.") && it.lastModified() < cutoff }.forEach { f ->
            if (runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
        val favoriteNames = favoriteLinks.mapTo(HashSet(favoriteLinks.size)) { fileNameForLink(it) }
        val jsonFiles = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".json") }
        // 1. 超龄非收藏删除
        val survivors = ArrayList<File>(jsonFiles.size)
        for (f in jsonFiles) {
            if (f.name in favoriteNames) {
                survivors.add(f)
            } else if (f.lastModified() < cutoff) {
                if (runCatching { f.delete() }.getOrDefault(false)) deleted++
            } else {
                survivors.add(f)
            }
        }
        // 2. 超量：非收藏中按 mtime 最旧淘汰，直到 survivors <= maxEntries
        if (survivors.size > maxEntries) {
            val overflow = survivors.size - maxEntries
            val nonFavOldest = survivors
                .filter { it.name !in favoriteNames }
                .sortedByLastModifiedSnapshot()
                .take(overflow)
            for (f in nonFavOldest) {
                if (runCatching { f.delete() }.getOrDefault(false)) deleted++
            }
        }
        if (deleted > 0) Log.i(TAG, "prune: deleted=$deleted maxEntries=$maxEntries maxAgeDays=$maxAgeDays")
        deleted
    }

    /** v14810 9.5：同 link 在途重建去重，避免重复 schedule 堆积协程。 */
    private val rebuildInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun scheduleRebuild(link: String) {
        if (!rebuildInFlight.add(link)) return
        appScope.launch(Dispatchers.IO) {
            try {
                scheduleRebuildWithRetry(link)
            } finally {
                rebuildInFlight.remove(link)
            }
        }
    }

    /** 批量 scheduleRebuild；各 link 独立重试，不拉网。 */
    fun scheduleRebuildBatch(links: Collection<String>) {
        if (links.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            for (link in links) {
                scheduleRebuildWithRetry(link)
            }
        }
    }

    private suspend fun scheduleRebuildWithRetry(link: String, attempt: Int = 0) {
        if (deps.isUiPerformanceProtected()) {
            if (attempt >= MAX_UI_PROTECTED_RETRIES) {
                Log.d(TAG, "scheduleRebuild: give up after uiProtected retries link=$link")
                return
            }
            Log.d(TAG, "scheduleRebuild: defer (uiPerformanceProtected) link=$link attempt=$attempt")
            delay(UI_PROTECTED_RETRY_DELAY_MS)
            scheduleRebuildWithRetry(link, attempt + 1)
            return
        }
        runCatching { rebuildForLink(link) }
            .onFailure { e -> Log.w(TAG, "rebuildForLink failed link=$link", e) }
    }

    suspend fun writeSnapshot(snapshot: ArticleDetailSnapshot) = withContext(Dispatchers.IO) {
        val trimmed = snapshot.copy(
            translatedBody = snapshot.translatedBody.take(MAX_TRANSLATION_BODY_CHARS),
            podcastScriptPreview = snapshot.podcastScriptPreview.take(MAX_PREVIEW_SCRIPT_CHARS),
            updatedAt = System.currentTimeMillis(),
        )
        val env = StoredEnvelope(link = trimmed.link, snapshot = trimmed)
        val text = json.encodeToString(StoredEnvelope.serializer(), env)
        val finalFile = fileFor(trimmed.link)
        val tmp = File(finalFile.parentFile ?: baseDir, "${finalFile.name}.tmp.${System.nanoTime()}")
        tmp.writeText(text)
        if (!tmp.renameTo(finalFile)) {
            finalFile.writeText(text)
            runCatching { tmp.delete() }
        }
    }

    suspend fun rebuildForLink(link: String, ignoreUiProtection: Boolean = false) {
        if (!ignoreUiProtection && deps.isUiPerformanceProtected()) return
        val block = deps.getArticleBlockCache(link) ?: run {
            runCatching { fileFor(link).delete() }
            return
        }
        if (!ArticleBlockCachePolicy.isReadable(block.blockVersion, block.blockJson)) return
        // B4：按 link 单条回查（复用进程内映射缓存），不再整包解析 feed_items；缺字段时降级快照（title/source 为空）。
        val feedItem: FeedItem? = deps.getFeedItemForLink(link)
        val trans = deps.getTranslationCache(link)
        val showOrig = runCatching { deps.getShowOriginal(link) }.getOrNull()
        val fav = runCatching {
            if (link in deps.getFavoriteLinks()) {
                deps.getFavoriteAutoSummary(link)
            } else {
                null
            }
        }.getOrNull()
        val pod = runCatching { deps.getPodcastByArticleLink(link) }.getOrNull()
        val nativeOn = runCatching { deps.isNativeArticleEnabled() }.getOrDefault(true)
        val snap = ArticleDetailSnapshot(
            link = link,
            title = feedItem?.title.orEmpty(),
            source = feedItem?.source.orEmpty(),
            pubDate = feedItem?.pubDate,
            blockJson = block.blockJson,
            blockVersion = block.blockVersion,
            isFullTextVersion = block.isFullTextVersion,
            translatedTitle = trans?.translatedTitle.orEmpty(),
            translatedBody = trans?.translatedBody.orEmpty(),
            translationGeneratedAt = trans?.generatedAt,
            hasTranslation = trans != null && trans.translatedBody.isNotBlank(),
            showOriginal = showOrig,
            favoriteOneLine = fav?.oneLineSummary.orEmpty(),
            favoriteTags = fav?.tags.orEmpty(),
            podcastStatus = pod?.status?.name,
            podcastScriptPreview = pod?.script?.take(MAX_PREVIEW_SCRIPT_CHARS).orEmpty(),
            nativeArticleEnabled = nativeOn,
            snapshotVersion = ArticleDetailSnapshot.CURRENT_SNAPSHOT_VERSION,
            updatedAt = System.currentTimeMillis(),
        )
        writeSnapshot(snap)
    }

    /**
     * 清理译文分片库后同步去掉快照里的派生译文，避免 openArticle 再读到已删除的正文。
     * @return 实际改写的快照数
     */
    suspend fun clearTranslationFieldsInAllSnapshots(): Int = withContext(Dispatchers.IO) {
        var stripped = 0
        val files = baseDir.listFiles().orEmpty()
        for (f in files) {
            if (!f.isFile || !f.name.endsWith(".json") || f.name.contains(".tmp.")) continue
            val env = runCatching { json.decodeFromString(StoredEnvelope.serializer(), f.readText()) }.getOrNull()
                ?: continue
            val s = env.snapshot
            if (!s.hasTranslation && s.translatedBody.isBlank() && s.translatedTitle.isBlank()) continue
            writeSnapshot(
                s.copy(
                    translatedTitle = "",
                    translatedBody = "",
                    translationGeneratedAt = null,
                    hasTranslation = false,
                ),
            )
            stripped++
        }
        if (stripped > 0) {
            Log.i(TAG, "clearTranslationFieldsInAllSnapshots: stripped=$stripped")
        }
        stripped
    }

    /**
     * 单篇译文被删除后，同步去掉该 link 快照里的派生译文（保留正文块）。
     */
    suspend fun clearTranslationFieldsForLink(link: String): Boolean = withContext(Dispatchers.IO) {
        if (link.isBlank()) return@withContext false
        val existing = read(link) ?: return@withContext false
        if (!existing.hasTranslation && existing.translatedBody.isBlank() && existing.translatedTitle.isBlank()) {
            return@withContext false
        }
        writeSnapshot(
            existing.copy(
                translatedTitle = "",
                translatedBody = "",
                translationGeneratedAt = null,
                hasTranslation = false,
            ),
        )
        Log.i(TAG, "clearTranslationFieldsForLink: stripped link=$link")
        true
    }
}
