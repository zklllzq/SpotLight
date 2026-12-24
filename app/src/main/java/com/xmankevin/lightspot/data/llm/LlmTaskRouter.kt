package com.xmankevin.lightspot.data.llm

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.article.ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS
import com.xmankevin.lightspot.data.llm.cloud.CloudTaskQueue
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.native.MnnNative
import com.xmankevin.lightspot.util.power.appendOnDeviceStagePowerDetailIfMissing
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.remote.websearch.WebSearchProviderFactory
import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkWarmupSizes
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
import com.xmankevin.lightspot.data.llm.orchestration.LlmRouterRuntime
import com.xmankevin.lightspot.data.llm.policy.ForcedBackendStrictLoadPolicy
import com.xmankevin.lightspot.data.llm.policy.MmapCacheClearPolicy
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
/**
 * 首页收件箱 AI 分流已有一条任务在排队或执行中（[InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE] 全局单卡），拒绝重复入队。
 */
class InboxTriageDuplicateException : RuntimeException("AI分流任务已存在，请等待当前任务结束")

/** 同一文章已有「收藏一句话+标签 / 收藏标签（速览复用）」在排队或执行中，拒绝重复入队。 */
class FavoriteSummaryDuplicateException : RuntimeException("该文章收藏摘要任务已存在")

/** 该能力在设置中选为「不运行」时，手动触发可配合 Toast；自动任务应捕获并静默跳过。 */
class AiCapabilityDisabledException(message: String = "AI 能力已关闭，可在设置 › 大模型与推理 › AI 能力管理中开启") : RuntimeException(message)


/**
 * 推理进度上报接口：用于阶段级进度上报。
 */
interface InferenceProgressReporter {
    fun updatePhase(taskId: String, phase: String)
    fun updateBackend(taskId: String, backend: String)
    /**
     * 上报运行模式与模型链路。运行模式用于卡片标签（GPU (OpenCL) / CPU 等），链路用于耗时下一行（Draft → Main、Lookahead、Main 等）。
     * @param runningModeLabel 运行位置标签，null 表示不更新
     * @param pipelineDescription 模型链路描述，null 表示不更新
     */
    fun updateModelPipeline(taskId: String, runningModeLabel: String?, pipelineDescription: String?)
}

/**
 * 根据设置页「模型选择」与端侧可用性，将多文摘要（含每日/7 天/首页「收藏摘要」聚合卡）、单篇收藏一句话+标签、翻译等任务路由到云端或端侧推理。
 * 端侧推理：通过 OnDeviceTaskQueue.run() 调用时，已在 inferenceDispatcher 上执行，不再切换线程。
 * 云端推理：内部切换到 Dispatchers.IO 执行网络请求。
 * 调用方应在 ViewModel 的 viewModelScope.launch 中调用，结果回主线程更新 UI。
 */
/** 云端播客生成结果：供 PodcastService 保存文件并更新 entry */
data class CloudPodcastGenResult(
    val script: String,
    val audioBytes: ByteArray,
    val rounds: List<PodcastRoundInfo>,
    val preRoundAudioBytes: Long
) {
    override fun equals(other: Any?) = other is CloudPodcastGenResult &&
            script == other.script && audioBytes.contentEquals(other.audioBytes) && rounds == other.rounds && preRoundAudioBytes == other.preRoundAudioBytes
    override fun hashCode() = script.hashCode() + audioBytes.contentHashCode() + rounds.hashCode() + preRoundAudioBytes.hashCode()
}

class LlmTaskRouter(
    internal val context: Context,
    internal val dataStore: OnDeviceLlmDataStore,
    internal val manager: OnDeviceLlmManager,
    internal val engine: OnDeviceLlmEngine,
    internal val runtime: LlmRouterRuntime,
    /** 1.1.7: 可选的进度上报器，用于阶段级进度上报 */
    internal val progressReporter: InferenceProgressReporter? = null,
    /** 云端任务 worker 作用域；不传则用 Mutex 串行（主题分类无法保证队尾）。 */
    internal val cloudTaskScope: CoroutineScope? = null,
    internal val foregroundTaskExecutor: ForegroundTaskExecutor? = null,
    internal val deepSeekDataStore: DeepSeekDataStore? = null,
) {
    /**
     * 上次在 SUMMARY 槽加载的是否为 Main Lite 物理路径（与 [lastLoadedForcedLevel] 一起参与复用判断）。
     */
    internal val lastLoadedSummaryUsedMainLite = AtomicBoolean(false)

    /** 上次加载使用的强制级别（0=自动，2=GPU(OpenCL)，3=CPU）；同级别连续任务可复用引擎，避免重复 unload/warmup。 */
    internal val lastLoadedForcedLevel = AtomicInteger(0)

    /** 上次 load 使用的 MNN power（high/normal/low）；power 是加载期配置，变更时须 reload 才生效。 */
    internal val lastLoadedPowerMode = java.util.concurrent.atomic.AtomicReference("normal")

    /** 同一会话内已完成的 warmup：key = 模型路径 + 后端类型，卸载时清除对应条目，供 native 或后续跳过重复 warmup。 */
    internal val warmupCompletedByKey = ConcurrentHashMap<String, Boolean>()

    /** 当前已加载引擎的 mmap/tmp_path（含 backend 子目录）；卸载后清空。 */
    internal val lastLoadedMmapDir = java.util.concurrent.atomic.AtomicReference<String?>(null)

    internal val openClWarmup by lazy {
        com.xmankevin.lightspot.data.llm.engine.LlmOpenClWarmup(
            router = this,
            setUseOpenCl = { MnnNative.setUseOpenCl(it) },
            setLookaheadEnabled = { MnnNative.setLookaheadEnabled(it) },
            lastLoadBackend = { MnnNative.getLastLoadBackend() },
            lastLoadModelErrorCode = { MnnNative.getLastLoadModelErrorCode() },
            warmupOpenClChunkSizes = { MnnNative.warmupOpenClChunkSizes(it) },
        )
    }

    internal val embeddingLoad by lazy {
        com.xmankevin.lightspot.data.llm.engine.LlmEmbeddingLoad(
            router = this,
            waitForGenerationIdle = { timeoutMs -> MnnNative.waitForGenerationIdle(timeoutMs = timeoutMs) },
            isMainLlmLoaded = { MnnNative.isLoaded() },
            lastLoadBackend = { runCatching { MnnNative.getLastLoadBackend() }.getOrDefault("") },
        )
    }

    internal val engineLoad by lazy {
        com.xmankevin.lightspot.data.llm.engine.LlmEngineLoad(this)
    }

    internal val onDeviceGenerate by lazy {
        com.xmankevin.lightspot.data.llm.engine.LlmOnDeviceGenerate(this)
    }

    internal val capabilityPrompt by lazy {
        com.xmankevin.lightspot.data.llm.engine.LlmCapabilityPrompt(this)
    }

    /** 下一次 load_model stage 的 detail；翻译路径不再中途 unload+reload，此字段通常为 null。 */
    internal val pendingLoadModelStageDetail = java.util.concurrent.atomic.AtomicReference<String?>(null)

    internal val cloudTaskQueue = CloudTaskQueue(
        cloudTaskScope = cloudTaskScope,
        foregroundTaskExecutor = foregroundTaskExecutor,
        coordinatorProvider = { progressReporter as? InferenceTaskCoordinator },
        onKeepAlive = { runtime.flags.syncPreVectorizationBackgroundKeepAlive() },
        onCancelPendingIdleUnload = { runtime.onDeviceTaskQueue.cancelPendingIdleUnload() },
    )

    /**
     * 端侧摘要 Map-Reduce（[MultiSummaryRunner.generateChunkedSummary]）占用计数。
     * 仅 JNI 窗口 +1；云端摘要排队/HTTP 不得占用，否则预向量化会误让路。
     */
    internal val activeAiSummaryTaskCount = AtomicInteger(0)

    /** 同模型重载统计：用于衡量「路径等价复用」优化收益（值越低越好）。 */
    internal val sameModelReloadCount = AtomicInteger(0)
    internal val sameModelReloadCountBySlot = ConcurrentHashMap<ModelSlot, AtomicInteger>()

    /**
     * 取消云端任务：正在执行时取消其 Job；排队中时加入取消集合，worker 取到后会跳过并完成 deferred。
     * 调用方应同时调用 [InferenceTaskCoordinator.taskCancelled] 更新 UI。
     */
    fun cancelCloudTask(taskId: String) {
        cloudTaskQueue.cancelCloudTask(taskId)
    }

    internal fun recordSameModelReload(slot: ModelSlot, reason: String, currentPath: String, targetPath: String) {
        val total = sameModelReloadCount.incrementAndGet()
        val slotCount = sameModelReloadCountBySlot
            .getOrPut(slot) { AtomicInteger(0) }
            .incrementAndGet()
        Log.w(
            TAG,
            "sameModelReload slot=$slot reason=$reason slotCount=$slotCount total=$total currentPath=$currentPath targetPath=$targetPath"
        )
    }

    internal fun logEnsureEngineLoadFailure(
        slot: ModelSlot,
        path: String?,
        forced: Int,
        reason: String,
    ) {
        Log.w(
            "LightSpot/LlmTaskRouter",
            "ensureEngineLoaded failed slot=$slot reason=$reason forced=$forced path=$path " +
                "loaded=${engine.isLoaded()} backend=${MnnNative.getLastLoadBackend()} " +
                "modelErr=${MnnNative.getLastLoadModelErrorCode()} lastForced=${lastLoadedForcedLevel.get()}",
        )
    }

    /**
     * 获取当前协程上下文中的任务 ID。
     */
    internal suspend fun getCurrentTaskId(): String? {
        return coroutineContext.getInferenceTaskId()
    }

    internal suspend fun captureMnnContextJsonForCurrentTask() {
        val taskId = getCurrentTaskId() ?: return
        val json = MnnNative.getLastContextJson()
        if (json.isNotBlank()) {
            (progressReporter as? InferenceTaskCoordinator)?.cacheMnnContextJson(taskId, json)
        }
    }

    internal suspend fun recordMnnExecutionStagesFromLastContext() {
        val metrics = InferenceTaskCoordinator.parseMnnContextMetrics(MnnNative.getLastContextJson())
        metrics.prefillUs?.takeIf { it > 0L }?.let {
            recordStageForCurrentTask("prefill", "Prefill", (it / 1000).coerceAtLeast(1L))
        }
        metrics.decodeUs?.takeIf { it > 0L }?.let {
            recordStageForCurrentTask("decode", "Decode", (it / 1000).coerceAtLeast(1L))
        }
        metrics.sampleUs?.takeIf { it > 0L }?.let {
            recordStageForCurrentTask("sample", "采样", (it / 1000).coerceAtLeast(1L))
        }
    }

    /**
     * 关键诊断同时进 logcat 与磁盘日志。
     *
     * 结构化输出解析失败会触发「重置会话重试 → 强制档重载重试 → CPU 兜底」整条恢复链，实测一次可以
     * 让前台任务从 30 秒膨胀到 172 秒（含 31.7 秒模型重载）。只打 logcat 时，设备默认 256KiB 缓冲区
     * 几分钟就把原始输出冲掉了，事后完全无法判断模型到底吐了什么，故这类归因必须落盘。
     */
    internal fun warnAndCaptureToDisk(message: String) {
        Log.w(TAG, message)
        InferenceDiskLog.mirror(Log.WARN, TAG, message)
    }

    internal fun infoAndCaptureToDisk(message: String) {
        Log.i(TAG, message)
        InferenceDiskLog.mirror(Log.INFO, TAG, message)
    }

    internal fun logMmapSnapshot(reason: String, backend: String, mmapPath: String?) {
        val dir = mmapPath?.let { java.io.File(it) }
        val snapshot = if (dir != null) MmapCacheClearPolicy.describeDirectory(dir) else "path=unknown"
        infoAndCaptureToDisk("mmap_snapshot reason=$reason backend=$backend $snapshot")
    }

    /** Debug：仅在真还原/补编时写入时间轴，就绪探针只走 log。 */
    internal suspend fun recordDebugOpenClCacheStage(
        stageId: String,
        labelPrefix: String,
        dir: java.io.File,
    ) {
        if (!BuildConfig.DEBUG) return
        val live = OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)
        val snap = OpenClRuntimeCachePolicy.readySnapshotBytes(dir)
        val needed = OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir)
        val liveLabel = OpenClChunkCompileMetrics.formatCacheBytes(live)
        val snapPart = if (snap > 0L) {
            " 快照 ${OpenClChunkCompileMetrics.formatCacheBytes(snap)}"
        } else {
            ""
        }
        recordStageForCurrentTask(
            stageId = stageId,
            label = "$labelPrefix $liveLabel$snapPart",
            durationMs = 1L,
            detail = "liveBytes=$live snapBytes=$snap needed=${needed.joinToString(",")}",
        )
    }

    internal suspend fun recordStageForCurrentTask(
        stageId: String,
        label: String,
        durationMs: Long,
        status: String = "ok",
        detail: String? = null,
    ) {
        val taskId = getCurrentTaskId() ?: return
        val coordinator = progressReporter as? InferenceTaskCoordinator ?: return
        val taskType = coordinator.queueState.value.let { state ->
            (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId }?.taskType
        }
        val detailWithPower = if (taskType?.contains("播客") == true) {
            runCatching {
                appendOnDeviceStagePowerDetailIfMissing(
                    context,
                    taskType,
                    coordinator.queueState.value.runningTasks.firstOrNull { it.taskId == taskId }?.modelPipeline,
                    detail,
                )
            }.getOrNull() ?: detail
        } else {
            detail
        }
        coordinator.recordStage(
            taskId, stageId, label, durationMs, status, detailWithPower,
        )
    }

    internal suspend fun timedEngineLoad(loadBlock: suspend () -> Boolean): Boolean {
        val t0 = System.currentTimeMillis()
        prepareForMainLlmModelLoad()
        runtime.flags.setMainLlmModelLoadActive(true)
        val loaded = try {
            loadBlock()
        } catch (_: Exception) {
            false
        } finally {
            runtime.flags.setMainLlmModelLoadActive(false)
        }
        if (loaded) {
            recordStageForCurrentTask(
                "load_model",
                "加载模型",
                (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                detail = pendingLoadModelStageDetail.get(),
            )
        }
        return loaded
    }

    internal suspend fun prepareForMainLlmModelLoad() {
        if (!runtime.flags.isPreVecSchedulerInitialized()) return
        runtime.preVecScheduler.cancelActiveBatch()
        val deadline = SystemClock.elapsedRealtime() + 2_500L
        while (runtime.flags.isPreVectorizationEncodeActive() &&
            SystemClock.elapsedRealtime() < deadline
        ) {
            delay(50L)
        }
        if (runtime.flags.isPreVectorizationEncodeActive()) {
            Log.w(TAG, "prepareForMainLlmModelLoad: prevec encode still active after short wait; proceeding with LLM load")
        }
    }

    /**
     * 云端任务统一上报：入队、串行执行、开始/完成/失败，供推理任务列表展示。
     * 主题分类使用 appendToEnd 且入队 tail，保证在队尾执行。
     *
     * @param cloudPipelineDescription 云端任务在「使用模型」行展示的文案；为空时回退到 [CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER]。
     *   建议传入 [resolveCloudPipelineLabelForCapability]；纯云端播客使用 [CloudPipelineLabel.volcengineOnly]，端云协同使用 [resolvePodcastHybridCloudPipelineLabel]。
     */
    internal suspend fun <T> reportCloudTask(
        taskType: String,
        articleTitle: String? = null,
        articleLink: String? = null,
        taskIdOverride: String? = null,
        cloudPipelineDescription: String? = null,
        block: suspend () -> Result<T>
    ): Result<T> = cloudTaskQueue.reportCloudTask(
        taskType = taskType,
        articleTitle = articleTitle,
        articleLink = articleLink,
        taskIdOverride = taskIdOverride,
        cloudPipelineDescription = cloudPipelineDescription,
        block = block,
    )

    /**
     * 上报阶段更新（阶段级，不按 chunk）。
     */
    internal suspend fun reportPhase(phase: String) {
        val taskId = getCurrentTaskId()
        if (taskId != null) {
            progressReporter?.updatePhase(taskId, phase)
        }
    }
    
    /**
     * 上报后端信息。
     */
    internal suspend fun reportBackend(backend: String) {
        val taskId = getCurrentTaskId()
        if (taskId != null) {
            progressReporter?.updateBackend(taskId, backend)
        }
    }

    /**
     * 与 [reportModelPipelineFromState] / [reportModelPipelineForTask] 使用同一套规则，供 UI 在无 coordinator 任务时展示与运行中卡片一致的标签。
     * @return Triple(backend 原始串, 运行模式标签, 链路描述)
     */
    suspend fun snapshotInferenceTaskDisplayLabelsForCapability(capability: AiCapability): Triple<String, String?, String?> {
        val useOnDevice = willUseOnDeviceForCapability(capability)
        if (!useOnDevice) {
            return Triple("云端", "云端", resolveCloudPipelineLabelForCapability(capability))
        }
        if (!engine.isLoaded()) {
            return Triple("端侧", null, null)
        }
        val (runMode, pipelineDesc) = computeOnDevicePipelineLabels(isOpenCl = false)
        return Triple(MnnNative.getLastLoadBackend(), runMode, pipelineDesc)
    }

    internal fun computeOnDevicePipelineLabels(isOpenCl: Boolean = false): Pair<String, String> {
        val runningMode = if (isOpenCl) {
            "GPU (OpenCL)"
        } else {
            pipelineLabelFromEmbeddingBackend(MnnNative.getLastLoadBackend())
        }
        val pipelineDesc = "Main"
        return runningMode to pipelineDesc
    }

    internal suspend fun reportModelPipelineFromState(slot: ModelSlot, isOpenCl: Boolean = false) {
        val taskId = getCurrentTaskId() ?: return
        val (runningMode, pipelineDesc) = computeOnDevicePipelineLabels(isOpenCl)
        progressReporter?.updateModelPipeline(taskId, runningMode, pipelineDesc)
    }

    /**
     * 按当前 MNN 加载状态上报运行模式与链路到指定 taskId。
     * 供播客等调用方在已知 taskId 时显式更新卡片标签（不依赖协程上下文 getCurrentTaskId）。
     * @param pipelineDescSuffix 若不为空则拼在 pipeline 描述后（如播客端侧改写+端侧 TTS 时传 " → TTS"），历史卡片会显示「Draft → Main → TTS」等。
     */
    fun reportModelPipelineForTask(taskId: String, isOpenCl: Boolean = false, pipelineDescSuffix: String? = null) {
        val (runningMode, pipelineDesc) = computeOnDevicePipelineLabels(isOpenCl)
        progressReporter?.updateModelPipeline(taskId, runningMode, pipelineDesc + (pipelineDescSuffix ?: ""))
    }

    /** 任务类型枚举，用于映射到对应的 ModelSlot */
    enum class TaskType {
        DAILY_SUMMARY, WEEKLY_SUMMARY, ARTICLE_SUMMARY,
        TRANSLATION, FAVORITE_SUMMARY, FAVORITE_TAGS,
        TOPIC_CLASSIFY, INBOX_TRIAGE,
        PODCAST_ARTICLE, PODCAST_DAILY, PODCAST_TOPIC
    }

    /**
     * Fix 36: 按任务类型设置 Draft 预测长度（摘要 5、翻译 4、收藏 3），由各任务入口在 ensureEngineLoaded 之后调用。
     */
    internal suspend fun setDraftLengthForTaskType(taskType: TaskType) {
        val length = when (taskType) {
            TaskType.DAILY_SUMMARY, TaskType.WEEKLY_SUMMARY, TaskType.ARTICLE_SUMMARY, TaskType.FAVORITE_SUMMARY -> 5
            TaskType.TRANSLATION -> 4
            TaskType.FAVORITE_TAGS, TaskType.TOPIC_CLASSIFY, TaskType.INBOX_TRIAGE -> 5  // Fix 37 B1: 3 → 5，与摘要一致
            TaskType.PODCAST_ARTICLE, TaskType.PODCAST_DAILY, TaskType.PODCAST_TOPIC -> 5
        }
        MnnNative.setDraftPredictLength(length)
    }

    /**
     * Main 推理功耗档：inbox 后台批量用 low；用户可见摘要/翻译/播客/短 JSON（主题分类、收藏标签等）用 high；
     * 须在 [ensureEngineLoaded] load 前设置；档位变化会触发 reload。
     */
    internal fun resolveEnginePowerMode(taskType: TaskType?, forceCpuForRetry: Boolean?): String {
        if (taskType == TaskType.INBOX_TRIAGE) return "low"
        if (forceCpuForRetry == true) return "normal"
        return when (taskType) {
            TaskType.DAILY_SUMMARY, TaskType.WEEKLY_SUMMARY, TaskType.ARTICLE_SUMMARY,
            TaskType.FAVORITE_SUMMARY, TaskType.FAVORITE_TAGS, TaskType.TOPIC_CLASSIFY,
            TaskType.TRANSLATION,
            TaskType.PODCAST_ARTICLE, TaskType.PODCAST_DAILY, TaskType.PODCAST_TOPIC -> "high"
            null -> "normal"
        }
    }

    /** Fix 38 A5: 按任务类型配置 Qwen3 thinking mode（当前 6 个任务均禁用，预留未来启用）。 */
    internal fun configureThinkingForTaskType(taskType: TaskType) {
        val enableThinking = when (taskType) {
            TaskType.DAILY_SUMMARY -> false
            TaskType.WEEKLY_SUMMARY -> false
            TaskType.ARTICLE_SUMMARY -> false
            TaskType.FAVORITE_SUMMARY -> false
            TaskType.FAVORITE_TAGS -> false
            TaskType.TRANSLATION -> false
            TaskType.TOPIC_CLASSIFY -> false
            TaskType.INBOX_TRIAGE -> false
            TaskType.PODCAST_ARTICLE, TaskType.PODCAST_DAILY, TaskType.PODCAST_TOPIC -> false
        }
        MnnNative.setEnableThinking(enableThinking)
    }

    /** 任务类型 → 模型槽位映射：所有端侧任务统一使用 SUMMARY 主模型 */
    fun slotForTask(taskType: TaskType): ModelSlot = when (taskType) {
        TaskType.DAILY_SUMMARY, TaskType.WEEKLY_SUMMARY, TaskType.ARTICLE_SUMMARY -> ModelSlot.SUMMARY
        TaskType.FAVORITE_SUMMARY, TaskType.FAVORITE_TAGS, TaskType.TOPIC_CLASSIFY, TaskType.INBOX_TRIAGE -> ModelSlot.SUMMARY
        TaskType.TRANSLATION -> ModelSlot.SUMMARY
        TaskType.PODCAST_ARTICLE, TaskType.PODCAST_DAILY, TaskType.PODCAST_TOPIC -> ModelSlot.SUMMARY
    }

    /**
     * 历史注释：Lookahead 已在 1.4.3.05 移除。
     */
    internal fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** 判断指定槽位是否应使用端侧模型 */
    internal suspend fun shouldUseOnDevice(modelChoice: String, slot: ModelSlot): Boolean {
        if (!manager.isModelDeployed(slot)) return false
        if (modelChoice == ModelChoice.DISABLED) return false
        return when (modelChoice) {
            ModelChoice.ALWAYS_ON_DEVICE -> true
            ModelChoice.ON_DEVICE_WHEN_OFFLINE -> !isNetworkAvailable()
            else -> false
        }
    }

    /** 兼容旧签名 */
    private suspend fun shouldUseOnDevice(modelChoice: String, isModelDeployed: Boolean): Boolean {
        if (!isModelDeployed) return false
        if (modelChoice == ModelChoice.DISABLED) return false
        return when (modelChoice) {
            ModelChoice.ALWAYS_ON_DEVICE -> true
            ModelChoice.ON_DEVICE_WHEN_OFFLINE -> !isNetworkAvailable()
            else -> false
        }
    }

    /** 供 ViewModel 判断是否将走端侧翻译（翻译与摘要共用主模型） */
    suspend fun willUseOnDeviceForTranslation(): Boolean {
        val choice = dataStore.modelChoiceTranslation.first()
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 供 ViewModel 判断是否将走端侧「AI 摘要」：每日简报、7 天档案、首页「收藏摘要」聚合卡（与 [willUseOnDeviceForFavoriteSummary] 区分）。 */
    suspend fun willUseOnDeviceForMultiSummary(): Boolean {
        val choice = dataStore.modelChoiceMultiSummary.first()
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 端侧摘要 Map-Reduce 是否正在占 JNI（不含云端摘要排队/HTTP）。 */
    fun isAiSummaryTaskRunning(): Boolean = activeAiSummaryTaskCount.get() > 0

    /** 供 ViewModel 判断是否将走端侧「AI 收藏」：单篇收藏的一句话总结与标签。 */
    suspend fun willUseOnDeviceForFavoriteSummary(): Boolean {
        val choice = dataStore.modelChoiceFavoriteSummary.first()
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 供 ViewModel 判断是否将走端侧主题分类 */
    suspend fun willUseOnDeviceForTopicClassify(): Boolean {
        val choice = dataStore.modelChoiceTopicClassify.first()
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 供 ViewModel 等判断播客改写是否将走端侧 SUMMARY（与单人/双人风格无关）。 */
    suspend fun willUseOnDeviceForPodcast(): Boolean {
        val choice = dataStore.modelChoicePodcast.first()
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 统一逐能力路由入口：供新增阅读智能能力复用。 */
    suspend fun willUseOnDeviceForCapability(capability: AiCapability): Boolean {
        val choice = dataStore.getModelChoiceForCapability(capability)
        if (choice == ModelChoice.DISABLED) return false
        return shouldUseOnDevice(choice, ModelSlot.SUMMARY)
    }

    /** 各能力模型选择快照，供 [isCapabilityDisabledNow] 同步门禁（由 refresh / set 维护）。 */
    private val modelChoiceSnapshot = ConcurrentHashMap<AiCapability, String>()
    private val gatedBeforeSnapshot = ConcurrentHashMap.newKeySet<AiCapability>()
    private val modelChoiceSnapshotReadyState = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** 全量快照读完后为 true。界面首帧在此之前沿用冷启动恢复的状态，由各自的选择流校正。 */
    val modelChoiceSnapshotReady: kotlinx.coroutines.flow.StateFlow<Boolean> = modelChoiceSnapshotReadyState

    /** 读全量快照；返回快照就绪前被同步门禁按默认值拦下、实际已开启的能力，由调用方补触发。 */
    suspend fun refreshModelChoiceSnapshot(): List<AiCapability> {
        AiCapability.entries.forEach { cap ->
            modelChoiceSnapshot[cap] = dataStore.getModelChoiceForCapability(cap)
        }
        modelChoiceSnapshotReadyState.value = true
        val gated = com.xmankevin.lightspot.util.concurrent.snapshotConcurrentSet(gatedBeforeSnapshot)
        gatedBeforeSnapshot.removeAll(gated)
        return gated.filter { modelChoiceSnapshot[it] != ModelChoice.DISABLED }
    }

    fun updateModelChoiceSnapshot(capability: AiCapability, choice: String) {
        modelChoiceSnapshot[capability] = choice
    }

    /** 同步读取能力「不运行」快照；还没读到的能力按默认选择判断（默认不运行），记下待补触发。 */
    fun isCapabilityDisabledNow(capability: AiCapability): Boolean {
        modelChoiceSnapshot[capability]?.let { return it == ModelChoice.DISABLED }
        gatedBeforeSnapshot += capability
        val choice = modelChoiceSnapshot[capability] ?: capability.defaultChoice
        return choice == ModelChoice.DISABLED
    }

    /** 模型选择为「不运行」时云端与端侧均不执行。 */
    suspend fun isCapabilityDisabled(capability: AiCapability): Boolean {
        val choice = dataStore.getModelChoiceForCapability(capability)
        updateModelChoiceSnapshot(capability, choice)
        return choice == ModelChoice.DISABLED
    }

    internal suspend fun resolveForcedLevel(capability: AiCapability?): Int {
        if (capability == null) return 0
        return ForcedBackendTier.coerce(dataStore.getForcedLevelForCapability(capability))
    }

    /**
     * 解析失败等场景的 CPU 兜底 load：仅当用户为 AUTO 或已强制 CPU 时执行，其它强制档不得改 backend。
     */
    internal suspend fun ensureEngineLoadedForCpuParseRetry(
        capability: AiCapability,
        taskType: TaskType,
    ): Boolean {
        val fl = resolveForcedLevel(capability)
        if (!ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(fl)) {
            Log.i(TAG, "ensureEngineLoadedForCpuParseRetry: skip forced tier=$fl capability=$capability")
            return false
        }
        return if (fl == ForcedBackendTier.CPU) {
            ensureEngineLoaded(
                ModelSlot.SUMMARY,
                taskType = taskType,
                forcedLevel = fl,
                capability = capability,
            )
        } else {
            ensureEngineLoaded(
                ModelSlot.SUMMARY,
                forceCpuForRetry = true,
                taskType = taskType,
                capability = capability,
            )
        }
    }

    /**
     * SUMMARY 槽：按能力与合并组 [OnDeviceLlmDataStore.getLlmVariantForCapability] 选择 Main 或 Main Lite 物理目录；
     * Main Lite 未部署时回退 Main 并应在外层已打日志。
     */
    internal suspend fun resolveSummaryWeightsPathForCapability(cap: AiCapability?): String? {
        if (cap == null) {
            return manager.getDeployedModelPath(ModelSlot.SUMMARY)
        }
        return manager.getDeployedModelPath(ModelSlot.SUMMARY)
    }

    /**
     * 当前加载目录是否为已部署的 Main Lite 包（与 DataStore 路径做 canonical 比较，避免与 JNI 回写路径字符串不一致导致任务卡仍显示 Main）。
     */
    internal suspend fun pathMatchesDeployedMainLite(path: String, slot: ModelSlot): Boolean {
        if (slot != ModelSlot.SUMMARY) return false
        val mainLite = manager.getDeployedMainLitePath(slot) ?: return false
        return runCatching {
            java.io.File(path).canonicalFile.absolutePath == java.io.File(mainLite).canonicalFile.absolutePath
        }.getOrElse { path == mainLite }
    }

    internal suspend fun syncLastLoadedMainLiteFlag(path: String, slot: ModelSlot) {
        if (slot == ModelSlot.SUMMARY) {
            lastLoadedSummaryUsedMainLite.set(pathMatchesDeployedMainLite(path, slot))
        } else {
            lastLoadedSummaryUsedMainLite.set(false)
        }
    }

    /**
     * 确保引擎已加载指定槽位的模型。自动模式（forcedLevel=0）下 SUMMARY 的回落与 [com.xmankevin.lightspot.data.llm.engine.LlmAutoFallbackLoad.loadModelAutoFallback] 一致：探测通过时 Hexagon → OpenCL → CPU，否则 OpenCL → CPU。
     * 已弃用参数 [includeDraft]、[preferDraftAsMain] 保留为兼容，不再生效。
     * @param forceCpuForRetry true 时仅尝试 CPU，用于重试。
     * @param capability 非空且槽位为 SUMMARY 时按 [resolveSummaryWeightsPathForCapability] 选 Main 或 Main Lite 物理包。
     */
    internal suspend fun ensureEngineLoaded(
        slot: ModelSlot = ModelSlot.SUMMARY,
        @Suppress("UNUSED_PARAMETER", "DeprecatedCallableAddReplaceWith")
        includeDraft: Boolean = false,
        forceCpuForRetry: Boolean? = null,
        taskType: TaskType? = null,
        forcedLevel: Int = 0,
        @Suppress("UNUSED_PARAMETER", "DeprecatedCallableAddReplaceWith")
        preferDraftAsMain: Boolean = false,
        capability: AiCapability? = null,
    ): Boolean = engineLoad.ensureEngineLoaded(
        slot = slot,
        includeDraft = includeDraft,
        forceCpuForRetry = forceCpuForRetry,
        taskType = taskType,
        forcedLevel = forcedLevel,
        preferDraftAsMain = preferDraftAsMain,
        capability = capability,
    )

    /** 兼容：默认 SUMMARY 槽位 */
    private suspend fun ensureEngineLoaded(): Boolean = ensureEngineLoaded(ModelSlot.SUMMARY)

    /** AI 分流端侧：与 [ensureEngineLoaded] 相同三档/回落；[capability] 为 [AiCapability.HOME_INBOX_TRIAGE]。 */
    internal suspend fun ensureEngineLoadedForInboxTriage(taskType: TaskType?): Boolean {
        val fl = resolveForcedLevel(AiCapability.HOME_INBOX_TRIAGE)
        return ensureEngineLoaded(
            ModelSlot.SUMMARY,
            includeDraft = false,
            taskType = taskType,
            forcedLevel = fl,
            capability = AiCapability.HOME_INBOX_TRIAGE,
        )
    }

    /** 当前已加载 Embedding 是否符合「设置 → 向量化后端」档位（auto / opencl / cpu）。 */
    fun isEmbeddingLoadedForConfiguredBackend(configuredMode: String): Boolean =
        embeddingLoad.isEmbeddingLoadedForConfiguredBackend(configuredMode)

    /**
     * 主题选材 / 多文摘要等交互式 Embedding：严格跟随 [OnDeviceLlmDataStore.embeddingBackendMode]，
     * 经 [EmbeddingBackendPolicy] 解析后加载；加载失败时由调用方回退关键词选材。
     *
     * [withInferenceContext] 仅跳过与端侧生成的并发门禁，**不会**改变此后端策略。
     */
    suspend fun ensureEmbeddingReadyForTopicSelection(): Boolean =
        embeddingLoad.ensureEmbeddingReadyForTopicSelection()

    /**
     * 加载 Embedding 模型（AI 搜索/语义去重/驻留预热等通用入口）。
     * 后端顺序由 [com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPolicy] 按用户档位解析后
     * **显式**传给 native（cpu 强制 CPU；opencl 只走 OpenCL；auto 先 OpenCL 再 CPU）。
     * 若 EMBED 槽位未部署则静默跳过；阻塞的 loadModel 在 IO 线程执行。
     */
    suspend fun ensureEmbeddingLoaded(
        interactiveUserSearch: Boolean = false,
    ): Boolean = embeddingLoad.ensureEmbeddingLoaded(interactiveUserSearch)

    /**
     * 驻留释放时主动卸载 SUMMARY（demand 掉线 / 关驻留开关）。
     * 与空闲卸载同源，走引擎 unload，并刷新 [MainLlmStatusSnapshot]。
     */
    suspend fun unloadSummaryForResidencyRelease(reason: String) =
        embeddingLoad.unloadSummaryForResidencyRelease(reason)

    /**
     * 模型驻留在开启且无资源压力时由 [OnDeviceModelResidencyController] 触发：
     * 预载摘要槽 Main 与 Embedding；实现仅委托既有 [ensureEngineLoaded]/[ensureEmbeddingLoaded]，不复制加载逻辑。
     */
    suspend fun preloadSummaryForResidency() = embeddingLoad.preloadSummaryForResidency()

    /**
     * 当前 loaded backend 与用户档位不一致时卸载，避免档位卡片 / encode 读到上一档的 stale 后端。
     */
    fun unloadEmbeddingIfBackendMismatch(configuredMode: String) =
        embeddingLoad.unloadEmbeddingIfBackendMismatch(configuredMode)

    /** [ensureEmbeddingLoadedForPreVectorization] 结果：DEFER=互斥忙/生成未 idle（稍后重试，不判失败）。 */
    enum class PreVecEmbeddingLoadResult { SUCCESS, DEFER, FAILED }

    /**
     * 预向量化专用 Embedding 加载（产品目标 1/2/3 统一入口）：
     * - 后端顺序由调用方解析的 [plan] 显式给出，**不再有「临时切 CPU 再切回」的模式翻转**；
     * - [profile] 为执行档位（CONCESSION/FULL）：档位变化时先写 native 再 unload+reload（chunk 边界调用）；
     * - 互斥走预向量化快路径（短等生成 idle + tryLock 轮询），拿不到锁返回 [PreVecEmbeddingLoadResult.DEFER]。
     */
    suspend fun ensureEmbeddingLoadedForPreVectorization(
        plan: com.xmankevin.lightspot.data.llm.prevec.EmbeddingBackendPlan,
        profile: com.xmankevin.lightspot.data.llm.prevec.PreVecExecutionProfile,
    ): PreVecEmbeddingLoadResult = embeddingLoad.ensureEmbeddingLoadedForPreVectorization(plan, profile)


    suspend fun isEngineLoadable(): Boolean = ensureEngineLoaded()

    /**
     * 供设置页按槽位校验主模型/Embedding 加载（不包含 Draft）。加载方式与正常推理一致；只卸载这次校验自己加载的，原本就在用的留着。
     * @param slot 要校验的槽位（SUMMARY 走主引擎，EMBED 走 Embedding 引擎）
     * @return true 表示加载成功
     */
    suspend fun validateSlotLoad(slot: ModelSlot): Boolean {
        Log.d(TAG, "validateSlotLoad: starting validation for slot=$slot (main only, no draft)")
        runtime.flags.setLlmSettingsModelLoadInProgress(true)
        return try {
            val result = when (slot) {
                ModelSlot.SUMMARY -> {
                    // 校验走与正常推理相同的自动回落（Hexagon → OpenCL → CPU），
                    // 不能强制 CPU：强制 CPU 在可用内存不足时会直接失败，而模型本身仍能推理。
                    val alreadyLoaded = engine.isLoaded()
                    val loaded = ensureEngineLoaded(slot)
                    if (loaded && !alreadyLoaded) engine.unloadModel()
                    loaded
                }
                ModelSlot.EMBED -> {
                    // 设置页校验是用户主动操作，不能走后台让路门控；推迟会被当成加载失败。
                    val alreadyLoaded = MnnEmbeddingNative.isLoaded()
                    val loaded = ensureEmbeddingLoaded(interactiveUserSearch = true)
                    if (loaded && !alreadyLoaded && !runtime.flags.isPreVectorizationEncodeActive()) {
                        EmbeddingNpuGate.withStandaloneNpuEmbedding { MnnEmbeddingNative.unloadModel() }
                    }
                    loaded
                }
                ModelSlot.TTS -> {
                    Log.d(TAG, "validateSlotLoad: TTS 槽位已废弃（端侧播客使用系统 TTS）")
                    false
                }
            }
            Log.d(TAG, "validateSlotLoad: slot=$slot, result=$result")
            result
        } catch (e: Exception) {
            Log.e(TAG, "validateSlotLoad: slot=$slot, exception occurred", e)
            false
        } finally {
            runtime.flags.setLlmSettingsModelLoadInProgress(false)
        }
    }

    /**
     * 导入 / Debug：按显式权重路径强制 OpenCL 加载，串行分块冷编译并同步写盘到对应 mmap 目录
     *（Main → `mmap/SUMMARY/main/opencl`，Main Lite → `mmap/SUMMARY/main_lite/opencl`）。
     *
     * @return 成功以 `ok` 开头；失败以 `error:` 开头。
     */
    suspend fun openClSerialChunkWarmupForImport(
        modelPath: String,
        isMainLite: Boolean,
        sizes: IntArray = OpenClChunkWarmupSizes.SERIAL,
        taskTitle: String = "Main OpenCL 分块编译",
    ): String = openClWarmup.openClSerialChunkWarmupForImport(modelPath, isMainLite, sizes, taskTitle)

    suspend fun debugOpenClSerialChunkWarmup(
        sizes: IntArray = OpenClChunkWarmupSizes.SERIAL,
    ): String = openClWarmup.debugOpenClSerialChunkWarmup(sizes)

    suspend fun retryOpenClChunkWarmup(isMainLite: Boolean): String =
        openClWarmup.retryOpenClChunkWarmup(isMainLite)

    internal suspend fun ensureOpenClSerialChunkCacheIfNeeded(allowWarmup: Boolean = true) =
        openClWarmup.ensureOpenClSerialChunkCacheIfNeeded(allowWarmup)

    internal fun slotMmapDir(slot: ModelSlot, isMainLite: Boolean, backend: String): java.io.File {
        val prepared = ResidencyRetryUnloadPolicy.prepareSlotMmapDirectory(
            java.io.File(context.filesDir, "mnn_data"),
            slot,
            isMainLite,
            backend,
        )
        if (prepared.staticRestored + prepared.runtimeCachefilesMoved + prepared.hexagonWeightsMoved > 0) {
            infoAndCaptureToDisk(
                "slotMmapDir: variant=${prepared.variantDir.absolutePath} restoredStatic=${prepared.staticRestored} " +
                    "openclCachefiles=${prepared.runtimeCachefilesMoved} hexagonWeights=${prepared.hexagonWeightsMoved}",
            )
        }
        return prepared.dir
    }

    /**
     * 供设置页校验 **Main Lite** 单路权重可加载（与主模型同级，无投机）。仅 SUMMARY 支持；校验通过后立即卸载。
     */
    suspend fun validateDraftLoad(slot: ModelSlot): Boolean {
        if (slot == ModelSlot.EMBED) {
            Log.w(TAG, "validateDraftLoad: EMBED has no Main Lite")
            return false
        }
        Log.d(TAG, "validateDraftLoad: starting Main Lite validation for slot=$slot")
        runtime.flags.setLlmSettingsModelLoadInProgress(true)
        return try {
            val path = manager.getDeployedMainLitePath(slot) ?: return false
            val mmapDir = slotMmapDir(slot, pathMatchesDeployedMainLite(path, slot), "cpu").absolutePath
            MnnNative.setUseOpenCl(false)
            MnnNative.setLookaheadEnabled(false)
            val loaded = engine.loadModel(path, null, mmapDir, -1)
            if (loaded) {
                engine.unloadModel()
                true
            } else false
        } catch (e: Exception) {
            Log.e(TAG, "validateDraftLoad: slot=$slot, exception occurred", e)
            false
        } finally {
            runtime.flags.setLlmSettingsModelLoadInProgress(false)
        }
    }

    /** Draft Lite 已移除；保留 API 以兼容旧调用。 */
    suspend fun validateDraftLiteLoad(@Suppress("UNUSED_PARAMETER") slot: ModelSlot): Boolean = false

    /**
     * 获取联网搜索结果前缀（若开启且有结果）。closing 与分段生成共用；超时 15s。
     */
    suspend fun resolveWebSearchAugmentPrefix(query: String): String = getWebSearchAugmentPrefix(query)

    /**
     * 获取联网搜索结果前缀（若开启且有结果）。
     * 用于分段生成场景：只做一次联网搜索，将结果作为前缀拼到第一个 chunk 的 prompt 中。
     */
    internal suspend fun getWebSearchAugmentPrefix(query: String): String {
        val webEnabled = dataStore.webSearchEnabled.first()
        if (!webEnabled || query.isBlank()) return ""
        val store = deepSeekDataStore ?: return ""
        val provider = WebSearchProviderFactory.getProvider(store)
        val searchResult = withTimeoutOrNull(15_000L) { provider.search(query).getOrNull() }
            ?: return ""
        if (searchResult.isEmpty()) return ""
        return "根据以下联网检索结果与用户问题作答：\n\n${formatWebSearchResults(searchResult)}"
    }

    internal fun formatWebSearchResults(results: List<WebSearchResult>): String =
        results.take(8).joinToString("\n") { "• ${it.title}: ${it.snippet}" }

    // ── 分段生成工具方法 ──

    companion object {
        internal const val TAG = "LlmTaskRouter"
        /**
         * 云端 AI 速览：正文与读者上下文进 prompt 均不截断。
         * 端侧正文与 AI 收藏一致：[capFavoriteStylePromptBody]；读者上下文为 B-关注 slice（不含画像 A 层与 B-NI）。
         */
        internal const val CLOUD_ARTICLE_INSIGHT_MAX_NEW_TOKENS = ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS
        internal const val ON_DEVICE_ARTICLE_INSIGHT_MAX_NEW_TOKENS = ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS
        /** 禁用思考模式的自然语言指令后缀，与 jinja context enable_thinking=false 双保险 */
        internal const val NO_THINK = "直接输出结果，禁止输出思考过程。"
        /** 允许的主题闭集（端侧/云端分类只能从以下或用户自定义主题中选择）；用户自定义主题不受此限制。 */
        val ALLOWED_TOPICS = listOf(
            "社会", "科技", "财经", "娱乐", "体育", "健康", "教育", "数码", "汽车", "美食",
            "旅游", "时尚", "家居", "职场", "房产", "母婴", "文化", "历史", "游戏", "影视",
            "军事", "国际", "政务", "互联网", "新能源", "医疗", "美妆", "宠物", "三农", "环保",
            "情感", "法律", "健身", "动漫", "音乐", "电竞", "理财", "创业", "航天", "通信",
            "读书", "戏曲", "非遗", "养老", "摄影", "家装", "育儿", "科普", "人文", "消费"
        )
        /** 种子领域主题：与 ALLOWED_TOPICS 一致，供分类 prompt 使用。 */
        internal val SEED_DOMAIN_TOPICS = ALLOWED_TOPICS
        /**
         * 每 chunk 输入侧最大 token 估算上限。
         * 1800 ≈ 单 chunk 可容纳更多字，减少轮次；质量由 Map 输出上限 MAP_CHUNK_MAX_NEW_TOKENS 控制。
         */
        internal const val MAX_PROMPT_TOKENS = 1800

        /** 端侧 Supertonic 单次合成建议上限（字符），超出则按句切分后拼接 PCM。 */
        internal const val ON_DEVICE_TTS_MAX_CHUNK_CHARS = 360

        /** 外层按标点切分后的段与段之间 PCM 静音（毫秒）。 */
        internal const val ON_DEVICE_TTS_OUTER_CHUNK_GAP_MS = 220L

        /** 同一段内 `\\n\\n` 分段之间的 PCM 静音（段落感）。 */
        internal const val ON_DEVICE_TTS_PARAGRAPH_GAP_MS = 380L

        internal const val ON_DEVICE_TTS_SAMPLE_RATE = 24000
    }

    suspend fun getBalance(apiKey: String) = DeepSeekCloudEngine.getBalance(apiKey)
}
