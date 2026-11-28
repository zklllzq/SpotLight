package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
object InferenceBackendLabels {
    const val HYBRID_BACKEND = "云端+端侧"

    enum class DetailBackendMode {
        PureCloud,
        Hybrid,
        OnDevice,
    }

    /** 与任务卡片 [com.xmankevin.lightspot.ui.business.resolveBackendTagVisual] 同一套图标分类。 */
    enum class BackendIconKind {
        Cloud,
        CloudSync,
        Memory,
        Speed,
        DeveloperBoard,
        Npu,
    }

    fun backendIconKind(backend: String): BackendIconKind {
        val lower = backend.lowercase()
        if (backend.contains("云端+端侧") || backend.contains("端侧+云端")) {
            return BackendIconKind.CloudSync
        }
        val onDevice = backend.contains("端侧") ||
            lower.contains("opencl") ||
            lower.contains("vulkan") ||
            lower.contains("hexagon") ||
            lower == "cpu" ||
            lower == "mnn_cpu" ||
            lower == "mnn_opencl" ||
            lower == "mnn_hexagon" ||
            backend.contains("GPU") ||
            backend.contains("NPU（Hexagon）")
        if (onDevice) {
            return when {
                lower.contains("hexagon") || backend.contains("NPU（Hexagon）") -> BackendIconKind.Npu
                lower.contains("opencl") || lower.contains("vulkan") ||
                    backend.contains("GPU") -> BackendIconKind.Speed
                (lower.contains("cpu") || backend.contains("CPU")) &&
                    !backend.contains("端侧") -> BackendIconKind.DeveloperBoard
                else -> BackendIconKind.Memory
            }
        }
        return when {
            backend.contains("云端") ||
                lower.contains("cloud") ||
                lower.contains("api") -> BackendIconKind.Cloud
            else -> BackendIconKind.Memory
        }
    }

    fun isHybridBackend(backend: String): Boolean =
        backend.contains(HYBRID_BACKEND) || backend.contains("端侧+云端")

    fun isPureCloudBackend(backend: String): Boolean =
        (backend.lowercase().contains("cloud") ||
            backend.lowercase().contains("api") ||
            backend.contains("云端")) &&
            !isHybridBackend(backend)

    fun isCloudLikeBackend(backend: String): Boolean =
        isPureCloudBackend(backend) || isHybridBackend(backend)

    fun detailBackendMode(backend: String): DetailBackendMode = when {
        isHybridBackend(backend) -> DetailBackendMode.Hybrid
        isPureCloudBackend(backend) -> DetailBackendMode.PureCloud
        else -> DetailBackendMode.OnDevice
    }

    /** 推理任务列表卡片「运行模式」标签：端云协同任务固定展示 HYBRID，不被 modelPipeline 中的「云端」覆盖。 */
    fun cardBackendLabel(backend: String, modelPipeline: String?): String =
        if (isHybridBackend(backend)) HYBRID_BACKEND else (modelPipeline ?: backend)

    /** 详情页摘要行、执行日志元数据等统一展示后端标签。 */
    fun displayBackendLabel(backend: String, modelPipeline: String? = null): String =
        cardBackendLabel(backend, modelPipeline)

    /**
     * 旧历史记录：backend 已是端云协同，但 modelPipeline 仍写入纯「云端」占位。
     * 用于 [com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore] 一次性迁移。
     */
    fun needsStaleHybridModelPipelineFix(backend: String, modelPipeline: String?): Boolean =
        isHybridBackend(backend) &&
            modelPipeline != null &&
            modelPipeline != HYBRID_BACKEND &&
            isPureCloudBackend(modelPipeline)

    /**
     * 旧历史：端云协同播客误写入 backend=「云端」，但 pipeline 或 stage 已含系统 TTS / 云端+TTS 分步。
     */
    fun needsStaleHybridBackendFix(record: InferenceTaskRecord): Boolean {
        if (!isPureCloudBackend(record.backend)) return false
        val isPodcast = record.taskType.contains("播客") || record.podcastType != null
        if (!isPodcast) return false
        if (CloudPipelineLabel.isHybridPodcastPipeline(record.pipelineDescription, record.modelPipeline)) {
            return true
        }
        val stages = record.stageEvents.orEmpty()
        val hasTts = stages.any { InferenceStageEventMerge.isTtsSynthStage(it) }
        val hasCloudHttp = stages.any {
            InferenceStageEventMerge.isCloudOnlyStage(it) && it.stageId != "complete"
        }
        return hasTts && hasCloudHttp
    }

    /** 待重试任务卡片后端标签：均来自 [com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue] 端侧队列。 */
    fun embeddingBackend(): String =
        com.xmankevin.lightspot.native.MnnEmbeddingNative.getEmbeddingBackend()

    fun lastLoadBackend(): String =
        com.xmankevin.lightspot.native.MnnNative.getLastLoadBackend()

    fun checkModelDynamicShape(modelPath: String): Boolean? =
        com.xmankevin.lightspot.native.MnnNative.checkModelDynamicShape(modelPath)

    fun interruptedTaskBackendLabel(slot: ModelSlot): String = when (slot) {
        ModelSlot.EMBED -> "Embedding"
        ModelSlot.SUMMARY, ModelSlot.TTS -> "端侧"
    }
}
