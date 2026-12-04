package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy.forListRow
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarStore
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.parser.ArticleContentParser
import com.xmankevin.lightspot.data.source.FeedCachePrunePolicy
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.util.article.ArticleMediaSidecarPersistence
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 资讯列表、简报/摘要/译文及单篇摘要等侧数据。
 * 持久化于应用 [Context.getFilesDir]（默认 `datastore/feed_cache.preferences_pb`），**不是** [Context.getCacheDir]；系统「清除缓存」不会删除本文件。
 * 纯 AI 侧独立存储已迁至 [aiAppDataPreferencesFile] 目录，本文件仍可能含 AI 生成的简报/摘要键，与列表缓存同文件是为减少写入次数与迁移成本。
 */
private val Context.feedCacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "feed_cache")

class FeedCacheDataStore(
    private val context: Context,
    db: ListSqlStore,
    private val onItemsSaved: ((items: List<FeedItem>, revision: Long) -> Unit)? = null,
) {
    internal fun applicationFilesDir(): File = context.filesDir
    private val json = JsonPreferenceStore.sharedJson
    private val type = JsonPreferenceStore.serializerOf<List<FeedItem>>()
    /** 资讯列表行存储；旧 JSON 文件与 Preferences 大键 [CACHE_ITEMS] 是它的一次性导入源。 */
    private val feedItems = FeedItemsSqlStore(
        db = db,
        legacyFiles = FeedCacheItemsFileStore(filesDir = context.filesDir, json = json),
        readLegacyPreferencesItems = {
            val raw = context.feedCacheDataStore.data.first()[CACHE_ITEMS]
            if (raw.isNullOrBlank() || raw == "[]") emptyList() else json.decodeFromString(type, raw)
        },
        clearLegacyPreferencesItems = {
            if (context.feedCacheDataStore.data.first().let { it[CACHE_ITEMS] != null || it[FEED_ITEMS_REVISION] != null }) {
                context.feedCacheDataStore.edit {
                    it.remove(CACHE_ITEMS)
                    it.remove(FEED_ITEMS_REVISION)
                }
            }
        },
    )
    private val articleBlockCacheFileStore = ArticleBlockCacheFileStore(
        baseDir = java.io.File(context.filesDir, "article_block_cache_v2"),
        json = json,
    )
    private val svgMarkupSidecarStore = SvgMarkupSidecarStore(
        baseDir = File(context.filesDir, "svg_markup_cache"),
    )
    private val svgRasterCache = SvgRasterCache(
        baseDir = File(context.filesDir, "svg_raster_cache"),
    )
    private val articleVideoCoverCacheFileStore = ArticleVideoCoverCacheFileStore(
        baseDir = File(context.filesDir, "article_video_cover_cache_v1"),
        json = json,
    )
    private val articleDisplayCopySidecarStore = ArticleDisplayCopySidecarStore(
        baseDir = File(context.filesDir, "article_display_copy"),
    )
    private val feedDisplayCopySidecarStore = FeedDisplayCopySidecarStore(
        baseDir = File(context.filesDir, "feed_display_copy"),
    )
    private val articleMediaSidecarStore = ArticleMediaSidecarStore(
        baseDir = File(context.filesDir, "article_media_sidecar_v1"),
    )
    /** 串行化 [saveItems] 的「读 firstSeen → 写整表」与清空，避免两次保存交错丢 firstSeen。 */
    private val feedItemsStorageMutex = Mutex()
    @Volatile
    private var summaryCachesReady = false
    @Volatile
    private var dailySummaryMem: SummaryCache? = null
    @Volatile
    private var weeklySummaryMem: SummaryCache? = null
    @Volatile
    private var favoriteSummaryMem: SummaryCache? = null

    /** 译文按 link SHA-256 单文件分片（B1），替代整包 [ARTICLE_TRANSLATIONS] 大键。 */
    private val translationFileStore = ArticleSideCacheFileStore(
        baseDir = java.io.File(context.filesDir, "article_translations_v2"),
        entrySerializer = TranslationCacheEntry.serializer(),
        generatedAtOf = { it.generatedAt },
        json = json,
    )

    companion object {
        private const val TAG = "FeedCacheDataStore"

        /** 单篇译文正文最大字符数（与旧 Room 层一致，避免 Preferences 单键 JSON 过大）。 */
        const val TRANSLATION_BODY_MAX_CHARS: Int = 256_000
        private const val MAX_TRANSLATION_TITLE_CHARS = 2048
        private const val TRANSLATION_TRUNCATE_SUFFIX = "\n\n[译文正文已截断以控制存储]"

        /** 更早版本的资讯列表大键与修订号，仅作一次性导入源，导入后删除。 */
        private val CACHE_ITEMS = stringPreferencesKey("feed_items")
        private val FEED_ITEMS_REVISION = longPreferencesKey("feed_items_revision")
        private val LAST_REFRESH_COMPLETED_AT = longPreferencesKey("last_refresh_completed_at")
        private val LAST_PRUNE_CUTOFF_MS = longPreferencesKey("last_prune_cutoff_ms")
        private val PENDING_MANUAL_REFRESH_AFTER_CLEANUP =
            booleanPreferencesKey("pending_manual_refresh_after_cleanup")
        private val SUMMARY_TEXT = stringPreferencesKey("summary_text")
        private val SUMMARY_DATE = stringPreferencesKey("summary_date")
        private val SUMMARY_TIME = longPreferencesKey("summary_time")
        private val WEEKLY_SUMMARY_TEXT = stringPreferencesKey("weekly_summary_text")
        private val WEEKLY_SUMMARY_TIME = longPreferencesKey("weekly_summary_time")
        private val WEEKLY_SUMMARY_DATE = stringPreferencesKey("weekly_summary_date")
        private val FAVORITE_SUMMARY_TEXT = stringPreferencesKey("favorite_summary_text")
        private val FAVORITE_SUMMARY_TIME = longPreferencesKey("favorite_summary_time")
        private val FAVORITE_SUMMARY_DATE = stringPreferencesKey("favorite_summary_date")
        private val SUMMARY_ON_DEVICE = booleanPreferencesKey("summary_on_device")
        private val WEEKLY_SUMMARY_ON_DEVICE = booleanPreferencesKey("weekly_summary_on_device")
        private val FAVORITE_SUMMARY_ON_DEVICE = booleanPreferencesKey("favorite_summary_on_device")
        private val ARTICLE_SUMMARIES = stringPreferencesKey("article_summaries")
        private val ARTICLE_TRANSLATIONS = stringPreferencesKey("article_translations")
        private val ARTICLE_BLOCK_CACHE = stringPreferencesKey("article_block_cache")
    }

    private fun buildItemsSignature(items: List<FeedItem>): String {
        if (items.isEmpty()) return "0"
        val sizePart = items.size.toString()
        val head = items.take(8).joinToString("|") { "${it.link}#${it.pubDate}" }
        val tail = items.takeLast(2).joinToString("|") { "${it.link}#${it.pubDate}" }
        return "$sizePart:$head:$tail"
    }

    /**
     * 旧版 Preferences 大单键 [ARTICLE_BLOCK_CACHE] → 迁移期间仅跑一次；若在 Composition 生命周期内被取消会打出
     * `LeftCompositionCancellationException`（运行时混淆名可能为 `c1.v1`，日志文案 `The coroutine scope left the composition`）。
     * **必须**在主线程/`rememberCoroutineScope` 之外、[Dispatchers.IO] + [NonCancellable] 中完成迁移。
     */
    private val legacyArticleBlockPrefsInPreferencesTrimIssuedOrDone = AtomicBoolean(false)
    suspend fun getCachedItems(): List<FeedItem> {
        // 切线程后调用栈里就没有调用方了，要在这里先记下（仅缓存未命中时）。
        val caller = if (feedItems.hasFreshSnapshot()) null else feedItemsCallerFrame()
        return withContext(Dispatchers.IO) {
            withContext(NonCancellable) {
                try {
                    feedItems.readAll(caller)
                } catch (oom: OutOfMemoryError) {
                    Log.e(TAG, "getCachedItems OOM: try clearing heavy legacy keys", oom)
                    migrateLegacyHeavyArticleBlockPrefsBlockingOnIo()
                    feedItems.readAll(caller)
                }
            }
        }
    }

    /** 缓存列表内全部 link（列表顺序）；只要 link 时用，不解码正文 JSON。 */
    suspend fun getCachedLinks(): List<String> = feedItems.links()

    suspend fun peekCachedItemsPrefix(limit: Int): List<FeedItem> = withContext(Dispatchers.IO) {
        feedItems.readPrefix(limit)
    }

    /** 任一写入提交后下发整表；供「选择资讯」等面板订阅，避免一次性快照与后续刷新不同步。 */
    fun cachedItemsFlow(): Flow<List<FeedItem>> = feedItems.observeAll().flowOn(Dispatchers.IO)

    /**
     * 写入资讯缓存。会对单条字段截断并限制总条数，避免 JSON 编码在堆上生成超大字符串导致 OOM。
     *
     * @param retentionLinks 必须尽量保留在条数上限内的 link（如收藏、配置导入批次）；超出上限时优先保留其中较新的条目。
     * @param sidecarPersistLinks `null` 表示按整表走展示文案 persist；空集合表示本次刷新源均未变，跳过文案流水线；
     * 非空则只 persist 这些 link（没变的源整段不进流水线）。
     */
    suspend fun saveItems(
        items: List<FeedItem>,
        retentionLinks: Set<String> = emptySet(),
        sidecarPersistLinks: Set<String>? = null,
        allowEmptyOverwrite: Boolean = false,
    ): List<FeedItem> =
        withContext(Dispatchers.IO) {
            val prepared = FeedCacheItemsPersistence.prepareForPreferences(items, retentionLinks)
            Log.i(
                TAG,
                "saveItems: prepared count=${prepared.size} " +
                    "estChars=${FeedCacheItemsPersistence.estimatedTotalCharWeight(prepared)} " +
                    "retention=${retentionLinks.size}",
            )
            val saved = feedItemsStorageMutex.withLock {
                val now = System.currentTimeMillis()
                val existingFirstSeen = feedItems.firstSeenByLink()
                val preparedWithFirstSeen = prepared.map { item ->
                    when {
                        item.firstSeenAt > 0L -> item
                        existingFirstSeen.containsKey(item.link) ->
                            item.copy(firstSeenAt = existingFirstSeen.getValue(item.link).coerceAtLeast(0L))
                        else -> item.copy(firstSeenAt = now)
                    }
                }
                if (preparedWithFirstSeen.isEmpty() && !allowEmptyOverwrite && existingFirstSeen.isNotEmpty()) {
                    Log.e(
                        TAG,
                        "saveItems: refused to overwrite ${existingFirstSeen.size} cached items with empty list",
                    )
                    return@withLock feedItems.readAll(caller = "saveItems-refusedEmpty")
                }
                val droppedLinks = existingFirstSeen.keys - preparedWithFirstSeen.map { it.link }.toSet()
                feedItems.replaceAll(preparedWithFirstSeen)
                if (droppedLinks.isNotEmpty()) {
                    feedDisplayCopySidecarStore.deleteForLinks(droppedLinks)
                }
                val sidecarItems = when (sidecarPersistLinks) {
                    null -> preparedWithFirstSeen
                    else -> preparedWithFirstSeen.filter { it.link in sidecarPersistLinks }
                }
                if (sidecarItems.isNotEmpty()) {
                    val translations = translationFileStore.getForLinks(sidecarItems.map { it.link })
                    FeedDisplayCopySidecarSync.persistAll(
                        feedDisplayCopySidecarStore,
                        sidecarItems,
                        translations,
                    )
                } else if (sidecarPersistLinks != null) {
                    Log.i(
                        TAG,
                        "saveItems: skip display-copy persist (unchanged sources) count=${preparedWithFirstSeen.size}",
                    )
                }
                // 下发与返回的都是列表形态（与 [getCachedItems] 一致，不带 RSS 正文 HTML）。
                val listed = preparedWithFirstSeen.map { it.forListRow() }
                val revision = System.currentTimeMillis()
                runCatching { onItemsSaved?.invoke(listed, revision) }
                    .onFailure { e ->
                        Log.w(
                            TAG,
                            "saveItems: onItemsSaved callback failed " +
                                "revision=$revision signature=${buildItemsSignature(listed)}",
                            e,
                        )
                    }
                listed
            }
            saved
        }

    /** 按 link 单条回查 [FeedItem]（只查这一行，带上 RSS 正文 HTML），供详情快照重建使用（根因 5 / B4）。 */
    suspend fun getFeedItemForLink(link: String): FeedItem? = feedItems.get(link)

    /** 列表条目不带 RSS 正文 HTML（[getCachedItems] 出来的都是这样）；要读正文时按 link 取。 */
    suspend fun getDescriptionHtml(link: String): String? = feedItems.descriptionHtml(link)

    suspend fun getDescriptionHtmlForLinks(links: Collection<String>): Map<String, String> = feedItems.descriptionHtmlFor(links)

    /** link → 写入时存下的去标签正文，只给关键词搜索用。 */
    suspend fun getSearchTextForLinks(links: Collection<String>): Map<String, String> = feedItems.searchTextFor(links)

    /** link → 已存 RSS 正文 HTML 的指纹；刷新合并判断正文变没变时用，不取回 HTML。 */
    suspend fun getDescriptionHtmlFingerprints(): Map<String, Long> = feedItems.descriptionHtmlFingerprints()

    /**
     * @return 是否已成功执行一次 DataStore 迁移（或因无遗留键已无操作必要）；失败时调用方可重试。
     */
    private suspend fun migrateLegacyHeavyArticleBlockPrefsBlockingOnIo(): Boolean =
        try {
            withContext(Dispatchers.IO + NonCancellable) {
                context.feedCacheDataStore.edit { prefs ->
                    val oldBlock = prefs[ARTICLE_BLOCK_CACHE]
                    if (!oldBlock.isNullOrBlank()) {
                        prefs.remove(ARTICLE_BLOCK_CACHE)
                        Log.w(TAG, "migrateLegacyHeavyArticleBlockPrefsBlockingOnIo: cleared legacy ARTICLE_BLOCK_CACHE")
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "migrateLegacyHeavyArticleBlockPrefsBlockingOnIo failed", e)
            false
        }

    /**
     * 在 IO + 不可取消上下文中迁移一次；CAS 防抖，失败后允许下次正文缓存访问重试。
     */
    private suspend fun ensureTrimHeavyLegacyKeysForBlockCache() {
        if (!legacyArticleBlockPrefsInPreferencesTrimIssuedOrDone.compareAndSet(false, true)) return
        val ok = migrateLegacyHeavyArticleBlockPrefsBlockingOnIo()
        if (!ok) legacyArticleBlockPrefsInPreferencesTrimIssuedOrDone.set(false)
    }

    suspend fun getLastRefreshCompletedAt(): Long =
        context.feedCacheDataStore.data.map { it[LAST_REFRESH_COMPLETED_AT] ?: 0L }.first()

    suspend fun setLastRefreshCompletedAt(epochMs: Long) {
        context.feedCacheDataStore.edit { prefs ->
            prefs[LAST_REFRESH_COMPLETED_AT] = epochMs
        }
    }

    /** 刷新准入截止：常规保留窗与上次按发布时间裁剪的截止取更靠后的那个，裁掉的资讯 RSS 再给也不收。 */
    suspend fun refreshAdmitCutoffMs(): Long = FeedCachePrunePolicy.admitCutoffMs(
        nowMs = System.currentTimeMillis(),
        lastPruneCutoffMs = context.feedCacheDataStore.data.map { it[LAST_PRUNE_CUTOFF_MS] ?: Long.MIN_VALUE }.first(),
    )

    /**
     * 按发布时间裁剪前登记截止并返回它。只进不退：保留天数更短的一次裁剪留下的截止，不会被之后的常规裁剪拉回去。
     */
    suspend fun beginAgePrune(maxAgeDays: Int): Long {
        val cutoffMs = FeedCachePrunePolicy.cutoffMs(System.currentTimeMillis(), maxAgeDays)
        context.feedCacheDataStore.edit { prefs ->
            val current = prefs[LAST_PRUNE_CUTOFF_MS] ?: Long.MIN_VALUE
            if (cutoffMs > current) prefs[LAST_PRUNE_CUTOFF_MS] = cutoffMs
        }
        return cutoffMs
    }

    suspend fun getPendingManualRefreshAfterCleanup(): Boolean =
        context.feedCacheDataStore.data.map { it[PENDING_MANUAL_REFRESH_AFTER_CLEANUP] ?: false }.first()

    suspend fun setPendingManualRefreshAfterCleanup(pending: Boolean) {
        context.feedCacheDataStore.edit { prefs ->
            if (pending) prefs[PENDING_MANUAL_REFRESH_AFTER_CLEANUP] = true
            else prefs.remove(PENDING_MANUAL_REFRESH_AFTER_CLEANUP)
        }
    }

    /** 资讯缓存清理专用：允许把列表写成空，绕过 [saveItems] 拒写空列表的保护。 */
    suspend fun forceClearAllNewsItems() = withContext(Dispatchers.IO) {
        feedItemsStorageMutex.withLock {
            feedItems.clear()
            context.feedCacheDataStore.edit { prefs ->
                prefs[PENDING_MANUAL_REFRESH_AFTER_CLEANUP] = true
                prefs.remove(LAST_PRUNE_CUTOFF_MS)
            }
            Log.i(TAG, "forceClearAllNewsItems: cleared feed item rows")
        }
    }

    fun peekSummaryCaches(): Triple<SummaryCache?, SummaryCache?, SummaryCache?>? =
        if (summaryCachesReady) Triple(dailySummaryMem, weeklySummaryMem, favoriteSummaryMem) else null

    suspend fun preloadSummaryCaches() {
        if (summaryCachesReady) return
        val prefs = context.feedCacheDataStore.data.first()
        dailySummaryMem = dailySummaryFromPrefs(prefs)
        weeklySummaryMem = weeklySummaryFromPrefs(prefs)
        favoriteSummaryMem = favoriteSummaryFromPrefs(prefs)
        summaryCachesReady = true
    }

    suspend fun getSummaryCache(): SummaryCache? {
        if (summaryCachesReady) return dailySummaryMem
        preloadSummaryCaches()
        return dailySummaryMem
    }

    suspend fun saveSummaryCache(cache: SummaryCache) {
        if (!summaryCachesReady) preloadSummaryCaches()
        dailySummaryMem = cache
        context.feedCacheDataStore.edit { prefs ->
            prefs[SUMMARY_TEXT] = cache.text
            prefs[SUMMARY_DATE] = cache.dateLabel.orEmpty()
            prefs[SUMMARY_TIME] = cache.generatedAt
            prefs[SUMMARY_ON_DEVICE] = cache.usedOnDevice
        }
    }

    suspend fun getWeeklySummaryCache(): SummaryCache? {
        if (summaryCachesReady) return weeklySummaryMem
        preloadSummaryCaches()
        return weeklySummaryMem
    }

    suspend fun saveWeeklySummaryCache(cache: SummaryCache) {
        if (!summaryCachesReady) preloadSummaryCaches()
        weeklySummaryMem = cache
        context.feedCacheDataStore.edit { prefs ->
            prefs[WEEKLY_SUMMARY_TEXT] = cache.text
            prefs[WEEKLY_SUMMARY_TIME] = cache.generatedAt
            prefs[WEEKLY_SUMMARY_DATE] = cache.dateLabel.orEmpty()
            prefs[WEEKLY_SUMMARY_ON_DEVICE] = cache.usedOnDevice
        }
    }

    suspend fun getFavoriteSummaryCache(): SummaryCache? {
        if (summaryCachesReady) return favoriteSummaryMem
        preloadSummaryCaches()
        return favoriteSummaryMem
    }

    suspend fun saveFavoriteSummaryCache(cache: SummaryCache) {
        if (!summaryCachesReady) preloadSummaryCaches()
        favoriteSummaryMem = cache
        context.feedCacheDataStore.edit { prefs ->
            prefs[FAVORITE_SUMMARY_TEXT] = cache.text
            prefs[FAVORITE_SUMMARY_TIME] = cache.generatedAt
            prefs[FAVORITE_SUMMARY_DATE] = cache.dateLabel.orEmpty()
            prefs[FAVORITE_SUMMARY_ON_DEVICE] = cache.usedOnDevice
        }
    }

    private fun dailySummaryFromPrefs(prefs: Preferences): SummaryCache? {
        val text = prefs[SUMMARY_TEXT].orEmpty()
        if (text.isBlank()) return null
        val date = prefs[SUMMARY_DATE]
        val time = prefs[SUMMARY_TIME] ?: 0L
        return SummaryCache(
            text = text,
            dateLabel = date?.takeIf { it.isNotBlank() },
            generatedAt = time.takeIf { it > 0L } ?: 0L,
            usedOnDevice = prefs[SUMMARY_ON_DEVICE] ?: false,
        )
    }

    private fun weeklySummaryFromPrefs(prefs: Preferences): SummaryCache? {
        val text = prefs[WEEKLY_SUMMARY_TEXT].orEmpty()
        if (text.isBlank()) return null
        val time = prefs[WEEKLY_SUMMARY_TIME] ?: 0L
        val dateLabel = prefs[WEEKLY_SUMMARY_DATE]?.takeIf { it.isNotBlank() }
        return SummaryCache(
            text = text,
            dateLabel = dateLabel,
            generatedAt = time,
            usedOnDevice = prefs[WEEKLY_SUMMARY_ON_DEVICE] ?: false,
        )
    }

    private fun favoriteSummaryFromPrefs(prefs: Preferences): SummaryCache? {
        val text = prefs[FAVORITE_SUMMARY_TEXT].orEmpty()
        if (text.isBlank()) return null
        val time = prefs[FAVORITE_SUMMARY_TIME] ?: 0L
        val dateLabel = prefs[FAVORITE_SUMMARY_DATE]?.takeIf { it.isNotBlank() }
        return SummaryCache(
            text = text,
            dateLabel = dateLabel,
            generatedAt = time,
            usedOnDevice = prefs[FAVORITE_SUMMARY_ON_DEVICE] ?: false,
        )
    }

    private fun clampTranslationEntry(entry: TranslationCacheEntry): TranslationCacheEntry {
        val title = entry.translatedTitle.take(MAX_TRANSLATION_TITLE_CHARS)
        val body = clampTranslatedBody(entry.translatedBody)
        return entry.copy(translatedTitle = title, translatedBody = body)
    }

    private fun clampTranslatedBody(body: String): String {
        if (body.length <= TRANSLATION_BODY_MAX_CHARS) return body
        val budget = (TRANSLATION_BODY_MAX_CHARS - TRANSLATION_TRUNCATE_SUFFIX.length).coerceAtLeast(0)
        return body.take(budget) + TRANSLATION_TRUNCATE_SUFFIX
    }

    suspend fun getTranslationCache(link: String): TranslationCacheEntry? = withContext(Dispatchers.IO) {
        translationFileStore.get(link)
    }

    /** 全量译文（搜索/预向量化等「真需全量」场景，B1 issue-1 选项 A）。 */
    suspend fun getArticleTranslationsMap(): Map<String, TranslationCacheEntry> = withContext(Dispatchers.IO) {
        translationFileStore.getAll()
    }

    /** 热路径只读当前可见 link 的译文，避免遍历全目录（B1 issue-1 选项 A）。 */
    suspend fun getArticleTranslationsForLinks(links: Collection<String>): Map<String, TranslationCacheEntry> =
        withContext(Dispatchers.IO) { translationFileStore.getForLinks(links) }

    suspend fun saveTranslationCache(
        link: String,
        translatedTitle: String,
        translatedBody: String,
        generatedAt: Long,
        partialSuccess: Boolean = false,
        sourceFingerprint: String? = null,
        isHtml: Boolean = false,
        joinWith: String? = null,
        sourceUnits: List<String>? = null,
        destUnits: List<String>? = null,
        glossary: List<com.xmankevin.lightspot.data.llm.translate.TranslationGlossaryTerm>? = null,
    ) =
        withContext(Dispatchers.IO) {
            val entry = clampTranslationEntry(
                TranslationCacheEntry(
                    translatedTitle = translatedTitle,
                    translatedBody = translatedBody,
                    generatedAt = generatedAt,
                    partialSuccess = partialSuccess,
                    sourceFingerprint = sourceFingerprint,
                    isHtml = isHtml,
                    joinWith = joinWith,
                    sourceUnits = sourceUnits,
                    destUnits = destUnits,
                    glossary = glossary,
                ),
            )
            translationFileStore.save(link, entry)
            val item = feedItems.get(link)
            if (item != null) {
                FeedDisplayCopySidecarSync.persistFromFeedItem(
                    feedDisplayCopySidecarStore,
                    item,
                    translatedTitle = entry.translatedTitle,
                )
            }
        }

    /** 删除单篇译文分片（文章「重新加载」等场景）。 */
    suspend fun deleteTranslationCache(link: String) = withContext(Dispatchers.IO) {
        translationFileStore.deleteForLinks(listOf(link))
    }

    /**
     * 全量替换译文缓存（配置导入/清空等）。
     */
    suspend fun replaceArticleTranslationsMap(map: Map<String, TranslationCacheEntry>): Int = withContext(Dispatchers.IO) {
        val sanitized = map.mapValues { (_, e) -> clampTranslationEntry(e) }
        translationFileStore.replaceAll(sanitized)
    }

    /**
     * 从旧版 Room 库 `lightspot.db` 合并到分片译文库。**不删除**源库；删源由迁移引擎 cleanup 在校验后执行。
     */
    suspend fun importRoomTranslationsKeepingSource(): Int = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("lightspot.db")
        if (!dbFile.exists()) return@withContext 0
        val fromRoom = mutableMapOf<String, TranslationCacheEntry>()
        val readOk = runCatching {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT link, translatedTitle, translatedBody, generatedAt FROM article_translation_cache",
                    null,
                ).use { c ->
                    while (c.moveToNext()) {
                        val link = c.getString(0) ?: continue
                        fromRoom[link] = TranslationCacheEntry(
                            translatedTitle = c.getString(1).orEmpty(),
                            translatedBody = c.getString(2).orEmpty(),
                            generatedAt = c.getLong(3),
                        )
                    }
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "importRoomTranslationsKeepingSource: read failed", e)
        }.isSuccess
        if (!readOk) return@withContext 0
        var written = 0
        for ((k, v) in fromRoom) {
            val merged = com.xmankevin.lightspot.core.migration.LegacyTranslationConversion.mergePreferNewer(
                translationFileStore.get(k),
                clampTranslationEntry(v),
            )
            translationFileStore.save(k, clampTranslationEntry(merged))
            written++
        }
        written
    }

    fun hasLegacyRoomDatabase(): Boolean = context.getDatabasePath("lightspot.db").exists()

    suspend fun roomTranslationLinks(): Set<String> = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("lightspot.db")
        if (!dbFile.exists()) return@withContext emptySet()
        val links = mutableSetOf<String>()
        runCatching {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT link FROM article_translation_cache", null).use { c ->
                    while (c.moveToNext()) {
                        c.getString(0)?.let { links += it }
                    }
                }
            }
        }
        links
    }

    fun deleteLegacyRoomDatabaseAfterValidation() {
        val dbFile = context.getDatabasePath("lightspot.db")
        if (dbFile.exists()) {
            context.deleteDatabase("lightspot.db")
        }
    }

    /**
     * @deprecated 编排已迁入 VersionAwareMigrationEngine；保留只读导入语义且不再删源。
     */
    suspend fun migrateFromRoomDatabaseIfPresent() {
        importRoomTranslationsKeepingSource()
    }

    /**
     * 删除非收藏且超过 [maxAgeDays] 的译文缓存条目（分片按时间裁剪）。
     */
    suspend fun pruneOldArticleTranslations(favoriteLinks: Set<String>, maxAgeDays: Int = 5) = withContext(Dispatchers.IO) {
        val days = maxAgeDays.coerceAtLeast(1)
        val cutoff = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000L
        val removed = translationFileStore.pruneByAge(favoriteLinks, cutoff)
        if (removed > 0) Log.i(TAG, "pruneOldArticleTranslations: removed $removed entries maxAgeDays=$days")
    }

    // ---- B2 一次性迁移：旧整包大键 [ARTICLE_TRANSLATIONS]（及遗留 [ARTICLE_SUMMARIES] 仅清键）→ 译文分片 ----

    /** 旧整包译文键是否仍有数据（用于 B2 幂等判据：清空即视为已迁移）。 */
    suspend fun hasLegacyIntegralSideCaches(): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.feedCacheDataStore.data.first()
        !prefs[ARTICLE_TRANSLATIONS].isNullOrBlank() || !prefs[ARTICLE_SUMMARIES].isNullOrBlank()
    }

    /**
     * B2 核心：读旧整包译文 JSON → 仅对 [referencedLinks] 写译文分片。**不清理**整包键；清键由引擎 cleanup 执行。
     */
    suspend fun importLegacyIntegralTranslationsKeepingKeys(referencedLinks: Set<String>): Int =
        withContext(Dispatchers.IO) {
            val prefs = context.feedCacheDataStore.data.first()
            val transJson = prefs[ARTICLE_TRANSLATIONS].orEmpty()
            val parsed = parseLegacySideCaches(transJson, referencedLinks, json)
            var migratedTrans = 0
            for ((link, entry) in parsed.translations) {
                val merged = com.xmankevin.lightspot.core.migration.LegacyTranslationConversion.mergePreferNewer(
                    translationFileStore.get(link),
                    clampTranslationEntry(entry),
                )
                translationFileStore.save(link, clampTranslationEntry(merged))
                migratedTrans++
            }
            Log.i(TAG, "importLegacyIntegralTranslationsKeepingKeys: trans=$migratedTrans referenced=${referencedLinks.size}")
            migratedTrans
        }

    suspend fun clearLegacyIntegralKeysAfterValidation() {
        context.feedCacheDataStore.edit { p ->
            p.remove(ARTICLE_TRANSLATIONS)
            p.remove(ARTICLE_SUMMARIES)
        }
    }

    /**
     * @deprecated 编排已迁入 VersionAwareMigrationEngine；本方法只导入、不清键。
     */
    suspend fun migrateLegacyIntegralSideCachesToShards(referencedLinks: Set<String>): Int =
        importLegacyIntegralTranslationsKeepingKeys(referencedLinks)

    suspend fun getArticleBlockCache(link: String): ArticleBlockCacheEntry? {
        ensureTrimHeavyLegacyKeysForBlockCache()
        return articleBlockCacheFileStore.get(link)
    }

    suspend fun getArticleBlockCacheMap(): Map<String, ArticleBlockCacheEntry> {
        ensureTrimHeavyLegacyKeysForBlockCache()
        return articleBlockCacheFileStore.getAll()
    }

    suspend fun saveArticleBlockCache(link: String, entry: ArticleBlockCacheEntry) {
        ensureTrimHeavyLegacyKeysForBlockCache()
        val preparedEntry = if (entry.blockJson.isNotBlank()) {
            runCatching {
                val blocks = ArticleBlockJson.fromJson(entry.blockJson)
                val prepared = ArticleBlockSidecarPersistence.prepareBlocksForCache(
                    link,
                    blocks,
                    svgMarkupSidecarStore,
                )
                entry.copy(blockJson = ArticleBlockJson.toJson(prepared))
            }.getOrElse { entry }
        } else {
            entry
        }
        articleBlockCacheFileStore.save(link, preparedEntry)
        if (preparedEntry.blockJson.isNotBlank()) {
            runCatching {
                val blocks = ArticleBlockJson.fromJson(preparedEntry.blockJson)
                val parseHints = preparedEntry.rawContentBackup?.takeIf { it.isNotBlank() }?.let { html ->
                    ArticleContentParser.parseWithMediaHints(html, link).mediaHints
                }.orEmpty()
                ArticleMediaSidecarPersistence.persistForArticle(
                    link = link,
                    blocks = blocks,
                    parseHints = parseHints,
                    store = articleMediaSidecarStore,
                )
            }
        }
        articleDisplayCopySidecarStore.deleteForLinks(listOf(link))
    }

    suspend fun saveArticleBlockCacheMap(map: Map<String, ArticleBlockCacheEntry>) {
        ensureTrimHeavyLegacyKeysForBlockCache()
        articleBlockCacheFileStore.replaceAll(map)
    }

    /** 即时删除指定 link 的正文块文件（供 prune 联动清孤儿，A5）。 */
    suspend fun deleteArticleBlockCaches(links: Collection<String>): Int = withContext(Dispatchers.IO) {
        svgMarkupSidecarStore.deleteForLinks(links)
        svgRasterCache.deleteForLinks(links)
        articleBlockCacheFileStore.deleteForLinks(links)
        articleVideoCoverCacheFileStore.deleteForLinks(links)
        articleDisplayCopySidecarStore.deleteForLinks(links)
        articleMediaSidecarStore.deleteForLinks(links)
    }

    suspend fun getArticleVideoCoverCache(link: String): ArticleVideoCoverCacheEntry? =
        withContext(Dispatchers.IO) {
            articleVideoCoverCacheFileStore.get(link)
        }

    suspend fun saveArticleVideoCoverCache(link: String, entry: ArticleVideoCoverCacheEntry) =
        withContext(Dispatchers.IO) {
            articleVideoCoverCacheFileStore.save(link, entry)
        }

    suspend fun deleteArticleVideoCoverCache(link: String): Int = withContext(Dispatchers.IO) {
        articleVideoCoverCacheFileStore.deleteForLinks(listOf(link))
    }

    suspend fun upsertArticleVideoCoverItem(link: String, item: VideoCoverCachedItem) =
        withContext(Dispatchers.IO) {
            val existing = articleVideoCoverCacheFileStore.get(link)
            val merged = (existing?.covers.orEmpty().filter { it.blockKey != item.blockKey } + item)
            if (merged.isEmpty()) {
                articleVideoCoverCacheFileStore.deleteForLinks(listOf(link))
            } else {
                articleVideoCoverCacheFileStore.save(
                    link,
                    ArticleVideoCoverCacheEntry(
                        link = link,
                        covers = merged,
                        savedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }

    suspend fun getArticleDisplayCopySidecarEntry(link: String): ArticleDisplayCopySidecarStore.StoredEntry? =
        withContext(Dispatchers.IO) {
            articleDisplayCopySidecarStore.get(link)
        }

    suspend fun peekArticleDisplayCopySidecarEntry(link: String): ArticleDisplayCopySidecarStore.StoredEntry? =
        withContext(Dispatchers.IO) {
            articleDisplayCopySidecarStore.peekUnfiltered(link)
        }

    fun isolateLegacyRoomDatabase(): Boolean {
        val dbFile = context.getDatabasePath("lightspot.db")
        if (!dbFile.exists()) return true
        return com.xmankevin.lightspot.core.migration.MigrationQuarantine.isolateSqlite(
            context,
            dbFile,
            "lightspot.db",
        )
    }

    suspend fun saveArticleDisplayCopyBlockJson(
        link: String,
        blockJson: String,
        rawBlocksFingerprint: String,
    ) = withContext(Dispatchers.IO) {
        articleDisplayCopySidecarStore.save(link, blockJson, rawBlocksFingerprint)
    }

    suspend fun saveArticleTranslatedDisplayCopy(
        link: String,
        translatedBlockJson: String,
        rawTranslatedBodyFingerprint: String,
    ) = withContext(Dispatchers.IO) {
        articleDisplayCopySidecarStore.saveTranslated(link, translatedBlockJson, rawTranslatedBodyFingerprint)
    }

    suspend fun getFeedDisplayCopySidecar(link: String): FeedDisplayCopySidecarStore.StoredEntry? =
        withContext(Dispatchers.IO) {
            feedDisplayCopySidecarStore.get(link)
        }

    suspend fun saveFeedDisplayCopySidecar(entry: FeedDisplayCopySidecarStore.StoredEntry) =
        withContext(Dispatchers.IO) {
            feedDisplayCopySidecarStore.save(entry)
        }

    suspend fun deleteFeedDisplayCopySidecars(links: Collection<String>): Int =
        withContext(Dispatchers.IO) {
            feedDisplayCopySidecarStore.deleteForLinks(links)
        }

    /** 调用方已在 IO（手动清理编排 / 后台缓存清理）。 */
    suspend fun clearAllFeedDisplayCopySidecars(): Int =
        feedItemsStorageMutex.withLock { feedDisplayCopySidecarStore.clearAll() }

    /** 保留集 = 当前资讯列表 + [extraKeepLinks]；与 [saveItems] 同锁，列表在清扫期间不会变。调用方已在 IO。 */
    suspend fun pruneFeedDisplayCopyOrphans(extraKeepLinks: Set<String>): FeedDisplayCopySidecarStore.OrphanPruneResult =
        feedItemsStorageMutex.withLock {
            val startedAt = System.currentTimeMillis()
            val keep = feedItems.firstSeenByLink().keys + extraKeepLinks
            feedDisplayCopySidecarStore.pruneOrphans(keep, startedAt)
        }

    fun feedDisplayCopySidecarStore(): FeedDisplayCopySidecarStore = feedDisplayCopySidecarStore

    fun svgMarkupSidecarStore(): SvgMarkupSidecarStore = svgMarkupSidecarStore

    fun articleMediaSidecarStore(): ArticleMediaSidecarStore = articleMediaSidecarStore

    fun svgRasterCache(): SvgRasterCache = svgRasterCache

}
