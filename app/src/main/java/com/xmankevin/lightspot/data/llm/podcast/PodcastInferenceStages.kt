package com.xmankevin.lightspot.data.llm.podcast

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
/**
 * 播客推理任务：TTS 之后的封装/落盘阶段埋点，避免 TTS 段误吞 M4A 编码等耗时。
 */
object PodcastInferenceStages {
    const val STAGE_TTS_SESSION_INIT = "podcast_tts_session_init"
    const val STAGE_PCM_ASSEMBLY = "podcast_pcm_assembly"
    const val STAGE_ENCODE_M4A = "podcast_encode_m4a"
    const val STAGE_SAVE = "podcast_save"
    const val STAGE_TASK_COMPLETE = "task_complete"

    fun isTtsPrepStage(event: InferenceStageEvent): Boolean =
        event.stageId == STAGE_TTS_SESSION_INIT || event.stageId == STAGE_PCM_ASSEMBLY

    fun orderedTtsPrepStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        val init = events.filter { it.stageId == STAGE_TTS_SESSION_INIT }
        val assembly = events.filter { it.stageId == STAGE_PCM_ASSEMBLY }
        return init + assembly
    }

    fun isPostTtsStage(event: InferenceStageEvent): Boolean =
        event.stageId == STAGE_ENCODE_M4A || event.stageId == STAGE_SAVE

    fun isTaskTerminalStage(event: InferenceStageEvent): Boolean =
        event.stageId == STAGE_TASK_COMPLETE

    fun orderedPostTtsStages(events: List<InferenceStageEvent>): List<InferenceStageEvent> {
        val encode = events.filter { it.stageId == STAGE_ENCODE_M4A }
        val save = events.filter { it.stageId == STAGE_SAVE }
        return encode + save
    }

    fun taskCompleteStage(): InferenceStageEvent =
        InferenceStageEvent(
            stageId = STAGE_TASK_COMPLETE,
            label = "完成",
            durationMs = 1L,
        )

    fun recordTtsSessionInit(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        durationMs: Long,
    ) {
        coordinator.recordStage(
            taskId = taskId,
            stageId = STAGE_TTS_SESSION_INIT,
            label = "TTS 初始化",
            durationMs = durationMs.coerceAtLeast(1L),
        )
    }

    fun recordPcmAssembly(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        durationMs: Long,
    ) {
        coordinator.recordStage(
            taskId = taskId,
            stageId = STAGE_PCM_ASSEMBLY,
            label = "PCM 拼接",
            durationMs = durationMs.coerceAtLeast(1L),
        )
    }

    inline fun recordEncodeM4a(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        block: () -> Boolean,
        detail: String? = null,
    ): Boolean {
        val t0 = System.currentTimeMillis()
        val ok = block()
        coordinator.recordStage(
            taskId = taskId,
            stageId = STAGE_ENCODE_M4A,
            label = "M4A 封装",
            durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
            status = if (ok) "ok" else "fail",
            detail = detail,
        )
        return ok
    }

    fun recordEncodeM4aWithResult(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        block: () -> com.xmankevin.lightspot.util.audio.AudioEncoder.EncodeResult,
    ): com.xmankevin.lightspot.util.audio.AudioEncoder.EncodeResult {
        val t0 = System.currentTimeMillis()
        val result = block()
        coordinator.recordStage(
            taskId = taskId,
            stageId = STAGE_ENCODE_M4A,
            label = "M4A 封装",
            durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
            status = if (result.success) "ok" else "fail",
            detail = result.toDetailString(),
        )
        return result
    }

    inline fun recordSave(
        coordinator: InferenceTaskCoordinator,
        taskId: String,
        block: () -> Unit,
    ) {
        val t0 = System.currentTimeMillis()
        block()
        coordinator.recordStage(
            taskId = taskId,
            stageId = STAGE_SAVE,
            label = "写入本地",
            durationMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
        )
    }
}
