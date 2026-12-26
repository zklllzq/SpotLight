package com.xmankevin.lightspot.data.llm

import kotlinx.serialization.Serializable

import com.xmankevin.lightspot.data.llm.prevec.PREVEC_NULL_BATCH_EXIT_REASON
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.data.prefs.ModelSlot

import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionRuntimeSnapshot
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
/**
 * 推理任务状态：用于 UI 展示当前推理任务的进度和排队情况。
 */
@Serializable
data class InferenceTaskState(
    /** 任务唯一 ID */
    val taskId: String,
    /** 任务类型描述 */
    val taskType: String, // 如：每日简报、翻译、收藏、收藏摘要等
    /** 任务状态 */
    val status: TaskStatus,
    /** 当前阶段描述 */
    val phase: String, // 如：加载模型、Embedding 去重中、分段摘要中、合并摘要中、生成中
    /** 使用的后端 */
    val backend: String, // 如：端侧、mnn_opencl、mnn_cpu、云端
    /** 进度（0.0-1.0，可选） */
    val progress: Float? = null,
    /** 排队位置（0 表示正在执行） */
    val queuePosition: Int = 0,
    /** 关联文章标题（如有，如翻译/收藏摘要） */
    val articleTitle: String? = null,
    /** 关联文章链接（如有） */
    val articleLink: String? = null,
    /** Fix 37 D7: 运行模式标签（如 GPU (OpenCL)、CPU），用于卡片标签。 */
    val modelPipeline: String? = null,
    /** 模型链路描述（如 Draft → Main、Lookahead、Main），用于耗时下一行展示。 */
    val pipelineDescription: String? = null,
    /** 与 [OnDeviceTaskQueue] 入队一致：后台批量（预向量化、静默收藏等）为 true；前台摘要/播客等为 false。 */
    val isBackgroundBatch: Boolean = false,
    /** 等待业务依赖时的排队原因（如 AI 速览等待 AI 分流）；非空时不得展示为真实运行中。 */
    val dependencyPhase: String? = null,
    /** 业务依赖前序任务 ID；排队组内必须排在该任务之后（前序在 running 组时视为已满足）。 */
    val dependencyPredecessorTaskId: String? = null,
) {
    companion object {
        /** 冷却阶段 phase 前缀（如「缓冲中…3 秒」），用于 UI 识别并展示倒计时、隐藏进度条。 */
        const val PHASE_COOLDOWN_PREFIX = "缓冲中"
        /** 用户点停止后的 phase；进度回调不得再覆盖。 */
        const val PHASE_CANCELLING = "停止中"
    }

    /** 推理列表卡片第三行：依赖等待时展示 [phase]（如「待 AI 分流任务生成后决定」），普通排队展示排队序号。 */
    fun cardPhaseLine(isCurrent: Boolean): String {
        if (dependencyPhase != null) return phase
        val isQueued = !isCurrent && queuePosition > 0
        return if (isQueued) "排队中 · 前面还有 $queuePosition 个任务" else phase
    }

    @Serializable
    enum class TaskStatus {
        /** 排队中 */
        Queued,
        /** 执行中 */
        Running
    }
}

/**
 * 推理任务队列状态：运行组仅含已 [taskStarted] 的任务；其余前台任务在排队组。
 */
@Serializable
data class InferenceTaskQueueState(
    /** 正在执行的任务列表（端侧当前任务 + 所有进行中的云端任务） */
    val runningTasks: List<InferenceTaskState> = emptyList(),
    /** 排队中的任务列表（仅端侧队列） */
    val queuedTasks: List<InferenceTaskState> = emptyList()
) {
    /** 兼容旧逻辑：取第一个正在执行的任务（如通知栏阶段、单任务 UI） */
    val currentTask: InferenceTaskState?
        get() = runningTasks.firstOrNull()

    /** 是否有任何任务（执行中或排队中） */
    val hasAnyTask: Boolean
        get() = runningTasks.isNotEmpty() || queuedTasks.isNotEmpty()

    /** 是否有端侧推理任务（执行中或排队中），用于后台预向量化在端侧任务出现时立即暂停 */
    val hasOnDeviceTask: Boolean
        get() = (runningTasks + queuedTasks).any {
            !InferenceBackendLabels.isCloudLikeBackend(it.backend)
        }

    /**
     * 是否存在非后台的端侧任务正在运行；queued 不计入（与 [PreVecWorkBlockers] 一致）。
     */
    val hasForegroundOnDeviceTask: Boolean
        get() = runningTasks.any {
            !InferenceBackendLabels.isCloudLikeBackend(it.backend) && !it.isBackgroundBatch
        }
}

/**
 * 推理任务历史记录：用于历史列表展示，随文章缓存清理时一并清理。
 * @param success 是否运行成功；false 时展示「运行失败」标签。null 表示旧数据兼容，按成功展示。
 * @param partialSuccess 成功但仅部分完成（如端侧分批分流部分批硬失败）；与 success 同时为真时展示「部分运行成功」。
 */
@Serializable
data class InferenceTaskRecord(
    val taskId: String,
    val taskType: String,
    val backend: String,
    val articleTitle: String?,
    val articleLink: String?,
    val completedAt: Long,
    val durationMs: Long,
    val success: Boolean? = true,
    val totalTokens: Int? = null,
    val tokensPerSec: Double? = null,
    /** Fix 37 D7: 运行模式标签（如 GPU (OpenCL)、CPU），用于卡片标签。 */
    val modelPipeline: String? = null,
    /** 模型链路描述（如 Draft → Main、Lookahead、Main、Embedding），用于「使用模型」行展示。 */
    val pipelineDescription: String? = null,
    /** 共处理条数（如后台预向量化/增强预向量化的资讯条数），用于展示「共 X 条资讯」。 */
    val itemCount: Int? = null,
    /** AI 速览历史记录覆盖的资讯 link 列表，用于「前往」拉起范围面板。 */
    val aiInsightArticleLinks: List<String>? = null,
    /** AI 搜索任务的结果文章 link 列表，用于历史卡片「前往」进入结果页。 */
    val searchResultLinks: List<String>? = null,
    /** 播客类型（"ARTICLE"/"DAILY"/"TOPIC"），非播客任务为 null。 */
    val podcastType: String? = null,
    /** 播客风格（"DUAL_DIALOGUE"/"SINGLE_NARRATE"），非播客任务为 null。 */
    val podcastStyle: String? = null,
    /** 成功但仅部分完成（端侧分批分流等）；旧持久化数据缺省为 false。 */
    val partialSuccess: Boolean = false,
    /** 云端 JSON 任务日志关联追踪 ID（与任务 taskId 对齐）；失败任务优先写入。 */
    val traceId: String? = null,
    /** 真实阶段事件（时间轴优先渲染）；旧记录为 null。 */
    val stageEvents: List<InferenceStageEvent>? = null,
    /** 端侧 MNN prefill 耗时（微秒）。 */
    val prefillUs: Long? = null,
    val decodeUs: Long? = null,
    val sampleUs: Long? = null,
    val promptLen: Int? = null,
    val genSeqLen: Int? = null,
    /** 当次任务实际硬件路径（如 GPU (OpenCL) / CPU）。 */
    val hardwareBackend: String? = null,
    /** 云侧 HTTP 状态码。 */
    val httpStatus: Int? = null,
    val firstTokenMs: Long? = null,
    val streamMs: Long? = null,
    val apiEndpoint: String? = null,
    /** 由执行情况详情缓存合并；列表 JSON 不持久化此字段。 */
    val executionLogLines: List<String>? = null,
    /** 完成瞬间硬件环境快照；列表 JSON 不持久化，由详情缓存合并。 */
    val runtimeSnapshot: InferenceExecutionRuntimeSnapshot? = null,
    /** AI 画像更新前快照；列表 JSON 不持久化，由详情缓存合并。 */
    val aiProfileBefore: com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot? = null,
    /** AI 画像更新后快照；列表 JSON 不持久化，由详情缓存合并。 */
    val aiProfileAfter: com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot? = null,
    /** 失败原因（如未配置 DeepSeek 密钥）；成功任务为 null。 */
    val failureReason: String? = null,
)

/**
 * 后台预向量化单任务状态：供推理任务列表「后台任务」组展示。
 * 展示：任务名称、运行模式、已执行+1/总数量、平均耗时·tokens·t/s、使用模型 Embedding、运行状态。
 */
@Serializable
data class BackgroundPreVectorizationTaskState(
    /** 任务名称，如「预向量化」「增强预向量化」 */
    val taskName: String,
    /** 与 [InferenceTaskState.backend] 一致：原始后端标识或「云端」 */
    val backend: String,
    /** 与 [InferenceTaskState.modelPipeline] 一致：运行模式标签（如 GPU (OpenCL)），用于标题旁胶囊 */
    val modelPipeline: String?,
    /** 与 [InferenceTaskState.pipelineDescription] 一致：模型链路（如 Draft → Main），用于「使用模型」行 */
    val pipelineDescription: String?,
    /** 已执行完成的数量（不含当前批） */
    val executedCount: Int,
    /** 符合要求的需要执行的总数量 */
    val totalCount: Int,
    /** 累计耗时（毫秒），用于计算 avgMsPerItem = totalSumMs / executedCount */
    val totalSumMs: Long,
    /** 总 tokens 数（Embedding 无则 null，展示为 —） */
    val totalTokens: Int?,
    /** 平均 token/s（Embedding 无则 null） */
    val avgTokensPerSec: Double?,
    /** 运行状态 */
    val status: BackgroundPreVectorizationStatus,
    /** 失败原因（仅 [BackgroundPreVectorizationStatus.Failed] 时有值），用于卡片展示。 */
    val failureReason: String? = null
) {
    /** 平均每条耗时（毫秒），基于每次批次刷新 */
    val avgMsPerItem: Long get() = if (executedCount > 0) totalSumMs / executedCount else 0L

    /**
     * 列表卡片进度行：executed/total。通知 / LiveUpdate 副标题与卡片同一套「进度 x/y」。
     * [BackgroundPreVectorizationStatus.Running] 且 [totalCount] 为 0 时也会落到「0/0」，属异常；
     * 调度层（如 [com.xmankevin.lightspot.data.llm.prevec.transitionStandardPreVectorTaskToRunning]）应保证进入 Running 时 totalCount 与待处理条数一致。
     */
    val progressDisplay: String
        get() = preVectorizationProgressDisplay(executedCount, totalCount)
}

@Serializable
enum class BackgroundPreVectorizationStatus {
    /** 未开始 */
    NotStarted,
    /** 执行中 */
    Running,
    /** 已暂停（如有端侧推理任务） */
    Paused,
    /** 已完成 */
    Completed,
    /** 不可用（如未导入 Embedding 模型），不自动运行 */
    Unavailable,
    /** 运行失败（如 Embedding 加载失败或超时，等用户改设置或重启后重试） */
    Failed
}

/** 后台预向量化整体状态：标准预向量化 + 增强预向量化 + 不感兴趣向量整理。 */
@Serializable
data class BackgroundPreVectorizationState(
    val standard: BackgroundPreVectorizationTaskState,
    val enhancement: BackgroundPreVectorizationTaskState,
    /** 不感兴趣副本库合并整理：仅在标准/增强两条后台车道均空闲且有待处理标记时运行。 */
    val notInterestedVectors: BackgroundPreVectorizationTaskState,
) {
    companion object {
        private fun defaultTask(name: String) = BackgroundPreVectorizationTaskState(
            taskName = name,
            backend = "端侧",
            modelPipeline = null,
            pipelineDescription = "Embedding",
            executedCount = 0,
            totalCount = 0,
            totalSumMs = 0L,
            totalTokens = null,
            avgTokensPerSec = null,
            status = BackgroundPreVectorizationStatus.NotStarted
        )
        private fun defaultNotInterestedVectorsTask() = BackgroundPreVectorizationTaskState(
            taskName = NOT_INTERESTED_CONSOLIDATION_TASK,
            backend = "端侧",
            modelPipeline = NOT_INTERESTED_CONSOLIDATION_RUN_MODE,
            pipelineDescription = "Embedding",
            executedCount = 0,
            totalCount = 0,
            totalSumMs = 0L,
            totalTokens = null,
            avgTokensPerSec = null,
            status = BackgroundPreVectorizationStatus.NotStarted
        )
        fun default() = BackgroundPreVectorizationState(
            standard = defaultTask("预向量化"),
            enhancement = defaultTask("增强预向量化"),
            notInterestedVectors = defaultNotInterestedVectorsTask(),
        )
    }
}

internal fun syncBackgroundPreVectorizationStateWithEmbeddingDeployment(
    state: BackgroundPreVectorizationState,
    embedDeployed: Boolean,
): BackgroundPreVectorizationState {
    fun resetUnavailableTask(task: BackgroundPreVectorizationTaskState): BackgroundPreVectorizationTaskState =
        if (task.status == BackgroundPreVectorizationStatus.Unavailable) {
            task.copy(
                executedCount = 0,
                totalCount = 0,
                totalSumMs = 0L,
                totalTokens = null,
                avgTokensPerSec = null,
                status = BackgroundPreVectorizationStatus.NotStarted
            )
        } else {
            task
        }

    return if (embedDeployed) {
        state.copy(
            standard = resetUnavailableTask(state.standard),
            enhancement = resetUnavailableTask(state.enhancement),
            notInterestedVectors = resetUnavailableTask(state.notInterestedVectors),
        )
    } else {
        state.copy(
            standard = state.standard.copy(status = BackgroundPreVectorizationStatus.Unavailable),
            enhancement = state.enhancement.copy(status = BackgroundPreVectorizationStatus.Unavailable),
            notInterestedVectors = state.notInterestedVectors.copy(status = BackgroundPreVectorizationStatus.Unavailable),
        )
    }
}

/** defer/空批误标等可自动重试的失败原因（新 pending 或静默窗结束后应恢复 Running）。 */
internal fun isPreVectorizationRetryableFailedReason(reason: String?): Boolean =
    reason == PREVEC_NULL_BATCH_EXIT_REASON

/** 已写入 failureReason 的终态或披露态（加载失败等）：批调度不得覆写为 Running 或清空原因。 */
internal fun shouldPreservePreVectorizationFailureState(
    task: BackgroundPreVectorizationTaskState,
): Boolean {
    if (task.status == BackgroundPreVectorizationStatus.Failed) {
        return !isPreVectorizationRetryableFailedReason(task.failureReason)
    }
    if (task.status == BackgroundPreVectorizationStatus.Paused && !task.failureReason.isNullOrBlank()) {
        return !isPreVectorizationEmbeddingDeferPausedReason(task.failureReason)
    }
    return false
}

/** 端侧门控或互斥 defer 后写入的 Paused 原因：应自动重试，不得计 null 批 Failed。 */
const val PREVEC_EMBEDDING_DEFER_PAUSED_REASON =
    "端侧任务占用或静默窗口中，稍后将自动继续预向量化"

/** embedding/router defer：车道应退出等待重试，不得计 null 批 Failed。 */
internal fun isPreVectorizationEmbeddingDeferPausedReason(reason: String?): Boolean =
    reason == PREVEC_EMBEDDING_DEFER_PAUSED_REASON

/** 标准车道本轮仍有待处理条目时，增强车道不得显示「运行中」。 */
internal fun shouldDeferEnhancementPreVectorUiRunning(
    fullState: BackgroundPreVectorizationState,
): Boolean {
    val std = fullState.standard
    val enh = fullState.enhancement
    if (enh.totalCount <= enh.executedCount) return false
    if (enh.status == BackgroundPreVectorizationStatus.Completed ||
        enh.status == BackgroundPreVectorizationStatus.NotStarted ||
        enh.status == BackgroundPreVectorizationStatus.Unavailable ||
        enh.status == BackgroundPreVectorizationStatus.Failed
    ) {
        return false
    }
    return std.totalCount > std.executedCount &&
        std.status != BackgroundPreVectorizationStatus.Completed &&
        std.status != BackgroundPreVectorizationStatus.NotStarted &&
        std.status != BackgroundPreVectorizationStatus.Unavailable &&
        std.status != BackgroundPreVectorizationStatus.Failed
}

/** 增强车道调度：标准未完成时强制 Paused，否则与标准车道同一套 Running/Paused 规则。 */
internal fun applyEnhancementPreVectorScheduleForCurrentUi(
    task: BackgroundPreVectorizationTaskState,
    fullState: BackgroundPreVectorizationState,
    pauseScheduling: Boolean,
): BackgroundPreVectorizationTaskState {
    if (shouldDeferEnhancementPreVectorUiRunning(fullState)) {
        if (shouldPreservePreVectorizationFailureState(task) ||
            task.status == BackgroundPreVectorizationStatus.Completed ||
            task.status == BackgroundPreVectorizationStatus.NotStarted ||
            task.status == BackgroundPreVectorizationStatus.Unavailable ||
            task.totalCount <= task.executedCount
        ) {
            return task
        }
        return task.copy(status = BackgroundPreVectorizationStatus.Paused)
    }
    return applyPreVectorizationScheduleStatus(task, pauseScheduling)
}

/**
 * 后台任务列表：同一时刻最多一条车道显示「运行中」；增强在标准未完成时不得 Running；
 * NI 整理不得在标准/增强 Running 时 Running。
 */
internal fun reconcileAtMostOneBackgroundRunningLane(
    state: BackgroundPreVectorizationState,
): BackgroundPreVectorizationState {
    var s = state
    if (shouldDeferEnhancementPreVectorUiRunning(s) &&
        s.enhancement.status == BackgroundPreVectorizationStatus.Running
    ) {
        s = s.copy(enhancement = s.enhancement.copy(status = BackgroundPreVectorizationStatus.Paused))
    }
    if (s.notInterestedVectors.status == BackgroundPreVectorizationStatus.Running &&
        (
            s.standard.status == BackgroundPreVectorizationStatus.Running ||
                s.enhancement.status == BackgroundPreVectorizationStatus.Running
            )
    ) {
        s = s.copy(
            notInterestedVectors = s.notInterestedVectors.copy(
                status = BackgroundPreVectorizationStatus.Paused,
                failureReason = s.notInterestedVectors.failureReason
                    ?: com.xmankevin.lightspot.data.llm.prevec.NI_CONSOLIDATION_PAUSE_WAIT_LANE,
            ),
        )
    }
    @Serializable
    data class Lane(val key: String, val task: BackgroundPreVectorizationTaskState, val priority: Int)
    val running = listOf(
        Lane("std", s.standard, 0),
        Lane("enh", s.enhancement, 1),
        Lane("ni", s.notInterestedVectors, 2),
    ).filter { it.task.status == BackgroundPreVectorizationStatus.Running }
    if (running.size <= 1) return s
    val winnerKey = running.minBy { it.priority }.key
    for (lane in running) {
        if (lane.key == winnerKey) continue
        val paused = lane.task.copy(status = BackgroundPreVectorizationStatus.Paused)
        s = when (lane.key) {
            "std" -> s.copy(standard = paused)
            "enh" -> s.copy(enhancement = paused)
            else -> s.copy(
                notInterestedVectors = paused.copy(
                    failureReason = paused.failureReason
                        ?: com.xmankevin.lightspot.data.llm.prevec.NI_CONSOLIDATION_PAUSE_WAIT_LANE,
                ),
            )
        }
    }
    return s
}

/**
 * 已中断任务描述：进程被杀后持久化，用于「已中断」分组展示与重试。
 */
@Serializable
data class InterruptedTaskDescriptor(
    val taskId: String,
    val slot: ModelSlot,
    val taskType: String,
    val articleTitle: String?,
    val articleLink: String?,
    /** 失败类型：CRASH_RECOVERED / OUTPUT_GARBAGE / TIMEOUT / EXECUTION_FAILED 等。 */
    val failureType: String? = null,
    /** 待重试原因摘要，用于卡片展示与快速筛选。 */
    val failureReason: String? = null,
    /** 最近一次失败/中断时间戳（ms）。 */
    val failedAt: Long? = null,
)

/**
 * 退后台/息屏 FGS 保活资格：已开工且仍有余量（标准 / 增强 / 不感兴趣整理）。
 * NotStarted 不计入（冷启动会误拉通知）。武装窗口只挂 1px 浮层，不得单独拉推理通知。
 */
internal fun hasPreVectorizationKeepAliveWork(state: BackgroundPreVectorizationState): Boolean {
    fun eligible(task: BackgroundPreVectorizationTaskState): Boolean = when (task.status) {
        BackgroundPreVectorizationStatus.Unavailable,
        BackgroundPreVectorizationStatus.Completed,
        BackgroundPreVectorizationStatus.Failed,
        -> false
        BackgroundPreVectorizationStatus.NotStarted -> false
        BackgroundPreVectorizationStatus.Running,
        BackgroundPreVectorizationStatus.Paused,
        -> task.totalCount > task.executedCount
    }
    return eligible(state.standard) || eligible(state.enhancement) || eligible(state.notInterestedVectors)
}

/**
 * 共享推理通知：退后台或息屏/锁屏（[PreVecRunMode.RUNNING_FULL]，
 * 与预向量化同一套门控）时，只要还有前台推理（端侧 / 云侧 / 端云协同）
 * 排队或运行中，或预向量化仍有余量（运行中/已暂停），就必须挂着。
 * 禁止只因武装窗口单独成立而拉通知。
 */
internal fun shouldHoldSharedInferenceForegroundService(
    runMode: PreVecRunMode,
    hasInferenceWork: Boolean,
    hasPrevecKeepAliveWork: Boolean,
    encodeActive: Boolean,
): Boolean = runMode == PreVecRunMode.RUNNING_FULL &&
    (hasInferenceWork || hasPrevecKeepAliveWork || encodeActive)

/** 1px 保活浮层：有推理、正在 encode、仍有余量，或还在等资讯缓存时必须挂着。仅「已武装」不挂。预向量化不会跑时收掉。 */
internal fun shouldHoldKeepAliveOverlay(
    hasInferenceTasks: Boolean,
    encodeActive: Boolean,
    @Suppress("UNUSED_PARAMETER") prevecArmed: Boolean,
    hasPrevecKeepAliveWork: Boolean,
    waitingForFeedCache: Boolean = false,
    prevecWillNotRun: Boolean = false,
): Boolean {
    if (prevecWillNotRun && !hasInferenceTasks && !encodeActive) return false
    return hasInferenceTasks || encodeActive || hasPrevecKeepAliveWork || waitingForFeedCache
}
/**
 * 前台通知应展示的车道：优先选仍有待处理条目（total - executed 最大）且 totalCount>0 的车道；
 * 若无待处理则回退到任意 totalCount>0 的车道（冷却/加载模型期间展示总量）。
 */
internal fun BackgroundPreVectorizationState.resolvePreVectorizationNotificationLane(): BackgroundPreVectorizationTaskState? {
    val lanes = listOf(standard, enhancement, notInterestedVectors)
    val eligible = lanes.filter { lane ->
        lane.totalCount > 0 &&
            lane.status != BackgroundPreVectorizationStatus.NotStarted &&
            lane.status != BackgroundPreVectorizationStatus.Unavailable
    }
    val running = eligible.filter { it.status == BackgroundPreVectorizationStatus.Running }
    if (running.isNotEmpty()) {
        return running
            .sortedWith(
                compareByDescending<BackgroundPreVectorizationTaskState> { it.totalCount - it.executedCount }
                    .thenByDescending { !it.failureReason.isNullOrBlank() },
            )
            .firstOrNull()
    }
    return eligible
        .sortedWith(
            compareByDescending<BackgroundPreVectorizationTaskState> {
                it.status != BackgroundPreVectorizationStatus.Paused
            }
                .thenByDescending { it.totalCount - it.executedCount }
                .thenByDescending { !it.failureReason.isNullOrBlank() },
        )
        .firstOrNull()
        ?: lanes.firstOrNull { it.totalCount > 0 && it.status != BackgroundPreVectorizationStatus.NotStarted }
}

/** 看门狗纯函数：native 批/encode/加载进行中时不 cancel（OEM Hans 冻结期间协程心跳会停）。 */
internal fun shouldSkipPreVectorizationWatchdogDuringNativeWork(
    batchJobActive: Boolean,
    encodeActive: Boolean,
    embeddingLoadActive: Boolean,
): Boolean = batchJobActive || encodeActive || embeddingLoadActive

/** 首个 native encode 长时间无写入时，不能继续豁免看门狗，否则 UI 会停在 Running 0/N。
 * 时钟从本轮 native 工作开始算，不能拿上一轮 encode 或空闲间隔来判本轮。 */
internal fun shouldCancelPreVectorizationNativeFirstProgressStall(
    nativeWorkActive: Boolean,
    executedCount: Int,
    firstProgressAnchorMs: Long,
    nowMs: Long,
    timeoutMs: Long,
): Boolean {
    if (!nativeWorkActive) return false
    if (executedCount > 0) return false
    if (firstProgressAnchorMs <= 0L) return false
    return (nowMs - firstProgressAnchorMs) >= timeoutMs
}

/**
 * 看门狗纯函数：非暂停态且有 pending 工作时，距上次 encode 进展超过阈值则触发救援。
 * 阈值由调用方按运行模式提供（见 [com.xmankevin.lightspot.data.llm.prevec.PreVecTimeouts.watchdogStallMs]：
 * FULL 60s / CONCESSION 180s，避免前台低占用档慢 chunk 被误杀造成「取消-重试」循环）。
 */
internal fun shouldFirePreVectorizationWatchdog(
    paused: Boolean,
    hasActiveWork: Boolean,
    lastEncodeProgressMs: Long,
    nowMs: Long,
    stallThresholdMs: Long,
): Boolean {
    if (paused) return false
    if (!hasActiveWork) return false
    if (lastEncodeProgressMs <= 0L) return false
    return (nowMs - lastEncodeProgressMs) >= stallThresholdMs
}

/**
 * 原生实际加载的后端 → 运行模式标签。
 * qnn / neuropilot 仍显示「端侧」。Hexagon 显示「NPU（Hexagon）」。
 */
internal fun pipelineLabelFromEmbeddingBackend(backend: String): String {
    val b = backend.lowercase()
    return when {
        b.contains("hexagon") -> "NPU（Hexagon）"
        b.contains("opencl") -> "GPU (OpenCL)"
        b.contains("vulkan") -> "GPU (Vulkan)"
        b.contains("cpu") -> "CPU"
        else -> "端侧"
    }
}

/** 预向量化卡片标签：cpu 档固定 CPU；其余档按原生实际加载的后端，未加载为「端侧」。 */
internal fun resolvePreVectorizationBackendLabelsForDisplay(
    configuredMode: String,
    loadedBackend: String,
): Pair<String, String> {
    if (configuredMode.trim().lowercase() == EmbeddingBackendMode.CPU) return "CPU" to "CPU"
    val loaded = loadedBackend.trim()
    val pipeline = if (loaded.isBlank()) "端侧" else pipelineLabelFromEmbeddingBackend(loaded)
    return pipeline to pipeline
}

/** cpu 档固定 CPU；其余档未加载时返回 null（不覆盖卡片现有标签），加载后按实际后端。 */
internal fun preVectorizationCardLabelsFromConfiguredMode(
    configuredMode: String,
    loadedBackend: String = "",
): Pair<String, String>? {
    if (configuredMode.trim().lowercase() != EmbeddingBackendMode.CPU && loadedBackend.isBlank()) return null
    return resolvePreVectorizationBackendLabelsForDisplay(configuredMode, loadedBackend)
}

internal const val NOT_INTERESTED_CONSOLIDATION_TASK = "不感兴趣向量整理"

/** 不感兴趣整理只在 Kotlin 里合并已存向量，不加载 Embedding，实际跑在 CPU。 */
internal const val NOT_INTERESTED_CONSOLIDATION_RUN_MODE = "CPU"

/** 「npu」前不得紧跟字母，避免误伤 input 一类英文词。 */
private val LegacyNpuLabelRegex = Regex("qnn|neuropilot|(?<![a-z])npu")

/** 旧版历史里的 NPU 运行模式 / 后端标签（QNN NPU、NeuroPilot、mnn_qnn、端侧 NPU 等）。 */
internal fun isLegacyNpuLabel(label: String?): Boolean {
    val lower = label?.trim()?.lowercase() ?: return false
    return LegacyNpuLabelRegex.containsMatchIn(lower)
}

/**
 * 历史记录里仍带 NPU 标签的运行模式 / 后端字段改写；不需要改时返回 null。
 * 「不感兴趣向量整理」实际跑在 CPU，标 CPU；其它任务标「端侧」（真实，但不再声称具体加速器）。
 */
internal fun relabelLegacyNpuHistoryRecord(record: InferenceTaskRecord): InferenceTaskRecord? {
    val replacement = if (record.taskType == NOT_INTERESTED_CONSOLIDATION_TASK) {
        NOT_INTERESTED_CONSOLIDATION_RUN_MODE
    } else {
        "端侧"
    }
    val pipelineStale = isLegacyNpuLabel(record.modelPipeline)
    val hardwareStale = isLegacyNpuLabel(record.hardwareBackend)
    val backendStale = isLegacyNpuLabel(record.backend)
    if (!pipelineStale && !hardwareStale && !backendStale) return null
    return record.copy(
        backend = if (backendStale) replacement else record.backend,
        modelPipeline = if (pipelineStale) replacement else record.modelPipeline,
        hardwareBackend = if (hardwareStale) replacement else record.hardwareBackend,
    )
}

internal fun BackgroundPreVectorizationTaskState.withOptionalPreVectorizationPipelineLabels(
    labels: Pair<String, String>?,
): BackgroundPreVectorizationTaskState {
    val base = copy(pipelineDescription = "Embedding")
    return if (labels != null) {
        base.copy(backend = labels.first, modelPipeline = labels.second)
    } else {
        base
    }
}

/** 调度写入状态：可交互态一律 Paused，非交互态（退后台/熄屏/锁屏）为 Running（失败/已完成/带 reason 的暂停等不改写）。 */
internal fun applyPreVectorizationScheduleStatus(
    task: BackgroundPreVectorizationTaskState,
    pauseScheduling: Boolean,
): BackgroundPreVectorizationTaskState {
    if (shouldPreservePreVectorizationFailureState(task) ||
        task.status == BackgroundPreVectorizationStatus.Completed ||
        task.status == BackgroundPreVectorizationStatus.NotStarted ||
        task.status == BackgroundPreVectorizationStatus.Unavailable ||
        task.totalCount <= task.executedCount
    ) {
        return task
    }
    val scheduleStatus = if (pauseScheduling) {
        BackgroundPreVectorizationStatus.Paused
    } else {
        BackgroundPreVectorizationStatus.Running
    }
    return task.copy(status = scheduleStatus)
}

/** 从阶段/进度文案解析真实 x/y（「进度 3/10」「生成中 3/28」「TTS 合成 (2/5)」「编译分块 3/8」）。 */
internal fun parseTaskCountProgress(text: String): Pair<Int, Int>? {
    val match = Regex("""(\d+)\s*/\s*(\d+)""").find(text) ?: return null
    val value = match.groupValues[1].toIntOrNull() ?: return null
    val max = match.groupValues[2].toIntOrNull() ?: return null
    if (max <= 0) return null
    return value.coerceIn(0, max) to max
}

/** 卡片与通知统一的进度文案（executed/total）。 */
internal fun preVectorizationProgressDisplay(executedCount: Int, totalCount: Int): String =
    when {
        totalCount <= 0 -> "0/0"
        else -> "${executedCount.coerceIn(0, totalCount)}/$totalCount"
    }

/** 与推理任务卡进度行同一句：「进度 3/10」或总量未定时「进度 计算中」。 */
internal fun preVectorizationCardProgressLine(lane: BackgroundPreVectorizationTaskState): String {
    val progressText = if (lane.totalCount <= 0 &&
        (lane.status == BackgroundPreVectorizationStatus.Running ||
            lane.status == BackgroundPreVectorizationStatus.Paused)
    ) {
        "计算中"
    } else {
        lane.progressDisplay
    }
    return "进度 $progressText"
}

/**
 * 与推理任务卡阶段行对齐：加载模型中 / 向量化中 / 等待端侧任务 / 已暂停。
 * 批间空窗也写「向量化中」，禁止 Live Update 副标题停在「运行中」。
 * 标题已是能力名，这里不再重复「预向量化」。
 */
internal fun preVectorizationCardPhaseLine(
    lane: BackgroundPreVectorizationTaskState,
    embeddingLoadActive: Boolean,
    encodeActive: Boolean,
    gateWaitActive: Boolean,
    blockedByOnDevice: Boolean,
): String {
    if (lane.status == BackgroundPreVectorizationStatus.Failed) return "失败"
    if (lane.status == BackgroundPreVectorizationStatus.Paused) return "已暂停"
    if (lane.status == BackgroundPreVectorizationStatus.Completed) return "已完成"
    if (lane.status == BackgroundPreVectorizationStatus.Unavailable) return "不可用"
    if (lane.status == BackgroundPreVectorizationStatus.NotStarted) return "未开始"
    return when {
        embeddingLoadActive -> "加载模型中"
        encodeActive -> "向量化中"
        gateWaitActive || blockedByOnDevice -> "等待端侧任务"
        else -> "向量化中"
    }
}

internal fun formatPreVectorizationNotificationMessageInternal(
    lane: BackgroundPreVectorizationTaskState,
    embeddingLoadActive: Boolean,
    encodeActive: Boolean,
    gateWaitActive: Boolean,
    blockedByOnDevice: Boolean,
): String {
    val phase = preVectorizationCardPhaseLine(
        lane = lane,
        embeddingLoadActive = embeddingLoadActive,
        encodeActive = encodeActive,
        gateWaitActive = gateWaitActive,
        blockedByOnDevice = blockedByOnDevice,
    )
    val progress = preVectorizationCardProgressLine(lane)
    val shortReason = lane.failureReason?.lineSequence()?.first()?.take(40)?.takeIf { it.isNotBlank() }
    return when {
        lane.status == BackgroundPreVectorizationStatus.Failed && shortReason != null ->
            "失败：$shortReason · $progress"
        lane.status == BackgroundPreVectorizationStatus.Paused && shortReason != null ->
            "已暂停：$shortReason · $progress"
        else -> "$phase · $progress"
    }
}

/** 标准/增强预向量化两条车道是否均非运行、非暂停（预向量化批间 gate 等使用）。 */
internal fun isBackgroundPreVectorizationMainLaneIdle(state: BackgroundPreVectorizationState): Boolean {
    fun idle(t: BackgroundPreVectorizationTaskState) =
        t.status != BackgroundPreVectorizationStatus.Running &&
            t.status != BackgroundPreVectorizationStatus.Paused
    return idle(state.standard) && idle(state.enhancement)
}

/**
 * 标准/增强预向量化是否均未在 Running。
 * 不感兴趣向量整理为轻量 CPU 合并，前台预向量化 Paused 时仍可运行。
 */
internal fun isBackgroundPreVectorizationMainLaneNotRunning(state: BackgroundPreVectorizationState): Boolean {
    fun notRunning(t: BackgroundPreVectorizationTaskState) =
        t.status != BackgroundPreVectorizationStatus.Running
    return notRunning(state.standard) && notRunning(state.enhancement)
}
