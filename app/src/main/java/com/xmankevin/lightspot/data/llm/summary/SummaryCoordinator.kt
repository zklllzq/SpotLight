package com.xmankevin.lightspot.data.llm.summary

import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.SummaryCache
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard.BalanceCheckResult
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.orchestration.findForegroundTask
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.util.time.formatDailyDatePickerLabel
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.time.last7DaysDatesYmd
import com.xmankevin.lightspot.util.time.migrateDailySummaryDateLabelToYmd
import com.xmankevin.lightspot.util.time.resolveSummaryContentDateYmd
import com.xmankevin.lightspot.util.time.todayDateYmd
import com.xmankevin.lightspot.util.search.KeywordParser
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import retrofit2.HttpException

class SummaryCoordinator(
    initialState: SummaryState,
    private val feedItems: () -> List<com.xmankevin.lightspot.data.model.FeedItem>,
    private val favoriteLinks: () -> Set<String>,
    private val aggregatedFavoriteTags: () -> List<String>,
    private val onToast: (String) -> Unit,
    private val feedRepo: FeedRepository,
    private val llmTaskRouter: LlmTaskRouter,
    private val multiSummary: MultiSummaryRunner,
    private val onDeviceTaskQueue: OnDeviceTaskQueue,
    private val deepSeekDataStore: DeepSeekDataStore,
    private val inferenceTaskCoordinator: InferenceTaskCoordinator,
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
    private val inboxTriageDataStore: InboxTriageDataStore,
    private val vectorStore: VectorStore,
    private val onDeviceEmbedding: OnDeviceEmbedding,
    private val checkBalanceAndSync: suspend () -> BalanceCheckResult = {
        DeepSeekCallGuard.checkBalanceAndSync(deepSeekDataStore)
    },
    /** D2：按任务类型取消端侧队列中的任务，使首页取消与任务列表同步 */
    private val cancelOnDeviceTasksByType: (String) -> Unit = {},
    /** F2：收藏摘要时传入已有一句话+标签，减少 token 与提升质量 */
    private val getExistingFavoriteSummaries: suspend () -> Map<String, FavoriteAutoSummaryEntry> = { emptyMap() },
) {
    /** 摘要域状态唯一所有者；Home 只订阅 [state]，不得再持有另一份 MutableStateFlow。 */
    private val _summary = MutableStateFlow(initialState)
    val state: StateFlow<SummaryState> = _summary.asStateFlow()

    /** 只在前台队列结构变化时同步。事件可能晚于下一次入队，始终读取当下快照。 */
    internal fun syncTaskQueue() {
        _summary.update {
            it.syncQueue(inferenceTaskCoordinator.queueState.value, inferenceTaskCoordinator::isForegroundLeaseBlocked)
        }
    }

    var summaryGenerationJob: Job? = null
    var weeklySummaryGenerationJob: Job? = null

    private fun formatSummaryBody(text: String): String =
        DisplayCopyGateway.formatForDisplay(text, DisplayTextKind.Body)

    /** 字段相等则不 copy，避免冷启动/缓存回填把首页摘要卡再重组一帧。 */
    private fun emitSummary(transform: (SummaryState) -> SummaryState) {
        _summary.update { cur ->
            val next = transform(cur).clearWaitingWhenIdle()
            if (next == cur) cur else next
        }
    }

    private sealed interface Admission {
        data class Enqueued(val id: String) : Admission
        data object Rejected : Admission
        data object RetryLater : Admission
    }

    /** 校验不占推理队列，也不驱动生成状态。只重试只读查询，绝不重放已提交的生成请求。 */
    private suspend fun checkCloudAdmission(kind: MultiSummaryKind): Admission? {
        var attempt = 1
        while (true) {
            currentCoroutineContext().ensureActive()
            val result = runCatchingCancellable { checkBalanceAndSync() }.getOrElse {
                BalanceCheckResult.ApiError(it)
            }
            currentCoroutineContext().ensureActive()
            when (result) {
                BalanceCheckResult.CanProceed -> return null
                BalanceCheckResult.Insufficient -> {
                    Log.w("LightSpot/Summary", "preflight type=${kind.taskType} reason=insufficient")
                    onToast("API 额度已用完，请充值")
                    return Admission.Rejected
                }
                is BalanceCheckResult.ApiError -> {
                    val error = result.throwable
                    if (error is CancellationException) throw error
                    val status = (error as? HttpException)?.code()
                    val transient = if (status != null) status == 408 || status in 500..599
                        else DeepSeekCallGuard.isTransientNetworkError(error)
                    val retry = transient && attempt == 1
                    Log.w("LightSpot/Summary", "preflight type=${kind.taskType} attempt=$attempt " +
                        "error=${error.javaClass.simpleName} http=$status retry=$retry")
                    if (retry) {
                        attempt++
                        delay(1_000)
                        continue
                    }
                    onToast(when (status) {
                        401, 403 -> "云端认证失败，请检查 API Key"
                        402 -> "API 额度已用完，请充值"
                        429 -> "云端请求过于频繁，请稍后重试"
                        else -> "暂时无法查询云端余额，${kind.taskType}未启动"
                    })
                    return if (transient || status == 429) Admission.RetryLater else Admission.Rejected
                }
            }
        }
    }

    /** 自动与手动共用准入边界；只有真实入队后才绑定卡片。 */
    private suspend fun beginSelectionTask(
        kind: MultiSummaryKind,
        useOnDevice: Boolean,
    ): Admission {
        if (!useOnDevice) checkCloudAdmission(kind)?.let { return it }
        currentCoroutineContext().ensureActive()
        val taskId = selectionTask.begin(kind.taskType, useOnDevice) ?: run {
            Log.w("LightSpot/Summary", "enqueue rejected type=${kind.taskType}")
            return Admission.RetryLater
        }
        val bound = _summary.updateAndGet {
            it.bindTask(kind, taskId)
                .syncQueue(inferenceTaskCoordinator.queueState.value, inferenceTaskCoordinator::isForegroundLeaseBlocked)
        }
        return if (bound.taskIds[kind] == taskId) Admission.Enqueued(taskId) else Admission.Rejected
    }

    /** 主推理的生命周期短于摘要。交给引擎之前接管终态，直到正文可展示才结束生成。 */
    private suspend fun generateAndPublish(
        kind: MultiSummaryKind,
        taskId: String,
        useOnDevice: Boolean,
        dateLabel: String?,
        failureMessage: String,
        topic: String? = null,
        generate: suspend () -> Result<SummaryGeneration>,
        completeText: suspend (text: String, followUp: () -> String) -> String,
    ) {
        if (_summary.updateAndGet { it.awaitResult(kind, taskId) }.taskIds[kind] != taskId) {
            cancelIfTracked(taskId)
            return
        }
        val result = try {
            val generation = if (useOnDevice) {
                onDeviceTaskQueue.run(ModelSlot.SUMMARY, kind.taskType, taskIdOverride = taskId) { generate() }
            } else generate()
            val content = generation.getOrThrow()
            currentCoroutineContext().ensureActive()
            if (state.value.taskIds[kind] != taskId) return
            check(content.text.isNotBlank()) { failureMessage }
            // 补结尾另起的端侧任务先登记到卡片，排队时卡片能显示等待。
            val followUp = { UUID.randomUUID().toString().also { id -> _summary.update { it.trackFollowUp(kind, taskId, id) } } }
            val text = completeText(content.text, followUp)
            currentCoroutineContext().ensureActive()
            val generatedAt = System.currentTimeMillis()
            SummaryCache(
                text = text,
                dateLabel = dateLabel ?: "截止至 ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(generatedAt))}",
                generatedAt = generatedAt,
                usedOnDevice = useOnDevice,
                promptVersion = content.promptVersion,
            )
        } catch (e: CancellationException) {
            Log.i("LightSpot/Summary", "generation cancelled type=${kind.taskType} taskId=$taskId")
            _summary.update { it.finishTask(kind, taskId) }
            if (inferenceTaskCoordinator.queueState.value.findForegroundTask(taskId) != null) {
                if (useOnDevice) onDeviceTaskQueue.cancelTask(taskId) else llmTaskRouter.cancelCloudTask(taskId)
                cancelIfTracked(taskId)
            }
            throw e
        } catch (e: Exception) {
            Log.w("LightSpot/Summary", "generation failed type=${kind.taskType} taskId=$taskId error=${e.javaClass.simpleName}")
            val previous = _summary.getAndUpdate { it.finishTask(kind, taskId, failed = true) }
            if (previous.taskIds[kind] == taskId) {
                onToast(DeepSeekCallGuard.failureToUserMessage(e) ?: e.message ?: failureMessage)
            }
            return
        } finally {
            // 云端校验可能在提交 HTTP 队列前失败；端侧 worker 在交付结果后自行收尾。
            if (!useOnDevice) cancelIfTracked(taskId)
        }
        val previous = _summary.getAndUpdate { it.finishTask(kind, taskId, result = result, topic = topic) }
        if (previous.taskIds[kind] != taskId) return
        Log.d("LightSpot/Summary", "published type=${kind.taskType} taskId=$taskId")
        when (kind) {
            MultiSummaryKind.DAILY -> feedRepo.saveSummaryCache(result)
            MultiSummaryKind.WEEKLY -> feedRepo.saveWeeklySummaryCache(result)
            MultiSummaryKind.FAVORITE -> feedRepo.saveFavoriteSummaryCache(result)
        }
    }

    private suspend fun cancelIfTracked(taskId: String) {
        if (inferenceTaskCoordinator.queueState.value.findForegroundTask(taskId) != null) selectionTask.cancel(taskId)
    }

    var favoriteSummaryGenerationJob: Job? = null
    private val yesterdayCheckInProgress = AtomicBoolean(false)
    private val selectionTask = SummarySourceSelectionTask(llmTaskRouter, inferenceTaskCoordinator, foregroundTaskExecutor)
    private val sourceItems = SummarySourceItemResolver(feedRepo, vectorStore, onDeviceEmbedding, feedItems, favoriteLinks)

    suspend fun loadSummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadSummaryCache") {
        val cached = feedRepo.getCachedSummary() ?: return
        val generatedAt = cached.generatedAt.takeIf { it > 0L }
        val migratedYmd = migrateDailySummaryDateLabelToYmd(cached.dateLabel, generatedAt)
        val effective = if (migratedYmd != null && migratedYmd != cached.dateLabel?.trim()) {
            val updated = cached.copy(dateLabel = migratedYmd)
            feedRepo.saveSummaryCache(updated)
            Log.d(
                "LightSpot/Summary",
                "loadSummaryCache: migrated dateLabel ${cached.dateLabel} -> $migratedYmd",
            )
            updated
        } else {
            cached
        }
        val formatted = formatSummaryBody(effective.text)
        emitSummary { cur ->
            if (cur.summaryLoading || (cur.summaryGeneratedAt ?: 0L) > effective.generatedAt) return@emitSummary cur
            cur.copy(
                dailySummary = formatted,
                summaryForDate = effective.dateLabel,
                summaryGeneratedAt = effective.generatedAt,
                summaryUsedOnDevice = effective.usedOnDevice,
            )
        }
    }

    internal enum class YesterdayCheck { Handled, RetryOnResume }

    /** 只有暂时无法准入时才保留自动检查机会。已实际启动的生成任务不在这里重试。 */
    internal suspend fun checkAndGenerateYesterdaySummary(): YesterdayCheck = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.checkAndGenerateYesterdaySummary") {
        if (!yesterdayCheckInProgress.compareAndSet(false, true)) {
            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: already in progress, skip")
            return YesterdayCheck.Handled
        }
        try {
            Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: called")
            if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
                Log.i("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: skip, MULTI_SUMMARY disabled")
                return YesterdayCheck.RetryOnResume
            }
            withContext(Dispatchers.IO) {
                val cached = feedRepo.getCachedSummary()
                val yesterdayYmd = last7DaysDatesYmd().getOrNull(1) ?: run {
                    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
                }
                if (cached != null) {
                    val contentYmd = resolveSummaryContentDateYmd(
                        cached.dateLabel,
                        cached.generatedAt.takeIf { it > 0L },
                    )
                    if (contentYmd == todayDateYmd() || contentYmd == yesterdayYmd) {
                        Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: skip, contentYmd=$contentYmd")
                        return@withContext YesterdayCheck.Handled
                    }
                }
                val triageSnapshot = inboxTriageDataStore.loadHomeBucketsSnapshot()
                var yesterdayItems = feedRepo.getDailySourceItemsForDate(yesterdayYmd, triageSnapshot)
                Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: yesterdayYmd=$yesterdayYmd, yesterdayItems=${yesterdayItems.size}")
                var retries = 0
                while (yesterdayItems.isEmpty() && retries < 2) {
                    delay(5000)
                    yesterdayItems = feedRepo.getDailySourceItemsForDate(yesterdayYmd, triageSnapshot)
                    retries++
                    Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: retry#$retries yesterdayItems=${yesterdayItems.size}")
                }
                if (yesterdayItems.isEmpty()) return@withContext YesterdayCheck.Handled
                val apiKey = deepSeekDataStore.getEffectiveApiKey()
                val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
                Log.d("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: apiKeyBlank=${apiKey.isBlank()}, useOnDevice=$useOnDevice")
                if (!useOnDevice && apiKey.isBlank()) {
                    onToast("请在设置中配置 API Key 以自动生成昨日简报")
                    return@withContext YesterdayCheck.Handled
                }
                val themeTags = aggregatedFavoriteTags()
                val taskId = when (val start = beginSelectionTask(MultiSummaryKind.DAILY, useOnDevice)) {
                    is Admission.Enqueued -> start.id
                    Admission.Rejected -> return@withContext YesterdayCheck.Handled
                    Admission.RetryLater -> return@withContext YesterdayCheck.RetryOnResume
                }
                // 昨日简报已选好素材，由实际执行队列拿租约，不能在队列外提前占用。
                generateAndPublish(
                    MultiSummaryKind.DAILY, taskId, useOnDevice, yesterdayYmd, "昨日简报生成失败",
                    generate = {
                        multiSummary.generateDailySummary(
                            yesterdayItems, keywords = emptyList(), themeConstraintTags = themeTags,
                            apiKey = apiKey.ifBlank { null }, taskIdOverride = taskId,
                        )
                    },
                    completeText = { text, followUp -> appendDailyClosingIfMissing(text, useOnDevice, followUp) },
                )
                YesterdayCheck.Handled
            }
        } catch (e: CancellationException) {
            Log.i("LightSpot/Yesterday", "checkAndGenerateYesterdaySummary: cancelled")
            throw e
        } finally {
            yesterdayCheckInProgress.set(false)
        }
    }

    suspend fun loadWeeklySummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadWeeklySummaryCache") {
        val cached = feedRepo.getWeeklySummaryCache() ?: return
        val formatted = formatSummaryBody(cached.text)
        val generatedAt = cached.generatedAt.takeIf { t -> t > 0L }
        val dateLabel = cached.dateLabel?.takeIf { lb -> lb.isNotBlank() }
        emitSummary { cur ->
            if (cur.weeklySummaryLoading || (cur.weeklySummaryGeneratedAt ?: 0L) > cached.generatedAt) return@emitSummary cur
            cur.copy(
                weeklySummary = formatted,
                weeklySummaryGeneratedAt = generatedAt,
                weeklySummaryDateLabel = dateLabel,
                weeklySummaryUsedOnDevice = cached.usedOnDevice,
            )
        }
    }

    suspend fun loadFavoriteSummaryCache(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SummaryCoordinator.loadFavoriteSummaryCache") {
        val cached = feedRepo.getFavoriteSummaryCache() ?: return
        val formatted = formatSummaryBody(cached.text)
        val generatedAt = cached.generatedAt.takeIf { t -> t > 0L }
        val dateLabel = cached.dateLabel?.takeIf { lb -> lb.isNotBlank() }
        emitSummary { cur ->
            if (cur.favoriteSummaryLoading || (cur.favoriteSummaryGeneratedAt ?: 0L) > cached.generatedAt) return@emitSummary cur
            cur.copy(
                favoriteSummary = formatted,
                favoriteSummaryGeneratedAt = generatedAt,
                favoriteSummaryDateLabel = dateLabel,
                favoriteSummaryUsedOnDevice = cached.usedOnDevice,
            )
        }
    }

    fun cancelSummaryGeneration() {
        summaryGenerationJob?.cancel()
        summaryGenerationJob = null
        cancelOnDeviceTasksByType("每日简报")
        emitSummary { it.copy(summaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    fun cancelWeeklySummaryGeneration() {
        weeklySummaryGenerationJob?.cancel()
        weeklySummaryGenerationJob = null
        cancelOnDeviceTasksByType("7 天档案")
        emitSummary { it.copy(weeklySummaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    fun cancelFavoriteSummaryGeneration() {
        favoriteSummaryGenerationJob?.cancel()
        favoriteSummaryGenerationJob = null
        cancelOnDeviceTasksByType("收藏摘要")
        emitSummary { it.copy(favoriteSummaryLoading = false) }
        onToast("已停止新的摘要生成")
    }

    /**
     * 每日简报缺少「总结」段时，基于实际内容做一次短重生成补一段真总结（替代旧的硬编码套话兜底）。
     * 端侧走 onDeviceTaskQueue，云端走 MultiSummaryRunner 云分支；补全失败时原样返回，不塞套话。
     */
    private suspend fun appendDailyClosingIfMissing(text: String, useOnDevice: Boolean, followUp: () -> String): String {
        if (text.contains("总结：")) return text
        val fallback = if (useOnDevice) {
            onDeviceTaskQueue.run(ModelSlot.SUMMARY, "总结补全", taskIdOverride = followUp()) {
                multiSummary.generateDailyClosingOnly(text)
            }
        } else {
            multiSummary.generateDailyClosingOnly(text)
        }
        return fallback.getOrNull()?.text?.takeIf { it.isNotBlank() }?.let { "$text\n\n$it" } ?: text
    }

    /** 7 天档案 / 收藏摘要：结尾统一为「未来展望」；联网可用时注入检索结果，否则本地生成展望。 */
    private suspend fun appendOutlookOrSummaryClosing(
        bodyText: String,
        keywords: List<String>,
        items: List<com.xmankevin.lightspot.data.model.FeedItem>,
        useOnDevice: Boolean,
        followUp: () -> String,
    ): String {
        if (MultiSummaryClosingPolicy.hasClosingMarker(bodyText, MultiSummaryClosingPolicy.ClosingMode.OUTLOOK)) return bodyText
        return MultiSummaryOutlookAppender.appendOutlookClosing(
            bodyText = bodyText,
            keywords = keywords,
            corpusTexts = items.map { "${it.title}\n${it.description}" },
            resolveSearchPrefix = { query -> llmTaskRouter.resolveWebSearchAugmentPrefix(query) },
            generateWebAugmentedOutlook = { text, prefix ->
                if (useOnDevice) {
                    onDeviceTaskQueue.run(ModelSlot.SUMMARY, "未来展望补全", taskIdOverride = followUp()) {
                        multiSummary.generateWebAugmentedFutureOutlook(text, prefix).map { it.text }
                    }
                } else {
                    multiSummary.generateWebAugmentedFutureOutlook(text, prefix).map { it.text }
                }
            },
            generateLocalOutlook = { text ->
                if (useOnDevice) {
                    onDeviceTaskQueue.run(ModelSlot.SUMMARY, "未来展望补全", taskIdOverride = followUp()) {
                        multiSummary.generateFutureOutlookOnly(text).map { it.text }
                    }
                } else {
                    multiSummary.generateFutureOutlookOnly(text).map { it.text }
                }
            },
        )
    }

    private suspend fun loadTriageSnapshot(): InboxTriageHomeSnapshot? = withContext(Dispatchers.IO) {
        inboxTriageDataStore.loadHomeBucketsSnapshot()
    }

    private suspend fun runSelection(
        kind: MultiSummaryKind,
        useOnDevice: Boolean,
        block: suspend (String) -> Unit,
    ) {
        val selectionTaskId = (beginSelectionTask(kind, useOnDevice) as? Admission.Enqueued)?.id ?: return
        try {
            selectionTask.runMultiSummaryForegroundTask(selectionTaskId) { block(selectionTaskId) }
        } catch (e: CancellationException) {
            cancelIfTracked(selectionTaskId)
            throw e
        } finally {
            // 无素材、选材异常或取消都不能遗留排队项；已发布的结果不受迟到清理影响。
            val previous = _summary.getAndUpdate { it.finishTask(kind, selectionTaskId) }
            if (previous.taskIds[kind] == selectionTaskId) cancelIfTracked(selectionTaskId)
        }
    }

    suspend fun generateWeeklySummary(customTopic: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val keywords = KeywordParser.parseToKeywords(customTopic)
        val themeTags = aggregatedFavoriteTags()
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        runSelection(MultiSummaryKind.WEEKLY, useOnDevice) { selectionTaskId ->
            val triageSnapshot = loadTriageSnapshot()
            val items = selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveWeeklySourceItems(keywords, triageSnapshot, stageRecorder)
            }
            if (items.isEmpty()) {
                onToast(if (keywords.isNotEmpty()) "无与主题匹配的近 7 天资讯" else "近 7 天暂无可用资讯，请先刷新首页加载内容")
                return@runSelection
            }
            generateAndPublish(
                MultiSummaryKind.WEEKLY, selectionTaskId, useOnDevice, "截止至 ${todayDateYmd()}", "周报生成失败",
                topic = keywords.joinToString("、").ifBlank { null },
                generate = {
                    multiSummary.generateWeeklySummary(
                        items, keywords = keywords, themeConstraintTags = themeTags,
                        apiKey = apiKey.ifBlank { null }, taskIdOverride = selectionTaskId,
                    )
                },
                completeText = { text, followUp -> appendOutlookOrSummaryClosing(text, keywords, items, useOnDevice, followUp) },
            )
        }
    }

    suspend fun generateFavoriteSummary(customTopic: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val keywords = KeywordParser.parseToKeywords(customTopic)
        if (keywords.isEmpty()) {
            onToast("请先输入或选择主题/标签")
            return
        }
        val favoriteLinks = favoriteLinks()
        if (favoriteLinks.isEmpty()) {
            onToast("暂无收藏资讯，无法生成摘要")
            return
        }
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        val themeTags = aggregatedFavoriteTags()
        runSelection(MultiSummaryKind.FAVORITE, useOnDevice) { selectionTaskId ->
            val items = selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveFavoriteSourceItems(keywords, themeTags, stageRecorder)
            }
            if (items.isEmpty()) {
                onToast("无与主题匹配的收藏")
                return@runSelection
            }
            val existingSummaries = getExistingFavoriteSummaries()
            generateAndPublish(
                MultiSummaryKind.FAVORITE, selectionTaskId, useOnDevice, null, "收藏摘要生成失败",
                generate = {
                    multiSummary.generateFavoriteSummary(
                        items, keywords = keywords, themeConstraintTags = themeTags,
                        apiKey = apiKey.ifBlank { null }, existingSummaries = existingSummaries,
                        taskIdOverride = selectionTaskId,
                    )
                },
                completeText = { text, followUp -> appendOutlookOrSummaryClosing(text, keywords, items, useOnDevice, followUp) },
            )
        }
    }

    suspend fun generateSummary(customTopic: String? = null, forDateYmd: String? = null) {
        if (llmTaskRouter.isCapabilityDisabled(AiCapability.MULTI_SUMMARY)) {
            onToast(AiCapability.MULTI_SUMMARY.disabledActionToast())
            return
        }
        val dateYmd = forDateYmd?.trim()?.takeIf { it.isNotBlank() } ?: todayDateYmd()
        val keywords = KeywordParser.parseToKeywords(customTopic)
        val themeTags = aggregatedFavoriteTags()
        val apiKey = deepSeekDataStore.getEffectiveApiKey()
        val useOnDevice = llmTaskRouter.willUseOnDeviceForMultiSummary()
        if (!useOnDevice && apiKey.isBlank()) {
            onToast("API Key 未配置")
            return
        }
        runSelection(MultiSummaryKind.DAILY, useOnDevice) { selectionTaskId ->
            val triageSnapshot = loadTriageSnapshot()
            val items = selectionTask.runEmbeddingSourceSelection(selectionTaskId, keywords, useOnDevice) { stageRecorder ->
                sourceItems.resolveDailySourceItems(dateYmd, keywords, triageSnapshot, stageRecorder)
            }
            if (items.isEmpty()) {
                onToast(if (keywords.isNotEmpty()) {
                    "该日（${formatDailyDatePickerLabel(dateYmd)}）无与主题匹配的资讯"
                } else {
                    "该日（${formatDailyDatePickerLabel(dateYmd)}）暂无可用资讯，请先刷新首页加载内容"
                })
                return@runSelection
            }
            generateAndPublish(
                MultiSummaryKind.DAILY, selectionTaskId, useOnDevice, dateYmd, "每日简报生成失败",
                topic = keywords.joinToString("、").ifBlank { null },
                generate = {
                    multiSummary.generateDailySummary(
                        items, keywords = keywords, themeConstraintTags = themeTags,
                        apiKey = apiKey.ifBlank { null }, taskIdOverride = selectionTaskId,
                    )
                },
                completeText = { text, followUp -> appendDailyClosingIfMissing(text, useOnDevice, followUp) },
            )
        }
    }

    fun startWeeklySummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
    ) {
        weeklySummaryGenerationJob?.cancel()
        weeklySummaryGenerationJob = scope.launch(handler) { generateWeeklySummary(customTopic) }
    }
    fun startFavoriteSummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
    ) {
        favoriteSummaryGenerationJob?.cancel()
        favoriteSummaryGenerationJob = scope.launch(handler) { generateFavoriteSummary(customTopic) }
    }
    fun startDailySummary(
        scope: kotlinx.coroutines.CoroutineScope,
        handler: kotlinx.coroutines.CoroutineExceptionHandler,
        customTopic: String? = null,
        forDateYmd: String? = null,
    ) {
        summaryGenerationJob?.cancel()
        summaryGenerationJob = scope.launch(handler) { generateSummary(customTopic, forDateYmd) }
    }
}
