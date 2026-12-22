package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.AiCapabilityRunAvailability
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore

/** LLM 设置页 / AI 能力管理页共用的 UI 状态；由 [LlmSettingsViewModel] 单点写入。 */
data class LlmSettingsUiState(
    // ── DeepSeek 云端 ──
    val apiKey: String = "",
    val volcApiKey: String = "",
    val volcAppId: String = "",
    val volcAccessKey: String = "",
    val volcInstanceId: String = "",
    val inputKey: String = "",
    val apiKeyHistory: Set<String> = emptySet(),
    val balanceCache: String = "",
    val balanceInfo: String? = null,
    val loadingBalance: Boolean = false,

    // ── 端侧（主模型 + Embedding）──
    val summaryDeployed: Boolean = false,
    val embedDeployed: Boolean = false,
    /** 部署态是否已从磁盘刷新；未就绪前勿展示「请导入 Main」tip，避免进入页闪一下。 */
    val deploymentStateReady: Boolean = false,
    val summaryName: String? = null,
    val embedName: String? = null,
    val summaryProgress: Int = 0,
    val embedProgress: Int = 0,
    val summaryStage: String? = null,
    val embedStage: String? = null,

    // ── Main Lite（第二套主模型权重，与 Main 同级；1.4.3.05 起无投机）──
    val summaryMainLiteDeployed: Boolean = false,
    val summaryMainLiteName: String? = null,
    val summaryMainLiteProgress: Int = 0,
    val summaryMainLiteStage: String? = null,
    val deleteMainLiteTarget: ModelSlot? = null,
    val importMainLiteTarget: ModelSlot = ModelSlot.SUMMARY,

    // ── 模型选择 ──
    val choiceMulti: String = ModelChoice.DISABLED,
    val choiceFavorite: String = ModelChoice.DISABLED,
    val choiceTranslation: String = ModelChoice.DISABLED,
    val choiceTopicClassify: String = ModelChoice.DISABLED,
    val choiceSemanticSearch: String = ModelChoice.DISABLED,
    val aiSearchOnDeviceVariant: String = "embedding",
    val choicePodcast: String = ModelChoice.DISABLED,
    val capabilityChoices: Map<String, String> = emptyMap(),
    /** 各 AI 能力端侧档位：key 同 [AiCapability.key]，0–3 */
    val capabilityForcedLevels: Map<String, Int> = emptyMap(),
    /** 各 AI 能力云端 DeepSeek 档位 override：deepseek-v4-pro / deepseek-v4-flash */
    val capabilityCloudModels: Map<String, String> = emptyMap(),
    /**
     * AI 能力管理页每行 id → 端侧模型（Main|Main Lite）；row id 为 `multi` / `capability_group:article_decision` 等，
     * 与 [LlmSettingsViewModel] 中 `setModelChoice` 的 [id] 规则一致。
     */
    val llmVariantByRowId: Map<String, String> = emptyMap(),
    /** 各 AI 能力行 id → 上次非 DISABLED 选择（开关关闭时仍显示用户设定值，而非「不运行」）。 */
    val lastChoiceByRowId: Map<String, String> = emptyMap(),
    /** 开关打开被拒绝时加一，让该行开关按关闭态重挂，避免液态开关停在打开外观。 */
    val capabilitySwitchEpoch: Map<String, Int> = emptyMap(),

    // ── 联网搜索 ──
    val webSearchEnabled: Boolean = false,

    /** 垃圾输出自动清除 mmap 缓存 */
    val autoCleanMmapOnGarbage: Boolean = true,

    /** 1.4.4.01：后台预加载并尽量常驻 Main/Embedding（受门控）。 */
    val modelResidencyEnabled: Boolean = false,
    /** 配置侧是否存在始终端侧×CPU 驻留需求；false 时副标题标红提示。 */
    val cpuResidencyConfigDemand: Boolean = true,

    /** 向量化后端：auto / opencl / cpu。 */
    val embeddingBackendMode: String = "auto",

    /** 「前台继续预向量化」开关（默认关）。 */
    val preVecForegroundAllowed: Boolean = false,

    /** 预向量化车道 Failed 的原因（设置页向量化后端卡片下方提示）。 */
    val embeddingBackendFailureHint: String? = null,

    /** 设备是否支持 OpenCL（lib + platform/device 探测）；false 时隐藏 OpenCL 选项并跳过导入冷编译。 */
    val openClSupported: Boolean = true,
    val openClSupportKnown: Boolean = false,
    val openClUnsupportedReason: String? = null,
    val hexagonSupported: Boolean = false,

    /** Main / Main Lite 手动 OpenCL 预编译进行中 */
    val openClWarmupMainBusy: Boolean = false,
    val openClWarmupMainLiteBusy: Boolean = false,

    // ── 删除确认 ──
    val deleteSlotTarget: ModelSlot? = null,

    // ── 导入目标槽位 ──
    val importSlotTarget: ModelSlot = ModelSlot.SUMMARY,

    // ── 校验加载中（用于「校验」按钮 loading 态）──
    val validatingSlot: ModelSlot? = null,
    /** true 表示当前正在校验 Main Lite 单路权重 */
    val validatingMainLite: Boolean = false,

    // ── 菜单展开 ──
    val modelMenuExpandedKey: String? = null,

    // ── Toast ──
    val toastMessage: String? = null,
) {
    val anySlotDeployed: Boolean
        get() = summaryDeployed || embedDeployed

    val volcAccountReady: Boolean
        get() = VolcEngineTtsDataStore.SavedAccount(volcApiKey, volcAppId, volcAccessKey, volcInstanceId).isComplete

    internal fun runAvailability(): AiCapabilityRunAvailability = AiCapabilityRunAvailability(
        deepSeekReady = apiKey.isNotBlank(),
        volcReady = volcAccountReady,
        mainReady = summaryDeployed,
        embedReady = embedDeployed,
    )

    val displayBalance: String?
        get() = balanceInfo ?: balanceCache.takeIf { it.isNotBlank() }
}
