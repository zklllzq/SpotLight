package com.xmankevin.lightspot.data.prefs

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.json.stream.decode
import com.xmankevin.lightspot.data.cache.ArticleVideoCoverCacheHelper
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.parseHomeFeedListMode
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.FeedSource
import com.xmankevin.lightspot.data.prefs.core.ConfigImportResult
import com.xmankevin.lightspot.data.prefs.core.ExportableStoreRegistry
import com.xmankevin.lightspot.data.prefs.core.SchemaDispatch
import java.io.File
import kotlinx.coroutines.flow.first

internal fun ConfigImportStreamState.isLinkInImportPackage(link: String): Boolean =
    link in favoriteLinksMutable || link in importedFavoriteArticleLinks

internal suspend fun importFavoriteArticleDuringStream(
    art: ExportedFavoriteArticle,
    state: ConfigImportStreamState,
    deps: ConfigImportStreamDependencies,
    progress: ConfigImportProgressReporter,
) {
    if (art.isRead) deps.content.readLinksDataStore.addRead(art.link)
    deps.content.showOriginalDataStore.setShowOriginal(art.link, art.showOriginal)
    if (!art.translatedTitle.isNullOrBlank() && art.showOriginalTitleInList != null) {
        deps.content.showOriginalTitleInListDataStore.setShowOriginalTitleInList(art.link, art.showOriginalTitleInList)
    }
    if (!art.translatedTitle.isNullOrBlank() && !art.translatedBody.isNullOrBlank()) {
        val transGenAt = art.translatedGeneratedAt?.takeIf { it > 0L } ?: state.now
        deps.content.feedRepository.saveTranslationCache(art.link, art.translatedTitle, art.translatedBody, transGenAt)
    }
    val imageUrlList = art.imageUrls.ifEmpty { art.coverImageUrl?.let { listOf(it) } ?: emptyList() }
    val feedItem = FeedItem(
        title = art.title.ifBlank { art.link },
        link = art.link,
        description = art.description.orEmpty(),
        pubDate = art.pubDate,
        source = art.source.ifBlank { "导入" },
        imageUrl = art.coverImageUrl ?: imageUrlList.firstOrNull(),
        imageUrls = imageUrlList,
        descriptionHtml = art.descriptionHtml,
    )
    deps.content.feedRepository.mergeFeedItemsToCache(listOf(feedItem))
    state.importedFavoriteArticleLinks.add(art.link)
    collectFavoriteImageUrlsFromFeedItems(listOf(feedItem)).forEach { url ->
        state.importedFavoriteArticleImageUrls.add(url)
    }
    progress.coStep()
}

internal data class ConfigImportStreamState(
    var version: Int = CONFIG_VERSION,
    var deepseekApiKey: String = "",
    val importedFavoriteArticleLinks: MutableSet<String> = mutableSetOf(),
    val importedFavoriteArticleImageUrls: MutableSet<String> = mutableSetOf(),
    val importedNotInterestedFeedImageUrls: MutableSet<String> = mutableSetOf(),
    var now: Long = System.currentTimeMillis(),
    var skippedUnknownStores: Int = 0,
    var hadImageData: Boolean = false,
    var importedLlmSettings: ExportedLlmSettings? = null,
    var importedVectorStoreDim: Int? = null,
    val importedImageCacheUrls: MutableSet<String> = mutableSetOf(),
    val rssSourcesList: MutableList<RssSourceEntry> = mutableListOf(),
    val favoriteLinksMutable: MutableList<String> = mutableListOf(),
    val showOriginalByLinkMap: MutableMap<String, Boolean> = mutableMapOf(),
    val importedTagToTopicMap: MutableMap<String, String> = mutableMapOf(),
    val importedCustomTopicsSet: MutableSet<String> = mutableSetOf(),
    val importedHiddenTagsSet: MutableSet<String> = mutableSetOf(),
    val importedTagRenameAliasesMap: MutableMap<String, String> = mutableMapOf(),
    val readLaterEntries: MutableMap<String, ReadLaterEntry> = mutableMapOf(),
    var readLaterOrderedLinks: List<String> = emptyList(),
    var readLaterLastOrganizeAt: Long = 0L,
    val inboxDoneLinks: MutableList<String> = mutableListOf(),
    val inboxBuckets: MutableMap<String, List<FeedItem>> = mutableMapOf(),
    val inboxAnomalyAlerts: MutableList<AnomalyAlert> = mutableListOf(),
    var inboxHeapMergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>? = null,
    var inboxIgnoredSurgeTopics: List<String>? = null,
    var inboxIgnoredSurgeSeeds: Map<String, String>? = null,
    var inboxFollowedHeapTitles: List<String>? = null,
    var inboxMemberPlacements: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement>? = null,
    var inboxLockedHeapTitles: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle>? = null,
    var inboxHeaps: List<InboxTriageHeapRecord>? = null,
    var inboxListMode: String? = null,
    var inboxLabelByLink: Map<String, String>? = null,
    val notInterestedFeedSnapshots: MutableMap<String, FeedItem> = mutableMapOf(),
    val allowedSidecarKeysFromBlockCache: MutableSet<String> = mutableSetOf(),
    val allowedVideoCoverDiskKeysFromImport: MutableSet<String> = mutableSetOf(),
    var importedPodcastSettings: ExportedPodcastSettings? = null,
    var importedModelChoicePodcast: String? = null,
    var importedModelChoicePodcastTts: String? = null,
    var importedVolcEngineApiKey: String? = null,
    var importedVolcEngineAppId: String? = null,
    var importedVolcEngineAccessKey: String? = null,
    var importedVolcEngineInstanceId: String? = null,
    /** favorite_podcasts 流式导入：id -> audioFilePath，元数据已 save 至 PodcastDataStore。 */
    val importedFavoritePodcastAudioPaths: MutableMap<String, String> = mutableMapOf(),
    /** podcast_audio_b64 已暂存至 cache 目录，仅存 id 列表。 */
    val stagedPodcastAudioIds: MutableSet<String> = mutableSetOf(),
    var importedArticleAutoCacheMode: String? = null,
    var importedLiquidGlassEnabled: Boolean? = null,
    var importedHdrDisplayEnabled: Boolean? = null,
    var importedAppUsageDurationMs: Long? = null,
    var importedAiUserProfile: ExportedAiUserProfile? = null,
    var importedAiProfileRefreshSettings: ExportedAiProfileRefreshSettings? = null,
)

/** 内容类 store（资讯 / 收藏 / 已读 / RSS / 展示偏好 / 稍后读 / 不感兴趣 / HDR 开关）。 */
internal class ConfigImportContentStores(
    val favoritesDataStore: FavoritesDataStore,
    val readLinksDataStore: ReadLinksDataStore,
    val rssSourceDataStore: RssSourceDataStore,
    val showOriginalDataStore: ShowOriginalDataStore,
    val showOriginalTitleInListDataStore: ShowOriginalTitleInListDataStore,
    val feedRepository: FeedRepository,
    val imageCacheDataStore: ImageCacheDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val searchHistoryDataStore: SearchHistoryDataStore,
    val articleAutoCacheSettingsDataStore: ArticleAutoCacheSettingsDataStore,
    val readLaterDataStore: ReadLaterDataStore? = null,
    val notInterestedDataStore: NotInterestedDataStore? = null,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore? = null,
    val hdrDisplaySettingsDataStore: HdrDisplaySettingsDataStore? = null,
)

/** AI 类 store（云端 key / 主题分类 / 端侧设置 / 速览 / 向量 / 分流 / 推理历史 / 画像）。 */
internal class ConfigImportAiStores(
    val deepSeekDataStore: DeepSeekDataStore,
    val topicClassificationDataStore: TopicClassificationDataStore,
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val vectorStore: VectorStore? = null,
    val notInterestedVectorStore: VectorStore? = null,
    val vectorizedLinksDataStore: VectorizedLinksDataStore? = null,
    val inboxTriageDataStore: InboxTriageDataStore? = null,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore? = null,
    val aiUserProfileDataStore: AiUserProfileDataStore? = null,
    val aiProfileSettingsDataStore: AiProfileSettingsDataStore? = null,
)

/** 播客类 store。 */
internal class ConfigImportPodcastStores(
    val podcastSettingsDataStore: PodcastSettingsDataStore,
    val volcEngineTtsDataStore: VolcEngineTtsDataStore,
    val podcastDataStore: PodcastDataStore,
)

/** 流式导入依赖：三组按领域分开的 store + 环境；调用方直接走 `deps.content.xxx` / `deps.ai.xxx` / `deps.podcast.xxx`。 */
internal class ConfigImportStreamDependencies(
    val context: Context,
    val content: ConfigImportContentStores,
    val ai: ConfigImportAiStores,
    val podcast: ConfigImportPodcastStores,
    val usageDuration: com.xmankevin.lightspot.data.usage.AppUsageDurationRuntime? = null,
    val onProgress: (suspend (ConfigImportStage, Int) -> Unit)? = null,
)

internal suspend fun parseAndApplyConfigImportStream(
    jsonReader: JsonStreamReadEngine,
    deps: ConfigImportStreamDependencies,
): ConfigImportResult {
    deleteConfigImportStaging(deps.context)
    val state = ConfigImportStreamState(now = System.currentTimeMillis())
    val progress = ConfigImportProgressReporter(deps.onProgress)
    progress.report(ConfigImportStage.PARSE, 10)
    val registry = ConfigImportStoreRegistry.registry
    jsonReader.beginObject()
    while (jsonReader.hasNext()) {
        val name = jsonReader.nextName()
        val handler = registry.handlerFor(name)
        if (handler != null) {
            handler.apply(jsonReader, deps, state, progress)
        } else {
            if (!registry.isKnownTopLevelKey(name)) state.skippedUnknownStores++
            jsonReader.skipValue()
        }
    }
    jsonReader.endObject()

    if (ExportableStoreRegistry.dispatchSchemaVersion(state.version, CONFIG_VERSION) != SchemaDispatch.Current) {
        deleteConfigImportStaging(deps.context)
        return ConfigImportResult.Failed
    }

    try {
    progress.report(ConfigImportStage.APPLY, 76)
    // 端侧大模型设置：导入时覆盖
    state.importedLlmSettings?.let { llm ->
        val llmStore = deps.ai.onDeviceLlmDataStore
        llm.modelChoiceMultiSummary?.let { llmStore.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, it) }
        llm.modelChoiceFavoriteSummary?.let { llmStore.setModelChoiceForCapability(AiCapability.FAVORITE_SUMMARY, it) }
        llm.modelChoiceTranslation?.let { llmStore.setModelChoiceForCapability(AiCapability.TRANSLATION, it) }
        llm.modelChoiceTopicClassify?.let { llmStore.setModelChoiceForCapability(AiCapability.AI_TOPIC_CLASSIFY, it) }
        llm.modelChoiceSemanticSearch?.let { llmStore.setModelChoiceForCapability(AiCapability.SEMANTIC_SEARCH, it) }
        // 旧版播客文本/语音两档已合并为一个能力：两字段都在时语音档覆盖文本档（原先后写覆盖的口径）。
        (llm.modelChoicePodcastTts ?: llm.modelChoicePodcast)?.let {
            llmStore.setModelChoiceForCapability(AiCapability.PODCAST, it)
        }
        llm.capabilityModelChoices?.let { choices ->
            ConfigImportLegacyCapabilityKeys.normalizeLegacyCapabilityModelChoices(choices).forEach { (key, choice) ->
                AiCapability.fromKey(key)?.let { cap -> deps.ai.onDeviceLlmDataStore.setModelChoiceForCapability(cap, choice) }
            }
        }
        llm.capabilityForcedLevels?.let { levels ->
            ConfigImportLegacyCapabilityKeys.normalizeImportedCapabilityForcedLevels(levels, llm.capabilityForcedLevelSchema)
                .forEach { (key, level) ->
                    AiCapability.fromKey(key)?.let { cap -> deps.ai.onDeviceLlmDataStore.setForcedLevelForCapability(cap, level) }
                }
        }
        llm.capabilityCloudModels?.let { models ->
            models.forEach { (key, modelId) ->
                AiCapability.fromKey(key)?.let { cap ->
                    deps.ai.onDeviceLlmDataStore.setCloudModelForCapability(cap, modelId)
                }
            }
        }
        llm.embeddingBackendMode?.let { deps.ai.onDeviceLlmDataStore.setEmbeddingBackendMode(it) }
        llm.modelResidencyEnabled?.let { deps.ai.onDeviceLlmDataStore.setModelResidencyEnabled(it) }
        llm.preVecForegroundAllowed?.let { deps.ai.onDeviceLlmDataStore.setPreVecForegroundAllowed(it) }
    }
    (state.importedModelChoicePodcastTts ?: state.importedModelChoicePodcast)?.let {
        deps.ai.onDeviceLlmDataStore.setModelChoiceForCapability(AiCapability.PODCAST, it)
    }

    state.importedPodcastSettings?.let { ps ->
        ConfigExportImport.applyImportedPodcastSettings(deps.podcast.podcastSettingsDataStore, ps)
    }
    val importedVolc = state.importedVolcEngineApiKey
        ?: state.importedVolcEngineAppId
        ?: state.importedVolcEngineAccessKey
        ?: state.importedVolcEngineInstanceId
    if (importedVolc != null) {
        deps.podcast.volcEngineTtsDataStore.setAccount(
            com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore.SavedAccount(
                apiKey = state.importedVolcEngineApiKey ?: deps.podcast.volcEngineTtsDataStore.getApiKey(),
                appId = state.importedVolcEngineAppId ?: deps.podcast.volcEngineTtsDataStore.getAppId(),
                accessKey = state.importedVolcEngineAccessKey ?: deps.podcast.volcEngineTtsDataStore.getAccessKey(),
                instanceId = state.importedVolcEngineInstanceId ?: deps.podcast.volcEngineTtsDataStore.getInstanceId(),
            ),
        )
    }
    val podcastAudioStaging = configImportStagingDir(deps.context, CONFIG_IMPORT_PODCAST_AUDIO_STAGING)
    state.importedFavoritePodcastAudioPaths.forEach { (id, rel) ->
        if (id !in state.stagedPodcastAudioIds) return@forEach
        val target = File(deps.context.filesDir, rel)
        val ok = decodeStagedConfigImportBase64ToFile(podcastAudioStaging, id, target)
        if (!ok) {
            Log.e(TAG_EXPORT, "导入播客音频失败 id=$id path=$rel")
        }
        progress.tickApply()
    }
    state.importedArticleAutoCacheMode?.let { raw ->
        deps.content.articleAutoCacheSettingsDataStore.setArticleAutoCacheMode(ArticleAutoCacheMode.fromStorage(raw))
    }
    state.importedHdrDisplayEnabled?.let { enabled ->
        deps.content.hdrDisplaySettingsDataStore?.setHdrDisplayEnabled(enabled)
    }
    deps.usageDuration?.applyImportedDuration(state.importedAppUsageDurationMs)

    if (state.importedTagToTopicMap.isNotEmpty()) {
        val current = deps.ai.topicClassificationDataStore.getTagToTopic()
        deps.ai.topicClassificationDataStore.setTagToTopic(state.importedTagToTopicMap + current)
    }
    if (state.importedCustomTopicsSet.isNotEmpty()) {
        val current = deps.ai.topicClassificationDataStore.getCustomTopics()
        deps.ai.topicClassificationDataStore.setCustomTopics(current + state.importedCustomTopicsSet)
    }
    if (state.importedHiddenTagsSet.isNotEmpty()) {
        val current = deps.ai.topicClassificationDataStore.getHiddenTags()
        deps.ai.topicClassificationDataStore.setHiddenTags(current + state.importedHiddenTagsSet)
    }
    if (state.importedTagRenameAliasesMap.isNotEmpty()) {
        val current = deps.ai.topicClassificationDataStore.getTagRenameAliases()
        deps.ai.topicClassificationDataStore.setTagRenameAliases(state.importedTagRenameAliasesMap + current)
    }

    deps.content.rssSourceDataStore.setSources(state.rssSourcesList.map { FeedSource(it.url, it.name) })
    if (state.deepseekApiKey.isNotBlank()) deps.ai.deepSeekDataStore.setApiKey(state.deepseekApiKey)

    // 收藏与相关数据与本地互补（合并），功能设置项为覆盖；导入的 favorite_links + articles 与本地已有收藏取并集。
    val existingFavorites = deps.content.favoritesDataStore.getFavoriteLinks()
    val importedFavoriteLinks = (state.favoriteLinksMutable + state.importedFavoriteArticleLinks).toSet()
    val favoriteLinks = existingFavorites + importedFavoriteLinks
    deps.content.favoritesDataStore.setFavoriteLinks(favoriteLinks)

    val sidecarStore = deps.content.feedRepository.svgMarkupSidecarStore()
    forEachStagedConfigImportUtf8File(
        configImportStagingDir(deps.context, CONFIG_IMPORT_SVG_SIDECAR_STAGING),
        state.allowedSidecarKeysFromBlockCache,
    ) { key, markup ->
        if (markup.isNotBlank()) sidecarStore.importEntry(key, markup)
    }
    val videoCoverStaging = configImportStagingDir(deps.context, CONFIG_IMPORT_VIDEO_COVER_IMAGE_STAGING)
    if (videoCoverStaging.isDirectory) {
        for (file in videoCoverStaging.listFiles().orEmpty()) {
            if (!file.isFile) continue
            val diskKey = file.bufferedReader().use { it.readLine() } ?: continue
            if (diskKey !in state.allowedVideoCoverDiskKeysFromImport) continue
            val temp = File(deps.context.cacheDir, "config_import_cover_${file.name}.tmp")
            val decoded = runCatching {
                decodeConfigImportStagedBase64FileToFile(file, temp)
            }.getOrDefault(false)
            if (decoded) {
                ArticleVideoCoverCacheHelper.importCoverImageFromFile(deps.context, diskKey, temp)
            }
            temp.delete()
        }
    }
    // article_insights / vector_store_entries 等已在 JSON 解析阶段逐条落盘

    if (state.showOriginalByLinkMap.isNotEmpty()) {
        val onlyFavorites = state.showOriginalByLinkMap.filterKeys { it in favoriteLinks }
        if (onlyFavorites.isNotEmpty()) deps.content.showOriginalDataStore.setShowOriginalMap(onlyFavorites)
    }

    // 1.4.5.09.Fix 新增导入项：与本地合并（不删除本地原有数据）。
    if (state.readLaterEntries.isNotEmpty() || state.readLaterOrderedLinks.isNotEmpty()) {
        deps.content.readLaterDataStore?.let { ds ->
            val mergedEntries = ds.getAll() + state.readLaterEntries
            val mergedOrder = (ds.orderedLinksFlow.first() + state.readLaterOrderedLinks).distinct()
            val lastOrganize = maxOf(ds.lastOrganizeAtFlow.first(), state.readLaterLastOrganizeAt)
            ds.replaceAllForImport(mergedEntries, mergedOrder, lastOrganize)
        }
    }
    if (state.inboxDoneLinks.isNotEmpty() ||
        state.inboxBuckets.isNotEmpty() ||
        state.inboxAnomalyAlerts.isNotEmpty() ||
        state.inboxHeapMergeRules != null ||
        state.inboxIgnoredSurgeTopics != null ||
        state.inboxIgnoredSurgeSeeds != null ||
        state.inboxFollowedHeapTitles != null ||
        state.inboxMemberPlacements != null ||
        state.inboxLockedHeapTitles != null ||
        state.inboxHeaps != null ||
        state.inboxListMode != null ||
        state.inboxLabelByLink != null
    ) {
        deps.ai.inboxTriageDataStore?.let { ds ->
            val snapshot = when {
                state.inboxBuckets.isNotEmpty() || state.inboxAnomalyAlerts.isNotEmpty() ->
                    InboxTriageHomeSnapshot(
                        buckets = state.inboxBuckets.toMap(),
                        anomalyAlerts = state.inboxAnomalyAlerts.toList().takeIf { it.isNotEmpty() },
                    )
                else -> null
            }
            val importedRules =
                if (state.inboxHeapMergeRules != null || state.inboxIgnoredSurgeTopics != null ||
                    state.inboxFollowedHeapTitles != null || state.inboxMemberPlacements != null ||
                    state.inboxLockedHeapTitles != null || state.inboxIgnoredSurgeSeeds != null
                ) {
                    val local = ds.getUserRules()
                    com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy.inboxUserRulesFromImport(
                        local = local,
                        merges = state.inboxHeapMergeRules,
                        ignoredSurgeTopics = state.inboxIgnoredSurgeTopics,
                        followedHeapTitles = state.inboxFollowedHeapTitles,
                        memberPlacements = state.inboxMemberPlacements,
                        lockedHeapTitles = state.inboxLockedHeapTitles,
                        ignoredSurgeSeeds = state.inboxIgnoredSurgeSeeds,
                    )
                } else {
                    null
                }
            ds.replaceAllForImport(
                doneLinks = state.inboxDoneLinks.toSet(),
                snapshot = snapshot,
                userRules = importedRules,
                importedHeaps = state.inboxHeaps,
                listMode = state.inboxListMode?.let(::parseHomeFeedListMode),
                labelByLink = state.inboxLabelByLink,
            )
        }
    }
    state.importedAiUserProfile?.let { exp ->
        deps.ai.aiUserProfileDataStore?.mergeImported(exp.toProfile())
    }
    state.importedAiProfileRefreshSettings?.let { settings ->
        deps.ai.aiProfileSettingsDataStore?.applyImportedRefreshSettings(settings)
    }
    applyImportedNotInterestedFeedSnapshots(
        feedRepository = deps.content.feedRepository,
        snapshotStore = deps.content.notInterestedFeedItemSnapshotStore,
        notInterestedDataStore = deps.content.notInterestedDataStore,
        importedSnapshots = state.notInterestedFeedSnapshots,
    )
    if (state.importedImageCacheUrls.isNotEmpty()) {
        val allowedUrls = buildImageCacheImportAllowedUrls(
            favoriteArticleImageUrls = state.importedFavoriteArticleImageUrls,
            notInterestedFeedImageUrls = state.importedNotInterestedFeedImageUrls,
            notInterestedFeedSnapshots = state.notInterestedFeedSnapshots,
        )
        var deleted = 0
        state.importedImageCacheUrls.forEach { url ->
            if (url !in allowedUrls) {
                deps.content.imageCacheDataStore.delete(url)
                deleted++
            }
        }
        // v14810 bug5：导入保留的封面字节已在仓库 → 登记 repositoryCached，首屏禁网命中
        state.importedImageCacheUrls
            .filter { it in allowedUrls }
            .forEach { url ->
                com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator.notifyRepositoryPersisted(url)
            }
        Log.i(
            TAG_EXPORT,
            "import image_cache kept=${state.importedImageCacheUrls.size - deleted} deleted=$deleted " +
                "niSnapshotUrls=${state.importedNotInterestedFeedImageUrls.size} niMap=${state.notInterestedFeedSnapshots.size}",
        )
    }
    runCatching {
        deps.content.notInterestedDataStore?.let { ds ->
            NotInterestedVectorRepository.migrateFromMainVectorStoreForLinks(ds.getNotInterestedLinks())
        }
    }
    progress.report(ConfigImportStage.APPLY, 89)
    return ConfigImportResult.ok(state.skippedUnknownStores)
    } finally {
        deleteConfigImportStaging(deps.context)
    }
}
