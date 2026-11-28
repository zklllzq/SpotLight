package com.xmankevin.lightspot.data.llm.podcast
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialMissingException
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.ON_DEVICE_TTS_MAX_CHUNK_CHARS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.ON_DEVICE_TTS_OUTER_CHUNK_GAP_MS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.ON_DEVICE_TTS_PARAGRAPH_GAP_MS
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.TtsAudioWithRounds
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.remote.PodcastResult
import com.xmankevin.lightspot.data.remote.VolcEngineTtsApi
import com.xmankevin.lightspot.native.MnnNative
import com.xmankevin.lightspot.native.TtsAudioResult
import com.xmankevin.lightspot.data.podcast.PodcastIntroBed
import com.xmankevin.lightspot.data.podcast.PodcastScriptCompletenessGuard
import com.xmankevin.lightspot.data.podcast.PodcastScriptSanitizer
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard
import com.xmankevin.lightspot.data.tts.TtsPodcastProsody
import com.xmankevin.lightspot.data.tts.TtsTextNormalizer
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.AiCapabilityDisabledException
import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.CloudPodcastGenResult
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.inference.AiTaskLatencyTracker
import com.xmankevin.lightspot.data.llm.inference.TtsStageRecorder
import com.xmankevin.lightspot.data.llm.inference.VolcEngineTtsTelemetryBridge
import com.xmankevin.lightspot.data.llm.policy.ForcedBackendStrictLoadPolicy
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
class PodcastRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    fun splitTextForOnDeviceTts(text: String, maxChunkChars: Int): List<String> =
        com.xmankevin.lightspot.data.tts.TtsOnDeviceChunkSplitter.split(text, maxChunkChars)

    /**
     * 文本转语音：端侧播客合成统一使用 Android 系统 TTS（[com.xmankevin.lightspot.native.SystemTtsService]），
     * 超长文本按标点切分逐段合成并插入短静音后拼接。
     *
     * @param forcedLevel 保留与调用方签名兼容（端侧播客 TTS 无档位概念）。
     */
    suspend fun synthesizeSpeech(text: String, speakerId: String, forcedLevel: Int = 0): Result<TtsAudioResult> =
        synthesizeSpeechWithRounds(text, speakerId, forcedLevel).map { TtsAudioResult(it.pcm, it.sampleRate) }

    /**
     * 在已建立的 [session] 上合成一段播客台词（规范化、子句停顿、超长切分），不创建/关闭会话，不拼接 intro bed。
     * 供双人播客逐轮复用同一会话，避免每轮 init/shutdown。
     */
    suspend fun synthesizeSpeechWithSession(
        session: com.xmankevin.lightspot.native.SystemTtsService.TtsSynthesisSession,
        text: String,
        speakerId: String,
    ): Result<TtsAudioResult> = withContext(Dispatchers.IO) {
        try {
            val rawTrimmed = text.trim()
            if (rawTrimmed.isEmpty()) {
                return@withContext Result.failure(RuntimeException("TTS 文本为空"))
            }
            val chunks = splitTextForOnDeviceTts(rawTrimmed, ON_DEVICE_TTS_MAX_CHUNK_CHARS)
            if (chunks.isEmpty()) {
                return@withContext Result.failure(RuntimeException("TTS 文本切分结果为空"))
            }
            val parts = ArrayList<ByteArray>(chunks.size * 2)
            var sampleRate = 24000
            chunks.forEachIndexed { index, rawSeg ->
                val segResult = synthesizeOuterSegmentWithParagraphOffsets(session, rawSeg, speakerId, index)
                sampleRate = segResult.sampleRate
                parts.add(segResult.pcm)
                if (index < chunks.lastIndex) {
                    parts.add(ByteArray(ttsSilenceBytesFromMs(sampleRate, ON_DEVICE_TTS_OUTER_CHUNK_GAP_MS)))
                }
            }
            val total = parts.sumOf { it.size }
            val out = ByteArray(total)
            var off = 0
            for (p in parts) {
                p.copyInto(out, destinationOffset = off)
                off += p.size
            }
            Result.success(TtsAudioResult(out, sampleRate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class OuterSegmentSynthesisResult(
        val pcm: ByteArray,
        val sampleRate: Int,
        val round: PodcastRoundInfo,
    )

    /** 24kHz int16 每采样 2 字节。 */
    fun ttsSilenceBytesFromMs(sampleRate: Int, ms: Long): Int =
        (sampleRate.toLong() * ms / 1000L * 2L).toInt().coerceAtLeast(2)

    /**
     * 单段播客正文：按标点切子句、子句间插入分级静音，再拼成一段 PCM。
     */
    suspend fun synthesizeNormalizedPodcastParagraph(
        session: com.xmankevin.lightspot.native.SystemTtsService.TtsSynthesisSession,
        normalized: String,
    ): TtsAudioResult {
        val clauses = TtsPodcastProsody.splitForPcmClauses(normalized)
        if (clauses.isEmpty()) throw RuntimeException("TTS 文本为空")
        if (clauses.size == 1) {
            val spoken = clauses[0].first.trim()
            if (spoken.isEmpty()) throw RuntimeException("TTS 文本为空")
            return session.synthesize(spoken)
                ?: throw RuntimeException("系统 TTS 合成失败，请检查设备 TTS 设置或切换引擎")
        }
        val parts = ArrayList<ByteArray>()
        var sampleRate = 24000
        for ((idx, clause) in clauses.withIndex()) {
            val (text, silenceAfterMs) = clause
            val spoken = text.trim()
            if (spoken.isEmpty()) continue
            val result = session.synthesize(spoken)
                ?: throw RuntimeException("系统 TTS 子句合成失败")
            sampleRate = result.sampleRate
            parts.add(result.pcm)
            if (idx < clauses.lastIndex) {
                val silenceBytes = ttsSilenceBytesFromMs(sampleRate, silenceAfterMs)
                parts.add(ByteArray(silenceBytes))
            }
        }
        if (parts.isEmpty()) throw RuntimeException("TTS 文本为空")
        val total = parts.sumOf { it.size }
        val out = ByteArray(total)
        var o = 0
        for (p in parts) {
            p.copyInto(out, destinationOffset = o)
            o += p.size
        }
        return TtsAudioResult(out, sampleRate)
    }

    /**
     * 对一段外层 TTS 文本（可能含 `\\n\\n`）按子句分别合成后拼接；多子句时写入 [PodcastRoundInfo.subChunkByteOffsetsFromRoundStart]。
     */
    private suspend fun synthesizeOuterSegmentWithParagraphOffsets(
        session: com.xmankevin.lightspot.native.SystemTtsService.TtsSynthesisSession,
        rawSeg: String,
        speakerId: String,
        roundIndex: Int,
    ): OuterSegmentSynthesisResult {
        val paragraphs = rawSeg.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) {
            throw RuntimeException("TTS 段落为空")
        }
        val offsets = if (paragraphs.size > 1) ArrayList<Long>(paragraphs.size) else null
        val parts = ArrayList<ByteArray>()
        var cum = 0L
        var sampleRate = 24000
        for ((pi, raw) in paragraphs.withIndex()) {
            offsets?.add(cum)
            val normalized = TtsTextNormalizer.normalizeForPodcastSystemTts(raw)
            if (normalized.isEmpty()) {
                throw RuntimeException("TTS 子句规范化后为空 (${pi + 1}/${paragraphs.size})")
            }
            val segResult = synthesizeNormalizedPodcastParagraph(session, normalized)
            sampleRate = segResult.sampleRate
            val pcm = segResult.pcm
            cum += pcm.size.toLong()
            parts.add(pcm)
            if (pi < paragraphs.lastIndex) {
                val silenceBytes = ttsSilenceBytesFromMs(sampleRate, ON_DEVICE_TTS_PARAGRAPH_GAP_MS)
                cum += silenceBytes.toLong()
                parts.add(ByteArray(silenceBytes))
            }
        }
        val total = parts.sumOf { it.size }
        val out = ByteArray(total)
        var off = 0
        for (p in parts) {
            p.copyInto(out, destinationOffset = off)
            off += p.size
        }
        return OuterSegmentSynthesisResult(
            pcm = out,
            sampleRate = sampleRate,
            round = PodcastRoundInfo(
                roundId = "$roundIndex",
                speaker = speakerId,
                text = rawSeg,
                audioByteSize = total.toLong(),
                subChunkByteOffsetsFromRoundStart = offsets,
            ),
        )
    }

    /**
     * 与 [synthesizeSpeech] 相同合成逻辑，额外返回与 PCM 对齐的 [PodcastRoundInfo]（含外层段间静音字节），
     * 且对 `\\n\\n` 子句分别合成并写入 [PodcastRoundInfo.subChunkByteOffsetsFromRoundStart]。
     */
    suspend fun synthesizeSpeechWithRounds(
        text: String,
        speakerId: String,
        @Suppress("UNUSED_PARAMETER") forcedLevel: Int = 0,
        ttsStageRecorder: TtsStageRecorder? = null,
        onRoundPcm: (suspend (roundIndex: Int, pcm: ByteArray, durationMs: Long, pcmBytes: Int) -> Unit)? = null,
    ): Result<TtsAudioWithRounds> = withContext(Dispatchers.IO) {
        val rawTrimmed = text.trim()
        if (rawTrimmed.isEmpty()) {
            return@withContext Result.failure(RuntimeException("TTS 文本为空"))
        }
        val chunks = splitTextForOnDeviceTts(rawTrimmed, ON_DEVICE_TTS_MAX_CHUNK_CHARS)
        if (chunks.isEmpty()) {
            return@withContext Result.failure(RuntimeException("TTS 文本切分结果为空"))
        }
        ttsStageRecorder?.beginSynthesis(chunks.size)
        Log.i(
            TAG,
            "[播客-系统TTS] Android TextToSpeech: textLen=${rawTrimmed.length}, chunks=${chunks.size}, maxChunk=$ON_DEVICE_TTS_MAX_CHUNK_CHARS"
        )
        val sessionInitT0 = System.currentTimeMillis()
        val session = com.xmankevin.lightspot.native.SystemTtsService.TtsSynthesisSession.create(rt.engineAccess.context)
        ttsStageRecorder?.recordSessionInit((System.currentTimeMillis() - sessionInitT0).coerceAtLeast(1L))
        try {
            val streaming = onRoundPcm != null
            val parts = if (streaming) null else ArrayList<ByteArray>(chunks.size * 2)
            val rounds = ArrayList<PodcastRoundInfo>(chunks.size)
            var currentSampleRate = 24000
            var encodedTotalPcmBytes = 0L
            chunks.forEachIndexed { index, rawSeg ->
                ttsStageRecorder?.beforeRound(index, chunks.size)
                val t0 = System.currentTimeMillis()
                val segResult = synthesizeOuterSegmentWithParagraphOffsets(session, rawSeg, speakerId, index)
                val roundMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                currentSampleRate = segResult.sampleRate
                val outerSilenceBytes = if (index < chunks.lastIndex) {
                    ttsSilenceBytesFromMs(currentSampleRate, ON_DEVICE_TTS_OUTER_CHUNK_GAP_MS)
                } else {
                    0
                }
                val roundPcmBytes = segResult.pcm.size + outerSilenceBytes
                ttsStageRecorder?.afterRound(index, roundMs, pcmBytes = roundPcmBytes)
                rounds.add(
                    segResult.round.copy(
                        audioByteSize = segResult.round.audioByteSize + outerSilenceBytes,
                    ),
                )
                if (streaming) {
                    onRoundPcm.invoke(index, segResult.pcm, roundMs, segResult.pcm.size)
                    encodedTotalPcmBytes += segResult.pcm.size
                    if (outerSilenceBytes > 0) {
                        val silence = ByteArray(outerSilenceBytes)
                        onRoundPcm.invoke(index, silence, 0L, outerSilenceBytes)
                        encodedTotalPcmBytes += outerSilenceBytes
                    }
                } else {
                    val mergeParts = parts ?: error("parts required in non-streaming path")
                    mergeParts.add(segResult.pcm)
                    if (outerSilenceBytes > 0) {
                        mergeParts.add(ByteArray(outerSilenceBytes))
                    }
                }
            }
            if (streaming) {
                Log.i(
                    TAG,
                    "[播客-系统TTS] 流式分段合成成功: chunks=${chunks.size}, encodedTotalPcmBytes=$encodedTotalPcmBytes, sampleRate=$currentSampleRate",
                )
                Result.success(
                    TtsAudioWithRounds(
                        pcm = ByteArray(0),
                        sampleRate = currentSampleRate,
                        rounds = rounds.toList(),
                        preRoundAudioBytes = 0L,
                        encodedTotalPcmBytes = encodedTotalPcmBytes,
                    ),
                )
            } else {
                val total = parts!!.sumOf { it.size }
                val out = ByteArray(total)
                var off = 0
                for (p in parts) {
                    p.copyInto(out, destinationOffset = off)
                    off += p.size
                }
                val assemblyT0 = System.currentTimeMillis()
                val prepended = PodcastIntroBed.prependToPcm(rt.engineAccess.context, out, currentSampleRate)
                ttsStageRecorder?.recordPcmAssembly((System.currentTimeMillis() - assemblyT0).coerceAtLeast(1L))
                Log.i(
                    TAG,
                    "[播客-系统TTS] 分段合成成功: chunks=${chunks.size}, pcmBytes=${prepended.pcm.size}, " +
                        "preRound=${prepended.preRoundAudioBytes}, sampleRate=$currentSampleRate",
                )
                Result.success(
                    TtsAudioWithRounds(
                        pcm = prepended.pcm,
                        sampleRate = currentSampleRate,
                        rounds = rounds.toList(),
                        preRoundAudioBytes = prepended.preRoundAudioBytes,
                        encodedTotalPcmBytes = prepended.pcm.size.toLong(),
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            session.close()
        }
    }


    /**
     * 播客文案改写：根据 modelChoicePodcast 走云端或端侧，返回改写后的脚本。
     * 云端时使用 [apiKey]（空则用默认）；端侧时加载 SUMMARY 并生成。
     */
    /**
     * 云端播客生成：
     * - **双人**：完整 gather 素材直送火山 PodcastTTS（不经 DeepSeek）。
     * - **单人**：端云协同 / 端侧路径使用；纯云端请选双人（[PodcastStyle.DUAL_DIALOGUE]）。
     */
    suspend fun runCloudPodcastGeneration(
        content: String,
        style: PodcastStyle,
        maxChars: Int,
        taskType: TaskType,
        apiKey: String?,
        volcAccount: VolcEngineTtsDataStore.SavedAccount,
        speed: Float = 1f,
        reportTaskId: String? = null,
        doubaoOnlyDebug: Boolean = false,
        topicQuery: String? = null,
        topicTags: List<String>? = null,
        dailyBroadcast: Boolean = false,
    ): Result<CloudPodcastGenResult> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.runCloudPodcastGeneration") {
        if (llm.isCapabilityDisabled(AiCapability.PODCAST)) {
            return Result.failure(AiCapabilityDisabledException())
        }
        val taskLabel = if (style == PodcastStyle.DUAL_DIALOGUE) "播客（双人对话）" else "播客（单人播报）"
        val cloudPipelineDesc = CloudPipelineLabel.volcengineOnly()
        return llm.reportCloudTask(
            taskLabel,
            taskIdOverride = reportTaskId,
            cloudPipelineDescription = cloudPipelineDesc,
        ) {
            withContext(Dispatchers.IO) {
                try {
                    val coordinator = rt.engineAccess.progressReporter as? InferenceTaskCoordinator
                    val volcTaskId = reportTaskId ?: UUID.randomUUID().toString()
                    val volcTelemetry = coordinator?.let {
                        VolcEngineTtsTelemetryBridge.listener(it, volcTaskId)
                    }
                    val promptText = com.xmankevin.lightspot.data.remote.VolcPodcastPrompt.buildPromptText(
                        style = style,
                        maxChars = maxChars,
                        topicQuery = topicQuery,
                        topicTags = topicTags,
                        dailyBroadcast = dailyBroadcast,
                    )
                    val inputText = com.xmankevin.lightspot.data.remote.VolcPodcastPrompt.trimInputForVolc(content)
                    if (doubaoOnlyDebug) {
                        Log.i(TAG, "[播客-云] DOUBAO_ONLY：完整素材直送火山，inputLen=${inputText.length}（不截断至 maxChars）")
                    }
                    Log.i(
                        TAG,
                        "[播客-云] runCloudPodcastGeneration: sourceLen=${content.length}, inputLen=${inputText.length}, " +
                            "maxChars=$maxChars, style=$style",
                    )
                    val podcastResult: PodcastResult
                    val storedScriptOverride: String?
                    when (style) {
                        PodcastStyle.DUAL_DIALOGUE -> {
                            val hostVoice = rt.engineAccess.dataStore.podcastDualHostVoice.first()
                            val guestVoice = rt.engineAccess.dataStore.podcastDualGuestVoice.first()
                            val (volcHostVoiceId, volcGuestVoiceId) = com.xmankevin.lightspot.data.remote.VolcPodcastVoices
                                .dualSpeakerIds(hostVoice, guestVoice)
                            podcastResult = VolcEngineTtsApi.synthesizePodcast(
                                volcAccount,
                                inputText,
                                voiceIdA = volcHostVoiceId,
                                voiceIdB = volcGuestVoiceId,
                                promptText = promptText,
                                telemetry = volcTelemetry,
                            )
                            storedScriptOverride = null
                        }
                        PodcastStyle.SINGLE_NARRATE -> {
                            val singleVoice = rt.engineAccess.dataStore.podcastSingleVoice.first()
                            val volcSingleVoiceId = com.xmankevin.lightspot.data.remote.VolcPodcastVoices
                                .voiceIdForGender(singleVoice)
                            val nlpScript = if (doubaoOnlyDebug) {
                                null
                            } else {
                                val nlpResult = VolcEngineTtsApi.synthesizeLongText(
                                    volcAccount,
                                    inputText,
                                    speed = speed,
                                    voiceId = volcSingleVoiceId,
                                    promptText = promptText,
                                    onlyNlpText = true,
                                    useHeadMusic = false,
                                    telemetry = volcTelemetry,
                                )
                                val composed = com.xmankevin.lightspot.data.remote.VolcPodcastPrompt
                                    .composeScriptFromNlpRounds(nlpResult.rounds)
                                    .ifBlank { nlpResult.script }
                                composed.trim().takeIf { it.isNotBlank() }
                            }
                            val readInput = com.xmankevin.lightspot.data.remote.VolcPodcastPrompt.trimInputForVolc(
                                nlpScript ?: inputText,
                            )
                            val readPrompt = nlpScript
                                ?.let { com.xmankevin.lightspot.data.remote.VolcPodcastPrompt.buildVolcReadThroughPrompt(maxChars) }
                                ?: promptText
                            if (nlpScript != null) {
                                Log.i(
                                    TAG,
                                    "[播客-云] 单人：火山 NLP 成稿 scriptLen=${nlpScript.length}，送火山朗读 inputLen=${readInput.length}",
                                )
                            }
                            podcastResult = VolcEngineTtsApi.synthesizeLongText(
                                volcAccount,
                                readInput,
                                speed = speed,
                                voiceId = volcSingleVoiceId,
                                promptText = readPrompt,
                                onlyNlpText = false,
                                useHeadMusic = true,
                                telemetry = volcTelemetry,
                            )
                            storedScriptOverride = nlpScript
                        }
                    }
                    val scriptLen = podcastResult.rounds.sumOf { it.text.length }
                    Log.i(
                        TAG,
                        "[播客-云] 完成: scriptLen=$scriptLen, rounds=${podcastResult.rounds.size}, " +
                            "preRound=${podcastResult.preRoundAudioBytes}",
                    )
                    val script = storedScriptOverride?.trim()?.takeIf { it.isNotBlank() }
                        ?: podcastResult.script.ifBlank { inputText }
                    val rounds = podcastResult.rounds.map {
                        PodcastRoundInfo(
                            it.roundId,
                            it.speaker,
                            it.text,
                            it.audioByteSize,
                            subChunkByteOffsetsFromRoundStart = null,
                            charEndTimesMs = it.charEndTimesMs,
                        )
                    }
                    Result.success(CloudPodcastGenResult(script, podcastResult.audioBytes, rounds, podcastResult.preRoundAudioBytes))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }
    }

    /**
     * 仅 DeepSeek 播客脚本（单人/双人），无火山 TTS、不触发 [llm.reportCloudTask]。
     * 供 [PodcastService] 端云协同路径在外层统一 [llm.reportCloudTask] 内串联系统 TTS。
     */
    private suspend fun generateCloudPodcastDeepSeekScriptText(
        content: String,
        style: PodcastStyle,
        maxChars: Int,
        apiKey: String?,
        doubaoOnlyDebug: Boolean,
        topicQuery: String? = null,
        topicTags: List<String>? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.generateCloudPodcastDeepSeekScript") {
        if (doubaoOnlyDebug) {
            return Result.success(content)
        }
        if (apiKey.isNullOrBlank()) {
            return Result.failure(CloudCredentialMissingException.deepSeek())
        }
        return when (style) {
            PodcastStyle.SINGLE_NARRATE ->
                generateCloudSingleNarrateScript(content, maxChars, topicQuery, topicTags)
            PodcastStyle.DUAL_DIALOGUE ->
                generateCloudDualDialogueScript(content, maxChars)
        }
    }

    suspend fun generateCloudPodcastDeepSeekScript(
        content: String, style: PodcastStyle, maxChars: Int, apiKey: String?, doubaoOnlyDebug: Boolean,
        topicQuery: String? = null, topicTags: List<String>? = null,
    ): Result<PodcastScriptGeneration> =
        generateCloudPodcastDeepSeekScriptText(content, style, maxChars, apiKey, doubaoOnlyDebug, topicQuery, topicTags).map { PodcastScriptGeneration(it) }

    /** 端侧单人播客：成稿超长或健康检测未通过时，二次压缩改写（不先对模型输出做 `.take(maxChars)` 硬截）。 */
    private suspend fun tryCompressSingleNarratePodcastOnDevice(
        rewritePrompt: String,
        scriptOverBudget: String,
        maxChars: Int,
        dynamicTimeoutMs: Long,
        taskType: TaskType,
    ): String? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.tryCompressSingleNarratePodcastOnDevice") {
        val userMsg = PodcastScriptCompletenessGuard.buildCompressToMaxCharsUserMessage(scriptOverBudget, maxChars)
        val compressSystem = rewritePrompt + "\n\n（二次任务：只输出压缩后的正文全文，满足用户消息中的字数与自然收尾要求。）"
        val tok = (maxChars / 1.5 * 1.15).toInt().coerceIn(512, 3072)
        val timeout = minOf(dynamicTimeoutMs, 420_000L)
        llm.setDraftLengthForTaskType(taskType)
        llm.configureThinkingForTaskType(taskType)
        val r = llm.generateWithTimeout(
            compressSystem,
            userMsg,
            maxNewTokens = tok,
            timeoutMs = timeout,
            freeformSummaryGreedyDecode = true,
        )
        if (r.isFailure) return null
        val out = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(r.getOrNull().orEmpty()).trim()
        if (out.isBlank()) return null
        // 字数上限仅作为生成要求；不再对成稿硬截断，按已生成脚本合成。
        if (podcastScriptUnhealthyReason(out, requireJson = false, minEffectiveLen = 40) != null) return null
        if (!PodcastScriptCompletenessGuard.hasProbableNaturalEnding(out)) return null
        return out
    }

    /** 端侧单人播客：若成稿缺少自然收尾，补一次短改写；仍不完整则追加固定告别句。 */
    private suspend fun repairOnDevicePodcastScriptIfNeeded(
        script: String,
        maxChars: Int,
        rewritePrompt: String,
        dynamicTimeoutMs: Long,
        taskType: TaskType,
    ): String = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.repairOnDevicePodcastScriptIfNeeded") {
        return repairOnDevicePodcastScriptIfNeededImpl(script, maxChars, rewritePrompt) { repairSystem, repairUser ->
            val tok = (maxChars / 1.5 * 1.1).toInt().coerceIn(512, 3072)
            llm.setDraftLengthForTaskType(taskType)
            llm.configureThinkingForTaskType(taskType)
            val r = llm.generateWithTimeout(
                repairSystem,
                repairUser,
                maxNewTokens = tok,
                timeoutMs = minOf(dynamicTimeoutMs, 420_000L),
                freeformSummaryGreedyDecode = true,
            )
            if (r.isSuccess) r.getOrNull() else null
        }
    }

    private suspend fun finalizeOnDevicePodcastScript(
        script: String,
        maxChars: Int,
        rewritePrompt: String,
        dynamicTimeoutMs: Long,
        taskType: TaskType,
    ): String = repairOnDevicePodcastScriptIfNeeded(script, maxChars, rewritePrompt, dynamicTimeoutMs, taskType)

    private suspend fun rewriteContentForPodcastText(
        content: String,
        maxChars: Int = 1500,
        apiKey: String? = null,
        taskType: TaskType = TaskType.PODCAST_ARTICLE,
        topicQuery: String? = null,
        topicTags: List<String>? = null,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.rewriteContentForPodcast") {
        val tWallRewrite = SystemClock.elapsedRealtime()
        AiTaskLatencyTracker.recordTaskStart(AiTaskLatencyTracker.LABEL_PODCAST_REWRITE)
        fun logPerfK(path: String, ok: Boolean) {
            Log.i(
                TAG,
                "PerfK: rewriteContentForPodcast path=$path wall_ms=${SystemClock.elapsedRealtime() - tWallRewrite} ok=$ok",
            )
        }
        val choice = rt.engineAccess.dataStore.modelChoicePodcast.first()
        val useOnDevice = llm.shouldUseOnDevice(choice, ModelSlot.SUMMARY)
        Log.i(TAG, "[播客-改写] rewriteContentForPodcast: contentLen=${content.length}, maxChars=$maxChars, 端侧=$useOnDevice")
        if (!useOnDevice) {
            return withContext(Dispatchers.IO) {
                val r = generateCloudSingleNarrateScript(content, maxChars, topicQuery, topicTags)
                Log.i(TAG, "[播客-改写] 云端改写完成: success=${r.isSuccess}, scriptLen=${r.getOrNull()?.length ?: 0}")
                logPerfK("cloud", r.isSuccess)
                r
            }
        }
        val fl = llm.resolveForcedLevel(AiCapability.PODCAST)
        if (!llm.ensureEngineLoaded(
                ModelSlot.SUMMARY,
                includeDraft = false,
                taskType = taskType,
                forcedLevel = fl,
                capability = AiCapability.PODCAST,
            )
        ) {
            Log.e(TAG, "[播客-改写] 端侧模型加载失败")
            logPerfK("engine_load_fail", false)
            return Result.failure(RuntimeException("端侧模型加载失败"))
        }
        Log.i(
            TAG,
            "[播客-改写] 模型加载完成: pipeline=${MnnNative.getActualPipeline()}, backend=${MnnNative.getLastLoadBackend()}"
        )
        llm.setDraftLengthForTaskType(taskType)
        llm.configureThinkingForTaskType(taskType)
        llm.reportPhase("生成中")
        val topicHint = buildPodcastTopicRewriteHint(taskType, topicQuery, topicTags)
        val rewritePrompt =
            "你是一个播客文案改写助手。将以下内容改写为适合单人播报的口语化播客文案。必须同时满足：① 目标约 ${maxChars} 字（可略超出，但不得为控字而半途截断）；② 内容完整，覆盖原文要点，不可遗漏关键信息；③ 有明确开头与结尾，最后一句必须说完整。如果内容中提供了收藏标签和一句话摘要，请围绕这些关键点展开播客内容，使内容更聚焦于读者的关注点。" +
                topicHint +
                "直接输出改写后的正文全文，不要任何以【】或 [] 包裹的标题、标签或格式说明行，不要复述字数/风格要求；正文第一句从播客开场白开始。" +
                "不要添加任何说话人前缀（如“男：”“女：”“主持人：”“嘉宾：”）；不要在逗号处换行（禁止“，\\n”或“,\\n”）。$NO_THINK"
        val trimmedContent = content.trim()
        if (trimmedContent.length > 3800) {
            val segmented = tryRewritePodcastLongContentInSegments(trimmedContent, maxChars, rewritePrompt)
            if (segmented != null) {
                val finalized = finalizeOnDevicePodcastScript(
                    segmented,
                    maxChars,
                    rewritePrompt,
                    420_000L,
                    taskType,
                )
                Log.i(TAG, "[播客-改写] 分段改写成功: scriptLen=${finalized.length}")
                logPerfK("segmented", true)
                return Result.success(finalized)
            }
            Log.w(TAG, "[播客-改写] 分段改写未通过，回退单段 T1/T2/T3")
        }
        // 中文约 1.5 字/token，加 20% 余量
        val estimatedMaxTokens = (maxChars / 1.5 * 1.2).toInt().coerceIn(1024, 4096)
        // 子步骤动态超时：缩短 T1 上限以便更快进入 T2/T3（CPU）兜底
        val estimatedPrefillSec = trimmedContent.length / 1.5 / 31.0
        val estimatedDecodeSec = estimatedMaxTokens / 4.5
        val rewriteCapMs = when {
            maxChars <= 1500 -> 420_000L   // ~7 分钟
            maxChars <= 3000 -> 520_000L   // ~8.5 分钟
            else -> 600_000L              // ~10 分钟
        }
        val dynamicTimeoutMs = ((estimatedPrefillSec + estimatedDecodeSec) * 1.5 * 1000).toLong().coerceIn(60_000L, rewriteCapMs)

        suspend fun attemptSingle(label: String): Pair<String?, String?> {
            val r = llm.generateWithTimeout(rewritePrompt, trimmedContent, maxNewTokens = estimatedMaxTokens, timeoutMs = dynamicTimeoutMs)
            if (r.isFailure) {
                val msg = r.exceptionOrNull()?.message?.take(200) ?: "unknown"
                Log.w(TAG, "[播客-改写] ($label) llm.generateWithTimeout 失败: $msg")
                return null to "generate_fail:$msg"
            }
            val rawStr = r.getOrNull().orEmpty()
            if (rawStr.isBlank()) {
                Log.w(TAG, "[播客-改写] ($label) empty_output（推理返回空串）")
                return null to "empty_output"
            }
            val stripped = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(rawStr).trim()
            if (stripped.isBlank()) {
                Log.w(TAG, "[播客-改写] ($label) sanitized_empty, rawLen=${rawStr.length}")
                return null to "sanitized_empty"
            }
            // 字数上限仅作为生成要求（见 rewritePrompt）；不再对端侧成稿硬截断，按已生成脚本合成。
            var candidate = stripped
            var healthFail = podcastScriptUnhealthyReason(candidate, requireJson = false, minEffectiveLen = 60)
            if (healthFail != null) {
                val compressed = tryCompressSingleNarratePodcastOnDevice(
                    rewritePrompt,
                    stripped,
                    maxChars,
                    dynamicTimeoutMs,
                    taskType,
                )
                if (compressed != null) {
                    candidate = compressed
                    healthFail = podcastScriptUnhealthyReason(candidate, requireJson = false, minEffectiveLen = 60)
                }
            }
            if (healthFail != null) {
                Log.w(TAG, "[播客-改写] ($label) 健康检测未通过: $healthFail, rawSnippet=${candidate.take(300)}")
                return null to "health_fail:$healthFail"
            }
            Log.i(TAG, "[播客-改写] ($label) 通过健康检测: scriptLen=${candidate.length}")
            return candidate to null
        }

        val (firstOk, firstReason) = attemptSingle("T1-primary")
        if (firstOk != null) {
            var finalScript = firstOk
            if (maxChars >= 6000 && firstOk.length < (maxChars * 0.55).toInt()) {
                val expandPrompt = rewritePrompt +
                    "\n当前草稿约 ${firstOk.length} 字，偏短。请在 ${maxChars} 字以内显著扩写，补全要点与收尾，保持口语化单人播报。"
                val expandTokens = (maxChars / 1.2).toInt().coerceIn(2048, 4096)
                val expandedRaw = llm.generateWithTimeout(
                    expandPrompt,
                    trimmedContent,
                    maxNewTokens = expandTokens,
                    timeoutMs = dynamicTimeoutMs,
                ).getOrNull().orEmpty()
                val expanded = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(expandedRaw).trim()
                if (expanded.length > finalScript.length &&
                    podcastScriptUnhealthyReason(expanded, requireJson = false, minEffectiveLen = 60) == null
                ) {
                    finalScript = expanded
                    Log.i(TAG, "[播客-改写] 详尽档位扩写 retry: ${firstOk.length} → ${finalScript.length}")
                }
            }
            Log.i(TAG, "[播客-改写] 端侧改写完成: scriptLen=${finalScript.length}, sourceLen=${content.length}, maxChars=$maxChars")
            logPerfK("T1-primary", true)
            return Result.success(
                finalizeOnDevicePodcastScript(finalScript, maxChars, rewritePrompt, dynamicTimeoutMs, taskType),
            )
        }
        val firstIsGarbage = firstReason?.startsWith("health_fail") == true

        // 兜底重试：首轮乱码时卸载并再加载同一套权重后重试；仍失败则强制 CPU。
        if (firstIsGarbage) {
            Log.i(
                TAG,
                "[播客-改写] 进入 T2 重载: firstReason=$firstReason, firstIsGarbage=$firstIsGarbage"
            )
            if (rt.engineAccess.engine.isLoaded()) llm.safeUnloadForRetry(forceUnload = true)
            if (llm.ensureEngineLoaded(
                    ModelSlot.SUMMARY,
                    includeDraft = false,
                    taskType = taskType,
                    forcedLevel = fl,
                    capability = AiCapability.PODCAST,
                )
            ) {
                llm.configureThinkingForTaskType(taskType)
                val (secondOk, secondReason) = attemptSingle("T2-reload")
                if (secondOk != null) {
                    Log.i(TAG, "[播客-改写] T2 重载成功: scriptLen=${secondOk.length}")
                    logPerfK("T2-reload", true)
                    return Result.success(
                        finalizeOnDevicePodcastScript(secondOk, maxChars, rewritePrompt, dynamicTimeoutMs, taskType),
                    )
                }
                Log.w(TAG, "[播客-改写] T2 重载未成功: reason=$secondReason")
            } else {
                Log.e(TAG, "[播客-改写] T2 llm.ensureEngineLoaded 失败")
            }
        } else {
            Log.i(TAG, "[播客-改写] 跳过 T2: firstReason=$firstReason")
        }
        var cpuReason: String? = null
        if (ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(fl)) {
            if (rt.engineAccess.engine.isLoaded()) llm.safeUnloadForRetry(forceUnload = true)
            if (llm.ensureEngineLoadedForCpuParseRetry(AiCapability.PODCAST, taskType)) {
                llm.configureThinkingForTaskType(taskType)
                val (cpuOk, cr) = attemptSingle("T3-cpu")
                cpuReason = cr
                if (cpuOk != null) {
                    Log.i(TAG, "[播客-改写] T3 CPU 兜底成功: scriptLen=${cpuOk.length}")
                    logPerfK("T3-cpu", true)
                    return Result.success(
                        finalizeOnDevicePodcastScript(cpuOk, maxChars, rewritePrompt, dynamicTimeoutMs, taskType),
                    )
                }
                Log.e(TAG, "[播客-改写] T3 CPU 兜底仍然失败: reason=$cpuReason")
            } else {
                cpuReason = "t3_engine_load_failed"
                Log.e(TAG, "[播客-改写] T3 CPU 加载失败")
            }
        } else {
            Log.i(TAG, "[播客-改写] 跳过 T3 CPU 兜底: forced tier=$fl")
        }
        val fallback = buildPodcastRewriteSourceFallback(content, maxChars)
        if (fallback != null) {
            Log.w(
                TAG,
                "[播客-改写] 全部端侧改写失败，使用原文节选兜底: outLen=${fallback.length}, firstReason=$firstReason, cpuReason=$cpuReason"
            )
            logPerfK("source_fallback", true)
            return Result.success(fallback)
        }
        logPerfK("all_failed", false)
        return Result.failure(RuntimeException("播客文案改写生成失败，请重试"))
    }

    suspend fun rewriteContentForPodcast(
        content: String, maxChars: Int = 1500, apiKey: String? = null,
        taskType: TaskType = TaskType.PODCAST_ARTICLE, topicQuery: String? = null, topicTags: List<String>? = null,
    ): Result<PodcastScriptGeneration> =
        rewriteContentForPodcastText(content, maxChars, apiKey, taskType, topicQuery, topicTags).map { PodcastScriptGeneration(it) }

    /**
     * 分段改写长正文；任一段失败则返回 null，由 [rewriteContentForPodcast] 回退单段 T1/T2/T3。
     */
    private suspend fun tryRewritePodcastLongContentInSegments(
        content: String,
        maxChars: Int,
        rewritePrompt: String,
    ): String? = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("PodcastRunner.tryRewritePodcastLongContentInSegments") {
        val tSegTotal = SystemClock.elapsedRealtime()
        val segments = splitContentForPodcastRewrite(content, maxSegChars = 3000)
        if (segments.size <= 1) return null
        val segBudget = (maxChars / segments.size).coerceAtLeast(120)
        val estTok = (segBudget / 1.5 * 1.2).toInt().coerceIn(512, 2048)
        val parts = ArrayList<String>(segments.size)
        for ((i, seg) in segments.withIndex()) {
            val isLastSegment = i == segments.size - 1
            val closingHint = if (isLastSegment) {
                "\n\n（本段为全文最后一段，必须包含自然的总结与告别收尾，最后一句须完整收束。）"
            } else {
                ""
            }
            val segPrompt =
                rewritePrompt + "\n\n（长文第 ${i + 1}/${segments.size} 段，仅改写本段；本段成稿约不超过 $segBudget 字，便于拼接为一篇播客。）" + closingHint
            val pref = seg.length / 1.5 / 31.0
            val dec = estTok / 4.5
            val segTimeout = ((pref + dec) * 1.5 * 1000).toLong().coerceIn(90_000L, 360_000L)
            val tSeg = SystemClock.elapsedRealtime()
            val r = llm.generateWithTimeout(segPrompt, seg, maxNewTokens = estTok, timeoutMs = segTimeout)
            if (r.isFailure) {
                Log.w(TAG, "[播客-改写] 分段 ${i + 1}/${segments.size} generate_fail")
                Log.i(
                    TAG,
                    "PerfK: podcastSegment chunk=${i + 1}/${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSeg} ok=false",
                )
                return null
            }
            Log.i(
                TAG,
                "PerfK: podcastSegment chunk=${i + 1}/${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSeg} ok=true",
            )
            val rawSeg = r.getOrNull().orEmpty()
            val strippedSeg = PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(rawSeg).trim()
            val sanitized = PodcastScriptCompletenessGuard.softTrimToMaxChars(strippedSeg, segBudget + 60)
            if (sanitized.isBlank()) {
                Log.i(
                    TAG,
                    "PerfK: podcastSegmentRewrite segments=${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSegTotal} ok=false reason=sanitized_empty",
                )
                return null
            }
            val healthFail = podcastScriptUnhealthyReason(sanitized, requireJson = false, minEffectiveLen = 40)
            if (healthFail != null) {
                Log.w(TAG, "[播客-改写] 分段 ${i + 1}/${segments.size} 健康失败: $healthFail")
                Log.i(
                    TAG,
                    "PerfK: podcastSegmentRewrite segments=${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSegTotal} ok=false reason=health",
                )
                return null
            }
            parts.add(sanitized)
        }
        // 字数上限仅作为各段生成要求；合并后不再硬截断，按已生成脚本合成。
        val merged = parts.joinToString("\n\n")
        if (podcastScriptUnhealthyReason(merged, requireJson = false, minEffectiveLen = 60) != null) {
            Log.i(
                TAG,
                "PerfK: podcastSegmentRewrite segments=${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSegTotal} ok=false reason=merged_health",
            )
            return null
        }
        Log.i(
            TAG,
            "PerfK: podcastSegmentRewrite segments=${segments.size} wall_ms=${SystemClock.elapsedRealtime() - tSegTotal} ok=true",
        )
        return merged
    }

    /** 委托到顶层 [podcastScriptUnhealthyReasonImpl]，供成员函数调用。 */
    private fun podcastScriptUnhealthyReason(
        raw: String,
        requireJson: Boolean,
        minEffectiveLen: Int = 40
    ): String? = podcastScriptUnhealthyReasonImpl(raw, requireJson, minEffectiveLen)

    /** 非 JSON 的自由生成（如查询扩展）：不因缺少结构锚点判垃圾，仅构图损坏启发式。 */

    private suspend fun generateCloudSingleNarrateScript(
        content: String,
        maxChars: Int,
        topicQuery: String?,
        topicTags: List<String>?,
    ): Result<String> {
        Log.i(TAG, "[播客-云改写] generatePodcastScript: contentLen=${content.length}, maxChars=$maxChars")
        val topicPart = buildString {
            if (!topicQuery.isNullOrBlank()) append("\n本播客围绕话题：${topicQuery.trim()}。")
            topicTags?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { tags ->
                append("\n请重点结合标签：${tags.joinToString("、")}。")
            }
        }
        val maxTokens = when {
            maxChars <= 1500 -> 3072
            maxChars <= 3000 -> 4096
            else -> 6144
        }
        val systemMsg =
            "你是播客文案改写助手，用口语化、自然的中文改写内容，适合单人播报。只输出改写结果，不要加标题或说明，不要输出【】或 [] 包裹的元信息行。目标字数由用户指定（可略超出），但务必内容完整、有自然收尾，不得半途截断。如果内容中提供了收藏标签和一句话摘要，请围绕这些关键点展开播客内容，使内容更聚焦于读者的关注点。禁止添加说话人前缀（如“男：”“女：”“主持人：”“嘉宾：”）；禁止在逗号处换行，输出中不能出现“，\\n”或“,\\n”。"
        val prompt = """你是一个播客文案改写助手。将以下内容改写为适合单人播报的口语化播客文案。直接输出改写后的文案，不要解释；不要输出任何以【】或 [] 包裹的标题或格式说明行，不要复述字数/风格要求；正文第一句从播客开场白开始。
$topicPart
必须同时满足：
① 目标约 ${maxChars} 字（可略超出，但不得为控字而半途截断）。
② 内容完整：覆盖原文要点，不可遗漏关键信息。
③ 有明确开头与结尾：开场自然引入主题，收尾自然总结或收束，最后一句必须说完整。
④ 全文只写旁白正文，不要写任何说话人前缀（例如「男：」「女：」「主持人：」「嘉宾：」）。
⑤ 禁止在逗号处换行，不能出现“，\n”或“,\n”。

优先保证内容完整与自然收尾；字数为目标而非硬截断上限。

原文：
$content"""
        val first = llm.invokeCloudLlmForCapability(
            capability = AiCapability.PODCAST,
            systemPrompt = systemMsg,
            userPrompt = prompt,
            maxTokens = maxTokens,
            output = CloudLlmOutput.TEXT,
            temperature = 0.6f,
        )
        val text = first.getOrElse { return first }
        var script = ContentOutputGuard.validatePodcastSingleScript(text, maxChars).getOrElse { return Result.failure(it) }
        script = repairCloudPodcastScriptIfNeeded(script, maxChars, systemMsg, maxTokens)
        if (maxChars >= 6000 && script.length < (maxChars * 0.55).toInt()) {
            val expandPrompt = prompt + "\n\n当前草稿约 ${script.length} 字，偏短。请在 ${maxChars} 字以内显著扩写，补全要点与收尾。"
            val expandedRaw = llm.invokeCloudLlmForCapability(
                capability = AiCapability.PODCAST,
                systemPrompt = "你是播客文案改写助手。只输出旁白正文，不要说话人前缀；不要在逗号处换行（禁止“，\\n”或“,\\n”）。",
                userPrompt = expandPrompt,
                maxTokens = maxTokens,
                output = CloudLlmOutput.TEXT,
                temperature = 0.6f,
            ).getOrNull().orEmpty()
            val validated = runCatching { ContentOutputGuard.validatePodcastSingleScript(expandedRaw, maxChars).getOrThrow() }.getOrNull()
            if (validated != null && validated.length > script.length) {
                script = validated
                Log.i(TAG, "[播客-云改写] 详尽档位扩写: → scriptLen=${script.length}")
            }
        }
        return Result.success(script)
    }

    private suspend fun repairCloudPodcastScriptIfNeeded(
        script: String,
        maxChars: Int,
        systemMsg: String,
        maxTokens: Int,
    ): String {
        val abrupt = PodcastScriptCompletenessGuard.hasProbableAbruptCutoff(script)
        val incompleteEnding = !PodcastScriptCompletenessGuard.hasProbableNaturalEnding(script)
        if (!abrupt && !incompleteEnding) return script
        Log.w(TAG, "[播客-云改写] 补全收尾: scriptLen=${script.length}, maxChars=$maxChars")
        val repairTokens = (maxTokens * 1.25).toInt().coerceIn(maxTokens, 8192)
        val repairPrompt = """以下是一篇播客口播草稿，可能因生成中断或控字导致**结尾不完整**。请改写为**完整口播稿**：
- 目标约 $maxChars 字，可略超出；
- **最后一句必须自然收束**（。！？或…），禁止半句截断；
- 只输出完整正文，不要解释、不要加标题；
- 不要添加任何说话人前缀（如「男：」「女：」「主持人：」「嘉宾：」）；
- 禁止在逗号处换行，不能出现“，\n”或“,\n”。

草稿：
${PodcastScriptSanitizer.stripLeadingSingleNarrateMeta(script).trim()}"""
        val repaired = llm.invokeCloudLlmForCapability(
            capability = AiCapability.PODCAST,
            systemPrompt = systemMsg,
            userPrompt = repairPrompt,
            maxTokens = repairTokens,
            output = CloudLlmOutput.TEXT,
            temperature = 0.5f,
        ).getOrNull().orEmpty()
        val validated = ContentOutputGuard.validatePodcastSingleScript(repaired, maxChars).getOrNull()
        return validated?.takeIf {
            it.length >= script.length * 0.85 &&
                PodcastScriptCompletenessGuard.hasProbableNaturalEnding(it)
        } ?: script.also {
            Log.w(TAG, "[播客-云改写] 补全收尾未改善，沿用原稿 scriptLen=${script.length}")
        }
    }

    private suspend fun generateCloudDualDialogueScript(
        content: String,
        maxChars: Int,
    ): Result<String> {
        Log.i(TAG, "[播客-云改写-双人] contentLen=${content.length}, maxChars=$maxChars")
        val prompt = """你是一个播客文案策划助手。将以下内容改写为双人对话播客脚本，两位固定角色为「主持人」与「嘉宾」，两人交替发言，口语化、自然。
全文总字数（仅统计每轮 text 字段内台词的汉字与标点，不含 JSON 符号与键名）严格控制在 ${maxChars} 字以内，不得超出。
至少 4 轮对话，覆盖原文要点，有开篇引入与收尾收束。
每轮 text 仅写台词正文，不要在 text 内再写「主持人：/嘉宾：/男：/女：」前缀；禁止在逗号处换行（不能出现“，\n”或“,\n”）。

只输出一个 JSON 数组，不要 markdown 代码块、不要其它说明。数组元素格式严格为：
{"speaker":"主持人","text":"……"} 或 {"speaker":"嘉宾","text":"……"}
speaker 只能是「主持人」或「嘉宾」。

原文：
$content"""
        val raw = llm.invokeCloudLlmForCapability(
            capability = AiCapability.PODCAST,
            systemPrompt = "你是播客文案策划助手，只输出合法 JSON 数组，元素含 speaker（主持人或嘉宾）与 text。text 只写台词正文，不要写说话人前缀，不要在逗号处换行（禁止“，\\n”或“,\\n”）。不输出 markdown，不附加解释。",
            userPrompt = prompt,
            maxTokens = 4096,
            output = CloudLlmOutput.TEXT,
            temperature = 0.6f,
        )
        val text = raw.getOrElse { return raw }
        val cleaned = text
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        return ContentOutputGuard.validatePodcastDualDialogueScript(cleaned, maxChars)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}
