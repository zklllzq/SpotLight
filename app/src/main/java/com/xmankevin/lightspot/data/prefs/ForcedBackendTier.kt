package com.xmankevin.lightspot.data.prefs

/**
 * 端侧强制档位：0 自动、2 GPU（OpenCL）、3 CPU、5 NPU（Hexagon，仅探测通过的机型）。
 * 1 为旧 QNN 档，4 为旧五档里的 CPU，读入都经 [coerce] 归 CPU。
 * Main [AiCapabilitySettingsScreen] 与 Embedding 文案一致；Embedding 存 string mode，见 [EmbeddingBackendMode].
 */
object ForcedBackendTier {
    const val AUTO = 0
    const val NPU = 1
    const val GPU_OPENCL = 2
    const val CPU = 3
    const val HEXAGON = 5
    const val MAX = 5

    /** Main 自动档 GPU 尝试顺序（仅 OpenCL）。 */
    val autoGpuBackendTypes: List<String> = listOf("opencl")

    fun coerce(value: Int): Int {
        if (value == HEXAGON) return HEXAGON
        val bounded = value.coerceIn(AUTO, CPU)
        return if (bounded == NPU) CPU else bounded
    }

    /** 设置页可展示的档位。Hexagon 只在本机探测通过时出现。 */
    fun exposedSettingsLevels(openClSupported: Boolean, hexagonSupported: Boolean = false): List<Int> = buildList {
        add(AUTO)
        if (hexagonSupported) add(HEXAGON)
        if (openClSupported) add(GPU_OPENCL)
        add(CPU)
    }

    fun label(level: Int): String = when (coerce(level)) {
        AUTO -> "自动"
        HEXAGON -> "NPU（Hexagon）"
        GPU_OPENCL -> "GPU（OpenCL）"
        CPU -> "CPU"
        else -> "自动"
    }

    /**
     * 1.4.6.17 前四档 (0–3) → 当时五档 (0–4)；保留供历史迁移链读取。
     */
    fun mapFourTierToFive(oldFourTier: Int): Int = when (oldFourTier.coerceIn(AUTO, 3)) {
        AUTO -> AUTO
        NPU -> NPU
        2 -> 3 // 旧 GPU(OpenCL) → 五档 OpenCL
        3 -> 4 // 旧 CPU → 五档 CPU
        else -> AUTO
    }

    /**
     * 移除 Vulkan 档：将 DataStore 中旧档位规范为四档 (0–3)。
     * @param fiveTierSchema 是否已执行 v14617 五档迁移（区分 stored=3 是 OpenCL 还是旧 CPU）。
     */
    fun migrateStoredTierToFourTier(stored: Int, fiveTierSchema: Boolean): Int = when (stored) {
        AUTO -> AUTO
        NPU -> CPU
        2 -> GPU_OPENCL // 旧 Vulkan 或旧四档 OpenCL
        3 -> if (fiveTierSchema) GPU_OPENCL else CPU
        4 -> CPU
        else -> AUTO
    }

    fun isGpuTier(tier: Int): Boolean = coerce(tier) == GPU_OPENCL

    /**
     * 当前 JNI 上报的 backend（mnn_opencl / mnn_cpu）是否满足用户强制档位意图。
     */
    fun loadedBackendMatchesTier(tier: Int, loadedBackend: String): Boolean {
        val backend = loadedBackend.lowercase()
        return when (coerce(tier)) {
            GPU_OPENCL -> backend.contains("opencl")
            HEXAGON -> backend.contains("hexagon")
            CPU -> backend.contains("cpu")
            else -> true
        }
    }
}

/** Embedding DataStore / UI 字符串档位（与 [ForcedBackendTier] 文案对齐）。 */
object EmbeddingBackendMode {
    const val AUTO = "auto"
    /** 旧存储值，只用于读入归一为 [CPU]。 */
    const val NPU = "npu"
    const val HEXAGON = "hexagon"
    const val OPENCL = "opencl"
    const val CPU = "cpu"

    /** 已移除 vulkan；导入/旧配置中的 vulkan 归一为 opencl。旧 npu 仍归 cpu。 */
    fun normalize(raw: String?): String = when (raw?.trim()?.lowercase()) {
        CPU, OPENCL, HEXAGON -> raw.trim().lowercase()
        NPU -> CPU
        "vulkan" -> OPENCL
        else -> AUTO
    }

    fun label(mode: String): String = when (normalize(mode)) {
        HEXAGON -> ForcedBackendTier.label(ForcedBackendTier.HEXAGON)
        OPENCL -> ForcedBackendTier.label(ForcedBackendTier.GPU_OPENCL)
        CPU -> ForcedBackendTier.label(ForcedBackendTier.CPU)
        else -> ForcedBackendTier.label(ForcedBackendTier.AUTO)
    }

    fun isStrictGpu(mode: String): Boolean = normalize(mode) == OPENCL
}
