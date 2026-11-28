package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.util.perf.CpuTopology
private const val TAG = "LightSpot/VectorPrecompute"

/**
 * L3 执行档位：
 * - [CONCESSION]（前台 CPU/OpenCL 低占用）：1 线程 + power=low + nice=19 + 绑定排除最高频簇后的核；
 * - [FULL]（后台全速，以及 Hexagon Embedding）：4 线程 + power=normal + nice=0，不限核。
 *
 * Hexagon 的矩阵在 DSP 上，不用 CPU 那套 1 线程低功耗。前台让路给端侧任务、批大小仍按运行模式，不在这里放宽。
 *
 * 档位为 Embedding 加载期配置（MNN thread_num/power 不依赖热更）：
 * 模式切换时由调度层在下一个 chunk 边界 unload + 按新档位 reload；
 * nice 与 sched_setaffinity 由 native encodeBatch 入口按当前档位逐批施加。
 */
enum class PreVecExecutionProfile(
    val threadNum: Int,
    val power: String,
    val nice: Int,
    val restrictToNonPrimeCores: Boolean,
) {
    CONCESSION(threadNum = 1, power = "low", nice = 19, restrictToNonPrimeCores = true),
    FULL(threadNum = 4, power = "normal", nice = 0, restrictToNonPrimeCores = false),
    ;

    companion object {
        /** 按运行模式取目标档位；PAUSED 不取批，按 CONCESSION 兜底（不会实际 encode）。 */
        fun forMode(mode: PreVecRunMode, embeddingOnHexagon: Boolean = false): PreVecExecutionProfile =
            resolvePreVecExecutionProfile(mode, embeddingOnHexagon = embeddingOnHexagon)
    }
}

/**
 * 已加载后端含 hexagon，或尚未加载且计划的第一档就是 hexagon。
 * 已加载成 CPU/OpenCL 时以实际后端为准，不再按计划里的 Hexagon 抬档。
 */
internal fun embeddingUsesHexagonHostProfile(loadedBackend: String, planFront: String?): Boolean {
    if (loadedBackend.isNotBlank()) return loadedBackend.contains("hexagon", ignoreCase = true)
    return planFront == EmbeddingBackendPlan.BACKEND_HEXAGON
}

/**
 * 执行档位：FULL=后台/锁屏全速；CONCESSION=前台 CPU/OpenCL 低占用。
 * Embedding 实际（或即将加载的第一档）是 Hexagon 时，主机线程和功耗用 [PreVecExecutionProfile.FULL]，
 * 避免 1 线程 + power=low。禁止再按「屏幕是否亮」把后台降成 CONCESSION。
 */
internal fun resolvePreVecExecutionProfile(
    mode: PreVecRunMode,
    @Suppress("UNUSED_PARAMETER") screenInteractive: Boolean = false,
    embeddingOnHexagon: Boolean = false,
): PreVecExecutionProfile = if (mode == PreVecRunMode.RUNNING_FULL || embeddingOnHexagon) {
    PreVecExecutionProfile.FULL
} else {
    PreVecExecutionProfile.CONCESSION
}

/** 将档位写入 native（线程数/power 在下次加载生效；nice/affinity 每次 encodeBatch 入口生效）。 */
internal fun applyEmbeddingComputeProfileToNative(profile: PreVecExecutionProfile) {
    val mask = if (profile.restrictToNonPrimeCores) CpuTopology.nonPrimeCoreMask() else 0L
    Log.i(
        TAG,
        "applyEmbeddingComputeProfile: $profile threads=${profile.threadNum} power=${profile.power} " +
            "nice=${profile.nice} mask=0x${mask.toString(16)}",
    )
    MnnEmbeddingNative.setEmbeddingComputeProfile(
        threadNum = profile.threadNum,
        power = profile.power,
        nice = profile.nice,
        cpuAffinityMask = mask,
    )
}
