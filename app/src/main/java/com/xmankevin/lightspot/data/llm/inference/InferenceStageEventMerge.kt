package com.xmankevin.lightspot.data.llm.inference
import com.xmankevin.lightspot.util.power.parsePowerMwFromStageDetail
import com.xmankevin.lightspot.util.power.typicalOnDevicePowerMw
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.podcast.PodcastInferenceStages
/**
 * 合并/合成推理阶段事件，供历史详情页时间轴与云端分步卡片展示。
 */
object InferenceStageEventMerge {

    /** 云端 HTTP 分步阶段，不得出现在端侧推理时间轴。 */
    internal val CLOUD_ONLY_STAGE_IDS: Set<String> = setOf(
        "auth",
        "request",
        "first_byte",
        "stream",
        "complete",
        "cloud_buffer",
    )

    private val ON_DEVICE_INFRASTRUCTURE_IDS = setOf(
        "load_model",
        "load_cache",
        OpenClRuntimeCachePolicy.STAGE_CACHE_LOAD,
        OpenClRuntimeCachePolicy.STAGE_CACHE_REUSE,
        OpenClRuntimeCachePolicy.STAGE_CACHE_GENERATE,
        "unload",
        "unload_skipped",
        "cloud_buffer",
    )

    private val MNN_EXECUTION_STAGE_IDS = setOf("prefill", "decode", "sample")

    fun isCloudOnlyStage(event: InferenceStageEvent): Boolean =
        event.stageId in CLOUD_ONLY_STAGE_IDS

    internal fun buildMnnExecutionStages(
        prefillUs: Long?,
        decodeUs: Long?,
        sampleUs: Long?,
    ): List<InferenceStageEvent> = buildList {
        prefillUs?.let {
            add(InferenceStageEvent("prefill", "Prefill", durationMs = (it / 1000).coerceAtLeast(1L)))
        }
        decodeUs?.let {
            add(InferenceStageEvent("decode", "Decode", durationMs = (it / 1000).coerceAtLeast(1L)))
        }
        sampleUs?.let {
            if (isNotEmpty()) {
                add(InferenceStageEvent("sample", "采样", durationMs = (it / 1000).coerceAtLeast(1L)))
            }
        }
    }

    /** 任务完成时合并 recorder 与 MNN 指标；过滤误入的云端阶段，优先 MNN prefill/decode/采样。 */
    fun mergeRecordedStageEventsWithMnn(
        recorded: List<InferenceStageEvent>,
        mnnMetrics: MnnContextMetrics,
    ): List<InferenceStageEvent>? {
        val infrastructure = recorded.filter {
            it.stageId in ON_DEVICE_INFRASTRUCTURE_IDS &&
                it.durationMs > 0L &&
                (it.status != "skipped" || it.stageId == "load_cache")
        }
        val executionFromRecorder = recorded.filter {
            it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                it.stageId !in CLOUD_ONLY_STAGE_IDS &&
                it.durationMs > 0L
        }
        val derivedExecution = buildMnnExecutionStages(
            prefillUs = mnnMetrics.prefillUs,
            decodeUs = mnnMetrics.decodeUs,
            sampleUs = mnnMetrics.sampleUs,
        )
        val recorderExecWithoutMnnDup = executionFromRecorder.filter { it.stageId !in MNN_EXECUTION_STAGE_IDS }
        val execution = when {
            derivedExecution.isNotEmpty() -> derivedExecution + recorderExecWithoutMnnDup
            executionFromRecorder.isNotEmpty() -> executionFromRecorder
            else -> emptyList()
        }
        val merged = collapseOpenClCacheProbeStages(infrastructure + execution)
        return merged.takeIf { it.isNotEmpty() }
    }

    /**
     * OpenCL 现档探针不是用户阶段。1ms 就绪检查整段丢掉；真还原/编译至多留一条。
     */
    fun collapseOpenClCacheProbeStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        if (events.none { OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId) }) return events
        val firstProbeIdx = events.indexOfFirst { OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId) }
        val restBefore = events.take(firstProbeIdx).filterNot {
            OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId)
        }
        val restAfter = events.drop(firstProbeIdx).filterNot {
            OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId)
        }
        val keep = events
            .filter { OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId) && it.durationMs > 1L }
            .maxByOrNull { it.durationMs }
        return if (keep == null) restBefore + restAfter else restBefore + keep + restAfter
    }

    fun isTtsSynthStage(event: InferenceStageEvent): Boolean =
        event.stageId.startsWith("tts_synth")

    /** 多轮 TTS stage 合并为单条「TTS 合成」（时间轴不展示 detail）。 */
    fun collapseTtsTimelineStages(stages: List<InferenceStageEvent>): List<InferenceStageEvent> {
        val tts = stages.filter { isTtsSynthStage(it) }
        if (tts.isEmpty()) return emptyList()
        val totalMs = tts.sumOf { it.durationMs.coerceAtLeast(0L) }.coerceAtLeast(1L)
        return listOf(
            InferenceStageEvent(
                stageId = "tts_synth",
                label = "TTS 合成",
                durationMs = totalMs,
            ),
        )
    }

    /** 播客 M4A 阶段 detail 解析为「音频编码器」指标行。 */
    fun formatPodcastEncodeMetricsRow(stageEvents: List<InferenceStageEvent>?): Pair<String, String>? {
        val encode = stageEvents.orEmpty().firstOrNull { it.stageId == PodcastInferenceStages.STAGE_ENCODE_M4A }
            ?: return null
        val detail = encode.detail ?: return null
        val codec = detail.substringAfter("codec=", "").substringBefore(";").trim()
        if (codec.isEmpty()) return null
        val channels = detail.substringAfter("channels=", "").substringBefore(";").trim()
        val hw = detail.substringAfter("hw=", "").substringBefore(";").trim()
        val fallback = detail.substringAfter("fallback=", "").trim().takeIf { it.isNotEmpty() }
        val value = buildString {
            append(codec)
            if (channels.isNotEmpty()) append(" · ${channels}ch")
            if (hw.equals("true", ignoreCase = true)) append(" · 硬件")
            if (hw.equals("false", ignoreCase = true)) append(" · 软件")
            fallback?.let { append(" · 已回退") }
        }
        return "音频编码器" to value
    }

    /**
     * 端云协同 TTS 吞吐（指标面板/脚注，非四宫格列1）。
     * 优先 chars/detail；无字符数时退化为 轮数 / TTS 总秒。
     */
    fun computeTtsThroughput(record: InferenceTaskRecord): Pair<String, String>? {
        val stages = record.stageEvents.orEmpty().filter { isTtsSynthStage(it) }
        if (stages.isEmpty()) return null
        val totalMs = stages.sumOf { it.durationMs.coerceAtLeast(0L) }
        if (totalMs <= 0L) return null
        val totalSec = totalMs / 1000.0
        if (totalSec <= 0.0) return null
        val totalChars = stages.sumOf { parseTtsCharsFromStageDetail(it.detail) }
        if (totalChars > 0) {
            val charsPerSec = totalChars / totalSec
            if (!charsPerSec.isFinite() || charsPerSec <= 0.0) return null
            return "TTS 吞吐" to String.format(java.util.Locale.US, "%.1f 字/秒", charsPerSec)
        }
        val rounds = stages.size.coerceAtLeast(1)
        val roundsPerSec = rounds / totalSec
        if (!roundsPerSec.isFinite() || roundsPerSec <= 0.0) return null
        return "TTS 吞吐" to String.format(java.util.Locale.US, "%.1f 轮/秒", roundsPerSec)
    }

    private fun parseTtsCharsFromStageDetail(detail: String?): Int {
        if (detail.isNullOrBlank()) return 0
        val match = Regex("""chars=(\d+)""").find(detail) ?: return 0
        return match.groupValues[1].toIntOrNull() ?: 0
    }

    /** hybrid 任务指标：N > 1 时展示「N 轮 · 约 X ms/轮」。 */
    fun formatHybridTtsMetricsRow(stageEvents: List<InferenceStageEvent>?): Pair<String, String>? {
        val rounds = stageEvents.orEmpty().filter { isTtsSynthStage(it) }
        val n = rounds.size
        if (n <= 1) return null
        val totalMs = rounds.sumOf { it.durationMs.coerceAtLeast(0L) }.coerceAtLeast(1L)
        val perRound = (totalMs / n).coerceAtLeast(1L)
        return "TTS 合成" to "$n 轮 · 约 $perRound ms/轮"
    }

    fun estimateTtsEnergyMWhFromStages(
        stageEvents: List<InferenceStageEvent>?,
        taskType: String,
    ): Double {
        val tts = stageEvents.orEmpty().filter { isTtsSynthStage(it) }
        if (tts.isEmpty()) return 0.0
        return tts.sumOf { stage ->
            val mw = parsePowerMwFromStageDetail(stage.detail)
                ?: typicalOnDevicePowerMw(modelPipeline = null, taskType = taskType)
            mw * stage.durationMs.coerceAtLeast(0L) / 3_600_000.0
        }
    }

    /** 端云协同详情页：云端 HTTP → TTS → 封装/落盘 → 任务完成（HTTP「完成」不插在 TTS 前）。 */
    fun resolveHybridStagesForRecord(record: InferenceTaskRecord): List<InferenceStageEvent> {
        val raw = record.stageEvents.orEmpty().filter {
            it.status != "skipped" && it.durationMs > 0L
        }
        val sourceMs = sourceSelectionDurationMs(raw)
        return buildPodcastPipelineTimeline(
            raw = raw,
            cloudDurationFallbackMs = (record.durationMs - sourceMs).coerceAtLeast(1L),
            includeCloudHttp = true,
        )
    }

    /** 从 stage 事件中提取主题选材段（Embedding 编码 / KNN / 关键词选材），供时间轴前置。 */
    private fun extractSourceSelectionStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> =
        events.filter {
            SummaryInferenceStages.isSourceSelectionStage(it) &&
                it.durationMs > 0L &&
                it.status != "skipped"
        }

    private fun sourceSelectionDurationMs(events: List<InferenceStageEvent>): Long =
        extractSourceSelectionStages(events).sumOf { it.durationMs.coerceAtLeast(0L) }

    private fun buildPodcastPipelineTimeline(
        raw: List<InferenceStageEvent>,
        cloudDurationFallbackMs: Long,
        includeCloudHttp: Boolean,
    ): List<InferenceStageEvent> {
        val sourceSelection = extractSourceSelectionStages(raw)
        val pipelineRaw = raw.filter { !SummaryInferenceStages.isSourceSelectionStage(it) }
        val ttsMs = pipelineRaw.filter { isTtsSynthStage(it) }.sumOf { it.durationMs.coerceAtLeast(0L) }
        val ttsPrepMs = pipelineRaw.filter { PodcastInferenceStages.isTtsPrepStage(it) }
            .sumOf { it.durationMs.coerceAtLeast(0L) }
        val postMs = pipelineRaw.filter { PodcastInferenceStages.isPostTtsStage(it) }.sumOf { it.durationMs.coerceAtLeast(0L) }
        val cloudHttpRaw = pipelineRaw.filter {
            isCloudOnlyStage(it) &&
                it.stageId != "complete" &&
                !isTtsSynthStage(it) &&
                !PodcastInferenceStages.isTtsPrepStage(it) &&
                !PodcastInferenceStages.isPostTtsStage(it)
        }
        val cloud = if (includeCloudHttp) {
            resolveCloudStagesForRecord(
                stageEvents = cloudHttpRaw,
                durationMs = (cloudDurationFallbackMs - ttsMs - ttsPrepMs - postMs).coerceAtLeast(1L),
            ).filter { it.stageId != "complete" }
        } else {
            emptyList()
        }
        var rewrite = resolvePodcastRewriteStages(pipelineRaw)
        val ttsInit = pipelineRaw.filter { it.stageId == PodcastInferenceStages.STAGE_TTS_SESSION_INIT }
        val ttsAssembly = pipelineRaw.filter { it.stageId == PodcastInferenceStages.STAGE_PCM_ASSEMBLY }
        var tts = collapseTtsTimelineStages(pipelineRaw)
        val post = PodcastInferenceStages.orderedPostTtsStages(pipelineRaw)
        val postTotalMs = post.sumOf { it.durationMs.coerceAtLeast(0L) }
        if (!includeCloudHttp) {
            val rewriteMs = rewrite.sumOf { it.durationMs.coerceAtLeast(0L) }
            val accountedMs = rewriteMs + ttsInit.sumOf { it.durationMs.coerceAtLeast(0L) } +
                ttsAssembly.sumOf { it.durationMs.coerceAtLeast(0L) } +
                tts.sumOf { it.durationMs.coerceAtLeast(0L) } + postTotalMs +
                cloud.sumOf { it.durationMs.coerceAtLeast(0L) }
            if (tts.isEmpty()) {
                val remainingMs = (cloudDurationFallbackMs - accountedMs).coerceAtLeast(0L)
                if (remainingMs >= 200L) {
                    tts = listOf(
                        InferenceStageEvent(
                            stageId = "tts_synth",
                            label = "TTS 合成",
                            durationMs = remainingMs,
                        ),
                    )
                }
            } else {
                val maxRewriteMs = (cloudDurationFallbackMs - tts.sumOf { it.durationMs.coerceAtLeast(0L) } - postTotalMs)
                    .coerceAtLeast(1L)
                rewrite = capStageListDuration(rewrite, maxRewriteMs)
            }
        }
        val terminal = listOf(PodcastInferenceStages.taskCompleteStage())
        return buildList {
            addAll(sourceSelection)
            addAll(cloud)
            addAll(rewrite)
            addAll(ttsInit)
            addAll(tts)
            addAll(ttsAssembly)
            addAll(post)
            addAll(terminal)
        }
    }

    private fun capStageListDuration(
        stages: List<InferenceStageEvent>,
        maxMs: Long,
    ): List<InferenceStageEvent> {
        if (stages.isEmpty()) return stages
        val total = stages.sumOf { it.durationMs.coerceAtLeast(0L) }
        if (total <= maxMs) return stages
        val scale = maxMs.toDouble() / total.toDouble()
        return stages.map { stage ->
            stage.copy(durationMs = (stage.durationMs * scale).toLong().coerceAtLeast(1L))
        }
    }

    /** 端侧播客改写（load/prefill/decode 等），不含选材、TTS 与云端 HTTP。 */
    private fun resolvePodcastRewriteStages(raw: List<InferenceStageEvent>): List<InferenceStageEvent> {
        val filtered = raw.filter {
            !SummaryInferenceStages.isSourceSelectionStage(it) &&
                !isTtsSynthStage(it) &&
                !PodcastInferenceStages.isTtsPrepStage(it) &&
                !PodcastInferenceStages.isPostTtsStage(it) &&
                !PodcastInferenceStages.isTaskTerminalStage(it) &&
                !isCloudOnlyStage(it)
        }
        if (filtered.isEmpty()) return emptyList()
        val infra = filtered.filter {
            it.stageId in ON_DEVICE_INFRASTRUCTURE_IDS || isLoadEmbeddingStage(it)
        }
        val execution = filtered.filter {
            it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS && !isLoadEmbeddingStage(it)
        }
        val timeline = infra + execution
        return if (timeline.isEmpty()) emptyList() else mergeAdjacentTimelineStages(timeline)
    }

    private val cloudStageLabels = mapOf(
        "auth" to "鉴权",
        "request" to "请求",
        "first_byte" to "首包",
        "stream" to "流式",
        "complete" to "完成",
        "cloud_buffer" to "云端缓冲",
    )

    /** 将多次 HTTP 调用的同 stageId 耗时累加，并过滤无效阶段。 */
    fun mergeCloudStageEvents(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        if (events.isEmpty()) return emptyList()
        val order = listOf("cloud_buffer", "auth", "request", "first_byte", "stream", "complete")
        val grouped = events
            .filter { it.status != "skipped" && it.status != "n/a" }
            .groupBy { it.stageId }
            .mapValues { (_, list) ->
                list.sumOf { it.durationMs.coerceAtLeast(0L) }
            }
            .filterValues { it > 0L }
        return order.mapNotNull { id ->
            val ms = grouped[id] ?: return@mapNotNull null
            InferenceStageEvent(
                stageId = id,
                label = cloudStageLabels[id] ?: events.firstOrNull { it.stageId == id }?.label ?: id,
                durationMs = ms,
            )
        }
    }

    /** 无分步记录时，按总耗时拆分云端各阶段（同步 JSON 场景）。 */
    fun synthesizeCloudStagesFromTotalDuration(durationMs: Long): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val overhead = 2L // auth + complete
        val body = (total - overhead).coerceAtLeast(1L)
        val request = (body * 0.12).toLong().coerceAtLeast(1L)
        val firstByte = (body * 0.18).toLong().coerceAtLeast(1L)
        val stream = (body - request - firstByte).coerceAtLeast(1L)
        return listOf(
            InferenceStageEvent("auth", "鉴权", durationMs = 1L),
            InferenceStageEvent("request", "请求", durationMs = request),
            InferenceStageEvent("first_byte", "首包", durationMs = firstByte),
            InferenceStageEvent("stream", "流式", durationMs = stream),
            InferenceStageEvent("complete", "完成", durationMs = 1L),
        )
    }

    fun resolveCloudStagesForRecord(
        stageEvents: List<InferenceStageEvent>?,
        durationMs: Long,
    ): List<InferenceStageEvent> {
        val raw = stageEvents.orEmpty()
        if (raw.any { it.stageId.startsWith("volc_") }) {
            return alignCloudStagesToWallClock(mergeVolcPodcastDisplayStages(raw), durationMs)
        }
        val sourceSelection = extractSourceSelectionStages(raw)
        val sourceSelectionMs = sourceSelectionDurationMs(raw)
        val cloudRaw = raw.filter { !SummaryInferenceStages.isSourceSelectionStage(it) }
        val merged = mergeCloudStageEvents(cloudRaw)
        val cloud = if (merged.size >= 2) {
            merged
        } else {
            synthesizeCloudStagesFromTotalDuration(
                (durationMs - sourceSelectionMs).coerceAtLeast(1L),
            )
        }
        return alignCloudStagesToWallClock(sourceSelection + cloud, durationMs)
    }

    /**
     * 分步耗时（多为 HTTP 实测）与任务墙钟 [wallClockMs] 对齐：不足时补「排队与调度」，超出时按比例收敛。
     */
    internal fun alignCloudStagesToWallClock(
        stages: List<InferenceStageEvent>,
        wallClockMs: Long,
    ): List<InferenceStageEvent> {
        if (stages.isEmpty()) return stages
        val target = wallClockMs.coerceAtLeast(1L)
        val total = stages.sumOf { it.durationMs.coerceAtLeast(0L) }
        if (total == target) return stages
        if (total < target) {
            val gap = target - total
            val sourceSelection = extractSourceSelectionStages(stages)
            val pipeline = stages.filter { !SummaryInferenceStages.isSourceSelectionStage(it) }
            return sourceSelection + listOf(
                InferenceStageEvent(
                    stageId = "pipeline_overhead",
                    label = "排队与调度",
                    durationMs = gap,
                ),
            ) + pipeline
        }
        return normalizeStagesToDuration(stages, target)
    }

    /** 火山播客历史记录：将旧版多轮 volc_round_* 合并为单一「流式」段，避免时间轴过碎。 */
    fun mergeVolcPodcastDisplayStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        val sourceSelection = extractSourceSelectionStages(events)
        val pipelineEvents = events.filter { !SummaryInferenceStages.isSourceSelectionStage(it) }
        val volcEvents = pipelineEvents.filter { it.stageId.startsWith("volc_") && it.durationMs > 0L }
        val headMs = volcEvents.filter { it.stageId == "volc_head" }.sumOf { it.durationMs }
        val dialogueMs = volcEvents
            .filter { it.stageId.startsWith("volc_round_") || it.stageId == "volc_dialogue" }
            .sumOf { it.durationMs }
        val streamFromVolc = dialogueMs.takeIf { it > 0L }
        val streamMs = streamFromVolc
            ?: pipelineEvents.filter { it.stageId == "stream" }.sumOf { it.durationMs }.takeIf { it > 0L }
        val streamStages = buildList {
            if (headMs > 0L) {
                add(InferenceStageEvent("volc_head", "片头音乐", durationMs = headMs))
            }
            if (streamMs != null) {
                add(InferenceStageEvent("stream", "流式音频", durationMs = streamMs))
            }
        }
        val base = mergeCloudStageEvents(
            pipelineEvents.filter { !it.stageId.startsWith("volc_") && it.stageId != "stream" },
        ).filter { it.stageId != "stream" && it.stageId != "complete" }
        val complete = mergeCloudStageEvents(pipelineEvents).filter { it.stageId == "complete" }
        return sourceSelection + base + streamStages + complete
    }

    /** 从分步记录推导云端首包/流式耗时（Volc TTS 等未写入 metrics 时的兜底）。 */
    fun deriveCloudMetricsFromStageEvents(events: List<InferenceStageEvent>?): Pair<Long?, Long?> {
        if (events.isNullOrEmpty()) return null to null
        val authMs = events.filter { it.stageId == "auth" }.sumOf { it.durationMs }
        val requestMs = events.filter { it.stageId == "request" }.sumOf { it.durationMs }
        val firstByteMs = events.filter { it.stageId == "first_byte" }.sumOf { it.durationMs }
        val firstTokenMs = (authMs + requestMs + firstByteMs).takeIf { it > 0L }
        val streamMs = events.filter {
            it.stageId == "stream" || it.stageId.startsWith("volc_")
        }.sumOf { it.durationMs }.takeIf { it > 0L }
        return firstTokenMs to streamMs
    }

    private fun isLoadEmbeddingStage(event: InferenceStageEvent): Boolean =
        PreVecStageEvents.isLoadEmbeddingStage(event)

    private fun isPreVecEncodeStage(event: InferenceStageEvent): Boolean =
        PreVecStageEvents.isPreVecEncodeStage(event)

    /**
     * 合并列表中相邻且同类阶段（同 stageId 前缀族），用于其它端侧任务时间轴。
     */
    fun mergeAdjacentTimelineStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        if (events.size <= 1) return events
        fun kindOf(e: InferenceStageEvent): String = when {
            SummaryInferenceStages.isSummarySourceStage(e) -> "source_selection"
            isLoadEmbeddingStage(e) -> "load"
            e.stageId.startsWith("encode_chunk_") -> "encode_chunk"
            e.stageId == "encode" -> "encode"
            e.stageId == "consolidate" -> "consolidate"
            e.stageId == "prefill" -> "prefill"
            e.stageId == "decode" -> "decode"
            else -> e.stageId
        }
        val out = mutableListOf<InferenceStageEvent>()
        var cur = events.first()
        var curKind = kindOf(cur)
        for (i in 1 until events.size) {
            val next = events[i]
            val nextKind = kindOf(next)
            if (nextKind == curKind) {
                cur = cur.copy(durationMs = cur.durationMs + next.durationMs)
            } else {
                out.add(cur)
                cur = next
                curKind = nextKind
            }
        }
        out.add(cur)
        return out
    }

    /** AI 画像：S1 收集 → S2 NI 特征 → S3 LLM → S4 写入。 */
    fun buildAiProfileStages(
        durationMs: Long,
        stageCollectMs: Long,
        stageNiMs: Long,
        stageLlmMs: Long,
        usedCloud: Boolean,
    ): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val collect = stageCollectMs.coerceIn(0L, total)
        val ni = stageNiMs.coerceIn(0L, (total - collect).coerceAtLeast(0L))
        val llm = stageLlmMs.coerceIn(1L, (total - collect - ni).coerceAtLeast(1L))
        val write = (total - collect - ni - llm).coerceAtLeast(0L)
        val llmLabel = if (usedCloud) "云端生成总结" else "端侧生成总结"
        val llmStageId = if (usedCloud) "cloud_http" else "decode"
        return listOfNotNull(
            InferenceStageEvent(
                stageId = "collect",
                label = "收集特征",
                durationMs = collect.coerceAtLeast(1L),
            ),
            if (ni > 0L) {
                InferenceStageEvent(stageId = "ni_features", label = "NI 特征", durationMs = ni)
            } else {
                null
            },
            InferenceStageEvent(
                stageId = llmStageId,
                label = llmLabel,
                durationMs = llm,
            ),
            if (write > 0L) {
                InferenceStageEvent(stageId = "write_profile", label = "写入画像", durationMs = write)
            } else {
                null
            },
        )
    }

    /**
     * AI 画像历史时间轴：收集/NI + LLM 细粒度阶段（云侧 HTTP 或端侧 MNN）+ 写入。
     * 与 [buildAiProfileStages] 不同，LLM 段使用实测分步而非单块墙钟。
     */
    fun buildAiProfileHistoryStageEvents(
        durationMs: Long,
        stageCollectMs: Long,
        stageNiMs: Long,
        llmExecutionStages: List<InferenceStageEvent>,
    ): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val collect = stageCollectMs.coerceIn(0L, total)
        val ni = stageNiMs.coerceIn(0L, (total - collect).coerceAtLeast(0L))
        val llmSum = llmExecutionStages.sumOf { it.durationMs.coerceAtLeast(0L) }.coerceAtLeast(1L)
        val write = (total - collect - ni - llmSum).coerceAtLeast(0L)
        return buildList {
            add(
                InferenceStageEvent(
                    stageId = "collect",
                    label = "收集特征",
                    durationMs = collect.coerceAtLeast(1L),
                ),
            )
            if (ni > 0L) {
                add(InferenceStageEvent(stageId = "ni_features", label = "NI 特征", durationMs = ni))
            }
            addAll(llmExecutionStages)
            if (write > 0L) {
                add(InferenceStageEvent(stageId = "write_profile", label = "写入画像", durationMs = write))
            }
        }
    }

    /**
     * 将阶段耗时按比例归一到任务墙钟，避免阶段总和显著偏离 [targetDurationMs]。
     * 规则：保持顺序与标签不变；优先按比例缩放，最终总和精确对齐目标值。
     */
    fun normalizeStagesToDuration(
        stages: List<InferenceStageEvent>,
        targetDurationMs: Long,
    ): List<InferenceStageEvent> {
        if (stages.isEmpty()) return stages
        val target = targetDurationMs.coerceAtLeast(1L)
        val weights = stages.map { it.durationMs.coerceAtLeast(0L) }
        val total = weights.sum()
        if (total <= 0L) return stages
        if (total == target) return stages
        if (stages.size == 1) return listOf(stages.first().copy(durationMs = target))
        if (target < stages.size.toLong()) return stages

        val raw = DoubleArray(stages.size)
        val normalized = MutableList(stages.size) { 0L }
        for (i in stages.indices) {
            raw[i] = weights[i].toDouble() * target.toDouble() / total.toDouble()
            normalized[i] = kotlin.math.floor(raw[i]).toLong().coerceAtLeast(1L)
        }

        var current = normalized.sum()
        if (current < target) {
            var remain = (target - current).toInt()
            val order = normalized.indices.sortedWith(
                compareByDescending<Int> { raw[it] - kotlin.math.floor(raw[it]) }
                    .thenByDescending { weights[it] }
                    .thenBy { it },
            )
            var cursor = 0
            while (remain > 0) {
                val idx = order[cursor % order.size]
                normalized[idx] = normalized[idx] + 1L
                remain--
                cursor++
            }
            current = normalized.sum()
        }
        if (current > target) {
            var overflow = current - target
            val order = normalized.indices.sortedWith(
                compareByDescending<Int> { normalized[it] }
                    .thenByDescending { weights[it] }
                    .thenBy { it },
            )
            for (idx in order) {
                if (overflow <= 0L) break
                val canReduce = (normalized[idx] - 1L).coerceAtLeast(0L)
                if (canReduce <= 0L) continue
                val reduce = minOf(canReduce, overflow)
                normalized[idx] = normalized[idx] - reduce
                overflow -= reduce
            }
            if (overflow > 0L) return stages
        }

        return stages.mapIndexed { index, stage ->
            stage.copy(durationMs = normalized[index])
        }
    }

    /** 端侧 AI 速览批量等无 MNN 分步时的兜底时间轴。 */
    fun buildOnDeviceInsightFallbackStages(durationMs: Long): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val load = (total * 0.08).toLong().coerceAtLeast(1L)
        val prefill = (total * 0.32).toLong().coerceAtLeast(1L)
        val decode = (total - load - prefill).coerceAtLeast(1L)
        return normalizeStagesToDuration(
            stages = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = load),
                InferenceStageEvent("prefill", "Prefill", durationMs = prefill),
                InferenceStageEvent("decode", "Decode", durationMs = decode),
            ),
            targetDurationMs = total,
        )
    }

    private fun resolveOnDeviceInsightStagesForRecord(
        record: InferenceTaskRecord,
        filtered: List<InferenceStageEvent>,
    ): List<InferenceStageEvent> {
        val sourceSelection = extractSourceSelectionStages(filtered)
        val nonSource = filtered.filter { !SummaryInferenceStages.isSourceSelectionStage(it) }
        val infra = nonSource.filter {
            (it.stageId in ON_DEVICE_INFRASTRUCTURE_IDS || isLoadEmbeddingStage(it)) &&
                it.stageId != "unload" &&
                !isTtsSynthStage(it)
        }
        val mnnExecution = buildMnnExecutionStages(record.prefillUs, record.decodeUs, record.sampleUs)
        val executionFromEvents = nonSource.filter {
            it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                !isLoadEmbeddingStage(it) &&
                it.stageId !in MNN_EXECUTION_STAGE_IDS &&
                !isTtsSynthStage(it)
        }
        val execution = if (mnnExecution.isNotEmpty()) {
            mnnExecution + executionFromEvents
        } else {
            nonSource.filter {
                it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                    !isLoadEmbeddingStage(it) &&
                    !isTtsSynthStage(it)
            }
        }
        val resolved = (sourceSelection + mergeAdjacentTimelineStages(infra + execution))
            .takeIf { it.isNotEmpty() }
            ?: buildOnDeviceInsightFallbackStages(record.durationMs)
        return normalizeStagesToDuration(resolved, record.durationMs)
    }

    /** AI 搜索 Embedding 段阶段顺序：加载 → Query 编码 → KNN 检索 → RRF 融合。 */
    private val AI_SEARCH_EMBED_STAGE_ORDER = listOf(
        "embed_load_model",
        "embed_encode_query",
        "embed_knn_search",
        "embed_rrf_fusion",
    )

    private fun isAiSearchEmbedStage(event: InferenceStageEvent): Boolean =
        event.stageId.startsWith("embed_")

    /**
     * 端侧 AI 搜索时间轴（三.8）：先「主模型 Query 扩展」（加载 Main → Prefill → Decode → 采样），
     * 再「Embedding 检索」（加载 Embedding → Query 向量编码 → KNN 检索 → RRF 融合）。
     * 主模型执行段优先用 MNN 实测 prefill/decode/采样，缺失时回退到记录事件；
     * 全无事件（运行中/事件丢失）时按墙钟兜底拆「Query 扩展 + Embedding 检索」两段，保证总和贴合 durationMs。
     */
    internal fun resolveAiSearchStagesForRecord(
        record: InferenceTaskRecord,
        filtered: List<InferenceStageEvent>,
    ): List<InferenceStageEvent> {
        // 主模型加载（load_model / load_cache），排除 Embedding 段与 unload（unload 在 Query 扩展结束后记录，放进检索时间轴会错序且无意义）。
        val mainInfra = filtered.filter {
            (it.stageId == "load_model" ||
                it.stageId.startsWith("load_model_") ||
                it.stageId == "load_cache" ||
                OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId)) &&
                !isAiSearchEmbedStage(it)
        }
        val mnnExecution = buildMnnExecutionStages(record.prefillUs, record.decodeUs, record.sampleUs)
        val mainExecFromEvents = filtered.filter { it.stageId in MNN_EXECUTION_STAGE_IDS }
        val mainExecution = if (mnnExecution.isNotEmpty()) mnnExecution else mainExecFromEvents
        val mainTimeline = mergeAdjacentTimelineStages(mainInfra + mainExecution)
        // Embedding 段按规范顺序取已记录阶段。
        val embedStages = AI_SEARCH_EMBED_STAGE_ORDER.mapNotNull { id ->
            filtered.firstOrNull { it.stageId == id }
        }
        val timeline = mainTimeline + embedStages
        if (timeline.isEmpty()) {
            val total = record.durationMs.coerceAtLeast(2L)
            val expand = (total * 0.5).toLong().coerceAtLeast(1L)
            val search = (total - expand).coerceAtLeast(1L)
            return listOf(
                InferenceStageEvent("query_expansion", "Query 扩展（主模型）", durationMs = expand),
                InferenceStageEvent("embed_search", "Embedding 检索", durationMs = search),
            )
        }
        // 缺少 Embedding 段（事件丢失/运行中）且墙钟显著大于已记录之和时，补一条「Embedding 检索」贴合总耗时。
        if (embedStages.isEmpty()) {
            val accounted = timeline.sumOf { it.durationMs.coerceAtLeast(0L) }
            val remaining = record.durationMs - accounted
            if (remaining > 50L) {
                return timeline + InferenceStageEvent("embed_search", "Embedding 检索", durationMs = remaining)
            }
        }
        return timeline
    }

    fun resolveOnDeviceStagesForRecord(record: InferenceTaskRecord): List<InferenceStageEvent>? {
        val filtered = collapseOpenClCacheProbeStages(
            record.stageEvents?.filter {
                it.stageId != "unload_skipped" &&
                    (it.status != "skipped" || it.stageId == "load_cache") &&
                    it.durationMs > 0L &&
                    !isCloudOnlyStage(it)
            }.orEmpty(),
        )
        if (OpenClChunkCompileMetrics.isTask(record.taskType)) {
            return filtered.takeIf { it.isNotEmpty() }
                ?: listOf(
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.STAGE_FALLBACK,
                        "OpenCL 分块编译",
                        durationMs = record.durationMs.coerceAtLeast(1L),
                    ),
                )
        }
        // 三.8：端侧 AI 搜索专用折叠（主模型 Query 扩展 → Embedding 检索），优先于通用端侧规则；云端 AI 搜索走云端阶段。
        if (record.taskType == "AI 搜索" && !record.backend.contains("云端")) {
            return resolveAiSearchStagesForRecord(record, filtered).takeIf { it.isNotEmpty() }
        }
        if (filtered.isNotEmpty()) {
            if (record.taskType == "AI 速览") {
                return resolveOnDeviceInsightStagesForRecord(record, filtered).takeIf { it.isNotEmpty() }
            }
            when (record.taskType) {
                "后台预向量化", "后台增强预向量化" -> {
                    val phase = if (record.taskType == "后台增强预向量化") {
                        SemanticSearchHelper.PreVecPhase.ENHANCEMENT
                    } else {
                        SemanticSearchHelper.PreVecPhase.STANDARD
                    }
                    val batchLoadMs = filtered.filter { isLoadEmbeddingStage(it) }.sumOf { it.durationMs }
                    val batchEncodeMs = filtered.filter { isPreVecEncodeStage(it) }.sumOf { it.durationMs }
                    val fallbackLoad = batchLoadMs.takeIf { it > 0L }
                        ?: (record.durationMs * 0.12).toLong().coerceAtLeast(0L)
                    val fallbackEncode = batchEncodeMs.takeIf { it > 0L }
                        ?: (record.durationMs - fallbackLoad).coerceAtLeast(1L)
                    return PreVecStageEvents.collapsePreVecTimelineStages(
                        stages = filtered,
                        itemCount = record.itemCount ?: 0,
                        encodePhase = phase,
                        fallbackLoadMs = fallbackLoad,
                        fallbackEncodeMs = fallbackEncode,
                    )
                }
            }
            if (record.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE ||
                record.taskType == "AI 分流"
            ) {
                val triageCache = filtered.filter { OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId) }
                val triageExec = filtered.filter {
                    it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                        !isLoadEmbeddingStage(it) &&
                        !isTtsSynthStage(it)
                }
                val mergedExec = mergeAdjacentTimelineStages(triageCache + triageExec)
                return mergedExec.takeIf { it.isNotEmpty() }
            }
            if (record.taskType.contains("播客")) {
                val raw = filtered.toMutableList()
                if (raw.none { it.stageId in MNN_EXECUTION_STAGE_IDS }) {
                    raw.addAll(
                        buildMnnExecutionStages(
                            prefillUs = record.prefillUs,
                            decodeUs = record.decodeUs,
                            sampleUs = record.sampleUs,
                        ),
                    )
                }
                val sourceMs = sourceSelectionDurationMs(raw)
                val timeline = buildPodcastPipelineTimeline(
                    raw = raw,
                    cloudDurationFallbackMs = (record.durationMs - sourceMs).coerceAtLeast(1L),
                    includeCloudHttp = false,
                )
                return timeline.takeIf { it.isNotEmpty() }
            }
            val sourceSelection = extractSourceSelectionStages(filtered)
            val infra = filtered.filter {
                (it.stageId in ON_DEVICE_INFRASTRUCTURE_IDS || isLoadEmbeddingStage(it)) &&
                    !SummaryInferenceStages.isSourceSelectionStage(it)
            }
            val mnnExecution = buildMnnExecutionStages(record.prefillUs, record.decodeUs, record.sampleUs)
            val execFromEvents = filtered.filter {
                it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                    !isLoadEmbeddingStage(it) &&
                    it.stageId !in MNN_EXECUTION_STAGE_IDS &&
                    !isTtsSynthStage(it) &&
                    !SummaryInferenceStages.isSourceSelectionStage(it)
            }
            val execution = when {
                mnnExecution.isNotEmpty() -> mnnExecution + execFromEvents
                execFromEvents.isNotEmpty() -> filtered.filter {
                    it.stageId !in ON_DEVICE_INFRASTRUCTURE_IDS &&
                        !isLoadEmbeddingStage(it) &&
                        !isTtsSynthStage(it) &&
                        !SummaryInferenceStages.isSourceSelectionStage(it)
                }
                else -> emptyList()
            }
            val ttsStages = filtered.filter { isTtsSynthStage(it) }
            val nonTtsExec = execution.filter { !isTtsSynthStage(it) }
            val timeline = sourceSelection + infra + nonTtsExec
            val mergedExec = if (record.taskType == "翻译") {
                timeline
            } else {
                mergeAdjacentTimelineStages(timeline)
            }
            val merged = mergedExec + collapseTtsTimelineStages(ttsStages)
            if (merged.isNotEmpty()) return merged
        }
        val derivedOnly = buildMnnExecutionStages(record.prefillUs, record.decodeUs, record.sampleUs)
        if (derivedOnly.isNotEmpty()) return derivedOnly
        return when (record.taskType) {
            "后台预向量化", "后台增强预向量化" -> {
                val phase = if (record.taskType == "后台增强预向量化") {
                    SemanticSearchHelper.PreVecPhase.ENHANCEMENT
                } else {
                    SemanticSearchHelper.PreVecPhase.STANDARD
                }
                val stored = record.stageEvents.orEmpty().filter {
                    it.stageId != "unload_skipped" &&
                        (it.status != "skipped" || it.stageId == "load_cache") &&
                        it.durationMs > 0L
                }
                if (stored.isNotEmpty()) {
                    PreVecStageEvents.collapsePreVecTimelineStages(
                        stages = stored,
                        itemCount = record.itemCount ?: 0,
                        encodePhase = phase,
                        fallbackLoadMs = (record.durationMs * 0.12).toLong(),
                        fallbackEncodeMs = (record.durationMs * 0.88).toLong(),
                    )
                } else {
                    PreVecStageEvents.buildEmbeddingTaskStageEvents(
                        record.durationMs,
                        loadMs = (record.durationMs * 0.12).toLong(),
                        itemCount = record.itemCount ?: 0,
                    )
                }
            }
            "不感兴趣向量整理" -> {
                val stored = record.stageEvents.orEmpty()
                if (stored.isNotEmpty()) stored
                else PreVecStageEvents.buildNotInterestedConsolidationStages(
                    durationMs = record.durationMs,
                    loadMs = (record.durationMs * 0.12).toLong(),
                    mergedRows = record.itemCount ?: 0,
                )
            }
            "AI 速览" ->
                if (!record.backend.contains("云端")) resolveOnDeviceInsightStagesForRecord(record, emptyList()) else null
            "AI 画像" -> {
                val stored = record.stageEvents.orEmpty()
                if (stored.isNotEmpty()) stored
                else buildAiProfileStages(
                    durationMs = record.durationMs,
                    stageCollectMs = (record.durationMs * 0.15).toLong(),
                    stageNiMs = (record.durationMs * 0.15).toLong(),
                    stageLlmMs = (record.durationMs * 0.55).toLong(),
                    usedCloud = record.backend.contains("云端"),
                )
            }
            else -> null
        }
    }
}
