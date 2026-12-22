package com.xmankevin.lightspot.data.prefs

import android.content.ContentValues
import android.content.Context
import android.util.Log
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.json.stream.decode
import com.xmankevin.lightspot.data.json.stream.JsonStreamToken
import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import com.xmankevin.lightspot.data.json.stream.encode
import com.xmankevin.lightspot.data.prefs.core.ConfigImportResult
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.core.migration.MigrationRunResult
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksGraph
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.exportValue
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.io.PushbackInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.util.Locale

internal const val CONFIG_VERSION = 1



internal val configExportJson: Json = JsonPreferenceStore.sharedJson

internal const val TAG_EXPORT = "ConfigExportImport"
/** ZIP 包内配置 JSON 文件名（与 [exportZipToDownloads] 一致）。 */
internal const val ZIP_CONFIG_ENTRY = "config.json"

object ConfigExportImport {

    /** 1.4.6.17 起 capability_forced_levels 为五档 (0–4)。 */
    const val CAPABILITY_FORCED_LEVEL_SCHEMA_V14617 = 5

    suspend fun readFromDataStores(
        runtime: ConfigExportImportRuntime,
    ): ExportedConfig {
        val favoritesDataStore = runtime.content.favoritesDataStore
        val readLinksDataStore = runtime.content.readLinksDataStore
        val rssSourceDataStore = runtime.content.rssSourceDataStore
        val showOriginalDataStore = runtime.content.showOriginalDataStore
        val showOriginalTitleInListDataStore = runtime.content.showOriginalTitleInListDataStore
        val feedRepository = runtime.content.feedRepository
        val favoriteAutoSummaryDataStore = runtime.content.favoriteAutoSummaryDataStore
        val searchHistoryDataStore = runtime.content.searchHistoryDataStore
        val articleAutoCacheSettingsDataStore = runtime.content.articleAutoCacheSettingsDataStore
        val readLaterDataStore = runtime.content.readLaterDataStore
        val notInterestedDataStore = runtime.content.notInterestedDataStore
        val notInterestedFeedItemSnapshotStore = runtime.content.notInterestedFeedItemSnapshotStore
        val hdrDisplaySettingsDataStore = runtime.content.hdrDisplaySettingsDataStore
        val deepSeekDataStore = runtime.ai.deepSeekDataStore
        val topicClassificationDataStore = runtime.ai.topicClassificationDataStore
        val onDeviceLlmDataStore = runtime.ai.onDeviceLlmDataStore
        val articleInsightDataStore = runtime.ai.articleInsightDataStore
        val vectorStore = runtime.ai.vectorStore
        val vectorizedLinksDataStore = runtime.ai.vectorizedLinksDataStore
        val inboxTriageDataStore = runtime.ai.inboxTriageDataStore
        val inferenceTaskHistoryDataStore = runtime.ai.inferenceTaskHistoryDataStore
        val aiUserProfileDataStore = runtime.ai.aiUserProfileDataStore
        val aiProfileSettingsDataStore = runtime.ai.aiProfileSettingsDataStore
        val podcastSettingsDataStore = runtime.podcast.podcastSettingsDataStore
        val volcEngineTtsDataStore = runtime.podcast.volcEngineTtsDataStore
        val podcastDataStore = runtime.podcast.podcastDataStore
        val favoriteLinks = favoritesDataStore.getFavoriteLinks().toList()
        val readLinks = readLinksDataStore.getReadLinks()
        val favoriteLinkSet = favoriteLinks.toSet()
        // 导出带 RSS 正文：资讯列表条目不带 HTML，收藏条目按 link 补回。
        val cachedByLink = feedRepository.withDescriptionHtml(
            feedRepository.getCachedOnly().filter { it.link in favoriteLinkSet },
        ).associateBy { it.link }
        // 仅导出收藏文章；已读、show_original 仅在此列表中，已读未收藏的不导出已读，未收藏的不导出 show_original
        val favoriteArticles = favoriteLinks.mapNotNull { link ->
            val item = cachedByLink[link] ?: return@mapNotNull null
            val trans = feedRepository.getTranslationCache(link)
            val showOriginal = showOriginalDataStore.getShowOriginal(link) ?: true
            val showOriginalTitleInList = if (trans != null && trans.translatedTitle.isNotBlank())
                showOriginalTitleInListDataStore.getShowOriginalTitleInList(link) else null
            // 导出时若无封面则从正文首图补全，便于导出文件含封面 URL 并写入 image_cache_data
            val coverUrl = item.imageUrl?.takeIf { it.isNotBlank() }
                ?: item.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: item.descriptionHtml?.let { html ->
                    try {
                        org.jsoup.Jsoup.parse(html, item.link).select("img[src]").firstOrNull()?.attr("abs:src")?.takeIf { it.startsWith("http", ignoreCase = true) }
                    } catch (_: Exception) { null }
                }
            val imageUrlsExport = if (item.imageUrls.isNotEmpty()) item.imageUrls else coverUrl?.let { listOf(it) } ?: emptyList()
            ExportedFavoriteArticle(
                link = link,
                isRead = link in readLinks,
                title = item.title,
                coverImageUrl = coverUrl,
                imageUrls = imageUrlsExport,
                description = item.description.takeIf { it.isNotBlank() },
                descriptionHtml = item.descriptionHtml?.takeIf { it.isNotBlank() },
                pubDate = item.pubDate,
                source = item.source,
                translatedTitle = trans?.translatedTitle?.takeIf { it.isNotBlank() },
                translatedBody = trans?.translatedBody?.takeIf { it.isNotBlank() },
                translatedGeneratedAt = trans?.generatedAt?.takeIf { it > 0L },
                showOriginal = showOriginal,
                showOriginalTitleInList = showOriginalTitleInList
            )
        }
        val articleInsights = withContext(Dispatchers.IO) {
            articleInsightDataStore.getAll().takeIf { it.isNotEmpty() }
        }
        val sources = rssSourceDataStore.getSources()
        val apiKey = deepSeekDataStore.getApiKey()
        val allAuto = favoriteAutoSummaryDataStore.getAll()
        val favoriteAutoSummaries = favoriteLinks.mapNotNull { link ->
            allAuto[link]?.let { entry ->
                link to ExportedFavoriteAutoSummary(
                    oneLineSummary = entry.oneLineSummary,
                    tags = entry.tags,
                    generatedAt = entry.generatedAt,
                    lastFailureType = entry.lastFailureType
                )
            }
        }.toMap().ifEmpty { null }
        val historyEntries = searchHistoryDataStore.getHistory()
        val searchHistory = historyEntries.map { ExportedSearchHistoryEntry(it.keyword, it.timestamp) }
        val tagToTopic = topicClassificationDataStore.getTagToTopic()
        val customTopics = topicClassificationDataStore.getCustomTopics()
        val hiddenTags = topicClassificationDataStore.getHiddenTags()
        val tagRenameAliases = topicClassificationDataStore.getTagRenameAliases()
        val llmSettings = ExportedLlmSettings(
            modelChoiceMultiSummary = onDeviceLlmDataStore.modelChoiceMultiSummary.first(),
            modelChoiceFavoriteSummary = onDeviceLlmDataStore.modelChoiceFavoriteSummary.first(),
            modelChoiceTranslation = onDeviceLlmDataStore.modelChoiceTranslation.first(),
            modelChoiceTopicClassify = onDeviceLlmDataStore.modelChoiceTopicClassify.first(),
            modelChoiceSemanticSearch = onDeviceLlmDataStore.modelChoiceSemanticSearch.first(),
            modelChoicePodcast = onDeviceLlmDataStore.modelChoicePodcast.first(),
            modelChoicePodcastTts = onDeviceLlmDataStore.modelChoicePodcastTts.first(),
            useLookahead = null,
            capabilityModelChoices = onDeviceLlmDataStore.exportAllCapabilityModelChoices(),
            capabilityForcedLevels = onDeviceLlmDataStore.exportAllCapabilityForcedLevels(),
            capabilityCloudModels = onDeviceLlmDataStore.exportAllCapabilityCloudModels(),
            capabilityForcedLevelSchema = CAPABILITY_FORCED_LEVEL_SCHEMA_V14617,
            embeddingBackendMode = onDeviceLlmDataStore.getEmbeddingBackendMode(),
            modelResidencyEnabled = onDeviceLlmDataStore.getModelResidencyEnabled(),
            preVecForegroundAllowed = onDeviceLlmDataStore.getPreVecForegroundAllowed(),
        )
        val (vectorStoreDim, vectorStoreEntries) = if (vectorStore != null && vectorStore.isAvailable()) {
            val dim = vectorStore.getDimension()
            if (dim > 0 && favoriteLinks.isNotEmpty()) {
                val vecs = vectorStore.getVectorsByIds(favoriteLinks.toSet())
                if (vecs.isNotEmpty()) dim to vecs.mapValues { it.value.toList() } else null to null
            } else null to null
        } else null to null
        val vectorizedLinksList = vectorizedLinksDataStore?.let { withContext(Dispatchers.IO) { it.getVectorizedLinks().toList() } }
        val enhancedLinksList = vectorizedLinksDataStore?.let { withContext(Dispatchers.IO) { it.getEnhancedLinks().toList() } }
        val podcastSettings = ExportedPodcastSettings(
            defaultStyle = podcastSettingsDataStore.defaultStyle.first(),
            scriptLengthTier = podcastSettingsDataStore.scriptLengthTier.first(),
            articleScriptLengthTier = podcastSettingsDataStore.articleScriptLengthTier.first(),
            dailyScriptLengthTier = podcastSettingsDataStore.dailyScriptLengthTier.first(),
            topicScriptLengthTier = podcastSettingsDataStore.topicScriptLengthTier.first(),
            voiceId = podcastSettingsDataStore.selectedVoiceId.first(),
            playbackSpeed = podcastSettingsDataStore.playbackSpeed.first(),
            audioFormat = podcastSettingsDataStore.audioFormat.first(),
            progressMemoryEnabled = podcastSettingsDataStore.progressMemoryEnabled.first(),
            autoContinuePlayback = podcastSettingsDataStore.autoContinuePlayback.first(),
            cloudInferenceDebugMode = com.xmankevin.lightspot.debugpack.exportedCloudInferenceDebugMode(),
            trackCrossfadeDurationSeconds = PodcastSettingsDataStore.trackCrossfadeDurationSecondsFromMs(
                podcastSettingsDataStore.trackCrossfadeDurationMs.first()
            ),
            bgmVolumePercent = podcastSettingsDataStore.bgmVolumePercent.first(),
        )
        val volcApiKey = volcEngineTtsDataStore.getApiKeyForConfigExport()
        val volcAppId = volcEngineTtsDataStore.getAppId().trim().takeIf { it.isNotBlank() }
        val volcAccessKey = volcEngineTtsDataStore.getAccessKey().trim().takeIf { it.isNotBlank() }
        val volcInstanceId = volcEngineTtsDataStore.getInstanceId().trim().takeIf { it.isNotBlank() }
        Log.i(TAG_EXPORT, "export volc api key fieldIncluded=${volcApiKey != null}")
        val articleAutoCacheMode = articleAutoCacheSettingsDataStore.articleAutoCacheMode.first().name
        // 收藏的播客（含仅播客收藏、无关联已收藏文章）均导出，与 7 天清理逻辑一致
        val favoritePodcastsList = podcastDataStore.getFavoritePodcasts()
        // 1.4.5.09.Fix 新增导出项
        val readLaterExport = readLaterDataStore?.let { ds ->
            val entries = ds.getAll()
            val ordered = ds.orderedLinksFlow.first()
            val lastOrganize = ds.lastOrganizeAtFlow.first()
            if (entries.isNotEmpty() || ordered.isNotEmpty()) {
                ExportedReadLater(entries = entries, orderedLinks = ordered, lastOrganizeAt = lastOrganize)
            } else null
        }
        val notInterestedExport = notInterestedDataStore?.getAllEntries()?.takeIf { it.isNotEmpty() }
        val notInterestedTimestampsExport = notInterestedExport?.mapValues { (_, e) -> e.markedAtMillis }
        val notInterestedEntriesExport = notInterestedExport
            ?.mapValues { (_, e) -> ExportedNotInterestedEntry.from(e) }
            ?.takeIf { it.isNotEmpty() }
        val notInterestedLinksForExport = notInterestedDataStore?.getNotInterestedLinks().orEmpty()
        val notInterestedFeedSnapshotsExport = buildNotInterestedFeedSnapshotsForExport(
            notInterestedLinks = notInterestedLinksForExport,
            snapshotStore = notInterestedFeedItemSnapshotStore,
            feedRepository = feedRepository,
        )
        Log.i(
            TAG_EXPORT,
            "export NI links=${notInterestedLinksForExport.size} snapshots=${notInterestedFeedSnapshotsExport?.size ?: 0}",
        )
        val inboxTriageExport = inboxTriageDataStore?.let { exportInboxTriageForConfig(it) }
        val inferenceTaskHistoryExport = inferenceTaskHistoryDataStore?.exportRecordsForConfig()?.takeIf { it.isNotEmpty() }
        val aiUserProfileExport = aiUserProfileDataStore?.getProfile()?.let { ExportedAiUserProfile.from(it) }
        val aiProfileRefreshSettingsExport = aiProfileSettingsDataStore?.let { ds ->
            ExportedAiProfileRefreshSettings.from(ds.getSnapshot())
        }
        val readLinksExport = readLinksDataStore.getReadLinksWithTimestamps().takeIf { it.isNotEmpty() }
        val liquidGlassEnabledExport: Boolean? = null
        val hdrDisplayEnabledExport = hdrDisplaySettingsDataStore?.hdrDisplayEnabled?.first()
        return ExportedConfig(
            version = CONFIG_VERSION,
            schemaVersion = CONFIG_VERSION,
            favoriteLinks = favoriteLinks,
            favoriteArticles = favoriteArticles,
            rssSources = sources.map { RssSourceEntry(it.url, it.name) },
            deepseekApiKey = apiKey,
            showOriginalByLink = null,
            imageCacheData = null,
            favoriteAutoSummaries = favoriteAutoSummaries,
            searchHistory = searchHistory,
            tagToTopic = tagToTopic.takeIf { it.isNotEmpty() },
            customTopics = customTopics.toList().takeIf { it.isNotEmpty() },
            hiddenTags = hiddenTags.toList().takeIf { it.isNotEmpty() },
            tagRenameAliases = tagRenameAliases.takeIf { it.isNotEmpty() },
            llmSettings = llmSettings,
            articleInsights = articleInsights,
            vectorStoreDim = vectorStoreDim,
            vectorStoreEntries = vectorStoreEntries,
            vectorizedLinks = vectorizedLinksList?.takeIf { it.isNotEmpty() },
            enhancedLinks = enhancedLinksList?.takeIf { it.isNotEmpty() },
            podcastSettings = podcastSettings,
            modelChoicePodcast = llmSettings.modelChoicePodcast,
            modelChoicePodcastTts = llmSettings.modelChoicePodcastTts,
            volcEngineApiKey = volcApiKey,
            volcEngineAppId = volcAppId,
            volcEngineAccessKey = volcAccessKey,
            volcEngineInstanceId = volcInstanceId,
            favoritePodcasts = favoritePodcastsList.takeIf { it.isNotEmpty() },
            articleAutoCacheMode = articleAutoCacheMode,
            readLater = readLaterExport,
            notInterested = notInterestedTimestampsExport,
            notInterestedEntries = notInterestedEntriesExport,
            notInterestedFeedSnapshots = notInterestedFeedSnapshotsExport,
            inboxTriage = inboxTriageExport,
            aiUserProfile = aiUserProfileExport,
            aiProfileRefreshSettings = aiProfileRefreshSettingsExport,
            inferenceTaskHistory = inferenceTaskHistoryExport,
            readLinks = readLinksExport,
            liquidGlassEnabled = liquidGlassEnabledExport,
            hdrDisplayEnabled = hdrDisplayEnabledExport,
        )
    }

    suspend fun collectAndFillImageCacheData(
        config: ExportedConfig,
        imageCacheDataStore: ImageCacheDataStore? = null,
        exportStagingDir: File? = null,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
    ): ExportedConfig = ConfigExportImageFill.collectAndFillImageCacheData(
        config, imageCacheDataStore, exportStagingDir, onProgress,
    )

    suspend fun streamImageCacheDataToJson(
        config: ExportedConfig,
        jsonWriter: JsonStreamWriteEngine,
        writer: Writer,
        imageCacheDataStore: ImageCacheDataStore? = null,
        exportStagingDir: File? = null,
        onStageProgress: (suspend (ConfigExportStage, Int) -> Unit)? = null,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        downloadMissingUrls: Boolean = false,
    ) = ConfigExportImageFill.streamImageCacheDataToJson(
        config, jsonWriter, writer, imageCacheDataStore, exportStagingDir,
        onStageProgress, onProgress, downloadMissingUrls,
    )


    /** 应用导入的播客设置到 DataStore；从流式导入的写库段抽出，避免单方法超 JVM 64KB 上限。 */
    internal suspend fun applyImportedPodcastSettings(
        podcastSettingsDataStore: PodcastSettingsDataStore,
        ps: ExportedPodcastSettings,
    ) {
        podcastSettingsDataStore.setDefaultStyle(ps.defaultStyle)
        podcastSettingsDataStore.setScriptLengthTier(ps.scriptLengthTier)
        podcastSettingsDataStore.setArticleScriptLengthTier(if (ps.articleScriptLengthTier != "standard") ps.articleScriptLengthTier else ps.scriptLengthTier)
        podcastSettingsDataStore.setDailyScriptLengthTier(if (ps.dailyScriptLengthTier != "standard") ps.dailyScriptLengthTier else ps.scriptLengthTier)
        podcastSettingsDataStore.setTopicScriptLengthTier(if (ps.topicScriptLengthTier != "standard") ps.topicScriptLengthTier else ps.scriptLengthTier)
        podcastSettingsDataStore.setSelectedVoiceId(ps.voiceId)
        podcastSettingsDataStore.setPlaybackSpeed(ps.playbackSpeed)
        podcastSettingsDataStore.setAudioFormat(ps.audioFormat)
        podcastSettingsDataStore.setProgressMemoryEnabled(ps.progressMemoryEnabled)
        podcastSettingsDataStore.setAutoContinuePlayback(ps.autoContinuePlayback)
        ps.cloudInferenceDebugMode?.let { com.xmankevin.lightspot.debugpack.applyImportedCloudInferenceDebugMode(it) }
        ps.trackCrossfadeDurationSeconds?.let { podcastSettingsDataStore.setTrackCrossfadeDurationSeconds(it) }
        ps.bgmVolumePercent?.let { podcastSettingsDataStore.setBgmVolumePercent(PodcastSettingsDataStore.clampBgmVolumePercent(it)) }
    }

    fun toJson(config: ExportedConfig): String = configExportJson.encodeToString(ExportedConfig.serializer(), config)

    /**
     * 解析 JSON，兼容版本：version 在 [0, CONFIG_VERSION] 接受；
     * 高于 CONFIG_VERSION 返回 null 避免破坏性变更。
     */
    fun fromJson(json: String): ExportedConfig? {
        return try {
            val parsed = configExportJson.decodeFromString(ExportedConfig.serializer(), json)
            if (parsed.version in 0..CONFIG_VERSION) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 从输入流解析 JSON，避免整文件读入内存再解码导致 OOM（大文件导入时曾触发）。
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun fromJson(input: InputStream): ExportedConfig? {
        return try {
            input.use { stream ->
                val parsed = configExportJson.decodeFromStream(ExportedConfig.serializer(), stream)
                if (parsed.version in 0..CONFIG_VERSION) parsed else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 流式导入：用 JsonStreamReadEngine 按字段解析并增量写入 DataStore，不将整份配置加载进内存，支持任意大小文件。
     * 若文件头为 ZIP（含 [ZIP_CONFIG_ENTRY] + `podcasts/` 下原始音频），先解压音频再解析 JSON，避免大体积 Base64 撑爆堆内存。
     * @param isNestedImport 为 true 时表示由 [importZipBundle] 解压出的纯 JSON 再入队，不再做 ZIP 探测。
     */
    @Suppress("DEPRECATION")
    suspend fun importFromStream(
        context: Context,
        input: InputStream,
        runtime: ConfigExportImportRuntime,
        isNestedImport: Boolean = false,
        onProgress: (suspend (ConfigImportStage, Int) -> Unit)? = null,
    ): ConfigImportResult = withContext(Dispatchers.IO) {
        try {
            val streamForJson: InputStream = if (!isNestedImport) {
                val push = PushbackInputStream(BufferedInputStream(input, 65536), 8)
                val b0 = push.read()
                val b1 = push.read()
                when {
                    b0 == -1 -> push
                    b1 == -1 -> {
                        push.unread(b0)
                        push
                    }
                    b0 == 0x50 && b1 == 0x4B -> {
                        push.unread(b1)
                        push.unread(b0)
                        return@withContext importZipBundle(
                            context = context,
                            input = push,
                            runtime = runtime,
                            onProgress = onProgress,
                        )
                    }
                    else -> {
                        push.unread(b1)
                        push.unread(b0)
                        push
                    }
                }
            } else {
                input
            }
            val deps = runtime.streamDependencies(context, onProgress)
            InputStreamReader(streamForJson, Charsets.UTF_8).use { reader ->
                val applied = parseAndApplyConfigImportStream(
                    JsonStreamReadEngine(reader.buffered()),
                    deps,
                )
                if (!applied.success) return@withContext applied
                val converted = convertStoresAfterConfigImport(onProgress)
                if (!converted) ConfigImportResult.Failed else applied
            }
        } catch (_: Exception) {
            ConfigImportResult.Failed
        }
    }

    /**
     * 写入完成后走 [VersionAwareMigrationEngine] 同一套 step（重检、转换、清理旧数据）。
     * 导入弹窗在此阶段才进入 90–99%，清理完成后才 100%。
     */
    private suspend fun convertStoresAfterConfigImport(
        onProgress: (suspend (ConfigImportStage, Int) -> Unit)?,
    ): Boolean {
        val progress = ConfigImportProgressReporter(onProgress)
        progress.report(ConfigImportStage.CONVERT, 90)
        val engine = ProcessHooksGraph.runtime?.migrationEngine
        if (engine == null) {
            Log.e(TAG_EXPORT, "convertStoresAfterConfigImport: migrationEngine 未初始化")
            return false
        }
        val result = engine.runAfterConfigImport { enginePercent, _ ->
            progress.report(
                ConfigImportStage.CONVERT,
                ConfigImportProgressReporter.convertPercent(enginePercent),
            )
        }
        val ok = result is MigrationRunResult.Succeeded || result is MigrationRunResult.NothingToDo
        if (!ok) {
            Log.e(TAG_EXPORT, "convertStoresAfterConfigImport: $result")
            return false
        }
        FeedCoverLoadCoordinator.notifyImportCompleted()
        progress.report(ConfigImportStage.FINISH, 100)
        return true
    }

    /**
     * 导入 ZIP：先写入 `podcasts/` 下原始音频，再解析 [ZIP_CONFIG_ENTRY] 为 JSON（不含 Base64 播客块）。
     */
    private suspend fun importZipBundle(
        context: Context,
        input: InputStream,
        runtime: ConfigExportImportRuntime,
        onProgress: (suspend (ConfigImportStage, Int) -> Unit)? = null,
    ): ConfigImportResult {
        val cfgFile = File.createTempFile("lightspot_cfg_", ".json", context.cacheDir)
        val progressReporter = ConfigImportProgressReporter(onProgress)
        return try {
            progressReporter.report(ConfigImportStage.DECOMPRESS, 5)
            var hasConfig = false
            var unzipBytes = 0L
            var lastProgressBytes = 0L
            ZipInputStream(BufferedInputStream(input, 65536)).use { zis ->
                val buf = ByteArray(COPY_BUFFER_SIZE)
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val rawName = entry.name.replace('\\', '/')
                    if (!entry.isDirectory && rawName.startsWith("podcasts/")) {
                        val outFile = File(context.filesDir, rawName)
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var n = zis.read(buf)
                            while (n > 0) {
                                fos.write(buf, 0, n)
                                unzipBytes += n
                                n = zis.read(buf)
                            }
                        }
                        yield()
                    } else if (!entry.isDirectory && (rawName == ZIP_CONFIG_ENTRY || rawName.endsWith("/$ZIP_CONFIG_ENTRY"))) {
                        FileOutputStream(cfgFile).use { fos ->
                            var n = zis.read(buf)
                            while (n > 0) {
                                fos.write(buf, 0, n)
                                unzipBytes += n
                                n = zis.read(buf)
                            }
                        }
                        hasConfig = true
                    } else if (!entry.isDirectory) {
                        var n = zis.read(buf)
                        while (n > 0) {
                            unzipBytes += n
                            n = zis.read(buf)
                        }
                    }
                    if (unzipBytes - lastProgressBytes >= 512 * 1024) {
                        lastProgressBytes = unzipBytes
                        val pct = 5 + (10.0 * (1.0 - 1.0 / (1.0 + unzipBytes / (8.0 * 1024 * 1024)))).toInt()
                        progressReporter.report(ConfigImportStage.DECOMPRESS, pct.coerceAtMost(15))
                    }
                    entry = zis.nextEntry
                }
            }
            if (unzipBytes > 0L) {
                val pct = 5 + (10.0 * (1.0 - 1.0 / (1.0 + unzipBytes / (8.0 * 1024 * 1024)))).toInt()
                progressReporter.report(ConfigImportStage.DECOMPRESS, pct.coerceAtMost(15))
            }
            if (!hasConfig || !cfgFile.isFile || cfgFile.length() == 0L) {
                Log.e(TAG_EXPORT, "importZipBundle: ZIP 内缺少或空的 $ZIP_CONFIG_ENTRY")
                return ConfigImportResult.Failed
            }
            importFromStream(
                context = context,
                input = FileInputStream(cfgFile),
                runtime = runtime,
                isNestedImport = true,
                onProgress = { stage, percent -> progressReporter.report(stage, percent) },
            )
        } catch (e: Exception) {
            Log.e(TAG_EXPORT, "importZipBundle failed", e)
            ConfigImportResult.Failed
        } finally {
            kotlin.runCatching { cfgFile.delete() }
        }
    }

    suspend fun exportToDownloads(
        context: Context,
        config: ExportedConfig,
        imageCacheDataStore: ImageCacheDataStore,
        feedRepository: FeedRepository,
        onProgress: (suspend (ConfigExportStage, Int) -> Unit)? = null,
    ): String? = ConfigExportMedia.exportToDownloads(
        context, config, imageCacheDataStore, feedRepository, onProgress,
    )

    suspend fun backfillCoverImagesForFavorites(
        feedRepository: FeedRepository,
        imageCacheDataStore: ImageCacheDataStore,
        favoritesDataStore: FavoritesDataStore,
    ) = ConfigExportImages.backfillCoverImagesForFavorites(
        feedRepository, imageCacheDataStore, favoritesDataStore,
    )

    fun sumExportablePodcastAudioBytes(context: Context, list: List<PodcastEntry>?): Long =
        ConfigExportImages.sumExportablePodcastAudioBytes(context, list)

    fun shouldUseForegroundGuardForExport(context: Context, config: ExportedConfig): Boolean =
        ConfigExportImages.shouldUseForegroundGuardForExport(context, config)

    private suspend fun exportInboxTriageForConfig(ds: InboxTriageDataStore): ExportedInboxTriage? {
        val done = ds.triageDoneLinksFlow.first()
        val snapshot = ds.loadHomeDisplaySnapshot()
        val rules = runCatching { ds.getUserRules() }.getOrNull()
        val listMode = ds.getHomeListMode()
        val labels = ds.loadTriageLabelsForExport()
        if (done.isEmpty() && snapshot == null && labels.isEmpty() &&
            listMode != HomeFeedListMode.AI &&
            rules?.merges.isNullOrEmpty() && rules?.ignoredSurgeTopics.isNullOrEmpty() &&
            rules?.followedHeapTitles.isNullOrEmpty() && rules?.memberPlacements.isNullOrEmpty() &&
            rules?.lockedHeapTitles.isNullOrEmpty()
        ) {
            return null
        }
        return ExportedInboxTriage(
            doneLinks = done.toList(),
            buckets = snapshot?.buckets?.takeIf { it.isNotEmpty() },
            anomalyAlerts = snapshot?.anomalyAlertsOrEmpty?.takeIf { it.isNotEmpty() },
            heapMergeRules = rules?.merges?.takeIf { it.isNotEmpty() },
            ignoredSurgeTopics = rules?.ignoredSurgeTopics?.takeIf { it.isNotEmpty() },
            ignoredSurgeSeeds = rules?.ignoredSurgeSeeds?.takeIf { it.isNotEmpty() },
            followedHeapTitles = rules?.followedHeapTitles?.takeIf { it.isNotEmpty() },
            memberPlacements = rules?.memberPlacements?.takeIf { it.isNotEmpty() },
            lockedHeapTitles = rules?.lockedHeapTitles?.takeIf { it.isNotEmpty() },
            heaps = snapshot?.heapsOrEmpty?.takeIf { it.isNotEmpty() },
            homeListMode = listMode.exportValue(),
            labelByLink = labels.takeIf { it.isNotEmpty() },
        )
    }
}
