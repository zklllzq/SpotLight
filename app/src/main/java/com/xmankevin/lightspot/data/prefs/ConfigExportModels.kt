package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.Serializable

import kotlinx.serialization.SerialName
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 导出配置 JSON 结构，含版本号以支持前向兼容。
 */
@Serializable
data class ExportedConfig(
    @SerialName("version") val version: Int = CONFIG_VERSION,
    /**
     * 导入分派用 schema（1.4.9.03+ 导出顶层同时写 `version` 与 `schema_version`，同值）。
     * 旧包只有 `version`：整包解码路径本字段落默认值，鉴权仍以 [version] 为准；流式导入两键任一命中即写 state.version。
     */
    @SerialName("schema_version") val schemaVersion: Int = version,
    @SerialName("favorite_links") val favoriteLinks: List<String> = emptyList(),
    @SerialName("favorite_articles") val favoriteArticles: List<ExportedFavoriteArticle>? = null,
    @SerialName("rss_sources") val rssSources: List<RssSourceEntry> = emptyList(),
    @SerialName("deepseek_api_key") val deepseekApiKey: String = "",
    @SerialName("show_original_by_link") val showOriginalByLink: Map<String, Boolean>? = null,
    @SerialName("image_cache_data") val imageCacheData: Map<String, String>? = null,
    @SerialName("favorite_auto_summaries") val favoriteAutoSummaries: Map<String, ExportedFavoriteAutoSummary>? = null,
    @SerialName("search_history") val searchHistory: List<ExportedSearchHistoryEntry>? = null,
    @SerialName("tag_to_topic") val tagToTopic: Map<String, String>? = null,
    @SerialName("custom_topics") val customTopics: List<String>? = null,
    @SerialName("hidden_tags") val hiddenTags: List<String>? = null,
    @SerialName("tag_rename_aliases") val tagRenameAliases: Map<String, String>? = null,
    @SerialName("llm_settings") val llmSettings: ExportedLlmSettings? = null,
    /** 本地 AI 速览（link -> 条目）；持久化于应用数据目录；导入时与本地按 link 合并 */
    @SerialName("article_insights") val articleInsights: Map<String, ArticleInsight>? = null,
    /** 预向量化维度（与 Embedding 模型一致）；仅导出收藏文章对应的向量，供 AI 搜索导入后快速响应 */
    @SerialName("vector_store_dim") val vectorStoreDim: Int? = null,
    @SerialName("vector_store_entries") val vectorStoreEntries: Map<String, List<Float>>? = null,
    /** 已向量化的 link 集合，用于卡片展示「向量化」标签及导入后恢复 */
    @SerialName("vectorized_links") val vectorizedLinks: List<String>? = null,
    /** 已完成增强预向量化的 link 集合，导入后恢复以避免重复增强 */
    @SerialName("enhanced_links") val enhancedLinks: List<String>? = null,
    /** 播客设置：风格、脚本长度、语音、倍速、音频格式 */
    @SerialName("podcast_settings") val podcastSettings: ExportedPodcastSettings? = null,
    @SerialName("model_choice_podcast") val modelChoicePodcast: String? = null,
    @SerialName("model_choice_podcast_tts") val modelChoicePodcastTts: String? = null,
    @SerialName("volc_engine_api_key") val volcEngineApiKey: String? = null,
    @SerialName("volc_engine_app_id") val volcEngineAppId: String? = null,
    @SerialName("volc_engine_access_key") val volcEngineAccessKey: String? = null,
    @SerialName("volc_engine_instance_id") val volcEngineInstanceId: String? = null,
    /** 收藏的播客（播客卡片收藏 isFavorite 或关联已收藏文章 isFavoriteLinked），均参与导入/导出且不受 7 天自动清理。
     *  条目为完整 [PodcastEntry]：含 script/rounds/audioFilePath，以及每日/话题播客的取材元数据
     *  [PodcastEntry.topicSourceCutoffEpochMs]、[PodcastEntry.topicSourceNames]（纯加法字段，旧包缺失时为 null）。 */
    @SerialName("favorite_podcasts") val favoritePodcasts: List<PodcastEntry>? = null,
    /**
     * 收藏播客本地音频：key 为播客 [PodcastEntry.id]，value 为音频文件 Base64（与 [favorite_podcasts] 中 audioFilePath 对应）。
     * 流式导出时由 [writeExportToStream] 从 [Context.filesDir] 读取写入，保证脚本/字幕/轮次与音频一并迁移。
     */
    @SerialName("podcast_audio_b64") val podcastAudioB64: Map<String, String>? = null,
    /** 资讯正文自动缓存：`OFF` / `WLAN_ONLY` / `ALWAYS`（与 [ArticleAutoCacheMode.name] 一致）。 */
    @SerialName("article_auto_cache_mode") val articleAutoCacheMode: String? = null,
    // 以下为 1.4.5.09.Fix 新增导入/导出项（纯加法，不抬高 version；旧版导入会跳过未知键、不被覆盖）。
    /** 稍后阅读：条目映射 + AI 整理顺序 + 上次整理时间。 */
    @SerialName("read_later") val readLater: ExportedReadLater? = null,
    /** 不感兴趣：link -> 标记时间戳（ms）；兼容旧包。 */
    @SerialName("not_interested") val notInterested: Map<String, Long>? = null,
    /** 不感兴趣完整 metadata（1.4.6.14+ 纯加法）。 */
    @SerialName("not_interested_entries") val notInterestedEntries: Map<String, ExportedNotInterestedEntry>? = null,
    /** 不感兴趣资讯 [FeedItem] 快照（link -> 项）；导入后恢复标题/时间/封面，避免仅 link 占位（1970）。 */
    @SerialName("not_interested_feed_snapshots") val notInterestedFeedSnapshots: Map<String, FeedItem>? = null,
    /** 不感兴趣独立向量库维度；与主库 [vectorStoreDim] 分开。 */
    @SerialName("not_interested_vector_store_dim") val notInterestedVectorStoreDim: Int? = null,
    /** 不感兴趣独立向量库全部条目；导入写回不感兴趣库，不写主库。 */
    @SerialName("not_interested_vector_store_entries") val notInterestedVectorStoreEntries: Map<String, List<Float>>? = null,
    /** AI 分流桶：已分流 link 集合 + 首页三组展示快照（buckets）。 */
    @SerialName("inbox_triage") val inboxTriage: ExportedInboxTriage? = null,
    /** 读者 AI 画像快照（纯加法字段）。 */
    @SerialName("ai_user_profile") val aiUserProfile: ExportedAiUserProfile? = null,
    /** 画像自动刷新频率：debounce / daily cap 档位（1.4.6.19+）；不含当日 auto 计数。 */
    @SerialName("ai_profile_refresh_settings") val aiProfileRefreshSettings: ExportedAiProfileRefreshSettings? = null,
    /** 推理任务历史：任务记录列表（含概况详情，不含执行日志）。 */
    @SerialName("inference_task_history") val inferenceTaskHistory: List<InferenceTaskRecord>? = null,
    /** 全部已读状态（含未收藏）：link -> 已读时间戳（ms）。 */
    @SerialName("read_links") val readLinks: Map<String, Long>? = null,
    /** 收藏文章正文 block 缓存（含 inline 小 SVG 与 sidecar key 引用）。 */
    @SerialName("favorite_article_block_cache") val favoriteArticleBlockCache: Map<String, ExportedArticleBlockCacheEntry>? = null,
    /** 大 SVG sidecar：sidecarKey -> Base64(UTF-8 markup)。 */
    @SerialName("favorite_svg_sidecar_data") val favoriteSvgSidecarData: Map<String, String>? = null,
    /** SVG 光栅缓存（可选）：rasterCacheKey -> Base64(PNG)。 */
    @SerialName("svg_raster_cache_data") val svgRasterCacheData: Map<String, String>? = null,
    /** 收藏文章视频封面侧车：link -> 元数据（与 [ArticleVideoCoverCacheEntry] 对齐）。 */
    @SerialName("favorite_video_cover_cache") val favoriteVideoCoverCache: Map<String, ExportedVideoCoverCacheEntry>? = null,
    /** 视频封面 Coil 像素：diskCacheKey -> Base64(图片字节)。 */
    @SerialName("video_cover_image_cache_data") val videoCoverImageCacheData: Map<String, String>? = null,
    /** 液态玻璃全局开关（1.4.7.01+ 纯加法，不抬高 CONFIG_VERSION；旧包缺失为 null，导入跳过）。 */
    @SerialName("liquid_glass_enabled") val liquidGlassEnabled: Boolean? = null,
    /** HDR 显示总开关（1.4.7.09+ 纯加法，不抬高 CONFIG_VERSION；旧包缺失为 null，导入跳过）。 */
    @SerialName("hdr_display_enabled") val hdrDisplayEnabled: Boolean? = null,
    /** 累计使用时长（毫秒）。纯加法字段；旧包缺失为 null，导入保留本机。 */
    @SerialName("app_usage_duration_ms") val appUsageDurationMs: Long? = null,
)

/** 收藏文章 block 缓存导出条目（与 [ArticleBlockCacheEntry] 对齐，字段可选以兼容旧包）。 */
@Serializable
data class ExportedArticleBlockCacheEntry(
    @SerialName("block_json") val blockJson: String,
    @SerialName("block_version") val blockVersion: Int = 1,
    @SerialName("normalize_status") val normalizeStatus: String = "SUCCESS",
    @SerialName("is_full_text_version") val isFullTextVersion: Boolean = false,
    @SerialName("content_source") val contentSource: String = "cache_unknown",
    @SerialName("quality_score") val qualityScore: Int = 0,
) {
    fun toEntry(): ArticleBlockCacheEntry = ArticleBlockCacheEntry(
        blockJson = blockJson,
        blockVersion = blockVersion,
        normalizeStatus = normalizeStatus,
        isFullTextVersion = isFullTextVersion,
        contentSource = contentSource,
        qualityScore = qualityScore,
    )

    companion object {
        fun from(entry: ArticleBlockCacheEntry): ExportedArticleBlockCacheEntry = ExportedArticleBlockCacheEntry(
            blockJson = entry.blockJson,
            blockVersion = entry.blockVersion,
            normalizeStatus = entry.normalizeStatus,
            isFullTextVersion = entry.isFullTextVersion,
            contentSource = entry.contentSource,
            qualityScore = entry.qualityScore,
        )
    }
}

/** 不感兴趣导出条目（1.4.6.14+）。 */
@Serializable
data class ExportedNotInterestedEntry(
    @SerialName("marked_at") val markedAtMillis: Long,
    @SerialName("reason_types") val reasonTypes: List<String> = emptyList(),
    @SerialName("note") val note: String = "",
) {
    fun toEntry(link: String): NotInterestedEntry = NotInterestedEntry(
        link = link,
        markedAtMillis = markedAtMillis,
        reasonTypes = reasonTypes.mapNotNull { name ->
            runCatching { NotInterestedReasonType.valueOf(name) }.getOrNull()
        }.toSet().ifEmpty { NotInterestedReasonType.LEGACY_DEFAULT },
        note = note,
    )

    companion object {
        fun from(entry: NotInterestedEntry): ExportedNotInterestedEntry = ExportedNotInterestedEntry(
            markedAtMillis = entry.markedAtMillis,
            reasonTypes = entry.reasonTypes.map { it.name },
            note = entry.note,
        )
    }
}

/** 稍后阅读导出：与 [ReadLaterDataStore] 三个键一一对应。 */
@Serializable
data class ExportedReadLater(
    @SerialName("entries") val entries: Map<String, ReadLaterEntry> = emptyMap(),
    @SerialName("ordered_links") val orderedLinks: List<String> = emptyList(),
    @SerialName("last_organize_at") val lastOrganizeAt: Long = 0L
)

/**
 * AI 分流导出（与 [InboxTriageDataStore] 用户可迁移的键一一对应）。旧包 `reasons` 字段导入时忽略。
 * 不导出：运行中标记、候选集指纹（派生，导入后按新资讯重算）。
 */
@Serializable
data class ExportedInboxTriage(
    @SerialName("done_links") val doneLinks: List<String> = emptyList(),
    @SerialName("buckets") val buckets: Map<String, List<FeedItem>>? = null,
    /** 与分流同次异常提醒；旧导出包无此字段时为 null。 */
    @SerialName("anomaly_alerts") val anomalyAlerts: List<AnomalyAlert>? = null,
    @SerialName("heap_merge_rules") val heapMergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>? = null,
    @SerialName("ignored_surge_topics") val ignoredSurgeTopics: List<String>? = null,
    /** 忽略骤增时记下的规则原话：组名 → 原话。旧包缺失为 null，导入时保留本地。 */
    @SerialName("ignored_surge_seeds") val ignoredSurgeSeeds: Map<String, String>? = null,
    /** 分流关注的组名。旧包缺失为 null，导入时保留本地。 */
    @SerialName("followed_heap_titles") val followedHeapTitles: List<String>? = null,
    /** 用户换组。旧包缺失为 null，导入时保留本地。 */
    @SerialName("member_placements") val memberPlacements: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement>? = null,
    /** 用户手写并锁住的组名。旧包缺失为 null，导入时保留本地。 */
    @SerialName("locked_heap_titles") val lockedHeapTitles: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle>? = null,
    /** 分组：组名 + 组内篇目与档位（1.4.9.07+ 纯加法）。旧包缺失为 null，导入时本地分组原样保留。 */
    @SerialName("heaps") val heaps: List<InboxTriageHeapRecord>? = null,
    /** 首页列表模式 `ai` / `ordinary`（1.4.9.07+ 纯加法）。旧包缺失为 null，导入跳过。 */
    @SerialName("home_list_mode") val homeListMode: String? = null,
    /** link → NOW / LATER / SKIP，阅读画像记分流档位用（1.4.9.07+ 纯加法）。 */
    @SerialName("label_by_link") val labelByLink: Map<String, String>? = null,
)

/** 读者 AI 画像导出（与 [AiUserProfile] 对齐）。 */
@Serializable
data class ExportedAiUserProfile(
    @SerialName("reader_summary") val readerSummary: String = "",
    @SerialName("top_follow_topics") val topFollowTopics: List<String> = emptyList(),
    @SerialName("top_follow_tags") val topFollowTags: List<String> = emptyList(),
    @SerialName("not_interested_themes") val notInterestedThemes: List<String> = emptyList(),
    @SerialName("not_interested_sample_titles") val notInterestedSampleTitles: List<String> = emptyList(),
    @SerialName("follow_topic_count") val followTopicCount: Int = 0,
    @SerialName("follow_tag_mapping_count") val followTagMappingCount: Int = 0,
    @SerialName("not_interested_link_count") val notInterestedLinkCount: Int = 0,
    @SerialName("not_interested_vector_count") val notInterestedVectorCount: Int = 0,
    @SerialName("generated_at_millis") val generatedAtMillis: Long = 0L,
    @SerialName("profile_version") val profileVersion: Int = 1,
    @SerialName("follow_layer_synced_at_millis") val followLayerSyncedAtMillis: Long = 0L,
    @SerialName("follow_layer_diff_hint") val followLayerDiffHint: String = "",
    @SerialName("reading_facts") val readingFacts: List<ExportedReadingFact>? = null,
    @SerialName("reading_facts_updated_at_millis") val readingFactsUpdatedAtMillis: Long = 0L,
    @SerialName("reading_insight_snapshots") val readingInsightSnapshots: List<ReadingInsightSnapshot>? = null,
) {
    fun toProfile(): AiUserProfile = AiUserProfile(
        readerSummary = readerSummary,
        topFollowTopics = topFollowTopics,
        topFollowTags = topFollowTags,
        notInterestedThemes = notInterestedThemes,
        notInterestedSampleTitles = notInterestedSampleTitles,
        followTopicCount = followTopicCount,
        followTagMappingCount = followTagMappingCount,
        notInterestedLinkCount = notInterestedLinkCount,
        notInterestedVectorCount = notInterestedVectorCount,
        generatedAtMillis = generatedAtMillis,
        profileVersion = profileVersion,
        followLayerSyncedAtMillis = followLayerSyncedAtMillis,
        followLayerDiffHint = followLayerDiffHint,
        readingFacts = readingFacts.orEmpty().map { it.toRecord() },
        readingFactsUpdatedAtMillis = readingFactsUpdatedAtMillis,
        readingInsightSnapshots = readingInsightSnapshots.orEmpty(),
    )

    companion object {
        fun from(profile: AiUserProfile): ExportedAiUserProfile = ExportedAiUserProfile(
            readerSummary = profile.readerSummary,
            topFollowTopics = profile.topFollowTopics,
            topFollowTags = profile.topFollowTags,
            notInterestedThemes = profile.notInterestedThemes,
            notInterestedSampleTitles = profile.notInterestedSampleTitles,
            followTopicCount = profile.followTopicCount,
            followTagMappingCount = profile.followTagMappingCount,
            notInterestedLinkCount = profile.notInterestedLinkCount,
            notInterestedVectorCount = profile.notInterestedVectorCount,
            generatedAtMillis = profile.generatedAtMillis,
            profileVersion = profile.profileVersion,
            followLayerSyncedAtMillis = profile.followLayerSyncedAtMillis,
            followLayerDiffHint = profile.followLayerDiffHint,
            readingFacts = profile.readingFacts.map { ExportedReadingFact.from(it) }.takeIf { it.isNotEmpty() },
            readingFactsUpdatedAtMillis = profile.readingFactsUpdatedAtMillis,
            readingInsightSnapshots = profile.readingInsightSnapshots.takeIf { it.isNotEmpty() },
        )
    }
}

/** 画像自动刷新频率导出（与 [AiProfileSettingsSnapshot] 档位对齐；不含当日 auto 计数）。 */
@Serializable
data class ExportedAiProfileRefreshSettings(
    @SerialName("debounce_tier") val debounceTier: String,
    @SerialName("daily_cap_tier") val dailyCapTier: String,
) {
    companion object {
        fun from(snapshot: AiProfileSettingsSnapshot): ExportedAiProfileRefreshSettings =
            ExportedAiProfileRefreshSettings(
                debounceTier = snapshot.debounceTier.name,
                dailyCapTier = snapshot.dailyCapTier.name,
            )
    }
}

@Serializable
data class ExportedReadingFact(
    @SerialName("link") val link: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("source") val source: String = "",
    @SerialName("peer_match_text") val peerMatchText: String = "",
    @SerialName("last_read_at_millis") val lastReadAtMillis: Long = 0L,
    @SerialName("total_dwell_ms") val totalDwellMs: Long = 0L,
    @SerialName("word_count") val wordCount: Int = 0,
    @SerialName("engagement_ratio") val engagementRatio: Float = 0f,
    @SerialName("triage_label") val triageLabel: String? = null,
) {
    fun toRecord(): com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord {
        val label = when (triageLabel?.uppercase()) {
            "NOW" -> com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.NOW
            "LATER" -> com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.LATER
            "SKIP" -> com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.SKIP
            else -> com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.UNKNOWN
        }
        return com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord(
            link = link,
            title = title,
            source = source,
            peerMatchText = peerMatchText,
            lastReadAtMillis = lastReadAtMillis,
            totalDwellMs = totalDwellMs,
            wordCount = wordCount,
            engagementRatio = engagementRatio,
            triageLabel = label,
        )
    }

    companion object {
        fun from(record: com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord): ExportedReadingFact {
            val label = when (record.triageLabel) {
                com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.NOW -> "NOW"
                com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.LATER -> "LATER"
                com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.SKIP -> "SKIP"
                com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead.UNKNOWN -> null
            }
            return ExportedReadingFact(
                link = record.link,
                title = record.title,
                source = record.source,
                peerMatchText = record.peerMatchText,
                lastReadAtMillis = record.lastReadAtMillis,
                totalDwellMs = record.totalDwellMs,
                wordCount = record.wordCount,
                engagementRatio = record.engagementRatio,
                triageLabel = label,
            )
        }
    }
}

/** 播客设置导出：风格、脚本长度、语音、倍速；audio_format 仅作导入兼容保留，应用内已固定为 MP3/端侧 M4A 不再支持设置。 */
@Serializable
data class ExportedPodcastSettings(
    @SerialName("default_style") val defaultStyle: String = "dual_dialogue",
    @SerialName("script_length_tier") val scriptLengthTier: String = "standard",
    @SerialName("article_script_length_tier") val articleScriptLengthTier: String = "standard",
    @SerialName("daily_script_length_tier") val dailyScriptLengthTier: String = "standard",
    @SerialName("topic_script_length_tier") val topicScriptLengthTier: String = "standard",
    @SerialName("voice_id") val voiceId: String = "",
    @SerialName("playback_speed") val playbackSpeed: Float = 1.0f,
    @SerialName("audio_format") val audioFormat: String = "mp3",
    @SerialName("progress_memory_enabled") val progressMemoryEnabled: Boolean = true,
    @SerialName("auto_continue_playback") val autoContinuePlayback: Boolean = true,
    // 播客生成策略只在调试包导出；正式包为 null，不写进文件。
    @SerialName("cloud_inference_debug_mode") val cloudInferenceDebugMode: String? = null,
    // 四.2：切歌淡化时长（整秒）。可选字段，旧包缺失时为 null 走默认值。
    @SerialName("track_crossfade_duration_seconds") val trackCrossfadeDurationSeconds: Int? = null,
    @SerialName("bgm_volume_percent") val bgmVolumePercent: Int? = null,
)

/** 端侧大模型设置导出：模型选择值 + 开关值；导入时覆盖对应设置。 */
@Serializable
data class ExportedLlmSettings(
    @SerialName("model_choice_multi_summary") val modelChoiceMultiSummary: String? = null,
    @SerialName("model_choice_favorite_summary") val modelChoiceFavoriteSummary: String? = null,
    @SerialName("model_choice_translation") val modelChoiceTranslation: String? = null,
    @SerialName("model_choice_topic_classify") val modelChoiceTopicClassify: String? = null,
    @SerialName("model_choice_semantic_search") val modelChoiceSemanticSearch: String? = null,
    @SerialName("model_choice_podcast") val modelChoicePodcast: String? = null,
    @SerialName("model_choice_podcast_tts") val modelChoicePodcastTts: String? = null,
    /** 1.4.3.05 起已移除 Lookahead；旧备份可含此字段，导入时忽略。 */
    @SerialName("use_lookahead") val useLookahead: Boolean? = null,
    /** 各能力 model_choice_capability_*；1.4.3+ */
    @SerialName("capability_model_choices") val capabilityModelChoices: Map<String, String>? = null,
    /** 各能力 forced_level_capability_*；1.4.3+；1.4.6.17 起五档 schema=5 */
    @SerialName("capability_forced_levels") val capabilityForcedLevels: Map<String, Int>? = null,
    @SerialName("capability_forced_level_schema") val capabilityForcedLevelSchema: Int? = null,
    /** 各能力 cloud_model_capability_*：deepseek-v4-pro / deepseek-v4-flash；1.4.7.02+ */
    @SerialName("capability_cloud_models") val capabilityCloudModels: Map<String, String>? = null,
    /** 向量化后端：auto / opencl / cpu（导入时 vulkan 归 opencl、旧 npu 归 cpu） */
    @SerialName("embedding_backend_mode") val embeddingBackendMode: String? = null,
    /** 1.4.4.01：后台预加载并尽量常驻 Main/Embedding；默认 true，缺省按 true。 */
    @SerialName("model_residency_enabled") val modelResidencyEnabled: Boolean? = null,
    /** 「前台继续预向量化」开关；默认 false，缺省按 false。 */
    @SerialName("prevec_foreground_allowed") val preVecForegroundAllowed: Boolean? = null,
    /** 已废弃：导入时忽略 */
    @SerialName("debug_forced_level") val debugForcedLevel: Int? = null,
    /** 已废弃：导入时忽略 */
    @SerialName("custom_level_order") val customLevelOrder: List<Int>? = null
)

/** 搜索历史关键词导出条目：用于个人配置导入/导出；导入时完全覆盖已有搜索历史。 */
@Serializable
data class ExportedSearchHistoryEntry(
    @SerialName("keyword") val keyword: String = "",
    @SerialName("timestamp") val timestamp: Long = 0L
)

@Serializable
data class RssSourceEntry(
    @SerialName("url") val url: String,
    @SerialName("name") val name: String
)

/**
 * 已收藏文章缓存条目：用于导入/导出，含已读、收藏、标题、封面、正文、译文及当前展示原文/译文状态。
 * 收藏内容的译文（translated_title、translated_body）已支持导出与导入。
 * 已读状态与 show_original 仅对收藏文章导出/导入；已读但未收藏的不导出已读，未收藏的不导出 show_original。
 */
@Serializable
data class ExportedFavoriteArticle(
    @SerialName("link") val link: String,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("title") val title: String = "",
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("image_urls") val imageUrls: List<String> = emptyList(),
    @SerialName("description") val description: String? = null,
    @SerialName("description_html") val descriptionHtml: String? = null,
    @SerialName("pub_date") val pubDate: String = "",
    @SerialName("source") val source: String = "",
    @SerialName("translated_title") val translatedTitle: String? = null,
    @SerialName("translated_body") val translatedBody: String? = null,
    @SerialName("translated_generated_at") val translatedGeneratedAt: Long? = null,
    @SerialName("show_original") val showOriginal: Boolean = true,
    /** 列表卡片标题是否显示原文（仅对有译文的收藏文章导出/导入） */
    @SerialName("show_original_title_in_list") val showOriginalTitleInList: Boolean? = null
)

/** 收藏自动摘要导出条目：一句话总结 + 标签 + 生成时间 + 失败类型 */
@Serializable
data class ExportedFavoriteAutoSummary(
    @SerialName("summary") val oneLineSummary: String = "",
    @SerialName("tags") val tags: List<String> = emptyList(),
    @SerialName("generated_at") val generatedAt: Long = 0L,
    @SerialName("last_failure_type") val lastFailureType: String = "NONE"
)
