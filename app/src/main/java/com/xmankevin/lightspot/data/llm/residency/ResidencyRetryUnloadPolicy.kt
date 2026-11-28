package com.xmankevin.lightspot.data.llm.residency

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.policy.MmapCacheClearPolicy
/**
 * 驻留 ON 时 retry / 加载路径切换是否仍须 unload 的纯策略（可单测）。
 *
 * Main ↔ Main Lite、LLM ↔ Embedding 等常规多任务切换 **不算** 非常规路径切换。
 */
object ResidencyRetryUnloadPolicy {

    enum class SummaryWeightsKind {
        MAIN,
        MAIN_LITE,
        OTHER,
    }

    /** 从已部署权重目录路径推断 Main / Main Lite（路径启发式；Main 常为 `model_*` 目录，不可靠时须传 [isMainLitePath]）。 */
    fun classifySummaryWeightsPath(path: String?): SummaryWeightsKind {
        if (path.isNullOrBlank()) return SummaryWeightsKind.OTHER
        val lower = path.lowercase()
        return when {
            "main_lite" in lower || "mainlite" in lower || "lite" in lower && "main" in lower ->
                SummaryWeightsKind.MAIN_LITE
            else -> SummaryWeightsKind.OTHER
        }
    }

    /** SUMMARY mmap / encoder 分桶：以是否 Main Lite 为准，Main 含 `summary/model_*` 等部署路径。 */
    fun summaryMmapRelativePath(isMainLitePath: Boolean): String =
        if (isMainLitePath) "mmap/SUMMARY/main_lite" else "mmap/SUMMARY/main"

    fun encoderTuningCacheKey(
        slot: com.xmankevin.lightspot.data.prefs.ModelSlot,
        backend: String,
        isMainLitePath: Boolean = false,
    ): String {
        if (slot != com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY) {
            return "${slot.name}_$backend"
        }
        return "${slot.name}_${backend}_${if (isMainLitePath) "main_lite" else "main"}"
    }

    const val OPENCL_BUCKET = "opencl"
    const val HEXAGON_BUCKET = "hexagon"

    /**
     * CPU / OpenCL / Hexagon 不得共用 tmp_path：CPU 的 `.static` 会污染 OpenCL 分块 cachefile，
     * Hexagon 的 `hexagon_w_*.bin` 也会被当成变体根里的遗留文件挪走或清掉。`cpu` 只用于收回误放的 `.static`。
     */
    val MMAP_BACKEND_BUCKETS: List<String> = listOf("cpu", OPENCL_BUCKET, HEXAGON_BUCKET)

    /**
     * 将 JNI backend 标签归到 mmap 子目录名。
     * CPU 必须留在变体根（`.static` 随 tmp_path 重建，子目录会让 decode 变冷）；
     * OpenCL / Hexagon 才分子目录，避免和 CPU `.static` 互相污染。
     */
    fun mmapBackendBucket(backend: String?): String? {
        val b = backend?.trim()?.lowercase().orEmpty()
        return when {
            b.contains("opencl") -> OPENCL_BUCKET
            b.contains("hexagon") -> HEXAGON_BUCKET
            else -> null
        }
    }

    /** [prepareSlotMmapDirectory] 的结果：本次加载用的目录，以及从旧布局搬过来的文件数。 */
    data class SlotMmapDirectory(
        val dir: java.io.File,
        val variantDir: java.io.File,
        val staticRestored: Int,
        val runtimeCachefilesMoved: Int,
        val hexagonWeightsMoved: Int,
    )

    /**
     * 返回 [backend] 的加载目录，并把旧布局遗留的文件归位：误进 `cpu/` 的 `.static` 回变体根，
     * 变体根里的 OpenCL cachefile 进 `opencl/`，变体根里的 Hexagon 权重进 `hexagon/`（只搬不删，免重新生成）。
     */
    fun prepareSlotMmapDirectory(
        mnnDataRoot: java.io.File,
        slot: com.xmankevin.lightspot.data.prefs.ModelSlot,
        isMainLitePath: Boolean,
        backend: String,
    ): SlotMmapDirectory {
        val variant = resolveMmapDirectory(mnnDataRoot, slot, isMainLitePath)
        val dir = resolveMmapDirectory(mnnDataRoot, slot, isMainLitePath, backend).apply { mkdirs() }
        return SlotMmapDirectory(
            dir = dir,
            variantDir = variant,
            staticRestored = migrateLegacyStaticMmap(java.io.File(variant, "cpu"), variant),
            runtimeCachefilesMoved = migrateLegacyRuntimeCachefiles(
                variant,
                resolveMmapDirectory(mnnDataRoot, slot, isMainLitePath, OPENCL_BUCKET),
            ),
            hexagonWeightsMoved = migrateLegacyHexagonWeightCache(
                variant,
                resolveMmapDirectory(mnnDataRoot, slot, isMainLitePath, HEXAGON_BUCKET),
            ),
        )
    }

    /**
     * SUMMARY 槽 Main / Main Lite 须用独立 mmap 目录；[backend] 非空时再按 CPU/OpenCL/Hexagon 分子目录。
     * @param isMainLitePath 由 [LlmTaskRouter.pathMatchesDeployedMainLite] 判定，勿仅靠路径字符串。
     */
    fun resolveMmapDirectory(
        mnnDataRoot: java.io.File,
        slot: com.xmankevin.lightspot.data.prefs.ModelSlot,
        isMainLitePath: Boolean = false,
        backend: String? = null,
    ): java.io.File {
        val variant = if (slot != com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY) {
            java.io.File(mnnDataRoot, "mmap/${slot.name}")
        } else {
            java.io.File(mnnDataRoot, summaryMmapRelativePath(isMainLitePath))
        }
        val bucket = mmapBackendBucket(backend) ?: return variant
        return java.io.File(variant, bucket)
    }

    /**
     * 把变体根目录里遗留的 `*_mnn_cachefile.bin` 迁到 OpenCL 子目录（一次性 move）。
     * `.static` 走 [migrateLegacyStaticMmap]。
     */
    fun migrateLegacyRuntimeCachefiles(
        variantDir: java.io.File,
        backendDir: java.io.File,
    ): Int {
        if (!variantDir.isDirectory) return 0
        if (variantDir.absolutePath == backendDir.absolutePath) return 0
        backendDir.mkdirs()
        var moved = 0
        variantDir.listFiles()?.forEach { f ->
            if (!f.isFile || !MmapCacheClearPolicy.isRuntimeCachefileName(f.name)) return@forEach
            val dest = java.io.File(backendDir, f.name)
            if (dest.exists()) {
                if (f.delete()) moved++
                return@forEach
            }
            if (f.renameTo(dest) || (f.copyTo(dest, overwrite = false).exists() && f.delete())) {
                moved++
            }
        }
        return moved
    }

    /**
     * 把 [fromDir] 里遗留的 `*.static` 迁到 [toDir]（一次性 rename，禁止 copy）。
     * 用于把误放进 `cpu/` 子目录的权重映射搬回变体根。
     */
    fun migrateLegacyStaticMmap(
        fromDir: java.io.File,
        toDir: java.io.File,
    ): Int = renameMatchingFiles(fromDir, toDir, MmapCacheClearPolicy::isStaticMmapName)

    /** 把变体根里遗留的 Hexagon 权重 `hexagon_w_*.bin` 迁到 `hexagon/`（一次性 rename）。 */
    fun migrateLegacyHexagonWeightCache(
        variantDir: java.io.File,
        hexagonDir: java.io.File,
    ): Int = renameMatchingFiles(variantDir, hexagonDir, MmapCacheClearPolicy::isHexagonWeightCacheName)

    /** 只 rename、不 copy：大权重文件拷一份会撑爆存储。目标已有同样大小的文件时删掉源文件。没有可搬文件时不建目标目录。 */
    private fun renameMatchingFiles(
        fromDir: java.io.File,
        toDir: java.io.File,
        matches: (String) -> Boolean,
    ): Int {
        if (!fromDir.isDirectory) return 0
        if (fromDir.absolutePath == toDir.absolutePath) return 0
        val candidates = fromDir.listFiles()?.filter { it.isFile && matches(it.name) }.orEmpty()
        if (candidates.isEmpty()) return 0
        toDir.mkdirs()
        var moved = 0
        candidates.forEach { f ->
            val dest = java.io.File(toDir, f.name)
            if (dest.exists()) {
                if (dest.length() == f.length() && f.delete()) moved++
                return@forEach
            }
            if (f.renameTo(dest)) moved++
        }
        return moved
    }

    /** 同变体且同部署目录才视为 routine；Main↔Lite 或任意路径变化均须完整 reload。 */
    fun isRoutineSummaryPathSwitch(
        fromPath: String?,
        toPath: String?,
        fromIsMainLite: Boolean,
        toIsMainLite: Boolean,
    ): Boolean {
        if (fromIsMainLite != toIsMainLite) return false
        return !fromPath.isNullOrBlank() && fromPath == toPath
    }

    fun isRoutineSummaryPathSwitch(fromPath: String?, toPath: String?): Boolean {
        val fromLite = classifySummaryWeightsPath(fromPath) == SummaryWeightsKind.MAIN_LITE
        val toLite = classifySummaryWeightsPath(toPath) == SummaryWeightsKind.MAIN_LITE
        return isRoutineSummaryPathSwitch(fromPath, toPath, fromLite, toLite)
    }

    /** 设置页「清除 mmap」：SUMMARY 须清 legacy + 各变体子目录。 */
    fun summaryMmapDirectoriesToClear(mnnDataRoot: java.io.File): List<java.io.File> =
        listOf(
            java.io.File(mnnDataRoot, "mmap/SUMMARY"),
            java.io.File(mnnDataRoot, "mmap/SUMMARY/main"),
            java.io.File(mnnDataRoot, "mmap/SUMMARY/main_lite"),
        )

    /**
     * @param residencySkipIdleUnload [OnDeviceModelResidencyController.shouldSkipSummaryIdleUnload]
     * @param forceUnload 显式要求冷启动（mmap 全清、卡死恢复、CPU 兜底前等）
     * @param nonRoutinePathSwitch 非常规权重路径切换（非 Main/Main Lite 族内互切）
     */
    fun shouldForceUnloadOnRetry(
        residencySkipIdleUnload: Boolean,
        resourcePressure: ResourcePressureState,
        forceUnload: Boolean,
        nonRoutinePathSwitch: Boolean = false,
    ): Boolean {
        if (forceUnload) return true
        if (resourcePressure.anyPressure) return true
        if (nonRoutinePathSwitch) return true
        if (residencySkipIdleUnload) return false
        return true
    }

    /**
     * Embedding unload 与 Main LLM 驻留策略对齐；后端档位不一致视为非常规切换，仍须 unload。
     */
    fun shouldForceUnloadEmbedding(
        residencySkipIdleUnload: Boolean,
        resourcePressure: ResourcePressureState,
        forceUnload: Boolean,
        backendMismatch: Boolean,
    ): Boolean {
        if (backendMismatch) return true
        return shouldForceUnloadOnRetry(
            residencySkipIdleUnload = residencySkipIdleUnload,
            resourcePressure = resourcePressure,
            forceUnload = forceUnload,
            nonRoutinePathSwitch = false,
        )
    }

    /**
     * 1.4.7.17：升级清理 SUMMARY（及同类）mmap 下 `npu/` 后端桶；保留 `opencl/` 与变体根 CPU `.static`。
     * @return 删除的目录数
     */
    fun deleteNpuMmapBuckets(mnnDataRoot: java.io.File): Int {
        val mmapRoot = java.io.File(mnnDataRoot, "mmap")
        if (!mmapRoot.isDirectory) return 0
        var removed = 0
        mmapRoot.walkTopDown().maxDepth(4).forEach { f ->
            if (f.isDirectory && f.name == "npu") {
                if (f.deleteRecursively()) removed++
            }
        }
        return removed
    }
}
