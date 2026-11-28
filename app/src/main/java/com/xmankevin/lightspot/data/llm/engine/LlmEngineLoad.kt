package com.xmankevin.lightspot.data.llm.engine

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import android.widget.Toast
import com.xmankevin.lightspot.data.llm.engine.EnginePowerReusePolicy
import com.xmankevin.lightspot.data.llm.policy.ForcedBackendReusePolicy
import com.xmankevin.lightspot.data.llm.policy.ForcedBackendStrictLoadPolicy
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
import com.xmankevin.lightspot.data.llm.favoritesummary.areModelPathsEquivalent
import com.xmankevin.lightspot.data.llm.policy.resolveCachedOpEncoderForLoad
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class LlmEngineLoad(
    private val router: LlmTaskRouter,
) {
    private val autoFallbackLoad = LlmAutoFallbackLoad(router)

    suspend fun ensureEngineLoaded(
        slot: ModelSlot = ModelSlot.SUMMARY,
        @Suppress("UNUSED_PARAMETER", "DeprecatedCallableAddReplaceWith")
        includeDraft: Boolean = false,
        forceCpuForRetry: Boolean? = null,
        taskType: LlmTaskRouter.TaskType? = null,
        allowCpuGpuForValidation: Boolean = false,
        forcedLevel: Int = 0,
        @Suppress("UNUSED_PARAMETER", "DeprecatedCallableAddReplaceWith")
        preferDraftAsMain: Boolean = false,
        capability: AiCapability? = null,
    ): Boolean {
        val pathResolved = when (slot) {
            ModelSlot.SUMMARY -> router.resolveSummaryWeightsPathForCapability(capability)
            else -> router.manager.getDeployedModelPath(slot)
        }
        if (pathResolved == null) {
            Log.w(TAG, "ensureEngineLoaded: slot=$slot, path=null (not deployed)")
            router.logEnsureEngineLoadFailure(slot = slot, path = null, forced = forcedLevel, reason = "not_deployed")
            return false
        }
        var path: String = pathResolved
        var loadedSummaryPath: String = path
        val file = java.io.File(path)
        if (!file.exists()) {
            Log.e(TAG, "ensureEngineLoaded: slot=$slot, file not exists: $path")
            router.logEnsureEngineLoadFailure(slot = slot, path = path, forced = forcedLevel, reason = "file_missing")
            return false
        }
        if (!file.canRead()) {
            Log.e(TAG, "ensureEngineLoaded: slot=$slot, file not readable: $path")
            router.logEnsureEngineLoadFailure(slot = slot, path = path, forced = forcedLevel, reason = "file_unreadable")
            return false
        }
        var availMb = Long.MAX_VALUE
        if (slot == ModelSlot.SUMMARY) {
            availMb = run {
                val am = router.context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    ?: return@run Long.MAX_VALUE
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                info.availMem / (1024 * 1024)
            }
            if (availMb < 2000L) {
                // ImageCacheMemory 已改为磁盘懒加载，clearMemoryMirror 为空操作；此处仅 GC 腾出加载余量。
                // 禁止再清 Coil / ImageCache 磁盘，否则正文图会在端侧推理时被迫重新联网。
                System.gc()
                Runtime.getRuntime().gc()
                Log.d(
                    TAG,
                    "ensureEngineLoaded: triggered GC before load (image disk cache kept), availMemMb=$availMb"
                )
            }
        }
        val forced = ForcedBackendTier.coerce(forcedLevel)
        MnnNative.setLookaheadEnabled(false)
        val powerMode = router.resolveEnginePowerMode(taskType, forceCpuForRetry)
        MnnNative.setPowerMode(powerMode)
        val currentPath = router.engine.currentModelPath()
        val sameModelPath = areModelPathsEquivalent(currentPath, path)
        val loadedBackend = MnnNative.getLastLoadBackend()
        val backendMatchesForcedTier = ForcedBackendTier.loadedBackendMatchesTier(forced, loadedBackend)
        val forcedTierReuseOk = ForcedBackendReusePolicy.mayReuseLoadedEngine(
            forcedLevel = forced,
            loadedBackend = loadedBackend,
            lastLoadedForcedLevel = router.lastLoadedForcedLevel.get(),
        )
        val loadedPower = router.lastLoadedPowerMode.get()
        val powerModeMatches = powerMode == loadedPower ||
            EnginePowerReusePolicy.isEquivalentForLoadedReuse(loadedPower, powerMode)
        if (router.engine.isLoaded() && sameModelPath && forceCpuForRetry != true &&
            forcedTierReuseOk && powerModeMatches &&
            ForcedBackendStrictLoadPolicy.loadedBackendSatisfiesForced(forced, loadedBackend)
        ) {
            if (powerMode != loadedPower && EnginePowerReusePolicy.isEquivalentForLoadedReuse(loadedPower, powerMode)) {
                router.lastLoadedPowerMode.set(powerMode)
                Log.i(TAG, "ensureEngineLoaded: reuse engine with equivalent power $loadedPower→$powerMode")
            }
            if (forced != 0 && backendMatchesForcedTier) {
                val previousForced = router.lastLoadedForcedLevel.get()
                if (previousForced != forced) {
                    router.lastLoadedForcedLevel.set(forced)
                    Log.i(
                        TAG,
                        "ensureEngineLoaded: reuse loaded engine backend=$loadedBackend satisfies forced=$forced " +
                            "(lastForced=$previousForced)",
                    )
                }
            }
            router.syncLastLoadedMainLiteFlag(path, slot)
            router.lastLoadedMmapDir.set(
                router.slotMmapDir(slot, router.pathMatchesDeployedMainLite(path, slot), loadedBackend).absolutePath,
            )
            router.reportBackend(loadedBackend)
            router.reportModelPipelineFromState(slot)
            router.recordStageForCurrentTask("load_cache", "模型已驻留", 1L, status = "skipped", detail = "already_loaded")
            router.logMmapSnapshot("reuse", loadedBackend, router.lastLoadedMmapDir.get())
            if (loadedBackend.contains("opencl", ignoreCase = true)) {
                router.lastLoadedMmapDir.get()?.let { mmap ->
                    val dir = java.io.File(mmap)
                    if (OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir)) {
                        router.recordDebugOpenClCacheStage(
                            OpenClRuntimeCachePolicy.STAGE_CACHE_REUSE,
                            "OpenCL 缓存（已还原）",
                            dir,
                        )
                    }
                }
            }
            return true
        } else if (router.engine.isLoaded()) {
            if (sameModelPath && forced != 0 && !ForcedBackendStrictLoadPolicy.loadedBackendSatisfiesForced(forced, loadedBackend)) {
                Log.i(
                    TAG,
                    "ensureEngineLoaded: forced tier mismatch backend=$loadedBackend forced=$forced " +
                        "capability=$capability, full reload",
                )
            }
            if (sameModelPath) {
                val reason = when {
                    forceCpuForRetry == true -> "force_cpu_retry"
                    !powerModeMatches ->
                        "power_mode_changed_${router.lastLoadedPowerMode.get()}_to_$powerMode"
                    forced != 0 && !forcedTierReuseOk ->
                        "forced_backend_mismatch_${loadedBackend}_forced_$forced"
                    forced != 0 && forced != router.lastLoadedForcedLevel.get() ->
                        "forced_level_changed_${router.lastLoadedForcedLevel.get()}_to_$forced"
                    else -> "state_changed"
                }
                router.recordSameModelReload(slot, reason, currentPath ?: "unknown", path)
            }
            router.reportPhase("加载模型中")
            MnnNative.requestCancelGeneration()
            val generationIdle = withContext(Dispatchers.IO) { MnnNative.waitForGenerationIdle() }
            if (!generationIdle) {
                Log.w(TAG, "ensureEngineLoaded: generation still active after wait; abort reload slot=$slot")
                router.logEnsureEngineLoadFailure(
                    slot = slot,
                    path = path,
                    forced = forced,
                    reason = "generation_busy",
                )
                return false
            }
            val fromIsMainLite = currentPath?.let { router.pathMatchesDeployedMainLite(it, slot) } ?: false
            val toIsMainLite = router.pathMatchesDeployedMainLite(path, slot)
            val routineSummarySwitch = slot == ModelSlot.SUMMARY &&
                ResidencyRetryUnloadPolicy.isRoutineSummaryPathSwitch(currentPath, path, fromIsMainLite, toIsMainLite)
            val gpuTierRequested = ForcedBackendTier.isGpuTier(forced)
            val forcedBackendOk = forced == 0 || backendMatchesForcedTier
            val skipKotlinUnload = ForcedBackendStrictLoadPolicy.allowsResidencySkipKotlinUnload(forced) &&
                router.runtime.onDeviceModelResidencyController.shouldSkipSummaryIdleUnload() &&
                routineSummarySwitch &&
                forcedBackendOk &&
                !gpuTierRequested &&
                forceCpuForRetry != true &&
                !router.runtime.flags.resourcePressureState.value.anyPressure
            if (skipKotlinUnload) {
                Log.i(
                    TAG,
                    "ensureEngineLoaded: residency routine Main/Main Lite switch, skip kotlin unload " +
                        "from=$currentPath to=$path",
                )
                withContext(Dispatchers.IO) { MnnNative.resetLlmSession() }
            } else {
                router.engine.unloadModel()
                router.lastLoadedSummaryUsedMainLite.set(false)
                router.lastLoadedForcedLevel.set(0)
                router.lastLoadedPowerMode.set("normal")
                router.warmupCompletedByKey.clear()
                router.lastLoadedMmapDir.set(null)
            }
        }
        // 冷启动/需重载：JNI load 前刷新 phase（reuse 路径已提前 return；重载分支已 report 过一次无妨）
        router.reportPhase("加载模型中")
        val isMainLiteWeights = router.pathMatchesDeployedMainLite(path, slot)
        val lastBackend = router.dataStore.getLastBackendForSlot(slot)
        val cachedOpEncoder = resolveCachedOpEncoderForLoad(
            router.dataStore.getEncoderTuningCache(slot, lastBackend ?: "", isMainLiteWeights),
        )
        var usedOpenCl = false
        fun mmapPathFor(backend: String): String =
            router.slotMmapDir(slot, isMainLiteWeights, backend).absolutePath

        suspend fun loadModelTimed(loadBlock: suspend () -> Boolean): Boolean {
            val t0 = System.currentTimeMillis()
            router.prepareForMainLlmModelLoad()
            router.runtime.flags.setMainLlmModelLoadActive(true)
            val ok = try {
                // JNI load 不可安全中断；协程取消发生在 IO 完成后的 resume 时会误报 load 失败（收藏等场景已复现）。
                withContext(NonCancellable) {
                    loadBlock()
                }
            } catch (e: CancellationException) {
                if (router.engine.isLoaded()) {
                    Log.w(TAG, "loadModelTimed: cancelled after native load; engine still loaded backend=${MnnNative.getLastLoadBackend()}")
                    true
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "loadModelTimed: loadBlock threw", e)
                false
            } finally {
                router.runtime.flags.setMainLlmModelLoadActive(false)
            }
            if (ok) {
                router.recordStageForCurrentTask(
                    "load_model",
                    "加载模型",
                    (System.currentTimeMillis() - t0).coerceAtLeast(1L),
                    detail = router.pendingLoadModelStageDetail.get(),
                )
            }
            return ok
        }

        suspend fun afterEngineLoadSuccess(): Boolean {
            val committedPath = loadedSummaryPath
            router.syncLastLoadedMainLiteFlag(committedPath, slot)
            val backend = MnnNative.getLastLoadBackend()
            if (!ForcedBackendStrictLoadPolicy.loadedBackendSatisfiesForced(forced, backend)) {
                Log.e(
                    TAG,
                    "ensureEngineLoaded: load reported success but backend=$backend violates forced=$forced capability=$capability",
                )
                router.logEnsureEngineLoadFailure(slot, path, forced, "forced_backend_verify_failed_$backend")
                return false
            }
            router.lastLoadedForcedLevel.set(forced)
            router.lastLoadedPowerMode.set(powerMode)
            router.lastLoadedMmapDir.set(mmapPathFor(backend))
            router.warmupCompletedByKey["$committedPath:$backend"] = true
            val encoderNumber = MnnNative.getLastTuningOpEncoderNumber()
            if (encoderNumber > 0) {
                withContext(Dispatchers.IO) {
                    router.dataStore.setEncoderTuningCache(slot, backend, encoderNumber, router.pathMatchesDeployedMainLite(committedPath, slot))
                    router.dataStore.setLastBackendForSlot(slot, backend)
                }
            }
            val pipeline = MnnNative.getActualPipeline().ifEmpty { "main" }
            router.lastLoadedMmapDir.get()?.let { mmap ->
                val dir = java.io.File(mmap)
                if (backend.contains("opencl", ignoreCase = true)) {
                    if (OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir)) {
                        router.infoAndCaptureToDisk(
                            "afterEngineLoadSuccess: restored OpenCL ready snapshot bytes=" +
                                "${OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)}",
                        )
                        router.recordDebugOpenClCacheStage(
                            OpenClRuntimeCachePolicy.STAGE_CACHE_LOAD,
                            "OpenCL 缓存（已还原）",
                            dir,
                        )
                    }
                    OpenClRuntimeCachePolicy.snapshotReadyCache(dir)
                }
            }
            router.logMmapSnapshot("load_ok", backend, router.lastLoadedMmapDir.get())
            Log.i(
                TAG,
                "ensureEngineLoaded: slot=$slot, loaded successfully, backend=$backend, pipeline=$pipeline, " +
                    "sameModelReloads(slot=${router.sameModelReloadCountBySlot[slot]?.get() ?: 0}, total=${router.sameModelReloadCount.get()})"
            )
            router.reportBackend(backend)
            router.reportModelPipelineFromState(slot, usedOpenCl)
            return true
        }

        suspend fun tryCpuAfterPreferredTierFailed(tier: Int): Boolean {
            if (ForcedBackendTier.isGpuTier(tier)) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(router.context, "GPU 不可用，已回退至 CPU", Toast.LENGTH_SHORT).show()
                }
            }
            MnnNative.setUseOpenCl(false)
            MnnNative.setUseHexagon(false)
            MnnNative.setLookaheadEnabled(false)
            val loadedCpu = loadModelTimed {
                try {
                    router.engine.loadModel(loadedSummaryPath, null, mmapPathFor("cpu"), cachedOpEncoder)
                } catch (e: Exception) {
                    Log.e(TAG, "ensureEngineLoaded: slot=$slot, CPU fallback after preferred tier failed", e)
                    false
                }
            }
            return if (loadedCpu) afterEngineLoadSuccess() else false
        }

        suspend fun tryForcedHexagon(): Boolean {
            EmbeddingNpuGate.releaseHexagonEmbeddingForMainLlm()
            MnnNative.setUseHexagon(true)
            MnnNative.setLookaheadEnabled(false)
            val loaded = loadModelTimed {
                try {
                    router.engine.loadModel(loadedSummaryPath, null, mmapPathFor("hexagon"), cachedOpEncoder)
                } catch (e: Exception) {
                    Log.e(TAG, "ensureEngineLoaded: slot=$slot, forced Hexagon loadModel threw", e)
                    false
                }
            }
            val actual = MnnNative.getLastLoadBackend()
            if (loaded && actual.contains("hexagon", ignoreCase = true)) {
                return afterEngineLoadSuccess()
            }
            router.logEnsureEngineLoadFailure(slot, path, ForcedBackendTier.HEXAGON, "forced_hexagon_load_failed")
            return false
        }

        suspend fun tryForcedOpenCl(tier: Int): Boolean {
            MnnNative.setUseOpenCl(true)
            MnnNative.setUseHexagon(false)
            MnnNative.setLookaheadEnabled(false)
            val loaded = loadModelTimed {
                try {
                    router.engine.loadModel(loadedSummaryPath, null, mmapPathFor("opencl"), cachedOpEncoder)
                } catch (e: Exception) {
                    Log.e(TAG, "ensureEngineLoaded: slot=$slot, forced GPU OpenCL loadModel threw", e)
                    false
                }
            }
            if (loaded) {
                usedOpenCl = true
                return afterEngineLoadSuccess()
            }
            return if (ForcedBackendTier.isGpuTier(tier)) {
                tryCpuAfterPreferredTierFailed(tier)
            } else {
                false
            }
        }

        if (ForcedBackendStrictLoadPolicy.mustUseForcedTierLoad(forced)) {
            when (forced) {
                ForcedBackendTier.HEXAGON -> return tryForcedHexagon()
                ForcedBackendTier.GPU_OPENCL -> return tryForcedOpenCl(tier = forced)
                ForcedBackendTier.CPU -> {
                    Log.i(
                        TAG,
                        "ensureEngineLoaded: forced CPU only slot=$slot capability=$capability path=$path",
                    )
                    MnnNative.setUseOpenCl(false)
                    MnnNative.setUseHexagon(false)
                    MnnNative.setLookaheadEnabled(false)
                    val loaded = loadModelTimed {
                        try {
                            router.engine.loadModel(path, null, mmapPathFor("cpu"), cachedOpEncoder)
                        } catch (e: Exception) {
                            Log.e(TAG, "ensureEngineLoaded: slot=$slot, forced CPU loadModel threw", e)
                            false
                        }
                    }
                    return if (loaded) afterEngineLoadSuccess() else {
                        router.logEnsureEngineLoadFailure(slot, path, forced, "forced_cpu_load_failed")
                        false
                    }
                }
                else -> {
                    router.logEnsureEngineLoadFailure(slot, path, forced, "forced_tier_unhandled_$forced")
                    return false
                }
            }
            router.logEnsureEngineLoadFailure(slot, path, forced, "forced_tier_load_incomplete")
            return false
        }

        return autoFallbackLoad.loadModelAutoFallback(
            slot = slot,
            path = path,
            mmapDirForBackend = { backend -> mmapPathFor(backend) },
            cachedOpEncoder = cachedOpEncoder,
            forceCpuForRetry = forceCpuForRetry,
            availMb = availMb,
            hexagonSupported = router.dataStore.getHexagonSupported(),
            onLoadSuccess = suspend { afterEngineLoadSuccess() },
            onOpenClUsed = { usedOpenCl = true },
            onSummaryLoadPathCommitted = { loadedSummaryPath = it },
        ).also { ok ->
            if (!ok) {
                router.logEnsureEngineLoadFailure(slot, path, forced, "auto_fallback_exhausted")
            }
        }
    }

    companion object {
        private const val TAG = "LlmTaskRouter"
    }
}
