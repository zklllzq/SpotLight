package com.xmankevin.lightspot.core.migration

import android.content.Context
import android.os.storage.StorageManager
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.migration.ArticleBlockEmbedMigration
import com.xmankevin.lightspot.data.migration.ArticleBlockSvgImageMigration
import com.xmankevin.lightspot.data.migration.ArticleContentConversion
import com.xmankevin.lightspot.data.migration.MigrationScheduleResidue
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.DebugAiCapabilityResetPolicy
import com.xmankevin.lightspot.data.prefs.hasLegacyNpuKeys
import com.xmankevin.lightspot.data.prefs.removeLegacyNpuKeys
import com.xmankevin.lightspot.data.prefs.NativeArticleObservability
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

object LightSpotMigrationFactory {
    private const val UPGRADE_PREFS = "upgrade_migration"
    internal const val MIGRATION_PREFS = "lightspot_migration"
    private const val KEY_DCS = "dcs_formatter_v2_refreshed"
    private const val KEY_PACKED = "packed_vector_index_v1"
    private const val KEY_MNN = "mnn_cache_migrated"
    private const val KEY_NOT_INTERESTED = "not_interested_vector_migrated_from_main_v1"
    private const val KEY_FAVORITE_TAGS = "favorite_tags_sanitized_14715_v2"

    /**
     * @param v14903Stores 1.4.9.03 步骤所需 store，由装配点构造注入（步骤内不得直读 `AppContainer.`）。
     */
    fun createEngine(
        context: Context,
        v14903Stores: LightSpotV14903MigrationStores,
        bootstrapFailed: () -> Boolean,
        originVersion: () -> Int,
        bootstrapSource: () -> MigrationBootstrapSource,
    ): VersionAwareMigrationEngine {
        val ctx = context.applicationContext
        val registry = LightSpotMigrationManifest.registry()
        val store = MigrationVersionStore(
            backend = FileMigrationSlotBackend.from(context),
            watermarkBackend = PrefsLedgerWatermarkBackend.from(context),
            manifestFingerprint = registry.manifestFingerprint(),
            stepSchemaVersions = registry.stepIds().associateWith { 1 },
        )
        return VersionAwareMigrationEngine(
            registry = registry,
            store = store,
            steps = steps(context, v14903Stores),
            targetVersionProvider = { LightSpotMigrationManifest.targetVersion() },
            originVersion = originVersion,
            bootstrapSource = bootstrapSource,
            bootstrapFailed = bootstrapFailed,
            scope = VersionAwareMigrationEngine.createProcessScope(),
            availableBytes = { allocatableFilesDirBytes(ctx) },
            spaceBudgetBytes = { isolationSpaceBudgetBytes(ctx) },
            onTerminalGc = { MigrationQuarantine.gc(ctx) },
        )
    }

    fun steps(context: Context, v14903Stores: LightSpotV14903MigrationStores): Map<String, MigrationStep> {
        val ctx = context.applicationContext
        return listOf(
            mnnCache(ctx),
            translationShards(ctx),
            articleBlocks(ctx),
            eventCards(ctx),
            svgImages(ctx),
            dcsSidecars(ctx),
            packedIndex(ctx),
            flagStep(ctx, "not_interested_vectors_v14807", "不感兴趣向量副本", MIGRATION_PREFS, KEY_NOT_INTERESTED, reinspectWhenFromBelowBaseline = true) {
                val links = AppContainer.notInterestedDataStore.getNotInterestedLinks()
                NotInterestedVectorRepository.migrateFromMainVectorStoreForLinks(links)
            },
            object : MigrationStep {
                override val id = "podcast_settings_v14807"
                override val label = "初始化播客与语音"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = AppContainer.podcastSettingsDataStore.needsV14807SettingsMigration()
                    val importRescan = context.fromVersion < LightSpotMigrationManifest.TARGET_BASELINE
                    return StepInspection(needs || importRescan, if (needs || importRescan) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    PodcastSettingsDataStore(ctx).defaultStyle.first()
                    VolcEngineTtsDataStore(ctx).apiKey.first()
                    AppContainer.podcastSettingsDataStore.normalizePodcastTtsToSystemOnly()
                    AppContainer.podcastSettingsDataStore.migrateTrackCrossfadeDurationToWholeSecondsIfNeeded()
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
            object : MigrationStep {
                override val id = "inference_history_v14807"
                override val label = "整理推理历史"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = AppContainer.inferenceTaskHistoryDataStore.needsEngineOwnedMigrations()
                    val importRescan = context.fromVersion < LightSpotMigrationManifest.TARGET_BASELINE
                    return StepInspection(needs || importRescan, if (needs || importRescan) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    AppContainer.inferenceTaskHistoryDataStore.migrateAndPruneExecutionDetailCache()
                    AppContainer.inferenceTaskHistoryDataStore.migrateStaleHybridModelPipelineLabels()
                    AppContainer.inferenceTaskHistoryDataStore.migrateStaleHybridPodcastBackend()
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
            object : MigrationStep {
                override val id = "ondevice_llm_store_v14807"
                override val label = "整理端侧模型配置"
                override suspend fun inspect(context: MigrationStepContext): StepInspection {
                    val needs = AppContainer.onDeviceLlmDataStore.needsEngineOwnedMigrations()
                    val importRescan = context.fromVersion < LightSpotMigrationManifest.TARGET_BASELINE
                    return StepInspection(needs || importRescan, if (needs || importRescan) 1 else 0)
                }
                override suspend fun execute(
                    context: MigrationStepContext,
                    checkpoint: String?,
                    reporter: MigrationReporter,
                ): StepExecuteResult {
                    context.assertWriterLease(context.runId)
                    AppContainer.onDeviceLlmDataStore.applyEngineOwnedMigrations()
                    reporter.onUnits(1)
                    return StepExecuteResult(completedUnits = 0)
                }
            },
            flagStep(ctx, "favorite_tags_v14807", "整理收藏标签", MIGRATION_PREFS, KEY_FAVORITE_TAGS, reinspectWhenFromBelowBaseline = true) {
                val all = AppContainer.favoriteAutoSummaryDataStore.getAll()
                val updated = all.mapValues { (_, entry) ->
                    entry.copy(tags = FavoriteTagCharset.sanitizeStoredTags(entry.tags))
                }
                if (updated != all) {
                    AppContainer.favoriteAutoSummaryDataStore.setAll(updated)
                }
            },
            flagStep(ctx, "inbox_list_mode_v14902", "首页列表模式记忆", MIGRATION_PREFS, "inbox_list_mode_v14902") {},
            flagStep(ctx, "inbox_heap_snapshot_v14902", "分流堆快照", MIGRATION_PREFS, "inbox_heap_snapshot_v14902") {},
            flagStep(ctx, "anomaly_read_v14902", "异常块已读", MIGRATION_PREFS, "anomaly_read_v14902") {},
            PodcastPositionMigrationStep.fromStores(
                { AppContainer.podcastDataStore.getAll().first().associate { it.id to it.lastPlaybackPositionMs } },
                AppContainer.podcastPlaybackPositionStore,
            ),
            flagStep(
                ctx,
                "debug_ai_capability_reset_v14807",
                "调试能力复位",
                MIGRATION_PREFS,
                DebugAiCapabilityResetPolicy.MIGRATION_KEY,
            ) {
                if (DebugAiCapabilityResetPolicy.shouldReset(
                        BuildConfig.DEBUG,
                        BuildConfig.VERSION_CODE,
                        alreadyMigrated = false,
                    )
                ) {
                    run {
                        AiCapability.entries.forEach { capability: AiCapability ->
                            AppContainer.onDeviceLlmDataStore.setModelChoiceForCapability(
                                capability,
                                DebugAiCapabilityResetPolicy.targetChoice(),
                            )
                        }
                    }
                }
            },
        ).plus(LightSpotV14903Migration.steps(v14903Stores))
            .plus(LightSpotV14904Migration.steps())
            .plus(LightSpotV14905Migration.steps())
            .plus(LightSpotV14906Migration.steps())
            .plus(
                LightSpotV14907Migration.steps(
                    needsRecompute = {
                        AppContainer.aiUserProfileDataStore.readingDepthNeedsRecompute()
                    },
                    recompute = {
                        AppContainer.aiUserProfileDataStore.recomputeStoredReadingDepth()
                    },
                    hasLegacyNpuHistoryLabels = {
                        AppContainer.inferenceTaskHistoryDataStore.hasLegacyNpuLabels()
                    },
                    rewriteLegacyNpuHistoryLabels = {
                        AppContainer.inferenceTaskHistoryDataStore.rewriteLegacyNpuLabels()
                    },
                    hasLegacyNpuKeys = {
                        AppContainer.onDeviceLlmDataStore.hasLegacyNpuKeys()
                    },
                    removeLegacyNpuKeys = {
                        AppContainer.onDeviceLlmDataStore.removeLegacyNpuKeys()
                    },
                    heapMembersNeedReorder = {
                        AppContainer.coldStartFeed.firstScreenInboxHeapsNeedReorder() || run {
                            val store = AppContainer.inboxTriageDataStore
                            store.loadHomeHeapRecords().isNotEmpty() &&
                                store.heapMembersNeedReorder(AppContainer.feedRepository.getCachedOnly())
                        }
                    },
                    reorderHeapMembers = {
                        AppContainer.inboxTriageDataStore.reorderHeapMembers(AppContainer.feedRepository.getCachedOnly()) +
                            AppContainer.coldStartFeed.reorderFirstScreenInboxHeapMembers()
                    },
                    mergeRulesNeedTitles = {
                        run {
                            val store = AppContainer.inboxTriageDataStore
                            store.mergeRulesNeedTitles() ||
                                AppContainer.coldStartFeed.firstScreenMergeRulesNeedTitles(store.getUserRules().merges)
                        }
                    },
                    fillMergeRuleTitles = {
                        val store = AppContainer.inboxTriageDataStore
                        store.fillMergeRuleTitles() +
                            AppContainer.coldStartFeed.fillFirstScreenMergeRuleTitles(store.getUserRules().merges)
                    },
                ),
            )
            .plus(LightSpotV14909Migration.wiredSteps())
            .plus(LightSpotV14910Migration.steps())
            .plus(
                dcsSidecars(
                    ctx,
                    stepId = LightSpotV15015Migration.DCS_SIDECARS_STEP_ID,
                    watermarkKey = LightSpotV15015Migration.DCS_WATERMARK_KEY,
                ),
            )
            .plus(LightSpotV15016Migration.steps(ctx))
            .plus(LightSpotV15105Migration.steps(ctx))
            .plus(LightSpotV15106Migration.steps(ctx))
            .associateBy { it.id }
    }

    private fun mnnCache(ctx: Context) = object : MigrationStep {
        override val id = "mnn_cache_v14807"
        override val label = "迁移缓存"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val done = ctx.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_MNN, false)
            val mmap = File(ctx.cacheDir, "mmap")
            val prefix = File(ctx.cacheDir, "prefixcache")
            val summaries = File(ctx.filesDir, "article_summaries_v2")
            val needs = !done && (mmap.exists() || prefix.exists() || summaries.exists())
            return StepInspection(needs, if (needs) 1 else 0)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val mnnDataDir = File(ctx.filesDir, "mnn_data").apply { mkdirs() }
            val mmapSrc = File(ctx.cacheDir, "mmap")
            if (mmapSrc.exists()) {
                val mmapDst = File(mnnDataDir, "mmap")
                mmapDst.mkdirs()
                mmapSrc.copyRecursively(mmapDst, overwrite = true)
            }
            val prefixSrc = File(ctx.cacheDir, "prefixcache")
            if (prefixSrc.exists()) {
                prefixSrc.copyRecursively(File(mnnDataDir, "prefixcache"), overwrite = true)
            }
            reporter.onUnits(1)
            return StepExecuteResult(completedUnits = 0)
        }
        override suspend fun validate(context: MigrationStepContext): Boolean {
            val mmapSrc = File(ctx.cacheDir, "mmap")
            val prefixSrc = File(ctx.cacheDir, "prefixcache")
            val mmapDst = File(File(ctx.filesDir, "mnn_data"), "mmap")
            val prefixDst = File(File(ctx.filesDir, "mnn_data"), "prefixcache")
            if (mmapSrc.exists() && !mmapDst.exists()) return false
            if (prefixSrc.exists() && !prefixDst.exists()) return false
            return true
        }
        override suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) {
            MigrationQuarantine.isolateFile(ctx, File(ctx.cacheDir, "mmap"), "mmap")
            MigrationQuarantine.isolateFile(ctx, File(ctx.cacheDir, "prefixcache"), "prefixcache")
            MigrationQuarantine.isolateFile(ctx, File(ctx.filesDir, "article_summaries_v2"), "article_summaries_v2")
        }
        override suspend fun gcAfterCommit(context: MigrationStepContext) {
            MigrationQuarantine.gcNamed(ctx, "mmap")
            MigrationQuarantine.gcNamed(ctx, "prefixcache")
            MigrationQuarantine.gcNamed(ctx, "article_summaries_v2")
            ctx.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_MNN, true)
                .putBoolean("article_summaries_v2_purged", true)
                .commitMigrationWatermark()
        }
    }

    private fun translationShards(ctx: Context) = object : MigrationStep {
        override val id = "translation_shards_v14807"
        override val label = "整理译文存储"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val hasRoom = AppContainer.feedCacheStore.hasLegacyRoomDatabase()
            val hasIntegral = try {
                AppContainer.feedRepository.hasLegacyIntegralSideCaches()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MigrationEngineLog.warn("translation_shards inspect: legacy integral probe failed ${e.message}")
                false
            }
            return LegacyTranslationConversion.inspect(
                roomRowCount = if (hasRoom) 1 else 0,
                integralEntryCount = if (hasIntegral) 1 else 0,
            )
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val phase = checkpoint ?: "room"
            if (phase == "room") {
                AppContainer.feedCacheStore.importRoomTranslationsKeepingSource()
                reporter.onUnits(1)
                return StepExecuteResult(checkpoint = "integral", completedUnits = 1, done = false)
            }
            val feedLinks = AppContainer.feedRepository.getCachedOnly().map { it.link }.toSet()
            val favorites = AppContainer.favoritesDataStore.getFavoriteLinks()
            AppContainer.feedCacheStore.importLegacyIntegralTranslationsKeepingKeys(feedLinks + favorites)
            reporter.onUnits(1)
            return StepExecuteResult(checkpoint = "done", completedUnits = 1, done = true)
        }
        override suspend fun validate(context: MigrationStepContext): Boolean {
            val roomLinks = AppContainer.feedCacheStore.roomTranslationLinks()
            return LegacyTranslationConversion.validateTargets(roomLinks) { link ->
                AppContainer.feedCacheStore.getTranslationCache(link) != null
            }
        }
        override suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) {
            AppContainer.feedCacheStore.isolateLegacyRoomDatabase()
        }
        override suspend fun gcAfterCommit(context: MigrationStepContext) {
            MigrationQuarantine.gcNamed(ctx, "lightspot.db")
            MigrationQuarantine.gcNamed(ctx, "lightspot.db-wal")
            MigrationQuarantine.gcNamed(ctx, "lightspot.db-shm")
            AppContainer.feedCacheStore.clearLegacyIntegralKeysAfterValidation()
        }
    }

    private fun articleBlocks(ctx: Context) = object : MigrationStep {
        override val id = "article_blocks_v14807"
        override val label = "准备正文块"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val remaining = pendingArticleBlockLinks()
            return StepInspection(remaining.isNotEmpty(), remaining.size)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            if (!AppContainer.nativeArticleDataStore.isMigrationWorkerEnabled()) {
                return StepExecuteResult(done = true)
            }
            val remaining = pendingArticleBlockLinks()
            val batch = ArticleBatchCheckpoint.nextLinks(remaining, ArticleBatchCheckpoint.decode(checkpoint))
            var converted = 0
            for (link in batch) {
                val item = AppContainer.feedRepository.getCachedOnly().firstOrNull { it.link == link }
                    ?.let { AppContainer.feedRepository.withDescriptionHtml(it) } ?: continue
                val entry = ArticleContentConversion.toCacheEntry(item) ?: continue
                AppContainer.feedRepository.saveArticleBlockCache(link, entry)
                NativeArticleObservability.recordMigrateSuccess()
                converted++
                reporter.onUnits(1)
            }
            val last = batch.lastOrNull()
            val done = remaining.isEmpty() ||
                (batch.isNotEmpty() && ArticleBatchCheckpoint.isComplete(batch.size))
            if (done) {
                ctx.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean("article_block_migration_done", true).commitMigrationWatermark()
            }
            return StepExecuteResult(
                checkpoint = ArticleBatchCheckpoint.encode(last),
                completedUnits = converted,
                done = done,
            )
        }
        override suspend fun validate(context: MigrationStepContext): Boolean {
            return pendingArticleBlockLinks().isEmpty() ||
                !AppContainer.nativeArticleDataStore.isMigrationWorkerEnabled()
        }
        override suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) {
            MigrationScheduleResidue.clearArticleContent(ctx)
        }
        private suspend fun pendingArticleBlockLinks(): List<String> {
            val existing = AppContainer.feedRepository.getArticleBlockCacheMap()
            // 资讯列表条目不带 RSS 正文 HTML，按 link 补回后再判断能否转正文块。
            val candidates = AppContainer.feedRepository.getCachedOnly().filter { it.link !in existing }
            return AppContainer.feedRepository.withDescriptionHtml(candidates)
                .filter { item ->
                    item.descriptionHtml?.isNotBlank() == true &&
                        runCatching { ArticleContentConversion.toCacheEntry(item) != null }
                            .getOrDefault(false)
                }
                .map { it.link }
        }
    }

    private fun eventCards(ctx: Context) = object : MigrationStep {
        override val id = "event_cards_v14807"
        override val label = "升级日程卡片"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val remaining = pendingEventLinks()
            return StepInspection(remaining.isNotEmpty(), remaining.size)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val remaining = pendingEventLinks()
            val batch = ArticleBatchCheckpoint.nextLinks(remaining, ArticleBatchCheckpoint.decode(checkpoint))
            val map = AppContainer.feedRepository.getArticleBlockCacheMap()
            for (link in batch) {
                val entry = map[link] ?: continue
                if (entry.blockJson.isBlank() || !ArticleBlockEmbedMigration.needsUpgrade(entry.blockJson)) continue
                val upgrade = ArticleBlockJson.upgradeFromJson(entry.blockJson)
                if (upgrade.changed) {
                    AppContainer.feedRepository.saveArticleBlockCache(
                        link,
                        entry.copy(blockJson = ArticleBlockJson.toJson(upgrade.blocks)),
                    )
                }
                reporter.onUnits(1)
            }
            val last = batch.lastOrNull()
            val done = remaining.isEmpty() ||
                (batch.isNotEmpty() && ArticleBatchCheckpoint.isComplete(batch.size))
            if (done) {
                ctx.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean("event_card_native_migration_v1_done", true).commitMigrationWatermark()
            }
            return StepExecuteResult(
                checkpoint = ArticleBatchCheckpoint.encode(last),
                completedUnits = batch.size,
                done = done,
            )
        }
        override suspend fun validate(context: MigrationStepContext): Boolean = pendingEventLinks().isEmpty()
        override suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) {
            MigrationScheduleResidue.clearEventCards(ctx)
        }
        private suspend fun pendingEventLinks(): List<String> {
            return AppContainer.feedRepository.getArticleBlockCacheMap()
                .filter { (_, entry) ->
                    entry.blockJson.isNotBlank() && ArticleBlockEmbedMigration.needsUpgrade(entry.blockJson)
                }
                .keys
                .sorted()
        }
    }

    private fun svgImages(ctx: Context) = object : MigrationStep {
        override val id = "svg_images_v14807"
        override val label = "升级 SVG 插图"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val remaining = pendingSvgLinks()
            return StepInspection(remaining.isNotEmpty(), remaining.size)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val remaining = pendingSvgLinks()
            val batch = ArticleBatchCheckpoint.nextLinks(remaining, ArticleBatchCheckpoint.decode(checkpoint))
            val sidecar = AppContainer.feedRepository.svgMarkupSidecarStore()
            val map = AppContainer.feedRepository.getArticleBlockCacheMap()
            for (link in batch) {
                val entry = map[link] ?: continue
                if (entry.blockJson.isBlank()) continue
                if (!ArticleBlockSvgImageMigration.mayNeedSidecarUpgrade(entry.blockJson)) continue
                val raw = ArticleBlockJson.fromJsonWithoutUpgrade(entry.blockJson)
                val upgrade = ArticleBlockSvgImageMigration.upgradeBlocks(raw) { block ->
                    ArticleBlockSidecarPersistence.resolveSvgMarkup(block, sidecar)
                }
                if (upgrade.changed) {
                    AppContainer.feedRepository.saveArticleBlockCache(
                        link,
                        entry.copy(blockJson = ArticleBlockJson.toJson(upgrade.blocks)),
                    )
                }
                reporter.onUnits(1)
            }
            val last = batch.lastOrNull()
            val done = remaining.isEmpty() ||
                (batch.isNotEmpty() && ArticleBatchCheckpoint.isComplete(batch.size))
            if (done) {
                ctx.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean("svg_image_block_migration_v1_done", true).commitMigrationWatermark()
            }
            return StepExecuteResult(
                checkpoint = ArticleBatchCheckpoint.encode(last),
                completedUnits = batch.size,
                done = done,
            )
        }
        override suspend fun validate(context: MigrationStepContext): Boolean = pendingSvgLinks().isEmpty()
        override suspend fun cleanup(context: MigrationStepContext, reporter: MigrationReporter) {
            MigrationScheduleResidue.clearSvgImages(ctx)
        }
        private suspend fun pendingSvgLinks(): List<String> {
            return AppContainer.feedRepository.getArticleBlockCacheMap()
                .filter { (_, entry) ->
                    entry.blockJson.isNotBlank() &&
                        ArticleBlockSvgImageMigration.mayNeedSidecarUpgrade(entry.blockJson)
                }
                .keys
                .sorted()
        }
    }

    private fun dcsSidecars(
        ctx: Context,
        stepId: String = "dcs_sidecars_v14807",
        watermarkKey: String = KEY_DCS,
    ) = object : MigrationStep {
        override val id = stepId
        override val label = "刷新展示文案"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val dirty = LightSpotDcsSidecarRefresh.countDirtyDcs(AppContainer.feedRepository, context.fromVersion)
            return StepInspection(dirty > 0, dirty)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            val written = LightSpotDcsSidecarRefresh.refreshDisplayCopySidecarsV2(
                AppContainer.feedRepository,
                context.fromVersion,
                reporter,
            )
            if (written <= 0) reporter.onUnits(1)
            return StepExecuteResult(completedUnits = 0)
        }
        override suspend fun gcAfterCommit(context: MigrationStepContext) {
            ctx.getSharedPreferences(UPGRADE_PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(watermarkKey, true).commitMigrationWatermark()
        }
    }

    private fun packedIndex(ctx: Context) = object : MigrationStep {
        override val id = "packed_index_v14807"
        override val label = "建立搜索索引"
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val needs = AppContainer.packedVectors.packedIndexesNeedRebuildForUpgrade()
            return StepInspection(needs, if (needs) 1 else 0)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            AppContainer.packedVectors.rebuildPackedVectorIndexesForUpgrade()
            reporter.onUnits(1)
            return StepExecuteResult(completedUnits = 0)
        }
        override suspend fun gcAfterCommit(context: MigrationStepContext) {
            ctx.getSharedPreferences(UPGRADE_PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PACKED, true).commitMigrationWatermark()
        }
    }

    private fun allocatableFilesDirBytes(ctx: Context): Long {
        return runCatching {
            val sm = ctx.getSystemService(StorageManager::class.java)
            sm.getAllocatableBytes(sm.getUuidForPath(ctx.filesDir))
        }.getOrElse { ctx.filesDir.usableSpace }
    }

    private fun isolationSpaceBudgetBytes(ctx: Context): Long {
        fun sizeOf(file: File): Long {
            if (!file.exists()) return 0L
            return if (file.isDirectory) {
                file.walkTopDown().sumOf { if (it.isFile) it.length() else 0L }
            } else {
                file.length()
            }
        }
        val room = ctx.getDatabasePath("lightspot.db")
        return sizeOf(room) +
            sizeOf(File(room.path + "-wal")) +
            sizeOf(File(room.path + "-shm")) +
            sizeOf(File(ctx.cacheDir, "mmap")) +
            sizeOf(File(ctx.cacheDir, "prefixcache")) +
            sizeOf(File(ctx.filesDir, "article_summaries_v2"))
    }

    private fun flagStep(
        ctx: Context,
        id: String,
        label: String,
        prefsName: String,
        key: String,
        reinspectWhenFromBelowBaseline: Boolean = false,
        work: suspend () -> Unit,
    ) = object : MigrationStep {
        override val id: String = id
        override val label: String = label
        override suspend fun inspect(context: MigrationStepContext): StepInspection {
            val done = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE).getBoolean(key, false)
            if (!done) return StepInspection(true, 1)
            val importRescan = reinspectWhenFromBelowBaseline &&
                context.fromVersion < LightSpotMigrationManifest.TARGET_BASELINE
            return StepInspection(importRescan, if (importRescan) 1 else 0)
        }
        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            work()
            ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().putBoolean(key, true).commitMigrationWatermark()
            reporter.onUnits(1)
            return StepExecuteResult(completedUnits = 0)
        }
    }
}
