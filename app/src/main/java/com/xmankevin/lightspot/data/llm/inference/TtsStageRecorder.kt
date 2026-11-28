package com.xmankevin.lightspot.data.llm.inference
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.util.power.effectiveSampledPowerMw
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.podcast.PodcastInferenceStages
/**
 * 系统 TTS 多轮合成阶段埋点：phase 更新 + 按轮 recordStage（含功耗采样）。
 */
class TtsStageRecorder(
    private val coordinator: InferenceTaskCoordinator,
    private val taskId: String,
    private val context: Context,
    private val taskType: String = "播客",
) {
    private var roundStartedAtMs: Long = 0L
    private var totalRounds: Int = 0

    fun recordSessionInit(durationMs: Long) {
        PodcastInferenceStages.recordTtsSessionInit(coordinator, taskId, durationMs)
    }

    fun recordPcmAssembly(durationMs: Long) {
        PodcastInferenceStages.recordPcmAssembly(coordinator, taskId, durationMs)
    }

    fun beginSynthesis(totalRounds: Int) {
        this.totalRounds = totalRounds.coerceAtLeast(1)
        coordinator.updatePhase(taskId, "语音合成中")
        if (this.totalRounds > 1) {
            coordinator.updatePhase(taskId, "TTS 合成 (1/${this.totalRounds})")
        }
    }

    fun beforeRound(roundIndex: Int, totalRounds: Int) {
        this.totalRounds = totalRounds.coerceAtLeast(1)
        roundStartedAtMs = System.currentTimeMillis()
        if (this.totalRounds > 1) {
            coordinator.updatePhase(taskId, "TTS 合成 (${roundIndex + 1}/${this.totalRounds})")
        }
    }

    fun afterRound(
        roundIndex: Int,
        durationMs: Long,
        modelPipeline: String? = null,
        pcmBytes: Int = 0,
    ) {
        val roundMs = if (roundStartedAtMs > 0L) {
            (System.currentTimeMillis() - roundStartedAtMs).coerceAtLeast(1L).also { roundStartedAtMs = 0L }
        } else {
            durationMs.coerceAtLeast(1L)
        }
        val n = totalRounds.coerceAtLeast(1)
        Log.i(
            TAG,
            "round=${roundIndex + 1}/$n durationMs=$roundMs pcmBytes=$pcmBytes taskId=$taskId",
        )
        val powerMw = effectiveSampledPowerMw(context, modelPipeline, taskType)
        coordinator.recordStage(
            taskId = taskId,
            stageId = "tts_synth_round_${roundIndex + 1}",
            label = "TTS 合成",
            durationMs = roundMs,
            detail = "powerMw=${powerMw.toLong()}",
        )
    }

    private companion object {
        const val TAG = "TtsStageRecorder"
    }
}
