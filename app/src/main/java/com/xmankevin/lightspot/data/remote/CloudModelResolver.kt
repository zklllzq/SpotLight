package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore

/**
 * AI 能力云端 DeepSeek 模型的**唯一运行时解析入口**（含用户在 AI 能力管理中的「云侧模型」override）。
 *
 * - API 请求 `model` id 与任务卡片 / pipeline / SummaryCard 底栏展示名**必须**同源经本对象解析。
 * - 禁止业务方直接调用 [DeepSeekModel.displayNameForCapability]（无 override）或
 *   [CloudPipelineLabel.forCapability]（无 override）作为运行中任务的展示来源。
 * - 无 DataStore 的纯默认映射（占位兜底、单元测试、@Preview）可使用本对象的 sync 方法并传 `cloudModelOverride = null`。
 */
object CloudModelResolver {
    fun modelIdForCapability(
        capability: AiCapability,
        cloudModelOverride: String? = null,
    ): String = DeepSeekModel.modelIdForCapability(capability, cloudModelOverride)

    fun displayNameForCapability(
        capability: AiCapability,
        cloudModelOverride: String? = null,
    ): String = DeepSeekModel.displayNameForModelId(
        modelIdForCapability(capability, cloudModelOverride),
    )

    /** 云端 DeepSeek 单模型链路展示（任务列表「使用模型」、SummaryCard 底栏等）。 */
    fun pipelineLabelForCapability(
        capability: AiCapability,
        cloudModelOverride: String? = null,
    ): String = displayNameForCapability(capability, cloudModelOverride)

    /** 端云协同播客：`DeepSeek V4 * → 系统 TTS`。 */
    fun podcastHybridPipelineLabel(cloudModelOverride: String? = null): String =
        CloudPipelineLabel.podcastCloudDeepSeekAndSystemTts(
            displayNameForCapability(AiCapability.PODCAST, cloudModelOverride),
        )

    suspend fun cloudModelOverride(
        dataStore: OnDeviceLlmDataStore,
        capability: AiCapability,
    ): String? = dataStore.getCloudModelForCapability(capability)

    suspend fun resolveModelId(
        dataStore: OnDeviceLlmDataStore,
        capability: AiCapability,
    ): String = modelIdForCapability(capability, cloudModelOverride(dataStore, capability))

    suspend fun resolveDisplayName(
        dataStore: OnDeviceLlmDataStore,
        capability: AiCapability,
    ): String = displayNameForCapability(capability, cloudModelOverride(dataStore, capability))

    suspend fun resolvePipelineLabel(
        dataStore: OnDeviceLlmDataStore,
        capability: AiCapability,
    ): String = pipelineLabelForCapability(capability, cloudModelOverride(dataStore, capability))

    suspend fun resolvePodcastHybridPipeline(dataStore: OnDeviceLlmDataStore): String =
        podcastHybridPipelineLabel(cloudModelOverride(dataStore, AiCapability.PODCAST))
}

/** 首页摘要区云端模型底栏展示（每日/7天 vs 收藏摘要分能力）。 */
data class SummaryCloudModelDisplayLabels(
    val multiSummary: String = CloudModelResolver.displayNameForCapability(AiCapability.MULTI_SUMMARY),
    val favoriteSummary: String = CloudModelResolver.displayNameForCapability(AiCapability.FAVORITE_SUMMARY),
)
