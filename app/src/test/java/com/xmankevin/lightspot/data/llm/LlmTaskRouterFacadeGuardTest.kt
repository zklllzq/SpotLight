package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.FileSizeBudgetTarget
import com.xmankevin.lightspot.test.guard.LlmTaskRouterFunctionCountCeiling
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileRunner
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchRunner
import com.xmankevin.lightspot.data.llm.articleinsight.ArticleInsightRunner
import com.xmankevin.lightspot.data.llm.briefbuilder.BriefBuilderRunner
import com.xmankevin.lightspot.data.llm.cognitivemap.CognitiveMapRunner
import com.xmankevin.lightspot.data.llm.engine.autoClearMmapIfGarbage
import com.xmankevin.lightspot.data.llm.engine.clearAllMmapCache
import com.xmankevin.lightspot.data.llm.engine.clearMmapCacheForSlot
import com.xmankevin.lightspot.data.llm.engine.clearNpuRuntimeCacheOnlyForSlot
import com.xmankevin.lightspot.data.llm.engine.estimateTokenCount
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.prepareNpuSessionBeforeStructuredGenerate
import com.xmankevin.lightspot.data.llm.engine.resetEngineAfterStuck
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveDeepSeekModelForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveEffectiveDeepSeekKey
import com.xmankevin.lightspot.data.llm.engine.resolvePodcastHybridCloudPipelineLabel
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryRunner
import com.xmankevin.lightspot.data.llm.favoritesummary.areModelPathsEquivalent
import com.xmankevin.lightspot.data.llm.favoritesummary.evaluateTopicClassificationQuality
import com.xmankevin.lightspot.data.llm.favoritesummary.extractFavoriteSummaryFromJson
import com.xmankevin.lightspot.data.llm.favoritesummary.extractFavoriteTagsFromJson
import com.xmankevin.lightspot.data.llm.favoritesummary.extractTopLevelJsonObjects
import com.xmankevin.lightspot.data.llm.favoritesummary.isFavoriteEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.isInsightEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.isProfileEmptyShellOrRefusalRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.looksLikeFavoriteTag
import com.xmankevin.lightspot.data.llm.favoritesummary.mergeAdjacentFavoriteJsonObjects
import com.xmankevin.lightspot.data.llm.favoritesummary.normalizeTopicClassificationLines
import com.xmankevin.lightspot.data.llm.favoritesummary.profileRawHasUsableReaderSummary
import com.xmankevin.lightspot.data.llm.favoritesummary.repairJsonStructuralSymbols
import com.xmankevin.lightspot.data.llm.favoritesummary.repairUnescapedQuotesInJsonStrings
import com.xmankevin.lightspot.data.llm.favoritesummary.salvageFavoriteResultFromRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.salvageFavoriteTagsOnlyFromRaw
import com.xmankevin.lightspot.data.llm.favoritesummary.sanitizeFavoriteJsonCandidate
import com.xmankevin.lightspot.data.llm.homeaireview.HomeAiReviewRunner
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageRunner
import com.xmankevin.lightspot.data.llm.interestdrift.InterestDriftInsightRunner
import com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner
import com.xmankevin.lightspot.data.llm.podcast.PodcastRunner
import com.xmankevin.lightspot.data.llm.podcast.buildPodcastRewriteSourceFallback
import com.xmankevin.lightspot.data.llm.podcast.lookaheadEligibleForTask
import com.xmankevin.lightspot.data.llm.podcast.podcastScriptUnhealthyReasonImpl
import com.xmankevin.lightspot.data.llm.podcast.repairOnDevicePodcastScriptIfNeededImpl
import com.xmankevin.lightspot.data.llm.questionbox.QuestionBoxRunner
import com.xmankevin.lightspot.data.llm.topicclassify.TopicClassificationRunner
import com.xmankevin.lightspot.data.llm.topicdisagreement.TopicDisagreementRunner
import com.xmankevin.lightspot.data.llm.topicmissing.TopicMissingPerspectiveRunner
import com.xmankevin.lightspot.data.llm.topictimeline.TopicTimelineRunner
import com.xmankevin.lightspot.data.llm.topicwatchlist.TopicWatchlistAnalysisRunner
import com.xmankevin.lightspot.data.llm.translate.TranslationRunner
/**
 * [LlmTaskRouter] 只许变薄，不许再塞能力流水线。
 * 现有函数名是债务冻结表：抽到 Runner 后可以删，禁止再加新名字。
 */
class LlmTaskRouterFacadeGuardTest {

    @Test
    fun routerLineCountAndFunctionCount_onlyDecrease() {
        val file = SourceGuard.locate("data/llm/LlmTaskRouter.kt")
        val lines = SourceGuard.lineCount(file)
        assertTrue("LlmTaskRouter 须登记行数目标", FileSizeBudgetTarget.containsKey("data/llm/LlmTaskRouter.kt"))
        assertTrue("LlmTaskRouter 行数 $lines 超过方案硬上限 1700", lines <= 1700)
        val fns = extractDeclaredFunctions(file.readCode())
        assertTrue(
            "LlmTaskRouter 函数数 ${fns.size} 超过冻结 $LlmTaskRouterFunctionCountCeiling",
            fns.size <= LlmTaskRouterFunctionCountCeiling,
        )
    }

    /** 门面守卫必须连 `fun LlmTaskRouter.xxx` 扩展一起扫：搬到 engine/ 不等于离开 Router 调用面。 */
    @Test
    fun router_mustNotGainNewTopLevelOrMemberFunctions() {
        val src = locateRouter()
        val current = extractDeclaredFunctions(src) + extractRouterExtensionFunctions()
        val added = current - FrozenRouterFunctionNames
        assertTrue(
            "LlmTaskRouter（含 engine/ 内 Router 扩展）禁止再加能力流水线函数，应放到对应 *Runner。新增：${added.sorted()}",
            added.isEmpty(),
        )
    }

    private fun extractRouterExtensionFunctions(): Set<String> {
        val pattern = Regex(
            """^(?:(?:private|internal|public)\s+)?(?:suspend\s+)?fun\s+LlmTaskRouter\.([A-Za-z_][A-Za-z0-9_]*)\s*[\(<]""",
            RegexOption.MULTILINE,
        )
        return SourceGuard.listUnder("data/llm")
            .filter { it.name != "LlmTaskRouter.kt" }
            .flatMap { f -> pattern.findAll(f.readCode()).map { it.groupValues[1] }.toList() }
            .toSet()
    }

    @Test
    fun newCapabilityPipelines_mustNotLandInRouter() {
        val src = locateRouter()
        assertTrue(src.hasCode("class LlmTaskRouter"))
        assertTrue(
            "画像已有独立 Runner，禁止再把画像流水线写回 Router",
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/aiprofile/AiProfileRunner.kt").isFile ||
                File("../app/src/main/java/com/xmankevin/lightspot/data/llm/aiprofile/AiProfileRunner.kt").isFile,
        )
    }

    @Test
    fun eighteen_capability_runners_must_exist_and_router_must_not_keep_capability_entrypoints() {
        val dirCandidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/llm"),
        )
        val dir = dirCandidates.first { it.isDirectory }
        val required = listOf(
            "AiProfileRunner.kt",
            "InboxTriageRunner.kt",
            "FavoriteSummaryRunner.kt",
            "MultiSummaryRunner.kt",
            "TranslationRunner.kt",
            "TopicClassificationRunner.kt",
            "ArticleInsightRunner.kt",
            "SemanticSearchRunner.kt",
            "PodcastRunner.kt",
            "HomeAiReviewRunner.kt",
            "QuestionBoxRunner.kt",
            "TopicTimelineRunner.kt",
            "TopicDisagreementRunner.kt",
            "TopicMissingPerspectiveRunner.kt",
            "TopicWatchlistAnalysisRunner.kt",
            "BriefBuilderRunner.kt",
            "CognitiveMapRunner.kt",
            "InterestDriftInsightRunner.kt",
        )
        required.forEach { name ->
            val found = dir.walkTopDown().any { it.isFile && it.name == name }
            assertTrue("缺少 $name", found)
        }
        val src = locateRouter()
        val forbidden = listOf(
            "fun generateDailySummary",
            "fun generateWeeklySummary",
            "fun generateFavoriteSummary",
            "fun generateArticleInsight",
            "fun generateQueryExpansion",
            "fun triageInboxBuckets",
            "fun organizeReadLaterQueue",
            "fun refreshQuestionBox",
            "fun translateToSystemLanguage",
            "fun runTopicClassification",
            "fun synthesizeSpeech",
            "fun rewriteContentForPodcast",
            "fun buildTopicTimeline",
            "fun buildBrief",
            "fun generateDailyReview",
            "fun generateAiUserProfileReaderSummary",
        )
        forbidden.forEach { needle ->
            assertTrue(
                "Router 不得再保留能力入口：$needle",
                !src.contains(needle),
            )
        }
    }

    private fun locateRouter(): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 LlmTaskRouter.kt")
    }

    private fun extractDeclaredFunctions(src: String): Set<String> {
        val pattern = Regex(
            """^(?: {0,4})(?:(?:private|internal|public|protected)\s+)*(?:suspend\s+)?fun\s+([A-Za-z_][A-Za-z0-9_]*)\s*[\(<]""",
            RegexOption.MULTILINE,
        )
        return pattern.findAll(src).map { it.groupValues[1] }.toSet()
    }

    companion object {
        /** 2026-09-13 冻结。抽 Runner 时只许从这个集合里消失，不许往外长。 */
        internal val FrozenRouterFunctionNames = setOf(
            "acceptTranslatedPairOrNull",
            "appendTagsOnlyReuseExecutionLog",
            "areModelPathsEquivalent",
            "articleInsightPayloadFromLlmRaw",
            "assignInboxTriageTopicsCloud",
            "assignInboxTriageTopicsOnDevice",
            "autoClearMmapIfGarbage",
            "buildBrief",
            "buildCognitiveMapSummary",
            "buildDisagreementCard",
            "buildFavoriteOneLineUserPrompt",
            "buildFavoriteTagsOnlyUserPrompt",
            "buildInboxTriageBucketsFromByIndexOnDevice",
            "buildInterestDriftInsight",
            "buildMissingPerspectiveHint",
            "buildOnDeviceReadLaterSecondPassPrompt",
            "buildPodcastRewriteSourceFallback",
            "buildPodcastTopicRewriteHint",
            "buildTopicTimeline",
            "cancelCloudTask",
            "captureMnnContextJsonForCurrentTask",
            "clearAllMmapCache",
            "clearMmapCacheForSlot",
            "clearNpuRuntimeCacheOnlyForSlot",
            "computeOnDevicePipelineLabels",
            "configureThinkingForTaskType",
            "debugOpenClSerialChunkWarmup",
            "dynamicMapMaxNewTokens",
            "dynamicReduceMaxNewTokens",
            "enqueueAiProfileAfterClassification",
            "ensureEmbeddingLoaded",
            "ensureEmbeddingLoadedForPreVectorization",
            "ensureEmbeddingReadyForTopicSelection",
            "ensureEngineLoaded",
            "ensureEngineLoadedForCpuParseRetry",
            "ensureEngineLoadedForInboxTriage",
            "ensureOpenClSerialChunkCacheIfNeeded",
            "ensureSummaryClosing",
            "estimateTokenCount",
            "evaluateTopicClassificationQuality",
            "extractFavoriteSummaryFromJson",
            "extractFavoriteTagsFromJson",
            "extractTopLevelJsonObjects",
            "failFavoriteParse",
            "failFavoriteTagsOnlyParse",
            "favoriteNoTagsWithPrefilledFailure",
            "favoritePairWithPrefilledInsightSummary",
            "finalizeOnDevicePodcastScript",
            "finishOnDeviceTranslatedPair",
            "formatWebSearchResults",
            "generateAiUserProfileReaderSummary",
            "generateArticleInsight",
            "generateArticleSummary",
            "generateChunkedSummary",
            "generateCloudPodcastDeepSeekScript",
            "generateDailyClosingOnly",
            "generateDailyReview",
            "generateDailySummary",
            "generateFavoriteOneLineSummaryAndTags",
            "generateFavoriteOneLineSummaryAndTagsBatch",
            "generateFavoriteSummary",
            "generateFutureOutlookOnly",
            "generatePodcast",
            "generateQueryExpansion",
            "generateWebAugmentedFutureOutlook",
            "generateWeeklySummary",
            "generateWithTimeout",
            "getBalance",
            "getCurrentTaskId",
            "getWebSearchAugmentPrefix",
            "highEntropySummaryReason",
            "htmlPairAfterSanitizePlainBodyHealthOrNull",
            "inferInboxTriageTopicCatalogCloud",
            "inferInboxTriageTopicCatalogOnDevice",
            "infoAndCaptureToDisk",
            "invokeCloudLlmForCapability",
            "isAiSummaryTaskRunning",
            "isCapabilityDisabled",
            "isCapabilityDisabledNow",
            "isEmbeddingLoadedForConfiguredBackend",
            "isEngineLoadable",
            "isFavoriteEmptyShellOrRefusalRaw",
            "isInsightEmptyShellOrRefusalRaw",
            "isNetworkAvailable",
            "isProfileEmptyShellOrRefusalRaw",
            "isSuspectTruncation",
            "jsonStringField",
            "keyStyleOf",
            "keyStyleOfRaw",
            "loadFavoriteHiddenTags",
            "loadModelAutoFallback",
            "logEnsureEngineLoadFailure",
            "logMmapSnapshot",
            "lookaheadEligibleForTask",
            "looksLikeFavoriteTag",
            "maxNewTokensForTitleTranslation",
            "maxNewTokensForTranslationPiece",
            "measureOpenClCacheFileBytes",
            "mergeAdjacentFavoriteJsonObjects",
            "normalizeTopicClassificationLines",
            "normalizeTriageBucketToken",
            "openClSerialChunkWarmupForImport",
            "organizeReadLaterQueue",
            "organizeReadLaterQueueOnDevice",
            "paceOnDeviceTranslateChunk",
            "pairAfterSanitizePlainBodyHealthOrNull",
            "parseAnomalyAlertsFromRaw",
            "parseFavoriteOneLineResult",
            "parseFavoriteTagsOnlyResult",
            "parseQuotedItems",
            "parseReadLaterUnifiedOrderFromRaw",
            "passesQueryExpansionTermGate",
            "pathMatchesDeployedMainLite",
            "peekStructuredJsonObject",
            "persistTopicTagUniverseSignatureForIncrementalDedup",
            "persistTranslateDraft",
            "persistTranslateProgress",
            "pickTranslationRetry",
            "planMatchesLoadedBackend",
            "podcastScriptUnhealthyReason",
            "podcastScriptUnhealthyReasonImpl",
            "preloadSummaryForResidency",
            "prepareForMainLlmModelLoad",
            "prepareNpuSessionBeforeStructuredGenerate",
            "profileRawHasUsableReaderSummary",
            "record",
            "recordDebugOpenClCacheStage",
            "recordMnnExecutionStagesFromLastContext",
            "recordSameModelReload",
            "recordStageForCurrentTask",
            "refreshModelChoiceSnapshot",
            "refreshQuestionBox",
            "repairJsonStructuralSymbols",
            "repairOnDevicePodcastScriptIfNeeded",
            "repairOnDevicePodcastScriptIfNeededImpl",
            "repairUnescapedQuotesInJsonStrings",
            "reportBackend",
            "reportModelPipelineForTask",
            "reportModelPipelineFromState",
            "reportPhase",
            "resetEngineAfterStuck",
            "resetForTest",
            "resolveCloudPipelineLabelForCapability",
            "resolveDeepSeekModelForCapability",
            "resolveEffectiveDeepSeekKey",
            "resolveEnginePowerMode",
            "resolveForcedLevel",
            "resolvePodcastHybridCloudPipelineLabel",
            "resolveReadLaterOrderInSameTriageRun",
            "resolveSummaryWeightsPathForCapability",
            "resolveTriageFollowForPrompt",
            "resolveWebSearchAugmentPrefix",
            "retryOpenClChunkWarmup",
            "rewriteContentForPodcast",
            "runCapabilityPrompt",
            "runCloudPodcastGeneration",
            "runCloudReadLaterOrderPassInTriage",
            "runInboxTriageTopicCatalogThenAssign",
            "runOnDeviceReadLaterOrderPass",
            "runTopicClassification",
            "safeUnloadForRetry",
            "salvageFavoriteOneLineResult",
            "salvageFavoriteResultFromRaw",
            "salvageFavoriteTagsOnlyFromRaw",
            "salvageFavoriteTagsOnlyResult",
            "sanitizeFavoriteInput",
            "sanitizeFavoriteJsonCandidate",
            "setDraftLengthForTaskType",
            "shouldUseOnDevice",
            "slotForTask",
            "slotMmapDir",
            "snapshotInferenceTaskDisplayLabelsForCapability",
            "splitContentForPodcastRewrite",
            "splitIntoChunks",
            "splitTextForOnDeviceTts",
            "syncLastLoadedMainLiteFlag",
            "synthesizeNormalizedPodcastParagraph",
            "synthesizeOuterSegmentWithParagraphOffsets",
            "synthesizeSpeech",
            "synthesizeSpeechWithRounds",
            "synthesizeSpeechWithSession",
            "timedEngineLoad",
            "tokenPolicy",
            "translateChunked",
            "translateToSystemLanguage",
            "translateToSystemLanguageWithHtml",
            "translateToSystemLanguageWithPlaceholders",
            "treatEmptyFavoriteResultAsFailure",
            "treatFavoriteOneLineParseSuccess",
            "triageInboxBuckets",
            "triageInboxBucketsCloud",
            "triageInboxBucketsCloudExecute",
            "triageInboxBucketsOnDevice",
            "tryCompressSingleNarratePodcastOnDevice",
            "tryGenerateFavoriteTagsOnlyAfterInsight",
            "tryRewritePodcastLongContentInSegments",
            "ttsSilenceBytesFromMs",
            "unloadEmbeddingIfBackendMismatch",
            "unloadSummaryForResidencyRelease",
            "updateBackend",
            "updateModelChoiceSnapshot",
            "updateModelPipeline",
            "updatePhase",
            "validateAiSummaryOutput",
            "validateDraftLiteLoad",
            "validateDraftLoad",
            "validateSlotLoad",
            "validateSummaryOutput",
            "warmupOpenClChunkSizeWithHeartbeat",
            "warnAndCaptureToDisk",
            "willUseOnDeviceForCapability",
            "willUseOnDeviceForFavoriteSummary",
            "willUseOnDeviceForMultiSummary",
            "willUseOnDeviceForPodcast",
            "willUseOnDeviceForTopicClassify",
            "willUseOnDeviceForTranslation",
        )
    }
}
