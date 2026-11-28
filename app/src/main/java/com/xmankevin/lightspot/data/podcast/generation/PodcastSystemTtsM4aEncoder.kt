package com.xmankevin.lightspot.data.podcast.generation

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.podcast.PodcastInferenceStages
import com.xmankevin.lightspot.data.podcast.PodcastIntroBed
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.util.audio.AudioEncoder
import com.xmankevin.lightspot.util.audio.PodcastOnDevicePcmDiagnostics
import com.xmankevin.lightspot.util.audio.StreamingM4aEncoder
import com.xmankevin.lightspot.util.audio.computePcmLevelStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * 系统 TTS PCM → 片头混音 → 流式 AAC/M4A 落盘的产物：是否成功、编码结果、时长、片头字节数与单声道 PCM 总量。
 */
internal data class SystemTtsM4aOutcome(
    val success: Boolean,
    val encodeResult: AudioEncoder.EncodeResult?,
    val durationMs: Long,
    val preRoundAudioBytes: Long,
    val totalMonoPcmBytes: Long,
)

/**
 * 系统 TTS → M4A 编码管线（端侧 / 端云协同单人播报共用）。
 *
 * - **TTS 全速**：Producer 只负责合成并送入 Channel；不在编码器内长阻塞。
 * - **编码交错**：Consumer 入队后非阻塞 flush，仅在单 chunk 时间预算内（≤500ms）做有限阻塞排空。
 * - **finish 完整收尾**：TTS 结束后 cross-segment 喂帧 + EOS 排空（修复长脚本 M4A 失败）。
 * - 流式失败时用 spool 下的整段 PCM 批量编码兜底；并扫描 PCM 电平写入 [PodcastOnDevicePcmDiagnostics]。
 */
internal class PodcastSystemTtsM4aEncoder(private val context: Context) {
    private companion object {
        const val TAG = "PodcastService"
        /** TTS→编码 Channel 容量：允许 TTS 略领先编码（≈2 chunk），不积压整段脚本。 */
        private const val TTS_PCM_CHANNEL_CAPACITY = 2
        /** 仅在积压超过高水位时，每 chunk 最多阻塞泵的墙钟预算（纳秒）；TTS 轮间最多约 500ms。 */
        private const val ENCODER_BLOCK_DRAIN_BUDGET_NS = 500_000_000L
        /** 超过该待喂 PCM 量时，在预算内阻塞泵以降低 finish 积压。 */
        private const val ENCODER_HIGH_WATER_BYTES = 1_500_000
    }

    /**
     * TTS 期间轻量泵：非阻塞 flush + 仅在高水位积压时最多阻塞约 500ms，不拖慢每轮 TTS。
     */
    private fun drainEncoderDuringTts(encoder: StreamingM4aEncoder) {
        encoder.drainAvailableNonBlocking()
        val drainUntil = System.nanoTime() + ENCODER_BLOCK_DRAIN_BUDGET_NS
        while (
            encoder.pendingFeedBytes() > ENCODER_HIGH_WATER_BYTES &&
            System.nanoTime() < drainUntil
        ) {
            encoder.drainOnceBlocking()
        }
    }

    suspend fun encodeSystemTtsToM4a(
        m4aFile: File,
        sampleRate: Int,
        useHardwareAac: Boolean,
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        podcastType: PodcastType,
        producePcm: suspend (emit: suspend (ByteArray) -> Unit) -> Unit,
    ): SystemTtsM4aOutcome {
        val mixer = PodcastIntroBed.introNarrationMixer(context, sampleRate, podcastType)
        val preRoundBytes = mixer.preRoundAudioBytes
        val pcmChannel = Channel<ByteArray>(capacity = TTS_PCM_CHANNEL_CAPACITY)
        var encodeResult: AudioEncoder.EncodeResult? = null
        var opened: AudioEncoder.StreamingEncoderHandle? = null
        val encodeT0 = System.currentTimeMillis()
        try {
            opened = AudioEncoder.openStreamingM4aEncoder(m4aFile, useHardwareAac, sampleRate)
            val config = opened.config
            if (config.fallbackReason != null || opened.runtimeHardwareFallback) {
                coordinator.updatePhase(taskId, "硬件编码不可用，已改用软件编码")
            }
            coroutineScope {
                val spoolFile = File(context.cacheDir, "podcast_spool_$taskId.pcm")
                val producer = launch(Dispatchers.IO) {
                    try {
                        if (mixer.prefix.isNotEmpty()) {
                            pcmChannel.send(mixer.prefix)
                        }
                        producePcm { chunk ->
                            val mixed = mixer.pushTts(chunk)
                            if (mixed.isNotEmpty()) pcmChannel.send(mixed)
                        }
                        val leftover = mixer.finish()
                        if (leftover.isNotEmpty()) pcmChannel.send(leftover)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "[播客] encodeSystemTtsToM4a TTS/PCM 生产失败: taskId=$taskId", e)
                        throw e
                    } finally {
                        pcmChannel.close()
                    }
                }
                val consumer = launch(Dispatchers.IO) {
                    try {
                        FileOutputStream(spoolFile).use { spool ->
                            opened.encoder.use { encoder ->
                                for (chunk in pcmChannel) {
                                    spool.write(chunk)
                                    encoder.appendPcm(chunk)
                                    drainEncoderDuringTts(encoder)
                                }
                                encodeResult = encoder.finish()
                            }
                        }
                    } finally {
                        if (encodeResult?.success == true && spoolFile.isFile && spoolFile.length() > 0L) {
                            runCatching {
                                logPcmLevelDiagnostics("[播客] 端侧", spoolFile.readBytes())
                            }
                        }
                        if (encodeResult?.success != true && spoolFile.isFile && spoolFile.length() > 0L) {
                            Log.w(TAG, "[播客] 流式 M4A 失败，改用整段批量编码: taskId=$taskId")
                            if (m4aFile.exists()) m4aFile.delete()
                            val pcm = spoolFile.readBytes()
                            val batchOk = AudioEncoder.encodeToM4a(
                                pcmData = pcm,
                                outputFile = m4aFile,
                                sampleRate = sampleRate,
                                useHardwareAac = useHardwareAac,
                            )
                            val batchConfig = AudioEncoder.resolveAacEncoder(useHardwareAac).copy(sampleRate = sampleRate)
                            encodeResult = AudioEncoder.EncodeResult(
                                success = batchOk,
                                codecName = batchConfig.codecName,
                                channels = batchConfig.channels,
                                usedHardware = batchConfig.usedHardware,
                                fallbackReason = if (batchOk) "streaming_stall_batch_fallback" else "batch_fallback_failed",
                                encodedMonoPcmBytes = pcm.size.toLong(),
                            )
                        }
                        spoolFile.delete()
                    }
                }
                producer.join()
                consumer.join()
            }
        } catch (e: CancellationException) {
            if (m4aFile.exists()) m4aFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "[播客] encodeSystemTtsToM4a 异常: taskId=$taskId", e)
            if (m4aFile.exists()) m4aFile.delete()
            val failedConfig = opened?.config ?: AudioEncoder.resolveAacEncoder(useHardwareAac)
            encodeResult = AudioEncoder.EncodeResult(
                success = false,
                codecName = failedConfig.codecName,
                channels = failedConfig.channels,
                usedHardware = failedConfig.usedHardware,
                fallbackReason = failedConfig.fallbackReason ?: (e.message ?: "encode_exception"),
            )
        }
        val result = encodeResult
            ?: AudioEncoder.EncodeResult(
                success = false,
                codecName = opened?.config?.codecName ?: AudioEncoder.HARDWARE_AAC_CODEC_NAME,
                channels = opened?.config?.channels ?: 1,
                usedHardware = opened?.config?.usedHardware ?: false,
                fallbackReason = "encode_result_missing",
            )
        coordinator.recordStage(
            taskId = taskId,
            stageId = PodcastInferenceStages.STAGE_ENCODE_M4A,
            label = "M4A 封装",
            durationMs = (System.currentTimeMillis() - encodeT0).coerceAtLeast(1L),
            status = if (result.success) "ok" else "fail",
            detail = result.toDetailString(),
        )
        val totalMono = result.encodedMonoPcmBytes
        return SystemTtsM4aOutcome(
            success = result.success,
            encodeResult = result,
            durationMs = AudioEncoder.pcmDurationMsFromMonoBytes(totalMono, sampleRate),
            preRoundAudioBytes = preRoundBytes,
            totalMonoPcmBytes = totalMono,
        )
    }

    /**
     * 扫描 16-bit LE 单声道 PCM，便于在 logcat 区分「整段无声」与「仅播放端无声」；
     * 并写入 [PodcastOnDevicePcmDiagnostics] 供自动化测试读取。
     */
    private fun logPcmLevelDiagnostics(label: String, pcm: ByteArray) {
        val stats = computePcmLevelStats(pcm)
        if (stats == null) {
            Log.w(TAG, "$label PCM诊断: 过短 size=${pcm.size}")
            return
        }
        PodcastOnDevicePcmDiagnostics.record(stats)
        Log.i(
            TAG,
            "$label PCM诊断: frames=${stats.frames} maxAbs=${stats.maxAbs} rms=${"%.5f".format(stats.rms)} " +
                "maxAbsSecondHalf=${stats.maxAbsSecondHalf} crest≈${"%.1f".format(stats.crestApprox)}"
        )
    }
}
